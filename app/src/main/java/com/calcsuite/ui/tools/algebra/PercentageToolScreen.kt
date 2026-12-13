package com.calcsuite.ui.tools.algebra
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.sp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.AverageEngine
import com.calcsuite.engine.algebra.PercentageEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.localizedEngineError

private enum class PercentMode { PercentOf, FindWhole, WhatPercent, Change, Original, Successive, Points, Relative }

private data class PercentOutcome(
    val label: String,
    val value: String? = null,
    val raw: BigDecimal? = null,
    val unit: String? = null,
    val error: String? = null,
    val errorL10n: EngineErrorMessage? = null,
    val caption: String? = null,
    val rows: List<Pair<String, String>> = emptyList(),
    val steps: List<String> = emptyList(),
    val formula: String,
    val explanation: String = "",
    val variables: List<Pair<String, String>> = emptyList(),
)

@Composable
fun PercentageToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val context = LocalContext.current

    var modeName by rememberSaveable { mutableStateOf(PercentMode.entries.firstOrNull { it.name == args.prefill("mode") }?.name ?: PercentMode.PercentOf.name) }
    val mode = PercentMode.valueOf(modeName)
    var percent by rememberSaveable { mutableStateOf(args.prefill("percent") ?: "15") }
    var value by rememberSaveable { mutableStateOf(args.prefill("value") ?: "200") }
    var wholePart by rememberSaveable { mutableStateOf(args.prefill("wholePart") ?: "50") }
    var wholeWhole by rememberSaveable { mutableStateOf(args.prefill("wholeWhole") ?: "200") }
    var from by rememberSaveable { mutableStateOf(args.prefill("from") ?: "120") }
    var to by rememberSaveable { mutableStateOf(args.prefill("to") ?: "150") }
    var finalValue by rememberSaveable { mutableStateOf(args.prefill("finalValue") ?: "132") }
    var originalPercent by rememberSaveable { mutableStateOf(args.prefill("originalPercent") ?: "10") }
    var wasIncrease by rememberSaveable { mutableStateOf(args.prefill("wasIncrease")?.toBooleanStrictOrNull() ?: true) }
    var base by rememberSaveable { mutableStateOf(args.prefill("base") ?: "100") }
    // 20-F07: with a comma decimal mark, commas are decimals, not separators.
    val decimalComma = fmt.decimalSeparator == ','
    var changes by rememberSaveable { mutableStateOf(args.prefill("changes") ?: if (decimalComma) "+10; -10" else "+10, -10") }
    var points1 by rememberSaveable { mutableStateOf(args.prefill("points1") ?: "5") }
    var points2 by rememberSaveable { mutableStateOf(args.prefill("points2") ?: "7") }
    var relA by rememberSaveable { mutableStateOf(args.prefill("relA") ?: "10") }
    var relB by rememberSaveable { mutableStateOf(args.prefill("relB") ?: "12") }

    fun num(v: BigDecimal) = fmt.num(v, precision = maxOf(fmt.precision, 10))
    fun parseError(text: String): String? = when {
        text.isBlank() -> str(context, R.string.tools_algebra_error_enter_value)
        Num.parseOrNull(text) == null -> str(context, R.string.tools_algebra_error_valid_number)
        else -> null
    }

    val outcome: PercentOutcome = remember(
        fmt, mode, percent, value, wholePart, wholeWhole, from, to, finalValue,
        originalPercent, wasIncrease, base, changes, points1, points2, relA, relB, context,
    ) {
        when (mode) {
            PercentMode.PercentOf -> {
                val p = Num.parseOrNull(percent)
                val v = Num.parseOrNull(value)
                when {
                    p == null -> PercentOutcome(str(context, R.string.tools_algebra_result), error = str(context, R.string.tools_algebra_error_valid_percentage), formula = str(context, R.string.tools_algebra_percentage_formula_percent_of_incomplete))
                    v == null -> PercentOutcome(str(context, R.string.tools_algebra_result), error = str(context, R.string.tools_algebra_error_valid_number), formula = str(context, R.string.tools_algebra_percentage_formula_percent_of_incomplete))
                    else -> {
                        val result = PercentageEngine.percentOf(p, v)
                        PercentOutcome(
                            label = str(context, 
                                R.string.tools_algebra_percentage_label_percent_of,
                                num(p),
                                num(v),
                            ),
                            value = result.valueOrNull()?.let { num(it) },
                            raw = result.valueOrNull(),
                            rows = listOf(
                                str(context, R.string.tools_algebra_percentage_row_fraction) to num(p.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT)),
                                str(context, R.string.tools_algebra_percentage_row_base) to num(v),
                            ),
                            steps = listOf(
                                str(context, 
                                    R.string.tools_algebra_percentage_step_write_fraction,
                                    num(p),
                                ),
                                str(context, 
                                    R.string.tools_algebra_percentage_step_multiply_value,
                                    num(v),
                                    num(p),
                                ),
                                str(context, 
                                    R.string.tools_algebra_percentage_step_result,
                                    result.valueOrNull()?.let { num(it) } ?: "—",
                                ),
                            ),
                            formula = str(context, R.string.tools_algebra_percentage_formula_percent_of),
                            explanation = str(context, R.string.tools_algebra_percentage_explanation_percent_of),
                            variables = listOf(
                                str(context, R.string.tools_algebra_percentage_symbol_value) to str(context, R.string.tools_algebra_percentage_var_amount),
                                "p" to str(context, R.string.tools_algebra_percentage_var_p),
                            ),
                        )
                    }
                }
            }

            PercentMode.FindWhole -> {
                val p = Num.parseOrNull(percent)
                val part = Num.parseOrNull(wholePart)
                when {
                    p == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_whole), error = str(context, R.string.tools_algebra_error_valid_percentage), formula = "whole = part × 100 ÷ p")
                    part == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_whole), error = str(context, R.string.tools_algebra_percentage_error_valid_part), formula = "whole = part × 100 ÷ p")
                    p.signum() == 0 -> PercentOutcome(
                        str(context, R.string.tools_algebra_percentage_whole),
                        error = str(context, R.string.tools_algebra_percentage_error_zero_part),
                        formula = "whole = part × 100 ÷ p",
                    )
                    else -> {
                        val whole = part.multiply(BigDecimal("100")).divide(p, com.calcsuite.core.Num.EVAL_CONTEXT)
                        PercentOutcome(
                            label = str(context, 
                                R.string.tools_algebra_percentage_label_is_percent_of,
                                num(part),
                                num(p),
                            ),
                            value = num(whole),
                            raw = whole,
                            rows = listOf(str(context, R.string.tools_algebra_percentage_row_fraction) to num(p.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT))),
                            steps = listOf(
                                str(context, R.string.tools_algebra_percentage_step_part_formula),
                                str(context, R.string.tools_algebra_percentage_step_rearrange),
                                str(context, 
                                    R.string.tools_algebra_percentage_step_whole_calc,
                                    num(part),
                                    num(p),
                                    num(whole),
                                ),
                            ),
                            formula = "whole = part × 100 ÷ percentage",
                            explanation = str(context, R.string.tools_algebra_percentage_explanation_find_whole),
                        )
                    }
                }
            }

            PercentMode.WhatPercent -> {
                val part = Num.parseOrNull(wholePart)
                val whole = Num.parseOrNull(wholeWhole)
                when {
                    part == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage), error = str(context, R.string.tools_algebra_percentage_error_valid_part), formula = "p = part ÷ whole × 100")
                    whole == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage), error = str(context, R.string.tools_algebra_percentage_error_valid_whole), formula = "p = part ÷ whole × 100")
                    else -> {
                        val result = PercentageEngine.whatPercent(part, whole)
                        when (result) {
                            is CalcResult.Err -> PercentOutcome(
                                str(context, R.string.tools_algebra_percentage),
                                error = result.error.message, errorL10n = result.error.l10n,
                                formula = "p = part ÷ whole × 100",
                            )
                            is CalcResult.Ok -> PercentOutcome(
                                label = str(context, 
                                    R.string.tools_algebra_percentage_label_as_percentage,
                                    num(part),
                                    num(whole),
                                ),
                                value = num(result.value),
                                raw = result.value,
                                unit = "%",
                                rows = listOf(
                                    str(context, R.string.tools_algebra_ratio_label) to num(part.divide(whole, com.calcsuite.core.Num.EVAL_CONTEXT)),
                                    str(context, R.string.tools_algebra_percentage_row_fraction_of_whole) to "${num(part)} / ${num(whole)}",
                                ),
                                steps = listOf(
                                    str(context, 
                                        R.string.tools_algebra_percentage_step_divide_part,
                                        num(part),
                                        num(whole),
                                    ),
                                    str(context, R.string.tools_algebra_percentage_step_multiply_hundred),
                                    str(context, 
                                        R.string.tools_algebra_percentage_step_result_percent,
                                        num(result.value),
                                    ),
                                ),
                                formula = "percentage = part ÷ whole × 100",
                                explanation = str(context, R.string.tools_algebra_percentage_explanation_what_percent),
                                variables = listOf(
                                    "part" to str(context, R.string.tools_algebra_percentage_var_expressing),
                                    "whole" to str(context, R.string.tools_algebra_percentage_var_reference),
                                ),
                            )
                        }
                    }
                }
            }

            PercentMode.Change -> {
                val start = Num.parseOrNull(from)
                val end = Num.parseOrNull(to)
                when {
                    start == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_change), error = str(context, R.string.tools_algebra_percentage_error_starting), formula = "change % = (end − start) ÷ start × 100")
                    end == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_change), error = str(context, R.string.tools_algebra_percentage_error_final), formula = "change % = (end − start) ÷ start × 100")
                    else -> {
                        val increase = PercentageEngine.percentIncrease(start, end)
                        when (increase) {
                            is CalcResult.Err -> PercentOutcome(str(context, R.string.tools_algebra_percentage_change), error = increase.error.message, errorL10n = increase.error.l10n, formula = "change % = (end − start) ÷ start × 100")
                            is CalcResult.Ok -> {
                                val change = increase.value
                                val direction = if (change.percent.signum() > 0) {
                                    str(context, R.string.tools_algebra_percentage_increase)
                                } else if (change.percent.signum() < 0) {
                                    str(context, R.string.tools_algebra_percentage_decrease)
                                } else {
                                    str(context, R.string.tools_algebra_percentage_no_change)
                                }
                                PercentOutcome(
                                    label = str(context, 
                                        R.string.tools_algebra_percentage_label_change,
                                        num(start),
                                        num(end),
                                    ),
                                    value = num(change.percent),
                                    raw = change.percent,
                                    unit = "%",
                                    caption = str(context, 
                                        R.string.tools_algebra_percentage_caption_change,
                                        num(change.percent.abs()),
                                        direction,
                                    ),
                                    rows = listOf(
                                        str(context, R.string.tools_algebra_percentage_row_absolute_change) to num(change.change),
                                        str(context, R.string.tools_algebra_percentage_row_ratio_end_start) to num(end.divide(start, com.calcsuite.core.Num.EVAL_CONTEXT)),
                                        str(context, R.string.tools_algebra_percentage_row_double_change) to num(change.change.multiply(BigDecimal("2"))),
                                    ),
                                    steps = listOf(
                                        str(context, 
                                            R.string.tools_algebra_percentage_step_subtract,
                                            num(end),
                                            num(start),
                                            num(change.change),
                                        ),
                                        str(context, 
                                            R.string.tools_algebra_percentage_step_divide_start,
                                            num(change.change),
                                            num(start),
                                        ),
                                        str(context, 
                                            R.string.tools_algebra_percentage_step_multiply_percent,
                                            num(change.percent),
                                        ),
                                    ),
                                    formula = "change % = (end − start) ÷ start × 100",
                                    explanation = str(context, R.string.tools_algebra_percentage_explanation_change),
                                )
                            }
                        }
                    }
                }
            }

            PercentMode.Original -> {
                val final = Num.parseOrNull(finalValue)
                val p = Num.parseOrNull(originalPercent)
                when {
                    final == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_original_value), error = str(context, R.string.tools_algebra_percentage_error_final), formula = "original = final ÷ (1 ± p ÷ 100)")
                    p == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_original_value), error = str(context, R.string.tools_algebra_error_valid_percentage), formula = "original = final ÷ (1 ± p ÷ 100)")
                    else -> {
                        val recovered = PercentageEngine.recoverOriginal(final, p, wasIncrease)
                        when (recovered) {
                            is CalcResult.Err -> PercentOutcome(str(context, R.string.tools_algebra_percentage_original_value), error = recovered.error.message, errorL10n = recovered.error.l10n, formula = "original = final ÷ (1 ± p ÷ 100)")
                            is CalcResult.Ok -> {
                                val sign = if (wasIncrease) "+" else "−"
                                PercentOutcome(
                                    label = str(context, 
                                        R.string.tools_algebra_percentage_label_original,
                                        num(p),
                                        str(context, 
                                            if (wasIncrease) {
                                                R.string.tools_algebra_percentage_increase
                                            } else {
                                                R.string.tools_algebra_percentage_decrease
                                            },
                                        ),
                                    ),
                                    value = num(recovered.value),
                                    raw = recovered.value,
                                    rows = listOf(
                                        str(context, R.string.tools_algebra_percentage_row_multiplier) to "1 $sign ${num(p)} ÷ 100",
                                        str(context, R.string.tools_algebra_percentage_final_value) to num(final),
                                        str(context, R.string.tools_algebra_percentage_row_check) to num(recovered.value.multiply(
                                            if (wasIncrease) BigDecimal.ONE.add(p.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT))
                                            else BigDecimal.ONE.subtract(p.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT)),
                                            com.calcsuite.core.Num.EVAL_CONTEXT,
                                        )),
                                    ),
                                    steps = listOf(
                                        str(context, 
                                            R.string.tools_algebra_percentage_step_final_formula,
                                            sign,
                                            num(p),
                                        ),
                                        str(context, 
                                            R.string.tools_algebra_percentage_step_original_formula,
                                            sign,
                                            num(p),
                                        ),
                                        str(context, 
                                            R.string.tools_algebra_percentage_step_original_calc,
                                            num(final),
                                            num(if (wasIncrease) BigDecimal.ONE.add(p.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT)) else BigDecimal.ONE.subtract(p.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT))),
                                            num(recovered.value),
                                        ),
                                    ),
                                    formula = "original = final ÷ (1 ± percentage ÷ 100)",
                                    explanation = str(context, R.string.tools_algebra_percentage_explanation_original),
                                )
                            }
                        }
                    }
                }
            }

            PercentMode.Successive -> {
                val start = Num.parseOrNull(base)
                val parsedChanges = AverageEngine.parseDataset(changes, decimalComma)
                when {
                    start == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_final_value), error = str(context, R.string.tools_algebra_percentage_error_starting), formula = "final = base × (1 + c₁ ÷ 100) × (1 + c₂ ÷ 100) × …")
                    parsedChanges is CalcResult.Err -> PercentOutcome(str(context, R.string.tools_algebra_percentage_final_value), error = parsedChanges.error.message, errorL10n = parsedChanges.error.l10n, formula = "final = base × (1 + c₁ ÷ 100) × (1 + c₂ ÷ 100) × …")
                    else -> {
                        val list = (parsedChanges as CalcResult.Ok).value
                        val result = PercentageEngine.successiveChange(start, list)
                        when (result) {
                            is CalcResult.Err -> PercentOutcome(str(context, R.string.tools_algebra_percentage_final_value), error = result.error.message, errorL10n = result.error.l10n, formula = "final = base × (1 + c₁ ÷ 100) × (1 + c₂ ÷ 100) × …")
                            is CalcResult.Ok -> {
                                val change = result.value
                                var running: BigDecimal = start
                                val runningRows = list.map { step ->
                                    running = running.multiply(
                                        BigDecimal.ONE.add(step.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT)),
                                        com.calcsuite.core.Num.EVAL_CONTEXT,
                                    )
                                    str(context, 
                                        R.string.tools_algebra_percentage_row_after,
                                        "${if (step.signum() >= 0) "+" else ""}${num(step)}",
                                    ) to num(running)
                                }
                                PercentOutcome(
                                    label = pluralStr(context, 
                                        R.plurals.tools_algebra_percentage_label_final,
                                        list.size,
                                        list.size,
                                    ),
                                    value = num(change.finalValue),
                                    raw = change.finalValue,
                                    caption = str(context, 
                                        R.string.tools_algebra_percentage_caption_effective,
                                        "${if (change.percent.signum() >= 0) "+" else ""}${num(change.percent)}",
                                    ),
                                    rows = runningRows + listOf(
                                        str(context, R.string.tools_algebra_percentage_row_total_change) to num(change.change),
                                        str(context, R.string.tools_algebra_percentage_row_simple_sum) to num(list.fold(BigDecimal.ZERO) { acc, item -> acc.add(item) }),
                                    ),
                                    steps = buildList {
                                        add(str(context, R.string.tools_algebra_percentage_step_start, num(start)))
                                        list.forEach {
                                            add(str(context, 
                                                R.string.tools_algebra_percentage_step_apply,
                                                "${if (it.signum() >= 0) "+" else ""}${num(it)}",
                                                num(BigDecimal.ONE.add(it.divide(BigDecimal("100"), com.calcsuite.core.Num.EVAL_CONTEXT))),
                                            ))
                                        }
                                        add(str(context, R.string.tools_algebra_percentage_step_final, num(change.finalValue)))
                                        add(str(context, 
                                            R.string.tools_algebra_percentage_step_compound,
                                            num(list.fold(BigDecimal.ZERO) { a, b -> a.add(b) }),
                                            num(change.percent),
                                        ))
                                    },
                                    formula = "final = base × Π(1 + changeᵢ ÷ 100)",
                                    explanation = str(context, R.string.tools_algebra_percentage_explanation_successive),
                                    variables = listOf(
                                        "base" to str(context, R.string.tools_algebra_percentage_var_starting),
                                        "changeᵢ" to str(context, R.string.tools_algebra_percentage_var_signed),
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            PercentMode.Points -> {
                val first = Num.parseOrNull(points1)
                val second = Num.parseOrNull(points2)
                when {
                    first == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_difference), error = str(context, R.string.tools_algebra_percentage_error_first_percentage), formula = "points = p₁ − p₂")
                    second == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_difference), error = str(context, R.string.tools_algebra_percentage_error_second_percentage), formula = "points = p₁ − p₂")
                    else -> {
                        val points = PercentageEngine.percentagePoints(first, second)
                        PercentOutcome(
                            label = str(context, 
                                R.string.tools_algebra_percentage_label_compared,
                                num(first),
                                num(second),
                            ),
                            value = num(points),
                            raw = points,
                            unit = str(context, R.string.tools_algebra_percentage_unit_points),
                            rows = listOf(
                                str(context, R.string.tools_algebra_percentage_row_reversed) to num(PercentageEngine.percentagePoints(second, first)),
                                str(context, R.string.tools_algebra_percentage_row_relative_change, num(second)) to num(
                                    if (second.signum() == 0) BigDecimal.ZERO
                                    else points.multiply(BigDecimal("100")).divide(second, com.calcsuite.core.Num.EVAL_CONTEXT),
                                ) + "%",
                            ),
                            steps = listOf(
                                str(context, R.string.tools_algebra_percentage_step_subtract_second),
                                str(context, 
                                    R.string.tools_algebra_percentage_step_points_calc,
                                    num(first),
                                    num(second),
                                    num(points),
                                ),
                                str(context, R.string.tools_algebra_percentage_step_points_meaning),
                            ),
                            formula = "percentage points = p₁ − p₂",
                            explanation = str(context, R.string.tools_algebra_percentage_explanation_points),
                            variables = listOf(
                                "p₁" to str(context, R.string.tools_algebra_percentage_var_later),
                                "p₂" to str(context, R.string.tools_algebra_percentage_var_earlier),
                            ),
                        )
                    }
                }
            }

            PercentMode.Relative -> {
                val first = Num.parseOrNull(relA)
                val second = Num.parseOrNull(relB)
                when {
                    first == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_relative_difference), error = str(context, R.string.tools_algebra_percentage_error_first_value), formula = "|a − b| ÷ |(a + b) ÷ 2| × 100")
                    second == null -> PercentOutcome(str(context, R.string.tools_algebra_percentage_relative_difference), error = str(context, R.string.tools_algebra_percentage_error_second_value), formula = "|a − b| ÷ |(a + b) ÷ 2| × 100")
                    else -> {
                        val result = PercentageEngine.relativePercentDifference(first, second)
                        when (result) {
                            is CalcResult.Err -> PercentOutcome(str(context, R.string.tools_algebra_percentage_relative_difference), error = result.error.message, errorL10n = result.error.l10n, formula = "|a − b| ÷ |(a + b) ÷ 2| × 100")
                            is CalcResult.Ok -> PercentOutcome(
                                label = str(context, 
                                    R.string.tools_algebra_percentage_label_relative,
                                    num(first),
                                    num(second),
                                ),
                                value = num(result.value),
                                raw = result.value,
                                unit = "%",
                                rows = listOf(
                                    str(context, R.string.tools_algebra_percentage_row_absolute_difference) to num(first.subtract(second).abs()),
                                    str(context, R.string.tools_algebra_percentage_row_mean_reference) to num(first.add(second).divide(BigDecimal("2"), com.calcsuite.core.Num.EVAL_CONTEXT)),
                                ),
                                steps = listOf(
                                    str(context, 
                                        R.string.tools_algebra_percentage_step_abs_difference,
                                        num(first),
                                        num(second),
                                        num(first.subtract(second).abs()),
                                    ),
                                    str(context, 
                                        R.string.tools_algebra_percentage_step_mean,
                                        num(first),
                                        num(second),
                                        num(first.add(second).divide(BigDecimal("2"), com.calcsuite.core.Num.EVAL_CONTEXT)),
                                    ),
                                    str(context, 
                                        R.string.tools_algebra_percentage_step_scale_hundred,
                                        num(result.value),
                                    ),
                                ),
                                formula = "relative difference = |a − b| ÷ |(a + b) ÷ 2| × 100",
                                explanation = str(context, R.string.tools_algebra_percentage_explanation_relative),
                            )
                        }
                    }
                }
            }
        }
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        // The Italian description is two lines at bodySmall; keep the final
        // word visible without changing any locale string.
        subtitleFontSize = 10.sp,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        actions = {
            TextButton(onClick = {
                when (mode) {
                    PercentMode.PercentOf -> { percent = "15"; value = "200" }
                    PercentMode.FindWhole -> { percent = "25"; wholePart = "50" }
                    PercentMode.WhatPercent -> { wholePart = "50"; wholeWhole = "200" }
                    PercentMode.Change -> { from = "120"; to = "150" }
                    PercentMode.Original -> { finalValue = "132"; originalPercent = "10"; wasIncrease = true }
                    PercentMode.Successive -> { base = "100"; changes = if (decimalComma) "+10; -10" else "+10, -10" }
                    PercentMode.Points -> { points1 = "5"; points2 = "7" }
                    PercentMode.Relative -> { relA = "10"; relB = "12" }
                }
            }) { Text(stringResource(R.string.tools_algebra_reset)) }
        },
    ) {
        SegmentedChoice(
            options = listOf(
                PercentMode.PercentOf.name to stringResource(R.string.tools_algebra_percentage_mode_percent_of),
                PercentMode.FindWhole.name to stringResource(R.string.tools_algebra_percentage_mode_find_whole),
                PercentMode.WhatPercent.name to stringResource(R.string.tools_algebra_percentage_mode_what_percent),
                PercentMode.Change.name to stringResource(R.string.tools_algebra_percentage_change),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            label = stringResource(R.string.tools_algebra_mode),
        )
        SegmentedChoice(
            options = listOf(
                PercentMode.Original.name to stringResource(R.string.tools_algebra_percentage_mode_original),
                PercentMode.Successive.name to stringResource(R.string.tools_algebra_percentage_mode_successive),
                PercentMode.Points.name to stringResource(R.string.tools_algebra_percentage_mode_points),
                PercentMode.Relative.name to stringResource(R.string.tools_algebra_percentage_mode_relative),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            // 20-F03: every segmented row carries its group label.
            label = stringResource(R.string.tools_algebra_mode),
        )

        when (mode) {
            PercentMode.PercentOf -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage), percent, { percent = it }, unit = "%", error = parseError(percent))
                NumberField(stringResource(R.string.tools_algebra_value), value, { value = it }, error = parseError(value))
            }
            PercentMode.FindWhole -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_part), wholePart, { wholePart = it }, error = parseError(wholePart))
                NumberField(stringResource(R.string.tools_algebra_percentage), percent, { percent = it }, unit = "%", error = parseError(percent))
            }
            PercentMode.WhatPercent -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_part), wholePart, { wholePart = it }, error = parseError(wholePart))
                NumberField(stringResource(R.string.tools_algebra_percentage_whole_reference), wholeWhole, { wholeWhole = it }, error = parseError(wholeWhole))
            }
            PercentMode.Change -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_starting_value), from, { from = it }, error = parseError(from))
                NumberField(stringResource(R.string.tools_algebra_percentage_final_value), to, { to = it }, error = parseError(to))
            }
            PercentMode.Original -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_final_value), finalValue, { finalValue = it }, error = parseError(finalValue))
                NumberField(stringResource(R.string.tools_algebra_percentage_percentage_change), originalPercent, { originalPercent = it }, unit = "%", error = parseError(originalPercent))
                ToggleRow(
                    stringResource(R.string.tools_algebra_percentage_increase_toggle),
                    wasIncrease,
                    { wasIncrease = it },
                    description = stringResource(R.string.tools_algebra_percentage_decrease_hint),
                )
            }
            PercentMode.Successive -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_starting_value), base, { base = it }, error = parseError(base))
                PlainField(
                    label = stringResource(R.string.tools_algebra_percentage_changes),
                    value = changes,
                    onValueChange = { changes = it },
                    placeholder = if (decimalComma) "+10; -10" else "+10, -10",
                    error = when (val parsed = AverageEngine.parseDataset(changes, decimalComma)) {
                        is CalcResult.Err -> localizedEngineError(parsed.error)
                        is CalcResult.Ok -> null
                    },
                )
                InfoNote(stringResource(R.string.tools_algebra_percentage_changes_note))
            }
            PercentMode.Points -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_first_percentage), points1, { points1 = it }, unit = "%", error = parseError(points1))
                NumberField(stringResource(R.string.tools_algebra_percentage_second_percentage), points2, { points2 = it }, unit = "%", error = parseError(points2))
            }
            PercentMode.Relative -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(stringResource(R.string.tools_algebra_percentage_first_value), relA, { relA = it }, error = parseError(relA))
                NumberField(stringResource(R.string.tools_algebra_percentage_second_value), relB, { relB = it }, error = parseError(relB))
            }
        }

        val savedTitle = stringResource(
            R.string.tools_algebra_percentage_saved,
            outcome.label,
            modeLabel(context, mode),
        )
        ResultCard(
            label = outcome.label,
            value = outcome.value,
            unit = outcome.unit,
            caption = outcome.caption,
            error = localizedEngineError(outcome.errorL10n, outcome.error),
            onCopy = { copy(it, outcome.label) },
            copyValue = outcome.raw?.let { Num.formatForCopy(it) },
            onSave = outcome.raw?.let { raw ->
                {
                    args.onRecord.record(
                        savedTitle,
                        outcome.unit?.let { unit -> "${Num.formatForCopy(raw)} $unit" } ?: Num.formatForCopy(raw),
                        mapOf(
                            "mode" to modeName,
                            "percent" to percent,
                            "value" to value,
                            "wholePart" to wholePart,
                            "wholeWhole" to wholeWhole,
                            "from" to from,
                            "to" to to,
                            "finalValue" to finalValue,
                            "originalPercent" to originalPercent,
                            "wasIncrease" to wasIncrease.toString(),
                            "base" to base,
                            "changes" to changes,
                            "points1" to points1,
                            "points2" to points2,
                            "relA" to relA,
                            "relB" to relB,
                        ),
                    )
                }
            },
        )

        if (outcome.rows.isNotEmpty()) {
            Column(Modifier.fillMaxWidth()) {
                outcome.rows.forEach { (label, rowValue) -> ResultRow(label, rowValue) }
            }
        }

        FormulaCard(
            formula = outcome.formula,
            explanation = outcome.explanation,
            variables = outcome.variables,
        )

        ExplanationCards(
            AlgebraExplanationsBasic.percentageExplanation(
                modeName = mode.name,
                steps = outcome.steps,
            ),
        )
    }
}

private fun modeLabel(context: android.content.Context, mode: PercentMode): String = when (mode) {
    PercentMode.PercentOf -> str(context, R.string.tools_algebra_percentage_saved_percent_of)
    PercentMode.FindWhole -> str(context, R.string.tools_algebra_percentage_saved_find_whole)
    PercentMode.WhatPercent -> str(context, R.string.tools_algebra_percentage_saved_what_percent)
    PercentMode.Change -> str(context, R.string.tools_algebra_percentage_saved_change)
    PercentMode.Original -> str(context, R.string.tools_algebra_percentage_saved_original)
    PercentMode.Successive -> str(context, R.string.tools_algebra_percentage_saved_successive)
    PercentMode.Points -> str(context, R.string.tools_algebra_percentage_saved_points)
    PercentMode.Relative -> str(context, R.string.tools_algebra_percentage_saved_relative)
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)


private fun pluralStr(context: Context, @PluralsRes id: Int, quantity: Int, vararg args: Any): String = context.resources.getQuantityString(id, quantity, *args)
