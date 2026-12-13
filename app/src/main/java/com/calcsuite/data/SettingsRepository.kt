package com.calcsuite.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.calcsuite.core.Num
import com.calcsuite.core.ThousandsSeparator
import com.calcsuite.expr.AngleMode
import com.calcsuite.ui.theme.Accent
import com.calcsuite.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Single DataStore shared by all repositories (one instance per process). */
val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "calcsuite")

/** Language key, shared by the repository and the pre-Activity one-shot read. */
private val KEY_LANGUAGE = stringPreferencesKey("language_tag")

/** Theme key, shared by the repository and the one combined startup read. */
private val KEY_THEME = stringPreferencesKey("theme_mode")

/**
 * The language and the theme, read from one DataStore snapshot.
 *
 * MainActivity used to make two separate blocking reads, each with its own
 * timeout, before Compose could start. One bounded read supplies both, and a
 * damaged or slow store falls back to the defaults for both at once.
 */
suspend fun readStartupSettings(context: Context): Pair<String, ThemeMode> = try {
    val prefs = context.applicationContext.appDataStore.data.first()
    AppLanguage.normalize(prefs[KEY_LANGUAGE]) to
        (prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.System)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppLanguage.DEFAULT.tag to ThemeMode.System
}

/**
 * One-shot read of the persisted language for MainActivity's attachBaseContext.
 * Deliberately top-level so it needs no AppContainer: only the application
 * Context and the same DataStore are required. Any store failure is bounded by
 * the caller's timeout and falls back to English here as well.
 */
suspend fun readLanguageTag(context: Context): String = try {
    AppLanguage.normalize(context.applicationContext.appDataStore.data.first()[KEY_LANGUAGE])
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppLanguage.DEFAULT.tag
}

/** Sentinel widget-button target for the built-in Calculator destination. */
const val WIDGET_TOOL_CALCULATOR_ID = "calc.main"

/** Default home-screen widget quick-button targets, left to right. */
val WIDGET_DEFAULT_BUTTONS: List<String> = listOf(WIDGET_TOOL_CALCULATOR_ID, "finance.tip", "finance.currency")

/** User-visible application settings. */
data class Settings(
    val themeMode: ThemeMode = ThemeMode.System,
    val angleMode: AngleMode = AngleMode.DEG,
    val precision: Int = Num.DEFAULT_PRECISION,
    val grouping: Boolean = true,
    val thousandsSeparator: ThousandsSeparator = ThousandsSeparator.DEFAULT,
    val haptics: Boolean = true,
    val dynamicColor: Boolean = false,
    /** Set once the welcome pages have been completed or skipped. */
    val onboardingComplete: Boolean = false,
    /** Opt in to one update check after onboarding on each app start. */
    val checkOnStart: Boolean = false,
    /** The accent colour, as the id of a preset or a hexadecimal value. */
    val accent: String = Accent.DEFAULT.encode(),
    /** The font id; stored as a string so no UI theme type is needed here. */
    val fontId: String = "system_sans",
    /** The language tag applied in MainActivity's attachBaseContext. */
    val languageTag: String = "en",
    /** Home-screen widget quick-button targets (tool ids or [WIDGET_TOOL_CALCULATOR_ID]). */
    val widgetButton1: String = WIDGET_DEFAULT_BUTTONS[0],
    val widgetButton2: String = WIDGET_DEFAULT_BUTTONS[1],
    val widgetButton3: String = WIDGET_DEFAULT_BUTTONS[2],
) {
    /** The three widget quick-button targets, left to right. */
    val widgetButtons: List<String> get() = listOf(widgetButton1, widgetButton2, widgetButton3)

    companion object {
        val DEFAULT = Settings()
    }
}

/** Outcome of a preference write, so callers can react to a full disk. */
sealed interface SettingsSaveResult {
    data object Saved : SettingsSaveResult
    data object Failed : SettingsSaveResult
}

class SettingsRepository(context: Context) {

    private val store = context.appDataStore
    private val _storageProblem = MutableStateFlow(false)

    /** True when a read or a write has failed; the UI shows a visible notice. */
    val storageProblem: StateFlow<Boolean> = _storageProblem.asStateFlow()

