package com.calcsuite.ui.tools.geometry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.calcsuite.engine.geometry.BodyKind
import com.calcsuite.engine.geometry.TriangularPyramidMode

/**
 * Labelled pseudo-3D sketch of the selected body. Dimension labels mirror the
 * raw field text so the drawing follows along as the user types.
 */
@Composable
internal fun BodyDiagram(
    kind: BodyKind,
    pyramidMode: TriangularPyramidMode,
    values: Map<String, String>,
    unit: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val palette = DiagramPalette(
        fill = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
        outline = MaterialTheme.colorScheme.primary,
        accent = MaterialTheme.colorScheme.tertiary,
        text = MaterialTheme.colorScheme.onSurface,
        guide = MaterialTheme.colorScheme.outline,
    )
    Canvas(modifier.fillMaxWidth().height(204.dp)) {
        val ctx = DiagramCtx(palette, measurer, unit, values)
        when (kind) {
            BodyKind.CUBE -> drawBox(ctx, labelA = "a", idA = "a")
            BodyKind.RECTANGULAR_PRISM ->
                drawBox(ctx, labelA = "a", idA = "a", labelB = "b", idB = "b", labelC = "c", idC = "c")
            BodyKind.SPHERE -> drawSphere(ctx)
            BodyKind.HEMISPHERE -> drawHemisphere(ctx)
            BodyKind.CYLINDER -> drawCylinder(ctx)
            BodyKind.CONE -> drawCone(ctx)
            BodyKind.SQUARE_PYRAMID -> drawSquarePyramid(ctx)
            BodyKind.TRIANGULAR_PRISM -> drawTriangularPrism(ctx)
            BodyKind.TRIANGULAR_PYRAMID -> drawTriangularPyramid(ctx, pyramidMode)
        }
    }
}

