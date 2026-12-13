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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.calcsuite.R
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.Node
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * One solution curve, already sampled.
 *
 * The curve is held as pieces, because a function can be undefined at some
 * points — `1/z` is not defined at zero — and the line must break there
 * rather than be drawn straight through the gap.
 */
data class OdeCurve(
    val pieces: List<List<Pair<Double, Double>>>,
    val color: Color,
    val label: String,
    val dashed: Boolean = false,
) {
    /** The number of points in the curve. */
    val pointCount: Int get() = pieces.sumOf { it.size }
}

/**
 * An interactive picture of a differential equation.
 *
 * The slope field shows the derivative of the right-hand side at sampled
 * points: a short line segment at each one, tilted by the value of `y′`
 * there. The solution curves are drawn over the top, so the two can be
 * compared directly.
 *
 * The x and y scales are the same, so a segment really is at the angle the
 * equation gives. Dragging pans the picture and pinching makes it larger.
 */
@Composable
fun OdeGraph(
    rhs: Node?,
    xName: String,
    yName: String,
    curves: List<OdeCurve>,
    view: PlotViewport,
    onViewChange: (PlotViewport) -> Unit,
    modifier: Modifier = Modifier,
    showField: Boolean = true,
    fieldColor: Color = Color(0xFF6FD3A8),
) {
    var liveView by remember { mutableStateOf(view) }
    // 17-F20: sync via effect, not a state write during composition.
    LaunchedEffect(view) { liveView = view }

    val prefix = stringResource(R.string.tools_calculus_ode_graph_cd_prefix)
    val rhsPart = rhs?.let {
        stringResource(
            R.string.tools_calculus_ode_graph_cd_rhs,
            com.calcsuite.engine.calculus.NodePrinter.print(it),
        )
    } ?: ""
    val curvesPart = if (curves.isNotEmpty()) {
        pluralStringResource(
            R.plurals.tools_calculus_ode_graph_cd_curves,
            curves.size,
            curves.size,
        ) + curves.joinToString("") { ", " + it.label }
    } else {
        ""
    }
    val hint = stringResource(R.string.tools_calculus_ode_graph_cd_hint)
    val describe = prefix + rhsPart + curvesPart + hint

    Box(
        modifier
            .clipToBounds()
            .then(Modifier.pointerInput(rhs) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    liveView = PlotViewportMath.transform(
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
            drawOdeGrid(liveView)
            if (showField && rhs != null) {
                drawSlopeField(rhs, xName, yName, liveView, fieldColor)
            }
            for (curve in curves) {
                drawOdeCurve(curve, liveView)
            }
        }
    }
}

/** Draws the grid lines and the axes. */
private fun DrawScope.drawOdeGrid(view: PlotViewport) {
    val step = niceStep(view.span / 4.0)
    val unitsPerPx = view.span / size.width
    val (yMin, yMax) = view.verticalRange(size.height.toDouble(), size.width.toDouble())

    var gx = floor(view.xMin / step) * step
    while (gx <= view.xMax) {
        val px = ((gx - view.centreX) / unitsPerPx + size.width / 2).toFloat()
        val onAxis = abs(gx) < step * 1e-9
        drawLine(
            color = if (onAxis) Color(0xFF9E9E9E) else Color(0x1A808080),
            start = Offset(px, 0f),
            end = Offset(px, size.height),
            strokeWidth = if (onAxis) 1.2f * density else 0.5f * density,
        )
        gx += step
    }
    var gy = floor(yMin / step) * step
    while (gy <= yMax) {
        val py = (size.height / 2 - (gy - view.centreY) / unitsPerPx).toFloat()
        val onAxis = abs(gy) < step * 1e-9
        drawLine(
            color = if (onAxis) Color(0xFF9E9E9E) else Color(0x1A808080),
            start = Offset(0f, py),
            end = Offset(size.width, py),
            strokeWidth = if (onAxis) 1.2f * density else 0.5f * density,
        )
        gy += step
    }
}

/**
 * The direction of the segment that stands for a slope.
 *
 * The slope is measured upwards, while the screen's y axis points down, so
 * the direction is `(1, −slope)`, normalised. A slope of zero gives a
 * horizontal segment and a large slope gives a vertical one.
 */
fun slopeDirection(slope: Double): Pair<Double, Double> {
    if (!slope.isFinite()) return 1.0 to 0.0
    // 29-22 (Low companion): scale down first so slope * slope cannot
    // overflow to infinity for |slope| >~ 1.3e154, which used to return
    // the zero vector (an invisible, zero-length segment) exactly where
    // the field is most vertical. (1, slope) scaled by 1/scale is
    // parallel to (1, slope), so the direction is unchanged.
    val scale = maxOf(1.0, abs(slope))
    val ux = 1.0 / scale
    val uy = slope / scale
    val length = sqrt(ux * ux + uy * uy)
    return ux / length to (-uy / length)
}

/**
 * Draws the slope field.
 *
 * At each sampled point the right-hand side is evaluated and a short segment
 * is drawn with that slope. The direction is `(1, −slope)` in screen
 * coordinates, because the screen's y axis points down while the slope is
 * measured upwards, and the x and y scales are the same, so the angle of the
 * segment is the angle of the slope.
 */
private fun DrawScope.drawSlopeField(
    rhs: Node,
    xName: String,
    yName: String,
    view: PlotViewport,
    color: Color,
) {
    val columns = 16
    val rows = 16
    // The segments are short, so that they read as separate marks rather
    // than joining up into a line.
    val halfLength = 5f * density
    val unitsPerPx = view.span / size.width
    val (yMin, yMax) = view.verticalRange(size.height.toDouble(), size.width.toDouble())

    for (i in 0..columns) {
        val x = view.xMin + view.span * i / columns
        for (j in 0..rows) {
            val y = yMin + (yMax - yMin) * j / rows
            val slope = Evaluator.eval(rhs, mapOf(xName to x, yName to y)).valueOrNull() ?: continue
            if (!slope.isFinite()) continue
            val (ux, uy) = slopeDirection(slope)
            val cx = size.width / 2 + ((x - view.centreX) / unitsPerPx).toFloat()
            val cy = size.height / 2 - ((y - view.centreY) / unitsPerPx).toFloat()
            drawLine(
                color = color,
                start = Offset(
                    (cx - ux * halfLength).toFloat(),
                    (cy - uy * halfLength).toFloat(),
                ),
                end = Offset(
                    (cx + ux * halfLength).toFloat(),
                    (cy + uy * halfLength).toFloat(),
                ),
                strokeWidth = 1.1f * density,
            )
        }
    }
}

/**
 * 29-12: true when two consecutive screen points are further apart than
 * [limitPx] (the pixel-jump guard ComplexPlaneView uses), or when either
 * point is non-finite. Such a pair straddles a blow-up: the segment
 * between them passes through points that are not on the solution.
 */
fun isPixelJump(
    previousPx: Double,
    previousPy: Double,
    px: Double,
    py: Double,
    limitPx: Double,
): Boolean {
    if (!previousPx.isFinite() || !previousPy.isFinite() || !px.isFinite() || !py.isFinite()) {
        return true
    }
    return hypot(px - previousPx, py - previousPy) > limitPx
}

/**
 * 29-11: the dash effect for a curve, or null for a solid stroke.
 * Mirrors the dashed derivative in CalculusGraph.drawCurve.
 */
fun odeCurveDashPathEffect(dashed: Boolean, density: Float): PathEffect? =
    if (dashed) {
        PathEffect.dashPathEffect(floatArrayOf(8f * density, 6f * density))
    } else {
        null
    }

/** Draws one solution curve, piece by piece. */
private fun DrawScope.drawOdeCurve(curve: OdeCurve, view: PlotViewport) {
    if (curve.pointCount < 2) return
    val unitsPerPx = view.span / size.width
    // 29-12: break the line wherever consecutive points jump further
    // than the larger canvas dimension (a blow-up between samples),
    // instead of drawing a finite chord through the singularity.
    // Callers filter/drop non-finite points, so without this guard the
    // neighbours across a blow-up would be joined here.
    val jumpLimit = maxOf(size.width, size.height).toDouble()
    for (piece in curve.pieces) {
        if (piece.size < 2) continue
        val path = Path()
        var penDown = false
        var previousPx = 0.0
        var previousPy = 0.0
        for ((x, y) in piece) {
            if (!x.isFinite() || !y.isFinite()) {
                penDown = false
                continue
            }
            val px = size.width / 2 + (x - view.centreX) / unitsPerPx
            val py = size.height / 2 - (y - view.centreY) / unitsPerPx
            if (!px.isFinite() || !py.isFinite()) {
                penDown = false
                continue
            }
            if (penDown && !isPixelJump(previousPx, previousPy, px, py, jumpLimit)) {
                path.lineTo(px.toFloat(), py.toFloat())
            } else {
                path.moveTo(px.toFloat(), py.toFloat())
            }
            penDown = true
            previousPx = px
            previousPy = py
        }
        drawPath(
            path,
            curve.color,
            // 29-11: honour OdeCurve.dashed (the numerical solution).
            style = Stroke(
                width = 2.4f * density,
                pathEffect = odeCurveDashPathEffect(curve.dashed, density),
            ),
        )
    }
}

/** A grid step of 1, 2 or 5 times a power of ten. */
private fun niceStep(raw: Double): Double {
    if (raw <= 0.0) return 1.0
    val step = 10.0.pow(floor(log10(raw)))
    val normalised = raw / step
    val factor = when {
        normalised <= 1.0 -> 1.0
        normalised <= 2.0 -> 2.0
        normalised <= 5.0 -> 5.0
        else -> 10.0
    }
    return factor * step
}
