package com.calcsuite.engine.electrical

import java.math.BigDecimal

/** A stable typed selection; wire geometry never changes electrical identity. */
sealed interface CircuitSelection {
    data class Component(val id: String) : CircuitSelection
    data class Wire(val id: String) : CircuitSelection
}

/** Transient editor interaction. None of these values changes circuit topology. */
sealed interface EditorAction {
    data object Idle : EditorAction
    data class DraggingComponent(val componentId: String) : EditorAction
    data class Placing(val kind: ComponentKind) : EditorAction
    data class Wiring(
        val from: TerminalRef,
        val cursor: CircuitPoint,
        val candidate: TerminalRef?,
    ) : EditorAction
    data class MovingWaypoint(
        val wireId: String,
        val pointIndex: Int,
        val cursor: CircuitPoint,
    ) : EditorAction
}

/** Pure editor document, viewport, selection, transient action, and history. */
data class CircuitEditorState(
    val circuit: Circuit = Circuit(),
    val selected: CircuitSelection? = null,
    val action: EditorAction = EditorAction.Idle,
    val viewCentreX: Double = 0.0,
    val viewCentreY: Double = 0.0,
    val zoom: Double = 0.5,
    val showValues: Boolean = false,
    val undo: List<Circuit> = emptyList(),
    val redo: List<Circuit> = emptyList(),
    /** Increments once for each committed document change, never for drag frames. */
    val commitRevision: Int = 0,
    /** Pre-gesture snapshot used to collapse transient drag frames into one history entry. */
    val dragOrigin: Circuit? = null,
) {
    val selectedComponent: CircuitComponent?
        get() = (selected as? CircuitSelection.Component)?.let { circuit.component(it.id) }

    val selectedWire: CircuitWire?
        get() = (selected as? CircuitSelection.Wire)?.let { circuit.wire(it.id) }

    val placing: ComponentKind?
        get() = (action as? EditorAction.Placing)?.kind
}

/** Pure commands for the circuit editor. Every document mutation funnels through [commit]. */
object CircuitEditor {
    private const val HISTORY_LIMIT = 100

    fun nextId(circuit: Circuit, prefix: String): String {
        var index = 1
        val used = circuit.components.mapTo(mutableSetOf()) { it.id } +
            circuit.wires.mapTo(mutableSetOf()) { it.id }
        while (used.contains("$prefix$index")) index++
        return "$prefix$index"
    }

    fun addComponent(
        state: CircuitEditorState,
        kind: ComponentKind,
        x: Double,
        y: Double,
    ): CircuitEditorState {
        if (state.circuit.components.size >= CircuitCodec.MAX_COMPONENTS ||
            !x.isFinite() || !y.isFinite()
        ) {
            return state
        }
        val id = nextId(state.circuit, kind.prefix)
        val component = CircuitComponent(
            id = id,
            kind = kind,
            label = state.circuit.nextLabel(kind),
            x = CircuitGeometry.snap(x),
            y = CircuitGeometry.snap(y),
            resistance = when (kind) {
                ComponentKind.RESISTOR -> BigDecimal("100")
                ComponentKind.LAMP -> BigDecimal("120")
                else -> null
            },
            voltage = if (kind == ComponentKind.VOLTAGE_SOURCE) BigDecimal("12") else null,
            current = if (kind == ComponentKind.CURRENT_SOURCE) BigDecimal("0.1") else null,
            capacitance = if (kind == ComponentKind.CAPACITOR) BigDecimal("0.0001") else null,
            inductance = if (kind == ComponentKind.INDUCTOR) BigDecimal("0.01") else null,
        )
        val added = state.circuit.withComponent(component)
        val routed = WireRouteMaintenance.rerouteAfterComponentAdded(state.circuit, added)
        return commit(state, routed, selection = CircuitSelection.Component(id))
    }

