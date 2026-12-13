package com.calcsuite.core

import kotlin.math.abs

/**
 * Formats a number the way the app's result panels do: whole numbers without
 * a decimal point, and at most ten decimals with the trailing zeros removed.
 *
 * It is deliberately independent of the locale and of the display
 * preferences, because it is used for mathematical output rather than for a
 * user-facing value. Magnitudes outside the plain range delegate to
 * [Num.format] so tiny non-zero values stay visible (never "-0"/"0") and
 * huge values use scientific notation instead of a hundreds-of-digits
 * plain expansion (slice 01 findings 10/11).
 */
fun formatNumber(value: Double): String {
    if (value.isNaN()) return "NaN"
    if (value.isInfinite()) return if (value > 0) "∞" else "−∞"
    if (value == 0.0) return "0"
    val magnitude = abs(value)
    if (magnitude >= 1e15 || magnitude < 1e-4) return Num.format(value)
    if (value == kotlin.math.floor(value)) {
        return value.toLong().toString()
    }
    var s = String.format(java.util.Locale.ROOT, "%.10f", value)
    s = s.trimEnd('0').trimEnd('.')
    return if (s.isEmpty() || s == "-" || s == "-0") "0" else s
}
