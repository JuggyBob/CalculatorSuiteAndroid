package com.calcsuite.ui.tools.electrical

import com.calcsuite.engine.electrical.ComponentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class CircuitEditorStateTest {

    @Test fun newComponentsReceiveTheirFoundationDefaults() {
        val capacitor = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.CAPACITOR, 12.0, -7.0)
        assertEquals(BigDecimal("0.0001"), capacitor.selectedComponent!!.capacitance)
        assertNull(capacitor.selectedComponent!!.resistance)

        val inductor = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.INDUCTOR, 12.0, -7.0)
        assertEquals(BigDecimal("0.01"), inductor.selectedComponent!!.inductance)

        val lamp = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.LAMP, 12.0, -7.0)
        assertEquals(BigDecimal("120"), lamp.selectedComponent!!.resistance)
    }

    @Test fun rotationAdvancesFortyFiveDegreesAndNormalizes() {
        val placed = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.RESISTOR, 0.0, 0.0)
        val id = placed.selectedComponent!!.id
        val turned = CircuitEditor.rotateComponent(placed, id)
        assertEquals(45.0, turned.selectedComponent!!.rotationDegrees, 0.0)

        val at315 = turned.copy(
            circuit = turned.circuit.copy(
                components = turned.circuit.components.map { it.copy(rotationDegrees = 315.0) },
            ),
        )
        assertEquals(0.0, CircuitEditor.rotateComponent(at315, id).selectedComponent!!.rotationDegrees, 0.0)
    }
}
