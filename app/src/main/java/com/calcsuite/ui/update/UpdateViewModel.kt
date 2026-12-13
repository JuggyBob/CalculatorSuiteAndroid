package com.calcsuite.ui.update

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calcsuite.updater.ApkDownloader
import com.calcsuite.updater.ApkInstaller
import com.calcsuite.updater.AppVersion
import com.calcsuite.updater.DownloadFailure
import com.calcsuite.updater.GitHubReleaseClient
import com.calcsuite.updater.InstallCheck
import com.calcsuite.updater.ReleaseAsset
import com.calcsuite.updater.ReleaseCache
import com.calcsuite.updater.ReleaseInfo
import com.calcsuite.updater.UpdateCheck
import com.calcsuite.updater.UpdatePromptPolicy
import com.calcsuite.updater.UpdateService
import com.calcsuite.R
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * What the updater is showing.
 *
 * The whole flow is one state, so that a check, a download and an install can
 * never be half-finished in the view: each of them replaces the state with
 * the one that follows it.
 */
sealed interface UpdateUiState {
    /** Nothing has been checked yet. */
    data object Idle : UpdateUiState

    /** The check is running. */
    data object Checking : UpdateUiState

    /** The installed version is the newest published one. */
    data class UpToDate(val installed: String, val release: ReleaseInfo?) : UpdateUiState

    /** A newer version is published and its package can be downloaded. */
    data class Available(val release: ReleaseInfo, val asset: ReleaseAsset) : UpdateUiState

    /** The package is being downloaded. */
    data class Downloading(
        val release: ReleaseInfo,
        val asset: ReleaseAsset,
        val written: Long,
        val total: Long,
    ) : UpdateUiState

    /** The package is on the phone and can be installed. */
    data class Ready(val release: ReleaseInfo, val file: File) : UpdateUiState

    /** A newer version is published, but no package can be chosen for it. */
    data class NoPackage(val release: ReleaseInfo) : UpdateUiState

    /**
     * Something went wrong. The message says what.
     *
     * [release] is the release behind the failure when one was read
     * (28-F8), so the release page remains reachable from the failure
     * state instead of only from a previously cached release.
     */
    data class Failed(val message: String, val release: ReleaseInfo? = null) : UpdateUiState
}

/**
 * What should happen when the person asks to install the update.
 */
sealed interface InstallOutcome {
    /** The package may be installed: open the installer of Android. */
    data object Started : InstallOutcome

    /**
     * The app may not ask Android to install packages yet: the person has to
     * allow it in the settings of the phone first.
     */
    data object NeedsPermission : InstallOutcome

    /** The package is not one that may be installed. */
    data class Refused(val message: String) : InstallOutcome
}

/**
 * Drives the updater: it checks for a new release, downloads the package and
 * hands it to the installer of Android.
 *
 * The app never installs anything by itself. It downloads the published
 * package, checks that it is really a newer version of this app, and then
 * opens the installer, where Android asks the person to confirm.
 */
