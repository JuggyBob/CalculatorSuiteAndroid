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
import com.calcsuite.engine.algebra.AverageEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.localizedEngineError

private enum class AverageMode { Mean, Weighted, Median, Mode, Geometric }

private data class ModeOutcome(
    val label: String,
    val value: BigDecimal?,
    val caption: String? = null,
    val error: String? = null,
    val errorL10n: EngineErrorMessage? = null,
    val steps: List<String> = emptyList(),
    val formula: String,
    val explanation: String,
    val variables: List<Pair<String, String>> = emptyList(),
)

@Composable
fun AverageToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val context = LocalContext.current

    var modeName by rememberSaveable { mutableStateOf(AverageMode.entries.firstOrNull { it.name == args.prefill("mode") }?.name ?: AverageMode.Mean.name) }
    val mode = AverageMode.valueOf(modeName)
    // 20-F07: with a comma decimal mark, commas are decimals, not separators.
    val decimalComma = fmt.decimalSeparator == ','
    var dataset by rememberSaveable { mutableStateOf(args.prefill("dataset") ?: if (decimalComma) "2; 4; 6" else "2, 4, 6") }
    var weights by rememberSaveable { mutableStateOf(args.prefill("weights") ?: if (decimalComma) "1; 1; 1" else "1, 1, 1") }

    fun num(v: BigDecimal) = fmt.num(v, precision = maxOf(fmt.precision, 10))

    val parsed = AverageEngine.parseDataset(dataset, decimalComma)
    val parsedWeights = AverageEngine.parseDataset(weights, decimalComma)
    val values = (parsed as? CalcResult.Ok)?.value
    val weightValues = (parsedWeights as? CalcResult.Ok)?.value
    val datasetError = (parsed as? CalcResult.Err)?.error?.message
    val datasetErrorL10n = (parsed as? CalcResult.Err)?.error?.l10n
    val weightError: String? = when {
        mode != AverageMode.Weighted -> null
        parsedWeights is CalcResult.Err -> parsedWeights.error.message
        values != null && weightValues != null && values.size != weightValues.size ->
            stringResource(
                R.string.tools_algebra_average_error_weights_count,
                values.size,
                weightValues.size,
            )
        else -> null
    }
    val weightErrorL10n: EngineErrorMessage? = when {
        mode != AverageMode.Weighted -> null
        parsedWeights is CalcResult.Err -> parsedWeights.error.l10n
        else -> null
    }

    val summary = values?.let { AverageEngine.summarize(it).valueOrNull() }
    val datasetErrorText = localizedEngineError(datasetErrorL10n, datasetError)

    val outcome: ModeOutcome = remember(fmt, mode, dataset, weights, context) {
        val baseFormula = str(context, R.string.tools_algebra_average_formula_mean)
        if (values == null) {
            return@remember ModeOutcome(
                label = str(context, R.string.tools_algebra_result),
                value = null,
                error = datasetErrorText
                    ?: str(context, R.string.tools_algebra_average_error_enter_data),
                formula = baseFormula,
                explanation = str(context, R.string.tools_algebra_average_data_explanation),
            )
        }
        when (mode) {
            AverageMode.Mean -> {
                val mean = AverageEngine.arithmeticMean(values)
                val sum = num(values.fold(BigDecimal.ZERO) { a, b -> a.add(b) })
                ModeOutcome(
                    label = pluralStr(context, 
                        R.plurals.tools_algebra_average_arithmetic_label,
                        values.size,
                        values.size,
                    ),
                    value = (mean as? CalcResult.Ok)?.value,
                    error = (mean as? CalcResult.Err)?.error?.message,
                    errorL10n = (mean as? CalcResult.Err)?.error?.l10n,
                    steps = listOf(
                        str(context, 
                            R.string.tools_algebra_average_step_add,
                            values.joinToString(" + ") { num(it) },
                            sum,
                        ),
                        str(context, 
                            R.string.tools_algebra_average_step_divide_count,
                            sum,
                            values.size,
                        ),
                    ),
                    formula = baseFormula,
                    explanation = str(context, R.string.tools_algebra_average_explanation_mean),
                    variables = listOf(
                        "Σxᵢ" to str(context, R.string.tools_algebra_average_var_sum),
                        "n" to str(context, R.string.tools_algebra_average_var_count),
                    ),
                )
            }

            AverageMode.Weighted -> {
                if (weightValues == null || weightValues.size != values.size) {
                    ModeOutcome(
                        label = str(context, R.string.tools_algebra_average_weighted_mean),
                        value = null,
                        error = weightError
                            ?: str(context, R.string.tools_algebra_average_error_weights_nonnegative),
                        formula = str(context, R.string.tools_algebra_average_formula_weighted),
                        explanation = str(context, R.string.tools_algebra_average_explanation_weighted_short),
                    )
                } else {
                    val result = AverageEngine.weightedMean(values, weightValues)
                    when (result) {
                        is CalcResult.Ok -> ModeOutcome(
                            label = pluralStr(context, 
                                R.plurals.tools_algebra_average_weighted_label,
                                values.size,
                                values.size,
                            ),
                            value = result.value.mean,
                            caption = str(context, 
                                R.string.tools_algebra_average_caption_total_weight,
                                num(result.value.weightSum),
                            ),
                            steps = listOf(
                                str(context, 
                                    R.string.tools_algebra_average_step_multiply_weight,
                                    values.zip(weightValues).joinToString(", ") { (v, w) ->
                                        "${num(v)}×${num(w)}"
                                    },
                                ),
                                str(context, 
                                    R.string.tools_algebra_average_step_products_sum,
                                    num(result.value.weightedSum),
                                ),
                                str(context, 
                                    R.string.tools_algebra_average_step_divide_weight,
                                    num(result.value.weightedSum),
                                    num(result.value.weightSum),
                                ),
                            ),
                            formula = str(context, R.string.tools_algebra_average_formula_weighted),
                            explanation = str(context, R.string.tools_algebra_average_explanation_weighted),
                        )
                        is CalcResult.Err -> ModeOutcome(
                            label = str(context, R.string.tools_algebra_average_weighted_mean),
                            value = null,
                            error = result.error.message,
                            errorL10n = result.error.l10n,
                            formula = str(context, R.string.tools_algebra_average_formula_weighted),
                            explanation = str(context, R.string.tools_algebra_average_explanation_weighted_contributes),
                        )
                    }
                }
            }

            AverageMode.Median -> {
                val median = AverageEngine.median(values)
                val sorted = values.sorted()
                val middle = if (values.size % 2 == 1) {
                    str(context, 
                        R.string.tools_algebra_average_median_middle_odd,
                        num(sorted[sorted.size / 2]),
                    )
                } else {
                    str(context, 
                        R.string.tools_algebra_average_median_middle_even,
                        num(sorted[sorted.size / 2 - 1]),
                        num(sorted[sorted.size / 2]),
                    )
                }
                ModeOutcome(
                    label = pluralStr(context, 
                        R.plurals.tools_algebra_average_median_label,
                        values.size,
                        values.size,
                    ),
                    value = (median as? CalcResult.Ok)?.value,
                    error = (median as? CalcResult.Err)?.error?.message,
                    errorL10n = (median as? CalcResult.Err)?.error?.l10n,
                    steps = listOf(
                        str(context, 
                            R.string.tools_algebra_average_step_sort,
                            sorted.joinToString(", ") { num(it) },
                        ),
                        str(context, 
                            R.string.tools_algebra_average_step_with_count,
                            values.size,
                            middle,
                        ),
                    ),
                    formula = str(context, R.string.tools_algebra_average_formula_median),
                    explanation = str(context, R.string.tools_algebra_average_explanation_median),
                )
            }

            AverageMode.Mode -> {
                val modes = AverageEngine.mode(values)
                when (modes) {
                    is CalcResult.Ok -> if (modes.value.isEmpty()) {
                        ModeOutcome(
                            label = str(context, R.string.tools_algebra_average_mode),
                            value = null,
                            caption = str(context, R.string.tools_algebra_average_caption_no_mode),
                            formula = str(context, R.string.tools_algebra_average_formula_mode),
                            explanation = str(context, R.string.tools_algebra_average_explanation_no_mode),
                        )
                    } else {
                        ModeOutcome(
                            label = if (modes.value.size == 1) {
                                str(context, R.string.tools_algebra_average_mode)
                            } else {
                                str(context, 
                                    R.string.tools_algebra_average_modes_count,
                                    modes.value.size,
                                )
                            },
                            value = null,
                            caption = modes.value.joinToString(", ") { num(it) },
                            steps = listOf(
                                str(context, R.string.tools_algebra_average_step_count_frequency),
                                if (modes.value.size == 1) {
                                    str(context, 
                                        R.string.tools_algebra_average_step_appears_most,
                                        num(modes.value[0]),
                                    )
                                } else {
                                    str(context, 
                                        R.string.tools_algebra_average_step_shared_frequency,
                                        modes.value.joinToString(", ") { num(it) },
                                    )
                                },
                            ),
                            formula = str(context, R.string.tools_algebra_average_formula_mode),
                            explanation = str(context, R.string.tools_algebra_average_explanation_mode),
                        )
                    }
                    is CalcResult.Err -> ModeOutcome(
                        label = str(context, R.string.tools_algebra_average_mode),
                        value = null,
                        error = modes.error.message,
                        errorL10n = modes.error.l10n,
                        formula = str(context, R.string.tools_algebra_average_formula_mode),
                        explanation = str(context, R.string.tools_algebra_average_explanation_mode),
                    )
                }
            }

            AverageMode.Geometric -> {
                val result = AverageEngine.geometricMean(values)
                when (result) {
                    is CalcResult.Ok -> ModeOutcome(
                        label = pluralStr(context, 
                            R.plurals.tools_algebra_average_geometric_label,
                            values.size,
                            values.size,
                        ),
                        value = result.value,
                        caption = if (result.value.precision() >= 15) {
                            str(context, R.string.tools_algebra_average_caption_irrational)
                        } else {
                            null
                        },
                        steps = listOf(
                            str(context, 
                                R.string.tools_algebra_average_step_multiply_values,
                                values.joinToString(" × ") { num(it) },
                                num(values.fold(BigDecimal.ONE) { a, b -> a.multiply(b) }),
                            ),
                            str(context, 
                                R.string.tools_algebra_average_step_nth_root,
                                values.size,
                            ),
                        ),
                        formula = str(context, R.string.tools_algebra_average_formula_geometric),
                        explanation = str(context, R.string.tools_algebra_average_explanation_geometric),
                    )
                    is CalcResult.Err -> ModeOutcome(
                        label = str(context, R.string.tools_algebra_average_geometric_mean),
                        value = null,
                        error = result.error.message,
                        errorL10n = result.error.l10n,
                        formula = str(context, R.string.tools_algebra_average_formula_geometric),
                        explanation = str(context, R.string.tools_algebra_average_explanation_geometric),
                    )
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
                dataset = if (decimalComma) "2; 4; 6" else "2, 4, 6"
                weights = if (decimalComma) "1; 1; 1" else "1, 1, 1"
            }) {
                Text(stringResource(R.string.tools_algebra_reset))
            }
        },
    ) {
        SegmentedChoice(
            options = listOf(
                AverageMode.Mean.name to stringResource(R.string.tools_algebra_average_mean),
                AverageMode.Weighted.name to stringResource(R.string.tools_algebra_average_weighted),
                AverageMode.Median.name to stringResource(R.string.tools_algebra_average_median),
                AverageMode.Mode.name to stringResource(R.string.tools_algebra_average_mode),
                AverageMode.Geometric.name to stringResource(R.string.tools_algebra_average_geometric),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            // 20-F03: this selector chooses the average mode, not a result.
            label = stringResource(R.string.tools_algebra_mode),
        )

        PlainField(
            label = stringResource(R.string.tools_algebra_data_set),
            value = dataset,
            onValueChange = { dataset = it },
            placeholder = if (decimalComma) "2; 4; 6" else "2, 4, 6",
            error = datasetErrorText,
            singleLine = false,
            monospace = true,
            imeAction = androidx.compose.ui.text.input.ImeAction.Next,
        )

        if (mode == AverageMode.Weighted) {
            PlainField(
                label = stringResource(R.string.tools_algebra_weights),
                value = weights,
                onValueChange = { weights = it },
                placeholder = if (decimalComma) "1; 1; 1" else "1, 1, 1",
                error = localizedEngineError(weightErrorL10n, weightError),
                singleLine = false,
                monospace = true,
            )
        }

        ResultCard(
            label = outcome.label,
            value = outcome.value?.let { num(it) },
            caption = outcome.caption,
            error = localizedEngineError(outcome.errorL10n, outcome.error),
            onCopy = { copy(it, outcome.label) },
            copyValue = outcome.value?.let { Num.formatForCopy(it) },
            onSave = outcome.value?.let { value ->
                {
                    args.onRecord.record(
                        pluralStr(context, 
                            R.plurals.tools_algebra_average_saved,
                            values?.size ?: 0,
                            averageModeLabel(context, mode),
                            values?.size ?: 0,
                        ),
                        Num.formatForCopy(value),
                        mapOf(
                            "mode" to modeName,
                            "dataset" to dataset,
                            "weights" to weights,
                        ),
                    )
                }
            },
        )

        if (summary != null) {
            SectionCard(title = stringResource(R.string.tools_algebra_data_summary)) {
                ResultRow(stringResource(R.string.tools_algebra_count), summary.count.toString())
                ResultRow(stringResource(R.string.tools_algebra_sum), num(summary.sum))
                ResultRow(stringResource(R.string.tools_algebra_minimum), num(summary.min))
                ResultRow(stringResource(R.string.tools_algebra_maximum), num(summary.max))
                ResultRow(stringResource(R.string.tools_algebra_sorted), summary.sorted.joinToString(", ") { num(it) })
                val modes = AverageEngine.mode(summary.values).valueOrNull()
                ResultRow(
                    stringResource(R.string.tools_algebra_modes),
                    if (modes.isNullOrEmpty()) {
                        stringResource(R.string.tools_algebra_none_unique)
                    } else {
                        modes.joinToString(", ") { num(it) }
                    },
                )
            }
        }

        if (mode == AverageMode.Weighted && values != null && weightValues != null && values.size == weightValues.size) {
            Column(Modifier.fillMaxWidth()) {
                values.zip(weightValues).forEachIndexed { index, (value, weight) ->
                    ResultRow(
                        stringResource(R.string.tools_algebra_value_weight_row, index + 1),
                        "${num(value)} × ${num(weight)} = ${num(value.multiply(weight))}",
                    )
                }
            }
        }

        FormulaCard(
            formula = outcome.formula,
            explanation = outcome.explanation,
            variables = outcome.variables,
        )

        InfoNote(stringResource(R.string.tools_algebra_average_note))

        ExplanationCards(
            AlgebraExplanationsBasic.averageExplanation(
                modeName = mode.name,
                steps = outcome.steps,
            ),
        )
    }
}

private fun averageModeLabel(context: android.content.Context, mode: AverageMode): String = when (mode) {
    AverageMode.Mean -> str(context, R.string.tools_algebra_average_saved_mean)
    AverageMode.Weighted -> str(context, R.string.tools_algebra_average_saved_weighted)
    AverageMode.Median -> str(context, R.string.tools_algebra_average_saved_median)
    AverageMode.Mode -> str(context, R.string.tools_algebra_average_saved_mode)
    AverageMode.Geometric -> str(context, R.string.tools_algebra_average_saved_geometric)
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)


private fun pluralStr(context: Context, @PluralsRes id: Int, quantity: Int, vararg args: Any): String = context.resources.getQuantityString(id, quantity, *args)
