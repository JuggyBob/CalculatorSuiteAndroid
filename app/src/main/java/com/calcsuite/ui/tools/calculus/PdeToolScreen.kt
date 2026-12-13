package com.calcsuite.ui.tools.calculus

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.advanced.PdeClassification
import com.calcsuite.engine.advanced.PdeEngine
import com.calcsuite.engine.advanced.PdeKind
import com.calcsuite.engine.advanced.PdeSolution1D
import com.calcsuite.engine.advanced.PdeSolution2D
import com.calcsuite.engine.advanced.formatReal
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.Node
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.theme.fromHsl
import com.calcsuite.ui.theme.toHsl
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.ui.i18n.localizedCalculusString
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.tools.ToolArgs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.calcsuite.ui.tools.prefill
import kotlin.math.ceil

/** How long the inputs must stay still before a solve is started. */
private const val PDE_SOLVE_DEBOUNCE_MS = 250L

/** One immutable request; a newer request cancels the solve of the older one. */
private data class PdeSolveRequest(
    val kind: PdeKind,
    val length: String,
    val spaceSteps: String,
    val timeSteps: String,
    val timeEnd: String,
    val alpha: String,
    val speed: String,
    val leftValue: String,
    val rightValue: String,
    val initialText: String,
    val velocityText: String,
    val boundaryText: String,
    val sourceText: String,
    val gridPoints: String,
    val iterations: String,
)

/**
 * Everything the answer area shows, written together so that a frame can
 * never mix a new result with an old one.
 */
private data class PdeSolveState(
    val solution1D: PdeSolution1D? = null,
    val solution2D: PdeSolution2D? = null,
    val failure: String? = null,
    /** Stable error key for [failure]; the English text stays canonical. */
    val failureKey: String? = null,
)

