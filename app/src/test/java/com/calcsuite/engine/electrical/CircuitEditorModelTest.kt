package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CircuitEditorModelTest {
    private fun resistor(id: String, x: Double = 0.0, y: Double = 0.0) =
        CircuitComponent(id, ComponentKind.RESISTOR, id, x, y)

    private fun connectedState(): CircuitEditorState {
        var state = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.RESISTOR, -100.0, 0.0)
        state = CircuitEditor.addComponent(state, ComponentKind.RESISTOR, 200.0, 0.0)
        return CircuitEditor.addWire(state, TerminalRef("R1", 1), TerminalRef("R2", 0))
    }

    @Test fun selectionAndTransientActionsAreTypedAndDoNotCommitTheDocument() {
        val initial = CircuitEditorState()
        val selected = CircuitEditor.select(initial, CircuitSelection.Component("R1"))
        assertNull(selected.selected) // Invalid selections are discarded.
        assertEquals(0, selected.commitRevision)

        val wiring = initial.copy(
            action = EditorAction.Wiring(TerminalRef("R1", 0), CircuitPoint(10.0, 20.0), TerminalRef("R2", 0)),
        )
        assertEquals(EditorAction.Wiring(TerminalRef("R1", 0), CircuitPoint(10.0, 20.0), TerminalRef("R2", 0)), wiring.action)
        assertEquals(0, wiring.commitRevision)
    }

    @Test fun componentCommandsUseDefaultsTypedSelectionAndOneRevisionPerCommit() {
        val initial = CircuitEditorState()
        val capacitor = CircuitEditor.addComponent(initial, ComponentKind.CAPACITOR, 12.0, -7.0)
        assertEquals(BigDecimal("0.0001"), capacitor.selectedComponent!!.capacitance)
        assertEquals(CircuitSelection.Component("C1"), capacitor.selected)
        assertEquals(1, capacitor.commitRevision)
        assertEquals(1, capacitor.undo.size)

        val lamp = CircuitEditor.addComponent(capacitor, ComponentKind.LAMP, 20.0, 30.0)
        assertEquals(BigDecimal("120"), lamp.selectedComponent!!.resistance)
        assertEquals(2, lamp.commitRevision)
        assertSame(lamp, CircuitEditor.updateComponent(lamp, "LMP1") { it })
        assertSame(lamp, CircuitEditor.moveComponent(lamp, "LMP1", Double.NaN, 0.0))
    }

    @Test fun rotationAdvancesFortyFiveDegreesAndNormalizes() {
        var state = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.RESISTOR, 0.0, 0.0)
        state = CircuitEditor.updateComponent(state, "R1") { it.copy(rotationDegrees = 315.0) }
        val turned = CircuitEditor.rotateComponent(state, "R1")
        assertEquals(0.0, turned.selectedComponent!!.rotationDegrees, 0.0)
        assertEquals(45.0, CircuitEditor.rotateComponent(turned, "R1").selectedComponent!!.rotationDegrees, 0.0)
    }

    @Test fun dragFramesDoNotCommitAndReleaseCreatesOneHistoryEntry() {
        val initial = connectedState()
        val wire = initial.circuit.wires.single()
        val refs = wire.from to wire.to
        val revision = initial.commitRevision
        val history = initial.undo.size

        val dragging = CircuitEditor.updateComponentDrag(initial, "R1", -80.0, 13.0)
        assertEquals(revision, dragging.commitRevision)
        assertEquals(history, dragging.undo.size)
        assertEquals(EditorAction.DraggingComponent("R1"), dragging.action)
        assertNotNull(dragging.dragOrigin)
        val preview = WireRouteMaintenance.resolveWire(dragging.circuit.wires.single(), dragging.circuit)!!
        val anchor = CircuitGeometry.terminalPosition(dragging.circuit.component("R1")!!, 1)
        assertEquals(CircuitPoint(anchor.first, anchor.second), preview.first())
        assertTrue(WireRouting.isOrthogonal(preview))

        val released = CircuitEditor.endComponentDrag(dragging, "R1", -73.0, 13.0)
        assertEquals(revision + 1, released.commitRevision)
        assertEquals(history + 1, released.undo.size)
        assertEquals(-70.0, released.circuit.component("R1")!!.x, 0.0)
        assertEquals(10.0, released.circuit.component("R1")!!.y, 0.0)
        assertEquals(refs, released.circuit.wires.single().from to released.circuit.wires.single().to)
        assertEquals(EditorAction.Idle, released.action)
        assertNull(released.dragOrigin)
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(released.circuit, released.circuit.wires.single(), released.circuit.wires.single().route!!.points))
    }

    @Test fun cancellingADragRestoresTheOriginWithoutHistoryOrRevision() {
        val initial = connectedState()
        val dragging = CircuitEditor.updateComponentDrag(initial, "R1", 20.0, 30.0)
        val cancelled = CircuitEditor.cancelAction(dragging)
        assertEquals(initial.circuit, cancelled.circuit)
        assertEquals(initial.commitRevision, cancelled.commitRevision)
        assertEquals(initial.undo, cancelled.undo)
        assertEquals(EditorAction.Idle, cancelled.action)
        assertNull(cancelled.dragOrigin)
    }

    @Test fun moveAndRotationPreserveTerminalRefsAndProduceValidAutomaticRoutes() {
        val initial = connectedState()
        val refs = initial.circuit.wires.single().from to initial.circuit.wires.single().to
        val moved = CircuitEditor.moveComponent(initial, "R1", -130.0, 40.0)
        val rotated = CircuitEditor.rotateComponent(moved, "R1")
        assertEquals(refs, rotated.circuit.wires.single().from to rotated.circuit.wires.single().to)
        assertEquals(45.0, rotated.circuit.component("R1")!!.rotationDegrees, 0.0)
        val route = rotated.circuit.wires.single().route!!
        assertEquals(WireRouteMode.AUTO, route.mode)
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(rotated.circuit, rotated.circuit.wires.single(), route.points))
    }

    @Test fun deletingAComponentCascadesWiresInOneUndoableCommit() {
        val initial = connectedState()
        val deleted = CircuitEditor.deleteComponent(initial, "R1")
        assertTrue(deleted.circuit.wires.isEmpty())
        assertNull(deleted.circuit.component("R1"))
        assertNull(deleted.selected)
        assertEquals(initial.commitRevision + 1, deleted.commitRevision)
        assertEquals(initial.undo.size + 1, deleted.undo.size)

        val restored = CircuitEditor.undo(deleted)
        assertEquals(initial.circuit, restored.circuit)
        assertNull(restored.selected)
        assertEquals(EditorAction.Idle, restored.action)
        val redone = CircuitEditor.redo(restored)
        assertEquals(deleted.circuit, redone.circuit)
    }

    @Test fun wireDeleteAndManualEditingAffectOnlyThatWire() {
        val initial = connectedState()
        val manual = CircuitEditor.setWireRouteMode(initial, "w1", WireRouteMode.MANUAL)
        assertEquals(WireRouteMode.MANUAL, manual.circuit.wires.single().route!!.mode)
        val resolved = WireRouteMaintenance.resolveWire(manual.circuit.wires.single(), manual.circuit)!!
        val editedPoints = listOf(
            resolved.first(),
            CircuitPoint(0.0, 20.0),
            CircuitPoint(50.0, 50.0),
            resolved.last(),
        )
        val edited = CircuitEditor.updateWirePoints(manual, "w1", editedPoints)
        val route = edited.circuit.wires.single().route!!
        assertEquals(WireRouteMode.MANUAL, route.mode)
        assertTrue(WireRouting.isOrthogonal(route.points))
        assertEquals(resolved.first(), route.points.first())
        assertEquals(resolved.last(), route.points.last())

        val moved = CircuitEditor.moveComponent(edited, "R1", -120.0, 30.0)
        val movedRoute = moved.circuit.wires.single().route!!
        val from = CircuitGeometry.terminalPosition(moved.circuit.component("R1")!!, 1)
        assertEquals(CircuitPoint(from.first, from.second), movedRoute.points.first())
        assertTrue(WireRouting.isOrthogonal(movedRoute.points))

        val automatic = CircuitEditor.rerouteWire(moved, "w1")
        assertEquals(WireRouteMode.AUTO, automatic.circuit.wires.single().route!!.mode)
        val deleted = CircuitEditor.deleteWire(automatic, "w1")
        assertTrue(deleted.circuit.wires.isEmpty())
        assertEquals(2, deleted.circuit.components.size)
    }

    @Test fun waypointDragFramesCollapseIntoOneCommitAndAddRemoveStayOrthogonal() {
        val manual = CircuitEditor.setWireRouteMode(connectedState(), "w1", WireRouteMode.MANUAL)
        val added = CircuitEditor.addWaypoint(manual, "w1", CircuitPoint(0.0, 20.0))
        val points = WireRouteMaintenance.resolveWire(added.circuit.wires.single(), added.circuit)!!
        assertTrue(points.size > 2)
        assertTrue(WireRouting.isOrthogonal(points))

        val revision = added.commitRevision
        val history = added.undo.size
        val dragging = CircuitEditor.moveWaypoint(added, "w1", 1, CircuitPoint(23.0, 31.0), record = false, snap = false)
        assertEquals(revision, dragging.commitRevision)
        assertEquals(history, dragging.undo.size)
        assertTrue(dragging.action is EditorAction.MovingWaypoint)
        val released = CircuitEditor.moveWaypoint(dragging, "w1", 1, CircuitPoint(23.0, 31.0), record = true)
        assertEquals(revision + 1, released.commitRevision)
        assertEquals(history + 1, released.undo.size)
        assertEquals(EditorAction.Idle, released.action)

        val removed = CircuitEditor.removeWaypoint(released, "w1", 1)
        assertTrue(WireRouting.isOrthogonal(removed.circuit.wires.single().route!!.points))
    }

    @Test fun undoAndRedoClearSelectionAndTransientAction() {
        val initial = connectedState()
        val moved = CircuitEditor.moveComponent(initial, "R1", -120.0, 20.0)
        val active = moved.copy(action = EditorAction.Placing(ComponentKind.LAMP))
        val undone = CircuitEditor.undo(active)
        assertNull(undone.selected)
        assertEquals(EditorAction.Idle, undone.action)
        val redone = CircuitEditor.redo(undone)
        assertEquals(moved.circuit, redone.circuit)
        assertNull(redone.selected)
        assertEquals(EditorAction.Idle, redone.action)
    }

    @Test fun duplicateSelfAndBrokenWiresAreRejectedWithoutACommit() {
        val initial = connectedState()
        assertSame(initial, CircuitEditor.addWire(initial, TerminalRef("R1", 1), TerminalRef("R2", 0)))
        assertSame(initial, CircuitEditor.addWire(initial, TerminalRef("R2", 0), TerminalRef("R1", 1)))
        assertSame(initial, CircuitEditor.addWire(initial, TerminalRef("R1", 0), TerminalRef("R1", 0)))
        assertSame(initial, CircuitEditor.addWire(initial, TerminalRef("missing", 0), TerminalRef("R2", 0)))
        assertSame(initial, CircuitEditor.deleteWire(initial, "missing"))
        assertSame(initial, CircuitEditor.deleteComponent(initial, "missing"))
    }

    @Test fun blockedAutomaticWireCreationKeepsTopologyButLeavesTheRouteUnresolved() {
        val initial = CircuitEditorState(
            circuit = Circuit(
                components = listOf(resistor("R1"), resistor("R2", 200.0), resistor("R3", -45.0)),
            ),
        )
        val added = CircuitEditor.addWire(initial, TerminalRef("R1", 0), TerminalRef("R2", 0))
        assertEquals(1, added.circuit.wires.size)
        assertNull(added.circuit.wires.single().route)
        assertEquals(CircuitSelection.Wire("w1"), added.selected)
        assertEquals(1, added.commitRevision)
    }

    @Test fun componentWireAndPerWirePointCapsRejectMutation() {
        val fullComponents = CircuitEditorState(
            circuit = Circuit((0 until CircuitCodec.MAX_COMPONENTS).map { resistor("R$it") }),
        )
        assertSame(fullComponents, CircuitEditor.addComponent(fullComponents, ComponentKind.RESISTOR, 0.0, 0.0))

        val base = connectedState()
        val fullWires = base.copy(
            circuit = base.circuit.copy(
                wires = (0 until CircuitCodec.MAX_WIRES).map { CircuitWire("w$it", TerminalRef("R1", 0), TerminalRef("R2", 1)) },
            ),
        )
        assertSame(fullWires, CircuitEditor.addWire(fullWires, TerminalRef("R1", 0), TerminalRef("R2", 1)))

        val manual = CircuitEditor.setWireRouteMode(base, "w1", WireRouteMode.MANUAL)
        val tooMany = (0 until 65).map { CircuitPoint(it.toDouble(), 0.0) }
        assertSame(manual, CircuitEditor.updateWirePoints(manual, "w1", tooMany))
    }

    @Test fun totalRoutePointCapRejectsWaypointEditsWithoutMutation() {
        val longRoute = WireRoute(WireRouteMode.MANUAL, (0 until 64).map { CircuitPoint(it.toDouble(), 0.0) })
        val wires = (0 until 124).map { CircuitWire("manual$it", TerminalRef("R1", 1), TerminalRef("R2", 0), longRoute) } +
            CircuitWire("automatic", TerminalRef("R1", 1), TerminalRef("R2", 0), WireRoute(WireRouteMode.AUTO, listOf(CircuitPoint(-55.0, 0.0), CircuitPoint(155.0, 0.0)))) +
            CircuitWire("extra", TerminalRef("R1", 0), TerminalRef("R2", 1), WireRoute(WireRouteMode.MANUAL, listOf(CircuitPoint(-145.0, 0.0), CircuitPoint(245.0, 0.0))))
        val state = CircuitEditorState(Circuit(listOf(resistor("R1", -100.0), resistor("R2", 200.0)), wires))
        assertEquals(7_940, WireRouting.totalRoutePoints(state.circuit))

        // 64 distinct points with strictly alternating vertical/horizontal
        // segments, so orthogonalization cannot simplify any bend away.
        val candidate = mutableListOf(CircuitPoint(-55.0, 0.0))
        var x = -55.0
        var y = 0.0
        repeat(31) { index ->
            y = if (y == 0.0) 10.0 else 0.0
            candidate.add(CircuitPoint(x, y))
            x += if (index < 26) 10.0 else -10.0
            candidate.add(CircuitPoint(x, y))
        }
        candidate.add(CircuitPoint(x, 0.0))
        assertEquals(64, candidate.size)
        assertEquals(CircuitPoint(155.0, 0.0), candidate.last())
        assertEquals(candidate, WirePathOrthogonalizer.orthogonalizeOrNull(candidate))
        assertFalse(WireRouting.canReplaceRoute(state.circuit, "automatic", candidate))
        assertSame(state, CircuitEditor.updateWirePoints(state, "automatic", candidate))
    }

    @Test fun replaceAndClearAreSingleCommittedChanges() {
        val initial = connectedState()
        val replacement = Circuit(components = listOf(resistor("R9", 10.0, 10.0)))
        val replaced = CircuitEditor.replaceCircuit(initial, replacement)
        assertEquals(initial.commitRevision + 1, replaced.commitRevision)
        assertEquals(initial.undo.size + 1, replaced.undo.size)
        assertNull(replaced.selected)
        val cleared = CircuitEditor.clear(replaced)
        assertTrue(cleared.circuit.isEmpty)
        assertEquals(replaced.commitRevision + 1, cleared.commitRevision)
        assertSame(cleared, CircuitEditor.clear(cleared))
        assertFalse(cleared.redo.isNotEmpty())
    }
}