private fun DrawScope.boxPath(points: List<Offset>): Path = Path().apply {
    points.forEachIndexed { index, point ->
        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
    close()
}

private fun DrawScope.face(ctx: DiagramCtx, points: List<Offset>) {
    val path = boxPath(points)
    drawPath(path, color = ctx.palette.fill)
    drawPath(path, color = ctx.palette.outline, style = Stroke(width = dpScaled(1.8f)))
}

// ---------------------------------------------------------------------------
// 29-6: entered proportions drive the drawing. World points are fitted into
// the frame at one uniform scale (the fitWorldPoints pattern from
// ShapeDiagram), so no entered ratio is clamped; the only constants are the
// fixed pseudo-3D foreshortening factors for depth edges, disclosed in the
// batch-G report (depth edges are proportional to the entered depth).
// ---------------------------------------------------------------------------

/** Uniform-fit size for a world width/height pair inside the available box. */
internal fun fittedBodySize(
    worldWidth: Double,
    worldHeight: Double,
    availWidth: Float,
    availHeight: Float,
): Pair<Float, Float> {
    val w = if (worldWidth.isFinite() && worldWidth > 0.0) worldWidth else 1.0
    val h = if (worldHeight.isFinite() && worldHeight > 0.0) worldHeight else 1.0
    val scale = minOf(availWidth.toDouble() / w, availHeight.toDouble() / h)
    return (w * scale).toFloat() to (h * scale).toFloat()
}

/** Front-face size and the (dx, dy) depth offset of a box, all in pixels. */
internal data class BodyBoxLayout(
    val frontWidth: Float,
    val frontHeight: Float,
    val depthX: Float,
    val depthY: Float,
)

/**
 * Depth edges run at 45 degrees with length 0.55 x the entered depth at the
 * front-face scale, so the depth edge grows in proportion to c (and a cube's
 * depth edge is proportional to its edge). The whole box (front + depth) is
 * fitted into the available box, so nothing is clamped.
 */
internal fun bodyBoxLayout(
    a: Double,
    b: Double,
    c: Double,
    availWidth: Float,
    availHeight: Float,
): BodyBoxLayout {
    val comp = 0.55 / kotlin.math.sqrt(2.0) // per-axis component per unit depth
    val totalW = (a + c * comp).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
    val totalH = (b + c * comp).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
    val scale = minOf(availWidth.toDouble() / totalW, availHeight.toDouble() / totalH)
    return BodyBoxLayout(
        frontWidth = (a * scale).toFloat(),
        frontHeight = (b * scale).toFloat(),
        depthX = (c * comp * scale).toFloat(),
        depthY = (c * comp * scale).toFloat(),
    )
}

/**
 * Square pyramid in screen-world units (y up): front base edge [0, a], back
 * edge shifted by the fixed oblique-projection vector (0.26 a, 0.34 a), apex
 * over the base centre at the entered height h above it.
 */
internal fun squarePyramidWorld(a: Double, h: Double): List<Pair<Double, Double>> {
    val skew = 0.26 * a
    val depth = 0.34 * a
    return listOf(
        0.0 to 0.0,
        a to 0.0,
        a + skew to depth,
        skew to depth,
        (a + skew) / 2.0 to depth / 2.0 + h,
    )
}

/**
 * Triangular prism: equilateral front triangle of side a, extruded along the
 * fixed oblique direction (0.38 h, 0.28 h) so the extrusion grows with the
 * entered prism length h. Order: front L/R/top, back L/R/top.
 */
internal fun triangularPrismWorld(a: Double, h: Double): List<Pair<Double, Double>> {
    val topY = a * kotlin.math.sqrt(3.0) / 2.0
    val dx = 0.38 * h
    val dy = 0.28 * h
    val mid = a / 2.0
    return listOf(
        0.0 to 0.0,
        a to 0.0,
        mid to topY,
        dx to dy,
        a + dx to dy,
        mid + dx to topY + dy,
    )
}

/**
 * Triangular pyramid: base triangle FL-FR-BACK with sides a (front), b
 * (FR-BACK) and c (BACK-FL) laid out in the base plane, then projected
 * obliquely (plane depth direction -> screen (0.25, 0.40) per unit). The apex
 * sits over the base centroid at the entered height h (screen-vertical).
 * Order: frontLeft, frontRight, back, apex.
 */
internal fun triangularPyramidWorld(
    a: Double,
    b: Double,
    c: Double,
    h: Double,
): List<Pair<Double, Double>> {
    val x = (a * a + c * c - b * b) / (2.0 * a)
    val rem = c * c - x * x
    val yPlane = if (rem > 0.0) kotlin.math.sqrt(rem) else 0.0
    val backX = x + 0.25 * yPlane
    val backY = 0.40 * yPlane
    val centroidX = (a + backX) / 3.0
    val centroidY = backY / 3.0
    return listOf(
        0.0 to 0.0,
        a to 0.0,
        backX to backY,
        centroidX to centroidY + h,
    )
}

// -------------------------------------------------------------------- box

private fun DrawScope.drawBox(
    ctx: DiagramCtx,
    labelA: String,
    idA: String,
    labelB: String? = null,
    idB: String? = null,
    labelC: String? = null,
    idC: String? = null,
) {
    val f = DiagramFrame.of(size)
    // 29-6: front a x b and depth c all come from the entered values (cube:
    // b = c = a); the layout fits front + depth into the frame at one scale.
    val aW = ctx.number(idA)?.toDouble() ?: 1.4
    val bW = if (idB != null) ctx.number(idB)?.toDouble() ?: (aW / 1.4) else aW
    val cW = if (idC != null) ctx.number(idC)?.toDouble() ?: aW else aW
    val layout = bodyBoxLayout(aW, bW, cW, f.width * 0.90f, f.height * 0.78f)
    val totalW = layout.frontWidth + layout.depthX
    val totalH = layout.frontHeight + layout.depthY
    val left = f.cx - totalW / 2f
    val top = f.cy - totalH / 2f + layout.depthY
    val front = Rect(left, top, left + layout.frontWidth, top + layout.frontHeight)
    val back = front.translate(Offset(layout.depthX, -layout.depthY))
    face(
        ctx,
        listOf(
            Offset(front.left, front.top),
            Offset(front.right, front.top),
            Offset(back.right, back.top),
            Offset(back.left, back.top),
        ),
    )
    face(
        ctx,
        listOf(
            Offset(front.right, front.top),
            Offset(back.right, back.top),
            Offset(back.right, back.bottom),
            Offset(front.right, front.bottom),
        ),
    )
    face(
        ctx,
        listOf(
            Offset(front.left, front.top),
            Offset(front.right, front.top),
            Offset(front.right, front.bottom),
            Offset(front.left, front.bottom),
        ),
    )
    dimension(ctx, Offset(front.left, front.bottom), Offset(front.right, front.bottom), ctx.text(labelA, idA), LabelSide.BELOW)
    if (labelB != null && idB != null) {
        dimension(
            ctx,
            Offset(front.left, front.top),
            Offset(front.left, front.bottom),
            ctx.text(labelB, idB),
            LabelSide.LEFT,
        )
    }
    if (labelC != null && idC != null) {
        dimension(
            ctx,
            Offset(front.right, front.top),
            Offset(back.right, back.top),
            ctx.text(labelC, idC),
            LabelSide.ABOVE,
            ctx.palette.accent,
            ctx.palette.accent,
        )
    }
}

// ----------------------------------------------------------------- sphere

private fun DrawScope.drawSphere(ctx: DiagramCtx) {
    val f = DiagramFrame.of(size)
    val radius = minOf(f.width, f.height) * 0.40f
    val center = Offset(f.cx, f.cy)
    drawCircle(ctx.palette.fill, radius, center)
    drawCircle(ctx.palette.outline, radius, center, style = Stroke(width = dpScaled(2f)))
    val ry = radius * 0.28f
    drawOval(
        color = ctx.palette.guide,
        topLeft = Offset(center.x - radius, center.y - ry),
        size = Size(radius * 2f, ry * 2f),
        style = Stroke(width = dpScaled(1.3f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f))),
    )
    dimension(
        ctx, center, Offset(center.x + radius, center.y), ctx.text("r", "radius"), LabelSide.BELOW,
        ctx.palette.accent, ctx.palette.accent,
    )
}

