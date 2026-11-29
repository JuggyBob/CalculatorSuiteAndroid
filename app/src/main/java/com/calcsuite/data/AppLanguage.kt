package com.calcsuite.data

import java.util.Locale

/**
 * The languages CalcSuite supports, with the values that are safe to persist.
 *
 * This type is deliberately pure Kotlin: it is used by JVM unit tests, by the
 * DataStore repository and by [com.calcsuite.MainActivity] before Compose (or
 * even the Application container) is involved. No Android or Compose types.
 */
enum class AppLanguage(
    /** Stable language tag stored in DataStore. */
    val tag: String,
    /** Name shown in the picker, written in the language itself. */
    val displayName: String,
    /** Emoji flag shown next to the name. */
    val flag: String,
) {
    ENGLISH("en", "English", "🇬🇧"),
    ITALIAN("it", "Italiano", "🇮🇹"),
    FRENCH("fr", "Français", "🇫🇷"),
    GERMAN("de", "Deutsch", "🇩🇪"),
    CHINESE("zh", "中文", "🇨🇳"),
    JAPANESE("ja", "日本語", "🇯🇵"),
    RUSSIAN("ru", "Русский", "🇷🇺");

    companion object {
        val DEFAULT: AppLanguage = ENGLISH

        /** The seven selectable languages, in picker order. */
        val SUPPORTED: List<AppLanguage> = entries.toList()

        /** The same seven, as the tags that are written to DataStore. */
        val SUPPORTED_TAGS: List<String> = SUPPORTED.map { it.tag }

        /**
         * Canonicalises a stored or incoming tag to one of [SUPPORTED_TAGS].
         * Regional/script variants collapse to their primary subtag, so both
         * `zh-Hans` and `zh-CN` become `zh`. Anything unknown becomes [DEFAULT].
         */
        fun normalize(tag: String?): String {
            if (tag.isNullOrBlank()) return DEFAULT.tag
            val primary = tag.trim().substringBefore('-').lowercase(Locale.ROOT)
            return if (primary in SUPPORTED_TAGS) primary else DEFAULT.tag
        }

        /** Tolerant lookup: unknown, blank or regional tags fall back to English. */
        fun fromTag(tag: String?): AppLanguage =
            SUPPORTED.firstOrNull { it.tag == normalize(tag) } ?: DEFAULT
    }
}
