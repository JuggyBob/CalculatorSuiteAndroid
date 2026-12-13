package com.calcsuite.ui.tools.algebra

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.CombinatoricsEngine
import com.calcsuite.engine.algebra.ProbabilityResult
import com.calcsuite.engine.algebra.SelectionResult
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.theme.LocalNumberTextStyle
import com.calcsuite.ui.tools.ToolArgs
import java.math.BigDecimal
import java.math.BigInteger
import com.calcsuite.ui.tools.prefill
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.localizedEngineError

private enum class ComboMode { Combination, Permutation, Probability }

@Composable
fun CombinatoricsToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()

    var modeName by rememberSaveable { mutableStateOf(ComboMode.entries.firstOrNull { it.name == args.prefill("mode") }?.name ?: ComboMode.Combination.name) }
    val mode = ComboMode.valueOf(modeName)
    var nText by rememberSaveable { mutableStateOf(args.prefill("nText", "n") ?: "5") }
    var rText by rememberSaveable { mutableStateOf(args.prefill("rText", "r") ?: "2") }
    var populationText by rememberSaveable { mutableStateOf(args.prefill("populationText") ?: "49") }
    var specialText by rememberSaveable { mutableStateOf(args.prefill("specialText") ?: "6") }
    var drawsText by rememberSaveable { mutableStateOf(args.prefill("drawsText") ?: "6") }
    var matchesText by rememberSaveable { mutableStateOf(args.prefill("matchesText") ?: "6") }

    fun num(v: BigDecimal) = fmt.num(v, precision = maxOf(fmt.precision, 10))

    val n = Num.parseIntOrNull(nText)
    val r = Num.parseIntOrNull(rText)
    val population = Num.parseIntOrNull(populationText)
    val special = Num.parseIntOrNull(specialText)
    val draws = Num.parseIntOrNull(drawsText)
    val matches = Num.parseIntOrNull(matchesText)

    fun plainProbability(value: BigDecimal): String =
        value.stripTrailingZeros().toPlainString()

    val selectionResult: CalcResult<SelectionResult>? =
        if (mode != ComboMode.Probability && n != null && r != null) {
            when (mode) {
                ComboMode.Combination -> CombinatoricsEngine.combinations(n, r)
                ComboMode.Permutation -> CombinatoricsEngine.permutations(n, r)
                ComboMode.Probability -> null
            }
        } else {
            null
        }
    val selection = (selectionResult as? CalcResult.Ok)?.value
    val selectionError = (selectionResult as? CalcResult.Err)?.error?.message
    val selectionErrorL10n = (selectionResult as? CalcResult.Err)?.error?.l10n

    val probabilityResult: CalcResult<ProbabilityResult>? =
        if (mode == ComboMode.Probability &&
            population != null && special != null && draws != null && matches != null
        ) {
            CombinatoricsEngine.selectionProbability(population, special, draws, matches)
        } else {
            null
        }
    val probability = (probabilityResult as? CalcResult.Ok)?.value
    val probabilityError = (probabilityResult as? CalcResult.Err)?.error?.message
    val probabilityErrorL10n = (probabilityResult as? CalcResult.Err)?.error?.l10n

    val resultText: String? = when (mode) {
        ComboMode.Probability -> probability?.let { plainProbability(it.probability) }
        else -> selection?.value?.toString()
    }
    val resultLabel: String = when (mode) {
        ComboMode.Combination -> stringResource(R.string.tools_algebra_combo_combinations)
        ComboMode.Permutation -> stringResource(R.string.tools_algebra_combo_permutations)
        ComboMode.Probability -> stringResource(R.string.tools_algebra_probability)
    }
    val errorText: String? = when {
        mode == ComboMode.Probability -> probabilityError
        n == null -> if (nText.isBlank()) {
            stringResource(R.string.tools_algebra_combo_error_enter_n)
        } else {
            stringResource(R.string.tools_algebra_combo_error_n_whole)
        }
        r == null -> if (rText.isBlank()) {
            stringResource(R.string.tools_algebra_combo_error_enter_r)
        } else {
            stringResource(R.string.tools_algebra_combo_error_r_whole)
        }
        else -> selectionError
    }
    val errorL10n: EngineErrorMessage? = when {
        mode == ComboMode.Probability -> probabilityErrorL10n
        n == null || r == null -> null
        else -> selectionErrorL10n
    }
    val savedTitle = when (mode) {
        ComboMode.Combination -> stringResource(
            R.string.tools_algebra_combo_saved_combination,
            nText,
            rText,
        )
        ComboMode.Permutation -> stringResource(
            R.string.tools_algebra_combo_saved_permutation,
            nText,
            rText,
        )
        ComboMode.Probability -> stringResource(
            R.string.tools_algebra_combo_saved_probability,
            matchesText,
            drawsText,
            populationText,
            specialText,
        )
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        actions = {
            TextButton(onClick = {
                nText = "5"; rText = "2"
                populationText = "49"; specialText = "6"; drawsText = "6"; matchesText = "6"
            }) { Text(stringResource(R.string.tools_algebra_reset)) }
        },
    ) {
        SegmentedChoice(
            options = listOf(
                ComboMode.Combination.name to "nCr",
                ComboMode.Permutation.name to "nPr",
                ComboMode.Probability.name to stringResource(R.string.tools_algebra_probability),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            label = stringResource(R.string.tools_algebra_mode),
        )

        if (mode == ComboMode.Probability) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(
                    stringResource(R.string.tools_algebra_combo_population),
                    populationText,
                    { populationText = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(populationText) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_combo_special),
                    specialText,
                    { specialText = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(specialText) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_combo_drawn),
                    drawsText,
                    { drawsText = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(drawsText) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_combo_matches),
                    matchesText,
                    { matchesText = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(matchesText) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
            }
            InfoNote(stringResource(R.string.tools_algebra_combo_note))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(
                    stringResource(R.string.tools_algebra_combo_pool_size),
                    nText,
                    { nText = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(nText) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
                NumberField(
                    stringResource(R.string.tools_algebra_combo_chosen),
                    rText,
                    { rText = it },
                    integerOnly = true,
                    error = if (Num.parseIntOrNull(rText) == null) stringResource(R.string.tools_algebra_error_whole_number) else null,
                )
            }
        }

        ResultCard(
            label = resultLabel,
            value = resultText,
            caption = when {
                mode == ComboMode.Probability && probability != null -> stringResource(
                    R.string.tools_algebra_combo_caption_rounded,
                    Num.EVAL_CONTEXT.precision,
                )
                selection != null && selection.value.toString().length > 24 ->
                    stringResource(R.string.tools_algebra_combo_caption_exact)
                else -> null
            },
            error = localizedEngineError(errorL10n, errorText),
            onCopy = { copy(it, resultLabel) },
            copyValue = selection?.value?.toString() ?: probability?.probability?.let { Num.formatForCopy(it) },
            onSave = resultText?.let { text ->
                { args.onRecord.record(
                    savedTitle,
                    text,
                    mapOf(
                        "mode" to modeName,
                        "nText" to nText,
                        "rText" to rText,
                        "populationText" to populationText,
                        "specialText" to specialText,
                        "drawsText" to drawsText,
                        "matchesText" to matchesText,
                    ),
                ) }
            },
        )

        if (selection != null) {
            val text = selection.value.toString()
            SectionCard(title = stringResource(R.string.tools_algebra_exact_value)) {
                SelectionContainer {
                    Text(
                        text,
                        style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    )
                }
                Text(
                    stringResource(R.string.tools_algebra_combo_digits_note, text.length),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.fillMaxWidth()) {
                ResultRow(stringResource(R.string.tools_algebra_formula_row), selection.formula)
                ResultRow("n", selection.n.toString())
                ResultRow("r", selection.r.toString())
            }
        }

        if (probability != null) {
            Column(Modifier.fillMaxWidth()) {
                ResultRow(stringResource(R.string.tools_algebra_probability), num(probability.probability))
                probability.oneIn?.let {
                    ResultRow(stringResource(R.string.tools_algebra_combo_one_in), num(it))
                }
                ResultRow(stringResource(R.string.tools_algebra_formula_row), probability.formula)
            }
        }

        FormulaCard(
            formula = when (mode) {
                ComboMode.Combination -> "C(n, r) = n! ÷ (r! · (n − r)!)"
                ComboMode.Permutation -> "P(n, r) = n! ÷ (n − r)!"
                ComboMode.Probability -> "P(exactly k) = C(K, k) · C(N − K, n − k) ÷ C(N, n)"
            },
            explanation = when (mode) {
                ComboMode.Combination -> CombinatoricsEngine.CONCEPT_NOTE
                ComboMode.Permutation -> CombinatoricsEngine.CONCEPT_NOTE
                ComboMode.Probability -> stringResource(R.string.tools_algebra_combo_probability_explanation)
            },
            variables = listOf(
                "n" to stringResource(R.string.tools_algebra_combo_var_pool),
                "r" to stringResource(R.string.tools_algebra_combo_var_selected),
                "N, K, n, k" to stringResource(R.string.tools_algebra_combo_var_population),
            ),
        )

        if (selection != null && selection.value.bitLength() > 0 && selection.value < BigInteger.valueOf(10_000L)) {
            InfoNote(stringResource(R.string.tools_algebra_combo_small_note, selection.value))
        }

        ExplanationCards(
            AlgebraExplanationsNumber.combinatoricsExplanation(mode.name, selection, probability),
        )
    }
}
