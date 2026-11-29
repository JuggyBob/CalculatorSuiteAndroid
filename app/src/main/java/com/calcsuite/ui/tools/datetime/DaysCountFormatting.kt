package com.calcsuite.ui.tools.datetime

/**
 * Pure seam for the "total days" plural shared by the Age and Interval screens.
 *
 * `R.plurals.tools_misc_days_count` formats its placeholder with `%1$d`, so the
 * format argument must be an integer. Passing a preformatted number (a String)
 * makes `Resources.getQuantityString` throw
 * `IllegalFormatConversionException: d != java.lang.String`, which crashes the
 * app as soon as a complete date pair produces a result. The quantity and the
 * format argument are therefore the same integer.
 */
internal object DaysCountFormatting {
    fun argument(totalDays: Long): Int = totalDays.toInt()
}
