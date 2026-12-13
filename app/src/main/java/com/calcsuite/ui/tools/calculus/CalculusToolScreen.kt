package com.calcsuite.ui.tools.calculus
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.CalculusEngine
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.DerivativeResult
import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.EquationEngine
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.ExtremaResult
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.calculus.LimitResult
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.OdeResult
import com.calcsuite.engine.calculus.RootResult
import com.calcsuite.engine.calculus.SeriesResult
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.rememberBackground
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Pill
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.localizedCalculusNotes
import com.calcsuite.ui.i18n.localizedCalculusString
import com.calcsuite.ui.i18n.localizedText
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.theme.LocalNumberTextStyle
import com.calcsuite.ui.tools.ToolArgs
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.tools.HistoryRecorder

/**
 * Calculus calculator.
 *
 * One expression field drives every operation; the operation selector decides
 * which panel (and which extra inputs) is shown. The same parsed tree feeds the
 * results, the worked examples and the graph, so the picture can never disagree
 * with the numbers above it.
 */
@Composable
fun CalculusToolScreen(args: ToolArgs, tool: CalculusTool) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Each tool is a tool of its own, so the operation is the tool's and is
    // not something the user chooses here: the other operations are separate
    // tools in the Calculus category.
    val operation = tool.operation

    var expression by rememberSaveable {
        mutableStateOf(args.prefill("expression") ?: tool.defaultExpression)
    }
    var variable by rememberSaveable { mutableStateOf(args.prefill("variable") ?: "x") }
    var atPoint by rememberSaveable { mutableStateOf(args.prefill("atPoint", "point") ?: "1") }
    var lowerLimit by rememberSaveable {
        mutableStateOf(args.prefill("lowerLimit", "lowerBound") ?: "0")
    }
    var upperLimit by rememberSaveable {
        mutableStateOf(args.prefill("upperLimit", "upperBound") ?: "3")
    }
    var secondVariable by rememberSaveable {
        mutableStateOf(args.prefill("secondVariable") ?: "y")
    }
    var seriesStart by rememberSaveable {
        mutableStateOf(args.prefill("seriesStart", "from", "firstTerm") ?: "1")
    }
    var seriesEnd by rememberSaveable {
        mutableStateOf(args.prefill("seriesEnd", "to", "lastTerm") ?: "10")
    }
    var centre by rememberSaveable { mutableStateOf(args.prefill("centre") ?: "0") }
    var order by rememberSaveable { mutableStateOf(args.prefill("order") ?: "6") }
    var side by rememberSaveable { mutableStateOf(limitSideFromPrefill(args.prefill("side"))) }
    var view by remember { mutableStateOf(GraphView.Default) }

    val parsed = remember(expression) { CalculusParser.parse(expression) }
    val node: Node? = (parsed as? CalcResult.Ok)?.value
    val parseError = parsed as? CalcResult.Err

    val v = variable.trim().ifBlank { "x" }
    val second = secondVariable.trim().ifBlank { "y" }

    val derivative: DerivativeResult? = rememberBackground("derivative:$expression:$v") {
        DifferentiationEngine.derivative(expression, v).valueOrNull()
    }
    val derivativeNode: Node? = remember(derivative) {
        derivative?.let { (CalculusParser.parse(it.derivative) as? CalcResult.Ok)?.value }
    }

    // The screen is shared by eight calculus tools, so the header comes from
    // the localized ToolDef resolved in ToolHostScreen, not the enum's English
    // fields. This fixes Derivatives and every other tool on this screen.
    ToolScaffold(
        title = args.tool.title,
        subtitle = if (expanded) null else args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        // weight() is inert inside a vertically scrolling Column, so the
        // expanded view needs an unbounded column to give the graph the room.
        scrollable = !expanded,
        actions = {
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (expanded) stringResource(R.string.tools_calculus_collapse_tool_cd)
                    else stringResource(R.string.tools_calculus_expand_tool_cd),
                )
            }
        },
    ) {
        PlainField(
            label = stringResource(R.string.tools_calculus_function_label, v),
            value = expression,
            onValueChange = { expression = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_placeholder_function_example),
        )

        if (parseError != null && expression.isNotBlank()) {
            ErrorNotice(localizedEngineError(parseError))
        }

        when (operation) {
            CalcOperation.DERIVATIVE -> DerivativePanel(
                expression = expression,
                variable = v,
                secondVariable = second,
                node = node,
                derivative = derivative,
                atPoint = atPoint,
                onAtPoint = { atPoint = it },
                onVariable = { variable = it },
                onSecondVariable = { secondVariable = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            CalcOperation.INTEGRAL -> IntegralPanel(
                expression = expression,
                variable = v,
                lowerLimit = lowerLimit,
                upperLimit = upperLimit,
                onLower = { lowerLimit = it },
                onUpper = { upperLimit = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            CalcOperation.LIMIT -> LimitPanel(
                expression = expression,
                variable = v,
                point = atPoint,
                side = side,
                onPoint = { atPoint = it },
                onSide = { side = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            CalcOperation.SERIES -> SeriesPanel(
                expression = expression,
                variable = v,
                start = seriesStart,
                end = seriesEnd,
                onStart = { seriesStart = it },
                onEnd = { seriesEnd = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            CalcOperation.TAYLOR -> TaylorPanel(
                expression = expression,
                variable = v,
                centre = centre,
                order = order,
                onCentre = { centre = it },
                onOrder = { order = it },
                expanded = expanded,
                recordSave = { title, value, values -> args.onRecord.record(title, value, values) },
            )

            CalcOperation.SUM -> SumProductPanel(
                expression = expression,
                variable = v,
                start = seriesStart,
                end = seriesEnd,
                onStart = { seriesStart = it },
                onEnd = { seriesEnd = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            CalcOperation.EQUATION -> RootsPanel(
                expression = expression,
                lowerLimit = lowerLimit,
                upperLimit = upperLimit,
                onLower = { lowerLimit = it },
                onUpper = { upperLimit = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            CalcOperation.EXTREMA -> ExtremaPanel(
                expression = expression,
                lowerLimit = lowerLimit,
                upperLimit = upperLimit,
                onLower = { lowerLimit = it },
                onUpper = { upperLimit = it },
                onRecord = args.onRecord,
                expanded = expanded,
            )

            // The differential equations have a screen of their own, with the
            // equation editor, the conditions, the numerical settings, the
            // slope field and the full explanation.
            CalcOperation.ODE -> OdeToolContent(args = args)

            // These four have a workspace of their own in the Calculus
            // category, so they are never reached from this screen.
            CalcOperation.GRADIENT,
            CalcOperation.FOURIER,
            CalcOperation.COMPLEX,
            CalcOperation.PDE -> InfoNote(
                stringResource(R.string.tools_calculus_operation_has_own_tool),
            )

            CalcOperation.GRAPH -> GraphPanel(
                expression = expression,
                derivativeNode = derivativeNode,
                variableName = v,
                lowerLimit = lowerLimit,
                upperLimit = upperLimit,
                onLower = { lowerLimit = it },
                onUpper = { upperLimit = it },
                view = view,
                onView = { view = it },
                curveColor = MaterialTheme.colorScheme.primary,
                derivativeColor = MaterialTheme.colorScheme.tertiary,
                // Built here because weight() is only available in the
                // surrounding ColumnScope, and it is inert while scrolling.
                graphCardModifier = if (expanded) Modifier.weight(1f) else Modifier,
                expanded = expanded,
            )
        }

        if (!expanded) {
            ExpandablePanel(title = stringResource(R.string.tools_calculus_conventions_help_title)) {
                CalculusHelp()
            }

        }
    }
}

private const val BothSides = "Both sides"
private const val FromRight = "From right"
private const val FromLeft = "From left"

/**
 * The limit side handed over when the tool is opened (Batch F slice 25,
 * 25-F14). `ToolDestinations` already translates the AI `side` argument
 * (both/right/left) into these exact words under the `side` prefill key;
 * anything else falls back to both sides, as before.
 */
internal fun limitSideFromPrefill(prefill: String?): String =
    when (prefill?.trim()?.lowercase()) {
        "from right" -> FromRight
        "from left" -> FromLeft
        else -> BothSides
    }

// ------------------------------------------------------------------ derivative

@Composable
private fun DerivativePanel(
    expression: String,
    variable: String,
    secondVariable: String,
    node: Node?,
    derivative: DerivativeResult?,
    atPoint: String,
    onAtPoint: (String) -> Unit,
    onVariable: (String) -> Unit,
    onSecondVariable: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    FormulaCard(
        formula = "f′(x) = lim(h→0) (f(x+h) − f(x)) ÷ h  =  d/dx f(x)",
        explanation = stringResource(R.string.tools_calculus_derivative_formula_explanation),
        variables = listOf(
            "d/dx" to stringResource(R.string.tools_calculus_derivative_symbol_d_dx),
            "∂f/∂y" to stringResource(R.string.tools_calculus_derivative_symbol_partial),
        ),
    )

    PlainField(
        label = stringResource(R.string.tools_calculus_differentiate_wrt_label),
        value = variable,
        onValueChange = onVariable,
        monospace = true,
    )

    val numericAt = atPoint.trim().toDoubleOrNull()
    val pointLabel = numericAt?.let { NodePrinter.format(it) } ?: atPoint.ifBlank { "—" }
    val derivativeValue: Double? = remember(derivative, numericAt, variable) {
        if (numericAt == null) null
        else (CalculusParser.parse(derivative?.derivative ?: "") as? CalcResult.Ok)
            ?.let { Evaluator.eval(it.value, mapOf(variable to numericAt)).valueOrNull() }
    }
    val functionValue: Double? = remember(node, numericAt, variable) {
        if (numericAt == null) null
        else node?.let { Evaluator.eval(it, mapOf(variable to numericAt)).valueOrNull() }
    }
    val numericCheck: Double? = remember(node, numericAt, variable) {
        if (numericAt == null) null
        else node?.let { DifferentiationEngine.numericalDerivative(it, variable, numericAt).valueOrNull() }
    }

    ResultCard(
        label = "d/d$variable ($expression)",
        value = derivative?.derivative,
        // The caption is the same rule label the explanation card shows, so it
        // goes through the same localized step slot. Notation stays as-is.
        caption = localizedText(
            derivativeRuleStep(variable, derivative?.steps?.firstOrNull()),
            derivative?.steps?.firstOrNull(),
        ),
        error = if (derivative == null) stringResource(R.string.tools_calculus_enter_function_of, variable) else null,
        onCopy = { args -> onRecord.record(
                            "d/d$variable ($expression) = $args", args,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            "atPoint" to atPoint,
                            "secondVariable" to secondVariable,
                            ),
                        ) },
        copyValue = derivative?.derivative,
    )

    if (derivative != null) {
        SectionCard(title = stringResource(R.string.tools_calculus_checks_at_point_title)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_variable_equals_label, variable),
                value = atPoint,
                onValueChange = onAtPoint,
                placeholder = stringResource(R.string.tools_calculus_placeholder_number_example),
            )
            ResultRow(
                stringResource(R.string.tools_calculus_function_at_point, variable, pointLabel),
                functionValue?.let { NodePrinter.format(it) } ?: "—",
            )
            ResultRow(
                stringResource(R.string.tools_calculus_derivative_at_point, variable, pointLabel),
                derivativeValue?.let { NodePrinter.format(it) } ?: "—",
                emphasis = true,
            )
            if (numericCheck != null && derivativeValue != null) {
                val agrees = abs(numericCheck - derivativeValue) <=
                    1e-3 * maxOf(1.0, abs(numericCheck))
                ResultRow(
                    stringResource(R.string.tools_calculus_central_difference_check),
                    NodePrinter.format(numericCheck) +
                        if (agrees) stringResource(R.string.tools_calculus_check_agrees)
                        else stringResource(R.string.tools_calculus_check_differs),
                )
            }
            InfoNote(stringResource(R.string.tools_calculus_numeric_check_note))
        }

        ExpandablePanel(title = stringResource(R.string.tools_calculus_partial_derivatives_title)) {
            InfoNote(
                stringResource(R.string.tools_calculus_partial_note),
            )
            PlainField(
                label = stringResource(R.string.tools_calculus_second_variable_label),
                value = secondVariable,
                onValueChange = onSecondVariable,
                monospace = true,
            )
            val dFirst = remember(expression, variable) {
                DifferentiationEngine.derivative(expression, variable).valueOrNull()
            }
            val dSecond = remember(expression, secondVariable) {
                DifferentiationEngine.derivative(expression, secondVariable).valueOrNull()
            }
            val mixed = remember(expression, variable, secondVariable) {
                dFirst?.let {
                    DifferentiationEngine.derivative(it.derivative, secondVariable).valueOrNull()
                }
            }
            ResultRow("∂f/∂$variable", dFirst?.derivative ?: "—", emphasis = true)
            ResultRow("∂f/∂$secondVariable", dSecond?.derivative ?: "—")
            ResultRow("∂²f/∂$secondVariable∂$variable", mixed?.derivative ?: "—")
            InfoNote(
                stringResource(R.string.tools_calculus_partial_example_note),
            )
        }
        if (!expanded) {
            ExplanationCards(derivativeExplanation(expression, derivative, variable))
        }
    }
}

// -------------------------------------------------------------------- integral

@Composable
private fun IntegralPanel(
    expression: String,
    variable: String,
    lowerLimit: String,
    upperLimit: String,
    onLower: (String) -> Unit,
    onUpper: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    FormulaCard(
        formula = "∫ f(x) dx = F(x) + C   where F′(x) = f(x)      ∫ₐᵇ f(x) dx = F(b) − F(a)",
        explanation = stringResource(R.string.tools_calculus_integral_formula_explanation),
    )

    val indefinite = rememberBackground("indefinite:$expression:$variable") {
        IntegrationEngine.indefinite(expression, variable)
    }
    val antiderivative = (indefinite as? CalcResult.Ok)?.value
    ResultCard(
        label = "∫ ($expression) d$variable",
        value = antiderivative?.value,
        error = (indefinite as? CalcResult.Err)?.let { localizedEngineError(it) },
        caption = antiderivative?.let {
            if (it.exact) stringResource(R.string.tools_calculus_antiderivative_exact)
            else localizedCalculusString(CalculusMethodL10n.method(it.method), it.method)
        },
        onCopy = { onRecord.record(
                            "∫ $expression d$variable", it,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            ),
                        ) },
        copyValue = antiderivative?.value,
    )

    SectionCard(title = stringResource(R.string.tools_calculus_definite_integral_title)) {
        NumberField(
            label = stringResource(R.string.tools_calculus_lower_limit_a_label),
            value = lowerLimit,
            onValueChange = onLower,
        )
        NumberField(
            label = stringResource(R.string.tools_calculus_upper_limit_b_label),
            value = upperLimit,
            onValueChange = onUpper,
        )
    }

    val definite = rememberBackground("definite:$expression:$variable:$lowerLimit:$upperLimit") {
        IntegrationEngine.definite(expression, variable, lowerLimit, upperLimit)
    }
    val definiteResult = (definite as? CalcResult.Ok)?.value
    ResultCard(
        label = "∫ from ${lowerLimit.ifBlank { "a" }} to ${upperLimit.ifBlank { "b" }} of $expression",
        value = definiteResult?.value,
        approx = definiteResult?.let { !it.exact } ?: false,
        error = (definite as? CalcResult.Err)?.let { localizedEngineError(it) },
        caption = definiteResult?.let {
            localizedCalculusString(CalculusMethodL10n.method(it.method), it.method)
        },
        onCopy = { onRecord.record(
                            "∫ from $lowerLimit to $upperLimit of $expression", it,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            "lowerLimit" to lowerLimit,
                            "upperLimit" to upperLimit,
                            ),
                        ) },
        copyValue = definiteResult?.value,
    )
    definiteResult?.let { StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_how_computed_title),
        ) }
    if (!expanded) {
        CalculusExplanationCards(integralExplanation(expression, definiteResult, lowerLimit, upperLimit))
    }
}

// ---------------------------------------------------------------------- limit

@Composable
private fun LimitPanel(
    expression: String,
    variable: String,
    point: String,
    side: String,
    onPoint: (String) -> Unit,
    onSide: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    FormulaCard(
        formula = "lim($variable→a) f($variable) = the value f approaches as $variable gets close to a",
        explanation = stringResource(R.string.tools_calculus_limit_formula_explanation),
    )

    PlainField(
        label = stringResource(R.string.tools_calculus_approaches_label, variable),
        value = point,
        onValueChange = onPoint,
        monospace = true,
        placeholder = stringResource(R.string.tools_calculus_limit_placeholder),
    )

    SegmentedChoice(
        options = listOf(
            BothSides to stringResource(R.string.tools_calculus_side_both),
            FromRight to stringResource(R.string.tools_calculus_side_right),
            FromLeft to stringResource(R.string.tools_calculus_side_left),
        ),
        selected = side,
        onSelect = onSide,
        label = stringResource(R.string.tools_calculus_approach_label),
    )

    val limit = remember(expression, variable, point, side) {
        CalculusEngine.limit(
            expression,
            variable,
            point,
            fromRight = side != FromLeft,
            fromLeft = side != FromRight,
        )
    }
    val result: LimitResult? = (limit as? CalcResult.Ok)?.value
    ResultCard(
        label = "lim($variable → ${point.ifBlank { "a" }}) $expression",
        value = result?.let {
            localizedCalculusString(CalculusMethodL10n.limitValue(it.value), it.value)
        },
        error = (limit as? CalcResult.Err)?.let { localizedEngineError(it) },
        caption = result?.let {
            localizedCalculusString(CalculusMethodL10n.method(it.method), it.method)
        },
        onCopy = { onRecord.record(
                            "lim($variable → $point) $expression", it,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            "atPoint" to point,
                            ),
                        ) },
        copyValue = result?.value,
    )
    result?.let { StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_how_computed_title),
        ) }
    if (!expanded) {
        CalculusExplanationCards(limitExplanation(expression, result, variable, point))
    }
}

// --------------------------------------------------------------------- series

@Composable
private fun SeriesPanel(
    expression: String,
    variable: String,
    start: String,
    end: String,
    onStart: (String) -> Unit,
    onEnd: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    FormulaCard(
        formula = "∑ₖ₌₁^∞ r^k converges ⇔ |r| < 1, summing to 1 ÷ (1 − r)      ∑ₖ₌₁^∞ 1/k^2 = π^2 ÷ 6",
        explanation = stringResource(R.string.tools_calculus_series_formula_explanation),
    )

    NumberField(
        label = stringResource(R.string.tools_calculus_first_index_label),
        value = start,
        onValueChange = onStart,
        integerOnly = true,
    )
    NumberField(
        label = stringResource(R.string.tools_calculus_last_index_label),
        value = end,
        onValueChange = onEnd,
        integerOnly = true,
    )

    val from = start.trim().toLongOrNull()
    val to = end.trim().toLongOrNull()
    val series = rememberBackground("series:$expression:$variable:$from:$to") {
        if (from == null || to == null) null else CalculusEngine.series(expression, variable, from, to)
    }
    val result: SeriesResult? = (series as? CalcResult.Ok)?.value
    val seriesResultLabel = stringResource(
        R.string.tools_calculus_series_result_label, start, expression,
    )
    val seriesHistoryLabel = stringResource(
        R.string.tools_calculus_series_history_label, start, expression,
    )
    ResultCard(
        label = seriesResultLabel,
        value = result?.verdict,
        error = if (from == null || to == null) {
            stringResource(R.string.tools_calculus_both_indices_whole)
        } else {
            (series as? CalcResult.Err)?.let { localizedEngineError(it) }
        },
        onCopy = { onRecord.record(
                            seriesHistoryLabel, it,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            "seriesStart" to start,
                            "seriesEnd" to end,
                            ),
                        ) },
        copyValue = result?.verdict,
    )
    result?.let {
        StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_convergence_test_title),
        )
    }

    SectionCard(title = stringResource(R.string.tools_calculus_known_series_title)) {
        ResultRow(
            "∑ from 0 to ∞ of 0.5^k",
            stringResource(R.string.tools_calculus_series_ratio_example),
        )
        ResultRow("∑ from 1 to ∞ of 1/k^2", "π^2 ÷ 6 = " + NodePrinter.format(Math.PI * Math.PI / 6))
        ResultRow(
            "∑ from 1 to ∞ of 1/k",
            stringResource(R.string.tools_calculus_diverges_harmonic),
        )
        ResultRow(
            "∑ from 0 to ∞ of 1",
            stringResource(R.string.tools_calculus_diverges_terms),
        )
    }
    if (!expanded) {
        CalculusExplanationCards(seriesExplanation(expression, result, variable, start, end))
    }
}

