package com.calcsuite.ui.tools.convert

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.Num
import com.calcsuite.core.err
import com.calcsuite.engine.convert.RomanEngine
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.ConvertExplanationProse
import com.calcsuite.ui.i18n.ConvertExplanations
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineString
import java.math.BigInteger

private const val MODE_NUMBER_TO_ROMAN = "n2r"
private const val MODE_ROMAN_TO_NUMBER = "r2n"

@Composable
fun RomanToolScreen(args: ToolArgs) {
    val copy = rememberCopyAction()
    val numeralLabel = stringResource(R.string.tools_convert_roman_numeral)
    val numberLabel = stringResource(R.string.tools_convert_roman_number)

    var mode by rememberSaveable {
        mutableStateOf(
            args.prefill("mode")?.takeIf { it == MODE_NUMBER_TO_ROMAN || it == MODE_ROMAN_TO_NUMBER }
                ?: MODE_NUMBER_TO_ROMAN,
        )
    }
    var numberText by rememberSaveable { mutableStateOf(args.prefill("numberText") ?: "1994") }
    var romanText by rememberSaveable { mutableStateOf(args.prefill("romanText") ?: "MCMXCIV") }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = listOf(
                MODE_NUMBER_TO_ROMAN to stringResource(R.string.tools_convert_roman_number_to_roman),
                MODE_ROMAN_TO_NUMBER to stringResource(R.string.tools_convert_roman_roman_to_number),
            ),
            selected = mode,
            onSelect = { mode = it },
        )

        if (mode == MODE_NUMBER_TO_ROMAN) {
            val parsed = Num.parseIntOrNull(numberText)
            val conversion: CalcResult<String>? = when {
                parsed == null -> null
                parsed > BigInteger.valueOf(RomanEngine.MAX_VALUE.toLong()) ->
                    err(
                        ErrorKind.Domain,
                        stringResource(
                            R.string.tools_convert_roman_error_limit,
                            RomanEngine.MAX_VALUE,
                        ),
                    )
                parsed < BigInteger.ZERO ->
                    err(
                        ErrorKind.Domain,
                        stringResource(R.string.tools_convert_roman_error_negative),
                    )
                else -> RomanEngine.toRoman(parsed.toInt())
            }
            val roman = (conversion as? CalcResult.Ok)?.value
            val error = when {
                numberText.isBlank() -> null
                parsed == null -> stringResource(R.string.tools_convert_roman_error_whole_number)
                conversion is CalcResult.Err -> localizedEngineError(conversion.error)
                else -> null
            }

            NumberField(
                label = numberLabel,
                value = numberText,
                onValueChange = { numberText = it },
                integerOnly = true,
                unit = "1–${RomanEngine.MAX_VALUE}",
                error = error,
            )
            ResultCard(
                label = numeralLabel,
                value = roman,
                error = when {
                    roman == null && error != null -> error
                    else -> null
                },
                onCopy = { copy(it, numeralLabel) },
                copyValue = roman,
                onSave = roman?.let {
                    {
                        args.onRecord.record(
                            "Roman($parsed)",
                            it,
                            mapOf(
                                "mode" to mode,
                                "numberText" to numberText,
                                "romanText" to romanText,
                            ),
                        )
                    }
                },
            )
            if (roman != null) {
                ResultRow(
                    label = stringResource(R.string.tools_convert_length),
                    value = roman.length.toString(),
                    unit = pluralStringResource(
                        R.plurals.tools_convert_roman_symbols,
                        roman.length,
                        roman.length,
                    ),
                )
            }
        } else {
            val conversion = if (romanText.isBlank()) null else RomanEngine.parse(romanText)
            val parsed = (conversion as? CalcResult.Ok)?.value
            val error = when {
                romanText.isBlank() -> null
                conversion is CalcResult.Err -> localizedEngineError(conversion.error)
                else -> null
            }

            PlainField(
                label = numeralLabel,
                value = romanText,
                onValueChange = { romanText = it },
                error = error,
                placeholder = "MCMXCIV",
            )
            ResultCard(
                label = numberLabel,
                value = parsed?.toString(),
                error = when {
                    parsed == null && error != null -> error
                    else -> null
                },
                caption = parsed?.let {
                    stringResource(
                        R.string.tools_convert_roman_canonical,
                        RomanEngine.canonical(it).toString(),
                    )
                },
                onCopy = { copy(it, numberLabel) },
                copyValue = parsed?.toString(),
                onSave = parsed?.let {
                    {
                        args.onRecord.record(
                            it.toString().uppercase(),
                            RomanEngine.canonical(it) ?: "$it",
                            mapOf(
                                "mode" to mode,
                                "numberText" to numberText,
                                "romanText" to romanText,
                            ),
                        )
                    }
                },
            )
        }

        // The symbol legend stays in its ExpandablePanel below: it is an
        // interactive rules lookup, not explanation prose for the result.
        ConvertExplanationCards(
            explanation = ConvertExplanations.build(
                formula = "I = 1   V = 5   X = 10   L = 50   C = 100   D = 500   M = 1000",
                method = stringResource(R.string.explain_convert_roman_explanation),
            ),
        )

        ExpandablePanel(title = stringResource(R.string.tools_convert_roman_symbols_title)) {
            RomanEngine.symbolLegend.forEach { (symbol, value, rule) ->
                ResultRow(
                    label = "$symbol  =  $value",
                    value = localizedEngineString(ConvertExplanationProse.text(rule), rule),
                )
            }
            PanelNote(stringResource(R.string.tools_convert_roman_zero_info))
        }
    }
}