    /** Starts a drag without changing the document or its commit revision. */
    fun beginComponentDrag(state: CircuitEditorState, id: String): CircuitEditorState {
        if (state.circuit.component(id) == null) return state
        val continuing = state.action as? EditorAction.DraggingComponent
        return state.copy(
            action = EditorAction.DraggingComponent(id),
            dragOrigin = if (continuing?.componentId == id) state.dragOrigin ?: state.circuit else state.circuit,
        )
    }

    /**
     * Moves a component. With `record = false`, attached wires use cheap exact-
     * anchor orthogonal previews. The completed gesture reroutes with A* and
     * contributes exactly one undo entry.
     */
    fun moveComponent(
        state: CircuitEditorState,
        id: String,
        x: Double,
        y: Double,
        record: Boolean = true,
        snap: Boolean = true,
    ): CircuitEditorState {
        val component = state.circuit.component(id) ?: return state
        if (!x.isFinite() || !y.isFinite()) return state
        val targetX = if (snap) CircuitGeometry.snap(x) else x
        val targetY = if (snap) CircuitGeometry.snap(y) else y
        val moved = component.copy(x = targetX, y = targetY)

        val activeDrag = state.action as? EditorAction.DraggingComponent
        val origin = if (activeDrag?.componentId == id) state.dragOrigin ?: state.circuit else state.circuit

        if (!record) {
            val updated = state.circuit.copy(
                components = state.circuit.components.map { if (it.id == id) moved else it },
            )
            val preview = updated.copy(
                wires = updated.wires.map { wire ->
                    if (wire.from.componentId != id && wire.to.componentId != id) {
                        wire
                    } else {
                        val points = WireRouteMaintenance.temporaryRoute(wire, updated)
                        val mode = wire.route?.mode ?: WireRouteMode.AUTO
                        if (points != null && WireRouting.canReplaceRoute(updated, wire.id, points)) {
                            wire.copy(route = WireRoute(mode, points))
                        } else if (mode == WireRouteMode.AUTO) {
                            wire.copy(route = null)
                        } else {
                            wire
                        }
                    }
                },
            )
            return state.copy(
                circuit = preview,
                action = EditorAction.DraggingComponent(id),
                dragOrigin = origin,
            )
        }

        val updated = state.circuit.copy(
            components = state.circuit.components.map { if (it.id == id) moved else it },
        )
        val routed = if (moved == component && state.dragOrigin == null) {
            state.circuit
        } else {
            WireRouteMaintenance.rerouteAfterGeometryChange(origin, updated)
        }
        return commit(state, routed, baseline = origin)
    }

    fun updateComponentDrag(
        state: CircuitEditorState,
        id: String,
        x: Double,
        y: Double,
    ): CircuitEditorState = moveComponent(state, id, x, y, record = false, snap = false)

    fun endComponentDrag(
        state: CircuitEditorState,
        id: String,
        x: Double,
        y: Double,
    ): CircuitEditorState = moveComponent(state, id, x, y, record = true, snap = true)

    fun rotateComponent(state: CircuitEditorState, id: String): CircuitEditorState {
        val component = state.circuit.component(id) ?: return state
        if (!component.rotationDegrees.isFinite()) return state
        val turned = component.copy(
            rotationDegrees = normalizeDegrees(component.rotationDegrees + 45.0),
        )
        val updated = state.circuit.copy(
            components = state.circuit.components.map { if (it.id == id) turned else it },
        )
        val routed = WireRouteMaintenance.rerouteAfterGeometryChange(state.circuit, updated)
        return commit(state, routed)
    }

    fun deleteComponent(state: CircuitEditorState, id: String): CircuitEditorState {
        if (state.circuit.component(id) == null) return state
        return commit(state, state.circuit.withoutComponent(id), clearSelection = true)
    }

    fun deleteWire(state: CircuitEditorState, id: String): CircuitEditorState {
        if (state.circuit.wire(id) == null) return state
        return commit(state, state.circuit.withoutWire(id), clearSelection = true)
    }

