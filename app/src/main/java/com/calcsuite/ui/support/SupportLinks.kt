package com.calcsuite.ui.support

import android.content.Context
import android.content.Intent
import android.net.Uri

/** The one main-channel address this app is allowed to open. */
const val MAIN_CHANNEL_URL = "https://youtube.com/@juggybob"

/** The one coding-channel address this app is allowed to open. */
const val CODING_CHANNEL_URL = "https://youtube.com/@juggycode"

/** The one GitHub repository address this app is allowed to open. */
const val GITHUB_REPO_URL = "https://github.com/JuggyBob/CalculatorSuiteAndroid"

/**
 * True only for the three exact addresses above, after trimming surrounding
 * whitespace.
 *
 * The comparison is case-sensitive and literal: http, a `www` host, short
 * links, other channels, added queries, fragments, trailing slashes and non-web
 * schemes all fail. Nothing derived from untrusted text is ever accepted.
 */
fun isAllowedSupportUrl(url: String): Boolean {
    val candidate = url.trim()
    return candidate == MAIN_CHANNEL_URL ||
        candidate == CODING_CHANNEL_URL ||
        candidate == GITHUB_REPO_URL
}

/**
 * Opens an allow-listed address with an explicit ACTION_VIEW intent, so it goes
 * to the device's default browser and never to an in-app browser view.
 *
 * @return false when the address is not allow-listed or no activity can handle
 *   the intent; the caller can then simply ignore the tap.
 */
fun openSupportUrl(context: Context, url: String): Boolean {
    if (!isAllowedSupportUrl(url)) return false
    return try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        )
        true
    } catch (_: Exception) {
        false
    }
}
