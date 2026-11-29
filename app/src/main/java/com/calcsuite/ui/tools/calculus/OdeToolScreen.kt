package com.calcsuite.ui.tools.calculus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.ode.NumericalMethod
import com.calcsuite.engine.calculus.ode.NumericalResult
import com.calcsuite.engine.calculus.ode.NumericalSettings
import com.calcsuite.engine.calculus.ode.OdeCondition
import com.calcsuite.engine.calculus.ode.OdeConditionParser
import com.calcsuite.engine.calculus.ode.OdeParser
import com.calcsuite.engine.calculus.ode.OdeRequest
import com.calcsuite.engine.calculus.ode.OdeResult
import com.calcsuite.engine.calculus.ode.OdeSolution
import com.calcsuite.engine.calculus.ode.SolveMode
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.ExplainerCard
import com.calcsuite.ui.components.ExplainerEntry
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.odeMethodLabel
import com.calcsuite.ui.i18n.odeModeFullLabel
import com.calcsuite.ui.i18n.odeModeLabel
import com.calcsuite.ui.i18n.odeNumericalMethodDescription
import com.calcsuite.ui.i18n.odeNumericalMethodLabel
import com.calcsuite.ui.i18n.odeOrderText
import com.calcsuite.ui.i18n.odeClassificationSummary
import com.calcsuite.ui.i18n.DeviceExplanationProse
import com.calcsuite.ui.i18n.localizedDeviceNotes
import com.calcsuite.ui.i18n.localizedDeviceString
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.tools.ToolArgs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill

/**
 * The Differential Equations tool.
 *
 * The equation is typed in the notation people use, the method is chosen by
 * the tool or by the user, and every answer comes with the working that
 * produced it: the classification of the equation, why the method applies, the
 * transformations step by step, how the conditions were used, and a check
 * that the answer really is a solution.
 */
@Composable
fun OdeToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        OdeToolContent(args)
    }
}

/**
 * The content of the tool, without the surrounding scaffold.
 *
 * The shared calculus screen reuses this for its differential-equation
 * operation, so both entry points show exactly the same thing.
 */
