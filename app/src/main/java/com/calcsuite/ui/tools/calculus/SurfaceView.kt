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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.calcsuite.R
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * An interactive plot of a surface `z = f(x, y)`.
 *
 * The surface is drawn as a mesh of quadrilaterals, shaded by height, and the
 * quads are painted back to front so that the near ones cover the far ones.
 * Dragging turns the surface, pinching makes it larger, and the reset button
 * puts it back where it started.
 */
@Composable
fun SurfaceView(
    function: Node?,
    xName: String,
    yName: String,
    view: SurfaceView,
    onViewChange: (SurfaceView) -> Unit,
    modifier: Modifier = Modifier,
    /** The number of cells across the surface. */
    resolution: Int = 40,
    /** The window of the function that is drawn. */
    xMin: Double = -1.0,
    xMax: Double = 1.0,
    yMin: Double = -1.0,
    yMax: Double = 1.0,
) {
    var liveView by remember { mutableStateOf(view) }
    // 17-F20: sync via effect, not a state write during composition.
    LaunchedEffect(view) { liveView = view }

    val functionText = function?.let { com.calcsuite.engine.calculus.NodePrinter.print(it) }
        ?: stringResource(R.string.tools_calculus_nothing)
    val describe = stringResource(R.string.tools_calculus_surface_cd_prefix, functionText)
    // Canvas z-range label template (%1$s / %2$s are the formatted bounds);
    // resolved here because drawSurface runs in a DrawScope, not composition.
    val zLabelTemplate = stringResource(R.string.tools_calculus_surface_z_label)

    val textMeasurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier
            .clipToBounds()
            .then(Modifier.pointerInput(function) {
                detectTransformGestures { _, pan, zoom, _ ->
                    liveView = PlotViewportMath.transformSurface(
                        liveView,
                        panX = pan.x.toDouble(),
                        panY = pan.y.toDouble(),
                        zoom = zoom.toDouble(),
                    )
                    onViewChange(liveView)
                }
            })
            .semantics { contentDescription = describe },
    ) {
        val accent = MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxSize()) {
            drawSurface(function, xName, yName, liveView, resolution, accent, xMin, xMax, yMin, yMax, textMeasurer, labelColor, zLabelTemplate)
        }
    }
}

/** One quadrilateral of the mesh, with the corner depths used to sort the
 * painting and the shade (from its mean height, 29-17) used to colour it. */
private class Quad(
    val a: Offset,
    val b: Offset,
    val c: Offset,
    val d: Offset,
    val depthA: Float,
    val depthB: Float,
    val depthC: Float,
    val depthD: Float,
    val heightShade: Float,
)

/** One triangle of a split quad (29-27), painted in the quad's shade. */
private class Triangle(
    val a: Offset,
    val b: Offset,
    val c: Offset,
    val depth: Float,
    val heightShade: Float,
)

/**
 * 29-27 (Low): the two triangle depths of a quad split along its a-c
 * diagonal. Painting the triangles separately (instead of one mean-depth
 * quad) halves the painter's-algorithm error where two quads' projections
 * overlap with interleaved depth ranges, e.g. steep heightfields at low
 * tilt; a per-pixel depth buffer is out of scope for Canvas. Pure so the
 * split can be unit-tested.
 */
internal fun surfaceTriangleDepths(
    depthA: Float,
    depthB: Float,
    depthC: Float,
    depthD: Float,
): Pair<Float, Float> =
    (depthA + depthB + depthC) / 3f to (depthA + depthC + depthD) / 3f

/**
 * Draws the surface as a mesh of shaded quadrilaterals.
 */
