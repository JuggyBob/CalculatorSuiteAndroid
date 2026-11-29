package com.calcsuite.ui.tools.calculus

import com.calcsuite.core.Num

/**
 * Pure parsing helpers shared by the numeric fields of the calculus tools.
 *
 * Every helper returns `null` when the text is not a valid, finite number.
 * Callers must show a validation error and must not start a calculation: a
 * malformed field must never be quietly replaced by zero (or by a default),
 * which would make the displayed answer belong to a different problem.
 *
 * No Android or Compose types are used here, so the rules are unit-tested on
 * the JVM.
 */
object CalculusInputValidation {

    /** A practical cap on a pasted list before any of its tokens is allocated. */
    const val MAX_LIST_TEXT_LENGTH = 100_000

    /** A required finite decimal, or null when the field cannot be read. */
    fun finiteDouble(text: String): Double? {
        // Num accepts both decimal marks, so a pasted "1,5" keeps its value
        // instead of silently becoming 1.5's integer part or being rejected.
        val value = Num.parseOrNull(text)?.toDouble() ?: return null
        return if (value.isFinite()) value else null
    }

    /** A required integer in [min]..[max], or null when it is out of range. */
    fun boundedInt(text: String, min: Int, max: Int): Int? {
        val value = text.trim().toIntOrNull() ?: return null
        return if (value in min..max) value else null
    }

    /**
     * A comma-separated list of finite decimals, or null when the list is empty
     * or any one token is not a finite number.
     */
    fun finiteDoubleList(text: String): List<Double>? {
        if (text.length > MAX_LIST_TEXT_LENGTH) return null
        val parts = text.split(',')
        if (parts.isEmpty()) return null
        val values = ArrayList<Double>(parts.size)
        for (part in parts) {
            values.add(finiteDouble(part) ?: return null)
        }
        return values
    }

    /**
     * A comma-separated list of coordinate pairs. Returns null when a token is
     * invalid or the list has an odd number of values, so no trailing value is
     * silently dropped.
     */
    fun finiteDoublePairs(text: String): List<DoubleArray>? {
        val values = finiteDoubleList(text) ?: return null
        if (values.size % 2 != 0) return null
        return values.chunked(2) { pair -> doubleArrayOf(pair[0], pair[1]) }
    }
}
