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
import com.calcsuite.core.err
import com.calcsuite.engine.convert.NumericBaseEngine
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigInteger

private const val WIDTH_OFF = 0

@Composable
private fun baseLabel(base: Int): String = when (base) {
    2 -> stringResource(R.string.tools_convert_base_binary)
    8 -> stringResource(R.string.tools_convert_base_octal)
    10 -> stringResource(R.string.tools_convert_base_decimal)
    16 -> stringResource(R.string.tools_convert_base_hexadecimal)
    36 -> stringResource(R.string.tools_convert_base_36)
    else -> stringResource(R.string.tools_convert_base_generic, base)
}

@Composable
fun NumericBaseToolScreen(args: ToolArgs) {
    val copy = rememberCopyAction()
    val binaryLabel = stringResource(R.string.tools_convert_base_binary_label)
    val octalLabel = stringResource(R.string.tools_convert_base_octal_label)
    val decimalLabel = stringResource(R.string.tools_convert_base_decimal_label)
    val hexadecimalLabel = stringResource(R.string.tools_convert_base_hexadecimal_label)
    val hexLabel = stringResource(R.string.tools_convert_base_hex_label)
    val resultLabel = stringResource(R.string.tools_convert_result)
    val bitPatternLabel = stringResource(R.string.tools_convert_base_bit_pattern)

    var inputText by rememberSaveable { mutableStateOf(args.prefill("inputText") ?: "255") }
    var inputBase by rememberSaveable {
        mutableStateOf(
            args.prefill("inputBase")?.toIntOrNull()?.takeIf {
                it in NumericBaseEngine.MIN_BASE..NumericBaseEngine.MAX_BASE
            } ?: 10,
        )
    }
    var outputBase by rememberSaveable {
        mutableStateOf(
            args.prefill("outputBase")?.toIntOrNull()?.takeIf {
                it in NumericBaseEngine.MIN_BASE..NumericBaseEngine.MAX_BASE
            } ?: 16,
        )
    }
    var uppercase by rememberSaveable {
        mutableStateOf(args.prefill("uppercase")?.toBooleanStrictOrNull() ?: false)
    }
    var prefixes by rememberSaveable {
        mutableStateOf(args.prefill("prefixes")?.toBooleanStrictOrNull() ?: false)
    }
    var groupBinary by rememberSaveable {
        mutableStateOf(args.prefill("groupBinary")?.toBooleanStrictOrNull() ?: true)
    }
    var width by rememberSaveable {
        mutableStateOf(
            args.prefill("width")?.toIntOrNull()?.takeIf {
                it == WIDTH_OFF || it in NumericBaseEngine.WIDTHS
            } ?: WIDTH_OFF,
        )
    }
    var signed by rememberSaveable {
        mutableStateOf(args.prefill("signed")?.toBooleanStrictOrNull() ?: true)
    }

    // Built in the composable scope so option labels follow a locale change.
    val baseOptions = mutableListOf<Option<Int>>()
    for (base in NumericBaseEngine.MIN_BASE..NumericBaseEngine.MAX_BASE) {
        baseOptions.add(Option(base, baseLabel(base)))
    }

    val parsed: CalcResult<BigInteger> = when {
        inputText.isBlank() -> err(
            ErrorKind.InvalidInput,
            stringResource(R.string.tools_convert_base_error_enter_value),
        )
        else -> NumericBaseEngine.parse(inputText, inputBase)
    }
    val value = (parsed as? CalcResult.Ok)?.value
    val parseError = (parsed as? CalcResult.Err)?.error?.let { localizedEngineError(it) }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        PlainField(
            label = stringResource(R.string.tools_convert_value),
            value = inputText,
            onValueChange = { inputText = it },
            error = if (inputText.isNotBlank()) parseError else null,
            placeholder = if (inputBase == 16) "ff" else "255",
            monospace = true,
        )
        SelectField(
            label = stringResource(R.string.tools_convert_base_input_base),
            options = baseOptions,
            selected = inputBase,
            onSelect = { inputBase = it },
        )

        if (value != null) {
            SectionCard(title = stringResource(R.string.tools_convert_base_other_bases_title)) {
                ResultRow(
                    label = binaryLabel,
                    value = NumericBaseEngine.render(value, 2, groupBinary = groupBinary),
                    unit = stringResource(R.string.tools_convert_base_unit, 2),
                    onCopy = { copy(it, binaryLabel) },
                )
                ResultRow(
                    label = octalLabel,
                    value = NumericBaseEngine.render(value, 8),
                    unit = stringResource(R.string.tools_convert_base_unit, 8),
                    onCopy = { copy(it, octalLabel) },
                )
                ResultRow(
                    label = decimalLabel,
                    value = NumericBaseEngine.render(value, 10),
                    unit = stringResource(R.string.tools_convert_base_unit, 10),
                    onCopy = { copy(it, decimalLabel) },
                )
                ResultRow(
                    label = hexadecimalLabel,
                    value = NumericBaseEngine.render(value, 16, uppercase = uppercase),
                    unit = stringResource(R.string.tools_convert_base_unit, 16),
                    onCopy = { copy(it, hexLabel) },
                )
            }
        }

        ExpandablePanel(title = stringResource(R.string.tools_convert_base_output_options_title)) {
            SegmentedChoice(
                options = listOf(
                    false to stringResource(R.string.tools_convert_base_lowercase),
                    true to stringResource(R.string.tools_convert_base_uppercase),
                ),
                selected = uppercase,
                onSelect = { uppercase = it },
                label = stringResource(R.string.tools_convert_base_letter_digits),
            )
            ToggleRow(
                label = stringResource(R.string.tools_convert_base_prefixes_label),
                description = stringResource(R.string.tools_convert_base_prefixes_description),
                checked = prefixes,
                onCheckedChange = { prefixes = it },
            )
            ToggleRow(
                label = stringResource(R.string.tools_convert_base_group_binary_label),
                description = stringResource(R.string.tools_convert_base_group_binary_description),
                checked = groupBinary,
                onCheckedChange = { groupBinary = it },
            )
            SelectField(
                label = stringResource(R.string.tools_convert_base_output_base),
                options = baseOptions,
                selected = outputBase,
                onSelect = { outputBase = it },
            )
            val rendered = value?.let {
                NumericBaseEngine.render(
                    it,
                    outputBase,
                    uppercase = uppercase,
                    prefix = prefixes,
                    groupBinary = groupBinary,
                )
            }
            val conversionRecord = stringResource(
                R.string.tools_convert_base_record_conversion,
                inputText.trim(), inputBase, outputBase,
            )
            ResultCard(
                label = stringResource(
                    R.string.tools_convert_base_result_in,
                    baseLabel(outputBase),
                ),
                value = rendered,
                error = when {
                    value == null -> parseError
                    else -> null
                },
                onCopy = { copy(it, resultLabel) },
                copyValue = rendered,
                onSave = rendered?.let {
                    {
                        args.onRecord.record(
                            conversionRecord,
                            it,
                            mapOf(
                                "inputText" to inputText,
                                "inputBase" to inputBase.toString(),
                                "outputBase" to outputBase.toString(),
                                "uppercase" to uppercase.toString(),
                                "prefixes" to prefixes.toString(),
                                "groupBinary" to groupBinary.toString(),
                                "width" to width.toString(),
                                "signed" to signed.toString(),
                            ),
                        )
                    }
                },
            )
        }

        ExpandablePanel(title = stringResource(R.string.tools_convert_base_fixed_width_title)) {
            SegmentedChoice(
                options = listOf(
                    WIDTH_OFF to stringResource(R.string.tools_convert_base_width_off),
                    8 to pluralStringResource(R.plurals.tools_convert_base_width_bits, 8, 8),
                    16 to pluralStringResource(R.plurals.tools_convert_base_width_bits, 16, 16),
                    32 to pluralStringResource(R.plurals.tools_convert_base_width_bits, 32, 32),
                    64 to pluralStringResource(R.plurals.tools_convert_base_width_bits, 64, 64),
                ),
                selected = width,
                onSelect = { width = it },
                label = stringResource(R.string.tools_convert_base_fixed_width),
            )
            if (width != WIDTH_OFF) {
                ToggleRow(
                    label = stringResource(R.string.tools_convert_base_signed_label),
                    description = stringResource(R.string.tools_convert_base_signed_description),
                    checked = signed,
                    onCheckedChange = { signed = it },
                )
                val fixed = value?.let { NumericBaseEngine.toFixedWidth(it, width, signed) }
                val pattern = (fixed as? CalcResult.Ok)?.value
                val fixedError = (fixed as? CalcResult.Err)?.error?.let { localizedEngineError(it) }
                val fixedWidthRecord = stringResource(
                    R.string.tools_convert_base_record_fixed_width,
                    inputText.trim(),
                    width,
                    stringResource(
                        if (signed) R.string.tools_convert_base_token_signed
                        else R.string.tools_convert_base_token_unsigned,
                    ),
                )
                ResultCard(
                    label = stringResource(R.string.tools_convert_base_width_binary, width),
                    value = pattern?.let { NumericBaseEngine.render(BigInteger(it, 2), 2, groupBinary = true) },
                    error = fixedError ?: if (value == null) parseError else null,
                    caption = pattern?.let {
                        stringResource(
                            R.string.tools_convert_base_range,
                            NumericBaseEngine.rangeText(width, signed),
                        )
                    },
                    onCopy = { copy(it, bitPatternLabel) },
                    copyValue = pattern,
                    onSave = pattern?.let {
                        {
                            args.onRecord.record(
                                fixedWidthRecord,
                                it,
                                mapOf(
                                    "inputText" to inputText,
                                    "inputBase" to inputBase.toString(),
                                    "outputBase" to outputBase.toString(),
                                    "uppercase" to uppercase.toString(),
                                    "prefixes" to prefixes.toString(),
                                    "groupBinary" to groupBinary.toString(),
                                    "width" to width.toString(),
                                    "signed" to signed.toString(),
                                ),
                            )
                        }
                    },
                )
                if (pattern != null) {
                    val interpreted = NumericBaseEngine.fromTwosComplement(pattern, 2, width)
                        .valueOrNull()
                    ResultRow(
                        label = stringResource(
                            R.string.tools_convert_base_interpreted_signed,
                            width,
                        ),
                        value = interpreted?.toString() ?: "—",
                        unit = stringResource(R.string.tools_convert_base_unit, 10),
                    )
                }
            }
            InfoNote(
                stringResource(
                    R.string.tools_convert_base_signed_info,
                    NumericBaseEngine.render(BigInteger.valueOf(-1), 2),
                ),
            )
        }
    }
}
