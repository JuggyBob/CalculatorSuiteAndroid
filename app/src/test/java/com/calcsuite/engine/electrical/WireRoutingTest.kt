package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WireRoutingTest {

    private fun resistor(
        id: String,
        x: Double = 0.0,
        y: Double = 0.0,
        rotationDegrees: Double = 0.0,
    ) = CircuitComponent(
        id = id,
        kind = ComponentKind.RESISTOR,
        label = id,
        x = x,
        y = y,
        rotationDegrees = rotationDegrees,
    )

    private fun circuit() = Circuit(
        components = listOf(resistor("R1"), resistor("R2", 200.0)),
        wires = listOf(CircuitWire("w1", TerminalRef("R1", 1), TerminalRef("R2", 0))),
    )

    @Test fun alignedLegacyWireResolvesToAStraightExactAnchorRoute() {
        val circuit = circuit()
        val expected = listOf(CircuitPoint(45.0, 0.0), CircuitPoint(155.0, 0.0))
        assertEquals(expected, WireRouteMaintenance.resolveWire(circuit.wires.single(), circuit))
    }

    @Test fun diagonalLegacyWireResolvesToAnOrthogonalMidpointDogleg() {
        val circuit = circuit().copy(
            components = listOf(resistor("R1"), resistor("R2", 200.0).copy(y = 80.0)),
        )
        val points = WireRouteMaintenance.resolveWire(circuit.wires.single(), circuit)!!
        assertEquals(CircuitPoint(45.0, 0.0), points.first())
        assertEquals(CircuitPoint(155.0, 80.0), points.last())
        assertTrue(WireRouting.isOrthogonal(points))
        assertEquals(4, points.size)
    }

    @Test fun aValidStoredAutomaticRouteIsReused() {
        val circuit = circuit()
        val points = listOf(CircuitPoint(45.0, 0.0), CircuitPoint(100.0, 0.0), CircuitPoint(155.0, 0.0))
        val wire = circuit.wires.single().copy(route = WireRoute(WireRouteMode.AUTO, points))
        assertSame(points, WireRouteResolver.resolveWire(wire, circuit))
    }

    @Test fun aStaleStoredAutomaticRouteIsRecomputedFromCurrentAnchors() {
        val circuit = circuit()
        val stale = WireRoute(
            WireRouteMode.AUTO,
            listOf(CircuitPoint(-100.0, 0.0), CircuitPoint(100.0, 0.0)),
        )
        val wire = circuit.wires.single().copy(route = stale)
        val points = WireRouteResolver.resolveWire(wire, circuit)!!
        assertEquals(CircuitPoint(45.0, 0.0), points.first())
        assertEquals(CircuitPoint(155.0, 0.0), points.last())
        assertFalse(points == stale.points)
    }

    @Test fun manualRoutesRebuildExactAnchorsAndOrthogonalizeInteriorBends() {
        val first = resistor("R1", rotationDegrees = 45.0)
        val second = resistor("R2", 200.0)
        val circuit = Circuit(
            components = listOf(first, second),
            wires = listOf(
                CircuitWire(
                    "w1",
                    TerminalRef("R1", 1),
                    TerminalRef("R2", 0),
                    WireRoute(
                        WireRouteMode.MANUAL,
                        listOf(
                            CircuitPoint(-999.0, -999.0),
                            CircuitPoint(80.0, 20.0),
                            CircuitPoint(120.0, 50.0),
                            CircuitPoint(888.0, 888.0),
                        ),
                    ),
                ),
            ),
        )
        val points = WireRouteResolver.resolveWire(circuit.wires.single(), circuit)!!
        val from = CircuitGeometry.terminalPosition(first, 1)
        val to = CircuitGeometry.terminalPosition(second, 0)
        assertEquals(CircuitPoint(from.first, from.second), points.first())
        assertEquals(CircuitPoint(to.first, to.second), points.last())
        assertTrue(WireRouting.isOrthogonal(points))
    }

    @Test fun orthogonalizationUsesThePreviousDirectionAndRemovesCollinearPoints() {
        val points = WirePathOrthogonalizer.orthogonalize(
            listOf(
                CircuitPoint(0.0, 0.0),
                CircuitPoint(0.0, 10.0),
                CircuitPoint(20.0, 30.0),
                CircuitPoint(40.0, 30.0),
                CircuitPoint(40.0, 30.0),
            ),
        )
        assertEquals(
            listOf(CircuitPoint(0.0, 0.0), CircuitPoint(0.0, 30.0), CircuitPoint(40.0, 30.0)),
            points,
        )
    }

    @Test fun orthogonalizationEnforcesThePointLimitWithoutMutatingInput() {
        val input = (0 until 65).map {
            CircuitPoint(((it + 1) / 2).toDouble(), (it / 2).toDouble())
        }
        assertNull(WirePathOrthogonalizer.orthogonalizeOrNull(input))
        try {
            WirePathOrthogonalizer.orthogonalize(input)
            throw AssertionError("expected an over-limit route to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
        assertEquals(65, input.size)
    }

    @Test fun segmentAndPolylineDistancesAreEuclideanAndChooseTheNearestSegment() {
        val start = CircuitPoint(0.0, 0.0)
        val end = CircuitPoint(10.0, 10.0)
        assertEquals(5.0 / Math.sqrt(2.0), distanceToSegment(CircuitPoint(5.0, 0.0), start, end), 1e-9)
        val points = listOf(CircuitPoint(0.0, 0.0), CircuitPoint(10.0, 0.0), CircuitPoint(10.0, 10.0))
        assertEquals(2.0, distanceToPolyline(CircuitPoint(12.0, 5.0), points), 1e-9)
        assertEquals(
            0.0,
            segmentDistance(
                CircuitPoint(0.0, 0.0),
                CircuitPoint(10.0, 10.0),
                CircuitPoint(0.0, 10.0),
                CircuitPoint(10.0, 0.0),
            ),
            0.0,
        )
    }

    @Test fun routeAllAutomaticLeavesManualRoutesAlone() {
        val circuit = circuit()
        val manualPoints = listOf(CircuitPoint(45.0, 0.0), CircuitPoint(100.0, 20.0), CircuitPoint(155.0, 0.0))
        val manual = circuit.wires.single().copy(
            id = "manual",
            route = WireRoute(WireRouteMode.MANUAL, manualPoints),
        )
        val input = circuit.copy(wires = listOf(circuit.wires.single(), manual))
        val routed = WireRouteMaintenance.routeAllAutomatic(input)
        assertEquals(WireRouteMode.AUTO, routed.wires[0].route!!.mode)
        assertSame(manual, routed.wires[1])
    }

    @Test fun attachedMaintenancePreservesManualModeAndUpdatesAnchors() {
        val old = circuit()
        val moved = old.copy(
            components = old.components.map {
                if (it.id == "R1") it.copy(x = 20.0, rotationDegrees = 45.0) else it
            },
            wires = listOf(
                old.wires.single().copy(
                    route = WireRoute(
                        WireRouteMode.MANUAL,
                        listOf(CircuitPoint(45.0, 0.0), CircuitPoint(100.0, 20.0), CircuitPoint(155.0, 0.0)),
                    ),
                ),
            ),
        )
        val rerouted = WireRouteMaintenance.rerouteAfterGeometryChange(old, moved)
        val route = rerouted.wires.single().route!!
        assertEquals(WireRouteMode.MANUAL, route.mode)
        val from = CircuitGeometry.terminalPosition(moved.component("R1")!!, 1)
        assertEquals(CircuitPoint(from.first, from.second), route.points.first())
        assertTrue(WireRouting.isOrthogonal(route.points))
    }

    @Test fun propertyOnlyChangesDoNotRerouteWires() {
        val old = circuit()
        val changed = old.copy(
            components = old.components.map {
                if (it.id == "R1") it.copy(resistance = java.math.BigDecimal("220")) else it
            },
        )
        assertSame(changed, WireRouteMaintenance.rerouteAfterGeometryChange(old, changed))
    }

    @Test fun addingAComponentThatIntersectsAnAutomaticPathSchedulesAReroute() {
        val old = Circuit(
            components = listOf(resistor("R1", -100.0), resistor("R2", 300.0)),
            wires = listOf(CircuitWire("w1", TerminalRef("R1", 1), TerminalRef("R2", 0))),
        )
        val oldPoints = WireRouteMaintenance.resolveWire(old.wires.single(), old)!!
        val added = old.withComponent(resistor("R3", 100.0))
        val rerouted = WireRouteMaintenance.rerouteAfterComponentAdded(old, added)
        assertNotNull(rerouted.wires.single().route)
        assertFalse(rerouted.wires.single().route!!.points == oldPoints)
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(rerouted, rerouted.wires.single(), rerouted.wires.single().route!!.points))
    }

    @Test fun brokenEndpointReferencesDoNotResolve() {
        val circuit = circuit()
        val broken = circuit.wires.single().copy(from = TerminalRef("missing", 0))
        assertNull(WireRouteResolver.resolveWire(broken, circuit))
        assertTrue(WireRouteResolver.resolveAll(circuit.copy(wires = listOf(broken))).isEmpty())
    }

    @Test fun storedAutomaticRoutesThatCrossAComponentAreRecomputed() {
        val components = listOf(resistor("R1", -100.0), resistor("R2", 300.0), resistor("R3", 100.0))
        val stale = WireRoute(
            WireRouteMode.AUTO,
            listOf(CircuitPoint(-55.0, 0.0), CircuitPoint(255.0, 0.0)),
        )
        val wire = CircuitWire("w1", TerminalRef("R1", 1), TerminalRef("R2", 0), stale)
        val circuit = Circuit(components, listOf(wire))
        val points = WireRouteResolver.resolveWire(wire, circuit)!!
        assertFalse(points == stale.points)
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(circuit, wire, points))
    }

    @Test fun movingAComponentIntoANonAttachedAutomaticPathSchedulesAReroute() {
        val old = Circuit(
            components = listOf(resistor("R1", -200.0, 100.0), resistor("R2", 200.0, 100.0), resistor("R3", 0.0, 300.0)),
            wires = listOf(CircuitWire("w1", TerminalRef("R1", 1), TerminalRef("R2", 0))),
        )
        val moved = old.copy(
            components = old.components.map { if (it.id == "R3") it.copy(y = 100.0) else it },
        )
        val rerouted = WireRouteMaintenance.rerouteAfterGeometryChange(old, moved)
        assertNotNull(rerouted.wires.single().route)
        assertFalse(rerouted.wires.single().route!!.points == WireRouteMaintenance.resolveWire(old.wires.single(), old))
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(rerouted, rerouted.wires.single(), rerouted.wires.single().route!!.points))
    }

    @Test fun temporaryDragRoutesKeepExactRotatedAnchorsWithoutRunningAStar() {
        val first = resistor("R1", rotationDegrees = 45.0)
        val circuit = Circuit(
            components = listOf(first, resistor("R2", 200.0, 80.0)),
            wires = listOf(CircuitWire("w1", TerminalRef("R1", 1), TerminalRef("R2", 0))),
        )
        val points = WireRouteMaintenance.temporaryRoute(circuit.wires.single(), circuit)!!
        val from = CircuitGeometry.terminalPosition(first, 1)
        assertEquals(CircuitPoint(from.first, from.second), points.first())
        assertEquals(CircuitPoint(155.0, 80.0), points.last())
        assertTrue(WireRouting.isOrthogonal(points))
    }

    @Test fun blockedAutomaticResolutionReturnsNullRatherThanCrossingABody() {
        val circuit = Circuit(
            components = listOf(resistor("R1"), resistor("R2", 200.0), resistor("R3", -45.0)),
            wires = listOf(CircuitWire("w1", TerminalRef("R1", 0), TerminalRef("R2", 0))),
        )
        assertNull(WireRouteMaintenance.resolveWire(circuit.wires.single(), circuit))
    }

    @Test fun segmentDistanceHandlesDisjointAndDegenerateSegments() {
        assertEquals(
            Math.sqrt(125.0),
            segmentDistance(
                CircuitPoint(0.0, 0.0),
                CircuitPoint(10.0, 0.0),
                CircuitPoint(20.0, 5.0),
                CircuitPoint(20.0, 10.0),
            ),
            1e-9,
        )
        assertEquals(
            4.0,
            segmentDistance(CircuitPoint(3.0, 4.0), CircuitPoint(3.0, 4.0), CircuitPoint(0.0, 0.0), CircuitPoint(10.0, 0.0)),
            1e-9,
        )
    }

    @Test fun totalRoutePointBudgetRejectsOnlyTheOverBudgetReplacement() {
        val longRoute = WireRoute(
            WireRouteMode.MANUAL,
            (0 until 64).map { CircuitPoint(it.toDouble(), 0.0) },
        )
        val wires = (0 until 124).map { CircuitWire("manual$it", TerminalRef("R1", 1), TerminalRef("R2", 0), longRoute) } +
            CircuitWire("automatic", TerminalRef("R1", 1), TerminalRef("R2", 0), WireRoute(WireRouteMode.AUTO, listOf(CircuitPoint(45.0, 0.0), CircuitPoint(155.0, 0.0)))) +
            CircuitWire("extra", TerminalRef("R1", 0), TerminalRef("R2", 1), WireRoute(WireRouteMode.MANUAL, listOf(CircuitPoint(-45.0, 0.0), CircuitPoint(245.0, 0.0))))
        val circuit = circuit().copy(wires = wires)
        assertEquals(7_940, WireRouting.totalRoutePoints(circuit))
        assertFalse(WireRouting.canReplaceRoute(circuit, "automatic", longRoute.points))
        assertTrue(WireRouting.canReplaceRoute(circuit, "manual0", longRoute.points))
    }
}