private fun DrawScope.drawSurface(
    function: Node?,
    xName: String,
    yName: String,
    view: SurfaceView,
    resolution: Int,
    accent: Color,
    xMin: Double,
    xMax: Double,
    yMin: Double,
    yMax: Double,
    textMeasurer: TextMeasurer,
    labelColor: Color,
    zLabelTemplate: String,
) {
    if (function == null) return
    val n = resolution.coerceIn(8, 80)

    // The values on the grid, and the range of the heights.
    val values = Array(n + 1) { DoubleArray(n + 1) }
    var lowest = Double.POSITIVE_INFINITY
    var highest = Double.NEGATIVE_INFINITY
    val stepX = (xMax - xMin) / n
    val stepY = (yMax - yMin) / n
    for (i in 0..n) {
        for (j in 0..n) {
            val x = xMin + stepX * i
            val y = yMin + stepY * j
            val z = Evaluator.eval(
                function,
                mapOf(xName to x, yName to y),
            ).valueOrNull()
            // 29-2: an unusable sample (undefined, non-finite, or huge) is
            // stored as NaN and its quads are skipped below, instead of a
            // fabricated z = 0 sheet across the hole.
            val usable = z != null && z.isFinite() && abs(z) < 1e12
            values[i][j] = if (usable) z!! else Double.NaN
            if (usable) {
                if (z!! < lowest) lowest = z
                if (z!! > highest) highest = z
            }
        }
    }
    if (!lowest.isFinite() || !highest.isFinite()) return
    val span = (highest - lowest).takeIf { it > 1e-9 } ?: 1.0

    val quads = mutableListOf<Quad>()
    // 17-F12 / 29-23: centre on each canvas axis (not minDimension for
    // both), keeping the scale from the smaller dimension so the surface
    // still fits a wide, short canvas.
    val centreX = size.width / 2f
    val centreY = size.height / 2f
    val scale = size.minDimension / 2f * 0.55f * view.zoom

    fun project(x: Double, y: Double, z: Double): Triple<Float, Float, Float> {
        // The world axes: x and y across, z up. The domain is centred on
        // its own midpoint with one shared scale (see SurfaceProjection).
        val (px, py) = SurfaceProjection.domainCoordinates(x, y, xMin, xMax, yMin, yMax)
        val w = (z - (lowest + highest) / 2) / span
        val (u, height, depth) = SurfaceProjection.project(
            px,
            py,
            w,
            view.rotation,
            view.tilt,
        )
        return Triple(
            (centreX + (u * scale).toFloat()),
            (centreY - (height * scale).toFloat()),
            depth.toFloat(),
        )
    }

    for (i in 0 until n) {
        for (j in 0 until n) {
            val x0 = xMin + stepX * i
            val x1 = x0 + stepX
            val y0 = yMin + stepY * j
            val y1 = y0 + stepY
            // 29-2: skip every quad touching an unusable sample.
            if (!values[i][j].isFinite() || !values[i + 1][j].isFinite() ||
                !values[i + 1][j + 1].isFinite() || !values[i][j + 1].isFinite()
            ) {
                continue
            }
            val a = project(x0, y0, values[i][j])
            val b = project(x1, y0, values[i + 1][j])
            val c = project(x1, y1, values[i + 1][j + 1])
            val d = project(x0, y1, values[i][j + 1])
            // 29-17: colour by the quad's mean height, not its depth.
            val meanZ = (values[i][j] + values[i + 1][j] + values[i + 1][j + 1] + values[i][j + 1]) / 4.0
            val meanShade = SurfaceProjection.heightShade((meanZ - (lowest + highest) / 2) / span)
            quads.add(
                Quad(
                    Offset(a.first, a.second),
                    Offset(b.first, b.second),
                    Offset(c.first, c.second),
                    Offset(d.first, d.second),
                    a.third,
                    b.third,
                    c.third,
                    d.third,
                    meanShade,
                ),
            )
        }
    }

    // Paint the far pieces first, so the near ones cover them. Depth orders
    // the painting only; the colour itself follows height (29-17), as the
    // on-screen note promises. 29-27: each quad is painted as its two
    // triangles, sorted by their own mean depths, both in the quad's shade.
    val triangles = quads.flatMap { quad ->
        val (depthAbc, depthAcd) = surfaceTriangleDepths(
            quad.depthA, quad.depthB, quad.depthC, quad.depthD,
        )
        listOf(
            Triangle(quad.a, quad.b, quad.c, depthAbc, quad.heightShade),
            Triangle(quad.a, quad.c, quad.d, depthAcd, quad.heightShade),
        )
    }
    for (triangle in triangles.sortedByDescending { it.depth }) {
        val shade = triangle.heightShade
        val path = Path().apply {
            moveTo(triangle.a.x, triangle.a.y)
            lineTo(triangle.b.x, triangle.b.y)
            lineTo(triangle.c.x, triangle.c.y)
            close()
        }
        // The shading runs from a dark shade of the accent to a light one.
        drawPath(
            path,
            Color(
                (accent.red * (0.35f + 0.75f * shade)).coerceIn(0f, 1f),
                (accent.green * (0.35f + 0.75f * shade)).coerceIn(0f, 1f),
                (accent.blue * (0.35f + 0.75f * shade)).coerceIn(0f, 1f),
                1f,
            ),
        )
    }

    // 29-3: height is auto-scaled to the observed range, so state the range
    // on the canvas; without it f and 100f are indistinguishable pictures.
    // Batch I: the wording comes from tools_calculus_surface_z_label,
    // resolved in the composable and passed in here as a template.
    val zLabel = zLabelTemplate
        .replace("%1\$s", NodePrinter.format(lowest))
        .replace("%2\$s", NodePrinter.format(highest))
    val zLayout = textMeasurer.measure(AnnotatedString(zLabel), TextStyle(color = labelColor, fontSize = 12.sp))
    drawText(zLayout, topLeft = Offset(12f, 12f))
}
