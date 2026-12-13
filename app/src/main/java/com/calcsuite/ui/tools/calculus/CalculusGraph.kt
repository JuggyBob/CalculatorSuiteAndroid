package com.calcsuite.ui.tools.calculus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calcsuite.R
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * The view of a calculus curve: x-range, y-range and whether each layer is drawn.
 * Held by the caller so the graph can be reset or shared with the read-out.
 */
data class GraphView(
    val xMin: Double,
    val xMax: Double,
    val yMin: Double,
    val yMax: Double,
    val showFunction: Boolean,
    val showDerivative: Boolean,
    val showIntegral: Boolean,
) {
    companion object {
        val Default = GraphView(-10.0, 10.0, -10.0, 10.0, true, false, false)
    }
}

/**
 * Interactive plot of a function, optionally with its derivative and a shaded
 * area under the curve.
 *
 * Pinch zooms about the gesture focus and dragging pans; resetting the
 * view is the caller's button (17-F22: there is no double-tap reset).
 * Zoom is clamped so the view can never collapse to a
 * single point or drift so far out that the grid stops being meaningful.
 */
@Composable
fun CalculusGraph(
    function: Node?,
    derivative: Node?,
    integralArea: Pair<Double, Double>?,
    view: GraphView,
    onViewChange: (GraphView) -> Unit,
    curveColor: Color,
    derivativeColor: Color,
    modifier: Modifier = Modifier,
    // 29-1: the plotted variable (the tool's v, e.g. t). Sampling with a
    // hardcoded x made every non-x graph silently blank.
    variableName: String = "x",
) {
    var liveView by remember { mutableStateOf(view) }
    // 17-F20: sync via effect, not a state write during composition
    // (which forced an extra recomposition per external view change).
    LaunchedEffect(view) { liveView = view }

    val functionText = function?.let { NodePrinter.print(it) }
        ?: stringResource(R.string.tools_calculus_nothing)
    val prefix = stringResource(R.string.tools_calculus_graph_cd_prefix, functionText)
    val derivativePart = if (derivative != null) {
        stringResource(R.string.tools_calculus_graph_cd_derivative)
    } else {
        ""
    }
    val areaPart = integralArea?.let {
        stringResource(
            R.string.tools_calculus_graph_cd_area,
            NodePrinter.format(it.first),
            NodePrinter.format(it.second),
        )
    } ?: ""
    // 17-F20: describe the live (drawn) view, not the prop, so the
    // accessibility text cannot diverge from the picture mid-gesture.
    val rangePart = stringResource(
        R.string.tools_calculus_graph_cd_range,
        NodePrinter.format(liveView.xMin),
        NodePrinter.format(liveView.xMax),
    )
    val describe = prefix + derivativePart + areaPart + rangePart

    // 17-F8: tick labels and axis titles, drawn with the same measurer
    // pattern as ComplexPlaneView/ShapeDiagram (Batch G left this graph
    // with grid lines only, so a panned/zoomed view could not be read).
    val textMeasurer = rememberTextMeasurer()
    val tickLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier
            // Curve points are sampled across the full width and steep
            // sections routinely produce coordinates far outside the visible
            // window. Without this clip the plot would paint over whatever sits
            // around it, so the caller must see the graph stay inside its box.
            .clipToBounds()
            .then(Modifier.pointerInput(function, derivative) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    liveView = GraphViewport.transform(
                        liveView,
                        focusX = centroid.x.toDouble(),
                        focusY = centroid.y.toDouble(),
                        panX = pan.x.toDouble(),
                        panY = pan.y.toDouble(),
                        zoom = zoom.toDouble(),
                        widthPx = size.width.toDouble().coerceAtLeast(1.0),
                        heightPx = size.height.toDouble().coerceAtLeast(1.0),
                    )
                    onViewChange(liveView)
                }
            })
            .semantics { contentDescription = describe },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawGrid(liveView)
            drawTickLabels(liveView, textMeasurer, tickLabelColor, variableName)
            integralArea?.let { (from, to) ->
                drawIntegral(function, from, to, liveView, curveColor.copy(alpha = 0.22f), variableName)
            }
            if (liveView.showFunction && function != null) drawCurve(function, liveView, curveColor, strokeWidth = 2.5f * density, variableName = variableName)
            if (liveView.showDerivative && derivative != null) drawCurve(derivative, liveView, derivativeColor, strokeWidth = 1.8f * density, dashed = true, variableName = variableName)
        }
    }
}