class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val installer = ApkInstaller(application)
    private val service = UpdateService(GitHubReleaseClient())
    private val downloader = ApkDownloader(File(application.cacheDir, "updates"))
    private val cache = ReleaseCache(application)

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null

    // Process-session state lives in the Activity-scoped ViewModel rather than
    // rememberSaveable: it survives locale changes and rotation, but a real
    // process restart gets a fresh check and a fresh dismissal decision.
    var startupCheckDone by mutableStateOf(false)
        private set
    var startupCheckInitiated by mutableStateOf(false)
        private set
    var dismissedStartupKey by mutableStateOf<String?>(null)
        private set
    var startupDialogVisible by mutableStateOf(false)
        private set
    var startupDialogKey by mutableStateOf<String?>(null)
        private set
    var startupDontShowChecked by mutableStateOf(false)
        private set

    /** A one-shot request from the startup dialog to open Settings → Updates. */
    var updatesUiRequest by mutableStateOf(0)
        private set

    /**
     * Why installing the downloaded package just failed, kept beside the
     * [UpdateUiState.Ready] state instead of replacing it (28-F6). The
     * Ready screens show it when the host passes it through; the downloaded
     * file stays installable either way.
     */
    var installProblemMessage by mutableStateOf<String?>(null)
        private set

    /** Marks the startup decision even when offline or another check owns the state. */
    fun skipStartupCheck() {
        startupCheckDone = true
        startupCheckInitiated = false
        dismissStartupDialog()
    }

    /**
     * Runs at most one startup check in this process, and at most one
     * automatic network check per [UpdatePromptPolicy.AUTO_CHECK_INTERVAL_MS]
     * across processes (28-F1). Inside the throttle window no request is
     * made at all; a manual Settings check bypasses the window entirely.
     */
    fun beginStartupCheck(online: Boolean): Boolean {
        val eligible = UpdatePromptPolicy.shouldRunStartupCheck(
            enabled = true,
            online = online,
            alreadyDone = startupCheckDone,
            stateIsIdle = _state.value is UpdateUiState.Idle,
        )
        // 28-F12 (Low): mark the attempt only once this evaluation is
        // actually eligible. An offline or busy (non-Idle) evaluation used
        // to burn the one attempt for the whole process; the Gate now
        // re-runs this decision when connectivity returns or the state
        // falls back to Idle, and only an eligible evaluation consumes it.
        // Once marked, a slow or failed request is still never retried just
        // because the Activity was recreated.
        if (!eligible) return false
        startupCheckDone = true
        viewModelScope.launch {
            val lastCheckAt = try {
                cache.lastAutoCheckAt()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A damaged timestamp must not block checks forever.
                null
            }
            if (!UpdatePromptPolicy.shouldAutoCheck(lastCheckAt, System.currentTimeMillis())) {
                return@launch
            }
            // A manual check may have claimed the state while the cache was
            // read; the startup check only ever runs from Idle.
            if (_state.value !is UpdateUiState.Idle) return@launch
            startupCheckInitiated = true
            launchCheck(recordAutomaticCheck = true)
        }
        return true
    }

    /**
     * Records a successful automatic check. Only called after a release was
     * actually read (28-F1), so a failed or offline attempt never consumes
     * the three-hour slot.
     */
    private suspend fun markAutoCheckedNow() {
        try {
            cache.markAutoChecked()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Diagnostics only: a cache failure must not fail the check.
        }
    }

    fun showStartupDialog(key: String) {
        if (key.isBlank()) return
        if (startupDialogKey != key) startupDontShowChecked = false
        startupDialogKey = key
        startupDialogVisible = true
    }

    fun onStartupDontShowCheckedChange(checked: Boolean) {
        startupDontShowChecked = checked
    }

    /** Persists Cancel + "Don't show again" outside the recreatable UI scope. */
    fun suppressStartupRelease(tag: String?, version: AppVersion?) {
        val keys = UpdatePromptPolicy.suppressionAfterCancel(tag, version, emptySet())
        if (keys.isEmpty()) return
        viewModelScope.launch {
            try {
                cache.suppressKeys(keys)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The process-session dismissal still holds if storage is full.
            }
        }
    }

    /** Closes the prompt and remembers this release only for the current process. */
    fun dismissStartupDialog(key: String? = startupDialogKey) {
        if (!key.isNullOrBlank()) dismissedStartupKey = key
        startupDialogVisible = false
        startupDialogKey = null
        startupDontShowChecked = false
    }

    fun requestUpdatesUi() {
        updatesUiRequest += 1
    }

    fun consumeUpdatesUiRequest() {
        if (updatesUiRequest > 0) updatesUiRequest = 0
    }

    /**
     * Caching a release is only a convenience: a full or damaged DataStore must
     * not tear down the check that already succeeded. Cancellation still wins.
     */
    private suspend fun cacheRelease(release: ReleaseInfo) {
        try {
            cache.save(release)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline notes are unavailable this time; the check itself stands.
        }
    }

    /** The version of the app that is installed. */
    fun installedVersion(): String = installer.installed().versionName

    /** The version of the app that is installed, as a version to compare. */
    fun installedVersionNumber(): AppVersion? = installer.installed().version

    /**
     * Looks for a newer release.
     *
     * Only one check runs at a time: a second one does nothing, so that the
     * release API is not asked twice for the same thing.
     */
    fun check() {
        // A Settings check is always manual, even if it happens to finish a
        // state that began at startup. It must never open the startup dialog.
        // The flag is cleared only when a check actually launches: a second
        // tap while Checking must not silently cancel a pending prompt.
        if (launchCheck(recordAutomaticCheck = false)) {
            startupCheckInitiated = false
        }
    }

    private fun launchCheck(recordAutomaticCheck: Boolean): Boolean {
        // 28-F6: never clobber a download in progress or a downloaded package
        // waiting to install. A re-check from Ready would forget the file
        // reference and strand the download; the person installs it or
        // starts a fresh flow instead.
        val current = _state.value
        if (current is UpdateUiState.Checking ||
            current is UpdateUiState.Downloading ||
            current is UpdateUiState.Ready
        ) {
            return false
        }
        _state.value = UpdateUiState.Checking
        installProblemMessage = null
        viewModelScope.launch {
            try {
                val installed = installer.installed()
                val version = installed.version
                if (version == null) {
                    _state.value = UpdateUiState.Failed(
                        getApplication<Application>().getString(R.string.update_version_unreadable),
                    )
                    return@launch
                }
                when (val result = service.check(version)) {
                    is UpdateCheck.UpToDate -> {
                        _state.value = UpdateUiState.UpToDate(installed.versionName, result.release)
                        cacheRelease(result.release)
                        if (recordAutomaticCheck) markAutoCheckedNow()
                    }
                    is UpdateCheck.Available -> {
                        _state.value = UpdateUiState.Available(result.release, result.asset)
                        cacheRelease(result.release)
                        if (recordAutomaticCheck) markAutoCheckedNow()
                    }
                    is UpdateCheck.NoInstallableAsset -> {
                        _state.value = UpdateUiState.NoPackage(result.release)
                        cacheRelease(result.release)
                        if (recordAutomaticCheck) markAutoCheckedNow()
                    }
                    is UpdateCheck.Unreadable -> {
                        // A background startup failure is intentionally silent. A
                        // manual Settings check still reports the localized reason,
                        // with the release attached when one was read (28-F8).
                        _state.value = if (recordAutomaticCheck) {
                            UpdateUiState.Idle
                        } else {
                            UpdateUiState.Failed(result.message, result.release)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 28-F5: a failure outside the wrapped exception types (for
                // example while opening the connection) becomes the same
                // unreadable outcome instead of crashing the launch.
                _state.value = if (recordAutomaticCheck) {
                    UpdateUiState.Idle
                } else {
                    UpdateUiState.Failed("The newest release could not be read.")
                }
            }
        }
        return true
    }

    /**
     * Downloads the package of the release that was found.
     */
    fun download() {
        val available = _state.value as? UpdateUiState.Available ?: return
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            _state.value = UpdateUiState.Downloading(available.release, available.asset, 0L, 0L)
            try {
                val file = downloader.download(available.asset) { written, total ->
                    val current = _state.value
                    if (current is UpdateUiState.Downloading) {
                        _state.value = current.copy(written = written, total = total)
                    }
                }
                installProblemMessage = null
                _state.value = UpdateUiState.Ready(available.release, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadFailure) {
                _state.value = UpdateUiState.Failed(
                    e.message
                        ?: getApplication<Application>().getString(R.string.update_download_failed),
                )
            } catch (e: Exception) {
                // 28-F5: anything the downloader did not wrap (connection
                // setup failures) still lands as a readable failure.
                _state.value = UpdateUiState.Failed(
                    getApplication<Application>().getString(R.string.update_download_failed),
                )
            }
        }
    }

    /** Stops a download that is running. */
    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val current = _state.value
        if (current is UpdateUiState.Downloading) {
            _state.value = UpdateUiState.Available(current.release, current.asset)
        }
    }

    /**
     * Checks the downloaded package and says whether it may be installed.
     *
     * Android checks the package again when it installs it, so this is only
     * to tell the person early, when something is wrong with the file.
     */
    suspend fun checkDownloaded(file: File): InstallCheck = installer.check(file)

    /**
     * Checks the downloaded package and says what to do about it.
     *
     * Package parsing can read a file as large as 512 MiB, so it is done on
     * the IO dispatcher rather than on the main thread.
     */
    suspend fun install(file: File): InstallOutcome = when (val check = checkDownloaded(file)) {
        is InstallCheck.Valid ->
            if (canRequestInstall()) InstallOutcome.Started else InstallOutcome.NeedsPermission
        is InstallCheck.WrongPackage -> InstallOutcome.Refused(
            getApplication<Application>().getString(R.string.update_wrong_package),
        )
        is InstallCheck.NotNewer -> InstallOutcome.Refused(
            getApplication<Application>().getString(R.string.update_not_newer),
        )
        is InstallCheck.WrongSignature -> InstallOutcome.Refused(
            getApplication<Application>().getString(R.string.update_wrong_signature),
        )
        is InstallCheck.Unreadable -> InstallOutcome.Refused(check.reason)
    }

    /**
     * Says that something went wrong, so that the screen can show it.
     *
     * With a package downloaded and ready (28-F6) the Ready state is kept:
     * replacing it with Failed would strand the file with no way back to
     * Install. The message is kept in [installProblemMessage] for the
     * Ready screens to show beside the Install action.
     */
    fun reportProblem(message: String) {
        if (_state.value is UpdateUiState.Ready) {
            installProblemMessage = message
            return
        }
        _state.value = UpdateUiState.Failed(message)
    }

    /** The intent that opens the installer for the downloaded package. */
    fun installIntent(file: File) = installer.installIntent(file)

    /** True when the app may ask Android to install a package. */
    fun canRequestInstall(): Boolean = installer.canRequestInstall()

    /** The intent that opens the screen where the permission is given. */
    fun unknownSourcesIntent() = installer.unknownSourcesIntent()

    /** The release that was read last, so the notes can be shown offline. */
    suspend fun cachedRelease(): ReleaseInfo? = try {
        cache.load()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** When the cached release was read. */
    suspend fun cachedAt(): Long? = try {
        cache.savedAt()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Removes the files of earlier downloads. */
    fun clearDownloads() = downloader.clear()
}
