package com.calcsuite.ui.tools.calculus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.calcsuite.R
import com.calcsuite.engine.advanced.ComplexNum
import com.calcsuite.engine.calculus.NodePrinter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * An interactive picture of the complex plane.
 *
 * The real axis runs across and the imaginary axis up, and the points and
 * curves are drawn over them. Dragging pans the plane and pinching makes it
 * larger.
 *
 * The x and y scales are the same, so a circle really is drawn as a circle.
 */
@Composable
fun ComplexPlaneView(
    points: List<Pair<ComplexNum, Color>>,
    curves: List<List<ComplexNum>>,
    view: PlotViewport,
    onViewChange: (PlotViewport) -> Unit,
    modifier: Modifier = Modifier,
) {
    var liveView by remember { mutableStateOf(view) }
    // 17-F20: sync via effect, not a state write during composition.
    LaunchedEffect(view) { liveView = view }

    // 17-F20: describe the live (drawn) view, not the prop.
    val centre = stringResource(
        R.string.tools_calculus_complex_plane_cd_centre,
        liveView.centreX,
        liveView.centreY,
    )
    val span = stringResource(R.string.tools_calculus_complex_plane_cd_span, liveView.span)
    // The count matches what is drawn: non-finite marked points are skipped.
    val drawablePoints = points.count { isFinitePoint(it.first) }
    val marked = pluralStringResource(
        R.plurals.tools_calculus_complex_plane_cd_points,
        drawablePoints,
        drawablePoints,
    )
    val describe = centre + span + marked

    val accent = MaterialTheme.colorScheme.primary
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .clipToBounds()
            .then(Modifier.pointerInput(Unit) {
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
            val centre = Offset(size.width / 2f, size.height / 2f)
            val unitsPerPx = (liveView.span / size.width).toFloat()
            val (yMin, yMax) = liveView.verticalRange(
                size.height.toDouble(),
                size.width.toDouble(),
            )

            fun toPx(z: ComplexNum) = Offset(
                centre.x + ((z.re - liveView.centreX) / unitsPerPx).toFloat(),
                centre.y - ((z.im - liveView.centreY) / unitsPerPx).toFloat(),
            )

            // The grid and the axes. 17-F9: both axes start from the
            // window edge (floor(min/step)), not the centre, so vertical
            // gridlines left of the centre are drawn too.
            val step = niceStep(liveView.span / 4.0)
            val xTicks = complexGridTicks(liveView.xMin, liveView.xMax, step)
            val yTicks = complexGridTicks(yMin, yMax, step)
            for (gx in xTicks) {
                val px = centre.x + ((gx - liveView.centreX) / unitsPerPx).toFloat()
                val onAxis = abs(gx) < step * 1e-9
                drawLine(
                    color = if (onAxis) Color(0xFF9E9E9E) else Color(0x1A808080),
                    start = Offset(px, 0f),
                    end = Offset(px, size.height),
                    strokeWidth = if (onAxis) 1.2f * density else 0.5f * density,
                )
            }
            for (gy in yTicks) {
                val py = centre.y - ((gy - liveView.centreY) / unitsPerPx).toFloat()
                val onAxis = abs(gy) < step * 1e-9
                drawLine(
                    color = if (onAxis) Color(0xFF9E9E9E) else Color(0x1A808080),
                    start = Offset(0f, py),
                    end = Offset(size.width, py),
                    strokeWidth = if (onAxis) 1.2f * density else 0.5f * density,
                )
            }

            // 17-F8 (complex plane): label the grid ticks along the bottom
            // and left edges, clamped inside the canvas, so a panned or
            // zoomed view can still be read quantitatively.
            val tickStyle = TextStyle(color = labelColor, fontSize = 10.sp)
            for (gx in xTicks) {
                val px = centre.x + ((gx - liveView.centreX) / unitsPerPx).toFloat()
                if (px < 0f || px > size.width) continue
                val layout = textMeasurer.measure(AnnotatedString(NodePrinter.format(gx)), tickStyle)
                val maxLeft = (size.width - layout.size.width - 4f).coerceAtLeast(4f)
                val left = (px - layout.size.width / 2f).coerceIn(4f, maxLeft)
                drawText(layout, topLeft = Offset(left, size.height - layout.size.height - 4f))
            }
            for (gy in yTicks) {
                val py = centre.y - ((gy - liveView.centreY) / unitsPerPx).toFloat()
                if (py < 0f || py > size.height) continue
                val layout = textMeasurer.measure(AnnotatedString(NodePrinter.format(gy)), tickStyle)
                val maxTop = (size.height - layout.size.height - 4f).coerceAtLeast(4f)
                val top = (py - layout.size.height / 2f).coerceIn(4f, maxTop)
                drawText(layout, topLeft = Offset(4f, top))
            }

            // The curves. 29-4: callers split the curve into pieces at
            // failed samples (splitComplexPieces), and this view breaks
            // the polyline again wherever a sample is non-finite or the
            // next point jumps further than the larger canvas dimension,
            // so a pole is never bridged by a finite chord that the image
            // curve never travels along.
            // DOCUMENTED RESIDUAL (not fixed): a branch jump with NO failed
            // sample (e.g. Log across its branch cut) is caught only when
            // its pixel jump exceeds the larger canvas dimension; a smaller
            // jump is still joined. Splitting at branch cuts is a redesign
            // beyond this fix pass.
            val jumpLimit = maxOf(size.width, size.height).toDouble()
            for (curve in curves) {
                if (curve.size < 2) continue
                val path = Path()
                var penDown = false
                var prev: Offset? = null
                for (z in curve) {
                    if (!isFinitePoint(z)) {
                        penDown = false
                        prev = null
                        continue
                    }
                    val point = toPx(z)
                    if (!point.x.isFinite() || !point.y.isFinite()) {
                        penDown = false
                        prev = null
                        continue
                    }
                    val previous = prev
                    val jumped = previous != null &&
                        (point - previous).getDistance().toDouble() > jumpLimit
                    if (penDown && !jumped) path.lineTo(point.x, point.y) else path.moveTo(point.x, point.y)
                    penDown = true
                    prev = point
                }
                drawPath(
                    path,
                    accent,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f * density),
                )
            }

            // The points. A marked point at a non-finite coordinate (or one
            // that lands off the canvas at infinity) is skipped, not drawn
            // at a NaN/Infinity offset.
            for ((z, colour) in points) {
                if (!isFinitePoint(z)) continue
                val point = toPx(z)
                if (!point.x.isFinite() || !point.y.isFinite()) continue
                drawCircle(colour, radius = 6f * density, center = point)
                drawCircle(Color(0xFF101410), radius = 2.5f * density, center = point)
            }
        }
    }
}