// --------------------------------------------------------------------- Taylor

@Composable
private fun TaylorPanel(
    expression: String,
    variable: String,
    centre: String,
    order: String,
    onCentre: (String) -> Unit,
    onOrder: (String) -> Unit,
    expanded: Boolean,
    recordSave: ((String, String, Map<String, String>) -> Unit)? = null,
) {
    FormulaCard(
        formula = "f(x) = f(a) + f′(a)(x−a) + f″(a)/2! (x−a)^2 + f‴(a)/3! (x−a)^3 + …",
        explanation = stringResource(R.string.tools_calculus_taylor_formula_explanation),
    )

    NumberField(
        label = stringResource(R.string.tools_calculus_centre_a_label),
        value = centre,
        onValueChange = onCentre,
    )
    NumberField(
        label = stringResource(R.string.tools_calculus_order_label),
        value = order,
        onValueChange = onOrder,
        integerOnly = true,
        placeholder = stringResource(R.string.tools_calculus_order_placeholder),
    )

    val taylor = remember(expression, variable, centre, order) {
        CalculusEngine.taylor(expression, variable, centre, order)
    }
    val result: SeriesResult? = (taylor as? CalcResult.Ok)?.value
    val taylorLabel = stringResource(
        R.string.tools_calculus_taylor_result_label, expression, variable, centre,
    )
    ResultCard(
        label = taylorLabel,
        value = result?.verdict,
        onSave = if (recordSave != null && result != null) {
            {
                recordSave(
                    taylorLabel, result.verdict,
                    mapOf(
                        "expression" to expression, "variable" to variable,
                        "centre" to centre, "order" to order,
                    ),
                )
            }
        } else {
            null
        },
        error = (taylor as? CalcResult.Err)?.let { localizedEngineError(it) },
        caption = stringResource(R.string.tools_calculus_taylor_example_caption),
    )
    result?.let {
        StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_terms_title),
        )
    }
    if (!expanded) {
        CalculusExplanationCards(taylorExplanation(expression, result, variable, centre, order))
    }
}

