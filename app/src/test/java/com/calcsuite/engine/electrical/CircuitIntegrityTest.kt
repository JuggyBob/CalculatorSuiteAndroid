package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitIntegrityTest {

    private fun component(id: String = "R1") = CircuitComponent(
        id = id,
        kind = ComponentKind.RESISTOR,
        label = id,
    )

    private fun wire(
        id: String = "w1",
        from: TerminalRef = TerminalRef("R1", 0),
        to: TerminalRef = TerminalRef("R2", 0),
        route: WireRoute? = null,
    ) = CircuitWire(id, from, to, route)

    private fun circuit(route: WireRoute? = null) = Circuit(
        components = listOf(component("R1"), component("R2")),
        wires = listOf(wire(route = route)),
    )

    @Test fun aStructurallyValidCircuitPasses() {
        val route = WireRoute(
            WireRouteMode.MANUAL,
            listOf(
                CircuitPoint(-45.0, 0.0),
                CircuitPoint(0.0, 0.0),
                CircuitPoint(0.0, 20.0),
                CircuitPoint(55.0, 20.0),
                CircuitPoint(55.0, 0.0),
            ),
        )
        assertTrue(CircuitIntegrity.isValid(circuit(route)))
    }

    @Test fun duplicateIdsAcrossComponentsAndWiresAreRejected() {
        val issues = CircuitIntegrity.validate(
            circuit().copy(wires = listOf(wire(id = "R2"))),
        )
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.DUPLICATE_ID && it.wireId == "R2" })
    }

    @Test fun missingComponentsInvalidTerminalIndicesAndSelfWiresAreRejected() {
        val issues = CircuitIntegrity.validate(
            circuit().copy(
                wires = listOf(
                    wire("missing", TerminalRef("R9", 0), TerminalRef("R2", 0)),
                    wire("index", TerminalRef("R1", 2), TerminalRef("R2", 0)),
                    wire("self", TerminalRef("R1", 0), TerminalRef("R1", 0)),
                ),
            ),
        )
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.MISSING_COMPONENT })
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.INVALID_TERMINAL_INDEX })
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.SAME_ENDPOINT })
    }

    @Test fun nonFiniteGeometryAndInvalidRotationAreRejected() {
        val badComponents = listOf(
            component().copy(x = Double.NaN),
            component().copy(y = Double.POSITIVE_INFINITY),
            component().copy(rotationDegrees = Double.NEGATIVE_INFINITY),
            component().copy(rotationDegrees = -1.0),
            component().copy(rotationDegrees = 360.0),
        )
        for (bad in badComponents) {
            assertFalse("$bad should be invalid", CircuitIntegrity.isValid(Circuit(components = listOf(bad))))
        }
        val issues = CircuitIntegrity.validate(Circuit(components = badComponents))
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.NON_FINITE_X })
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.NON_FINITE_Y })
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.NON_FINITE_ROTATION })
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.ROTATION_OUT_OF_RANGE })
    }

    @Test fun malformedRouteStructureIsRejected() {
        val cases = listOf(
            WireRoute(WireRouteMode.AUTO, listOf(CircuitPoint(0.0, 0.0))),
            WireRoute(WireRouteMode.AUTO, List(65) { CircuitPoint(it.toDouble(), 0.0) }),
            WireRoute(WireRouteMode.AUTO, listOf(CircuitPoint(Double.NaN, 0.0), CircuitPoint(1.0, 0.0))),
            WireRoute(WireRouteMode.AUTO, listOf(CircuitPoint(0.0, 0.0), CircuitPoint(0.0, 0.0))),
            WireRoute(
                WireRouteMode.MANUAL,
                listOf(CircuitPoint(0.0, 0.0), CircuitPoint(1.0, 1.0)),
            ),
        )
        for (route in cases) {
            assertFalse("$route should be invalid", CircuitIntegrity.isValid(circuit(route)))
        }
    }

    @Test fun totalRoutePointLimitIsRejected() {
        val route = WireRoute(
            WireRouteMode.AUTO,
            List(CircuitCodec.MAX_POINTS_PER_WIRE) { CircuitPoint(it.toDouble(), 0.0) },
        )
        val wireCount = CircuitCodec.MAX_TOTAL_ROUTE_POINTS / CircuitCodec.MAX_POINTS_PER_WIRE + 1
        val circuit = Circuit(
            components = listOf(component("R1"), component("R2")),
            wires = (0 until wireCount).map { wire("w$it", route = route) },
        )
        val issues = CircuitIntegrity.validate(circuit)
        assertTrue(issues.any { it.kind == CircuitIntegrityIssueKind.TOTAL_ROUTE_POINT_LIMIT })
        assertEquals(1, issues.count { it.kind == CircuitIntegrityIssueKind.TOTAL_ROUTE_POINT_LIMIT })
    }
}