// ------------------------------------------------------------- hemisphere

private fun DrawScope.drawHemisphere(ctx: DiagramCtx) {
    val f = DiagramFrame.of(size)
    val radius = minOf(f.width * 0.42f, f.height * 0.74f)
    val baseY = f.bottom - 28f
    val center = Offset(f.cx, baseY)
    val dome = Path().apply {
        moveTo(center.x - radius, baseY)
        arcTo(
            rect = Rect(center.x - radius, baseY - radius, center.x + radius, baseY + radius),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        close()
    }
    drawPath(dome, color = ctx.palette.fill)
    drawPath(dome, color = ctx.palette.outline, style = Stroke(width = dpScaled(2f)))
    val ry = radius * 0.20f
    drawOval(
        color = ctx.palette.guide,
        topLeft = Offset(center.x - radius, baseY - ry),
        size = Size(radius * 2f, ry * 2f),
        style = Stroke(width = dpScaled(1.4f)),
    )
    dimension(
        ctx, center, Offset(center.x + radius, baseY), ctx.text("r", "radius"), LabelSide.BELOW,
        ctx.palette.accent, ctx.palette.accent,
    )
}

// --------------------------------------------------------------- cylinder

private fun DrawScope.drawCylinder(ctx: DiagramCtx) {
    val f = DiagramFrame.of(size)
    // 29-6: drawn diameter:height is the entered 2r:h (fitted, not clamped);
    // the ellipse allowance sits outside the body height. Missing values
    // fall back to a representative 2 x 1.4 drum.
    val r = ctx.number("radius")?.toDouble()
    val h = ctx.number("height")?.toDouble()
    val fitted = if (r != null && h != null) {
        fittedBodySize(2.0 * r, h, f.width * 0.72f, f.height * 0.66f)
    } else {
        fittedBodySize(2.0, 1.4, f.width * 0.72f, f.height * 0.66f)
    }
    val radius = fitted.first / 2f
    val ry = minOf(radius * 0.28f, f.height * 0.14f)
    val totalH = fitted.second + 2f * ry
    val topY = f.cy - totalH / 2f + ry
    val bottomY = topY + fitted.second
    val centerX = f.cx + f.width * 0.05f
    drawRect(
        color = ctx.palette.fill,
        topLeft = Offset(centerX - radius, topY),
        size = Size(radius * 2f, bottomY - topY),
    )
    drawLine(ctx.palette.outline, Offset(centerX - radius, topY), Offset(centerX - radius, bottomY), strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, Offset(centerX + radius, topY), Offset(centerX + radius, bottomY), strokeWidth = dpScaled(2f))
    drawOval(
        color = ctx.palette.fill,
        topLeft = Offset(centerX - radius, bottomY - ry),
        size = Size(radius * 2f, ry * 2f),
    )
    drawArc(
        color = ctx.palette.outline,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(centerX - radius, bottomY - ry),
        size = Size(radius * 2f, ry * 2f),
        style = Stroke(width = dpScaled(2f)),
    )
    drawArc(
        color = ctx.palette.guide,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(centerX - radius, bottomY - ry),
        size = Size(radius * 2f, ry * 2f),
        style = Stroke(width = dpScaled(1.3f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f))),
    )
    drawOval(
        color = ctx.palette.fill,
        topLeft = Offset(centerX - radius, topY - ry),
        size = Size(radius * 2f, ry * 2f),
    )
    drawOval(
        color = ctx.palette.outline,
        topLeft = Offset(centerX - radius, topY - ry),
        size = Size(radius * 2f, ry * 2f),
        style = Stroke(width = dpScaled(2f)),
    )
    dimension(
        ctx,
        Offset(centerX, topY),
        Offset(centerX + radius, topY),
        ctx.text("r", "radius"),
        LabelSide.ABOVE,
        ctx.palette.accent,
        ctx.palette.accent,
    )
    val leftRail = centerX - radius - dpScaled(18f)
    guideLine(Offset(centerX - radius, topY), Offset(leftRail, topY), ctx.palette.guide, floatArrayOf(5f, 5f))
    guideLine(Offset(centerX - radius, bottomY), Offset(leftRail, bottomY), ctx.palette.guide, floatArrayOf(5f, 5f))
    dimension(ctx, Offset(leftRail, topY), Offset(leftRail, bottomY), ctx.text("h", "height"), LabelSide.LEFT)
}

