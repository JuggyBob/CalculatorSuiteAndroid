package com.calcsuite.engine.electrical

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the parts are drawn.
 *
 * The drawing must not change the circuit, so the geometry is checked on its
 * own: the terminals of a part stay with it when it is moved or turned, and
 * a part that is turned still has its terminals in the right places.
 */
class CircuitGeometryTest {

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
        resistance = java.math.BigDecimal("100"),
    )

    @Test fun theTerminalsOfAPartAreAtItsTwoEnds() {
        val component = resistor("R1")
        val first = CircuitGeometry.terminalPosition(component, 0)
        val second = CircuitGeometry.terminalPosition(component, 1)
        assertEquals(
            "the first terminal is on the left",
            component.x - CircuitGeometry.TERMINAL_OFFSET,
            first.first,
            1e-9,
        )
        assertEquals(
            "the first terminal is in the middle",
            component.y,
            first.second,
            1e-9,
        )
        assertEquals(
            "the second terminal is on the right",
            component.x + CircuitGeometry.TERMINAL_OFFSET,
            second.first,
            1e-9,
        )
    }

    @Test fun aPartWithOneTerminalHasItInTheMiddle() {
        val ground = CircuitComponent(id = "GND", kind = ComponentKind.GROUND, label = "GND")
        val point = CircuitGeometry.terminalPosition(ground, 0)
        assertEquals("the terminal is in the middle", ground.x, point.first, 1e-9)
        assertEquals("the terminal is in the middle", ground.y, point.second, 1e-9)
    }

    @Test fun aTurnedPartKeepsItsTerminalsWithIt() {
        val component = resistor("R1", 100.0, 50.0, 90.0)
        val first = CircuitGeometry.terminalPosition(component, 0)
        val second = CircuitGeometry.terminalPosition(component, 1)
        // A clockwise quarter turn puts the left terminal above and the right
        // terminal below the part in world coordinates.
        assertEquals("the first terminal is in the middle", component.x, first.first, 1e-6)
        assertEquals(
            "the first terminal is above",
            component.y + CircuitGeometry.TERMINAL_OFFSET,
            first.second,
            1e-6,
        )
        assertEquals(
            "the second terminal is below",
            component.y - CircuitGeometry.TERMINAL_OFFSET,
            second.second,
            1e-6,
        )
        assertTrue("the two ends are apart", first.second != second.second)
    }

    @Test fun theTerminalOfAPartIsFound() {
        val circuit = Circuit(components = listOf(resistor("R1", 100.0, 0.0)))
        val point = CircuitGeometry.terminalPoint(circuit, TerminalRef("R1", 1))!!
        assertEquals("the terminal is where the part is", 100.0 + CircuitGeometry.TERMINAL_OFFSET, point.first, 1e-9)
    }

    @Test fun aTerminalThatIsNotThereIsNotFound() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        assertNull("there is no such terminal", CircuitGeometry.terminalPoint(circuit, TerminalRef("R9", 0)))
    }

    @Test fun aPartIsFoundUnderThePointItIsDrawnAt() {
        val circuit = Circuit(components = listOf(resistor("R1", 100.0, 50.0)))
        val found = CircuitGeometry.componentAt(circuit, 100.0, 50.0)
        assertNotNull("the part is found", found)
        assertEquals("it is the right part", "R1", found!!.id)
    }

    @Test fun aPartIsNotFoundWhereThereIsNothing() {
        val circuit = Circuit(components = listOf(resistor("R1", 100.0, 50.0)))
        assertNull("there is nothing there", CircuitGeometry.componentAt(circuit, 0.0, 0.0))
    }

    @Test fun thePartOnTopIsFoundFirst() {
        val circuit = Circuit(
            components = listOf(
                resistor("R1", 0.0, 0.0),
                resistor("R2", 0.0, 0.0),
            ),
        )
        val found = CircuitGeometry.componentAt(circuit, 0.0, 0.0)
        assertNotNull("a part is found", found)
        assertEquals("the one on top is found", "R2", found!!.id)
    }

    @Test fun aTerminalIsFoundNearItsPoint() {
        val circuit = Circuit(components = listOf(resistor("R1", 0.0, 0.0)))
        val terminal = CircuitGeometry.terminalAt(
            circuit,
            CircuitGeometry.TERMINAL_OFFSET + 2.0,
            0.0,
            10.0,
        )
        assertNotNull("the terminal is found", terminal)
        assertEquals("it is the right terminal", TerminalRef("R1", 1), terminal)
    }

    @Test fun aTerminalIsNotFoundFarAway() {
        val circuit = Circuit(components = listOf(resistor("R1", 0.0, 0.0)))
        val terminal = CircuitGeometry.terminalAt(circuit, 0.0, 500.0, 10.0)
        assertNull("there is no terminal there", terminal)
    }

    @Test fun aPartIsSnappedOntoTheGrid() {
        assertEquals(100.0, CircuitGeometry.snap(103.0), 0.0)
        assertEquals(100.0, CircuitGeometry.snap(97.0), 0.0)
        assertEquals(110.0, CircuitGeometry.snap(105.0), 0.0)
        assertEquals(100.0, CircuitGeometry.snap(104.0), 0.0)
    }

    @Test fun theBoundsOfAPartAreFound() {
        val component = resistor("R1", 0.0, 0.0)
        val bounds = CircuitGeometry.componentBounds(component)
        assertEquals("the left edge", -CircuitGeometry.COMPONENT_WIDTH / 2, bounds[0], 1e-9)
        assertEquals("the top edge", -CircuitGeometry.COMPONENT_HEIGHT / 2, bounds[1], 1e-9)
        assertEquals("the right edge", CircuitGeometry.COMPONENT_WIDTH / 2, bounds[2], 1e-9)
        assertEquals("the bottom edge", CircuitGeometry.COMPONENT_HEIGHT / 2, bounds[3], 1e-9)
    }

    @Test fun theMovementOfAPartDoesNotChangeItsCircuit() {
        // The same part, moved and turned, is still the same circuit.
        val circuit = CircuitExamples.byId("series")!!.circuit
        val moved = circuit.copy(
            components = circuit.components.map {
                it.copy(
                    x = it.x + 37.0,
                    y = it.y - 11.0,
                    rotationDegrees = (it.rotationDegrees + 45.0) % 360.0,
                )
            },
        )
        val before = DcSolver.solve(circuit)
        val after = DcSolver.solve(moved)
        assertTrue("both are solved", before is com.calcsuite.core.CalcResult.Ok)
        assertTrue("both are solved", after is com.calcsuite.core.CalcResult.Ok)
        assertEquals(
            "the answer is the same",
            (before as com.calcsuite.core.CalcResult.Ok).value.totalSourceCurrent,
            (after as com.calcsuite.core.CalcResult.Ok).value.totalSourceCurrent,
            1e-12,
        )
        assertFalse(
            "the drawing is different",
            circuit.components.map { it.x } == moved.components.map { it.x },
        )
    }

    @Test fun aFortyFiveDegreePartHasRotatedTerminalsAndBounds() {
        val component = resistor("R1", 100.0, 50.0, 45.0)
        val terminalOffset = CircuitGeometry.TERMINAL_OFFSET / Math.sqrt(2.0)
        val first = CircuitGeometry.terminalPosition(component, 0)
        val second = CircuitGeometry.terminalPosition(component, 1)
        assertEquals(100.0 - terminalOffset, first.first, 1e-9)
        assertEquals(50.0 + terminalOffset, first.second, 1e-9)
        assertEquals(100.0 + terminalOffset, second.first, 1e-9)
        assertEquals(50.0 - terminalOffset, second.second, 1e-9)

        val extent = (CircuitGeometry.COMPONENT_WIDTH / 2 + CircuitGeometry.COMPONENT_HEIGHT / 2) /
            Math.sqrt(2.0)
        val bounds = CircuitGeometry.componentBounds(component)
        assertEquals(100.0 - extent, bounds[0], 1e-9)
        assertEquals(50.0 - extent, bounds[1], 1e-9)
        assertEquals(100.0 + extent, bounds[2], 1e-9)
        assertEquals(50.0 + extent, bounds[3], 1e-9)
    }

    @Test fun aPositiveTurnIsClockwiseOnScreen() {
        // The canvas maps world (x, y) to screen (x, -y): world Y grows upwards
        // while screen Y grows downwards. A +45 degree turn must move the right
        // terminal from due east towards the lower right of the screen, never
        // towards the upper right. This is the toolbar's "Rotate +45°" contract.
        fun onScreen(world: Pair<Double, Double>) = world.first to -world.second
        val base = resistor("R1")

        fun rightTerminalScreen(degrees: Double): Pair<Double, Double> = onScreen(
            CircuitGeometry.terminalPosition(base.copy(rotationDegrees = degrees), 1),
        )

        val start = rightTerminalScreen(0.0)
        assertEquals("the right end starts east", CircuitGeometry.TERMINAL_OFFSET, start.first, 1e-9)
        assertEquals("the right end starts level", 0.0, start.second, 1e-9)

        val once = rightTerminalScreen(45.0)
        assertTrue("one click moves right", once.first > 0.0)
        assertTrue("one click moves down the screen", once.second > 0.0)

        val twice = rightTerminalScreen(90.0)
        assertEquals("two clicks point straight down", 0.0, twice.first, 1e-9)
        assertEquals("two clicks stay below", CircuitGeometry.TERMINAL_OFFSET, twice.second, 1e-9)

        val three = rightTerminalScreen(135.0)
        assertTrue("three clicks move left", three.first < 0.0)
        assertTrue("three clicks stay below", three.second > 0.0)

        val four = rightTerminalScreen(180.0)
        assertEquals("four clicks point west", -CircuitGeometry.TERMINAL_OFFSET, four.first, 1e-9)
        assertEquals("four clicks are level again", 0.0, four.second, 1e-9)

        // Wires use the same placement helper, so their anchors follow the
        // clockwise turn instead of staying at the old ends.
        val turned = base.copy(rotationDegrees = 45.0)
        val circuit = Circuit(components = listOf(turned))
        val anchored = CircuitGeometry.terminalPoint(circuit, TerminalRef("R1", 1))!!
        val expected = CircuitGeometry.terminalPosition(turned, 1)
        assertEquals(expected.first, anchored.first, 1e-9)
        assertEquals(expected.second, anchored.second, 1e-9)
        assertTrue(
            "the outward normal also points down-right on screen",
            CircuitGeometry.terminalNormal(turned, 1).x > 0.0 &&
                -CircuitGeometry.terminalNormal(turned, 1).y > 0.0,
        )
    }

    @Test fun terminalNormalsRotateWithThePart() {
        val horizontal = resistor("R1")
        assertEquals(-1.0, CircuitGeometry.terminalNormal(horizontal, 0).x, 1e-9)
        assertEquals(0.0, CircuitGeometry.terminalNormal(horizontal, 0).y, 1e-9)
        assertEquals(1.0, CircuitGeometry.terminalNormal(horizontal, 1).x, 1e-9)

        val turned = resistor("R1", rotationDegrees = 90.0)
        assertEquals(0.0, CircuitGeometry.terminalNormal(turned, 0).x, 1e-9)
        assertEquals(1.0, CircuitGeometry.terminalNormal(turned, 0).y, 1e-9)
    }

    @Test fun escapePortsLeaveTheClearanceInflatedBounds() {
        val resistor = resistor("R1")
        val left = CircuitGeometry.escapePort(resistor, 0, 16.0)
        val right = CircuitGeometry.escapePort(resistor, 1, 16.0)
        assertEquals(-CircuitGeometry.TERMINAL_OFFSET - 16.0, left.x, 1e-9)
        assertEquals(0.0, left.y, 1e-9)
        assertEquals(CircuitGeometry.TERMINAL_OFFSET + 16.0, right.x, 1e-9)
        assertEquals(0.0, right.y, 1e-9)

        val ground = CircuitComponent(id = "GND", kind = ComponentKind.GROUND, label = "GND")
        val port = CircuitGeometry.escapePort(ground, 0, 16.0)
        assertEquals(0.0, port.x, 1e-9)
        assertEquals(16.0, port.y, 1e-9)
    }

    @Test fun terminalHitTestingUsesEuclideanDistance() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        val diagonal = CircuitGeometry.terminalAt(
            circuit,
            CircuitGeometry.TERMINAL_OFFSET + 6.0,
            6.0,
            10.0,
        )
        assertEquals(TerminalRef("R1", 1), diagonal)
        assertNull(
            CircuitGeometry.terminalAt(
                circuit,
                CircuitGeometry.TERMINAL_OFFSET + 8.0,
                8.0,
                10.0,
            ),
        )
    }

    @Test fun equallyNearTerminalsUseAStableFirstMatch() {
        val circuit = Circuit(
            components = listOf(
                CircuitComponent(id = "G1", kind = ComponentKind.GROUND, label = "G1", x = -10.0),
                CircuitComponent(id = "G2", kind = ComponentKind.GROUND, label = "G2", x = 10.0),
            ),
        )
        assertEquals(TerminalRef("G1", 0), CircuitGeometry.terminalAt(circuit, 0.0, 0.0, 10.0))
    }

    @Test fun groundBoundsStartAtTheTerminalAndHangBelowIt() {
        val ground = CircuitComponent(id = "GND", kind = ComponentKind.GROUND, label = "GND")
        assertArrayEquals(
            doubleArrayOf(
                -CircuitGeometry.GROUND_WIDTH / 2,
                -CircuitGeometry.GROUND_HEIGHT,
                CircuitGeometry.GROUND_WIDTH / 2,
                0.0,
            ),
            CircuitGeometry.componentBounds(ground),
            1e-9,
        )
        assertEquals(0.0, CircuitGeometry.terminalNormal(ground, 0).x, 1e-9)
        assertEquals(1.0, CircuitGeometry.terminalNormal(ground, 0).y, 1e-9)
    }

    @Test fun anInvalidTerminalIndexHasNoAnchor() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        assertNull(CircuitGeometry.terminalPoint(circuit, TerminalRef("R1", 2)))
        assertNull(CircuitGeometry.terminalPoint(circuit, TerminalRef("R1", -1)))
    }
}
