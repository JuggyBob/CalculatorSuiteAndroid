package com.calcsuite.ui.tools.electrical

import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitEditor as EngineCircuitEditor
import com.calcsuite.engine.electrical.CircuitEditorState as EngineCircuitEditorState
import com.calcsuite.engine.electrical.CircuitPoint
import com.calcsuite.engine.electrical.CircuitSelection
import com.calcsuite.engine.electrical.CircuitWire
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.EditorAction as EngineEditorAction
import com.calcsuite.engine.electrical.TerminalRef
import com.calcsuite.engine.electrical.WireRouteMode

/**
 * Legacy UI projection retained while the Phase 4 canvas/screens still use
 * string component selections and cursor X/Y wiring actions. All mutation and
 * history rules live in the pure engine model.
 */
sealed interface EditorAction {
    data object Idle : EditorAction
    data class Dragging(val componentId: String) : EditorAction
    data class Wiring(val from: TerminalRef, val to: Double, val toY: Double) : EditorAction
    data class Placing(val kind: ComponentKind) : EditorAction

    /** 16-F21: was mapped to Idle on the way back, losing the drag. */
    data class MovingWaypoint(val wireId: String, val pointIndex: Int, val cursorX: Double, val cursorY: Double) : EditorAction
}

/** Compatibility snapshot for existing electrical UI call sites. */
data class CircuitEditorState(
    val circuit: Circuit = Circuit(),
    val selected: String? = null,
    val action: EditorAction = EditorAction.Idle,
    val viewCentreX: Double = 0.0,
    val viewCentreY: Double = 0.0,
    val zoom: Double = 0.5,
    val showValues: Boolean = false,
    val undo: List<Circuit> = emptyList(),
    val redo: List<Circuit> = emptyList(),
    val commitRevision: Int = 0,
    val dragOrigin: Circuit? = null,
) {
    val selectedComponent: CircuitComponent? get() = selected?.let { circuit.component(it) }
    val placing: ComponentKind? get() = (action as? EditorAction.Placing)?.kind

    internal fun toEngine(): EngineCircuitEditorState = EngineCircuitEditorState(
        circuit = circuit,
        selected = selected?.let { id ->
            when {
                circuit.component(id) != null -> CircuitSelection.Component(id)
                circuit.wire(id) != null -> CircuitSelection.Wire(id)
                else -> null
            }
        },
        action = when (val current = action) {
            EditorAction.Idle -> EngineEditorAction.Idle
            is EditorAction.Dragging -> EngineEditorAction.DraggingComponent(current.componentId)
            is EditorAction.Placing -> EngineEditorAction.Placing(current.kind)
            is EditorAction.Wiring -> EngineEditorAction.Wiring(
                from = current.from,
                cursor = CircuitPoint(current.to, current.toY),
                candidate = null,
            )
            is EditorAction.MovingWaypoint -> EngineEditorAction.MovingWaypoint(
                wireId = current.wireId,
                pointIndex = current.pointIndex,
                cursor = CircuitPoint(current.cursorX, current.cursorY),
            )
        },
        viewCentreX = viewCentreX,
        viewCentreY = viewCentreY,
        zoom = zoom,
        showValues = showValues,
        undo = undo,
        redo = redo,
        commitRevision = commitRevision,
        dragOrigin = dragOrigin,
    )
}

private fun EngineCircuitEditorState.toLegacy(): CircuitEditorState = CircuitEditorState(
    circuit = circuit,
    // 16-F21: wire selections used to map to null here, so a wire
    // selection through this facade silently vanished.
    selected = when (val current = selected) {
        is CircuitSelection.Component -> current.id
        is CircuitSelection.Wire -> current.id
        else -> null
    },
    action = when (val current = action) {
        EngineEditorAction.Idle -> EditorAction.Idle
        is EngineEditorAction.DraggingComponent -> EditorAction.Dragging(current.componentId)
        is EngineEditorAction.Placing -> EditorAction.Placing(current.kind)
        is EngineEditorAction.Wiring -> EditorAction.Wiring(current.from, current.cursor.x, current.cursor.y)
        is EngineEditorAction.MovingWaypoint -> EditorAction.MovingWaypoint(
            current.wireId,
            current.pointIndex,
            current.cursor.x,
            current.cursor.y,
        )
    },
    viewCentreX = viewCentreX,
    viewCentreY = viewCentreY,
    zoom = zoom,
    showValues = showValues,
    undo = undo,
    redo = redo,
    commitRevision = commitRevision,
    dragOrigin = dragOrigin,
)

/** Delegating compatibility facade over the engine editor commands. */
object CircuitEditor {
    fun nextId(circuit: Circuit, prefix: String): String = EngineCircuitEditor.nextId(circuit, prefix)

    fun addComponent(state: CircuitEditorState, kind: ComponentKind, x: Double, y: Double): CircuitEditorState =
        EngineCircuitEditor.addComponent(state.toEngine(), kind, x, y).toLegacy()

    fun moveComponent(
        state: CircuitEditorState,
        id: String,
        x: Double,
        y: Double,
        record: Boolean,
        snap: Boolean = true,
    ): CircuitEditorState = EngineCircuitEditor.moveComponent(state.toEngine(), id, x, y, record, snap).toLegacy()

    fun rotateComponent(state: CircuitEditorState, id: String): CircuitEditorState =
        EngineCircuitEditor.rotateComponent(state.toEngine(), id).toLegacy()

    fun deleteComponent(state: CircuitEditorState, id: String): CircuitEditorState =
        EngineCircuitEditor.deleteComponent(state.toEngine(), id).toLegacy()

    fun deleteWire(state: CircuitEditorState, id: String): CircuitEditorState =
        EngineCircuitEditor.deleteWire(state.toEngine(), id).toLegacy()

    fun addWire(state: CircuitEditorState, from: TerminalRef, to: TerminalRef): CircuitEditorState =
        EngineCircuitEditor.addWire(state.toEngine(), from, to).toLegacy()

    fun updateComponent(
        state: CircuitEditorState,
        id: String,
        change: (CircuitComponent) -> CircuitComponent,
    ): CircuitEditorState = EngineCircuitEditor.updateComponent(state.toEngine(), id, change).toLegacy()

    fun undo(state: CircuitEditorState): CircuitEditorState =
        EngineCircuitEditor.undo(state.toEngine()).toLegacy()

    fun redo(state: CircuitEditorState): CircuitEditorState =
        EngineCircuitEditor.redo(state.toEngine()).toLegacy()

    fun clear(state: CircuitEditorState): CircuitEditorState =
        EngineCircuitEditor.clear(state.toEngine()).toLegacy()

    fun replaceCircuit(state: CircuitEditorState, circuit: Circuit): CircuitEditorState =
        EngineCircuitEditor.replaceCircuit(state.toEngine(), circuit).toLegacy()

    fun setWireRouteMode(state: CircuitEditorState, id: String, mode: WireRouteMode): CircuitEditorState =
        EngineCircuitEditor.setWireRouteMode(state.toEngine(), id, mode).toLegacy()

    fun rerouteWire(state: CircuitEditorState, id: String): CircuitEditorState =
        EngineCircuitEditor.rerouteWire(state.toEngine(), id).toLegacy()
}