/** True when both coordinates of [z] are finite and it can be drawn. */
internal fun isFinitePoint(z: ComplexNum): Boolean = z.re.isFinite() && z.im.isFinite()

/**
 * Splits sampled points into drawable pieces (29-4 proper fix).
 *
 * A null sample (evaluation failed) or a non-finite sample ends the current
 * piece, so no chord is ever formed across a dropped sample: callers keep
 * the failures in the sequence instead of filtering them out. Pieces with
 * fewer than two points cannot draw a segment and are dropped.
 */
internal fun splitComplexPieces(samples: List<ComplexNum?>): List<List<ComplexNum>> {
    val pieces = mutableListOf<List<ComplexNum>>()
    var current = mutableListOf<ComplexNum>()
    fun flush() {
        if (current.size > 1) pieces.add(current)
        current = mutableListOf()
    }
    for (sample in samples) {
        if (sample == null || !isFinitePoint(sample)) {
            flush()
        } else {
            current.add(sample)
        }
    }
    flush()
    return pieces
}

/**
 * The grid values in [min, max] at multiples of [step], starting from
 * floor(min/step)*step on each axis (17-F9).
 */
internal fun complexGridTicks(min: Double, max: Double, step: Double): List<Double> {
    if (!min.isFinite() || !max.isFinite() || !step.isFinite() || step <= 0.0) return emptyList()
    val first = floor(min / step)
    val last = floor(max / step)
    if (last - first > 1000.0) return emptyList()
    val ticks = mutableListOf<Double>()
    var index = first
    while (index <= last) {
        ticks.add(index * step)
        index += 1.0
    }
    return ticks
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
