package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Row-value resolver for electrical calculator result rows. The engine keeps
 * its canonical English row text; only the connective of the tolerance-range
 * row and the "of the final value" prose carry translatable keys. Numeric
 * values, Ω, %, τ and formulas stay literal.
 */
object ElectricalRowL10n {
    private val RANGE = Regex("""^(\d+(?:\.\d+)?) Ω to (\d+(?:\.\d+)?) Ω$""")

    fun value(english: String): LocalizedText? {
        // Existing RC rows ("63 % of 12 V") already have a translated template.
        DeviceExplanationProse.rcRowValue(english)?.let { return it }
        RANGE.matchEntire(english)?.let {
            return LocalizedText(
                "explain_electrical_colour_row_range_value",
                listOf(it.groupValues[1], it.groupValues[2]),
            )
        }
        return when (english) {
            "63 % of the final value" -> LocalizedText("explain_electrical_timeconstant_row_final_63")
            "99 % of the final value" -> LocalizedText("explain_electrical_timeconstant_row_final_99")
            else -> null
        }
    }
}

/** Resolve one row value, keeping the canonical English text as fallback. */
@Composable
fun localizedElectricalRowValue(value: String): String =
    localizedText(ElectricalRowL10n.value(value), null) ?: value