/**
 * Pan/zoom arithmetic for the plot, kept free of Compose so it can be tested
 * directly — a two-finger pinch cannot be injected through adb, but the maths
 * behind it can.
 */
object GraphViewport {

    private const val MIN_SPAN = 1e-4
    private const val MAX_SPAN = 1e7

    fun transform(
        view: GraphView,
        focusX: Double,
        focusY: Double,
        panX: Double,
        panY: Double,
        zoom: Double,
        widthPx: Double,
        heightPx: Double,
    ): GraphView {
        val spanX = view.xMax - view.xMin
        val spanY = view.yMax - view.yMin
        val safeWidth = widthPx.coerceAtLeast(1.0)
        val safeHeight = heightPx.coerceAtLeast(1.0)
        val unitsPerPxX = spanX / safeWidth
        val unitsPerPxY = spanY / safeHeight

        // The point under the fingers stays under the fingers while zooming.
        val focusWorldX = view.xMin + focusX * unitsPerPxX
        val focusWorldY = view.yMax - focusY * unitsPerPxY
        val safeZoom = if (zoom.isFinite() && zoom > 0.0) zoom else 1.0
        val newSpanX = (spanX / safeZoom).coerceIn(MIN_SPAN, MAX_SPAN)
        val newSpanY = (spanY / safeZoom).coerceIn(MIN_SPAN, MAX_SPAN)

        val ratioX = if (spanX == 0.0) 0.5 else (focusWorldX - view.xMin) / spanX
        val ratioY = if (spanY == 0.0) 0.5 else (focusWorldY - view.yMin) / spanY

        // The picture moves with the finger in both directions. The sign is
        // different on the two axes only because the y axis points up while
        // the screen's does not. The pan is converted with the NEW spans
        // (29-21, Low companion; as in PlotViewportMath), so a combined
        // pinch-and-pan gesture does not drift by the zoom factor.
        val newMinX = focusWorldX - ratioX * newSpanX - panX * (newSpanX / safeWidth)
        val newMaxY = focusWorldY + (1 - ratioY) * newSpanY + panY * (newSpanY / safeHeight)
        return view.copy(
            xMin = newMinX,
            xMax = newMinX + newSpanX,
            yMin = newMaxY - newSpanY,
            yMax = newMaxY,
        )
    }
}

/** Draws grid lines and axes for the visible window. */
private fun DrawScope.drawGrid(view: GraphView) {
    val stepX = niceStep((view.xMax - view.xMin) / 6.0)
    val stepY = niceStep((view.yMax - view.yMin) / 6.0)
    val minor = 0.5f * density

    // One tick list per axis drives both the lines here and the labels in
    // drawTickLabels, so a label can never sit beside the wrong line.
    for (gx in gridTickValues(view.xMin, view.xMax, stepX)) {
        val px = xToPx(gx, view).toFloat()
        drawLine(
            color = if (abs(gx) < stepX * 1e-9) Color(0xFF9E9E9E) else Color(0x1A808080),
            start = Offset(px, 0f),
            end = Offset(px, size.height),
            strokeWidth = if (abs(gx) < stepX * 1e-9) 1.2f * density else minor,
        )
    }

    for (gy in gridTickValues(view.yMin, view.yMax, stepY)) {
        val py = yToPx(gy, view).toFloat()
        drawLine(
            color = if (abs(gy) < stepY * 1e-9) Color(0xFF9E9E9E) else Color(0x1A808080),
            start = Offset(0f, py),
            end = Offset(size.width, py),
            strokeWidth = if (abs(gy) < stepY * 1e-9) 1.2f * density else minor,
        )
    }
}

/**
 * The tick positions inside [min]..[max] for a grid [step]: from the first
 * multiple of the step at or below [min], stepping by the step, exactly as
 * the grid lines were always drawn. Empty for a degenerate step or range.
 * Capped so a pathological step cannot loop for ever.
 */
