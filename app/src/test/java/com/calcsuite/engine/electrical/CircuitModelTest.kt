package com.calcsuite.engine.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitModelTest {

    @Test fun newKindsExposeTheFrozenPrefixTerminalAndDcContracts() {
        val expected = mapOf(
            ComponentKind.CAPACITOR to Triple("C", 2, DcBehavior.OPEN),
            ComponentKind.INDUCTOR to Triple("L", 2, DcBehavior.IDEAL_SHORT),
            ComponentKind.AMMETER to Triple("A", 2, DcBehavior.IDEAL_SHORT),
            ComponentKind.VOLTMETER to Triple("VM", 2, DcBehavior.OPEN),
            ComponentKind.LAMP to Triple("LMP", 2, DcBehavior.RESISTIVE),
        )
        for ((kind, contract) in expected) {
            assertEquals(contract.first, kind.prefix)
            assertEquals(contract.second, kind.terminalCount)
            assertEquals(contract.third, kind.dcBehavior)
        }
        assertTrue(ComponentKind.LAMP.isResistive)
        assertFalse(ComponentKind.CAPACITOR.isResistive)
        assertEquals(
            listOf(
                "RESISTOR", "VOLTAGE_SOURCE", "CURRENT_SOURCE", "SWITCH", "GROUND",
                "CAPACITOR", "INDUCTOR", "AMMETER", "VOLTMETER", "LAMP",
            ),
            ComponentKind.entries.map { it.name },
        )
    }

    @Test fun componentBehaviorAndActivityIncludeTheNewKindsAndSwitchState() {
        fun component(kind: ComponentKind, closed: Boolean = true) = CircuitComponent(
            id = kind.name,
            kind = kind,
            label = kind.name,
            switchClosed = closed,
        )
        assertFalse(component(ComponentKind.CAPACITOR).isActive)
        assertFalse(component(ComponentKind.VOLTMETER).isActive)
        assertTrue(component(ComponentKind.INDUCTOR).isActive)
        assertTrue(component(ComponentKind.AMMETER).isActive)
        assertTrue(component(ComponentKind.LAMP).isActive)
        assertTrue(component(ComponentKind.SWITCH).isActive)
        assertFalse(component(ComponentKind.SWITCH, closed = false).isActive)
        assertEquals(DcBehavior.OPEN, component(ComponentKind.SWITCH, closed = false).dcBehavior)
    }

    @Test fun terminalsAndNextLabelsUseTheNewPrefixes() {
        val capacitor = CircuitComponent(id = "C1", kind = ComponentKind.CAPACITOR, label = "C1")
        assertEquals(listOf(TerminalRef("C1", 0), TerminalRef("C1", 1)), capacitor.terminals)
        val circuit = Circuit(components = listOf(capacitor))
        assertEquals("C2", circuit.nextLabel(ComponentKind.CAPACITOR))
        assertEquals("L1", circuit.nextLabel(ComponentKind.INDUCTOR))
        assertEquals("A1", circuit.nextLabel(ComponentKind.AMMETER))
        assertEquals("VM1", circuit.nextLabel(ComponentKind.VOLTMETER))
        assertEquals("LMP1", circuit.nextLabel(ComponentKind.LAMP))
    }
}