// ------------------------------------------------------------------- cone

private fun DrawScope.drawCone(ctx: DiagramCtx) {
    val f = DiagramFrame.of(size)
    // 29-6: drawn diameter:height is the entered 2r:h (fitted, not clamped).
    val r = ctx.number("radius")?.toDouble()
    val h = ctx.number("height")?.toDouble()
    val fitted = if (r != null && h != null) {
        fittedBodySize(2.0 * r, h, f.width * 0.84f, f.height * 0.72f)
    } else {
        fittedBodySize(2.0, 1.4, f.width * 0.84f, f.height * 0.72f)
    }
    val radius = fitted.first / 2f
    val ry = minOf(radius * 0.28f, f.height * 0.12f)
    val totalH = fitted.second + ry
    val apex = Offset(f.cx, f.cy - totalH / 2f)
    val baseY = apex.y + fitted.second
    val left = Offset(f.cx - radius, baseY)
    val right = Offset(f.cx + radius, baseY)
    val body = Path().apply {
        moveTo(apex.x, apex.y)
        lineTo(left.x, left.y)
        arcTo(
            rect = Rect(left.x, baseY - ry, right.x, baseY + ry),
            startAngleDegrees = 180f,
            sweepAngleDegrees = -180f,
            forceMoveTo = false,
        )
        close()
    }
    // Hidden back edge of the base: the upper half of the ellipse, dashed.
    drawArc(
        color = ctx.palette.guide,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(left.x, baseY - ry),
        size = Size(radius * 2f, ry * 2f),
        style = Stroke(width = dpScaled(1.4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f))),
    )
    drawPath(body, color = ctx.palette.fill)
    drawPath(body, color = ctx.palette.outline, style = Stroke(width = dpScaled(2f)))
    guideLine(apex, Offset(f.cx, baseY), ctx.palette.guide)
    dimension(
        ctx,
        Offset(f.cx, baseY),
        Offset(f.cx + radius, baseY),
        ctx.text("r", "radius"),
        LabelSide.BELOW,
        ctx.palette.accent,
        ctx.palette.accent,
    )
    label(ctx, ctx.text("h", "height"), Offset(f.cx, (apex.y + baseY) / 2f), LabelSide.RIGHT)
}

