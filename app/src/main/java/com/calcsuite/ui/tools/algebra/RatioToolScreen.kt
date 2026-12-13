package com.calcsuite.ui.tools.algebra
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.RatioEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.i18n.AlgebraDeviceExplanationProse
import com.calcsuite.ui.i18n.localizedAlgebraNotes
import com.calcsuite.ui.i18n.localizedAlgebraString
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.localizedEngineError

private enum class RatioMode { Simplify, Scale, Split, UnknownPart, Combine, Compare }

/** Checked BigInteger to Int narrowing: null when the value will not fit. */
private fun java.math.BigInteger.toIntOrNull(): Int? {
    val narrowed = toInt()
    return if (narrowed.toBigInteger() == this) narrowed else null
}

private data class RatioOutcome(
    val label: String,
    val value: String? = null,
    val copyValue: String? = null,
    val caption: String? = null,
    val error: String? = null,
    val errorL10n: EngineErrorMessage? = null,
    val rows: List<Pair<String, String>> = emptyList(),
    val steps: List<String> = emptyList(),
    val formula: String,
    val explanation: String = "",
)

@Composable
fun RatioToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val context = LocalContext.current

    var modeName by rememberSaveable { mutableStateOf(RatioMode.entries.firstOrNull { it.name == args.prefill("mode") }?.name ?: RatioMode.Simplify.name) }
    val mode = RatioMode.valueOf(modeName)
    var ratio by rememberSaveable { mutableStateOf(args.prefill("ratio") ?: "12 : 18") }
    var secondRatio by rememberSaveable { mutableStateOf(args.prefill("secondRatio") ?: "2 : 3") }
    var factor by rememberSaveable { mutableStateOf(args.prefill("factor") ?: "10") }
    var total by rememberSaveable { mutableStateOf(args.prefill("total") ?: "100") }
    var decimals by rememberSaveable { mutableStateOf(args.prefill("decimals") ?: "2") }
    var knownIndex by rememberSaveable { mutableStateOf(args.prefill("knownIndex") ?: "1") }
    var knownValue by rememberSaveable { mutableStateOf(args.prefill("knownValue") ?: "40") }
    var unknownIndex by rememberSaveable { mutableStateOf(args.prefill("unknownIndex") ?: "2") }

    fun num(v: BigDecimal) = fmt.num(v, precision = maxOf(fmt.precision, 10))

    val outcome: RatioOutcome = remember(
        fmt, mode, ratio, secondRatio, factor, total, decimals, knownIndex, knownValue, unknownIndex, context,
    ) {
        when (mode) {
            RatioMode.Simplify -> {
                val simplified = RatioEngine.simplify(ratio)
                when (simplified) {
                    is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_simplified), error = simplified.error.message, errorL10n = simplified.error.l10n, formula = "a : b = (a ÷ g) : (b ÷ g)")
                    is CalcResult.Ok -> {
                        val result = simplified.value
                        RatioOutcome(
                            label = str(context, R.string.tools_algebra_ratio_simplified),
                            value = result.text,
                            copyValue = result.text,
                            caption = str(context, 
                                R.string.tools_algebra_ratio_caption_divisor,
                                result.divisor,
                            ),
                            rows = buildList {
                                add(str(context, R.string.tools_algebra_ratio_terms) to result.input.joinToString(" : ") { num(it) })
                                if (result.scaleFactor != java.math.BigInteger.ONE) {
                                    add(str(context, R.string.tools_algebra_ratio_integers_after_decimals) to result.scaled.joinToString(" : "))
                                }
                                add(str(context, R.string.tools_algebra_ratio_greatest_common_divisor) to result.divisor.toString())
                            },
                            steps = result.steps,
                            formula = "a : b = (a ÷ g) : (b ÷ g),  g = gcd(a, b)",
                            explanation = str(context, R.string.tools_algebra_ratio_explanation_simplify),
                        )
                    }
                }
            }

            RatioMode.Scale -> {
                val parsed = RatioEngine.parse(ratio)
                val factorValue = Num.parseOrNull(factor)
                when {
                    parsed is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_scaled), error = parsed.error.message, errorL10n = parsed.error.l10n, formula = "a : b → (k·a) : (k·b)")
                    factorValue == null -> RatioOutcome(str(context, R.string.tools_algebra_ratio_scaled), error = str(context, R.string.tools_algebra_ratio_error_scale_factor), formula = "a : b → (k·a) : (k·b)")
                    else -> {
                        val ratioTerms = (parsed as CalcResult.Ok).value
                        val scaled = RatioEngine.scale(ratioTerms, factorValue)
                        when (scaled) {
                            is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_scaled), error = scaled.error.message, errorL10n = scaled.error.l10n, formula = "a : b → (k·a) : (k·b)")
                            is CalcResult.Ok -> {
                                val equivalents = RatioEngine.equivalents(ratioTerms).valueOrNull()
                                RatioOutcome(
                                    label = str(context, 
                                        R.string.tools_algebra_ratio_label_multiplied,
                                        num(factorValue),
                                    ),
                                    value = scaled.value.text,
                                    copyValue = scaled.value.text,
                                    rows = buildList {
                                        equivalents?.let { pair ->
                                            add("× 10" to pair.first.text)
                                            add("÷ 10" to pair.second.text)
                                        }
                                        add(str(context, R.string.tools_algebra_ratio_simplified_form) to (RatioEngine.simplify(ratioTerms).valueOrNull()?.text ?: "—"))
                                    },
                                    steps = scaled.value.steps,
                                    formula = "a : b → (k · a) : (k · b)",
                                    explanation = str(context, R.string.tools_algebra_ratio_explanation_scale),
                                )
                            }
                        }
                    }
                }
            }

            RatioMode.Split -> {
                val parsed = RatioEngine.parse(ratio)
                val totalValue = Num.parseOrNull(total)
                val decimalPlaces = Num.parseIntOrNull(decimals)?.toIntOrNull()
                when {
                    parsed is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_shares), error = parsed.error.message, errorL10n = parsed.error.l10n, formula = "shareᵢ = total × termᵢ ÷ Σterms")
                    totalValue == null -> RatioOutcome(str(context, R.string.tools_algebra_ratio_shares), error = str(context, R.string.tools_algebra_ratio_error_total), formula = "shareᵢ = total × termᵢ ÷ Σterms")
                    decimalPlaces == null || decimalPlaces < 0 || decimalPlaces > 12 ->
                        RatioOutcome(str(context, R.string.tools_algebra_ratio_shares), error = str(context, R.string.tools_algebra_ratio_error_decimal_places), formula = "shareᵢ = total × termᵢ ÷ Σterms")
                    else -> {
                        val ratioTerms = (parsed as CalcResult.Ok).value
                        val split = RatioEngine.splitTotal(totalValue, ratioTerms, decimalPlaces)
                        when (split) {
                            is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_shares), error = split.error.message, errorL10n = split.error.l10n, formula = "shareᵢ = total × termᵢ ÷ Σterms")
                            is CalcResult.Ok -> {
                                val result = split.value
                                val shareTotal = result.shares.fold(BigDecimal.ZERO) { acc, share -> acc.add(share) }
                                RatioOutcome(
                                    label = str(context, 
                                        R.string.tools_algebra_ratio_label_split,
                                        num(totalValue),
                                        ratioTerms.joinToString(" : ") { num(it) },
                                    ),
                                    value = result.shares.joinToString(" + ") { num(it) },
                                    copyValue = result.shares.joinToString(", ") { Num.formatForCopy(it) },
                                    caption = when {
                                        result.unallocatedRemainder.signum() != 0 ->
                                            pluralStr(context, 
                                                R.plurals.tools_algebra_ratio_caption_unallocated,
                                                decimalPlaces,
                                                num(shareTotal),
                                                num(result.unallocatedRemainder),
                                                decimalPlaces,
                                            )
                                        !result.exactDivision ->
                                            str(context, 
                                                R.string.tools_algebra_ratio_caption_remainder,
                                                num(result.remainderDistributed),
                                            )
                                        else -> str(context, 
                                            R.string.tools_algebra_ratio_caption_exact_shares,
                                            num(shareTotal),
                                        )
                                    },
                                    rows = result.shares.mapIndexed { index, share ->
                                        val term = ratioTerms.getOrNull(index)
                                        val label = if (term == null) {
                                            str(context, 
                                                R.string.tools_algebra_ratio_share,
                                                index + 1,
                                            )
                                        } else {
                                            str(context, 
                                                R.string.tools_algebra_ratio_share_term,
                                                index + 1,
                                                num(term),
                                            )
                                        }
                                        label to num(share)
                                    },
                                    steps = result.steps,
                                    formula = "shareᵢ = total × termᵢ ÷ (Σ of all terms)",
                                    explanation = str(context, R.string.tools_algebra_ratio_explanation_split),
                                )
                            }
                        }
                    }
                }
            }

            RatioMode.UnknownPart -> {
                val parsed = RatioEngine.parse(ratio)
                val known = Num.parseOrNull(knownValue)
                val known1Based = Num.parseIntOrNull(knownIndex)?.toIntOrNull()
                val unknown1Based = Num.parseIntOrNull(unknownIndex)?.toIntOrNull()
                when {
                    parsed is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_unknown_share), error = parsed.error.message, errorL10n = parsed.error.l10n, formula = "share = known × term ÷ knownTerm")
                    known == null -> RatioOutcome(str(context, R.string.tools_algebra_ratio_unknown_share), error = str(context, R.string.tools_algebra_ratio_error_known_share), formula = "share = known × term ÷ knownTerm")
                    known1Based == null || unknown1Based == null ->
                        RatioOutcome(str(context, R.string.tools_algebra_ratio_unknown_share), error = str(context, R.string.tools_algebra_ratio_error_terms_whole), formula = "share = known × term ÷ knownTerm")
                    else -> {
                        val ratioTerms = (parsed as CalcResult.Ok).value
                        val result = RatioEngine.unknownPart(
                            ratioTerms,
                            known1Based - 1,
                            known,
                            unknown1Based - 1,
                        )
                        when (result) {
                            is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_unknown_share), error = result.error.message, errorL10n = result.error.l10n, formula = "share = known × term ÷ knownTerm")
                            is CalcResult.Ok -> {
                                val value = result.value
                                RatioOutcome(
                                    label = str(context, 
                                        R.string.tools_algebra_ratio_label_term,
                                        unknown1Based,
                                        ratioTerms.joinToString(" : ") { num(it) },
                                    ),
                                    value = num(value.value),
                                    copyValue = Num.formatForCopy(value.value),
                                    caption = value.verification,
                                    rows = listOf(
                                        str(context, R.string.tools_algebra_ratio_one_unit) to num(value.unit),
                                        str(context, R.string.tools_algebra_ratio_known_term, known1Based) to num(known),
                                    ),
                                    steps = value.steps,
                                    formula = "unknown share = known share × its term ÷ the known term",
                                    explanation = str(context, R.string.tools_algebra_ratio_explanation_unknown),
                                )
                            }
                        }
                    }
                }
            }

            RatioMode.Combine -> {
                val first = RatioEngine.parse(ratio)
                val second = RatioEngine.parse(secondRatio)
                when {
                    first is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_combined), error = first.error.message, errorL10n = first.error.l10n, formula = "a : b  and  b : c  →  a : b : c")
                    second is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_combined), error = second.error.message, errorL10n = second.error.l10n, formula = "a : b  and  b : c  →  a : b : c")
                    else -> {
                        val firstTerms = (first as CalcResult.Ok).value
                        val secondTerms = (second as CalcResult.Ok).value
                        val combined = RatioEngine.combine(firstTerms, secondTerms)
                        when (combined) {
                            is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_combined), error = combined.error.message, errorL10n = combined.error.l10n, formula = "a : b  and  b : c  →  a : b : c")
                            is CalcResult.Ok -> {
                                val result = combined.value
                                RatioOutcome(
                                    label = str(context, R.string.tools_algebra_ratio_chained),
                                    value = result.text,
                                    copyValue = result.text,
                                    caption = str(context, 
                                        R.string.tools_algebra_ratio_caption_chained,
                                        result.left.joinToString(" : "),
                                        result.right.joinToString(" : "),
                                    ),
                                    rows = listOf(
                                        str(context, R.string.tools_algebra_ratio_first_rescaled) to result.leftScaled.joinToString(" : "),
                                        str(context, R.string.tools_algebra_ratio_second_rescaled) to result.rightScaled.joinToString(" : "),
                                    ),
                                    steps = result.steps,
                                    formula = "a : b  and  b : c  →  a : b : c",
                                    explanation = str(context, R.string.tools_algebra_ratio_explanation_combine),
                                )
                            }
                        }
                    }
                }
            }

            RatioMode.Compare -> {
                val first = RatioEngine.parse(ratio)
                val second = RatioEngine.parse(secondRatio)
                when {
                    first is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_comparison), error = first.error.message, errorL10n = first.error.l10n, formula = "compare cross products: a × d vs c × b")
                    second is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_comparison), error = second.error.message, errorL10n = second.error.l10n, formula = "compare cross products: a × d vs c × b")
                    else -> {
                        val firstTerms = (first as CalcResult.Ok).value
                        val secondTerms = (second as CalcResult.Ok).value
                        val compared = RatioEngine.compare(firstTerms, secondTerms)
                        when (compared) {
                            is CalcResult.Err -> RatioOutcome(str(context, R.string.tools_algebra_ratio_comparison), error = compared.error.message, errorL10n = compared.error.l10n, formula = "compare cross products: a × d vs c × b")
                            is CalcResult.Ok -> {
                                val result = compared.value
                                RatioOutcome(
                                    label = str(context, R.string.tools_algebra_ratio_comparison),
                                    value = when (result.relation) {
                                        RatioEngine.RatioRelation.Less -> str(context, R.string.tools_algebra_ratio_relation_less)
                                        RatioEngine.RatioRelation.Equal -> str(context, R.string.tools_algebra_ratio_relation_equal)
                                        RatioEngine.RatioRelation.Greater -> str(context, R.string.tools_algebra_ratio_relation_greater)
                                    },
                                    caption = result.detail,
                                    rows = listOf(
                                        str(context, R.string.tools_algebra_ratio_first_decimal) to num(result.leftValue),
                                        str(context, R.string.tools_algebra_ratio_second_decimal) to num(result.rightValue),
                                    ),
                                    steps = result.steps,
                                    formula = "a : b ⋛ c : d  ⟺  a × d ⋛ c × b",
                                    explanation = str(context, R.string.tools_algebra_ratio_explanation_compare),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        actions = {
            TextButton(onClick = {
                ratio = "12 : 18"; secondRatio = "2 : 3"; factor = "10"; total = "100"
                decimals = "2"; knownIndex = "1"; knownValue = "40"; unknownIndex = "2"
            }) { Text(stringResource(R.string.tools_algebra_reset)) }
        },
    ) {
        SegmentedChoice(
            options = listOf(
                RatioMode.Simplify.name to stringResource(R.string.tools_algebra_ratio_mode_simplify),
                RatioMode.Scale.name to stringResource(R.string.tools_algebra_ratio_mode_scale),
                RatioMode.Split.name to stringResource(R.string.tools_algebra_ratio_mode_split_total),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            label = stringResource(R.string.tools_algebra_mode),
        )
        SegmentedChoice(
            options = listOf(
                RatioMode.UnknownPart.name to stringResource(R.string.tools_algebra_ratio_mode_unknown_part),
                RatioMode.Combine.name to stringResource(R.string.tools_algebra_ratio_mode_combine),
                RatioMode.Compare.name to stringResource(R.string.tools_algebra_ratio_mode_compare),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            // 20-F03: every segmented row carries its group label.
            label = stringResource(R.string.tools_algebra_mode),
        )

        when (mode) {
            RatioMode.Simplify -> PlainField(
                label = stringResource(R.string.tools_algebra_ratio_label),
                value = ratio,
                onValueChange = { ratio = it },
                placeholder = "12 : 18",
                error = localizedEngineError((RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.l10n, (RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.message),
                monospace = true,
            )
            RatioMode.Scale -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlainField(
                    label = stringResource(R.string.tools_algebra_ratio_label),
                    value = ratio,
                    onValueChange = { ratio = it },
                    placeholder = "12 : 18",
                    error = localizedEngineError((RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.l10n, (RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.message),
                    monospace = true,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_ratio_scale_factor),
                    factor,
                    { factor = it },
                    error = if (Num.parseOrNull(factor) == null) stringResource(R.string.tools_algebra_error_valid_number) else null,
                )
            }
            RatioMode.Split -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlainField(
                    label = stringResource(R.string.tools_algebra_ratio_label),
                    value = ratio,
                    onValueChange = { ratio = it },
                    placeholder = "2 : 3",
                    error = localizedEngineError((RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.l10n, (RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.message),
                    monospace = true,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_ratio_total_to_split),
                    total,
                    { total = it },
                    error = if (Num.parseOrNull(total) == null) stringResource(R.string.tools_algebra_error_valid_number) else null,
                )
                NumberField(
                    label = stringResource(R.string.tools_algebra_ratio_decimal_places_money),
                    value = decimals,
                    onValueChange = { decimals = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(decimals) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
            }
            RatioMode.UnknownPart -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlainField(
                    label = stringResource(R.string.tools_algebra_ratio_label),
                    value = ratio,
                    onValueChange = { ratio = it },
                    placeholder = "2 : 3",
                    error = localizedEngineError((RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.l10n, (RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.message),
                    monospace = true,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_ratio_known_term_number),
                    knownIndex,
                    { knownIndex = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(knownIndex) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_ratio_known_share),
                    knownValue,
                    { knownValue = it },
                    error = if (Num.parseOrNull(knownValue) == null) stringResource(R.string.tools_algebra_error_valid_number) else null,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_ratio_unknown_term_number),
                    unknownIndex,
                    { unknownIndex = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(unknownIndex) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
            }
            RatioMode.Combine, RatioMode.Compare -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlainField(
                    label = stringResource(R.string.tools_algebra_ratio_first_ratio),
                    value = ratio,
                    onValueChange = { ratio = it },
                    placeholder = "1 : 2",
                    error = localizedEngineError((RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.l10n, (RatioEngine.parse(ratio) as? CalcResult.Err)?.error?.message),
                    monospace = true,
                )
                PlainField(
                    label = stringResource(R.string.tools_algebra_ratio_second_ratio),
                    value = secondRatio,
                    onValueChange = { secondRatio = it },
                    placeholder = "2 : 3",
                    error = localizedEngineError((RatioEngine.parse(secondRatio) as? CalcResult.Err)?.error?.l10n, (RatioEngine.parse(secondRatio) as? CalcResult.Err)?.error?.message),
                    monospace = true,
                )
            }
        }

        val localizedCaption = outcome.caption?.let {
            localizedAlgebraString(it, AlgebraDeviceExplanationProse::ratio)
        }
        ResultCard(
            label = outcome.label,
            value = outcome.value,
            caption = localizedCaption,
            error = localizedEngineError(outcome.errorL10n, outcome.error),
            onCopy = { copy(it, outcome.label) },
            copyValue = outcome.copyValue,
            onSave = outcome.copyValue?.let { text ->
                {
                    args.onRecord.record(
                        "${ratioModeLabel(context, mode)}: ${if (mode == RatioMode.Combine || mode == RatioMode.Compare) "$ratio vs $secondRatio" else ratio}",
                        text,
                        mapOf(
                            "mode" to modeName,
                            "ratio" to ratio,
                            "secondRatio" to secondRatio,
                            "factor" to factor,
                            "total" to total,
                            "decimals" to decimals,
                            "knownIndex" to knownIndex,
                            "knownValue" to knownValue,
                            "unknownIndex" to unknownIndex,
                        ),
                    )
                }
            },
        )

        if (outcome.rows.isNotEmpty()) {
            Column(Modifier.fillMaxWidth()) {
                outcome.rows.forEach { (label, value) -> ResultRow(label, value) }
            }
        }

        val localizedSteps = localizedAlgebraNotes(outcome.steps, AlgebraDeviceExplanationProse::ratio)
            .toMutableList()
        if (mode == RatioMode.UnknownPart && localizedCaption != null) {
            localizedSteps += stringResource(
                R.string.tools_algebra_ratio_step_verification,
                localizedCaption,
            )
        }
        if (localizedSteps.isNotEmpty()) {
            StepsCard(localizedSteps)
        }

        FormulaCard(formula = outcome.formula, explanation = outcome.explanation)

        if (mode == RatioMode.Combine) {
            InfoNote(stringResource(R.string.tools_algebra_ratio_note_combine))
        }
        if (mode == RatioMode.Compare) {
            InfoNote(stringResource(R.string.tools_algebra_ratio_note_compare))
        }

        ExplanationCards(
            AlgebraExplanationsBasic.ratioExplanation(
                modeName = mode.name,
                steps = localizedSteps,
                verification = if (mode == RatioMode.UnknownPart) localizedCaption else null,
            ),
        )
    }
}

private fun ratioModeLabel(context: android.content.Context, mode: RatioMode): String = when (mode) {
    RatioMode.Simplify -> str(context, R.string.tools_algebra_ratio_saved_simplify)
    RatioMode.Scale -> str(context, R.string.tools_algebra_ratio_saved_scale)
    RatioMode.Split -> str(context, R.string.tools_algebra_ratio_saved_split)
    RatioMode.UnknownPart -> str(context, R.string.tools_algebra_ratio_saved_unknown)
    RatioMode.Combine -> str(context, R.string.tools_algebra_ratio_saved_combine)
    RatioMode.Compare -> str(context, R.string.tools_algebra_ratio_saved_compare)
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)


private fun pluralStr(context: Context, @PluralsRes id: Int, quantity: Int, vararg args: Any): String = context.resources.getQuantityString(id, quantity, *args)