// ------------------------------------------------------------------ sum / Π

@Composable
private fun SumProductPanel(
    expression: String,
    variable: String,
    start: String,
    end: String,
    onStart: (String) -> Unit,
    onEnd: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    FormulaCard(
        formula = "∑ from k=a to b of g(k)      ∏ from k=a to b of g(k)",
        explanation = stringResource(R.string.tools_calculus_sum_product_formula_explanation),
    )

    NumberField(
        label = stringResource(R.string.tools_calculus_from_k_label),
        value = start,
        onValueChange = onStart,
        integerOnly = true,
    )
    NumberField(
        label = stringResource(R.string.tools_calculus_to_k_label),
        value = end,
        onValueChange = onEnd,
        integerOnly = true,
    )

    val from = start.trim().toIntOrNull()
    val to = end.trim().toIntOrNull()
    val sum = rememberBackground("sum:$expression:$variable:$from:$to") {
        if (from == null || to == null) null else CalculusEngine.summation(expression, variable, start, end)
    }
    val sumResult: SeriesResult? = (sum as? CalcResult.Ok)?.value
    ResultCard(
        label = "∑ from $start to $end of $expression",
        value = sumResult?.verdict,
        error = if (from == null || to == null) {
            stringResource(R.string.tools_calculus_limits_whole_numbers)
        } else {
            (sum as? CalcResult.Err)?.let { localizedEngineError(it) }
        },
        onCopy = { onRecord.record(
                            "∑ from $start to $end of $expression", it,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            "seriesStart" to start,
                            "seriesEnd" to end,
                            ),
                        ) },
        copyValue = sumResult?.verdict,
    )
    sumResult?.let {
        StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_terms_title),
        )
    }

    val product = rememberBackground("product:$expression:$variable:$from:$to") {
        if (from == null || to == null) null else CalculusEngine.product(expression, variable, start, end)
    }
    val productResult: SeriesResult? = (product as? CalcResult.Ok)?.value
    ResultCard(
        label = "∏ from $start to $end of $expression",
        value = productResult?.verdict,
        error = if (from == null || to == null) {
            stringResource(R.string.tools_calculus_limits_whole_numbers)
        } else {
            (product as? CalcResult.Err)?.let { localizedEngineError(it) }
        },
        onCopy = { onRecord.record(
                            "∏ from $start to $end of $expression", it,
                            mapOf(
                            "expression" to expression,
                            "variable" to variable,
                            "seriesStart" to start,
                            "seriesEnd" to end,
                            ),
                        ) },
        copyValue = productResult?.verdict,
    )
    productResult?.let {
        StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_factors_evaluated_title),
        )
    }

    SectionCard(title = stringResource(R.string.tools_calculus_worked_examples_title)) {
        ResultRow("∑ from 1 to 10 of k", "55")
        ResultRow("∑ from 1 to 100 of 1/k^2", NodePrinter.format(1.6449340668482264))
        ResultRow(
            "∏ from 1 to 5 of k",
            stringResource(R.string.tools_calculus_factorial_example_value),
        )
        ResultRow("∑ from 0 to 20 of 0.5^k", NodePrinter.format(2.0 - 1.0 / 1048576.0))
    }
    if (!expanded) {
        CalculusExplanationCards(sumProductExplanation(expression, sumResult, productResult, variable, start, end))
    }
}