    val settings: Flow<Settings> = store.data.map { prefs ->
        Settings(
            themeMode = prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.System,
            angleMode = prefs[KEY_ANGLE]?.let { runCatching { AngleMode.valueOf(it) }.getOrNull() }
                ?: AngleMode.DEG,
            precision = Num.clampPrecision(prefs[KEY_PRECISION] ?: Num.DEFAULT_PRECISION),
            grouping = prefs[KEY_GROUPING] ?: true,
            thousandsSeparator = ThousandsSeparator.fromName(prefs[KEY_THOUSANDS]),
            haptics = prefs[KEY_HAPTICS] ?: true,
            dynamicColor = prefs[KEY_DYNAMIC] ?: false,
            onboardingComplete = prefs[KEY_ONBOARDING] ?: false,
            checkOnStart = prefs[KEY_CHECK_ON_START] ?: false,
            accent = prefs[KEY_ACCENT] ?: Accent.DEFAULT.encode(),
            fontId = prefs[KEY_FONT] ?: "system_sans",
            languageTag = AppLanguage.fromTag(prefs[KEY_LANGUAGE]).tag,
            widgetButton1 = sanitizeWidgetToolId(prefs[KEY_WIDGET_BUTTON_1], 0),
            widgetButton2 = sanitizeWidgetToolId(prefs[KEY_WIDGET_BUTTON_2], 1),
            widgetButton3 = sanitizeWidgetToolId(prefs[KEY_WIDGET_BUTTON_3], 2),
        )
    }.catch { e ->
        if (e is CancellationException) throw e
        _storageProblem.value = true
        emit(Settings.DEFAULT)
    }

    val favorites: Flow<Set<String>> = store.data.map { prefs ->
        // An old tool id is mapped to the one in force now, so a tool that has
        // been renamed is never listed twice.
        (prefs[KEY_FAVORITES] ?: emptySet())
            .map { ToolRegistry.canonicalId(it) }
            .toSet()
    }.catch { e ->
        if (e is CancellationException) throw e
        _storageProblem.value = true
        emit(emptySet())
    }

    val recents: Flow<List<String>> = store.data.map { prefs ->
        val stored = prefs[KEY_RECENTS]?.split("|")?.filter { it.isNotEmpty() } ?: emptyList()
        stored.map { ToolRegistry.canonicalId(it) }.distinct()
    }.catch { e ->
        if (e is CancellationException) throw e
        _storageProblem.value = true
        emit(emptyList())
    }

    /**
     * A write that can fail visibly instead of terminating the caller's
     * coroutine. Cancellation is never swallowed: only storage failures are
     * reported as [SettingsSaveResult.Failed].
     */
    private suspend fun editSafely(block: (MutablePreferences) -> Unit): SettingsSaveResult =
        try {
            store.edit { prefs -> block(prefs) }
            _storageProblem.value = false
            SettingsSaveResult.Saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _storageProblem.value = true
            SettingsSaveResult.Failed
        }

    suspend fun setThemeMode(mode: ThemeMode) = editSafely { it[KEY_THEME] = mode.name }
    suspend fun setAngleMode(mode: AngleMode) = editSafely { it[KEY_ANGLE] = mode.name }
    suspend fun setPrecision(value: Int) =
        editSafely { it[KEY_PRECISION] = Num.clampPrecision(value) }
    suspend fun setGrouping(value: Boolean) = editSafely { it[KEY_GROUPING] = value }
    suspend fun setThousandsSeparator(value: ThousandsSeparator) =
        editSafely { it[KEY_THOUSANDS] = value.name }

    suspend fun setHaptics(value: Boolean) = editSafely { it[KEY_HAPTICS] = value }
    suspend fun setDynamicColor(value: Boolean) = editSafely { it[KEY_DYNAMIC] = value }

    /** Called when onboarding is finished or skipped, so it never shows again. */
    suspend fun setOnboardingComplete(value: Boolean = true) =
        editSafely { it[KEY_ONBOARDING] = value }

    /** Opts in or out of the update check that runs after onboarding on start. */
    suspend fun setCheckOnStart(value: Boolean) =
        editSafely { it[KEY_CHECK_ON_START] = value }

    /** Stores the accent colour: the id of a preset or a hexadecimal value. */
    suspend fun setAccent(accent: String) = editSafely { it[KEY_ACCENT] = accent }