    fun addWire(
        state: CircuitEditorState,
        from: TerminalRef,
        to: TerminalRef,
    ): CircuitEditorState {
        if (from == to || state.circuit.wires.size >= CircuitCodec.MAX_WIRES) return state
        if (CircuitGeometry.terminalPoint(state.circuit, from) == null ||
            CircuitGeometry.terminalPoint(state.circuit, to) == null
        ) {
            return state
        }
        if (state.circuit.wires.any {
                (it.from == from && it.to == to) || (it.from == to && it.to == from)
            }
        ) {
            return state
        }
        val wire = CircuitWire(nextId(state.circuit, "w"), from, to)
        val added = state.circuit.withWire(wire)
        val routed = WireRouteMaintenance.rerouteWire(added, wire.id)
        return commit(state, routed, selection = CircuitSelection.Wire(wire.id))
    }

    fun updateComponent(
        state: CircuitEditorState,
        id: String,
        change: (CircuitComponent) -> CircuitComponent,
    ): CircuitEditorState {
        val component = state.circuit.component(id) ?: return state
        val updated = change(component)
        if (updated.id != component.id || updated.kind != component.kind ||
            !updated.x.isFinite() || !updated.y.isFinite() || !updated.rotationDegrees.isFinite()
        ) {
            return state
        }
        val normalized = updated.copy(rotationDegrees = normalizeDegrees(updated.rotationDegrees))
        if (normalized == component) return state
        val changed = state.circuit.copy(
            components = state.circuit.components.map { if (it.id == id) normalized else it },
        )
        val routed = WireRouteMaintenance.rerouteAfterGeometryChange(state.circuit, changed)
        return commit(state, routed)
    }

    fun setWireRouteMode(
        state: CircuitEditorState,
        wireId: String,
        mode: WireRouteMode,
    ): CircuitEditorState {
        val wire = state.circuit.wire(wireId) ?: return state
        if (wire.route?.mode == mode) return state
        val changed = when (mode) {
            WireRouteMode.MANUAL -> WireRouteMaintenance.materializeManual(state.circuit, wireId)
            WireRouteMode.AUTO -> WireRouteMaintenance.rerouteWire(state.circuit, wireId)
        }
        if (changed == state.circuit) return state
        return commit(state, changed, selection = CircuitSelection.Wire(wireId))
    }

    /** Applies a full manual polyline while always rebuilding its exact terminal anchors. */
    fun updateWirePoints(
        state: CircuitEditorState,
        wireId: String,
        points: List<CircuitPoint>,
    ): CircuitEditorState {
        val wire = state.circuit.wire(wireId) ?: return state
        if (points.size !in 2..WireRouting.MAX_POINTS_PER_WIRE) return state
        val from = CircuitGeometry.terminalPoint(state.circuit, wire.from) ?: return state
        val to = CircuitGeometry.terminalPoint(state.circuit, wire.to) ?: return state
        val start = CircuitPoint(from.first, from.second)
        val end = CircuitPoint(to.first, to.second)
        val orthogonal = WirePathOrthogonalizer.orthogonalizeOrNull(
            listOf(start) + points.subList(1, points.size - 1) + end,
        ) ?: return state
        if (!WireRouting.canReplaceRoute(state.circuit, wireId, orthogonal)) return state
        val route = WireRoute(WireRouteMode.MANUAL, orthogonal)
        if (route == wire.route) return state
        val changed = state.circuit.copy(
            wires = state.circuit.wires.map { if (it.id == wireId) it.copy(route = route) else it },
        )
        return commit(state, changed, selection = CircuitSelection.Wire(wireId))
    }

