package com.calcsuite.engine.electrical

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import java.math.BigDecimal

/** Shared finite-range checks for the Double-based electrical calculators. */
internal object ElectricalMath {

    /** Converts every input, or returns null when a value leaves Double range. */
    fun finiteDoubles(values: List<BigDecimal>): List<Double>? {
        val converted = values.map { it.toDouble() }
        return if (converted.all { it.isFinite() }) converted else null
    }

    fun allFinite(vararg values: Double): Boolean = values.all { it.isFinite() }

    fun inputError(): CalcResult<Nothing> = errLocalized(
        ErrorKind.InvalidInput,
        "The values must be finite numbers.",
        EngineErrorKeysElectrical.CALCULATORS_FINITE_NUMBERS,
    )

    fun overflowError(): CalcResult<Nothing> = errLocalized(
        ErrorKind.Overflow,
        "The values must be finite numbers.",
        EngineErrorKeysElectrical.CALCULATORS_FINITE_NUMBERS,
    )
}
