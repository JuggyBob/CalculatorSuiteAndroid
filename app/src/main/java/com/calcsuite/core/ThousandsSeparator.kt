package com.calcsuite.core

import androidx.annotation.StringRes
import com.calcsuite.R

/**
 * Preferred thousands separator for numbers shown on screen.
 *
 * This is a *display* preference only. Parsing is deliberately kept separate:
 * [Num.parseOrNull] keeps accepting `.`, `,`, `'` and every kind of space as
 * grouping separators no matter which option is selected here, so changing this
 * setting can never reinterpret a mathematical input. The decimal separator is
 * not configurable and always follows the device locale.
 *
 * [Locale] (null [glyph]) keeps the historic behaviour of deriving the separator
 * from the locale, so existing users see no change until they opt in.
 */
enum class ThousandsSeparator(
    /** The separator to insert, or null to derive it from the locale. */
    val glyph: String?,
    /** Display name, resolved in Compose so it follows the device language. */
    @StringRes val labelRes: Int,
) {
    /** Keep the locale-derived separator, so nothing changes until you opt in. */
    Locale(null, R.string.sep_auto),
    Comma(",", R.string.sep_comma),
    Period(".", R.string.sep_period),
    /** A no-break space, so a grouped number never wraps mid-value. */
    Space("\u00A0", R.string.sep_space),
    Apostrophe("'", R.string.sep_apostrophe),
    ;

    /**
     * The separator to actually use for a locale whose decimal mark is [decimal].
     *
     * An explicit glyph equal to [decimal] falls back to the locale grouping:
     * using it would produce text such as `1.234.567.891` (US locale, period
     * grouping) that re-parses as a grouped integer, silently changing the
     * value (slice 01 finding 1).
     */
    fun resolve(decimal: Char): Char {
        val explicit = glyph?.firstOrNull()
        if (explicit != null && explicit != decimal) return explicit
        return if (decimal == ',') ' ' else ','
    }

    companion object {
        val DEFAULT = Locale

        fun fromName(name: String?): ThousandsSeparator =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
