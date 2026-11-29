package com.calcsuite.ui.tools.electrical

import androidx.compose.runtime.saveable.Saver
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitCodec
import com.calcsuite.engine.electrical.CircuitEditorState as EngineCircuitEditorState
import com.calcsuite.engine.electrical.CircuitSelection as EngineCircuitSelection
import com.calcsuite.engine.electrical.EditorAction as EngineEditorAction

/** Durable UI state around the electrical document. Pointer gestures and history are excluded. */
data class CircuitEditorSavedState(
    val editor: EngineCircuitEditorState = EngineCircuitEditorState(),
    val editorOpen: Boolean = false,
    val selectedTab: String = "BUILDER",
    /** False only before the first repository/handoff restore has completed. */
    val hasDocument: Boolean = false,
)

/** Saveable adapter for circuit v2, selection, viewport, values, overlay and tab. */
object CircuitEditorSaver {
    private const val VERSION = 1

    val saver = Saver<CircuitEditorSavedState, ArrayList<Any>>(
        save = { value ->
            arrayListOf(
                VERSION,
                CircuitCodec.encode(value.editor.circuit),
                when (val selection = value.editor.selected) {
                    is EngineCircuitSelection.Component -> "C"
                    is EngineCircuitSelection.Wire -> "W"
                    null -> ""
                },
                when (val selection = value.editor.selected) {
                    is EngineCircuitSelection.Component -> selection.id
                    is EngineCircuitSelection.Wire -> selection.id
                    null -> ""
                },
                value.editor.viewCentreX,
                value.editor.viewCentreY,
                value.editor.zoom,
                value.editor.showValues,
                value.editorOpen,
                value.selectedTab,
                value.hasDocument,
            )
        },
        restore = { saved ->
            if (saved.size != 11 || saved[0] != VERSION) {
                CircuitEditorSavedState()
            } else {
                val encoded = saved[1] as? String ?: ""
                val circuit = encoded.takeIf { it.isNotBlank() }?.let(CircuitCodec::decode)
                val kind = (saved[2] as? String).orEmpty()
                val id = (saved[3] as? String).orEmpty()
                val selection = when {
                    circuit == null -> null
                    kind == "C" && circuit.component(id) != null -> EngineCircuitSelection.Component(id)
                    kind == "W" && circuit.wire(id) != null -> EngineCircuitSelection.Wire(id)
                    else -> null
                }
                val centreX = (saved[4] as? Number)?.toDouble()?.takeIf(Double::isFinite) ?: 0.0
                val centreY = (saved[5] as? Number)?.toDouble()?.takeIf(Double::isFinite) ?: 0.0
                val zoom = (saved[6] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.5
                CircuitEditorSavedState(
                    editor = EngineCircuitEditorState(
                        circuit = circuit ?: Circuit(),
                        selected = selection,
                        action = EngineEditorAction.Idle,
                        viewCentreX = centreX,
                        viewCentreY = centreY,
                        zoom = zoom.coerceIn(0.03, 4.0),
                        showValues = saved[7] as? Boolean ?: false,
                    ),
                    editorOpen = saved[8] as? Boolean ?: false,
                    selectedTab = saved[9] as? String ?: "BUILDER",
                    hasDocument = circuit != null && (saved[10] as? Boolean ?: true),
                )
            }
        },
    )
}
