package com.calcsuite.ui.tools.algebra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.ProportionEngine
import com.calcsuite.engine.algebra.ProportionMode
import com.calcsuite.engine.algebra.ProportionSlot
import com.calcsuite.engine.algebra.ProportionSolution
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.AlgebraVerdictL10n
import com.calcsuite.ui.i18n.localizedDeviceString
import com.calcsuite.ui.i18n.localizedEngineError

@Composable
fun ProportionToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()

    var modeName by rememberSaveable { mutableStateOf(ProportionMode.entries.firstOrNull { it.name == args.prefill("mode") }?.name ?: ProportionMode.Direct.name) }
    val mode = ProportionMode.valueOf(modeName)
    var unknownName by rememberSaveable { mutableStateOf(ProportionSlot.entries.firstOrNull { it.name == args.prefill("unknown") }?.name ?: ProportionSlot.D.name) }
    val unknown = ProportionSlot.valueOf(unknownName)

    var aText by rememberSaveable { mutableStateOf(args.prefill("aText") ?: "2") }
    var bText by rememberSaveable { mutableStateOf(args.prefill("bText") ?: "3") }
    var cText by rememberSaveable { mutableStateOf(args.prefill("cText") ?: "8") }
    var dText by rememberSaveable { mutableStateOf(args.prefill("dText") ?: "") }

    fun num(v: java.math.BigDecimal) = fmt.num(v, precision = maxOf(fmt.precision, 10))

    fun textOf(slot: ProportionSlot): String = when (slot) {
        ProportionSlot.A -> aText
        ProportionSlot.B -> bText
        ProportionSlot.C -> cText
        ProportionSlot.D -> dText
    }

    fun setText(slot: ProportionSlot, text: String) {
        when (slot) {
            ProportionSlot.A -> aText = text
            ProportionSlot.B -> bText = text
            ProportionSlot.C -> cText = text
            ProportionSlot.D -> dText = text
        }
    }

    val a = Num.parseOrNull(aText)
    val b = Num.parseOrNull(bText)
    val c = Num.parseOrNull(cText)
    val d = Num.parseOrNull(dText)
    val knownCount = listOf(
        ProportionSlot.A to a,
        ProportionSlot.B to b,
        ProportionSlot.C to c,
        ProportionSlot.D to d,
    ).count { it.first != unknown && it.second != null }

    val solution: CalcResult<ProportionSolution>? = if (knownCount == 3) {
        remember(mode, unknown, aText, bText, cText, dText) {
            ProportionEngine.solve(mode, a, b, c, d, unknown)
        }
    } else {
        null
    }
    val solved = (solution as? CalcResult.Ok)?.value
    val solveError: String? = when {
        solution is CalcResult.Err -> solution.error.message
        solution == null -> stringResource(
            R.string.tools_algebra_proportion_solve_error,
            unknown.label,
        )
        else -> null
    }
    val solveErrorL10n: EngineErrorMessage? =
        (solution as? CalcResult.Err)?.error?.l10n
    val errorEnterValue = stringResource(R.string.tools_algebra_error_enter_value)
    val errorValidNumber = stringResource(R.string.tools_algebra_error_valid_number)
    val solutionCopyLabel = stringResource(R.string.tools_algebra_solution)
    val savedTitle = solved?.let { result ->
        stringResource(
            R.string.tools_algebra_proportion_saved,
            mode.name.lowercase(),
            unknown.label,
            result.equation,
        )
    }

    fun fieldError(slot: ProportionSlot): String? {
        if (slot == unknown) return null
        val text = textOf(slot)
        if (text.isBlank()) return errorEnterValue
        return if (Num.parseOrNull(text) == null) errorValidNumber else null
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        actions = {
            TextButton(onClick = {
                aText = "2"; bText = "3"; cText = "8"; dText = ""; unknownName = ProportionSlot.D.name
            }) { Text(stringResource(R.string.tools_algebra_reset)) }
        },
    ) {
        SegmentedChoice(
            options = listOf(
                ProportionMode.Direct.name to stringResource(R.string.tools_algebra_proportion_mode_direct),
                ProportionMode.Inverse.name to stringResource(R.string.tools_algebra_proportion_mode_inverse),
            ),
            selected = modeName,
            onSelect = { modeName = it },
            label = stringResource(R.string.tools_algebra_mode),
        )

        SegmentedChoice(
            options = ProportionSlot.entries.map { it.name to it.label },
            selected = unknownName,
            onSelect = { slotName ->
                unknownName = slotName
                setText(ProportionSlot.valueOf(slotName), "")
            },
            label = stringResource(R.string.tools_algebra_unknown),
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ProportionSlot.entries.forEach { slot ->
                val isUnknown = slot == unknown
                NumberField(
                    label = if (mode == ProportionMode.Direct) {
                        when (slot) {
                            ProportionSlot.A -> stringResource(R.string.tools_algebra_proportion_a_direct)
                            ProportionSlot.B -> stringResource(R.string.tools_algebra_proportion_b_direct)
                            ProportionSlot.C -> stringResource(R.string.tools_algebra_proportion_c_direct)
                            ProportionSlot.D -> stringResource(R.string.tools_algebra_proportion_d_direct)
                        }
                    } else {
                        when (slot) {
                            ProportionSlot.A -> stringResource(R.string.tools_algebra_proportion_a_inverse)
                            ProportionSlot.B -> stringResource(R.string.tools_algebra_proportion_b_inverse)
                            ProportionSlot.C -> stringResource(R.string.tools_algebra_proportion_c_inverse)
                            ProportionSlot.D -> stringResource(R.string.tools_algebra_proportion_d_inverse)
                        }
                    },
                    value = if (isUnknown) solved?.let { num(it.value) } ?: "" else textOf(slot),
                    onValueChange = { setText(slot, it) },
                    enabled = !isUnknown,
                    placeholder = if (isUnknown) {
                        stringResource(R.string.tools_algebra_proportion_unknown_placeholder)
                    } else {
                        null
                    },
                    error = fieldError(slot),
                )
            }
        }

        ResultCard(
            label = when (mode) {
                ProportionMode.Direct -> stringResource(
                    R.string.tools_algebra_proportion_label_direct,
                    unknown.label,
                )
                ProportionMode.Inverse -> stringResource(
                    R.string.tools_algebra_proportion_label_inverse,
                    unknown.label,
                )
            },
            value = solved?.let { num(it.value) },
            error = localizedEngineError(solveErrorL10n, solveError),
            caption = solved?.equation,
            onCopy = { copy(it, solutionCopyLabel) },
            copyValue = solved?.value?.let { Num.formatForCopy(it) },
            onSave = savedTitle?.let { title ->
                solved?.let { result ->
                    { args.onRecord.record(
                            title,
                            Num.formatForCopy(result.value),
                            mapOf(
                                "mode" to modeName,
                                "unknown" to unknownName,
                                "aText" to aText,
                                "bText" to bText,
                                "cText" to cText,
                                "dText" to dText,
                            ),
                        ) }
                }
            },
        )

        if (solved != null) {
            ResultRow(
                stringResource(R.string.tools_algebra_verification),
                localizedDeviceString(solved.verification, AlgebraVerdictL10n::proportionVerification),
            )
            ResultRow(stringResource(R.string.tools_algebra_equation), solved.equation)
        }

        FormulaCard(
            formula = when (mode) {
                ProportionMode.Direct -> "a / b = c / d  ⟺  a × d = b × c"
                ProportionMode.Inverse -> "a × b = c × d  (the product stays constant)"
            },
            explanation = when (mode) {
                ProportionMode.Direct -> stringResource(R.string.tools_algebra_proportion_explanation_direct)
                ProportionMode.Inverse -> stringResource(R.string.tools_algebra_proportion_explanation_inverse)
            },
            variables = listOf(
                "a, b" to stringResource(R.string.tools_algebra_proportion_var_first),
                "c, d" to stringResource(R.string.tools_algebra_proportion_var_second),
            ),
        )

        InfoNote(
            if (mode == ProportionMode.Direct) {
                stringResource(R.string.tools_algebra_proportion_note_direct)
            } else {
                stringResource(R.string.tools_algebra_proportion_note_inverse)
            },
        )

        ExplanationCards(
            AlgebraExplanationsBasic.proportionExplanation(
                mode = mode,
                steps = solved?.steps,
                verification = solved?.verification,
                unknown = unknown,
            ),
        )
    }
}