// --------------------------------------------------------------------- roots

@Composable
private fun RootsPanel(
    expression: String,
    lowerLimit: String,
    upperLimit: String,
    onLower: (String) -> Unit,
    onUpper: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    FormulaCard(
        formula = stringResource(R.string.tools_calculus_roots_formula),
        explanation = stringResource(R.string.tools_calculus_roots_formula_explanation),
    )

    NumberField(
        label = stringResource(R.string.tools_calculus_search_from_label),
        value = lowerLimit,
        onValueChange = onLower,
    )
    NumberField(
        label = stringResource(R.string.tools_calculus_search_to_label),
        value = upperLimit,
        onValueChange = onUpper,
    )

    val roots = remember(expression, lowerLimit, upperLimit) {
        EquationEngine.solveRoots(expression, lowerLimit, upperLimit)
    }
    val result: RootResult? = (roots as? CalcResult.Ok)?.value
    ResultCard(
        label = stringResource(R.string.tools_calculus_roots_result_label, expression),
        value = result?.let { r ->
            if (r.roots.isEmpty()) stringResource(
                R.string.tools_calculus_none_in_interval, lowerLimit, upperLimit,
            )
            else r.roots.joinToString(", ") { NodePrinter.format(it) }
        },
        error = (roots as? CalcResult.Err)?.let { localizedEngineError(it) },
        caption = result?.let {
            pluralStringResource(
                R.plurals.tools_calculus_root_count,
                it.roots.size,
                it.roots.size,
                lowerLimit,
                upperLimit,
            )
        },
        onCopy = { onRecord.record(
                            "roots of $expression = 0", it,
                            mapOf(
                            "expression" to expression,
                            "lowerLimit" to lowerLimit,
                            "upperLimit" to upperLimit,
                            ),
                        ) },
    )
    result?.let { StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_how_computed_title),
        ) }

    SectionCard(title = stringResource(R.string.tools_calculus_worked_examples_title)) {
        ResultRow("x^2 - 4 = 0", "-2, 2")
        ResultRow(
            "x^2 - 2 = 0",
            "-" + NodePrinter.format(Math.sqrt(2.0)) + ", " + NodePrinter.format(Math.sqrt(2.0)),
        )
        ResultRow("x^3 - x = 0", "-1, 0, 1")
    }
    if (!expanded) {
        CalculusExplanationCards(rootsExplanation(expression, result, lowerLimit, upperLimit))
    }
}