@Composable
fun OdeToolContent(args: ToolArgs) {
    var equation by rememberSaveable {
        mutableStateOf(args.prefill("equation") ?: "dy/dx = 2y")
    }
    var modeName by rememberSaveable { mutableStateOf(SolveMode.SYMBOLIC.name) }
    var condition by rememberSaveable {
        mutableStateOf(args.prefill("condition") ?: "y(0) = 1")
    }
    var secondCondition by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf(args.prefill("from") ?: "0") }
    var to by rememberSaveable { mutableStateOf(args.prefill("to") ?: "4") }
    var step by rememberSaveable { mutableStateOf(args.prefill("step") ?: "0.1") }
    var methodName by rememberSaveable { mutableStateOf(NumericalMethod.RK4.name) }
    var showField by rememberSaveable { mutableStateOf(true) }
    var view by remember { mutableStateOf(PlotViewport(span = 12.0)) }

    val mode = SolveMode.valueOf(modeName)
    val method = NumericalMethod.valueOf(methodName)

    // The parsed equation, so the order and the variables are known before
    // anything is solved.
    val parsed = remember(equation) {
        when (val result = OdeParser.parse(equation)) {
            is com.calcsuite.core.CalcResult.Ok -> result.value
            is com.calcsuite.core.CalcResult.Err -> null
        }
    }

    // The conditions, with a message when they cannot be read.
    val conditionUnreadable = stringResource(R.string.tools_calculus_ode_condition_unreadable)
    val firstCondition = remember(condition, parsed) {
        OdeConditionParser.parse(condition, parsed?.dependent ?: "y")
    }
    val secondConditionParsed = remember(secondCondition, parsed) {
        OdeConditionParser.parse(secondCondition, parsed?.dependent ?: "y")
    }
    val conditionProblem = remember(condition, secondCondition, parsed) {
        if (condition.isBlank() || parsed == null) null
        else if (firstCondition == null && secondCondition.isNotBlank()) {
            conditionUnreadable
        } else if (firstCondition == null) {
            conditionUnreadable
        } else {
            null
        }
    }

    // The symbolic mode always gives the general solution, so the conditions
    // only take part in the initial-value and numerical modes.
    val conditions = remember(firstCondition, secondConditionParsed, mode) {
        if (mode == SolveMode.SYMBOLIC) emptyList()
        else listOfNotNull(firstCondition, secondConditionParsed)
    }

    // Numerical controls are read strictly: a malformed value must be shown as
    // a validation error, not silently replaced by a default that would solve a
    // different problem from the one on screen.
    val fromValue = CalculusInputValidation.finiteDouble(from)
    val toValue = CalculusInputValidation.finiteDouble(to)
    val stepValue = CalculusInputValidation.finiteDouble(step)
    val numericalInvalid = fromValue == null || toValue == null || stepValue == null
    val fieldsInvalid = mode == SolveMode.NUMERICAL && numericalInvalid

    val request = remember(
        equation,
        mode,
        conditions,
        fromValue,
        toValue,
        stepValue,
        method,
    ) {
        OdeRequest(
            equation = equation,
            mode = mode,
            conditions = conditions,
            numerical = NumericalSettings(
                from = fromValue ?: 0.0,
                to = toValue ?: 4.0,
                step = stepValue ?: 0.1,
                method = method,
            ),
        )
    }

    // The solve runs off the main thread, and a newer request cancels the one
    // before it, so a stale answer can never replace a fresh one.
    var result by remember { mutableStateOf<OdeResult?>(null) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(request, fieldsInvalid) {
        if (fieldsInvalid) {
            result = null
            running = false
            return@LaunchedEffect
        }
        running = true
        val solved = withContext(Dispatchers.Default) { OdeSolver(request) }
        result = solved
        running = false
    }

    FormulaCard(
        formula = "y′ = f(x, y)\naₙ·y⁽ⁿ⁾ + … + a₁·y′ + a₀·y = f(x, y, y′)",
        explanation = stringResource(R.string.tools_calculus_ode_formula_explanation),
        variables = listOf(
            "y′" to stringResource(R.string.tools_calculus_ode_symbol_dy_dx),
            "y″" to stringResource(R.string.tools_calculus_ode_symbol_second),
            "f(x, y)" to stringResource(R.string.tools_calculus_ode_symbol_rhs),
        ),
    )

    SectionCard(title = stringResource(R.string.tools_calculus_ode_equation_title)) {
        PlainField(
            label = stringResource(R.string.tools_calculus_ode_equation_label),
            value = equation,
            onValueChange = { equation = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_ode_placeholder_equation),
        )
        InfoNote(
            stringResource(R.string.tools_calculus_ode_notation_note),
        )
        Text(
            stringResource(R.string.tools_calculus_ode_examples),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        parsed?.let {
            ResultRow(
                label = stringResource(R.string.tools_calculus_order_label),
                value = odeOrderText(it.order),
                emphasis = false,
            )
        }
    }

    SegmentedChoice(
        options = SolveMode.entries.map { it to odeModeLabel(it) },
        selected = mode,
        onSelect = { modeName = it.name },
        label = stringResource(R.string.tools_calculus_ode_how_label),
    )
    Text(
        when (mode) {
            SolveMode.SYMBOLIC -> stringResource(
                R.string.tools_calculus_ode_mode_symbolic, odeModeFullLabel(mode),
            )
            SolveMode.INITIAL_VALUE -> stringResource(
                R.string.tools_calculus_ode_mode_initial, odeModeFullLabel(mode),
            )
            SolveMode.NUMERICAL -> stringResource(
                R.string.tools_calculus_ode_mode_numerical, odeModeFullLabel(mode),
            )
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (mode != SolveMode.SYMBOLIC) {
        SectionCard(
            title = if (mode == SolveMode.INITIAL_VALUE) {
                stringResource(R.string.tools_calculus_ode_initial_condition_title)
            } else {
                stringResource(R.string.tools_calculus_ode_starting_value_title)
            },
        ) {
            PlainField(
                label = stringResource(R.string.tools_calculus_ode_condition_label),
                value = condition,
                onValueChange = { condition = it },
                monospace = true,
                placeholder = stringResource(R.string.tools_calculus_ode_placeholder_condition),
            )
            if (parsed != null && parsed.order >= 2) {
                PlainField(
                    label = stringResource(
                    R.string.tools_calculus_ode_second_condition_label,
                    odeOrderText(parsed.order),
                ),
                    value = secondCondition,
                    onValueChange = { secondCondition = it },
                    monospace = true,
                    placeholder = stringResource(R.string.tools_calculus_ode_placeholder_second_condition),
                )
            }
            conditionProblem?.let { ErrorNotice(it) }
            InfoNote(
                if (mode == SolveMode.INITIAL_VALUE) {
                    stringResource(R.string.tools_calculus_ode_condition_note_initial)
                } else {
                    stringResource(R.string.tools_calculus_ode_condition_note_numerical)
                },
            )
        }
    }

    if (mode == SolveMode.NUMERICAL) {
        SectionCard(title = stringResource(R.string.tools_calculus_ode_numerical_settings_title)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NumberField(
                    label = stringResource(R.string.tools_calculus_ode_from_x_label),
                    value = from,
                    onValueChange = { from = it },
                    modifier = Modifier.weight(1f),
                    error = if (fromValue == null) stringResource(R.string.common_invalid_number) else null,
                )
                NumberField(
                    label = stringResource(R.string.tools_calculus_ode_to_x_label),
                    value = to,
                    onValueChange = { to = it },
                    modifier = Modifier.weight(1f),
                    error = if (toValue == null) stringResource(R.string.common_invalid_number) else null,
                )
            }
            NumberField(
                label = stringResource(R.string.tools_calculus_ode_step_size_label),
                value = step,
                onValueChange = { step = it },
                error = if (stepValue == null) stringResource(R.string.common_invalid_number) else null,
            )
            SegmentedChoice(
                options = NumericalMethod.entries.map { it to odeNumericalMethodLabel(it) },
                selected = method,
                onSelect = { methodName = it.name },
                label = stringResource(R.string.tools_calculus_method_label),
            )
            Text(
                odeNumericalMethodDescription(method),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // ------------------------------------------------------------- the answer

    when (val current = result) {
        null -> if (running) {
            InfoNote(stringResource(R.string.tools_calculus_solving))
        }
        is OdeResult.Invalid -> ErrorNotice(
            localizedEngineError(current.l10n, current.message)
                ?: localizedDeviceString(current.message, DeviceExplanationProse::ode),
        )
        is OdeResult.Unsupported -> {
            SectionCard(title = stringResource(R.string.tools_calculus_ode_no_closed_form_title)) {
                Text(
                    localizedDeviceString(
                        current.failure.message, DeviceExplanationProse::ode,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                current.failure.suggestedMethod?.let {
                    ResultRow(
                    label = stringResource(R.string.tools_calculus_ode_method_applies_label),
                    value = odeMethodLabel(it),
                )
                }
                current.failure.suggestion?.let { suggestion ->
                    InfoNote(
                        localizedDeviceString(suggestion, DeviceExplanationProse::ode),
                    )
                }
            }
        }
        is OdeResult.Solved -> OdeAnswer(
            solution = current.solution,
            mode = mode,
            args = args,
            values = mapOf(
                "equation" to equation,
                "condition" to condition,
                "from" to from,
                "to" to to,
                "step" to step,
            ),
            view = view,
            onViewChange = { view = it },
            showField = showField,
            onToggleField = { showField = !showField },
            parsed = parsed,
        )
    }
}

/** Runs a solve off the main thread. */
private fun OdeSolver(request: OdeRequest): OdeResult =
    com.calcsuite.engine.calculus.ode.OdeSolver.solve(request)

/**
 * The answer: the result card, the explanation panels and the graph.
 */
@Composable
private fun OdeAnswer(
    solution: OdeSolution,
    mode: SolveMode,
    args: ToolArgs,
    /** The values the calculation was made from, for the history. */
    values: Map<String, String>,
    view: PlotViewport,
    onViewChange: (PlotViewport) -> Unit,
    showField: Boolean,
    onToggleField: () -> Unit,
    parsed: com.calcsuite.engine.calculus.ode.ParsedOde?,
) {
    val numerical = solution.numerical
    val headline = solution.particularSolution
        ?: solution.generalSolution
        ?: numerical?.let {
            "y(${formatShort(it.to)}) ≈ ${formatShort(it.points.lastOrNull()?.y)}"
        }

    ResultCard(
        label = when {
            solution.particularSolution != null -> stringResource(R.string.tools_calculus_ode_solution_label)
            solution.generalSolution != null -> stringResource(R.string.tools_calculus_ode_general_solution_label)
            else -> stringResource(R.string.tools_calculus_ode_numerical_solution_label)
        },
        value = headline,
        caption = odeMethodLabel(solution.method),
        approx = false,
        onCopy = {
                    args.onRecord.record(
                          "\${solution.equation}",
                          it,
                          values,
                      )
                },
        copyValue = headline,
    )

    val classificationTitle = stringResource(R.string.tools_calculus_ode_section_classification)
    val whyMethodTitle = stringResource(R.string.tools_calculus_ode_section_why_method)
    val derivationTitle = stringResource(R.string.tools_calculus_ode_section_derivation)
    val conditionsTitle = stringResource(R.string.tools_calculus_ode_section_conditions)
    val verificationTitle = stringResource(R.string.tools_calculus_ode_section_verification)
    val interpretationTitle = stringResource(R.string.tools_calculus_ode_section_interpretation)
    val assumptionsTitle = stringResource(R.string.tools_calculus_ode_section_assumptions)

    ExplainerCard(
        entries = buildList {
            // The classification of the equation.
            add(ExplainerEntry(classificationTitle) {
                Text(
                    solution.equation,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    odeClassificationSummary(solution.classification),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ResultRow(
                    label = stringResource(R.string.tools_calculus_order_label),
                    value = odeOrderText(solution.classification.order),
                )
                ResultRow(
                    label = stringResource(R.string.tools_calculus_ode_linear_in_y_label),
                    value = if (solution.classification.isLinear) {
                        stringResource(R.string.tools_calculus_yes)
                    } else {
                        stringResource(R.string.tools_calculus_no)
                    },
                )
                ResultRow(
                    label = stringResource(R.string.tools_calculus_ode_forcing_term_label),
                    value = if (solution.classification.isHomogeneous) {
                        stringResource(R.string.tools_calculus_ode_forcing_none)
                    } else {
                        stringResource(R.string.tools_calculus_ode_forcing_present)
                    },
                )
                if (solution.classification.separable != null) {
                    ResultRow(
                        label = stringResource(R.string.tools_calculus_ode_separable_label),
                        value = stringResource(R.string.tools_calculus_yes),
                    )
                }
                if (solution.classification.isFirstOrderLinear) {
                    ResultRow(
                        label = stringResource(R.string.tools_calculus_ode_first_order_linear_label),
                        value = stringResource(R.string.tools_calculus_yes),
                    )
                }
                if (solution.classification.hasConstantCoefficients) {
                    ResultRow(
                        label = stringResource(R.string.tools_calculus_ode_constant_coefficients_label),
                        value = stringResource(R.string.tools_calculus_yes),
                    )
                }
            })

            // Why the method applies.
            add(ExplainerEntry(whyMethodTitle) {
                Text(
                    stringResource(
                        R.string.tools_calculus_ode_method_chosen, odeMethodLabel(solution.method),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    localizedDeviceString(
                        solution.method.assumption, DeviceExplanationProse::ode,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (solution.classification.separable != null) {
                    ResultRow(
                        label = stringResource(R.string.tools_calculus_ode_separated_form_label),
                        value = "y′ = f(x)·g(y)",
                    )
                }
            })

            // The derivation.
            add(ExplainerEntry(derivationTitle) {
                StepsCard(
                    steps = localizedDeviceNotes(solution.steps, DeviceExplanationProse::ode),
                )
            })

            // The conditions.
            if (solution.constants.isNotEmpty()) {
                add(ExplainerEntry(conditionsTitle) {
                    for ((name, value) in solution.constants) {
                        ResultRow(label = name, value = value, emphasis = true)
                    }
                })
            }

            // The verification.
            add(ExplainerEntry(verificationTitle) {
                val verification = solution.verification
                if (verification == null) {
                    Text(
                        stringResource(R.string.tools_calculus_ode_verification_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        if (verification.verified) {
                            stringResource(R.string.tools_calculus_ode_verification_holds)
                        } else {
                            stringResource(R.string.tools_calculus_ode_verification_fails)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        localizedDeviceString(verification.what, DeviceExplanationProse::ode),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    verification.detail?.let { detail ->
                        ResultRow(
                            label = stringResource(R.string.tools_calculus_residual_label),
                            value = localizedDeviceString(detail, DeviceExplanationProse::ode),
                        )
                    }
                }
            })

            // What the answer means.
            add(ExplainerEntry(interpretationTitle) {
                Text(
                    localizedDeviceString(
                        solution.interpretation, DeviceExplanationProse::ode,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            })

            // The assumptions and the limits.
            add(ExplainerEntry(assumptionsTitle) {
                // Resolve the method name in composition; the resolver lambda
                // below is a plain Kotlin function, not a composable one.
                val numericalMethodLabel = numerical?.let {
                    odeNumericalMethodLabel(it.method)
                }
                val localizedAssumptions = localizedDeviceNotes(solution.assumptions) { english ->
                    DeviceExplanationProse.ode(english)?.let { text ->
                        // The numerical method name is a UI label with its own
                        // resource, so keep it localised even inside this note.
                        if (text.key == "explain_calculus_ode_numerical_assumption_method" &&
                            numericalMethodLabel != null
                        ) {
                            text.copy(
                                args = listOf(
                                    numericalMethodLabel, text.args[1],
                                ),
                            )
                        } else {
                            text
                        }
                    }
                }
                for (assumption in localizedAssumptions) {
                    Text("• $assumption", style = MaterialTheme.typography.bodyMedium)
                }
                solution.limitation?.let { limitation ->
                    InfoNote(
                        localizedDeviceString(limitation, DeviceExplanationProse::ode),
                    )
                }
            })
        },
    )

    // ------------------------------------------------------------- the graph

    val accent = MaterialTheme.colorScheme.primary
    val second = MaterialTheme.colorScheme.tertiary
    val solutionCurveLabel = stringResource(R.string.tools_calculus_ode_curve_label)
    val numericalCurveLabel = stringResource(R.string.tools_calculus_ode_numerical_curve_label)
    // The picture is fitted to the solution that was computed, so that the
    // curve is seen over the whole interval it was worked out for. The user
    // can still drag and pinch it afterwards.
    val fitted = remember(numerical?.points, solution, parsed, values["from"], values["to"]) {
        val points = numerical?.points.orEmpty().map { it.x to it.y }
        if (points.isNotEmpty()) {
            PlotViewport.fitting(points)
        } else {
            // The symbolic solution is sampled over the interval it was
            // solved for, so that the picture shows the whole of it.
            val from = values["from"]?.toDoubleOrNull() ?: 0.0
            val to = values["to"]?.toDoubleOrNull() ?: 4.0
            val interval = PlotViewport(
                centreX = (from + to) / 2,
                span = (to - from).coerceAtLeast(0.001),
            )
            val sampled = buildCurves(
                solution, null, parsed, interval, accent, second,
                solutionCurveLabel, numericalCurveLabel,
            )
                .flatMap { it.pieces }
                .flatten()
            PlotViewport.fitting(sampled)
        }
    }

    LaunchedEffect(fitted) {
        // The window is set through the callback, because the view
        // belongs to the screen.
        if (numerical != null) onViewChange(fitted)
    }
    val curves = remember(solution, view, accent, second) {
        buildCurves(
            solution, numerical, parsed, view, accent, second,
            solutionCurveLabel, numericalCurveLabel,
        )
    }

    SectionCard(title = stringResource(R.string.tools_calculus_ode_slope_field_title)) {
        OdeGraph(
            rhs = parsed?.normalisedRhs,
            xName = parsed?.independent ?: "x",
            yName = parsed?.dependent ?: "y",
            curves = curves,
            view = view,
            onViewChange = onViewChange,
            showField = showField,
            fieldColor = MaterialTheme.colorScheme.primary,
            // The picture is square, so there are the same number of world
            // units in a pixel on each axis and the slopes are drawn at their
            // true angles.
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(onClick = onToggleField) {
                Text(
                if (showField) stringResource(R.string.tools_calculus_ode_hide_field)
                else stringResource(R.string.tools_calculus_ode_show_field),
            )
            }
            TextButton(onClick = { onViewChange(fitted) }) {
                Text(stringResource(R.string.tools_calculus_reset_view))
            }
        }
        if (curves.isEmpty()) {
            InfoNote(
                stringResource(R.string.tools_calculus_ode_field_note),
            )
        }
    }

    // --------------------------------------------------- the numerical table

    if (numerical != null) {
        SectionCard(title = stringResource(R.string.tools_calculus_ode_numerical_values_title)) {
            Text(
                stringResource(
                    R.string.tools_calculus_ode_numerical_summary,
                    odeNumericalMethodLabel(numerical.method),
                    formatValue(numerical.from),
                    formatValue(numerical.to),
                    formatValue(numerical.step),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            NumericalTable(numerical)
            numerical.errorIndicator?.let { indicator ->
                InfoNote(
                    localizedDeviceString(indicator, DeviceExplanationProse::ode),
                )
            }
            numerical.comparison?.let { comparison ->
                Text(
                    localizedDeviceString(comparison, DeviceExplanationProse::ode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The curves to draw: the numerical points, and the symbolic solution when
 * there is one, so the two can be compared.
 */
private fun buildCurves(
    solution: OdeSolution,
    numerical: NumericalResult?,
    parsed: com.calcsuite.engine.calculus.ode.ParsedOde?,
    view: PlotViewport,
    accent: Color,
    second: Color,
    solutionLabel: String,
    numericalLabel: String,
): List<OdeCurve> {
    val curves = mutableListOf<OdeCurve>()
    val x = parsed?.independent ?: "x"

    solution.solutionNode?.let { node ->
        // The curve is sampled across the visible window. Where the function
        // is not defined the piece ends, so the line is never drawn through a
        // gap.
        val pieces = mutableListOf<List<Pair<Double, Double>>>()
        var current = mutableListOf<Pair<Double, Double>>()
        val steps = 300
        for (i in 0..steps) {
            val at = view.xMin + view.span * i / steps
            val value = Evaluator.eval(node, mapOf(x to at)).valueOrNull()
            if (value == null || !value.isFinite() || abs(value) > 1e12) {
                if (current.size > 1) pieces.add(current)
                current = mutableListOf()
                continue
            }
            current.add(at to value)
        }
        if (current.size > 1) pieces.add(current)
        if (pieces.isNotEmpty()) {
            curves.add(
                OdeCurve(
                    pieces = pieces,
                    color = accent,
                    label = solutionLabel,
                ),
            )
        }
    }

    numerical?.let { result ->
        val points = result.points.filter { it.y.isFinite() }.map { it.x to it.y }
        if (points.size > 1) {
            curves.add(
                OdeCurve(
                    pieces = listOf(points),
                    color = second,
                    label = numericalLabel,
                    dashed = true,
                ),
            )
        }
    }
    return curves
}

/** The table of numerical values, thinned out so it stays readable. */
@Composable
private fun NumericalTable(numerical: NumericalResult) {
    val points = numerical.points
    if (points.isEmpty()) return
    // Keep at most a dozen rows, evenly spread through the interval.
    val stride = (points.size / 12).coerceAtLeast(1)
    val rows = points.filterIndexed { index, _ -> index % stride == 0 || index == points.lastIndex }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                "x",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                "y",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        for (point in rows) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    formatValue(point.x),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatValue(point.y),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** A number written with at most six decimals, for a headline. */
@Composable
private fun formatShort(value: Double?): String {
    if (value == null) return "—"
    if (value.isNaN()) return stringResource(R.string.tools_calculus_undefined)
    if (value.isInfinite()) return if (value > 0) "∞" else "−∞"
    if (value == kotlin.math.floor(value) && abs(value) < 1e15) return value.toLong().toString()
    var text = String.format(java.util.Locale.ROOT, "%.6f", value)
    text = text.trimEnd('0').trimEnd('.')
    return if (text.isEmpty() || text == "-") "0" else text
}

/** A number written the way the rest of the app writes them. */
@Composable
private fun formatValue(value: Double?): String {
    if (value == null) return "—"
    if (value.isNaN()) return stringResource(R.string.tools_calculus_undefined)
    if (value.isInfinite()) return if (value > 0) "∞" else "−∞"
    if (value == kotlin.math.floor(value) && abs(value) < 1e15) return value.toLong().toString()
    var text = String.format(java.util.Locale.ROOT, "%.8f", value)
    text = text.trimEnd('0').trimEnd('.')
    return if (text.isEmpty() || text == "-") "0" else text
}
