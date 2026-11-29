package com.calcsuite.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R

/**
 * Resolves the plain-English exception messages produced by the updater layer
 * at the render seam in [UpdateUi]. The updater classes stay pure Kotlin (they
 * are used from JVM-facing code and tests), so their canonical English text is
 * mapped here instead of being changed there. An unmapped message is returned
 * unchanged, which keeps third-party or future messages readable.
 */
internal object UpdateMessages {
    const val RELEASE_ADDRESS = "The release came from an unexpected address."
    const val NO_RELEASE = "There is no published release yet."
    const val RATE_LIMITED =
        "GitHub is asking for fewer requests just now. Try again in a little while."
    const val RELEASE_UNREADABLE = "The information about the newest release could not be read."
    const val NO_CONNECTION = "There is no connection to the internet."
    const val GITHUB_TIMEOUT = "GitHub did not answer in time."
    const val NEWEST_UNREADABLE = "The newest release could not be read."
    const val RELEASE_TOO_LARGE = "The information about the newest release is too large."
    const val RELEASE_VERSION_UNREADABLE =
        "The version of the newest release could not be read. Open the release page to see it."

    const val DOWNLOAD_HOST = "The download does not come from GitHub."
    const val DOWNLOAD_REDIRECT = "The download was redirected away from GitHub."
    const val DOWNLOAD_TOO_LARGE = "The download is too large to save on this phone."
    const val DOWNLOAD_CANCELLED = "The download was cancelled."
    const val DOWNLOAD_EMPTY = "The download produced an empty file."
    const val DOWNLOAD_CUT_SHORT = "The download was cut short. Try again."
    const val DIGEST_UNREADABLE = "The digest of the release could not be read."
    const val DIGEST_UNSUPPORTED = "The digest of the release uses an unsupported algorithm."
    const val DOWNLOAD_UNVERIFIABLE = "The download could not be checked."
    const val DIGEST_MISMATCH =
        "The download does not match the digest of the release. It was not saved."
    const val REPLACE_FAILED = "The old download could not be replaced."
    const val SAVE_FAILED = "The download could not be saved."
    const val DOWNLOAD_FAILED_RETRY = "The download failed. Try again."
    const val DOWNLOAD_FAILED = "The download failed."
    const val DOWNLOAD_TIMEOUT = "The download timed out."

    const val PACKAGE_UNREADABLE = "The downloaded package could not be read."
    const val SIGNATURE_UNREADABLE = "The signature of the downloaded package could not be read."
}

private val GITHUB_STATUS = Regex("""GitHub could not be reached \(it answered with (\d+)\)\.""")
private val DOWNLOAD_STATUS =
    Regex("""The download could not be started \(the server answered with (\d+)\)\.""")

/** The update status line / failure text, with canonical exception text localized. */
@Composable
internal fun localizedUpdateMessage(message: String): String {
    val githubStatus = GITHUB_STATUS.matchEntire(message)?.groupValues?.get(1)
    if (githubStatus != null) {
        return stringResource(R.string.update_error_github_status, githubStatus)
    }
    val downloadStatus = DOWNLOAD_STATUS.matchEntire(message)?.groupValues?.get(1)
    if (downloadStatus != null) {
        return stringResource(R.string.update_error_download_status, downloadStatus)
    }
    return when (message) {
        UpdateMessages.RELEASE_ADDRESS -> stringResource(R.string.update_error_release_address)
        UpdateMessages.NO_RELEASE -> stringResource(R.string.update_error_no_release)
        UpdateMessages.RATE_LIMITED -> stringResource(R.string.update_error_rate_limited)
        UpdateMessages.RELEASE_UNREADABLE -> stringResource(R.string.update_error_release_unreadable)
        UpdateMessages.NO_CONNECTION -> stringResource(R.string.update_error_no_connection)
        UpdateMessages.GITHUB_TIMEOUT -> stringResource(R.string.update_error_github_timeout)
        UpdateMessages.NEWEST_UNREADABLE -> stringResource(R.string.update_error_newest_unreadable)
        UpdateMessages.RELEASE_TOO_LARGE -> stringResource(R.string.update_error_release_too_large)
        UpdateMessages.RELEASE_VERSION_UNREADABLE ->
            stringResource(R.string.update_error_release_version_unreadable)

        UpdateMessages.DOWNLOAD_HOST -> stringResource(R.string.update_error_download_host)
        UpdateMessages.DOWNLOAD_REDIRECT -> stringResource(R.string.update_error_download_redirect)
        UpdateMessages.DOWNLOAD_TOO_LARGE -> stringResource(R.string.update_error_download_too_large)
        UpdateMessages.DOWNLOAD_CANCELLED -> stringResource(R.string.update_error_download_cancelled)
        UpdateMessages.DOWNLOAD_EMPTY -> stringResource(R.string.update_error_download_empty)
        UpdateMessages.DOWNLOAD_CUT_SHORT -> stringResource(R.string.update_error_download_cut_short)
        UpdateMessages.DIGEST_UNREADABLE -> stringResource(R.string.update_error_digest_unreadable)
        UpdateMessages.DIGEST_UNSUPPORTED -> stringResource(R.string.update_error_digest_unsupported)
        UpdateMessages.DOWNLOAD_UNVERIFIABLE ->
            stringResource(R.string.update_error_download_unverifiable)
        UpdateMessages.DIGEST_MISMATCH -> stringResource(R.string.update_error_digest_mismatch)
        UpdateMessages.REPLACE_FAILED -> stringResource(R.string.update_error_replace_failed)
        UpdateMessages.SAVE_FAILED -> stringResource(R.string.update_error_save_failed)
        UpdateMessages.DOWNLOAD_FAILED_RETRY ->
            stringResource(R.string.update_error_download_failed_retry)
        UpdateMessages.DOWNLOAD_FAILED -> stringResource(R.string.update_download_failed)
        UpdateMessages.DOWNLOAD_TIMEOUT -> stringResource(R.string.update_error_download_timeout)

        UpdateMessages.PACKAGE_UNREADABLE -> stringResource(R.string.update_error_package_unreadable)
        UpdateMessages.SIGNATURE_UNREADABLE ->
            stringResource(R.string.update_error_signature_unreadable)

        else -> message
    }
}
