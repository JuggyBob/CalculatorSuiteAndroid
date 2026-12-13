package com.calcsuite.ui.tools.calculus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.FourierEngine
import com.calcsuite.engine.advanced.FourierOperations
import com.calcsuite.engine.advanced.formatReal
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.Node
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.tools.ToolArgs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill

/** The largest number of harmonics this tool offers; the engine allows more. */
private const val MAX_TOOL_HARMONICS = 60

/**
 * The Fourier Analysis tool.
 *
 * There are two modes: a Fourier series built from an expression, and the
 * discrete transform of a list of samples. They are kept apart, because a
 * series is about a function and the transform is about a finite record.
 */
@Composable
fun FourierToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        FourierToolContent(args)
    }
}

/** The content of the tool, without the scaffold. */
@Composable
fun FourierToolContent(args: ToolArgs) {
    var modeName by rememberSaveable { mutableStateOf("Series") }
    var functionText by rememberSaveable {
        mutableStateOf(args.prefill("functionText", "expression") ?: "sin(x)")
    }
    var variable by rememberSaveable { mutableStateOf(args.prefill("variable") ?: "x") }
    var period by rememberSaveable { mutableStateOf(args.prefill("period") ?: "6.283185307179586") }
    var harmonics by rememberSaveable { mutableStateOf(args.prefill("harmonics") ?: "3") }
    var samplesText by rememberSaveable { mutableStateOf("0, 1, 0, -1, 0, 1, 0, -1") }
    var interval by rememberSaveable { mutableStateOf("1") }

    val mode = if (modeName == "Series") "Series" else "Samples"

    // A typed-in harmonic count is clamped to the same range the buttons
    // offer, so a mistaken 100000 cannot start an unbounded computation.
    val typedHarmonics = harmonics.trim().toIntOrNull()
    val harmonicsTooLarge = typedHarmonics != null && typedHarmonics > MAX_TOOL_HARMONICS

    // A malformed sample is an error, not a zero: the whole list is rejected so
    // no transform is run against a different signal from the one on screen.
    val sampleValues = remember(samplesText) {
        CalculusInputValidation.finiteDoubleList(samplesText)
    }
    val samplesInvalid = sampleValues == null
    val safeSamples = sampleValues.orEmpty()
    val tooManySamples = safeSamples.size > FourierEngine.MAX_SAMPLES

    val parsed = remember(functionText) {
        when (val result = CalculusParser.parse(functionText)) {
            is CalcResult.Ok -> result.value
            is CalcResult.Err -> null
        }
    }
    val parseError = remember(functionText) {
        when (val result = CalculusParser.parse(functionText)) {
            is CalcResult.Ok -> null
            is CalcResult.Err -> result.error
        }
    }

    // Numeric fields are read once, strictly: an invalid field never falls back
    // to a default, because the result would then answer a different problem.
    val periodValue = CalculusInputValidation.finiteDouble(period)
    val harmonicsValue = CalculusInputValidation.boundedInt(harmonics, 0, MAX_TOOL_HARMONICS)
    val periodInvalid = periodValue == null
    val harmonicsInvalid = harmonicsValue == null
    val intervalValue = CalculusInputValidation.finiteDouble(interval)
    val intervalInvalid = intervalValue == null || intervalValue <= 0.0

    var seriesResult by remember { mutableStateOf<FourierOperations.SeriesResult?>(null) }
    var transformResult by remember { mutableStateOf<FourierOperations.TransformResult?>(null) }

    LaunchedEffect(parsed, periodValue, harmonicsValue, mode) {
        if (mode == "Series" && parsed != null && periodValue != null && harmonicsValue != null) {
            seriesResult = withContext(Dispatchers.Default) {
                FourierOperations.series(
                    parsed,
                    variable.trim().ifBlank { "x" },
                    periodValue,
                    harmonicsValue,
                )
            }
        } else {
            seriesResult = null
        }
    }

    LaunchedEffect(sampleValues, intervalValue, mode) {
        val values = sampleValues
        if (mode == "Samples" && values != null && intervalValue != null &&
            !intervalInvalid && !tooManySamples
        ) {
            transformResult = withContext(Dispatchers.Default) {
                if (values.size < 2) null
                else FourierOperations.transformOrNull(values.toDoubleArray(), intervalValue)
            }
        } else {
            transformResult = null
        }
    }

    FormulaCard(
        formula = "f(x) ≈ a₀/2 + Σₙ₌₁ᴺ [aₙ·cos(2πnx/T) + bₙ·sin(2πnx/T)]\n" +
            "aₙ = (2/T)·∫ f(x)·cos(2πnx/T) dx\n" +
            "bₙ = (2/T)·∫ f(x)·sin(2πnx/T) dx",
        explanation = stringResource(R.string.tools_calculus_fourier_formula_explanation),
        variables = listOf(
            "T" to stringResource(R.string.tools_calculus_fourier_symbol_period),
            "N" to stringResource(R.string.tools_calculus_fourier_symbol_harmonics),
            "aₙ, bₙ" to stringResource(R.string.tools_calculus_fourier_symbol_coefficients),
        ),
    )

    SegmentedChoice(
        options = listOf(
            "Series" to stringResource(R.string.tools_calculus_fourier_mode_series),
            "Samples" to stringResource(R.string.tools_calculus_fourier_mode_samples),
        ),
        selected = mode,
        onSelect = { modeName = it },
        label = stringResource(R.string.tools_calculus_fourier_input_label),
    )

    if (mode == "Series") {
        SectionCard(title = stringResource(R.string.tools_calculus_the_function_title)) {
            PlainField(
                label = "f(x) =",
                value = functionText,
                onValueChange = { functionText = it },
                monospace = true,
                placeholder = stringResource(R.string.tools_calculus_fourier_placeholder_sin),
            )
            PlainField(
                label = stringResource(R.string.tools_calculus_fourier_variable_label),
                value = variable,
                onValueChange = { variable = it },
                monospace = true,
                placeholder = stringResource(R.string.tools_calculus_fourier_placeholder_variable),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_fourier_period_label),
                value = period,
                onValueChange = { period = it },
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_fourier_harmonics_label),
                value = harmonics,
                onValueChange = { harmonics = it },
                integerOnly = true,
            )
            parseError?.let { ErrorNotice(localizedEngineError(it)) }
            if (periodInvalid) ErrorNotice(stringResource(R.string.common_invalid_number))
            if (harmonicsInvalid && !harmonicsTooLarge) {
                ErrorNotice(stringResource(R.string.common_invalid_number))
            }
            if (harmonicsTooLarge) {
                ErrorNotice(
                    stringResource(
                        R.string.tools_calculus_fourier_harmonics_limit,
                        MAX_TOOL_HARMONICS,
                        typedHarmonics,
                    ),
                )
            }
            InfoNote(
                stringResource(R.string.tools_calculus_fourier_periodic_note),
            )
        }
    } else {
        SectionCard(title = stringResource(R.string.tools_calculus_fourier_samples_title)) {
            PlainField(
                label = stringResource(R.string.tools_calculus_fourier_sample_values_label),
                value = samplesText,
                onValueChange = { samplesText = it },
                monospace = true,
                placeholder = stringResource(R.string.tools_calculus_fourier_placeholder_samples),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_fourier_length_of_record_label),
                value = interval,
                onValueChange = { interval = it },
                error = if (intervalInvalid) stringResource(R.string.common_invalid_number) else null,
            )
            if (tooManySamples) {
                ErrorNotice(
                    pluralStringResource(
                        R.plurals.tools_calculus_fourier_samples_limit,
                        safeSamples.size,
                        safeSamples.size,
                        FourierEngine.MAX_SAMPLES,
                    ),
                )
            }
            if (samplesInvalid) {
                ErrorNotice(stringResource(R.string.common_invalid_number))
            }
            InfoNote(
                stringResource(
                    R.string.tools_calculus_fourier_samples_note,
                    FourierEngine.MAX_SAMPLES,
                ),
            )
        }
    }

    // ------------------------------------------------------------ the answer

    val series = seriesResult
    if (series != null) {
        ResultCard(
            label = stringResource(R.string.tools_calculus_fourier_series_label),
            value = series.series.render(variable.trim().ifBlank { "x" }),
            caption = pluralStringResource(
                R.plurals.tools_calculus_fourier_harmonics_caption,
                series.series.harmonics,
                series.series.harmonics,
                formatReal(series.series.period),
            ),
            approx = true,
            onCopy = {
                    args.onRecord.record(
                        "Fourier series of \$functionText",
                        it,
                        mapOf(
                            "functionText" to functionText,
                            "variable" to variable,
                            "interval" to interval,
                            "harmonics" to harmonics,
                        ),
                    )
                },
            copyValue = series.series.render(variable.trim().ifBlank { "x" }),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_fourier_constant_term_label),
            value = formatReal(series.series.a0 / 2),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_fourier_difference_label),
            value = formatReal(series.error),
        )
        ExplanationCards(series.explanation)
    }

    val transform = transformResult
    if (transform != null) {
        ResultCard(
            label = stringResource(R.string.tools_calculus_fourier_discrete_transform_label),
            value = pluralStringResource(
                R.plurals.tools_calculus_fourier_bins_caption,
                transform.transform.sampleCount,
                transform.transform.sampleCount,
                formatReal(transform.transform.frequencyResolution),
            ),
            caption = stringResource(
                R.string.tools_calculus_fourier_strongest_prefix,
                transform.transform.bins.maxByOrNull { it.amplitude }?.let {
                    stringResource(
                        R.string.tools_calculus_fourier_bin_at,
                        it.index + 1,
                        formatReal(it.frequency),
                    )
                } ?: stringResource(R.string.tools_calculus_fourier_none),
            ),
            approx = true,
        )
        SectionCard(title = stringResource(R.string.tools_calculus_fourier_bins_title)) {
            for (bin in transform.transform.bins.take(8)) {
                ResultRow(
                    label = stringResource(
                        R.string.tools_calculus_fourier_bin_row_label,
                        bin.index + 1,
                        formatReal(bin.frequency),
                    ),
                    value = stringResource(
                        R.string.tools_calculus_fourier_amplitude_phase,
                        formatReal(bin.amplitude),
                        formatReal(bin.phase),
                    ),
                )
            }
            if (transform.transform.bins.size > 8) {
                Text(
                    pluralStringResource(
                        R.plurals.tools_calculus_fourier_more_bins,
                        transform.transform.bins.size - 8,
                        transform.transform.bins.size - 8,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ExplanationCards(transform.explanation)
    }

    // ------------------------------------------------------------- the graph

    if (mode == "Series" && parsed != null && series != null) {
        SectionCard(title = stringResource(R.string.tools_calculus_fourier_function_approx_title)) {
            FourierGraph(
                function = parsed,
                variable = variable.trim().ifBlank { "x" },
                series = series.series,
                modifier = Modifier.height(260.dp),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = {
                    val n = (harmonics.trim().toIntOrNull() ?: 3) - 1
                    harmonics = n.coerceIn(1, MAX_TOOL_HARMONICS).toString()
                }) {
                    Text(stringResource(R.string.tools_calculus_fourier_fewer_harmonics))
                }
                TextButton(onClick = {
                    val n = (harmonics.trim().toIntOrNull() ?: 3) + 1
                    harmonics = n.coerceAtMost(MAX_TOOL_HARMONICS).toString()
                }) {
                    Text(stringResource(R.string.tools_calculus_fourier_more_harmonics))
                }
            }
            Text(
                stringResource(R.string.tools_calculus_fourier_function_curve_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (mode == "Samples") {
        SectionCard(title = stringResource(R.string.tools_calculus_fourier_samples_spectrum_title)) {
            SampleGraph(
                samples = safeSamples.take(FourierEngine.MAX_SAMPLES).toDoubleArray(),
                transform = transform?.transform,
                modifier = Modifier.height(240.dp),
            )
            Text(
                stringResource(R.string.tools_calculus_fourier_samples_graph_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The function and its truncated series, drawn together.
 */
@Composable
private fun FourierGraph(
    function: Node,
    variable: String,
    series: FourierEngine.Series,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val second = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.fillMaxWidth()) {
        val from = series.from
        val to = series.from + series.period
        val points = 240
        val functionPoints = FourierEngine.sampleFunction(function, variable, from, to, points)
        val seriesPoints = FourierEngine.sample(series, from, to, points)
        if (functionPoints.isEmpty() && seriesPoints.isEmpty()) return@Canvas

        var lowest = Double.POSITIVE_INFINITY
        var highest = Double.NEGATIVE_INFINITY
        for ((_, y) in functionPoints + seriesPoints) {
            if (y < lowest) lowest = y
            if (y > highest) highest = y
        }
        if (!lowest.isFinite()) return@Canvas
        if (highest - lowest < 1e-9) { highest = lowest + 1.0; lowest -= 1.0 }
        val margin = (highest - lowest) * 0.1

        fun toPx(x: Double, y: Double) = Offset(
            (((x - from) / (to - from)) * size.width).toFloat(),
            (size.height - ((y - lowest + margin) / (highest - lowest + 2 * margin)) * size.height)
                .toFloat(),
        )

        // The axis.
        val axisY = toPx(0.0, 0.0).y
        drawLine(
            Color(0x33FFFFFF),
            Offset(0f, axisY),
            Offset(size.width, axisY),
            strokeWidth = 1.2f,
        )

        // The function.
        if (functionPoints.size > 1) {
            val path = Path()
            functionPoints.forEachIndexed { index, (x, y) ->
                val point = toPx(x, y)
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(
                path,
                Color(0xFF7BE3B0),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f),
            )
        }

        // The truncated series.
        if (seriesPoints.size > 1) {
            val path = Path()
            seriesPoints.forEachIndexed { index, (x, y) ->
                val point = toPx(x, y)
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(
                path,
                Color(0xFFFFC46B),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8f),
            )
        }
    }
}

/**
 * The samples and the spectrum of the transform, side by side.
 */
@Composable
private fun SampleGraph(
    samples: DoubleArray,
    transform: FourierEngine.Transform?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth()) {
        val gap = size.width * 0.06f
        val halfWidth = (size.width - gap) / 2
        if (samples.isEmpty()) return@Canvas

        var lowest = samples.min()
        var highest = samples.max()
        if (highest - lowest < 1e-9) { highest = lowest + 1.0; lowest -= 1.0 }
        val margin = (highest - lowest) * 0.12

        // The signal.
        val step = halfWidth / samples.size
        for (i in samples.indices) {
            val x = i * step
            val y = (size.height -
                ((samples[i] - lowest + margin) / (highest - lowest + 2 * margin)) * size.height)
                .toFloat()
            drawLine(
                Color(0xFF7BE3B0),
                Offset(x, size.height),
                Offset(x, y.toFloat()),
                strokeWidth = 2f,
            )
        }
        drawLine(
            Color(0x33FFFFFF),
            Offset(0f, size.height),
            Offset(halfWidth, size.height),
            strokeWidth = 1.2f,
        )

        // The spectrum.
        if (transform == null) return@Canvas
        val bins = transform.bins.take(transform.bins.size / 2 + 1)
        if (bins.isEmpty()) return@Canvas
        val largest = bins.maxOf { it.amplitude }.takeIf { it > 0.0 } ?: 1.0
        val binWidth = halfWidth / bins.size
        bins.forEachIndexed { index, bin ->
            val x = halfWidth + gap + index * binWidth
            val height = ((bin.amplitude / largest) * (size.height - 8f)).toFloat()
            drawRect(
                Color(0xFFFFC46B),
                topLeft = Offset(x, size.height - height),
                size = androidx.compose.ui.geometry.Size(binWidth * 0.8f, height),
            )
        }
    }
}