// --------------------------------------------------------- square pyramid

private fun DrawScope.drawSquarePyramid(ctx: DiagramCtx) {
    val f = DiagramFrame.of(size)
    // 29-6: base edge a and apex height h from the fields, fitted at one
    // scale; the old frame-constant layout is the missing-value fallback.
    val a = ctx.number("baseEdge")?.toDouble()
    val h = ctx.number("height")?.toDouble()
    val frontLeft: Offset
    val frontRight: Offset
    val backLeft: Offset
    val backRight: Offset
    val center: Offset
    val apex: Offset
    if (a != null && h != null) {
        val pts = fitWorldPoints(
            f, squarePyramidWorld(a, h),
            availWidth = f.width * 0.90f, availHeight = f.height * 0.82f,
        )
        frontLeft = pts[0]; frontRight = pts[1]; backRight = pts[2]; backLeft = pts[3]; apex = pts[4]
        center = Offset((frontLeft.x + backRight.x) / 2f, (frontLeft.y + backRight.y) / 2f)
    } else {
        val baseWidth = f.width * 0.56f
        val depth = baseWidth * 0.34f
        val skew = baseWidth * 0.26f
        val frontY = f.bottom - 30f
        val backY = frontY - depth
        frontLeft = Offset(f.cx - baseWidth / 2f - skew / 2f, frontY)
        frontRight = Offset(frontLeft.x + baseWidth, frontY)
        backLeft = Offset(frontLeft.x + skew, backY)
        backRight = Offset(frontRight.x + skew, backY)
        center = Offset((frontLeft.x + backRight.x) / 2f, (frontY + backY) / 2f)
        apex = Offset(center.x, f.top + 16f)
    }
    face(ctx, listOf(frontLeft, frontRight, backRight, backLeft))
    drawLine(ctx.palette.outline, apex, frontLeft, strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, apex, frontRight, strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, apex, backLeft, strokeWidth = dpScaled(1.4f))
    drawLine(ctx.palette.outline, apex, backRight, strokeWidth = dpScaled(1.4f))
    guideLine(apex, center, ctx.palette.guide)
    rightAngleMark(center, apex, frontRight, ctx.palette.guide)
    label(ctx, ctx.text("h", "height"), Offset(center.x, (apex.y + center.y) / 2f), LabelSide.RIGHT)
    dimension(ctx, frontLeft, frontRight, ctx.text("a", "baseEdge"), LabelSide.BELOW)
}

// ------------------------------------------------------- triangular prism

private fun DrawScope.drawTriangularPrism(ctx: DiagramCtx) {
    val f = DiagramFrame.of(size)
    // 29-6: equilateral triangle of the entered base edge a, extruded by the
    // entered length h along the oblique direction (see triangularPrismWorld).
    val a = ctx.number("baseEdge")?.toDouble()
    val h = ctx.number("height")?.toDouble()
    val left: Offset
    val right: Offset
    val top: Offset
    val backLeft: Offset
    val backRight: Offset
    val backTop: Offset
    if (a != null && h != null) {
        val pts = fitWorldPoints(
            f, triangularPrismWorld(a, h),
            availWidth = f.width * 0.88f, availHeight = f.height * 0.80f,
        )
        left = pts[0]; right = pts[1]; top = pts[2]
        backLeft = pts[3]; backRight = pts[4]; backTop = pts[5]
    } else {
        val edge = f.width * 0.42f
        val triHeight = edge * 0.87f
        val baseY = f.bottom - 24f
        val l = Offset(f.left + 34f, baseY)
        left = l
        right = Offset(l.x + edge, baseY)
        top = Offset((l.x + right.x) / 2f, baseY - triHeight)
        val shift = Offset(f.width * 0.16f, -f.height * 0.22f)
        backLeft = left + shift
        backRight = right + shift
        backTop = top + shift
    }
    face(ctx, listOf(left, right, top))
    drawPath(boxPath(listOf(backLeft, backRight, backTop)), color = ctx.palette.outline, style = Stroke(width = dpScaled(1.4f)))
    drawLine(ctx.palette.outline, left, backLeft, strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, right, backRight, strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, top, backTop, strokeWidth = dpScaled(1.4f))
    dimension(ctx, left, right, ctx.text("a", "baseEdge"), LabelSide.BELOW)
    dimension(ctx, right, backRight, ctx.text("h", "height"), LabelSide.RIGHT, ctx.palette.accent, ctx.palette.accent)
}