// -------------------------------------------------------------------- extrema

@Composable
private fun ExtremaPanel(
    expression: String,
    lowerLimit: String,
    upperLimit: String,
    onLower: (String) -> Unit,
    onUpper: (String) -> Unit,
    onRecord: HistoryRecorder,
    expanded: Boolean,
) {
    val context = LocalContext.current
    FormulaCard(
        formula = "Extrema: solve f′(x) = 0, then classify with f″(x)",
        explanation = stringResource(R.string.tools_calculus_extrema_formula_explanation),
    )

    NumberField(
        label = stringResource(R.string.tools_calculus_interval_from_label),
        value = lowerLimit,
        onValueChange = onLower,
    )
    NumberField(
        label = stringResource(R.string.tools_calculus_interval_to_label),
        value = upperLimit,
        onValueChange = onUpper,
    )

    val extrema = remember(expression, lowerLimit, upperLimit) {
        EquationEngine.extrema(expression, lowerLimit, upperLimit)
    }
    val result: ExtremaResult? = (extrema as? CalcResult.Ok)?.value
    ResultCard(
        label = stringResource(
            R.string.tools_calculus_stationary_points_result_label,
            expression, lowerLimit, upperLimit,
        ),
        value = result?.let { r ->
            if (r.points.isEmpty()) stringResource(R.string.tools_calculus_none_in_interval_short)
            else r.points.joinToString("\n") {
                str(context, 
                    R.string.tools_calculus_stationary_point_row,
                    NodePrinter.format(it.first),
                    NodePrinter.format(it.second),
                    it.third,
                )
            }
        },
        error = (extrema as? CalcResult.Err)?.let { localizedEngineError(it) },
        caption = result?.let {
            pluralStringResource(
                R.plurals.tools_calculus_point_count, it.points.size, it.points.size,
            )
        },
        onCopy = { onRecord.record(
                            "extrema of $expression", it,
                            mapOf(
                            "expression" to expression,
                            "lowerLimit" to lowerLimit,
                            "upperLimit" to upperLimit,
                            ),
                        ) },
    )
    result?.let { StepsCard(
            steps = localizedCalculusNotes(it.steps, CalculusStepL10n::step),
            title = stringResource(R.string.tools_calculus_how_computed_title),
        ) }
    if (!expanded) {
        CalculusExplanationCards(extremaExplanation(expression, result, lowerLimit, upperLimit))
    }
}

