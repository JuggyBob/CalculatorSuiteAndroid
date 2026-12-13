package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitGeometry
import com.calcsuite.engine.electrical.CircuitExplainer
import com.calcsuite.engine.electrical.CircuitPoint
import com.calcsuite.engine.electrical.CircuitTopology
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.ComponentResult
import com.calcsuite.engine.electrical.TerminalRef
import com.calcsuite.engine.electrical.WireRouteMaintenance
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** World-to-screen transform shared by the preview, editor and drag drop. */
data class CanvasTransform(
    val centreX: Double,
    val centreY: Double,
    val zoom: Double,
    val width: Float,
    val height: Float,
) {
    fun screen(x: Double, y: Double): Offset = Offset(
        (width / 2f + (x - centreX) / zoom).toFloat(),
        (height / 2f - (y - centreY) / zoom).toFloat(),
    )

    fun world(point: Offset): Pair<Double, Double> =
        centreX + (point.x - width / 2f) * zoom to
            centreY - (point.y - height / 2f) * zoom
}

/** Theme-dependent colours for the one circuit drawing implementation. */
data class CircuitRenderStyle(
    val background: Color,
    val gridMinor: Color,
    val gridMajor: Color,
    val wire: Color,
    val component: Color,
    val terminal: Color,
    val selection: Color,
    val label: Color,
    val value: Color,
    val warning: Color,
)

@Composable
fun rememberCircuitRenderStyle(): CircuitRenderStyle {
    val colors = MaterialTheme.colorScheme
    return CircuitRenderStyle(
        background = colors.surfaceContainerLow,
        gridMinor = colors.onSurface.copy(alpha = 0.055f),
        gridMajor = colors.onSurface.copy(alpha = 0.11f),
        wire = colors.onSurfaceVariant,
        component = colors.primary,
        terminal = colors.onSurfaceVariant,
        selection = colors.tertiary,
        label = colors.onSurface,
        value = colors.primary,
        warning = colors.error,
    )
}

/** A fitted transform for a read-only thumbnail or the editor Fit action. */
fun fittedCircuitTransform(
    circuit: Circuit,
    width: Float,
    height: Float,
    padding: Float = 36f,
    routes: Map<String, List<CircuitPoint>> = WireRouteMaintenance.resolveAll(circuit),
): CanvasTransform {
    if (width <= 0f || height <= 0f) {
        return CanvasTransform(0.0, 0.0, 1.0, width.coerceAtLeast(1f), height.coerceAtLeast(1f))
    }
    var left = Double.POSITIVE_INFINITY
    var top = Double.POSITIVE_INFINITY
    var right = Double.NEGATIVE_INFINITY
    var bottom = Double.NEGATIVE_INFINITY
    fun include(x: Double, y: Double) {
        if (!x.isFinite() || !y.isFinite()) return
        left = min(left, x)
        right = max(right, x)
        top = min(top, y)
        bottom = max(bottom, y)
    }
    for (component in circuit.components) {
        val bounds = CircuitGeometry.componentBounds(component)
        if (bounds.size == 4) {
            include(bounds[0], bounds[1])
            include(bounds[2], bounds[3])
        }
    }
    for (points in routes.values) {
        for (point in points) include(point.x, point.y)
    }
    if (!left.isFinite() || !top.isFinite()) {
        return CanvasTransform(0.0, 0.0, 1.0, width, height)
    }
    val spanX = max(80.0, right - left)
    val spanY = max(80.0, bottom - top)
    val usableWidth = max(1f, width - padding * 2f)
    val usableHeight = max(1f, height - padding * 2f)
    // zoom is world units per pixel (screen() divides by it), so fitting needs the larger span/usable ratio.
    val zoom = max(spanX / usableWidth, spanY / usableHeight).coerceIn(0.03, 4.0)
    return CanvasTransform(
        centreX = (left + right) / 2.0,
        centreY = (top + bottom) / 2.0,
        zoom = zoom,
        width = width,
        height = height,
    )
}

