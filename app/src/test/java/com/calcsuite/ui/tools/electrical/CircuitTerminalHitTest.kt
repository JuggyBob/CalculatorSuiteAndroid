package com.calcsuite.ui.tools.electrical

import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitGeometry
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.TerminalRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pins the terminal-vs-component down-hit resolution in resolveCircuitTerminalHit.
 *
 * Zoom is world units per pixel, so a screen-space 22dp disc is
 * radiusPx * zoom world units wide. Uncapped, that disc reaches a part's
 * centre (TERMINAL_OFFSET = 45 world units from each terminal) once
 * radiusPx * zoom exceeds 45 — zoom 0.68 at density 3 (66px), 1.02 at
 * density 2 (44px), 2.05 at density 1 (22px) — and centre taps start wiring
 * instead of selecting or dragging the part. The radius is now capped at
 * half the terminal spacing, and inside a part only a tap near that part's
 * own terminal wins over the body.
 */
class CircuitTerminalHitTest {

    private fun resistor(id: String, x: Double = 0.0, y: Double = 0.0, rotationDegrees: Double = 0.0) =
        CircuitComponent(
            id = id,
            kind = ComponentKind.RESISTOR,
            label = id,
            x = x,
            y = y,
            rotationDegrees = rotationDegrees,
            resistance = java.math.BigDecimal("100"),
        )

    private fun hit(circuit: Circuit, x: Double, y: Double, radiusPx: Float, zoom: Double) =
        resolveCircuitTerminalHit(circuit, x, y, radiusPx, zoom)

    @Test fun terminalRadiusIsCappedAtHalfTheTerminalSpacing() {
        assertEquals(33.0, terminalHitRadiusWorld(66f, 0.5), 1e-9)
        assertEquals(CircuitGeometry.TERMINAL_OFFSET, terminalHitRadiusWorld(66f, 4.0), 1e-9)
        assertEquals(CircuitGeometry.TERMINAL_OFFSET, terminalHitRadiusWorld(22f, 4.0), 1e-9)
        assertEquals(1.98, terminalHitRadiusWorld(66f, 0.03), 1e-9)
        assertEquals(22.5, nearTerminalRadiusWorld(66f, 4.0), 1e-9)
        assertEquals(6.6, nearTerminalRadiusWorld(66f, 0.1), 1e-9)
    }

    @Test fun invalidRadiusOrZoomHasNoTerminalHit() {
        assertEquals(0.0, terminalHitRadiusWorld(66f, 0.0), 0.0)
        assertEquals(0.0, terminalHitRadiusWorld(66f, -1.0), 0.0)
        assertEquals(0.0, terminalHitRadiusWorld(66f, Double.NaN), 0.0)
        assertEquals(0.0, terminalHitRadiusWorld(-1f, 1.0), 0.0)
        assertEquals(0.0, terminalHitRadiusWorld(Float.NaN, 1.0), 0.0)

        val (terminal, component) = hit(Circuit(components = listOf(resistor("R1"))), 45.0, 0.0, 66f, 0.0)
        assertNull(terminal)
        assertEquals("R1", component?.id)
    }

    @Test fun centreTapSelectsThePartAtFormerlyWiringZooms() {
        // (zoom, 22dp in px) pairs past the old centre-reaches-terminal threshold.
        val cases = listOf(
            0.7 to 66f, 1.0 to 66f, 2.0 to 66f, 4.0 to 66f,
            1.1 to 44f, 4.0 to 44f,
            2.2 to 22f, 4.0 to 22f,
        )
        val circuit = Circuit(components = listOf(resistor("R1")))
        for ((zoom, radiusPx) in cases) {
            val (terminal, component) = hit(circuit, 0.0, 0.0, radiusPx, zoom)
            assertNull("centre tap at zoom $zoom / $radiusPx px must not start wiring", terminal)
            assertEquals("centre tap at zoom $zoom / $radiusPx px selects the part", "R1", component?.id)
        }
    }