/** Runs one request. Pure Kotlin: it is called on a background dispatcher. */
private fun solvePde(request: PdeSolveRequest): PdeSolveState = when (request.kind) {
    PdeKind.HEAT, PdeKind.WAVE -> {
        val initial = when (val r = CalculusParser.parse(request.initialText)) {
            is CalcResult.Ok -> r.value
            is CalcResult.Err -> null
        }
        if (initial == null) {
            PdeSolveState(
                failure = "The initial condition could not be read.",
                failureKey = EngineErrorKeysCalculus.PDE_INITIAL_UNREADABLE,
            )
        } else {
            val velocity = if (request.kind == PdeKind.WAVE) {
                when (val r = CalculusParser.parse(request.velocityText)) {
                    is CalcResult.Ok -> r.value
                    is CalcResult.Err -> null
                }
            } else {
                null
            }
            // Numeric fields are read strictly: an invalid value is reported,
            // never replaced by a default that would change the problem solved.
            val length = CalculusInputValidation.finiteDouble(request.length)
            val spaceSteps = CalculusInputValidation.boundedInt(
                request.spaceSteps, 2, PdeEngine.MAX_POINTS,
            )
            val timeSteps = CalculusInputValidation.boundedInt(
                request.timeSteps, 1, PdeEngine.MAX_TIME_STEPS,
            )
            val timeEnd = CalculusInputValidation.finiteDouble(request.timeEnd)
            val left = CalculusInputValidation.finiteDouble(request.leftValue)
            val right = CalculusInputValidation.finiteDouble(request.rightValue)
            val alpha = CalculusInputValidation.finiteDouble(request.alpha)
            val speed = CalculusInputValidation.finiteDouble(request.speed)
            if (length == null || spaceSteps == null || timeSteps == null || timeEnd == null ||
                left == null || right == null || alpha == null || speed == null
            ) {
                PdeSolveState(
                    failure = "The numbers were not acceptable. Check the length, " +
                        "the number of steps and the time.",
                    failureKey = EngineErrorKeysCalculus.PDE_NUMBERS_UNACCEPTABLE_1D,
                )
            } else {
                val answer = PdeEngine.solve1DResult(
                    kind = request.kind,
                    initial = initial,
                    variable = "x",
                    length = length,
                    spaceSteps = spaceSteps,
                    timeSteps = timeSteps,
                    timeEnd = timeEnd,
                    left = left,
                    right = right,
                    alpha = alpha,
                    speed = speed,
                    initialVelocity = velocity,
                )
                when (answer) {
                    is CalcResult.Ok -> PdeSolveState(solution1D = answer.value)
                    is CalcResult.Err -> PdeSolveState(
                        failure = answer.error.message,
                        failureKey = null,
                    )
                }
            }
        }
    }
    PdeKind.LAPLACE, PdeKind.POISSON -> {
        val boundary = when (val r = CalculusParser.parse(request.boundaryText)) {
            is CalcResult.Ok -> r.value
            is CalcResult.Err -> null
        }
        if (boundary == null) {
            PdeSolveState(
                failure = "The boundary values could not be read.",
                failureKey = EngineErrorKeysCalculus.PDE_BOUNDARY_UNREADABLE,
            )
        } else {
            val source = if (request.kind == PdeKind.POISSON) {
                when (val r = CalculusParser.parse(request.sourceText)) {
                    is CalcResult.Ok -> r.value
                    is CalcResult.Err -> null
                }
            } else {
                null
            }
            val size = CalculusInputValidation.finiteDouble(request.length)
            val gridPoints = CalculusInputValidation.boundedInt(
                request.gridPoints, 3, PdeEngine.MAX_POINTS,
            )
            val iterations = CalculusInputValidation.boundedInt(
                request.iterations, 1, PdeEngine.MAX_ITERATIONS,
            )
            if (size == null || gridPoints == null || iterations == null) {
                PdeSolveState(
                    failure = "The numbers were not acceptable. Check the size of " +
                        "the square and the number of grid points.",
                    failureKey = EngineErrorKeysCalculus.PDE_NUMBERS_UNACCEPTABLE_2D,
                )
            } else {
                val answer = PdeEngine.solve2DResult(
                    kind = request.kind,
                    boundary = boundary,
                    source = source,
                    xVar = "x",
                    yVar = "y",
                    size = size,
                    gridPoints = gridPoints,
                    iterations = iterations,
                )
                when (answer) {
                    is CalcResult.Ok -> PdeSolveState(solution2D = answer.value)
                    is CalcResult.Err -> PdeSolveState(
                        failure = answer.error.message,
                        failureKey = null,
                    )
                }
            }
        }
    }
}

/**
 * The Partial Differential Equations tool.
 *
 * The scope is stated plainly: the heat and wave equations in one space " +
 * "dimension, and Laplace's and Poisson's equations in two, all solved by " +
 * "finite differences. The classification of a second-order equation is also " +
 * "given, because it is what tells the reader which kind of problem they " +
 * "have.
 */
@Composable
fun PdeToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        PdeToolContent(args)
    }
}