/**
 * Cheap display routes for the current frame. Full A* resolution stays in the
 * background; while dragging, exact-anchor temporary routes are preferred so
 * attached wires follow the component without waiting for recomputation.
 */
fun routesForDisplay(
    circuit: Circuit,
    resolved: Map<String, List<CircuitPoint>>,
    preferStored: Boolean = false,
): Map<String, List<CircuitPoint>> = buildMap {
    for (wire in circuit.wires) {
        val from = CircuitGeometry.terminalPoint(circuit, wire.from) ?: continue
        val to = CircuitGeometry.terminalPoint(circuit, wire.to) ?: continue
        val start = CircuitPoint(from.first, from.second)
        val end = CircuitPoint(to.first, to.second)
        val stored = wire.route?.points
        val background = resolved[wire.id]
        val points = when {
            preferStored && stored != null && stored.firstOrNull() == start && stored.lastOrNull() == end -> stored
            wire.route?.mode == com.calcsuite.engine.electrical.WireRouteMode.MANUAL &&
                stored != null && stored.firstOrNull() == start && stored.lastOrNull() == end -> stored
            background != null && background.firstOrNull() == start && background.lastOrNull() == end -> background
            else -> WireRouteMaintenance.temporaryRoute(wire, circuit)
        }
        if (points != null && points.size >= 2) put(wire.id, points)
    }
}

/** Draws grid, resolved wires, symbols, labels, terminals, junctions and selection. */
fun DrawScope.drawCircuit(
    circuit: Circuit,
    transform: CanvasTransform,
    style: CircuitRenderStyle,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selectedComponentId: String? = null,
    selectedWireId: String? = null,
    results: Map<String, ComponentResult> = emptyMap(),
    valueLabels: Map<String, String> = emptyMap(),
    showValues: Boolean = false,
    showTerminals: Boolean = true,
    showGrid: Boolean = true,
    routes: Map<String, List<CircuitPoint>> = WireRouteMaintenance.resolveAll(circuit),
    wiringFrom: TerminalRef? = null,
    wiringCursor: CircuitPoint? = null,
    wiringCandidate: TerminalRef? = null,
    waypointPreview: Triple<String, Int, CircuitPoint>? = null,
    showBendHandles: Boolean = true,
) {
    if (showGrid) drawGrid(transform, style)
    drawCircuitWires(circuit, transform, style, selectedWireId, routes)

    wiringFrom?.let { from ->
        val anchor = CircuitGeometry.terminalPoint(circuit, from) ?: return@let
        val cursor = wiringCursor ?: CircuitPoint(anchor.first, anchor.second)
        drawPath(
            temporaryWirePoints(anchor.first to anchor.second, cursor.x to cursor.y).map {
                transform.screen(it.first, it.second)
            },
            style.selection,
            style.selection,
            2.5f,
        )
    }

    // Measure every label first, then resolve overlaps as one batch. Drawing
    // components one at a time cannot know whether a neighbouring value will
    // land on top of it.
    val drawInfos = circuit.components.map { component ->
        componentDrawInfo(
            component = component,
            transform = transform,
            style = style,
            textMeasurer = textMeasurer,
            selected = component.id == selectedComponentId,
            value = valueLabels[component.id],
            showValue = showValues,
            result = results[component.id],
        )
    }
    val labels = buildList {
        for (info in drawInfos) {
            add(info.nameBox)
            info.valueBox?.let(::add)
        }
    }
    // Clamp inside the DrawScope size so a long name or a solved-value readout
    // near an edge is shifted back on-canvas instead of being clipped mid-text
    // by the canvas bounds, at any zoom/pan (labels are screen-space boxes).
    val resolvedLabels = resolveCircuitLabelBoxes(labels, canvasWidth = size.width, canvasHeight = size.height).associateBy { it.key }
    for (info in drawInfos) {
        drawRendererComponent(info, transform, style, resolvedLabels)
    }

    val topology = CircuitTopology(circuit)
    for (node in topology.junctionNodes()) {
        val terminal = topology.terminalsIn(node).firstOrNull() ?: continue
        val point = CircuitGeometry.terminalPoint(circuit, terminal) ?: continue
        drawCircle(style.wire, radius = 4f, center = transform.screen(point.first, point.second))
    }

    if (showTerminals) {
        for (component in circuit.components) {
            for (terminal in component.terminals) {
                val point = CircuitGeometry.terminalPosition(component, terminal.index)
                val highlighted = terminal == wiringFrom || terminal == wiringCandidate
                drawCircle(
                    color = if (highlighted) style.selection else style.terminal,
                    radius = if (highlighted) 5f else 3.2f,
                    center = transform.screen(point.first, point.second),
                )
            }
        }
    }

    if (showBendHandles && selectedWireId != null) {
        val selected = circuit.wire(selectedWireId)
        if (selected?.route?.mode == com.calcsuite.engine.electrical.WireRouteMode.MANUAL) {
            val points = routes[selectedWireId].orEmpty()
            for (index in 1 until points.size - 1) {
                val preview = waypointPreview
                val point = if (preview != null && preview.first == selectedWireId && preview.second == index) {
                    preview.third
                } else {
                    points[index]
                }
                drawCircle(style.selection.copy(alpha = 0.22f), radius = 10f, center = transform.screen(point.x, point.y))
                drawCircle(style.selection, radius = 5f, center = transform.screen(point.x, point.y))
            }
        }
    }
}