// ------------------------------------------------------ triangular pyramid

private fun DrawScope.drawTriangularPyramid(ctx: DiagramCtx, mode: TriangularPyramidMode) {
    val f = DiagramFrame.of(size)
    // 29-6: base sides and apex height from the fields (regular tetrahedron:
    // a = b = c with apex height a*sqrt(2/3)); old layout is the fallback.
    val sideA = ctx.number("a")?.toDouble() ?: ctx.number("sideA")?.toDouble()
    val sideB = ctx.number("sideB")?.toDouble()
    val sideC = ctx.number("sideC")?.toDouble()
    val height = ctx.number("height")?.toDouble()
    val fitted: List<Offset>? = when (mode) {
        TriangularPyramidMode.REGULAR_TETRAHEDRON -> sideA?.let { edge ->
            fitWorldPoints(
                f,
                triangularPyramidWorld(edge, edge, edge, edge * kotlin.math.sqrt(2.0 / 3.0)),
                availWidth = f.width * 0.84f, availHeight = f.height * 0.82f,
            )
        }
        TriangularPyramidMode.GENERAL -> {
            val valid = sideA != null && sideB != null && sideC != null && height != null &&
                sideA + sideB > sideC && sideB + sideC > sideA && sideC + sideA > sideB
            if (valid) {
                fitWorldPoints(
                    f, triangularPyramidWorld(sideA!!, sideB!!, sideC!!, height!!),
                    availWidth = f.width * 0.84f, availHeight = f.height * 0.82f,
                )
            } else {
                null
            }
        }
    }
    val frontLeft: Offset
    val frontRight: Offset
    val back: Offset
    val center: Offset
    val apex: Offset
    if (fitted != null) {
        frontLeft = fitted[0]; frontRight = fitted[1]; back = fitted[2]; apex = fitted[3]
        center = Offset(
            (frontLeft.x + frontRight.x + back.x) / 3f,
            (frontLeft.y + frontRight.y + back.y) / 3f,
        )
    } else {
        val baseWidth = f.width * 0.50f
        val depth = baseWidth * 0.34f
        val skew = baseWidth * 0.22f
        val frontY = f.bottom - 32f
        frontLeft = Offset(f.cx - baseWidth / 2f - skew / 2f, frontY)
        frontRight = Offset(frontLeft.x + baseWidth, frontY)
        back = Offset((frontLeft.x + frontRight.x) / 2f + skew, frontY - depth)
        center = Offset((frontLeft.x + frontRight.x + back.x) / 3f, (frontY + frontY + back.y) / 3f)
        apex = Offset(center.x, f.top + 18f)
    }
    face(ctx, listOf(frontLeft, frontRight, back))
    drawLine(ctx.palette.outline, apex, frontLeft, strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, apex, frontRight, strokeWidth = dpScaled(2f))
    drawLine(ctx.palette.outline, apex, back, strokeWidth = dpScaled(1.4f))
    guideLine(apex, center, ctx.palette.guide)
    when (mode) {
        TriangularPyramidMode.REGULAR_TETRAHEDRON -> {
            dimension(ctx, frontLeft, frontRight, ctx.text("a", "a"), LabelSide.BELOW)
        }
        TriangularPyramidMode.GENERAL -> {
            dimension(ctx, frontLeft, frontRight, ctx.text("a", "sideA"), LabelSide.BELOW)
            dimension(ctx, frontRight, back, ctx.text("b", "sideB"), LabelSide.RIGHT)
            dimension(ctx, back, frontLeft, ctx.text("c", "sideC"), LabelSide.LEFT)
            if (ctx.raw("height") != null) {
                label(ctx, ctx.text("h", "height"), Offset(center.x, (apex.y + center.y) / 2f), LabelSide.RIGHT)
            }
        }
    }
}
