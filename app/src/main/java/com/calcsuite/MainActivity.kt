package com.calcsuite

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.LocaleList
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.calcsuite.data.AppLanguage
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.calcsuite.data.Settings
import com.calcsuite.data.appDataStore
import com.calcsuite.data.readStartupSettings
import com.calcsuite.ui.CalcSuiteApp
import com.calcsuite.ui.LocalApp
import com.calcsuite.ui.theme.AmoledBackground
import com.calcsuite.ui.theme.applyAppNightMode
import com.calcsuite.ui.theme.DarkBackground
import com.calcsuite.ui.theme.LightBackground
import com.calcsuite.ui.theme.ThemeMode
import com.calcsuite.ui.theme.windowDarkFor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {

    /** The theme from the one bounded startup read, reused in onCreate. */
    private var startupTheme: ThemeMode = ThemeMode.System

    /**
     * Theme-bearing settings from the same bounded startup read (22-5):
     * theme mode, dynamic colour, accent and font. Passed to CalcSuiteApp as
     * its initial settings so the first painted frame already uses the saved
     * theme instead of Settings.DEFAULT until the DataStore flow emits.
     * CalcSuiteApp only reads this until the loaded flow takes over (with
     * the same values), so there is no write-back and no recomposition loop.
     */
    private var startupSettings: Settings = Settings.DEFAULT

    /** The latest theme mode from the settings collector (22-10). */
    private var currentThemeMode: ThemeMode = ThemeMode.System

    /**
     * Apply the saved language before the first view or composition is created,
     * so every string and format follows it on the very first frame too. Both
     * startup preferences come from one bounded DataStore read; this replaces
     * two separate blocking reads and gives both the same fallback.
     */
    override fun attachBaseContext(newBase: Context) {
        val initial = try {
            runBlocking {
                withTimeoutOrNull(300L) {
                    val (tag, theme) = readStartupSettings(newBase)
                    // 22-5: extend the same bounded startup window to the
                    // other theme-bearing prefs (accent/font/dynamic). The
                    // DataStore singleton serves this from the snapshot the
                    // read above just loaded; raw stored strings are safe to
                    // seed because Accent.decode / AppFonts.find fall back
                    // on unknown values exactly as the loaded flow does.
                    val (accent, fontId, dynamic) = readStartupThemeExtras(newBase)
                    StartupSnapshot(tag, theme, accent, fontId, dynamic)
                }
            } ?: StartupSnapshot.defaults()
        } catch (e: Exception) {
            StartupSnapshot.defaults()
        }
        startupTheme = initial.themeMode
        startupSettings = Settings.DEFAULT.copy(
            themeMode = initial.themeMode,
            dynamicColor = initial.dynamicColor,
            accent = initial.accent,
            fontId = initial.fontId,
            languageTag = initial.tag,
        )
        val tag = initial.tag

        val base = if (tag in AppLanguage.SUPPORTED_TAGS) {
            try {
                val config = Configuration(newBase.resources.configuration)
                val locale = Locale.forLanguageTag(tag)
                config.setLocales(LocaleList(locale))
                Locale.setDefault(locale)
                newBase.createConfigurationContext(config)
            } catch (e: Exception) {
                newBase
            }
        } else {
            newBase
        }
        super.attachBaseContext(base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Portrait only, for every destination: the welcome pages, the main menu,
        // search, settings, every tool and every fullscreen calculator. The
        // manifest declares it too; setting it here as well means a stray
        // requestedOrientation from a dialog or library cannot unlock landscape.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        val container = (application as CalculatorApp).container

        // Set the window background synchronously before the first frame to
        // avoid a white (or dark-grey, for AMOLED) flash. The theme was already
        // read together with the language in attachBaseContext, so this does
        // not block startup a second time. The stored AMOLED theme still paints
        // black even while the system is in light mode.
        val savedMode = startupTheme
        currentThemeMode = savedMode

        // Apply the saved choice at the app level once too: the system draws
        // the starting window before the process exists, so this makes the
        // *next* cold start's splash dark for Dark/Amoled (and day for Light),
        // whatever the device setting is. The platform can recreate the
        // Activity once when the night mode changes; the guard, together with
        // the helper's unchanged-value check, keeps that from repeating.
        // 22-9c: latch the once-per-process guard only after a successful
        // (or platform no-op) apply, so a failed startup write is retried
        // on the next recreation instead of for the whole process.
        if (!nightModeApplied && applyAppNightMode(this, savedMode)) {
            nightModeApplied = true
        }

        val initialDark = windowDarkFor(savedMode, systemIsDark(resources.configuration))
        val initialAmoled = savedMode == ThemeMode.Amoled
        window.setBackgroundDrawable(ColorDrawable(windowBackgroundArgb(initialDark, initialAmoled)))

        // Centralised system-bar appearance + window background. These are derived
        // from the chosen theme mode so the OS shells match the app theme, and the
        // system bars are kept hidden everywhere in the app.
        lifecycleScope.launch {
            container.settings.settings.map { it.themeMode }.distinctUntilChanged().collect { mode ->
                currentThemeMode = mode
                applyWindowChrome(mode)
            }
        }

        setContent {
            CompositionLocalProvider(LocalApp provides container) {
                // The theme is applied inside CalcSuiteApp, so the opaque
                // background is provided there too. Putting a Surface here
                // would read MaterialTheme *outside* CalcSuiteTheme and would
                // therefore always use the default (light) baseline scheme,
                // showing through wherever a screen is transparent.
                // 22-5: seed from the bounded startup read (theme/accent/font/
                // dynamic) instead of DEFAULT, so no light/default frame paints
                // before the DataStore flow's first emission.
                CalcSuiteApp(container = container, initialSettings = startupSettings)
            }
        }
    }

    /**
     * Window background + system-bar appearance for [mode] (22-10). Shared by
     * the settings collector and onConfigurationChanged: under ThemeMode.System
     * a device light/dark toggle while running never re-emits themeMode, so
     * the collector alone left stale window/bar colours.
     */
    private fun applyWindowChrome(mode: ThemeMode, config: Configuration = resources.configuration) {
        val dark = windowDarkFor(mode, systemIsDark(config))
        window.setBackgroundDrawable(
            ColorDrawable(windowBackgroundArgb(dark, mode == ThemeMode.Amoled)),
        )
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The manifest handles uiMode without recreation; only System mode
        // can change/dark-flip from a configuration change.
        if (currentThemeMode == ThemeMode.System) {
            applyWindowChrome(currentThemeMode, newConfig)
        }
    }

    companion object {
        /** One app-level night-mode write per process, even across a recreate. */
        private var nightModeApplied = false
    }
}

/** The system's current light/dark preference for [config]. */
private fun systemIsDark(config: Configuration): Boolean =
    (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

/** One bounded startup snapshot: language/theme plus theme extras (22-5). */
private data class StartupSnapshot(
    val tag: String,
    val themeMode: ThemeMode,
    val accent: String,
    val fontId: String,
    val dynamicColor: Boolean,
) {
    companion object {
        fun defaults(): StartupSnapshot = StartupSnapshot(
            tag = AppLanguage.DEFAULT.tag,
            themeMode = ThemeMode.System,
            accent = Settings.DEFAULT.accent,
            fontId = Settings.DEFAULT.fontId,
            dynamicColor = Settings.DEFAULT.dynamicColor,
        )
    }
}

// Preference keys for the startup extras read. These string names must match
// SettingsRepository's KEY_ACCENT / KEY_FONT / KEY_DYNAMIC; the values are
// stored raw and interpreted by the same decode/find fallbacks as the flow.
private val KEY_STARTUP_ACCENT = stringPreferencesKey("accent")
private val KEY_STARTUP_FONT = stringPreferencesKey("font_id")
private val KEY_STARTUP_DYNAMIC = booleanPreferencesKey("dynamic_color")

/**
 * Accent/font/dynamic-colour from one DataStore snapshot, for seeding the
 * first frame (22-5). Any failure falls back to the Settings defaults,
 * matching the bounded startup read's behaviour for language/theme.
 */
private suspend fun readStartupThemeExtras(
    context: Context,
): Triple<String, String, Boolean> = try {
    val prefs = context.applicationContext.appDataStore.data.first()
    Triple(
        prefs[KEY_STARTUP_ACCENT] ?: Settings.DEFAULT.accent,
        prefs[KEY_STARTUP_FONT] ?: Settings.DEFAULT.fontId,
        prefs[KEY_STARTUP_DYNAMIC] ?: Settings.DEFAULT.dynamicColor,
    )
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Triple(Settings.DEFAULT.accent, Settings.DEFAULT.fontId, Settings.DEFAULT.dynamicColor)
}

/** The opaque window colour, shared by the first frame and the theme flow. */
private fun windowBackgroundArgb(dark: Boolean, amoled: Boolean): Int {
    val colour = when {
        amoled -> AmoledBackground
        dark -> DarkBackground
        else -> LightBackground
    }
    return colour.toArgb()
}