// ----------------------------------------------------------------------- ODE


// ---------------------------------------------------------------------- graph

@Composable
private fun GraphPanel(
    expression: String,
    derivativeNode: Node?,
    variableName: String = "x",
    lowerLimit: String,
    upperLimit: String,
    onLower: (String) -> Unit,
    onUpper: (String) -> Unit,
    view: GraphView,
    onView: (GraphView) -> Unit,
    curveColor: Color,
    derivativeColor: Color,
    graphCardModifier: Modifier,
    expanded: Boolean,
) {
    val node = remember(expression) { (CalculusParser.parse(expression) as? CalcResult.Ok)?.value }
    val areaFrom = lowerLimit.trim().toDoubleOrNull()
    val areaTo = upperLimit.trim().toDoubleOrNull()

    SectionCard(title = stringResource(R.string.tools_calculus_view_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(
                if (view.showFunction) stringResource(R.string.tools_calculus_f_shown)
                else stringResource(R.string.tools_calculus_f_hidden),
                color = if (view.showFunction) curveColor else MaterialTheme.colorScheme.outline,
            )
            Pill(
                if (view.showDerivative) stringResource(R.string.tools_calculus_derivative_shown)
                else stringResource(R.string.tools_calculus_derivative_hidden),
                color = if (view.showDerivative) derivativeColor else MaterialTheme.colorScheme.outline,
            )
            Pill(
                if (view.showIntegral) stringResource(R.string.tools_calculus_area_shown)
                else stringResource(R.string.tools_calculus_area_hidden),
                color = if (view.showIntegral) curveColor else MaterialTheme.colorScheme.outline,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = { onView(view.copy(showDerivative = !view.showDerivative)) }) {
                Text(
                if (view.showDerivative) stringResource(R.string.tools_calculus_hide_derivative)
                else stringResource(R.string.tools_calculus_show_derivative),
            )
            }
            TextButton(onClick = { onView(view.copy(showIntegral = !view.showIntegral)) }) {
                Text(
                if (view.showIntegral) stringResource(R.string.tools_calculus_hide_area)
                else stringResource(R.string.tools_calculus_show_area),
            )
            }
            TextButton(onClick = { onView(GraphView.Default) }) {
                Text(stringResource(R.string.tools_calculus_reset_view))
            }
        }
        if (expanded) {
            // Fullscreen: the two limits share a row so the plot gets the room.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NumberField(
                    label = stringResource(R.string.tools_calculus_area_from_a_label),
                    value = lowerLimit,
                    onValueChange = onLower,
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    label = stringResource(R.string.tools_calculus_area_to_b_label),
                    value = upperLimit,
                    onValueChange = onUpper,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            NumberField(
                label = stringResource(R.string.tools_calculus_shade_area_from_a_label),
                value = lowerLimit,
                onValueChange = onLower,
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_shade_area_to_b_label),
                value = upperLimit,
                onValueChange = onUpper,
            )
        }
    }

    // The plot gets a box of its own with a caption immediately above it, so
    // the curve can never share space with the text around it. In fullscreen
    // the box flexes, but never below the height it has normally — expanding
    // must always give more room, not less.
    SectionCard(
        modifier = graphCardModifier.fillMaxWidth(),
        title = stringResource(R.string.tools_calculus_graph_title),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (expanded) {
                        Modifier.weight(1f).heightIn(min = GraphHeight)
                    } else {
                        Modifier.height(GraphHeight)
                    },
                ),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            CalculusGraph(
                function = node,
                derivative = derivativeNode,
                variableName = variableName,
                integralArea = if (view.showIntegral && areaFrom != null && areaTo != null) {
                    areaFrom to areaTo
                } else {
                    null
                },
                view = view,
                onViewChange = onView,
                curveColor = curveColor,
                derivativeColor = derivativeColor,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    // Explanatory notes sit outside the box and are dropped in fullscreen, the
    // same way the other calculators drop their subtitles.
    if (!expanded) {
        InfoNote(stringResource(R.string.tools_calculus_graph_gesture_note))
        InfoNote(stringResource(R.string.tools_calculus_graph_legend_note))
    }

    if (node == null) {
        ErrorNotice(stringResource(R.string.tools_calculus_enter_function_to_plot))
    } else if (areaFrom != null) {
        ResultRow("f($lowerLimit)", NodePrinter.format(Evaluator.eval(node, mapOf("x" to areaFrom)).valueOrNull() ?: Double.NaN))
    }
    if (!expanded) {
        ExplanationCards(graphExplanation(expression, node, derivativeNode, lowerLimit, upperLimit))
    }
}