private fun DrawScope.drawGrid(transform: CanvasTransform, style: CircuitRenderStyle) {
    val left = transform.centreX - transform.width * transform.zoom / 2.0
    val right = transform.centreX + transform.width * transform.zoom / 2.0
    val bottom = transform.centreY - transform.height * transform.zoom / 2.0
    val top = transform.centreY + transform.height * transform.zoom / 2.0

    fun verticalLines(step: Double, color: Color, width: Float, budget: Int) {
        val count = ceil((right - left) / step).toInt() + 2
        if (count <= 0 || count > budget) return
        var x = floor(left / step) * step
        while (x <= right) {
            val sx = transform.screen(x, 0.0).x
            drawLine(color, Offset(sx, 0f), Offset(sx, transform.height), width)
            x += step
        }
    }

    fun horizontalLines(step: Double, color: Color, width: Float, budget: Int) {
        val count = ceil((top - bottom) / step).toInt() + 2
        if (count <= 0 || count > budget) return
        var y = floor(bottom / step) * step
        while (y <= top) {
            val sy = transform.screen(0.0, y).y
            drawLine(color, Offset(0f, sy), Offset(transform.width, sy), width)
            y += step
        }
    }

    // 10-unit minor and 40-unit major engineering grid. At extreme zoom the
    // minor grid is skipped rather than allocating an unbounded number of lines.
    verticalLines(10.0, style.gridMinor, 1f, 4_000)
    horizontalLines(10.0, style.gridMinor, 1f, 4_000)
    verticalLines(40.0, style.gridMajor, 1.2f, 4_000)
    horizontalLines(40.0, style.gridMajor, 1.2f, 4_000)
}

private fun DrawScope.drawCircuitWires(
    circuit: Circuit,
    transform: CanvasTransform,
    style: CircuitRenderStyle,
    selectedWireId: String?,
    routes: Map<String, List<CircuitPoint>>,
) {
    for (wire in circuit.wires) {
        val points = routes[wire.id] ?: continue
        if (points.size < 2) continue
        if (wire.id == selectedWireId) {
            drawPath(points.map { transform.screen(it.x, it.y) }, style.selection.copy(alpha = 0.14f), style.selection, 12f)
            drawPath(points.map { transform.screen(it.x, it.y) }, style.selection, style.selection, 3.5f)
        } else {
            drawPath(points.map { transform.screen(it.x, it.y) }, style.wire, style.wire, 2.2f)
        }
    }
}

private fun DrawScope.drawPath(points: List<Offset>, halo: Color, color: Color, width: Float) {
    if (points.size < 2) return
    val path = Path()
    path.moveTo(points.first().x, points.first().y)
    for (index in 1 until points.size) path.lineTo(points[index].x, points[index].y)
    if (halo != color) drawPath(path, halo, style = Stroke(width = width + 6f, cap = StrokeCap.Round))
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))
}

