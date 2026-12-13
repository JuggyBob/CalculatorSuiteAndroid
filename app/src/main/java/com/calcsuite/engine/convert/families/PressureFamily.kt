package com.calcsuite.engine.convert.families

import com.calcsuite.engine.convert.UnitFamily
import com.calcsuite.engine.convert.UnitFamily.Companion.CTX
import com.calcsuite.engine.convert.bd
import com.calcsuite.engine.convert.linear
import java.math.BigDecimal

/**
 * Pressure. Base unit: pascal.
 *
 * - 1 bar = 100 000 Pa and 1 mbar = 100 Pa.
 * - 1 atm = 101 325 Pa exactly (definition of the standard atmosphere).
 * - 1 torr = 1/760 atm = 101325/760 = 133.32236842105263… Pa exactly.
 *   The conventional millimetre of mercury is a slightly different unit:
 *   1 mmHg = 133.322387415 Pa exactly (conventional value), larger than the
 *   torr by a relative 1.4×10⁻⁷, so 760 mmHg is not exactly 1 atm.
 * - 1 inHg (conventional) = 25.4 mmHg = 3386.388640341 Pa.
 * - 1 psi = 1 lbf / in² = 4.4482216152605 / 0.0254² Pa, computed at working
 *   precision (6894.7572931683613367… Pa).
 */
private val TORR = bd("101325").divide(bd("760"), CTX)
private val MMHG = bd("133.322387415")
private val PSI = bd("4.4482216152605").divide(bd("0.0254").multiply(bd("0.0254"), CTX), CTX)
private val INHG = MMHG.multiply(bd("25.4"), CTX)

val PressureFamily = UnitFamily(
    id = "pressure",
    name = "Pressure",
    baseUnitId = "Pa",
    units = listOf(
        linear("Pa", "Pascals", "Pa", bd("1"), "Metric (SI)"),
        linear("hPa", "Hectopascals", "hPa", bd("100"), "Metric (SI)"),
        linear("kPa", "Kilopascals", "kPa", bd("1000"), "Metric (SI)"),
        linear("MPa", "Megapascals", "MPa", bd("1000000"), "Metric (SI)"),
        linear("bar", "Bar", "bar", bd("100000"), "Metric (SI)"),
        linear("mbar", "Millibar", "mbar", bd("100"), "Metric (SI)"),
        linear("atm", "Standard atmospheres", "atm", bd("101325"), "Reference"),
        linear("torr", "Torr", "Torr", TORR, "Reference"),
        linear("mmHg", "Millimetres of mercury", "mmHg", MMHG, "Reference"),
        linear("inHg", "Inches of mercury", "inHg", INHG, "Reference"),
        linear("psi", "Pounds per square inch", "psi", PSI, "Imperial / US"),
    ),
    notes = listOf(
        "1 atm = 101 325 Pa and 1 bar = 100 000 Pa exactly.",
        "1 atm = 760 torr exactly (1 torr = 101325/760 Pa); the conventional mmHg (133.322387415 Pa) is about 1.4×10⁻⁷ larger than the torr.",
        "1 inHg = 25.4 mmHg = 3386.388640341 Pa (conventional), the unit of weather barometers and altimeters.",
        "1 psi = 4.4482216152605 N / 0.0254² m² = 6894.7572931683613367… Pa.",
    ),
)

/** 101325/760 as computed, exposed for exact comparisons in tests. */
val TORR_FACTOR: BigDecimal get() = TORR

/** Conventional mmHg factor (133.322387415 Pa), exposed for tests. */
val MMHG_FACTOR: BigDecimal get() = MMHG