fun gridTickValues(min: Double, max: Double, step: Double): List<Double> {
    if (!min.isFinite() || !max.isFinite() || !step.isFinite() || step <= 0.0 || max < min) {
        return emptyList()
    }
    val ticks = mutableListOf<Double>()
    var value = floor(min / step) * step
    while (value <= max && ticks.size < 10_000) {
        ticks.add(value)
        value += step
    }
    return ticks
}

/**
 * 17-F8: numeric tick labels along the bottom (x) and left (y) edges and
 * the two axis titles, clamped inside the canvas the same way
 * ComplexPlaneView clamps its tick labels. The x-axis title is the plotted
 * variable (for example "t"); the y-axis title is the function value.
 */
private fun DrawScope.drawTickLabels(
    view: GraphView,
    textMeasurer: TextMeasurer,
    labelColor: Color,
    xAxisTitle: String,
) {
    val tickStyle = TextStyle(color = labelColor, fontSize = 10.sp)
    val stepX = niceStep((view.xMax - view.xMin) / 6.0)
    val stepY = niceStep((view.yMax - view.yMin) / 6.0)

    for (gx in gridTickValues(view.xMin, view.xMax, stepX)) {
        val px = xToPx(gx, view).toFloat()
        if (px < 0f || px > size.width) continue
        val layout = textMeasurer.measure(AnnotatedString(NodePrinter.format(gx)), tickStyle)
        val maxLeft = (size.width - layout.size.width - 4f).coerceAtLeast(4f)
        val left = (px - layout.size.width / 2f).coerceIn(4f, maxLeft)
        drawText(layout, topLeft = Offset(left, size.height - layout.size.height - 4f))
    }
    for (gy in gridTickValues(view.yMin, view.yMax, stepY)) {
        val py = yToPx(gy, view).toFloat()
        if (py < 0f || py > size.height) continue
        val layout = textMeasurer.measure(AnnotatedString(NodePrinter.format(gy)), tickStyle)
        val maxTop = (size.height - layout.size.height - 4f).coerceAtLeast(4f)
        val top = (py - layout.size.height / 2f).coerceIn(4f, maxTop)
        drawText(layout, topLeft = Offset(4f, top))
    }

    if (xAxisTitle.isNotBlank()) {
        val layout = textMeasurer.measure(AnnotatedString(xAxisTitle), tickStyle)
        val left = (size.width - layout.size.width - 4f).coerceAtLeast(4f)
        val top = (size.height - 2 * layout.size.height - 8f).coerceAtLeast(4f)
        drawText(layout, topLeft = Offset(left, top))
    }
    val yTitle = textMeasurer.measure(AnnotatedString("y"), tickStyle)
    drawText(yTitle, topLeft = Offset(4f, 4f))
}

/** Fills the region under the curve between two x values. */
private fun DrawScope.drawIntegral(
    function: Node?,
    from: Double,
    to: Double,
    view: GraphView,
    color: Color,
    variableName: String = "x",
) {
    if (function == null) return
    // 29-9: order the limits first (from > to shades the same region;
    // the sign of the integral is carried by the numeric result), then
    // clamp to the visible window. An empty range shades nothing.
    val (left, right) = orderedIntegralRange(from, to, view.xMin, view.xMax) ?: return
    val baseline = yToPx(0.0, view).coerceIn(0f, size.height)

    // 29-9: shade each continuous piece as its own closed sub-path.
    // An undefined / out-of-window / pixel-jump sample closes the
    // current piece at the last good sample instead of lineTo-ing the
    // next good one straight across the hole or pole.
    val path = Path()
    var segmentActive = false
    var segmentPoints = 0
    var previousX = left
    var previousPy = 0f

    fun closeSegment(endX: Double) {
        if (segmentActive && segmentPoints >= 2) {
            path.lineTo(xToPx(endX, view).toFloat(), baseline)
            path.close()
        }
        segmentActive = false
        segmentPoints = 0
    }

    // 17-F7: same sampling density as the curve (was a fixed 240 over the
    // shaded range, so steep fills visibly detached from their curve).
    val steps = curveSampleSteps(size.width)
    for (i in 0..steps) {
        val x = left + (right - left) * i / steps
        val py = samplePy(function, variableName, x, view)
        if (py == null) {
            closeSegment(previousX)
            continue
        }
        val px = xToPx(x, view).toFloat()
        if (!segmentActive) {
            path.moveTo(px, baseline)
            path.lineTo(px, py)
            segmentActive = true
            segmentPoints = 1
        } else {
            var breakSegment = false
            val deltaPy = abs(py.toDouble() - previousPy.toDouble())
            if (deltaPy > size.height.toDouble() * CURVE_JUMP_TRIGGER_FRACTION) {
                val midX = (previousX + x) / 2.0
                val midPy = samplePy(function, variableName, midX, view)
                breakSegment = shouldBreakCurveSegment(
                    previousPy.toDouble(),
                    py.toDouble(),
                    midPy?.toDouble(),
                    size.height.toDouble(),
                )
                if (!breakSegment && midPy != null) {
                    path.lineTo(xToPx(midX, view).toFloat(), midPy)
                }
            }
            if (breakSegment) {
                closeSegment(previousX)
                path.moveTo(px, baseline)
                path.lineTo(px, py)
                segmentActive = true
                segmentPoints = 1
            } else {
                path.lineTo(px, py)
                segmentPoints++
            }
        }
        previousX = x
        previousPy = py
    }
    closeSegment(right)
    drawPath(path, color)
}

