package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrthogonalWireRouterTest {
    private fun resistor(
        id: String,
        x: Double = 0.0,
        y: Double = 0.0,
        rotationDegrees: Double = 0.0,
    ) = CircuitComponent(id, ComponentKind.RESISTOR, id, x, y, rotationDegrees)

    private fun circuit(vararg components: CircuitComponent) = Circuit(components.toList())

    private fun route(
        circuit: Circuit,
        from: TerminalRef = TerminalRef("R1", 1),
        to: TerminalRef = TerminalRef("R2", 0),
        options: OrthogonalWireRouter.Options = OrthogonalWireRouter.Options(),
    ): WireRoute? = OrthogonalWireRouter.route(circuit, from, to, options)

    private fun assertAvoidsOtherComponents(circuit: Circuit, wire: CircuitWire, points: List<CircuitPoint>) {
        assertTrue(points.zipWithNext().none { it.first == it.second })
        assertTrue(WireRouting.isOrthogonal(points))
        for (component in circuit.components) {
            if (component.id == wire.from.componentId || component.id == wire.to.componentId) continue
            val bounds = CircuitGeometry.componentBounds(component)
            // Shrink infinitesimally so a route exactly on a clearance channel
            // is accepted while any positive-area crossing is rejected.
            val interior = doubleArrayOf(
                bounds[0] + WireRouting.ROUTE_CLEARANCE + 1e-6,
                bounds[1] + WireRouting.ROUTE_CLEARANCE + 1e-6,
                bounds[2] - WireRouting.ROUTE_CLEARANCE - 1e-6,
                bounds[3] - WireRouting.ROUTE_CLEARANCE - 1e-6,
            )
            assertFalse("${component.id} was crossed", WireRouting.polylineIntersectsBounds(points, interior))
        }
    }

    @Test fun alignedTerminalsProduceOneStraightExactAnchorSegment() {
        val circuit = circuit(resistor("R1"), resistor("R2", 200.0))
        val result = route(circuit)!!
        assertEquals(WireRouteMode.AUTO, result.mode)
        assertEquals(listOf(CircuitPoint(45.0, 0.0), CircuitPoint(155.0, 0.0)), result.points)
    }

    @Test fun anInterveningComponentIsAvoidedWithClearance() {
        val circuit = circuit(resistor("R1", -100.0), resistor("R2", 300.0), resistor("R3", 100.0))
        val result = route(circuit)!!
        val wire = CircuitWire("w", TerminalRef("R1", 1), TerminalRef("R2", 0))
        assertAvoidsOtherComponents(circuit, wire, result.points)
        assertTrue(result.points.size > 2)
    }

    @Test fun multipleObstaclesAndFortyFiveDegreeAabbsAreAvoided() {
        val circuit = circuit(
            resistor("R1", -100.0),
            resistor("R2", 600.0),
            resistor("R3", 100.0, 0.0, 45.0),
            resistor("R4", 250.0, -20.0, 45.0),
            resistor("R5", 400.0, 20.0, 45.0),
        )
        val result = route(circuit)!!
        assertAvoidsOtherComponents(circuit, CircuitWire("w", TerminalRef("R1", 1), TerminalRef("R2", 0)), result.points)
    }

    @Test fun ownerIntersectionIsLimitedToTheTerminalEscapeStub() {
        val first = resistor("R1", rotationDegrees = 45.0)
        val circuit = circuit(first, resistor("R2", 300.0))
        val wire = CircuitWire("w", TerminalRef("R1", 1), TerminalRef("R2", 0))
        val result = route(circuit)!!
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(circuit, wire, result.points))
        val anchor = CircuitGeometry.terminalPosition(first, 1)
        val start = CircuitPoint(anchor.first, anchor.second)
        val invalid = listOf(
            start,
            CircuitPoint(-100.0, start.y),
            CircuitPoint(-100.0, 0.0),
            CircuitPoint(255.0, 0.0),
        )
        assertFalse(OrthogonalWireRouter.isAutomaticRouteValid(circuit, wire, invalid))
    }

    @Test fun nearEqualRotatedTerminalColumnsStillConnect() {
        // A 270-degree terminal and a ground anchor share an intended x, but
        // sine/cosine leaves them about 1e-14 apart. The Hanan graph must not
        // treat the tiny horizontal connector as a diagonal blocked segment.
        val source = CircuitComponent(
            "V1",
            ComponentKind.VOLTAGE_SOURCE,
            "V1",
            x = -120.0,
            y = -40.0,
            rotationDegrees = 270.0,
        )
        val ground = CircuitComponent("GND", ComponentKind.GROUND, "GND", x = -120.0, y = -140.0)
        val circuit = circuit(source, ground)
        val from = TerminalRef("V1", 1)
        val to = TerminalRef("GND", 0)

        val result = route(circuit, from, to)!!
        val start = CircuitGeometry.terminalPosition(source, 1)
        val end = CircuitGeometry.terminalPosition(ground, 0)
        assertEquals(CircuitPoint(start.first, start.second), result.points.first())
        assertEquals(CircuitPoint(end.first, end.second), result.points.last())
        assertTrue(WireRouting.isOrthogonal(result.points))
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(circuit, CircuitWire("w1", from, to), result.points))
    }

    @Test fun blockedEscapeCandidatesFailSafely() {
        val circuit = circuit(
            resistor("R1"),
            resistor("R2", 200.0),
            resistor("R3", -45.0), // Covers R1's left terminal and both orthogonal escapes.
        )
        assertNull(route(circuit, TerminalRef("R1", 0), TerminalRef("R2", 0)))
    }

    @Test fun overlappingClearanceRegionsRetryWithSmallerClearanceAndStillAvoidBodies() {
        // The battery example layout: a 270-degree source and a resistor whose
        // raw bodies are 23 units apart. Their 16-unit clearances overlap by
        // nine units, so the resistor's left terminal has no strict escape.
        val source = CircuitComponent(
            "V1",
            ComponentKind.VOLTAGE_SOURCE,
            "V1",
            x = -120.0,
            y = -40.0,
            rotationDegrees = 270.0,
        )
        val load = resistor("R1", -30.0, 5.0)
        val circuit = circuit(source, load)
        val from = TerminalRef("V1", 0)
        val to = TerminalRef("R1", 0)

        assertNull(
            route(
                circuit,
                from,
                to,
                OrthogonalWireRouter.Options(allowClearanceFallback = false),
            ),
        )

        val result = route(circuit, from, to)!!
        val wire = CircuitWire("w1", from, to)
        assertTrue(OrthogonalWireRouter.isAutomaticRouteValid(circuit, wire, result.points))
        val first = CircuitGeometry.terminalPosition(source, 0)
        val last = CircuitGeometry.terminalPosition(load, 0)
        assertEquals(CircuitPoint(first.first, first.second), result.points.first())
        assertEquals(CircuitPoint(last.first, last.second), result.points.last())
        for (component in circuit.components) {
            val bounds = CircuitGeometry.componentBounds(component)
            val interior = doubleArrayOf(
                bounds[0] + 1e-6,
                bounds[1] + 1e-6,
                bounds[2] - 1e-6,
                bounds[3] - 1e-6,
            )
            assertFalse(
                "${component.id} body was crossed",
                WireRouting.polylineIntersectsBounds(result.points, interior),
            )
        }
    }

    @Test fun invalidReferencesSelfWiresAndNonFiniteGeometryFailSafely() {
        val valid = circuit(resistor("R1"), resistor("R2", 200.0))
        assertNull(route(valid, TerminalRef("missing", 0), TerminalRef("R2", 0)))
        assertNull(route(valid, TerminalRef("R1", 9), TerminalRef("R2", 0)))
        assertNull(route(valid, TerminalRef("R1", 0), TerminalRef("R1", 0)))
        assertNull(route(circuit(resistor("R1", Double.NaN), resistor("R2", 200.0))))
    }

    @Test fun graphAndStateBudgetsReturnFailureInsteadOfAnInvalidRoute() {
        val circuit = circuit(resistor("R1"), resistor("R2", 200.0))
        assertNull(route(circuit, options = OrthogonalWireRouter.Options(maxGraphNodes = 1)))
        assertNull(route(circuit, options = OrthogonalWireRouter.Options(maxSearchStates = 1)))
        assertNull(route(circuit, options = OrthogonalWireRouter.Options(bendPenalty = -1.0)))
    }

    @Test fun overlappingObstaclesAreMergedWhenTheChannelGraphExceedsItsBudget() {
        val obstacles = (0 until 10).map { index ->
            resistor("O$index", x = index * 4.0, y = (index % 3) * 3.0, rotationDegrees = (index % 2) * 45.0)
        }
        val circuit = circuit(resistor("R1", -200.0), resistor("R2", 400.0), *obstacles.toTypedArray())
        val result = route(circuit, options = OrthogonalWireRouter.Options(maxGraphNodes = 80))!!
        assertAvoidsOtherComponents(circuit, CircuitWire("w", TerminalRef("R1", 1), TerminalRef("R2", 0)), result.points)
    }

    @Test fun resultsAreDeterministicAndTieBreakVariantsRemainSafe() {
        val circuit = circuit(resistor("R1", -100.0), resistor("R2", 300.0), resistor("R3", 100.0))
        val first = route(circuit)!!.points
        repeat(20) { assertEquals(first, route(circuit)!!.points) }
        val alternate = route(circuit, options = OrthogonalWireRouter.Options(tieBreakVariant = 1))!!.points
        assertNotEquals(first, alternate)
        assertAvoidsOtherComponents(circuit, CircuitWire("w", TerminalRef("R1", 1), TerminalRef("R2", 0)), alternate)
    }

    @Test fun twoHundredComponentsAndEightHundredWiresStayWithinRouteBudgets() {
        val components = (0 until 200).map { index ->
            resistor("R$index", x = (index % 20) * 200.0, y = (index / 20) * 200.0)
        }
        val wires = (0 until 800).map { index ->
            val from = index % 200
            val to = (from + 1 + index % 4) % 200
            CircuitWire("w$index", TerminalRef("R$from", 1), TerminalRef("R$to", 0))
        }
        val routed = WireRouteMaintenance.routeAllAutomatic(Circuit(components, wires))
        assertEquals(800, routed.wires.size)
        assertTrue(routed.wires.all { it.route?.mode == WireRouteMode.AUTO })
        assertTrue(routed.wires.all { it.route!!.points.size <= WireRouting.MAX_POINTS_PER_WIRE })
        assertTrue(WireRouting.totalRoutePoints(routed) <= WireRouting.MAX_TOTAL_ROUTE_POINTS)
    }
}
