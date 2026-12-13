package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitEditor as EngineCircuitEditor
import com.calcsuite.engine.electrical.CircuitEditorState as EngineCircuitEditorState
import com.calcsuite.engine.electrical.CircuitGeometry
import com.calcsuite.engine.electrical.CircuitPoint
import com.calcsuite.engine.electrical.CircuitSelection as EngineCircuitSelection
import com.calcsuite.engine.electrical.ComponentResult
import com.calcsuite.engine.electrical.EditorAction as EngineEditorAction
import com.calcsuite.engine.electrical.TerminalRef
import com.calcsuite.engine.electrical.WireRouteMaintenance
import com.calcsuite.engine.electrical.WireRouteMode
import com.calcsuite.engine.electrical.WireRouting
import com.calcsuite.ui.components.rememberBackground
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Interactive editor canvas. Drawing is delegated entirely to [drawCircuit]. */
@Composable
fun CircuitCanvas(
    state: EngineCircuitEditorState,
    onState: (EngineCircuitEditorState) -> Unit,
    modifier: Modifier = Modifier,
    results: Map<String, ComponentResult> = emptyMap(),
    valueLabels: Map<String, String> = emptyMap(),
    showValues: Boolean = false,
    onComponentPlaced: (String) -> Unit = {},
    /**
     * Opens the editor sheet for a placed component. Invoked by the
     * accessibility Edit action on that component's node (16-F9); the
     * default keeps hosts that open the sheet from selection state working
     * unchanged, with selection still applied.
     */
    onEditComponent: (String) -> Unit = {},
    onCanvasBounds: (Rect) -> Unit = {},
    fitRequest: Int = 0,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val current by rememberUpdatedState(state)
    val send by rememberUpdatedState(onState)
    val placedCallback by rememberUpdatedState(onComponentPlaced)
    val editCallback by rememberUpdatedState(onEditComponent)
    val boundsCallback by rememberUpdatedState(onCanvasBounds)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val style = rememberCircuitRenderStyle()
    val measurer = rememberTextMeasurer()
    val description = stringResource(R.string.tools_electrical_circuit_canvas_cd)
    // 16-F9 accessibility action labels for the per-component nodes below.
    val editLabel = stringResource(R.string.tools_electrical_action_edit)
    val moveLeftLabel = stringResource(R.string.tools_electrical_a11y_move_left)
    val moveRightLabel = stringResource(R.string.tools_electrical_a11y_move_right)
    val moveUpLabel = stringResource(R.string.tools_electrical_a11y_move_up)
    val moveDownLabel = stringResource(R.string.tools_electrical_a11y_move_down)
    val a11yMoveStep = CircuitGeometry.GRID
    val resolved = rememberBackground(state.circuit) { WireRouteMaintenance.resolveAll(state.circuit) }.orEmpty()
    val routes = remember(state.circuit, resolved, state.action) {
        routesForDisplay(
            circuit = state.circuit,
            resolved = resolved,
            preferStored = state.action is EngineEditorAction.DraggingComponent ||
                state.action is EngineEditorAction.MovingWaypoint,
        )
    }
    val currentRoutes by rememberUpdatedState(routes)

    fun withLatestView(
        result: EngineCircuitEditorState,
        latest: EngineCircuitEditorState,
    ) = result.copy(
        viewCentreX = latest.viewCentreX,
        viewCentreY = latest.viewCentreY,
        zoom = latest.zoom,
        showValues = latest.showValues,
    )

    fun completeWire(base: EngineCircuitEditorState, from: TerminalRef, to: TerminalRef) {
        scope.launch {
            val result = withContext(Dispatchers.Default) { EngineCircuitEditor.addWire(base, from, to) }
            val latest = current
            if (latest.commitRevision == base.commitRevision &&
                latest.circuit == base.circuit &&
                (latest.action as? EngineEditorAction.Wiring)?.from == from
            ) {
                send(withLatestView(result.copy(action = EngineEditorAction.Idle), latest))
            }
        }
    }

    fun placeComponent(base: EngineCircuitEditorState, kind: com.calcsuite.engine.electrical.ComponentKind, x: Double, y: Double) {
        scope.launch {
            val result = withContext(Dispatchers.Default) { EngineCircuitEditor.addComponent(base, kind, x, y) }
            val latest = current
            if (latest.commitRevision == base.commitRevision &&
                latest.circuit == base.circuit &&
                (latest.action as? EngineEditorAction.Placing)?.kind == kind
            ) {
                val placed = withLatestView(result, latest)
                send(placed)
                (placed.selected as? EngineCircuitSelection.Component)?.id?.let(placedCallback)
            }
        }
    }

    fun finishComponentDrag(base: EngineCircuitEditorState, id: String, x: Double, y: Double) {
        scope.launch {
            val result = withContext(Dispatchers.Default) { EngineCircuitEditor.endComponentDrag(base, id, x, y) }
            val latest = current
            if (latest.commitRevision == base.commitRevision &&
                latest.circuit == base.circuit &&
                (latest.action as? EngineEditorAction.DraggingComponent)?.componentId == id
            ) {
                send(withLatestView(result, latest))
            }
        }
    }

    /**
     * One accessibility move step for [id] (16-F9): the same commit path as
     * finishing a drag (recorded, snapped, rerouted off the main thread),
     * guarded by the same revision check, then selecting the moved part.
     */
    fun moveComponentBy(base: EngineCircuitEditorState, id: String, dx: Double, dy: Double) {
        val component = base.circuit.component(id) ?: return
        val targetX = component.x + dx
        val targetY = component.y + dy
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                EngineCircuitEditor.moveComponent(base, id, targetX, targetY)
            }
            val latest = current
            if (latest.commitRevision == base.commitRevision && latest.circuit == base.circuit) {
                send(
                    withLatestView(
                        result.copy(selected = EngineCircuitSelection.Component(id)),
                        latest,
                    ),
                )
            }
        }
    }

    LaunchedEffect(fitRequest, canvasSize) {
        if (fitRequest <= 0 || canvasSize == IntSize.Zero) return@LaunchedEffect
        val fitted = fittedCircuitTransform(
            current.circuit,
            canvasSize.width.toFloat(),
            canvasSize.height.toFloat(),
            padding = 48f,
            routes = routes,
        )
        send(
            EngineCircuitEditor.cancelAction(current).copy(
                viewCentreX = fitted.centreX,
                viewCentreY = fitted.centreY,
                zoom = fitted.zoom,
            ),
        )
    }

    Box(
        modifier
            .clipToBounds()
            .background(style.background)
            .testTag("circuit_canvas")
            .semantics { contentDescription = description }
            .onSizeChanged { canvasSize = it }
            .onGloballyPositioned { boundsCallback(it.boundsInRoot()) }
            .pointerInput(canvasSize) {
                val terminalRadiusPx = with(density) { 22.dp.toPx() }
                val targetRadiusPx = with(density) { 26.dp.toPx() }
                val wireRadiusPx = with(density) { 11.dp.toPx() }
                val bendRadiusPx = with(density) { 16.dp.toPx() }

                fun transform(s: EngineCircuitEditorState) = CanvasTransform(
                    centreX = s.viewCentreX,
                    centreY = s.viewCentreY,
                    zoom = s.zoom,
                    width = canvasSize.width.toFloat().coerceAtLeast(1f),
                    height = canvasSize.height.toFloat().coerceAtLeast(1f),
                )

                fun selectedIds(s: EngineCircuitEditorState): Pair<String?, String?> =
                    (s.selected as? EngineCircuitSelection.Component)?.id to
                        (s.selected as? EngineCircuitSelection.Wire)?.id

                fun terminalAt(s: EngineCircuitEditorState, screen: Offset, radiusPx: Float): TerminalRef? {
                    val world = transform(s).world(screen)
                    return CircuitGeometry.terminalAt(s.circuit, world.first, world.second, radiusPx * s.zoom)
                }

                fun wireAt(s: EngineCircuitEditorState, screen: Offset): String? {
                    val world = transform(s).world(screen)
                    val point = CircuitPoint(world.first, world.second)
                    var best: String? = null
                    var bestDistance = wireRadiusPx * s.zoom
                    for (wire in s.circuit.wires) {
                        val distance = WireRouting.distanceToPolyline(point, currentRoutes[wire.id].orEmpty())
                        if (distance <= bestDistance) {
                            bestDistance = distance
                            best = wire.id
                        }
                    }
                    return best
                }

                fun bendAt(s: EngineCircuitEditorState, screen: Offset): Pair<String, Int>? {
                    val (_, selectedWireId) = selectedIds(s)
                    val wire = selectedWireId?.let(s.circuit::wire) ?: return null
                    if (wire.route?.mode != WireRouteMode.MANUAL) return null
                    val points = currentRoutes[wire.id].orEmpty()
                    val world = transform(s).world(screen)
                    val point = CircuitPoint(world.first, world.second)
                    for (index in 1 until points.size - 1) {
                        if (WireRouting.distance(point, points[index]) <= bendRadiusPx * s.zoom) return wire.id to index
                    }
                    return null
                }

                fun nearestSegment(s: EngineCircuitEditorState, wireId: String, screen: Offset): Pair<Int, CircuitPoint>? {
                    val wire = s.circuit.wire(wireId) ?: return null
                    val points = currentRoutes[wire.id].orEmpty()
                    if (points.size < 2) return null
                    val world = transform(s).world(screen)
                    val point = CircuitPoint(world.first, world.second)
                    var bestIndex = -1
                    var bestDistance = Double.POSITIVE_INFINITY
                    for (index in 1 until points.size) {
                        val candidate = WireRouting.nearestPointOnSegment(point, points[index - 1], points[index])
                        val distance = WireRouting.distance(point, candidate)
                        if (distance < bestDistance) {
                            bestDistance = distance
                            bestIndex = index - 1
                        }
                    }
                    return bestIndex.takeIf { it >= 0 }?.let {
                        it to CircuitPoint(CircuitGeometry.snap(point.x), CircuitGeometry.snap(point.y))
                    }
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val startState = current
                    val startTransform = transform(startState)
                    val startWorld = startTransform.world(down.position)
                    val (selectedComponentId, selectedWireId) = selectedIds(startState)
                    val hitBend = bendAt(startState, down.position)
                    val (hitTerminal, hitBodyComponent) = resolveCircuitTerminalHit(
                        circuit = startState.circuit,
                        x = startWorld.first,
                        y = startWorld.second,
                        radiusPx = terminalRadiusPx,
                        zoom = startState.zoom,
                    )
                    val hitWire = if (hitTerminal == null) wireAt(startState, down.position) else null
                    val hitComponent = if (hitTerminal == null && hitWire == null) hitBodyComponent else null

                    var mode: GestureMode? = null
                    var moved = false
                    var pinched = false
                    var last = down.position
                    var lastMiddle = Offset.Zero
                    var lastSpread = 0f
                    var componentStart: CircuitComponent? = null
                    var cancelledForPinch: EngineCircuitEditorState? = null
                    var finalPosition = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            if (!pinched) {
                                pinched = true
                                mode = GestureMode.PAN
                                cancelledForPinch = EngineCircuitEditor.cancelAction(current)
                                cancelledForPinch?.let(send)
                                val first = pressed[0].position
                                val second = pressed[1].position
                                lastMiddle = (first + second) / 2f
                                lastSpread = (first - second).getDistance()
                            } else {
                                val first = pressed[0].position
                                val second = pressed[1].position
                                val middle = (first + second) / 2f
                                val spread = (first - second).getDistance()
                                val now = cancelledForPinch ?: current
                                val factor = if (lastSpread > 0f) spread / lastSpread else 1f
                                val zoom = (now.zoom / factor).coerceIn(0.03, 4.0)
                                val anchor = transform(now).world(lastMiddle)
                                val panned = now.copy(
                                    viewCentreX = anchor.first - (middle.x - canvasSize.width / 2f) * zoom,
                                    viewCentreY = anchor.second + (middle.y - canvasSize.height / 2f) * zoom,
                                    zoom = zoom,
                                )
                                cancelledForPinch = panned
                                send(panned)
                                lastMiddle = middle
                                lastSpread = spread
                            }
                            event.changes.forEach { it.consume() }
                            continue
                        }

                        val change = pressed.first()
                        finalPosition = change.position
                        if (!change.positionChanged()) continue
                        val distance = (change.position - down.position).getDistance()
                        if (!moved && distance > viewConfiguration.touchSlop) {
                            moved = true
                            mode = when {
                                hitBend != null -> GestureMode.BEND
                                hitTerminal != null -> GestureMode.WIRE
                                hitComponent != null -> GestureMode.COMPONENT
                                else -> GestureMode.PAN
                            }
                            if (mode == GestureMode.COMPONENT) componentStart = hitComponent
                            last = change.position
                            if (mode == GestureMode.WIRE && hitTerminal != null) {
                                val world = transform(current).world(change.position)
                                send(
                                    current.copy(
                                        action = EngineEditorAction.Wiring(
                                            from = hitTerminal,
                                            cursor = CircuitPoint(world.first, world.second),
                                            candidate = terminalAt(current, change.position, targetRadiusPx),
                                        ),
                                    ),
                                )
                            } else if (mode == GestureMode.COMPONENT && hitComponent != null) {
                                send(EngineCircuitEditor.beginComponentDrag(current, hitComponent.id))
                            }
                        }
                        if (!moved) continue

                        val now = current
                        when (mode) {
                            GestureMode.WIRE -> {
                                if (hitTerminal != null) {
                                    val world = transform(now).world(change.position)
                                    send(
                                        now.copy(
                                            action = EngineEditorAction.Wiring(
                                                from = hitTerminal,
                                                cursor = CircuitPoint(world.first, world.second),
                                                candidate = terminalAt(now, change.position, targetRadiusPx),
                                            ),
                                        ),
                                    )
                                }
                            }
                            GestureMode.COMPONENT -> {
                                val original = componentStart
                                if (original != null) {
                                    val world = transform(now).world(change.position)
                                    val x = original.x + world.first - startWorld.first
                                    val y = original.y + world.second - startWorld.second
                                    send(EngineCircuitEditor.updateComponentDrag(now, original.id, x, y))
                                }
                            }
                            GestureMode.BEND -> {
                                val bend = hitBend
                                if (bend != null) {
                                    val world = transform(now).world(change.position)
                                    send(
                                        EngineCircuitEditor.moveWaypoint(
                                            now,
                                            bend.first,
                                            bend.second,
                                            CircuitPoint(world.first, world.second),
                                            record = false,
                                            snap = false,
                                        ),
                                    )
                                }
                            }
                            GestureMode.PAN -> {
                                val pan = change.position - last
                                send(
                                    now.copy(
                                        viewCentreX = now.viewCentreX - pan.x * now.zoom,
                                        viewCentreY = now.viewCentreY + pan.y * now.zoom,
                                    ),
                                )
                            }
                            null -> Unit
                        }
                        last = change.position
                        change.consume()
                    }

                    if (pinched) {
                        send(EngineCircuitEditor.cancelAction(cancelledForPinch ?: current))
                    } else if (moved) {
                        when (mode) {
                            GestureMode.WIRE -> {
                                val target = terminalAt(current, finalPosition, targetRadiusPx)
                                val from = hitTerminal
                                if (from != null && target != null && target != from) {
                                    completeWire(current, from, target)
                                } else {
                                    send(EngineCircuitEditor.cancelAction(current))
                                }
                            }
                            GestureMode.COMPONENT -> {
                                val original = componentStart
                                if (original != null) {
                                    val world = transform(current).world(finalPosition)
                                    finishComponentDrag(
                                        current,
                                        original.id,
                                        original.x + world.first - startWorld.first,
                                        original.y + world.second - startWorld.second,
                                    )
                                }
                            }
                            GestureMode.BEND -> {
                                val bend = hitBend
                                if (bend != null) {
                                    val world = transform(current).world(finalPosition)
                                    send(
                                        EngineCircuitEditor.moveWaypoint(
                                            current,
                                            bend.first,
                                            bend.second,
                                            CircuitPoint(world.first, world.second),
                                            record = true,
                                            snap = true,
                                        ),
                                    )
                                }
                            }
                            GestureMode.PAN,
                            null,
                            -> Unit
                        }
                    } else {
                        val now = current
                        val placing = now.action as? EngineEditorAction.Placing
                        val wiring = now.action as? EngineEditorAction.Wiring
                        when {
                            placing != null -> {
                                val world = transform(now).world(down.position)
                                placeComponent(now, placing.kind, world.first, world.second)
                            }
                            wiring != null -> {
                                val target = terminalAt(now, down.position, targetRadiusPx)
                                if (target != null && target != wiring.from) {
                                    completeWire(now, wiring.from, target)
                                } else {
                                    send(EngineCircuitEditor.cancelAction(now))
                                }
                            }
                            hitTerminal != null -> {
                                val world = transform(now).world(down.position)
                                send(
                                    EngineCircuitEditor.cancelAction(now).copy(
                                        selected = null,
                                        action = EngineEditorAction.Wiring(
                                            from = hitTerminal,
                                            cursor = CircuitPoint(world.first, world.second),
                                            candidate = null,
                                        ),
                                    ),
                                )
                            }
                            hitWire != null -> {
                                val segment = if (selectedWireId == hitWire) {
                                    nearestSegment(now, hitWire, down.position)
                                } else {
                                    null
                                }
                                send(
                                    if (segment != null) {
                                        EngineCircuitEditor.addWaypoint(now, hitWire, segment.second)
                                    } else {
                                        EngineCircuitEditor.cancelAction(now).copy(
                                            selected = EngineCircuitSelection.Wire(hitWire),
                                        )
                                    },
                                )
                            }
                            hitComponent != null -> send(
                                EngineCircuitEditor.cancelAction(now).copy(
                                    selected = EngineCircuitSelection.Component(hitComponent.id),
                                ),
                            )
                            else -> send(EngineCircuitEditor.cancelAction(now).copy(selected = null))
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val transform = CanvasTransform(
                centreX = state.viewCentreX,
                centreY = state.viewCentreY,
                zoom = state.zoom,
                width = size.width,
                height = size.height,
            )
            val (componentId, wireId) =
                (state.selected as? EngineCircuitSelection.Component)?.id to
                    (state.selected as? EngineCircuitSelection.Wire)?.id
            val wiring = state.action as? EngineEditorAction.Wiring
            val waypoint = state.action as? EngineEditorAction.MovingWaypoint
            drawCircuit(
                circuit = state.circuit,
                transform = transform,
                style = style,
                textMeasurer = measurer,
                selectedComponentId = componentId,
                selectedWireId = wireId,
                results = results,
                valueLabels = valueLabels,
                showValues = showValues,
                routes = routes,
                wiringFrom = wiring?.from,
                wiringCursor = wiring?.cursor,
                wiringCandidate = wiring?.candidate,
                waypointPreview = waypoint?.let { Triple(it.wireId, it.pointIndex, it.cursor) },
            )
        }

        // 16-F9: one focusable semantics node per placed component, laid
        // over its drawn position. The canvas itself was a single node, so
        // TalkBack users could not select, move or edit a part at all:
        // every gesture needed raw touch coordinates. Activating a node
        // selects the part and opens its editor (the host's sheet via
        // onEditComponent); the custom actions nudge it one grid step in
        // each direction, mirroring a drag. The nodes carry no pointer
        // input, so touch drawing and gestures underneath are untouched.
        // Parts whose centre is off-canvas get no node until panned back
        // into view. Wires/bends have no nodes yet (see batch-J-misc.md).
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val a11yTransform = CanvasTransform(
                centreX = state.viewCentreX,
                centreY = state.viewCentreY,
                zoom = state.zoom,
                width = canvasSize.width.toFloat(),
                height = canvasSize.height.toFloat(),
            )
            val nodeSizePx = with(density) { 48.dp.toPx() }
            for (component in state.circuit.components) {
                val centre = a11yTransform.screen(component.x, component.y)
                val topLeft = circuitAccessibilityNodeCentre(
                    centre.x,
                    centre.y,
                    canvasSize.width,
                    canvasSize.height,
                    nodeSizePx,
                ) ?: continue
                val kindLabel = stringResource(
                    ComponentCatalog.metadata(component.kind).info.titleRes,
                )
                Box(
                    Modifier
                        .offset {
                            IntOffset(
                                topLeft.first.roundToInt(),
                                topLeft.second.roundToInt(),
                            )
                        }
                        .size(with(density) { 48.dp })
                        .semantics {
                            contentDescription = circuitComponentAccessibilityLabel(
                                kindLabel,
                                component.label,
                            )
                            selected =
                                (state.selected as? EngineCircuitSelection.Component)?.id == component.id
                            onClick(label = editLabel) {
                                send(
                                    EngineCircuitEditor.cancelAction(current).copy(
                                        selected = EngineCircuitSelection.Component(component.id),
                                    ),
                                )
                                editCallback(component.id)
                                true
                            }
                            customActions = listOf(
                                CustomAccessibilityAction(moveLeftLabel) {
                                    moveComponentBy(current, component.id, -a11yMoveStep, 0.0)
                                    true
                                },
                                CustomAccessibilityAction(moveRightLabel) {
                                    moveComponentBy(current, component.id, a11yMoveStep, 0.0)
                                    true
                                },
                                CustomAccessibilityAction(moveUpLabel) {
                                    moveComponentBy(current, component.id, 0.0, a11yMoveStep)
                                    true
                                },
                                CustomAccessibilityAction(moveDownLabel) {
                                    moveComponentBy(current, component.id, 0.0, -a11yMoveStep)
                                    true
                                },
                            )
                        },
                )
            }
        }
    }
}