    fun moveWaypoint(
        state: CircuitEditorState,
        wireId: String,
        pointIndex: Int,
        cursor: CircuitPoint,
        record: Boolean = true,
        snap: Boolean = true,
    ): CircuitEditorState {
        if (!cursor.x.isFinite() || !cursor.y.isFinite()) return state
        val working = if (state.circuit.wire(wireId)?.route?.mode == WireRouteMode.MANUAL) {
            state
        } else {
            state.copy(circuit = WireRouteMaintenance.materializeManual(state.circuit, wireId))
        }
        val wire = working.circuit.wire(wireId) ?: return state
        val current = WireRouteMaintenance.resolveWire(wire, working.circuit) ?: return state
        if (pointIndex !in 1 until current.lastIndex) return state
        val target = if (snap) {
            CircuitPoint(CircuitGeometry.snap(cursor.x), CircuitGeometry.snap(cursor.y))
        } else {
            cursor
        }
        val movedPoints = current.toMutableList().apply { this[pointIndex] = target }
        val orthogonal = WirePathOrthogonalizer.orthogonalizeOrNull(movedPoints) ?: return state
        if (!WireRouting.canReplaceRoute(state.circuit, wireId, orthogonal)) return state
        val changed = working.circuit.copy(
            wires = working.circuit.wires.map {
                if (it.id == wireId) it.copy(route = WireRoute(WireRouteMode.MANUAL, orthogonal)) else it
            },
        )
        if (!record) {
            return working.copy(
                circuit = changed,
                action = EditorAction.MovingWaypoint(wireId, pointIndex, target),
                dragOrigin = working.dragOrigin ?: state.dragOrigin ?: state.circuit,
            )
        }
        val origin = state.dragOrigin ?: working.dragOrigin ?: state.circuit
        return commit(working, changed, baseline = origin, selection = CircuitSelection.Wire(wireId))
    }

    fun addWaypoint(state: CircuitEditorState, wireId: String, point: CircuitPoint): CircuitEditorState {
        if (!WireRouting.isFinite(point)) return state
        val materialized = WireRouteMaintenance.materializeManual(state.circuit, wireId)
        val wire = materialized.wire(wireId) ?: return state
        val current = WireRouteMaintenance.resolveWire(wire, materialized) ?: return state
        if (current.size < 2) return state
        var nearestIndex = 0
        var nearestDistance = Double.POSITIVE_INFINITY
        for (index in 1 until current.size) {
            val distance = WireRouting.distanceToSegment(point, current[index - 1], current[index])
            if (distance < nearestDistance) {
                nearestDistance = distance
                nearestIndex = index - 1
            }
        }
        val snapped = CircuitPoint(CircuitGeometry.snap(point.x), CircuitGeometry.snap(point.y))
        val candidate = current.toMutableList().apply { add(nearestIndex + 1, snapped) }
        val orthogonal = WirePathOrthogonalizer.orthogonalizeOrNull(candidate) ?: return state
        if (!WireRouting.canReplaceRoute(state.circuit, wireId, orthogonal)) return state
        val changed = materialized.copy(
            wires = materialized.wires.map {
                if (it.id == wireId) it.copy(route = WireRoute(WireRouteMode.MANUAL, orthogonal)) else it
            },
        )
        if (changed == state.circuit) return state
        return commit(state, changed, selection = CircuitSelection.Wire(wireId))
    }

    fun removeWaypoint(state: CircuitEditorState, wireId: String, pointIndex: Int): CircuitEditorState {
        val materialized = WireRouteMaintenance.materializeManual(state.circuit, wireId)
        val wire = materialized.wire(wireId) ?: return state
        val current = WireRouteMaintenance.resolveWire(wire, materialized) ?: return state
        if (pointIndex !in 1 until current.lastIndex) return state
        val candidate = current.toMutableList().apply { removeAt(pointIndex) }
        val orthogonal = WirePathOrthogonalizer.orthogonalizeOrNull(candidate) ?: return state
        if (!WireRouting.canReplaceRoute(state.circuit, wireId, orthogonal)) return state
        val changed = materialized.copy(
            wires = materialized.wires.map {
                if (it.id == wireId) it.copy(route = WireRoute(WireRouteMode.MANUAL, orthogonal)) else it
            },
        )
        if (changed == state.circuit) return state
        return commit(state, changed, selection = CircuitSelection.Wire(wireId))
    }