/**
 * Samples a curve across the visible width. Breaks the path whenever the
 * function is undefined so poles appear as jumps instead of tall spikes.
 *
 * 29-10 / 17-F2: a vertical pixel jump between two consecutive kept
 * samples is probed at its midpoint x first. A pole or jump between the
 * samples puts the midpoint far off the chord (or makes it undefined),
 * so the segment is broken; a genuinely steep but continuous curve
 * passes through its midpoint near the chord and is kept.
 */
private fun DrawScope.drawCurve(
    node: Node,
    view: GraphView,
    color: Color,
    strokeWidth: Float,
    dashed: Boolean = false,
    variableName: String = "x",
) {
    val path = Path()
    // 29-15 DOCUMENTED RESIDUAL (not fixed): sampling is fixed and capped
    // (see curveSampleSteps), so a feature narrower than the sample
    // spacing (or a fast oscillation above Nyquist) can be missed or
    // aliased. Adaptive subdivision was judged a redesign beyond this fix
    // pass; the midpoint probe only adjudicates sampled segments.
    val steps = curveSampleSteps(size.width)
    var penDown = false
    var previousX = view.xMin
    var previousPy = 0f
    for (i in 0..steps) {
        val x = view.xMin + (view.xMax - view.xMin) * i / steps
        // Usable samples only; points far outside the window still get a
        // clipped segment because samplePy keeps the [-H, 2H] tolerance band.
        val py = samplePy(node, variableName, x, view)
        if (py == null) {
            penDown = false
            continue
        }
        val px = xToPx(x, view).toFloat()
        if (!penDown) {
            path.moveTo(px, py)
        } else {
            var breakSegment = false
            val deltaPy = abs(py.toDouble() - previousPy.toDouble())
            if (deltaPy > size.height.toDouble() * CURVE_JUMP_TRIGGER_FRACTION) {
                val midX = (previousX + x) / 2.0
                val midPy = samplePy(node, variableName, midX, view)
                breakSegment = shouldBreakCurveSegment(
                    previousPy.toDouble(),
                    py.toDouble(),
                    midPy?.toDouble(),
                    size.height.toDouble(),
                )
                if (!breakSegment && midPy != null) {
                    path.lineTo(xToPx(midX, view).toFloat(), midPy)
                }
            }
            if (breakSegment) path.moveTo(px, py) else path.lineTo(px, py)
        }
        penDown = true
        previousX = x
        previousPy = py
    }
    val effect = if (dashed) {
        androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f * density, 6f * density))
    } else {
        null
    }
    drawPath(path, color, style = Stroke(width = strokeWidth, pathEffect = effect))
}

/**
 * 29-9: the x-range actually shaded for an integral area, ordered and
 * clamped to the visible window. Reversed limits (from > to) shade the
 * same region as the ordered pair; equal limits, limits that clamp to
 * the same edge, and NaN limits shade nothing.
 */
/**
 * 17-F7: sample count for a canvas of this pixel width, shared by the
 * curve and the integral shade so both break at the same samples.
 */