    /** Stores the font id; unknown ids fall back to the default when read. */
    suspend fun setFont(id: String) = editSafely { it[KEY_FONT] = id }

    /** Stores a canonical language tag; unknown tags fall back to English. */
    suspend fun setLanguage(tag: String) =
        editSafely { it[KEY_LANGUAGE] = AppLanguage.normalize(tag) }

    /** Stores one home-screen widget quick-button target (index 0..2). */
    suspend fun setWidgetButton(index: Int, toolId: String) = editSafely { prefs ->
        val key = when (index) {
            0 -> KEY_WIDGET_BUTTON_1
            1 -> KEY_WIDGET_BUTTON_2
            else -> KEY_WIDGET_BUTTON_3
        }
        prefs[key] = sanitizeWidgetToolId(toolId, index.coerceIn(0, 2))
    }

    suspend fun toggleFavorite(toolId: String) = editSafely { prefs ->
        val canonical = ToolRegistry.canonicalId(toolId)
        val current = (prefs[KEY_FAVORITES] ?: emptySet())
            .map { ToolRegistry.canonicalId(it) }
            .toSet()
        prefs[KEY_FAVORITES] =
            if (canonical in current) current - canonical else current + canonical
    }

    /** Adds a tool to the front of the recent list (most recent first, max 8). */
    suspend fun markRecent(toolId: String) = editSafely { prefs ->
        val canonical = ToolRegistry.canonicalId(toolId)
        val current = (prefs[KEY_RECENTS]?.split("|")?.filter { it.isNotEmpty() } ?: emptyList())
            .map { ToolRegistry.canonicalId(it) }
        val updated = (listOf(canonical) + current.filter { it != canonical }).take(8)
        prefs[KEY_RECENTS] = updated.joinToString("|")
    }

    /** Backup restore: replaces favourites with the given ids, sanitised. */
    suspend fun replaceFavorites(ids: Collection<String>) = editSafely { prefs ->
        prefs[KEY_FAVORITES] = ids
            .map { ToolRegistry.canonicalId(it) }
            .filter { ToolRegistry.byId(it) != null }
            .toSet()
    }

    /** Backup restore: replaces recents (most-recent-first, max 8), sanitised. */
    suspend fun replaceRecents(ids: List<String>) = editSafely { prefs ->
        val cleaned = ids
            .map { ToolRegistry.canonicalId(it) }
            .filter { ToolRegistry.byId(it) != null }
            .distinct()
            .take(8)
        prefs[KEY_RECENTS] = cleaned.joinToString("|")
    }

    private companion object {
        /** Maps a stored widget target to a live tool id or the slot default. */
        fun sanitizeWidgetToolId(toolId: String?, index: Int): String {
            val fallback = WIDGET_DEFAULT_BUTTONS[index.coerceIn(0, 2)]
            if (toolId.isNullOrBlank()) return fallback
            if (toolId == WIDGET_TOOL_CALCULATOR_ID) return toolId
            val canonical = ToolRegistry.canonicalId(toolId)
            return if (ToolRegistry.byId(canonical) != null) canonical else fallback
        }

        val KEY_ANGLE = stringPreferencesKey("angle_mode")
        val KEY_PRECISION = intPreferencesKey("precision")
        val KEY_GROUPING = booleanPreferencesKey("grouping")
        val KEY_THOUSANDS = stringPreferencesKey("thousands_separator")
        val KEY_HAPTICS = booleanPreferencesKey("haptics")
        val KEY_DYNAMIC = booleanPreferencesKey("dynamic_color")
        val KEY_ONBOARDING = booleanPreferencesKey("onboarding_complete")
        val KEY_CHECK_ON_START = booleanPreferencesKey("check_on_start")
        val KEY_ACCENT = stringPreferencesKey("accent")
        val KEY_FONT = stringPreferencesKey("font_id")
        val KEY_FAVORITES = stringSetPreferencesKey("favorites")
        val KEY_RECENTS = stringPreferencesKey("recents")
        val KEY_WIDGET_BUTTON_1 = stringPreferencesKey("widget_button_1")
        val KEY_WIDGET_BUTTON_2 = stringPreferencesKey("widget_button_2")
        val KEY_WIDGET_BUTTON_3 = stringPreferencesKey("widget_button_3")
    }
}
