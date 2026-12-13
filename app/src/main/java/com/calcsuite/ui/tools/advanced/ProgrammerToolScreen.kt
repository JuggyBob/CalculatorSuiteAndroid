package com.calcsuite.ui.tools.advanced

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.ProgrammerEngine
import com.calcsuite.ui.components.CopyIconButton
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.theme.LocalNumberTextStyle
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill

private fun baseLabelRes(base: Int): Int = when (base) {
    2 -> R.string.tools_convert_base_binary_label
    8 -> R.string.tools_convert_base_octal_label
    10 -> R.string.tools_convert_base_decimal_label
    else -> R.string.tools_convert_base_hexadecimal_label
}

/**
 * One all-bases row in textbook notation: the value with its base as a small
 * subscript (F₁₆, 17₈, 1111₂), plus a copy button copying the plain digits.
 */
@Composable
private fun BaseValueRow(
    label: String,
    value: String,
    base: Int,
    copyDescription: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = buildAnnotatedString {
                    append(value)
                    withStyle(
                        SpanStyle(
                            baselineShift = BaselineShift.Subscript,
                            fontSize = MaterialTheme.typography.bodyMedium.fontSize * 0.65f,
                        ),
                    ) { append(base.toString()) }
                },
                style = LocalNumberTextStyle.current.copy(
                    fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                ),
            )
        }
        CopyIconButton(onClick = onCopy, description = copyDescription)
    }
}

@Composable
fun ProgrammerToolScreen(args: ToolArgs) {
    val copy = rememberCopyAction()
    val resultLabel = stringResource(R.string.tools_convert_result)
    val hexLabel = stringResource(R.string.tools_convert_base_hex_label)
    val hexadecimalLabel = stringResource(R.string.tools_convert_base_hexadecimal_label)
    val octalLabel = stringResource(R.string.tools_convert_base_octal_label)
    val decimalLabel = stringResource(R.string.tools_convert_base_decimal_label)
    val binaryLabel = stringResource(R.string.tools_convert_base_binary_label)
    val signedDecimalLabel = stringResource(R.string.tools_advanced_programmer_signed_decimal)

    var expression by rememberSaveable {
        mutableStateOf(args.prefill("expression") ?: "0xFF & 0x0F")
    }
    var radix by rememberSaveable {
        mutableStateOf(
            args.prefill("radix")?.toIntOrNull()?.takeIf { it in ProgrammerEngine.RADIXES } ?: 16,
        )
    }
    var wordBits by rememberSaveable {
        mutableStateOf(
            args.prefill("wordBits")?.toIntOrNull()?.takeIf { it in ProgrammerEngine.WORD_BITS } ?: 64,
        )
    }

    val evaluated = remember(expression, radix, wordBits) {
        if (expression.isBlank()) {
            null
        } else {
            ProgrammerEngine.evaluate(expression, radix, wordBits)
        }
    }
    val result = (evaluated as? CalcResult.Ok)?.value
    val error = (evaluated as? CalcResult.Err)?.error?.let { localizedEngineError(it) }
    val rendered = result?.render(radix, uppercase = radix == 16)
    val signedText = result?.signedDecimal?.toString()

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        PlainField(
            label = stringResource(R.string.tools_advanced_programmer_expression),
            value = expression,
            onValueChange = { expression = it },
            error = if (expression.isNotBlank()) error else null,
            placeholder = when (radix) {
                16 -> "0xFF & 0x0F"
                8 -> "077 & 017"
                2 -> "1010 & 1111"
                else -> "255 & 15"
            },
            monospace = true,
        )
        SegmentedChoice(
            options = ProgrammerEngine.RADIXES.map { it to stringResource(baseLabelRes(it)) },
            selected = radix,
            onSelect = { radix = it },
            label = stringResource(R.string.tools_advanced_programmer_base),
        )
        SegmentedChoice(
            options = ProgrammerEngine.WORD_BITS.map { bits ->
                bits to pluralStringResource(R.plurals.tools_convert_base_width_bits, bits, bits)
            },
            selected = wordBits,
            onSelect = { wordBits = it },
            label = stringResource(R.string.tools_advanced_programmer_word_size),
        )

        ResultCard(
            label = stringResource(
                R.string.tools_advanced_programmer_result_in,
                stringResource(baseLabelRes(radix)),
            ),
            value = rendered,
            error = error,
            onCopy = { copy(it, resultLabel) },
            copyValue = rendered,
            onSave = rendered?.let {
                {
                    args.onRecord.record(
                        expression.trim(),
                        it,
                        mapOf(
                            "expression" to expression,
                            "radix" to radix.toString(),
                            "wordBits" to wordBits.toString(),
                        ),
                    )
                }
            },
        )

        if (result != null) {
            SectionCard(title = stringResource(R.string.tools_advanced_programmer_all_bases)) {
                val hexText = result.render(16, uppercase = true)
                val octText = result.render(8)
                val binText = result.render(2, groupBinary = true)
                BaseValueRow(
                    label = hexadecimalLabel,
                    value = hexText,
                    base = 16,
                    copyDescription = hexLabel,
                    onCopy = { copy(hexText, hexLabel) },
                )
                BaseValueRow(
                    label = octalLabel,
                    value = octText,
                    base = 8,
                    copyDescription = octalLabel,
                    onCopy = { copy(octText, octalLabel) },
                )
                BaseValueRow(
                    label = decimalLabel,
                    value = result.unsignedDecimal,
                    base = 10,
                    copyDescription = decimalLabel,
                    onCopy = { copy(result.unsignedDecimal, decimalLabel) },
                )
                BaseValueRow(
                    label = binaryLabel,
                    value = binText,
                    base = 2,
                    copyDescription = binaryLabel,
                    onCopy = { copy(binText, binaryLabel) },
                )
                BaseValueRow(
                    label = signedDecimalLabel,
                    value = signedText ?: "—",
                    base = 10,
                    copyDescription = signedDecimalLabel,
                    onCopy = { copy(signedText ?: "", signedDecimalLabel) },
                )
            }

            ExplanationCards(
                Explanation(
                    definition = "A programmer calculator works on fixed-width bit patterns " +
                        "instead of ordinary numbers. Every result is kept to the chosen word " +
                        "size, so arithmetic wraps around exactly like a computer's registers.",
                    conditions = listOf(
                        "Division and remainder use the signed two's-complement reading and " +
                            "truncate toward zero; division by zero is an error.",
                        ">> shifts arithmetically (sign-extending) while >>> shifts logically; " +
                            "shift counts are taken modulo the word size.",
                    ),
                    method = "The expression is evaluated with programmer precedence — | loosest, " +
                        "then ^, &, the shifts, + and −, then × ÷ %, with unary ~ − + tightest. " +
                        "Hex letters a–f count as digits in hex mode, and 0x, 0o and 0b prefixes " +
                        "fix a literal's base in any mode.",
                    steps = listOf(
                        "The result pattern is $rendered.",
                        "Read as a signed $wordBits-bit decimal that is $signedText.",
                    ),
                    interpretation = "The same bits read differently in each base: the pattern is " +
                        "what the computer stores, the signed decimal is how a signed variable " +
                        "would interpret it.",
                    limitations = "There are no fractions or floating point here: every literal " +
                        "and intermediate result is masked to the word size, so values wider " +
                        "than the word wrap instead of overflowing with an error.",
                    l10n = AdvancedExplanationL10n.programmer(
                        rendered ?: "",
                        wordBits,
                        signedText ?: "",
                    ),
                ),
            )
        }
    }
}