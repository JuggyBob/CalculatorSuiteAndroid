package com.calcsuite.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.jvm.Volatile

/**
 * The app-level night mode to request, without Android types so the mapping
 * from [ThemeMode] can be tested on the JVM.
 */
internal enum class AppNightMode { Auto, No, Yes }

/**
 * The last mode this process sent to the platform. UiModeManager has a setter
 * but no public getter, so idempotence is tracked here instead. Process-local
 * state: null until the first write, reset by a new process, and deliberately
 * kept across Activity recreations so a night-mode change cannot repeat.
 */
@Volatile
private var lastApplied: AppNightMode? = null

/** The pure mapping from the user's theme choice to the night mode to request. */
internal fun appNightModeFor(mode: ThemeMode): AppNightMode = when (mode) {
    ThemeMode.System -> AppNightMode.Auto
    ThemeMode.Light -> AppNightMode.No
    ThemeMode.Dark, ThemeMode.Amoled -> AppNightMode.Yes
}

/**
 * Whether the window chrome (background + system-bar appearance) should be
 * dark for [mode] given the system is currently dark ([systemDark]).
 * Pure so MainActivity's window updates can be asserted on the JVM.
 */
internal fun windowDarkFor(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.System -> systemDark
    ThemeMode.Light -> false
    ThemeMode.Dark, ThemeMode.Amoled -> true
}

/**
 * Makes the system's launch window follow the app's theme rather than only
 * the device's: on Android 12 (API 31) and above the app-level night mode
 * decides which `values-night` theme is used for the starting window, so a
 * saved Dark or Amoled theme is dark even while the system is in light mode.
 * Light stays day, and System follows the device again.
 *
 * Below API 31 (22-9b, honestly): `setApplicationNightMode` does not exist,
 * so this cannot force the starting window's polarity. The launch window
 * follows the system DayNight configuration — a saved Dark theme on a
 * light-mode system shows a light starting window until
 * MainActivity.onCreate synchronously repaints the window drawable to the
 * Dark/AMOLED colour. That first-frame repaint is already covered; only
 * the pre-Activity starting window differs, and there is no platform fix
 * on API 26-30 beyond it.
 *
 * A change may recreate the hosting Activity once. Call this only when the
 * theme is chosen and once at startup — never on every recomposition.
 *
 * @return true when the desired mode is in effect, already applied, or
 * cannot be applied on this API level (pre-31: nothing to retry); false
 * only when the platform write failed or was unavailable, so a caller
 * guarding a once-per-process startup write can retry instead of
 * latching a failure for the whole process (22-9c). Existing callers that
 * ignore the result are unaffected.
 */
fun applyAppNightMode(context: Context, mode: ThemeMode): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val target = appNightModeFor(mode)
    // Writing the same value again can trigger a needless configuration
    // change, so only a real change reaches the platform.
    if (lastApplied == target) return true
    val manager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        ?: return false
    // A platform failure must never stop the app from starting or changing a
    // setting; the in-app theme still applies. Only a successful write is
    // remembered, so a failure can be retried.
    return runCatching { applyNightMode(manager, target) }
        .fold(
            onSuccess = {
                lastApplied = target
                true
            },
            onFailure = { false },
        )
}

@RequiresApi(Build.VERSION_CODES.S)
private fun applyNightMode(manager: UiModeManager, choice: AppNightMode) {
    val platformMode = when (choice) {
        AppNightMode.Auto -> UiModeManager.MODE_NIGHT_AUTO
        AppNightMode.No -> UiModeManager.MODE_NIGHT_NO
        AppNightMode.Yes -> UiModeManager.MODE_NIGHT_YES
    }
    manager.setApplicationNightMode(platformMode)
}
