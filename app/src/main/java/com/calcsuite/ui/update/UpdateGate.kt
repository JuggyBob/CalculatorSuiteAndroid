package com.calcsuite.ui.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calcsuite.ui.LocalApp
import com.calcsuite.updater.ReleaseCache
import com.calcsuite.updater.ReleaseInfo
import com.calcsuite.updater.UpdatePromptPolicy
import com.calcsuite.updater.UpdatePromptPolicy.UpdatePromptState
import kotlinx.coroutines.CancellationException

/**
 * The opt-in update check after onboarding and the release prompt that follows.
 *
 * The gate is a sibling of the navigation content, so it never covers the
 * welcome pages. Its ViewModel is supplied by the app shell and shared with
 * Settings: session flags survive Activity recreation but die with the process.
 */
@Composable
fun UpdateGate(
    viewModel: UpdateViewModel,
    onOpenUpdates: () -> Unit,
) {
    val context = LocalContext.current
    val app = LocalApp.current
    val loaded by app.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val onboardingComplete = loaded?.onboardingComplete == true
    val checkOnStart = loaded?.checkOnStart == true
    val cache = remember(context.applicationContext) { ReleaseCache(context.applicationContext) }
    // Collected up here so the startup decision below can re-run when a
    // manual check finishes back to Idle (28-F12).
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 28-F12 (Low): track live connectivity so the startup decision is
    // retried when the network arrives, instead of being burned by an
    // offline evaluation at first composition.
    var onlineNow by remember(context) { mutableStateOf(isOnline(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : NetworkCallback() {
            override fun onAvailable(network: Network) {
                onlineNow = isOnline(context)
            }

            override fun onLost(network: Network) {
                onlineNow = false
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                onlineNow = isOnline(context)
            }
        }
        try {
            manager?.registerDefaultNetworkCallback(callback)
        } catch (e: Exception) {
            // Registration needs no permission, but a failed registration
            // must not break the gate: onlineNow keeps its initial value.
        }
        onDispose {
            try {
                manager?.unregisterNetworkCallback(callback)
            } catch (e: Exception) {
                // Already unregistered: nothing to clean up.
            }
        }
    }
    var suppressedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var suppressionReady by remember { mutableStateOf(false) }

    // Decide once per process, but re-decide when connectivity arrives or
    // the updater state falls back to Idle (28-F12): an offline/busy
    // evaluation no longer consumes the attempt (see beginStartupCheck).
    // Turning the setting on later takes effect on the next start;
    // turning it off closes any prompt that is already open.
    LaunchedEffect(onboardingComplete, checkOnStart, onlineNow, state is UpdateUiState.Idle, viewModel, cache) {
        if (!onboardingComplete) return@LaunchedEffect
        if (!checkOnStart) {
            viewModel.skipStartupCheck()
            return@LaunchedEffect
        }

        // Read suppression before a live result can be shown. A damaged store
        // fails closed for this prompt instead of re-showing a dismissed release.
        val stored = try {
            cache.suppressedTags()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        suppressedTags = stored ?: emptySet()
        suppressionReady = stored != null

        // The automatic startup check enforces the three-hour window
        // (28-F1): inside it no network request runs at all. A manual
        // Settings check always bypasses the window.
        viewModel.beginStartupCheck(isOnline(context))
    }

    if (loaded == null || !onboardingComplete || !checkOnStart) return
    if (!suppressionReady && !viewModel.startupDialogVisible) return

    val installedVersion = remember(viewModel) { viewModel.installedVersion() }
    val candidate = candidateFor(state)
    val eligible = viewModel.startupCheckInitiated && candidate != null &&
        UpdatePromptPolicy.shouldPrompt(
            installedVersion = installedVersion,
            latestTag = candidate.release.tagName,
            suppressedTags = suppressedTags,
            state = candidate.phase,
            latestVersion = candidate.release.version,
        )
    val shouldPrompt = UpdatePromptPolicy.shouldShowStartupPrompt(
        eligible = eligible,
        releaseKey = candidate?.key,
        dismissedStartupKey = viewModel.dismissedStartupKey,
    )

    LaunchedEffect(shouldPrompt, candidate?.key, viewModel) {
        if (shouldPrompt && candidate != null) viewModel.showStartupDialog(candidate.key)
    }

    if (viewModel.startupDialogVisible && candidate != null) {
        StartupUpdateDialog(
            release = candidate.release,
            dontShowChecked = viewModel.startupDontShowChecked,
            onDontShowCheckedChange = viewModel::onStartupDontShowCheckedChange,
            // 28-F11 (Low): a NoPackage candidate prompts too, offering the
            // release page instead of a download that cannot exist.
            canInstall = candidate.phase != UpdatePromptState.NoPackage,
            onOpenReleasePage = if (
                candidate.phase == UpdatePromptState.NoPackage &&
                validReleasePageUrl(candidate.release.htmlUrl) != null
            ) {
                {
                    viewModel.dismissStartupDialog(candidate.key)
                    openReleasePage(context, candidate.release)
                }
            } else {
                null
            },
            onUpdate = {
                viewModel.dismissStartupDialog(candidate.key)
                if (candidate.phase != UpdatePromptState.NoPackage) {
                    viewModel.download()
                    onOpenUpdates()
                }
            },
            onCancel = {
                if (viewModel.startupDontShowChecked) {
                    suppressedTags = UpdatePromptPolicy.suppressionAfterCancel(
                        tag = candidate.release.tagName,
                        version = candidate.release.version,
                        suppressedTags = suppressedTags,
                    )
                    viewModel.suppressStartupRelease(
                        tag = candidate.release.tagName,
                        version = candidate.release.version,
                    )
                }
                viewModel.dismissStartupDialog(candidate.key)
            },
            // Back/outside dismissal is session-only. The durable choice is
            // deliberately tied to the explicit Cancel action.
            onDismiss = { viewModel.dismissStartupDialog(candidate.key) },
        )
    }
}

/** The live, installable release found by this process's startup check. */
private data class PromptCandidate(
    val release: ReleaseInfo,
    val phase: UpdatePromptState,
    val key: String,
)

/**
 * Cached and offline releases never create a startup prompt. 28-F11 (Low):
 * a live NoPackage result (newer release, no unambiguous APK) is a candidate
 * too — shouldPrompt always allowed it, but the gate discarded it and the
 * dialog had no action for it, so the prompt could never fire.
 */
private fun candidateFor(state: UpdateUiState): PromptCandidate? {
    val (release, phase) = when (state) {
        is UpdateUiState.Available -> state.release to UpdatePromptState.Available
        is UpdateUiState.NoPackage -> state.release to UpdatePromptState.NoPackage
        else -> return null
    }
    val key = UpdatePromptPolicy.releaseKey(release.tagName, release.version) ?: return null
    return PromptCandidate(release, phase, key)
}

/** Opens the validated release page for a NoPackage startup prompt (28-F11). */
private fun openReleasePage(context: Context, release: ReleaseInfo) {
    val url = validReleasePageUrl(release.htmlUrl) ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        // No browser resolved the intent; the prompt is already dismissed.
    }
}

/** True when the phone has a usable connection for an automatic check. */
private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