// ------------------------------------------------------------------- help text

/** One symbol or syntax row inside the help panels. */
@Composable
private fun HelpLine(symbol: String, meaning: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            symbol,
            style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(0.38f),
        )
        Text(
            meaning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(0.62f),
        )
    }
}

@Composable
private fun CalculusHelp() {
    SectionCard(title = stringResource(R.string.tools_calculus_help_symbols_title)) {
        HelpLine("f′(x), df/dx", stringResource(R.string.tools_calculus_help_symbol_derivative))
        HelpLine("f″(x)", stringResource(R.string.tools_calculus_help_symbol_second_derivative))
        HelpLine("∂f/∂y", stringResource(R.string.tools_calculus_help_symbol_partial))
        HelpLine("∫ f(x) dx", stringResource(R.string.tools_calculus_help_symbol_indefinite_integral))
        HelpLine("∫ₐᵇ f(x) dx", stringResource(R.string.tools_calculus_help_symbol_definite_integral))
        HelpLine("lim(x→a) f(x)", stringResource(R.string.tools_calculus_help_symbol_limit))
        HelpLine("Σ, ∑", stringResource(R.string.tools_calculus_help_symbol_summation))
        HelpLine("Π, ∏", stringResource(R.string.tools_calculus_help_symbol_product))
        HelpLine("dy/dx = f(x, y)", stringResource(R.string.tools_calculus_help_symbol_differential_equation))
    }

    SectionCard(title = stringResource(R.string.tools_calculus_help_syntax_title)) {
        HelpLine("^", stringResource(R.string.tools_calculus_help_symbol_power))
        HelpLine("2x, 3(x+1)", stringResource(R.string.tools_calculus_help_symbol_implicit_multiplication))
        HelpLine("2sin(x)", stringResource(R.string.tools_calculus_help_symbol_adjacent_function))
        HelpLine("π, τ, φ, e", stringResource(R.string.tools_calculus_help_symbol_constants))
        HelpLine("sin cos tan", stringResource(R.string.tools_calculus_help_symbol_radians))
        HelpLine("asin acos atan", stringResource(R.string.tools_calculus_help_symbol_inverse_trig))
        HelpLine("ln, log, log2, exp", stringResource(R.string.tools_calculus_help_symbol_logarithms))
        HelpLine("sqrt, cbrt, root(x, n)", stringResource(R.string.tools_calculus_help_symbol_roots))
        HelpLine(
            "sqr(x), square(x), cube(x), pow(x, y)",
            stringResource(R.string.tools_calculus_help_symbol_power_aliases),
        )
        HelpLine(
            "cbrt(x), root(x, n), nroot(x, n)",
            stringResource(R.string.tools_calculus_help_symbol_root_aliases),
        )
        HelpLine("abs sign floor ceil round", stringResource(R.string.tools_calculus_help_symbol_rounding))
        HelpLine("!, fact(n)", stringResource(R.string.tools_calculus_help_symbol_factorial))
        HelpLine("min(a, b), max(a, b)", stringResource(R.string.tools_calculus_help_symbol_min_max))
    }

    SectionCard(title = stringResource(R.string.tools_calculus_help_operations_title)) {
        HelpLine(
            "d/dx",
            stringResource(R.string.tools_calculus_help_op_derivative),
        )
        HelpLine(
            "∫ indefinite",
            stringResource(R.string.tools_calculus_help_op_indefinite_integral),
        )
        HelpLine(
            "∫ definite",
            stringResource(R.string.tools_calculus_help_op_definite_integral),
        )
        HelpLine(
            "lim",
            stringResource(R.string.tools_calculus_help_op_limit),
        )
        HelpLine(
            "Series",
            stringResource(R.string.tools_calculus_help_op_series),
        )
        HelpLine(
            "Taylor",
            stringResource(R.string.tools_calculus_help_op_taylor),
        )
        HelpLine(
            "Roots",
            stringResource(R.string.tools_calculus_help_op_roots),
        )
        HelpLine(
            "Extrema",
            stringResource(R.string.tools_calculus_help_op_extrema),
        )
        HelpLine(
            "y′ = f(x, y)",
            stringResource(R.string.tools_calculus_help_op_ode),
        )
        HelpLine(
            "Graph",
            stringResource(R.string.tools_calculus_help_op_graph),
        )
    }

    SectionCard(title = stringResource(R.string.tools_calculus_worked_examples_title)) {
        HelpLine("d/dx x^3", stringResource(R.string.tools_calculus_help_example_power_rule))
        HelpLine("d/dx sin(x^2)", stringResource(R.string.tools_calculus_help_example_chain_rule))
        HelpLine("d/dx x·sin(x)", stringResource(R.string.tools_calculus_help_example_product_rule))
        HelpLine("∫ x^2 dx", stringResource(R.string.tools_calculus_help_example_exact_integral))
        HelpLine("∫ 1/x dx", stringResource(R.string.tools_calculus_help_example_log_integral))
        HelpLine("∫ 0 to π sin(x) dx", stringResource(R.string.tools_calculus_help_example_half_wave))
        HelpLine("lim(x→0) sin(x)/x", stringResource(R.string.tools_calculus_help_example_indeterminate))
        HelpLine("Σ from 1 to 10 of k", stringResource(R.string.tools_calculus_help_example_sum_fifty_five))
        HelpLine("Π from 1 to 5 of k", stringResource(R.string.tools_calculus_help_example_product_one_twenty))
        HelpLine("roots of x^2 - 4 = 0", stringResource(R.string.tools_calculus_help_example_roots))
        HelpLine("extrema of x^2 - 4x", stringResource(R.string.tools_calculus_help_example_extrema))
        HelpLine("y′ = y, y(0) = 1", stringResource(R.string.tools_calculus_help_example_ode))
    }

    InfoNote(stringResource(R.string.tools_calculus_help_exact_note))
    InfoNote(
        stringResource(R.string.tools_calculus_help_graph_note),
    )
}

/** Operations offered by the tool, in the order they appear in the selector. */


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
