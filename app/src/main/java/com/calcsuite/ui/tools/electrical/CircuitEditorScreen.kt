package com.calcsuite.ui.tools.electrical

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.CircuitEditor as EngineCircuitEditor
import com.calcsuite.engine.electrical.CircuitEditorState as EngineCircuitEditorState
import com.calcsuite.engine.electrical.CircuitSelection as EngineCircuitSelection
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.ComponentResult
import com.calcsuite.engine.electrical.EditorAction as EngineEditorAction
import com.calcsuite.engine.electrical.WireRouteMaintenance
import com.calcsuite.engine.electrical.WireRouteMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full-screen in-tool editor overlay. The parent route continues to hide the app dock. */
@Composable
fun CircuitEditorScreen(
    state: EngineCircuitEditorState,
    onState: (EngineCircuitEditorState) -> Unit,
    onClose: () -> Unit,
    results: Map<String, ComponentResult>,
    modifier: Modifier = Modifier,
) {
    var dialog by remember { mutableStateOf<EditorDialog?>(null) }
    var draggedKind by remember { mutableStateOf<ComponentKind?>(null) }
    var draggedAt by remember { mutableStateOf<Offset?>(null) }
    var canvasBounds by remember { mutableStateOf<Rect?>(null) }
    var fitRequest by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val latestState by rememberUpdatedState(state)
    val valueLabels = rememberCircuitValueLabels(state.circuit)
    val selectedComponent = (state.selected as? EngineCircuitSelection.Component)?.id?.let(state.circuit::component)
    val selectedWire = (state.selected as? EngineCircuitSelection.Wire)?.id?.let(state.circuit::wire)

    fun withLatestView(
        result: EngineCircuitEditorState,
        latest: EngineCircuitEditorState,
    ) = result.copy(
        viewCentreX = latest.viewCentreX,
        viewCentreY = latest.viewCentreY,
        zoom = latest.zoom,
        showValues = latest.showValues,
    )

    val closeEditor: () -> Unit = {
        if (state.action !is EngineEditorAction.Idle || state.dragOrigin != null) {
            onState(EngineCircuitEditor.cancelAction(state))
        }
        onClose()
    }

    BackHandler(enabled = true) {
        when {
            dialog != null -> dialog = null
            state.action !is EngineEditorAction.Idle || state.dragOrigin != null -> onState(EngineCircuitEditor.cancelAction(state))
            state.selected != null -> onState(state.copy(selected = null))
            else -> closeEditor()
        }
    }

    Surface(modifier.fillMaxSize().testTag("circuit_editor"), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(horizontal = 4.dp),
            ) {
                // 16-F11: below 400dp the five header actions squeeze the
                // title column (about 50dp on a 320dp phone, ellipsised at
                // font scale 1.3); stack undo/redo/fit on a second row.
                CircuitEditorHeader(
                    state = state,
                    twoRows = maxWidth < 400.dp,
                    onClose = closeEditor,
                    onUndo = { onState(EngineCircuitEditor.undo(state)) },
                    onRedo = { onState(EngineCircuitEditor.redo(state)) },
                    onFit = { fitRequest++ },
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                CircuitCanvas(
                    state = state,
                    onState = onState,
                    results = results,
                    valueLabels = valueLabels,
                    showValues = state.showValues,
                    onComponentPlaced = { id -> dialog = EditorDialog.Component(id) },
                    // Batch I/J: TalkBack activation opens the same editor dialog.
                    onEditComponent = { id -> dialog = EditorDialog.Component(id) },
                    onCanvasBounds = { canvasBounds = it },
                    fitRequest = fitRequest,
                )
            }

            // 16-F10: docked below the canvas (above the shelf) instead of
            // overlaying it, so the toolbar never covers the selected part
            // at the canvas bottom. It emits nothing with no selection.
            SelectionToolbar(
                selectedComponentId = selectedComponent?.id,
                selectedWireId = selectedWire?.id,
                onDelete = {
                    when (state.selected) {
                        is EngineCircuitSelection.Component -> onState(EngineCircuitEditor.deleteComponent(state, selectedComponent!!.id))
                        is EngineCircuitSelection.Wire -> onState(EngineCircuitEditor.deleteWire(state, selectedWire!!.id))
                        null -> Unit
                    }
                    dialog = null
                },
                onRotate = {
                    val component = selectedComponent
                    if (component != null) {
                        val base = state
                        scope.launch {
                            val result = withContext(Dispatchers.Default) {
                                EngineCircuitEditor.rotateComponent(base, component.id)
                            }
                            val latest = latestState
                            if (latest.commitRevision == base.commitRevision && latest.circuit == base.circuit) {
                                onState(withLatestView(result, latest))
                            }
                        }
                    }
                },
                onInfo = {
                    dialog = when {
                        selectedComponent != null -> EditorDialog.ComponentInfo(selectedComponent.kind)
                        selectedWire != null -> EditorDialog.WireInfo(selectedWire.id)
                        else -> null
                    }
                },
                onEdit = {
                    dialog = when {
                        selectedComponent != null -> EditorDialog.Component(selectedComponent.id)
                        selectedWire != null -> EditorDialog.Wire(selectedWire.id)
                        else -> null
                    }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(12.dp),
            )

            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                ComponentShelf(
                    onPick = { kind ->
                        draggedKind = null
                        draggedAt = null
                        onState(state.copy(selected = null, action = EngineEditorAction.Placing(kind)))
                    },
                    onDragStart = { kind, position ->
                        draggedKind = kind
                        draggedAt = position
                        onState(state.copy(action = EngineEditorAction.Idle))
                    },
                    onDrag = { _, position -> draggedAt = position },
                    onDragEnd = { kind, position ->
                        draggedKind = null
                        draggedAt = null
                        val bounds = canvasBounds
                        if (bounds != null && bounds.contains(position)) {
                            val local = position - bounds.topLeft
                            val worldX = state.viewCentreX + (local.x - bounds.width / 2f) * state.zoom
                            val worldY = state.viewCentreY - (local.y - bounds.height / 2f) * state.zoom
                            val base = state
                            scope.launch {
                                val result = withContext(Dispatchers.Default) {
                                    EngineCircuitEditor.addComponent(base, kind, worldX, worldY)
                                }
                                val latest = latestState
                                if (latest.commitRevision == base.commitRevision && latest.circuit == base.circuit) {
                                    val placed = withLatestView(result, latest)
                                    onState(placed)
                                    (placed.selected as? EngineCircuitSelection.Component)?.id?.let {
                                        dialog = EditorDialog.Component(it)
                                    }
                                }
                            }
                        } else {
                            // 16-F14: released outside the canvas used to
                            // discard the part silently; tap-to-place now
                            // (the next canvas tap places it), as if the
                            // shelf card had been tapped.
                            onState(state.copy(action = EngineEditorAction.Placing(kind)))
                        }
                    },
                    onDragCancel = {
                        draggedKind = null
                        draggedAt = null
                    },
                    onInfo = { kind -> dialog = EditorDialog.ComponentInfo(kind) },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                )
            }
        }

        val ghost = draggedKind
        val ghostPosition = draggedAt
        if (ghost != null && ghostPosition != null) {
            CircuitDragGhost(kind = ghost, position = ghostPosition)
        }
    }

    when (val currentDialog = dialog) {
        is EditorDialog.Component -> {
            val component = state.circuit.component(currentDialog.id)
            if (component != null) {
                ComponentEditorSheet(
                    component = component,
                    existingSameKindLabels = state.circuit.of(component.kind)
                        .filter { it.id != component.id }
                        .map { it.label },
                    result = results[component.id],
                    onApply = { updated ->
                        onState(EngineCircuitEditor.updateComponent(state, updated.id) { updated })
                        dialog = null
                    },
                    onDismiss = { dialog = null },
                )
            }
        }
        is EditorDialog.Wire -> {
            val wire = state.circuit.wire(currentDialog.id)
            if (wire != null) {
                WireEditorSheet(
                    wire = wire,
                    circuit = state.circuit,
                    onApply = { route, _ ->
                        // 16-F19: the sheet already computed this route off
                        // the main thread; apply it directly instead of
                        // routing a second time behind a staleness guard
                        // whose failure silently dropped the apply.
                        if (route == null) {
                            dialog = null
                        } else if (route.mode == WireRouteMode.MANUAL) {
                            onState(EngineCircuitEditor.updateWirePoints(state, wire.id, route.points))
                            dialog = null
                        } else {
                            val changed = state.circuit.copy(
                                wires = state.circuit.wires.map { existing ->
                                    if (existing.id == wire.id) existing.copy(route = route) else existing
                                },
                            )
                            onState(
                                EngineCircuitEditor.replaceCircuit(state, changed)
                                    .copy(selected = EngineCircuitSelection.Wire(wire.id)),
                            )
                            dialog = null
                        }
                    },
                    onDismiss = { dialog = null },
                )
            }
        }
        is EditorDialog.ComponentInfo -> {
            val result = selectedComponent?.takeIf { it.kind == currentDialog.kind }?.let { results[it.id] }
            ComponentInfoSheet(kind = currentDialog.kind, result = result, onDismiss = { dialog = null })
        }
        is EditorDialog.WireInfo -> {
            val wire = state.circuit.wire(currentDialog.id)
            if (wire != null) {
                WireInfoSheet(wire = wire, pointCount = WireRouteMaintenance.resolveWire(wire, state.circuit)?.size ?: 0, onDismiss = { dialog = null })
            }
        }
        null -> Unit
    }
}