/** Measured labels plus the symbol geometry for one component frame. */
private class ComponentDrawInfo(
    val component: CircuitComponent,
    val first: Offset,
    val second: Offset,
    val middle: Offset,
    val unit: Float,
    val axis: SymbolAxis,
    val selected: Boolean,
    val nameLayout: TextLayoutResult,
    val valueLayout: TextLayoutResult?,
    val nameBox: CircuitLabelBox,
    val valueBox: CircuitLabelBox?,
)

private fun componentDrawInfo(
    component: CircuitComponent,
    transform: CanvasTransform,
    style: CircuitRenderStyle,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selected: Boolean,
    value: String?,
    showValue: Boolean,
    result: ComponentResult?,
): ComponentDrawInfo {
    val firstPoint = CircuitGeometry.terminalPosition(component, 0)
    val secondPoint = CircuitGeometry.terminalPosition(component, if (component.terminalCount > 1) 1 else 0)
    val first = transform.screen(firstPoint.first, firstPoint.second)
    val second = transform.screen(secondPoint.first, secondPoint.second)
    val middle = transform.screen(component.x, component.y)
    val unit = (1.0 / transform.zoom).toFloat().coerceAtMost(12f)
    val axis = if (component.kind == ComponentKind.GROUND) {
        // The ground body hangs opposite its outward terminal normal. World Y
        // is inverted on screen, so a positive (clockwise) turn maps to this
        // screen axis; the anchors themselves come from CircuitGeometry.
        val angle = Math.toRadians(component.rotationDegrees)
        SymbolAxis((-kotlin.math.sin(angle)).toFloat(), kotlin.math.cos(angle).toFloat())
    } else {
        SymbolAxis.from(first, second)
    }

    val labelStyle = TextStyle(fontSize = 11.sp, color = style.label)
    val valueStyle = TextStyle(fontSize = 10.sp, color = style.value)
    val labelLayout = textMeasurer.measure(component.label, labelStyle)
    val solvedValue = result?.let {
        "${CircuitExplainer.number(it.voltage)} V · " +
            "${CircuitExplainer.number(it.current)} A · " +
            "${CircuitExplainer.number(it.power)} W"
    }
    val displayValue = solvedValue ?: value
    val valueLayout = if (showValue) displayValue?.let { textMeasurer.measure(it, valueStyle) } else null
    val acrossY = axis.acrossY
    val standsUp = abs(acrossY) > 0.5f
    val halfAcross = 10f * unit
    val halfAlong = 22f * unit
    val top = if (standsUp) middle.y - (halfAlong + halfAcross) else middle.y - halfAcross
    val bottom = if (standsUp) middle.y + (halfAlong + halfAcross) else middle.y + halfAcross
    val nameX = middle.x - labelLayout.size.width / 2f
    val nameY = if (component.kind == ComponentKind.GROUND) middle.y - labelLayout.size.height - 8f else top - 5f - labelLayout.size.height
    val nameBox = CircuitLabelBox(
        key = "${component.id}:name",
        left = nameX,
        top = nameY,
        right = nameX + labelLayout.size.width,
        bottom = nameY + labelLayout.size.height,
        priority = CIRCUIT_LABEL_NAME_PRIORITY,
    )
    val valueBox = valueLayout?.let {
        val valueX = middle.x - it.size.width / 2f
        val valueY = if (component.kind == ComponentKind.GROUND) middle.y + 12f * unit else bottom + 5f
        CircuitLabelBox(
            key = "${component.id}:value",
            left = valueX,
            top = valueY,
            right = valueX + it.size.width,
            bottom = valueY + it.size.height,
            priority = CIRCUIT_LABEL_VALUE_PRIORITY,
        )
    }
    return ComponentDrawInfo(
        component = component,
        first = first,
        second = second,
        middle = middle,
        unit = unit,
        axis = axis,
        selected = selected,
        nameLayout = labelLayout,
        valueLayout = valueLayout,
        nameBox = nameBox,
        valueBox = valueBox,
    )
}