internal fun curveSampleSteps(widthPx: Float): Int =
    (widthPx / 1.5f).toInt().coerceIn(120, 900)

fun orderedIntegralRange(
    from: Double,
    to: Double,
    xMin: Double,
    xMax: Double,
): Pair<Double, Double>? {
    if (from.isNaN() || to.isNaN() || !(xMax > xMin)) return null
    val left = minOf(from, to).coerceIn(xMin, xMax)
    val right = maxOf(from, to).coerceIn(xMin, xMax)
    return if (right <= left) null else left to right
}

/** A kept segment whose screen-space height exceeds this fraction of the
 * canvas height is probed at its midpoint before it is drawn (29-10). */
private const val CURVE_JUMP_TRIGGER_FRACTION = 0.10

/** Minimum midpoint deviation (as a fraction of the canvas height) that
 * marks a segment as a jump rather than a steep continuous slope. */
private const val CURVE_JUMP_DEVIATION_FRACTION = 0.0625

/**
 * 29-10 / 17-F2: should the segment between two consecutive kept samples
 * be broken instead of drawn?
 *
 * [midpointPy] is the screen y probed halfway between the samples in x,
 * or null when that midpoint is undefined, non-finite, or outside the
 * keep-window. A small pixel step is always kept. For a huge pixel jump
 * the midpoint decides: on a pole/jump it lies far off the chord (for
 * the reported cases by 0.31-0.56 of the canvas height), while a steep
 * continuous curve passes near the chord. The deviation must also be a
 * substantial fraction of the jump itself, so ordinary curvature of a
 * well-sampled curve (a few pixels) never breaks it.
 *
 * A plain distance threshold (as in ComplexPlaneView) cannot be used
 * here: the reported joins are only 0.31-0.48 of the canvas height over
 * one ~1.5 px sample step, far below max(width, height).
 */
fun shouldBreakCurveSegment(
    previousPy: Double,
    currentPy: Double,
    midpointPy: Double?,
    heightPx: Double,
): Boolean {
    if (!previousPy.isFinite() || !currentPy.isFinite()) return true
    if (!heightPx.isFinite() || heightPx <= 0.0) return false
    val deltaPy = abs(currentPy - previousPy)
    if (deltaPy <= heightPx * CURVE_JUMP_TRIGGER_FRACTION) return false
    val midpoint = midpointPy ?: return true
    if (!midpoint.isFinite()) return true
    val deviation = abs(midpoint - (previousPy + currentPy) / 2.0)
    return deviation > heightPx * CURVE_JUMP_DEVIATION_FRACTION &&
        deviation > deltaPy * 0.25
}

/**
 * Screen y of the sample at [x], or null when the value is undefined,
 * non-finite, huge (|y| >= 1e12, as drawCurve always rejected), or
 * outside the [-H, 2H] keep-window. Shared by drawCurve/drawIntegral so
 * both layers break at exactly the same samples (29-9, 29-10).
 */
private fun DrawScope.samplePy(node: Node, variableName: String, x: Double, view: GraphView): Float? {
    val y = Evaluator.eval(node, mapOf(variableName.lowercase() to x)).valueOrNull()
    if (y == null || !y.isFinite() || abs(y) >= 1e12) return null
    val py = yToPx(y, view).toFloat()
    return if (py < -size.height || py > size.height * 2) null else py
}

private fun DrawScope.xToPx(x: Double, view: GraphView): Float =
    ((x - view.xMin) / (view.xMax - view.xMin) * size.width).toFloat()

private fun DrawScope.yToPx(y: Double, view: GraphView): Float =
    ((view.yMax - y) / (view.yMax - view.yMin) * size.height).toFloat()

/** A grid step of 1, 2 or 5 times a power of ten, so labels stay readable. */
private fun niceStep(raw: Double): Double {
    val step = 10.0.pow(floor(log10(abs(raw).coerceAtLeast(1e-12))))
    val normalised = raw / step
    val factor = when {
        normalised <= 1.0 -> 1.0
        normalised <= 2.0 -> 2.0
        normalised <= 5.0 -> 5.0
        else -> 10.0
    }
    return factor * step
}

/** Convenience so callers can size the graph without repeating dp units. */
val GraphHeight = 240.dp