/**
 * Editor header (16-F11). One row on wide screens; on narrow screens
 * ([twoRows]) undo/redo/fit drop to a second right-aligned row so the
 * title column keeps most of the width instead of ellipsising.
 */
@Composable
private fun CircuitEditorHeader(
    state: EngineCircuitEditorState,
    twoRows: Boolean,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFit: () -> Unit,
) {
    // RowScope receiver so Modifier.weight resolves at the call sites.
    val titleColumn: @Composable RowScope.() -> Unit = {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                stringResource(R.string.tools_electrical_editor_title),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.tools_electrical_static_dc_scope),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    fun backButton() {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back_cd))
        }
    }

    @Composable
    fun actionButtons() {
        IconButton(
            onClick = onUndo,
            enabled = state.undo.isNotEmpty(),
        ) {
            Icon(Icons.Filled.Undo, contentDescription = stringResource(R.string.tools_electrical_undo_cd))
        }
        IconButton(
            onClick = onRedo,
            enabled = state.redo.isNotEmpty(),
        ) {
            Icon(Icons.Filled.Redo, contentDescription = stringResource(R.string.tools_electrical_redo_cd))
        }
        IconButton(onClick = onFit) {
            Icon(Icons.Filled.CenterFocusStrong, contentDescription = stringResource(R.string.tools_electrical_fit_cd))
        }
    }

    if (!twoRows) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            backButton()
            titleColumn()
            actionButtons()
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.tools_electrical_done))
            }
        }
    } else {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                backButton()
                titleColumn()
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.tools_electrical_done))
                }
            }
            Row(Modifier.align(Alignment.End)) {
                actionButtons()
            }
        }
    }
}

private sealed interface EditorDialog {
    data class Component(val id: String) : EditorDialog
    data class Wire(val id: String) : EditorDialog
    data class ComponentInfo(val kind: ComponentKind) : EditorDialog
    data class WireInfo(val id: String) : EditorDialog
}

@Composable
private fun WireInfoSheet(wire: com.calcsuite.engine.electrical.CircuitWire, pointCount: Int, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_electrical_wire_info_title, wire.id)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tools_electrical_wire_endpoints, wire.from.toString(), wire.to.toString()))
                Text(stringResource(R.string.tools_electrical_wire_route_mode, (wire.route?.mode ?: WireRouteMode.AUTO).name))
                Text(stringResource(R.string.tools_electrical_wire_point_count, pointCount))
                Text(stringResource(R.string.tools_electrical_static_dc_scope), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.tools_electrical_close)) }
        },
    )
}

