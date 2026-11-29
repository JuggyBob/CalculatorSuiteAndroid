package com.calcsuite.ui.tools.electrical

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.calcsuite.engine.electrical.ComponentKind
import kotlin.math.hypot

/** A unit direction in screen coordinates. Diagonal axes are intentionally retained. */
data class SymbolAxis(val dx: Float, val dy: Float) {
    init {
        require(dx.isFinite() && dy.isFinite())
    }

    val acrossX: Float get() = -dy
    val acrossY: Float get() = dx

    companion object {
        val HORIZONTAL = SymbolAxis(1f, 0f)
        val VERTICAL_DOWN = SymbolAxis(0f, 1f)

        fun from(first: Offset, second: Offset): SymbolAxis {
            val dx = second.x - first.x
            val dy = second.y - first.y
            val length = hypot(dx, dy)
            return if (length < 0.0001f) HORIZONTAL else SymbolAxis(dx / length, dy / length)
        }
    }
}

/**
 * The one symbol implementation used by the canvas, shelf, previews and info
 * examples. Geometry is expressed in an axis-aligned local frame and then
 * transformed by [axis], so a 45 degree component is not snapped back to an
 * orthogonal drawing.
 */
fun DrawScope.drawSymbol(
    kind: ComponentKind,
    centre: Offset,
    length: Float,
    width: Float,
    axis: SymbolAxis,
    colour: Color,
    stroke: Float,
    closed: Boolean = true,
) {
    val dx = axis.dx
    val dy = axis.dy
    val ax = axis.acrossX
    val ay = axis.acrossY
    val half = length / 2f
    val halfWidth = width / 2f

    fun point(along: Float, across: Float = 0f): Offset = Offset(
        centre.x + dx * along + ax * across,
        centre.y + dy * along + ay * across,
    )

    fun line(start: Offset, end: Offset, lineStroke: Float = stroke) {
        drawLine(colour, start, end, lineStroke, StrokeCap.Round)
    }

    when (kind) {
        ComponentKind.RESISTOR -> {
            val path = Path().apply {
                val topRight = point(half, halfWidth)
                val topLeft = point(-half, halfWidth)
                val bottomLeft = point(-half, -halfWidth)
                val bottomRight = point(half, -halfWidth)
                moveTo(topRight.x, topRight.y)
                lineTo(topLeft.x, topLeft.y)
                lineTo(bottomLeft.x, bottomLeft.y)
                lineTo(bottomRight.x, bottomRight.y)
                close()
            }
            drawPath(path, colour, style = Stroke(width = stroke))
        }

        ComponentKind.VOLTAGE_SOURCE -> {
            val radius = halfWidth
            drawCircle(colour, radius = radius, center = centre, style = Stroke(width = stroke))
            val arm = radius * 0.34f
            val plus = point(radius * 0.45f)
            line(point(radius * 0.45f, -arm), point(radius * 0.45f, arm))
            line(point(radius * 0.45f - arm), point(radius * 0.45f + arm))
            line(point(-radius * 0.45f, -arm), point(-radius * 0.45f, arm))
        }

        ComponentKind.CURRENT_SOURCE -> {
            val radius = halfWidth
            drawCircle(colour, radius = radius, center = centre, style = Stroke(width = stroke))
            val head = radius * 0.34f
            val tip = point(radius * 0.55f)
            val tail = point(-radius * 0.55f)
            line(tail, tip)
            line(tip, point(radius * 0.55f - head, head * 0.7f))
            line(tip, point(radius * 0.55f - head, -head * 0.7f))
        }

        ComponentKind.SWITCH -> {
            val first = point(-half)
            val second = point(half)
            drawCircle(colour, radius = stroke * 1.6f, center = first, style = Stroke(width = stroke))
            drawCircle(colour, radius = stroke * 1.6f, center = second, style = Stroke(width = stroke))
            if (closed) {
                line(first, second)
            } else {
                line(first, point(half, half * 0.5f))
            }
        }

        ComponentKind.CAPACITOR -> {
            val gap = length * 0.12f
            val plate = halfWidth * 0.86f
            line(point(-gap, -plate), point(-gap, plate))
            line(point(gap, -plate), point(gap, plate))
        }

        ComponentKind.INDUCTOR -> {
            // Four smooth semicircular loops between the lead points.
            val loops = 4
            val loopLength = length / loops
            val radius = loopLength / 2f
            val path = Path()
            path.moveTo(point(-half).x, point(-half).y)
            for (index in 0 until loops) {
                val startAlong = -half + index * loopLength
                val endAlong = startAlong + loopLength
                val middleAlong = (startAlong + endAlong) / 2f
                val end = point(endAlong)
                val control = point(middleAlong, -radius * 1.6f)
                path.cubicTo(control.x, control.y, control.x, control.y, end.x, end.y)
            }
            drawPath(path, colour, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }

        ComponentKind.AMMETER,
        ComponentKind.VOLTMETER,
        -> {
            val radius = halfWidth
            drawCircle(colour, radius = radius, center = centre, style = Stroke(width = stroke))
            val arm = radius * 0.5f
            if (kind == ComponentKind.AMMETER) {
                line(point(-arm * 0.55f, -arm), point(-arm * 0.55f, arm))
                line(point(arm * 0.55f, -arm), point(arm * 0.55f, arm))
                line(point(-arm * 0.55f, 0f), point(arm * 0.55f, 0f))
            } else {
                line(point(-arm, arm), point(0f, -arm))
                line(point(0f, -arm), point(arm, arm))
            }
        }

        ComponentKind.LAMP -> {
            val radius = halfWidth
            drawCircle(colour, radius = radius, center = centre, style = Stroke(width = stroke))
            val arm = radius * 0.62f
            line(point(-arm, -arm), point(arm, arm))
            line(point(-arm, arm), point(arm, -arm))
        }

        ComponentKind.GROUND -> {
            val top = halfWidth
            line(point(0f), point(0f, top * 0.4f))
            line(point(-top, top * 0.4f), point(top, top * 0.4f))
            line(point(-top * 0.62f, top * 0.75f), point(top * 0.62f, top * 0.75f))
            line(point(-top * 0.26f, top * 1.1f), point(top * 0.26f, top * 1.1f))
        }
    }
}

/** Draws a complete component, including leads, using its exact screen axis. */
fun DrawScope.drawPart(
    kind: ComponentKind,
    first: Offset,
    second: Offset,
    colour: Color,
    stroke: Float,
    closed: Boolean = true,
    unit: Float = 1f,
    axis: SymbolAxis = SymbolAxis.from(first, second),
) {
    if (kind == ComponentKind.GROUND) {
        drawSymbol(
            kind = kind,
            centre = first,
            length = 0f,
            width = 20f * unit,
            axis = axis,
            colour = colour,
            stroke = stroke,
        )
        return
    }
    val centre = Offset((first.x + second.x) / 2f, (first.y + second.y) / 2f)
    val halfSymbol = 22f * unit
    val leadA = Offset(centre.x - axis.dx * halfSymbol, centre.y - axis.dy * halfSymbol)
    val leadB = Offset(centre.x + axis.dx * halfSymbol, centre.y + axis.dy * halfSymbol)
    drawLine(colour, first, leadA, stroke, StrokeCap.Round)
    drawLine(colour, leadB, second, stroke, StrokeCap.Round)
    drawSymbol(
        kind = kind,
        centre = centre,
        length = halfSymbol * 2f,
        width = 20f * unit,
        axis = axis,
        colour = colour,
        stroke = stroke,
        closed = closed,
    )
}
