package com.calcsuite.ui.tools.convert

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.convert.UnitDef
import com.calcsuite.engine.convert.families.TemperatureFamily
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.ConvertExplanationProse
import com.calcsuite.ui.i18n.ConvertExplanations
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotes

/**
 * Temperature is affine (each scale has its own zero point), so instead of the
 * generic converter this screen shows Celsius, Fahrenheit and Kelvin
 * simultaneously. Below absolute zero the family validator rejects the value
 * for every scale.
 */
@Composable
fun TemperatureToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()

    var input by rememberSaveable { mutableStateOf(args.prefill("input") ?: "20") }
    var fromId by rememberSaveable {
        mutableStateOf(
            args.prefill("fromId")?.takeIf { it in listOf("C", "F", "K") } ?: "C",
        )
    }

    val from: UnitDef = TemperatureFamily.requireUnit(fromId)
    val parsed = Num.parseOrNull(input)
    val units = listOf("C", "F", "K").map { TemperatureFamily.requireUnit(it) }

    val conversions = units.associateWith { unit ->
        parsed?.let { TemperatureFamily.convert(it, from, unit) }
    }
    val firstError: String? = when {
        input.isBlank() -> null
        parsed == null -> stringResource(R.string.tools_convert_error_valid_number)
        else -> conversions.values.filterIsInstance<CalcResult.Err>().firstOrNull()?.error?.let {
            localizedEngineError(it)
        }
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = listOf(
                "C" to stringResource(R.string.tools_convert_temperature_celsius),
                "F" to stringResource(R.string.tools_convert_temperature_fahrenheit),
                "K" to stringResource(R.string.tools_convert_temperature_kelvin),
            ),
            selected = fromId,
            onSelect = { fromId = it },
            label = stringResource(R.string.tools_convert_temperature_input_scale),
        )

        NumberField(
            label = stringResource(R.string.tools_convert_temperature_label),
            value = input,
            onValueChange = { input = it },
            unit = from.symbol,
            error = when {
                parsed == null && input.isNotBlank() -> stringResource(R.string.tools_convert_error_valid_number)
                else -> firstError
            },
        )

        units.forEach { unit ->
            val result = conversions[unit]
            val value = (result as? CalcResult.Ok)?.value
            ResultCard(
                label = unit.label,
                value = value?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
                unit = unit.symbol,
                error = when {
                    value == null -> firstError
                    else -> null
                },
                onCopy = { copy(it, unit.label) },
                copyValue = value?.let { Num.formatForCopy(it) },
                onSave = value?.let {
                    {
                        args.onRecord.record(
                            "${Num.formatForCopy(parsed!!)} ${from.symbol} → ${unit.symbol}",
                            "${Num.formatForCopy(it)} ${unit.symbol}",
                            mapOf(
                                "input" to input,
                                "fromId" to fromId,
                            ),
                        )
                    }
                },
            )
        }

        // Affine scales: the formula, its three meanings and the family notes
        // move into one shared explainer; the three result cards stay as data.
        ConvertExplanationCards(
            explanation = ConvertExplanations.build(
                formula = "°F = °C × 9/5 + 32    K = °C + 273.15",
                symbols = listOf(
                    "°C" to stringResource(
                        R.string.explain_convert_temperature_var_celsius,
                        "0 °C = 273.15 K",
                    ),
                    "°F" to stringResource(
                        R.string.explain_convert_temperature_var_fahrenheit,
                        "32 °F = 0 °C",
                    ),
                    "K" to stringResource(R.string.explain_convert_temperature_var_kelvin),
                ),
                method = stringResource(
                    R.string.explain_convert_temperature_explanation,
                    stringResource(R.string.explain_convert_temperature_formula),
                ),
                notes = localizedEngineNotes(
                    TemperatureFamily.notes,
                    ConvertExplanationProse::text,
                ),
            ),
        )
    }
}