/** The content of the tool, without the scaffold. */
@Composable
fun PdeToolContent(args: ToolArgs) {
    // 25-F11: kind/boundary/source handed over from an AI answer must land.
    var kindName by rememberSaveable {
        mutableStateOf(
            args.prefill("kindName", "equation")
                ?.let { runCatching { PdeKind.valueOf(it.uppercase()) }.getOrNull()?.name }
                ?: PdeKind.HEAT.name,
        )
    }
    var length by rememberSaveable { mutableStateOf(args.prefill("length") ?: "1") }
    var spaceSteps by rememberSaveable { mutableStateOf("40") }
    // Enough steps in time for the heat scheme to be stable with the
    // defaults below: the stability number is α·Δt ÷ Δx², and with Δx = 1/40
    // and Δt = 0.5/200 it is 0.4, which is inside the limit of one half.
    var timeSteps by rememberSaveable { mutableStateOf("200") }
    var timeEnd by rememberSaveable { mutableStateOf("0.5") }
    var alpha by rememberSaveable { mutableStateOf("0.1") }
    var speed by rememberSaveable { mutableStateOf("1") }
    var leftValue by rememberSaveable { mutableStateOf("0") }
    var rightValue by rememberSaveable { mutableStateOf("0") }
    var initialText by rememberSaveable {
        mutableStateOf(args.prefill("initialText", "initial") ?: "sin(pi*x)")
    }
    var velocityText by rememberSaveable { mutableStateOf("0") }
    // The boundary and the source are given for the two-dimensional
    // equations. The defaults are chosen so that the picture shows something:
    // a square whose edges are held at zero with heat flowing in from a point
    // in the middle is the classic example, and its answer is known.
    // The boundary is the same expression on all four sides, so it has to
    // vary to give a picture worth looking at: a constant boundary gives a
    // constant steady state, and a flat picture.
    var boundaryText by rememberSaveable { mutableStateOf(args.prefill("boundaryText", "boundary") ?: "sin(pi*x)") }
    var sourceText by rememberSaveable { mutableStateOf(args.prefill("sourceText", "source") ?: "1") }
    var gridPoints by rememberSaveable { mutableStateOf("30") }
    var iterations by rememberSaveable { mutableStateOf("500") }
    var classificationA by rememberSaveable { mutableStateOf("1") }
    var classificationB by rememberSaveable { mutableStateOf("0") }
    var classificationC by rememberSaveable { mutableStateOf("0") }

    val kind = PdeKind.valueOf(kindName)

    FormulaCard(
        formula = "uₜ = α·uₓₓ\n" +
            "uₜₜ = c²·uₓₓ\n" +
            "uₓₓ + u_yy = f(x, y)",
        explanation = stringResource(R.string.tools_calculus_pde_formula_explanation),
        variables = listOf(
            "α" to stringResource(R.string.tools_calculus_pde_symbol_diffusivity),
            "c" to stringResource(R.string.tools_calculus_pde_symbol_speed),
            "u" to stringResource(R.string.tools_calculus_pde_symbol_quantity),
        ),
    )

    // The chips carry the short names, because the full ones do not fit in
    // four equal columns on a narrow screen; the full name is given in the
    // panel below.
    SegmentedChoice(
        options = PdeKind.entries.map {
            it to localizedCalculusString(PdeL10n.shortLabel(it), it.shortLabel)
        },
        selected = kind,
        onSelect = { kindName = it.name },
        label = stringResource(R.string.tools_calculus_pde_equation_label),
    )

    SectionCard(title = stringResource(R.string.tools_calculus_pde_problem_title)) {
        Text(
            kind.formula,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            localizedCalculusString(PdeL10n.description(kind), kind.description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // The classification of a second-order equation.
    SectionCard(title = stringResource(R.string.tools_calculus_pde_classification_title)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                label = "A (uₓₓ)",
                value = classificationA,
                onValueChange = { classificationA = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = "B (uₓy)",
                value = classificationB,
                onValueChange = { classificationB = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = "C (u_yy)",
                value = classificationC,
                onValueChange = { classificationC = it },
                modifier = Modifier.weight(1f),
            )
        }
        val classification = PdeClassification.classify(
            classificationA.trim().toDoubleOrNull() ?: 0.0,
            classificationB.trim().toDoubleOrNull() ?: 0.0,
            classificationC.trim().toDoubleOrNull() ?: 0.0,
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_pde_equation_is_label),
            value = localizedCalculusString(
                PdeL10n.classificationLabel(classification),
                classification.label,
            ),
        )
        Text(
            localizedCalculusString(
                PdeL10n.classificationMeaning(classification),
                classification.meaning,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        InfoNote(
            stringResource(R.string.tools_calculus_pde_classification_note),
        )
    }

    // The request is one immutable value. A keystroke makes a new request,
    // which cancels the effect of the old one before it can publish an
    // answer. The last completed answer stays on screen while the new solve
    // is pending.
    val request = remember(
        kind, length, spaceSteps, timeSteps, timeEnd, alpha, speed, leftValue,
        rightValue, initialText, velocityText, boundaryText, sourceText, gridPoints,
        iterations,
    ) {
        PdeSolveRequest(
            kind = kind,
            length = length,
            spaceSteps = spaceSteps,
            timeSteps = timeSteps,
            timeEnd = timeEnd,
            alpha = alpha,
            speed = speed,
            leftValue = leftValue,
            rightValue = rightValue,
            initialText = initialText,
            velocityText = velocityText,
            boundaryText = boundaryText,
            sourceText = sourceText,
            gridPoints = gridPoints,
            iterations = iterations,
        )
    }
    var state by remember { mutableStateOf(PdeSolveState()) }
    var recalculating by remember { mutableStateOf(false) }

    LaunchedEffect(request) {
        recalculating = true
        delay(PDE_SOLVE_DEBOUNCE_MS)
        val answered = withContext(Dispatchers.Default) { solvePde(request) }
        // One atomic write: the whole answer area belongs to this request.
        // If a newer request arrived, this effect was cancelled and never
        // reaches this line.
        state = answered
        recalculating = false
    }

    // ------------------------------------------------------- the inputs

    if (kind == PdeKind.HEAT || kind == PdeKind.WAVE) {
        SectionCard(title = stringResource(R.string.tools_calculus_pde_rod_title)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_length_label),
                value = length,
                onValueChange = { length = it },
            )
            PlainField(
                label = stringResource(R.string.tools_calculus_pde_initial_condition_label),
                value = initialText,
                onValueChange = { initialText = it },
                monospace = true,
                placeholder = stringResource(R.string.tools_calculus_pde_placeholder_initial),
            )
            if (kind == PdeKind.WAVE) {
                PlainField(
                    label = stringResource(R.string.tools_calculus_pde_initial_velocity_label),
                    value = velocityText,
                    onValueChange = { velocityText = it },
                    monospace = true,
                    placeholder = stringResource(R.string.tools_calculus_pde_placeholder_zero),
                )
                Text(
                    stringResource(R.string.tools_calculus_pde_wave_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(
                    label = stringResource(R.string.tools_calculus_pde_left_end_label),
                    value = leftValue,
                    onValueChange = { leftValue = it },
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    label = stringResource(R.string.tools_calculus_pde_right_end_label),
                    value = rightValue,
                    onValueChange = { rightValue = it },
                    modifier = Modifier.weight(1f),
                )
            }
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_space_points_label),
                value = spaceSteps,
                onValueChange = { spaceSteps = it },
                integerOnly = true,
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_time_steps_label),
                value = timeSteps,
                onValueChange = { timeSteps = it },
                integerOnly = true,
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_time_to_reach_label),
                value = timeEnd,
                onValueChange = { timeEnd = it },
            )
            if (kind == PdeKind.HEAT) {
                NumberField(
                    label = stringResource(R.string.tools_calculus_pde_diffusivity_label),
                    value = alpha,
                    onValueChange = { alpha = it },
                )
            } else {
                NumberField(
                    label = stringResource(R.string.tools_calculus_pde_speed_label),
                    value = speed,
                    onValueChange = { speed = it },
                )
            }
        }
    } else {
        SectionCard(title = stringResource(R.string.tools_calculus_pde_square_title)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_side_size_label),
                value = length,
                onValueChange = { length = it },
            )
            PlainField(
                label = stringResource(R.string.tools_calculus_pde_boundary_values_label),
                value = boundaryText,
                onValueChange = { boundaryText = it },
                monospace = true,
                placeholder = stringResource(R.string.tools_calculus_pde_placeholder_zero),
            )
            if (kind == PdeKind.POISSON) {
                PlainField(
                    label = stringResource(R.string.tools_calculus_pde_source_label),
                    value = sourceText,
                    onValueChange = { sourceText = it },
                    monospace = true,
                    placeholder = stringResource(R.string.tools_calculus_pde_placeholder_zero),
                )
            }
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_grid_points_label),
                value = gridPoints,
                onValueChange = { gridPoints = it },
                integerOnly = true,
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_pde_max_sweeps_label),
                value = iterations,
                onValueChange = { iterations = it },
                integerOnly = true,
            )
        }
    }

    // ------------------------------------------------------ the answer

    state.failure?.let { failure ->
        ErrorNotice(
            localizedEngineError(
                state.failureKey?.let { EngineErrorMessage(it) }, failure,
            ) ?: failure,
        )
    }
    if (recalculating) {
        Text(
            stringResource(R.string.tools_calculus_recalculating),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val oneD = state.solution1D
    if (oneD != null) {
        val oneDValue = remember(oneD) { { row: Int, column: Int -> oneD.values[row][column] } }
        val pdeLabel1d = stringResource(R.string.tools_calculus_pde_solution_label)
        val pdeValue1d = stringResource(
            R.string.tools_calculus_pde_last_time_value,
            formatReal(oneD.values.last().max()),
        )
        ResultCard(
            label = pdeLabel1d,
            value = pdeValue1d,
            onSave = {
                args.onRecord.record(
                    pdeLabel1d, pdeValue1d,
                    mapOf(
                        "kindName" to kindName, "initialText" to initialText,
                        "boundaryText" to boundaryText, "sourceText" to sourceText,
                        "length" to length,
                    ),
                )
            },
            caption = localizedCalculusString(PdeL10n.method(oneD.method), oneD.method),
            approx = true,
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_pde_stability_number_label),
            value = formatReal(oneD.stability.courant),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_pde_limit_is_label),
            value = formatReal(oneD.stability.limit),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_pde_stable_label),
            value = if (oneD.stability.stable) {
                stringResource(R.string.tools_calculus_yes)
            } else {
                stringResource(R.string.tools_calculus_pde_unstable_value)
            },
        )
        SectionCard(title = stringResource(R.string.tools_calculus_pde_over_space_time_title)) {
            PdeFieldView(
                columns = oneD.values.first().size,
                rows = oneD.values.size,
                value = oneDValue,
                modifier = Modifier.height(260.dp),
            )
            Text(
                stringResource(
                    R.string.tools_calculus_pde_space_time_caption,
                    formatReal(oneD.x.last()),
                    formatReal(oneD.times.last()),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CalculusExplanationCards(
            com.calcsuite.engine.advanced.Explanation(
                definition = "The heat equation describes how heat spreads along a rod, " +
                    "and the wave equation describes how a wave travels along a string.",
                formula = oneD.kind.formula,
                symbols = listOf(
                    "u" to "the quantity being modelled, such as the temperature",
                    "Δx" to "the step in space",
                    "Δt" to "the step in time",
                ),
                conditions = listOf(
                    "The step in time has to satisfy the stability condition, or the " +
                        "numbers grow instead of settling.",
                    "The initial condition and the two boundary values have to be given.",
                ),
                method = oneD.method,
                steps = oneD.steps,
                interpretation = "Each row of the picture is the shape of the rod at one " +
                    "moment, and the rows together show how that shape changes.",
                verification = "The boundary values are imposed at every step, so they are " +
                    "satisfied exactly by the numerical solution.",
                limitations = "This is a numerical approximation with a truncation error " +
                    "of order Δt in time and Δx² in space (order Δt² in time for the wave " +
                    "equation). It is not the exact solution of the equation.",
                l10n = CalculusExplanationL10n.pdeOneDimensional(oneD.method, oneD.steps),
            ),
        )
    }

    val twoD = state.solution2D
    if (twoD != null) {
        val range = remember(twoD.values) { PdeEngine.valueRange(twoD.values) }
        val flat = remember(twoD.values) { PdeEngine.isConstant(twoD.values) }
        val twoDValue = remember(twoD) { { row: Int, column: Int -> twoD.values[row][column] } }
        val pdeLabel2d = if (twoD.converged) {
            stringResource(R.string.tools_calculus_pde_steady_state_label)
        } else {
            "Current field (not converged)"
        }
        val pdeValue2d = stringResource(
            R.string.tools_calculus_pde_steady_state_value,
            formatReal(range.first),
            formatReal(range.second),
        )
        ResultCard(
            label = pdeLabel2d,
            value = pdeValue2d,
            caption = localizedCalculusString(PdeL10n.method(twoD.method), twoD.method),
            approx = true,
            onSave = {
                args.onRecord.record(
                    pdeLabel2d, pdeValue2d,
                    mapOf(
                        "kindName" to kindName, "initialText" to initialText,
                        "boundaryText" to boundaryText, "sourceText" to sourceText,
                        "length" to length,
                    ),
                )
            },
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_pde_sweeps_used_label),
            value = twoD.iterations.toString(),
        )
        ResultRow(
            label = "Converged",
            value = stringResource(
                if (twoD.converged) R.string.tools_advanced_common_yes
                else R.string.tools_advanced_common_no,
            ),
        )
        ResultRow(
            label = "Final largest change",
            value = formatReal(twoD.largestChange),
        )
        if (flat) {
            // A steady state with one value everywhere is the right answer
            // for a constant boundary, but the picture is then a single
            // colour, which looks like a fault unless it is explained.
            InfoNote(
                stringResource(R.string.tools_calculus_pde_flat_note),
            )
        }
        SectionCard(title = stringResource(R.string.tools_calculus_pde_field_title)) {
            PdeFieldView(
                columns = twoD.x.size,
                rows = twoD.y.size,
                value = twoDValue,
                modifier = Modifier.height(300.dp),
            )
            Text(
                stringResource(
                    R.string.tools_calculus_pde_field_caption,
                    formatReal(twoD.x.last()),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CalculusExplanationCards(
            com.calcsuite.engine.advanced.Explanation(
                definition = "Laplace's equation says the value is an average of its " +
                    "neighbours, and Poisson's equation adds a source term.",
                formula = twoD.kind.formula,
                symbols = listOf(
                    "u" to "the quantity being modelled",
                    "f(x, y)" to "the source, for Poisson's equation",
                ),
                conditions = listOf(
                    "The boundary values have to be given, or the problem has no " +
                        "unique answer.",
                    "The relaxation stops when the largest change is below the tolerance, " +
                        "or when the iteration limit is reached; the result says which happened.",
                ),
                method = twoD.method,
                steps = twoD.steps,
                interpretation = if (twoD.converged) {
                    "The picture is the steady state: the shape the quantity settles into " +
                        "once it has stopped changing."
                } else {
                    "The iteration limit was reached, so the picture is the current iterate " +
                        "rather than a confirmed steady state."
                },
                verification = "The boundary values are never changed by the " +
                    "relaxation, so they hold exactly.",
                limitations = "This is a numerical approximation. The region is a " +
                    "square, and the boundary is given by a single expression along " +
                    "all four sides.",
                l10n = if (twoD.converged) {
                    CalculusExplanationL10n.pdeTwoDimensional(twoD.method, twoD.steps)
                } else {
                    null
                },
            ),
        )
    }
}

/**
 * A colour map of a field of values.
 *
 * The colours are sampled into a bitmap off the composition thread, with no
 * more pixels than the canvas has, and the bitmap is then stretched to the
 * canvas with nearest-neighbour filtering. The old per-cell drawRect loop
 * could draw over a million rectangles for the largest grid.
 */
@Composable
private fun PdeFieldView(
    rows: Int,
    columns: Int,
    value: (Int, Int) -> Double,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val scale = remember(accent, tertiary) { fieldScale(accent, tertiary) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(value, rows, columns, scale, canvasSize) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        // At most one pixel per canvas pixel, and never more than one pixel
        // per field cell: small fields are simply stretched by the draw call.
        val pixelWidth = minOf(columns, canvasSize.width)
        val pixelHeight = minOf(rows, canvasSize.height)
        val next = withContext(Dispatchers.Default) {
            val pixels = fieldArgbPixels(rows, columns, value, pixelWidth, pixelHeight, scale)
            val raw = Bitmap.createBitmap(pixelWidth, pixelHeight, Bitmap.Config.ARGB_8888)
            raw.setPixels(pixels, 0, pixelWidth, 0, 0, pixelWidth, pixelHeight)
            raw.asImageBitmap()
        }
        bitmap = next
    }

    val image = bitmap
    Canvas(modifier.fillMaxWidth().onSizeChanged { canvasSize = it }) {
        if (image != null && size.width > 0f && size.height > 0f) {
            drawImage(
                image = image,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

/**
 * Samples a field into packed ARGB pixels, row by row from the top of the
 * picture down. Row 0 of the field is at the bottom, so the top pixel row
 * reads field row `rows - 1`. Each pixel takes the field cell nearest its
 * centre. The colour range and the colour maths are exactly the ones the
 * previous per-cell drawing used.
 */
internal fun fieldArgbPixels(
    rows: Int,
    columns: Int,
    value: (Int, Int) -> Double,
    pixelWidth: Int,
    pixelHeight: Int,
    scale: Triple<Color, Color, Color>,
): IntArray {
    val pixels = IntArray(maxOf(0, pixelWidth) * maxOf(0, pixelHeight))
    if (rows <= 0 || columns <= 0 || pixelWidth <= 0 || pixelHeight <= 0) return pixels

    var lowest = Double.POSITIVE_INFINITY
    var highest = Double.NEGATIVE_INFINITY
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val v = value(row, column)
            if (v < lowest) lowest = v
            if (v > highest) highest = v
        }
    }
    if (!lowest.isFinite()) lowest = 0.0
    if (!highest.isFinite()) highest = 1.0
    if (highest - lowest < 1e-12) highest = lowest + 1.0

    val (low, middle, high) = scale
    for (py in 0 until pixelHeight) {
        val row = ((pixelHeight - 1 - py + 0.5) * rows / pixelHeight)
            .toInt().coerceIn(0, rows - 1)
        val offset = py * pixelWidth
        for (px in 0 until pixelWidth) {
            val column = ((px + 0.5) * columns / pixelWidth)
                .toInt().coerceIn(0, columns - 1)
            val v = value(row, column)
            val t = ((v - lowest) / (highest - lowest)).coerceIn(0.0, 1.0)
            pixels[offset + px] = colourFor(t, low, middle, high).toArgb()
        }
    }
    return pixels
}

/**
 * The three colours of a field: the accent's own dark shade for the low
 * values, the accent in the middle and the app's third colour for the high
 * ones.
 *
 * The picture is therefore in the app's palette, and follows the accent the
 * user has chosen, rather than in colours of its own.
 */
internal fun fieldScale(accent: Color, tertiary: Color): Triple<Color, Color, Color> {
    val hsl = accent.toHsl()
    val low = fromHsl(hsl.hue, maxOf(hsl.saturation, 0.45f), 0.28f)
    return Triple(low, accent, tertiary)
}

/**
 * The colour of a value on the scale: the low colour at the bottom, the
 * middle colour in the middle and the high colour at the top.
 */
private fun colourFor(t: Double, low: Color, middle: Color, high: Color): Color {
    return if (t < 0.5) {
        lerp(low, middle, (t / 0.5).toFloat())
    } else {
        lerp(middle, high, ((t - 0.5) / 0.5).toFloat())
    }
}

private fun lerp(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)