/**
 * 16-F9: the top-left corner (in canvas pixels) of a component's
 * accessibility node, or null when the component's centre is off-canvas
 * (no node is offered for a part that cannot be seen) or the geometry is
 * degenerate. The node is a square of [nodeSizePx] centred on the part.
 */
fun circuitAccessibilityNodeCentre(
    screenX: Float,
    screenY: Float,
    canvasWidth: Int,
    canvasHeight: Int,
    nodeSizePx: Float,
): Pair<Float, Float>? {
    if (canvasWidth <= 0 || canvasHeight <= 0) return null
    if (!screenX.isFinite() || !screenY.isFinite() || !nodeSizePx.isFinite() || nodeSizePx <= 0f) {
        return null
    }
    if (screenX < 0f || screenX > canvasWidth || screenY < 0f || screenY > canvasHeight) {
        return null
    }
    return (screenX - nodeSizePx / 2f) to (screenY - nodeSizePx / 2f)
}

/**
 * 16-F9: what a component's accessibility node announces: its kind, then
 * the label the user gave it ("Resistor, R1"), or just the kind for a part
 * with a blank label.
 */
fun circuitComponentAccessibilityLabel(kindLabel: String, componentLabel: String): String =
    if (componentLabel.isBlank()) kindLabel else "$kindLabel, $componentLabel"