    @Test fun tapExactlyOnATerminalStillStartsWiring() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        for (zoom in listOf(0.5, 4.0)) {
            val (right, rightBody) = hit(circuit, 45.0, 0.0, 66f, zoom)
            assertEquals(TerminalRef("R1", 1), right)
            assertNull(rightBody)

            val (left, leftBody) = hit(circuit, -45.0, 0.0, 66f, zoom)
            assertEquals(TerminalRef("R1", 0), left)
            assertNull(leftBody)
        }
    }

    @Test fun insideThePartOnlyTheNearEndIsTerminal() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        // 15 world units from the right terminal at zoom 4: near the end.
        val (nearTerminal, nearBody) = hit(circuit, 30.0, 0.0, 66f, 4.0)
        assertEquals(TerminalRef("R1", 1), nearTerminal)
        assertNull(nearBody)

        // 25 world units from the right terminal: the part's side of the split.
        val (farTerminal, farBody) = hit(circuit, 20.0, 0.0, 66f, 4.0)
        assertNull(farTerminal)
        assertEquals("R1", farBody?.id)

        val (leftTerminal, leftBody) = hit(circuit, -20.0, 0.0, 66f, 4.0)
        assertNull(leftTerminal)
        assertEquals("R1", leftBody?.id)
    }

    @Test fun outsideThePartTheTerminalDiscIsCappedButUsable() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        // 10 world units outside the right edge: still a terminal tap at zoom 4.
        val (terminal, component) = hit(circuit, 55.0, 0.0, 66f, 4.0)
        assertEquals(TerminalRef("R1", 1), terminal)
        assertNull(component)

        // Beyond the capped radius (45 world units from the terminal): no hit.
        val (farTerminal, farComponent) = hit(circuit, 100.0, 0.0, 66f, 4.0)
        assertNull(farTerminal)
        assertNull(farComponent)
    }

    @Test fun zoomedInBehaviourIsUnchanged() {
        val circuit = Circuit(components = listOf(resistor("R1")))
        // Zoom 0.1 (world per pixel): the 66px disc is only 6.6 world units.
        val (terminal, _) = hit(circuit, 40.0, 0.0, 66f, 0.1)
        assertEquals(TerminalRef("R1", 1), terminal)

        val (bodyTerminal, body) = hit(circuit, 30.0, 0.0, 66f, 0.1)
        assertNull(bodyTerminal)
        assertEquals("R1", body?.id)
    }

    @Test fun aRotatedPartKeepsCentreAndTerminalApart() {
        val circuit = Circuit(components = listOf(resistor("R1", rotationDegrees = 90.0)))
        val (centreTerminal, centre) = hit(circuit, 0.0, 0.0, 66f, 4.0)
        assertNull(centreTerminal)
        assertEquals("R1", centre?.id)

        // The second terminal of a +90 degree part sits 45 below its centre.
        val (terminal, _) = hit(circuit, 0.0, -45.0, 66f, 4.0)
        assertEquals(TerminalRef("R1", 1), terminal)
    }

    @Test fun groundBodyBelowItsTerminalSelectsTheGround() {
        val ground = CircuitComponent(id = "GND", kind = ComponentKind.GROUND, label = "GND")
        val circuit = Circuit(components = listOf(ground))

        val (terminal, _) = hit(circuit, 0.0, 0.0, 66f, 4.0)
        assertEquals(TerminalRef("GND", 0), terminal)

        val (bodyTerminal, body) = hit(circuit, 0.0, -25.0, 66f, 4.0)
        assertNull(bodyTerminal)
        assertEquals("GND", body?.id)
    }

    @Test fun anotherPartsTerminalKeepsPriorityOverTheHitBody() {
        // R2's body covers the point, but the nearest terminal within reach
        // belongs to R1; body priority only suppresses a part's own terminals.
        val circuit = Circuit(components = listOf(resistor("R1"), resistor("R2", x = 90.0)))
        val (terminal, component) = hit(circuit, 53.0, 0.0, 66f, 4.0)
        assertEquals(TerminalRef("R1", 1), terminal)
        assertNull(component)
    }

    @Test fun emptySpaceAndEmptyCircuitHitNothing() {
        val (terminal, component) = hit(Circuit(components = listOf(resistor("R1"))), 500.0, 500.0, 66f, 4.0)
        assertNull(terminal)
        assertNull(component)

        val (emptyTerminal, emptyComponent) = hit(Circuit(), 0.0, 0.0, 66f, 4.0)
        assertNull(emptyTerminal)
        assertNull(emptyComponent)
    }
}