private fun DrawScope.drawRendererComponent(
    info: ComponentDrawInfo,
    transform: CanvasTransform,
    style: CircuitRenderStyle,
    resolvedLabels: Map<String, CircuitLabelBox>,
) {
    val component = info.component
    if (info.selected) {
        val bounds = CircuitGeometry.componentBounds(component)
        val topLeft = transform.screen(bounds[0], bounds[3])
        val bottomRight = transform.screen(bounds[2], bounds[1])
        val left = min(topLeft.x, bottomRight.x) - 7f
        val top = min(topLeft.y, bottomRight.y) - 7f
        val right = max(topLeft.x, bottomRight.x) + 7f
        val bottom = max(topLeft.y, bottomRight.y) + 7f
        drawRect(style.selection.copy(alpha = 0.14f), topLeft = Offset(left, top), size = Size(right - left, bottom - top))
        drawRect(style.selection, topLeft = Offset(left, top), size = Size(right - left, bottom - top), style = Stroke(width = 2f))
    }

    drawPart(
        kind = component.kind,
        first = info.first,
        second = info.second,
        colour = style.component,
        stroke = 2.2f,
        closed = component.switchClosed,
        unit = info.unit,
        axis = info.axis,
    )

    val nameBox = resolvedLabels.getValue(info.nameBox.key)
    drawText(info.nameLayout, topLeft = Offset(nameBox.left, nameBox.top))
    val valueBox = info.valueBox?.let { resolvedLabels.getValue(it.key) }
    val valueLayout = info.valueLayout
    if (valueBox != null && valueBox.visible && valueLayout != null) {
        drawText(valueLayout, topLeft = Offset(valueBox.left, valueBox.top))
    }
}

/** The shared symbol tile used by shelf cards and information sheets. */
@Composable
fun CircuitSymbolThumbnail(
    kind: ComponentKind,
    modifier: Modifier = Modifier,
    closed: Boolean = true,
    contentDescription: String? = null,
) {
    val color = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val semantics = if (contentDescription == null) modifier else modifier.semantics { this.contentDescription = contentDescription }
    Box(semantics.size(width = 52.dp, height = 30.dp)) {
        Canvas(Modifier.size(width = 52.dp, height = 30.dp)) {
            val centre = Offset(size.width / 2f, size.height / 2f)
            val axis = if (kind == ComponentKind.GROUND) SymbolAxis.VERTICAL_DOWN else SymbolAxis.HORIZONTAL
            drawSymbol(
                kind = kind,
                centre = if (kind == ComponentKind.GROUND) Offset(centre.x, centre.y - 5f * density.density) else centre,
                length = if (kind == ComponentKind.GROUND) 0f else size.width * 0.72f,
                width = size.height * 0.68f,
                axis = axis,
                colour = color,
                stroke = 1.8f * density.density,
                closed = closed,
            )
        }
    }
}

/** Root-coordinate ghost shown while a shelf card is dragged over the editor. */
@Composable
fun CircuitDragGhost(kind: ComponentKind, position: Offset) {
    val density = LocalDensity.current
    val half = 36f * density.density
    Box(
        Modifier
            .offset {
                IntOffset(
                    (position.x - half).roundToInt(),
                    (position.y - half).roundToInt(),
                )
            }
            .size(72.dp),
        // 16-F14: centre the 52x30 thumbnail in the 72dp ghost box so the
        // drawn symbol sits under the finger instead of up-left of it.
        contentAlignment = Alignment.Center,
    ) {
        CircuitSymbolThumbnail(
            kind = kind,
            modifier = Modifier.size(72.dp),
            contentDescription = null,
        )
    }
}

/** Deterministic temporary dogleg used only while a terminal is being dragged. */
fun temporaryWirePoints(from: Pair<Double, Double>, to: Pair<Double, Double>): List<Pair<Double, Double>> {
    if (from.first == to.first || from.second == to.second) return listOf(from, to)
    val middleX = from.first / 2.0 + to.first / 2.0
    return listOf(from, middleX to from.second, middleX to to.second, to)
}
