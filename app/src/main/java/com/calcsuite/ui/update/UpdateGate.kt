package com.calcsuite.ui.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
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
    var suppressedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var suppressionReady by remember { mutableStateOf(false) }

    // Decide once per process. Turning the setting on later takes effect on the
    // next start; turning it off closes any prompt that is already open.
    LaunchedEffect(onboardingComplete, checkOnStart, viewModel, cache) {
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

        // The persisted three-hour timestamp is still written for diagnostics,
        // but it never gates this explicitly requested startup check.
        viewModel.beginStartupCheck(isOnline(context))
    }

    if (loaded == null || !onboardingComplete || !checkOnStart) return
    if (!suppressionReady && !viewModel.startupDialogVisible) return

    val state by viewModel.state.collectAsStateWithLifecycle()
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
            onUpdate = {
                viewModel.dismissStartupDialog(candidate.key)
                viewModel.download()
                onOpenUpdates()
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

/** Cached and offline releases never create a startup prompt. */
private fun candidateFor(state: UpdateUiState): PromptCandidate? {
    if (state !is UpdateUiState.Available) return null
    val key = UpdatePromptPolicy.releaseKey(state.release.tagName, state.release.version)
        ?: return null
    return PromptCandidate(state.release, UpdatePromptState.Available, key)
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