/**
 * Terminal radius in world units: the screen-space disc ([radiusPx] at the
 * current [zoom], where zoom is world units per pixel) capped at half the
 * spacing between a part's terminals ([CircuitGeometry.TERMINAL_OFFSET]).
 * Uncapped, the disc reaches a part's centre once radiusPx * zoom exceeds
 * that offset, and centre taps start wiring instead of selecting the part.
 */
fun terminalHitRadiusWorld(radiusPx: Float, zoom: Double): Double {
    if (!radiusPx.isFinite() || radiusPx < 0f || !zoom.isFinite() || zoom <= 0.0) return 0.0
    return minOf(radiusPx.toDouble() * zoom, CircuitGeometry.TERMINAL_OFFSET)
}

/**
 * Radius around a terminal that still wins over its own part's body.
 * Taps inside a part but farther than this from its terminal belong to the
 * part; taps at or near the terminal itself still start wiring. Capping at
 * a quarter of the terminal spacing keeps the centre on the part's side.
 */
fun nearTerminalRadiusWorld(radiusPx: Float, zoom: Double): Double =
    minOf(terminalHitRadiusWorld(radiusPx, zoom), CircuitGeometry.TERMINAL_OFFSET / 2)

/**
 * Resolves a canvas down-hit between a terminal and a component body.
 * Returns the winning terminal or the hit component (never both), or nulls.
 * A terminal of a different part than the hit body keeps priority, as before.
 */
fun resolveCircuitTerminalHit(
    circuit: Circuit,
    x: Double,
    y: Double,
    radiusPx: Float,
    zoom: Double,
): Pair<TerminalRef?, CircuitComponent?> {
    val body = CircuitGeometry.componentAt(circuit, x, y)
    val radius = terminalHitRadiusWorld(radiusPx, zoom)
    if (radius <= 0.0) return null to body
    val terminal = CircuitGeometry.terminalAt(circuit, x, y, radius) ?: return null to body
    if (body == null || body.id != terminal.componentId) return terminal to null
    val anchor = CircuitGeometry.terminalPosition(body, terminal.index)
    val nearTerminal =
        hypot(x - anchor.first, y - anchor.second) <= nearTerminalRadiusWorld(radiusPx, zoom)
    return if (nearTerminal) terminal to null else null to body
}

private enum class GestureMode { PAN, WIRE, COMPONENT, BEND }