    fun rerouteWire(
        state: CircuitEditorState,
        wireId: String,
        tieBreakVariant: Int = 0,
    ): CircuitEditorState {
        if (state.circuit.wire(wireId) == null) return state
        val changed = WireRouteMaintenance.rerouteWire(
            state.circuit,
            wireId,
            OrthogonalWireRouter.Options(tieBreakVariant = tieBreakVariant),
        )
        if (changed == state.circuit) return state
        return commit(state, changed, selection = CircuitSelection.Wire(wireId))
    }

    fun replaceCircuit(state: CircuitEditorState, circuit: Circuit): CircuitEditorState {
        if (circuit == state.circuit) return state
        return commit(state, circuit, clearSelection = true)
    }

    fun clear(state: CircuitEditorState): CircuitEditorState =
        if (state.circuit.isEmpty) {
            if (state.action == EditorAction.Idle && state.dragOrigin == null) state else cancelAction(state)
        } else {
            replaceCircuit(state, Circuit())
        }

    fun select(state: CircuitEditorState, selection: CircuitSelection?): CircuitEditorState {
        val valid = when (selection) {
            null -> null
            is CircuitSelection.Component -> selection.takeIf { state.circuit.component(it.id) != null }
            is CircuitSelection.Wire -> selection.takeIf { state.circuit.wire(it.id) != null }
        }
        return if (valid == state.selected) state else state.copy(selected = valid)
    }

    fun clearSelection(state: CircuitEditorState): CircuitEditorState =
        if (state.selected == null) state else state.copy(selected = null)

    /** Cancels transient interaction, reverting an uncommitted drag without creating history. */
    fun cancelAction(state: CircuitEditorState): CircuitEditorState = state.copy(
        circuit = state.dragOrigin ?: state.circuit,
        action = EditorAction.Idle,
        dragOrigin = null,
    )

    fun undo(state: CircuitEditorState): CircuitEditorState {
        val previous = state.undo.lastOrNull() ?: return state
        return state.copy(
            circuit = previous,
            undo = state.undo.dropLast(1),
            redo = (state.redo + state.circuit).takeLast(HISTORY_LIMIT),
            selected = null,
            action = EditorAction.Idle,
            dragOrigin = null,
            commitRevision = state.commitRevision + 1,
        )
    }

    fun redo(state: CircuitEditorState): CircuitEditorState {
        val next = state.redo.lastOrNull() ?: return state
        return state.copy(
            circuit = next,
            undo = (state.undo + state.circuit).takeLast(HISTORY_LIMIT),
            redo = state.redo.dropLast(1),
            selected = null,
            action = EditorAction.Idle,
            dragOrigin = null,
            commitRevision = state.commitRevision + 1,
        )
    }

    private fun normalizeDegrees(value: Double): Double =
        ((value % 360.0) + 360.0) % 360.0

    private fun commit(
        state: CircuitEditorState,
        circuit: Circuit,
        baseline: Circuit = state.circuit,
        selection: CircuitSelection? = state.selected,
        clearSelection: Boolean = false,
    ): CircuitEditorState {
        val changed = circuit != baseline
        val nextSelection = when {
            clearSelection -> null
            selection is CircuitSelection.Component && circuit.component(selection.id) == null -> null
            selection is CircuitSelection.Wire && circuit.wire(selection.id) == null -> null
            else -> selection
        }
        return state.copy(
            circuit = circuit,
            selected = nextSelection,
            action = EditorAction.Idle,
            dragOrigin = null,
            undo = if (changed) (state.undo + baseline).takeLast(HISTORY_LIMIT) else state.undo,
            redo = if (changed) emptyList() else state.redo,
            commitRevision = if (changed) state.commitRevision + 1 else state.commitRevision,
        )
    }
}
