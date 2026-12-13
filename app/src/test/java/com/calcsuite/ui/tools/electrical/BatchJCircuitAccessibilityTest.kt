package com.calcsuite.ui.tools.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch J (16-F9): the pure geometry and wording behind the circuit
 * canvas accessibility nodes. The Compose overlay itself cannot run in a
 * plain unit test; its placement and label decisions are pinned here.
 */
class BatchJCircuitAccessibilityTest {

    @Test fun nodeCentreIsThePartCentreMinusHalfTheNode16_F9() {
        assertEquals(
            76f to 176f,
            circuitAccessibilityNodeCentre(100f, 200f, 800, 600, 48f),
        )
        // A centre exactly on the canvas edge still gets a node.
        assertEquals(
            -24f to 276f,
            circuitAccessibilityNodeCentre(0f, 300f, 800, 600, 48f),
        )
    }

    @Test fun offCanvasPartsGetNoNode16_F9() {
        assertNull(circuitAccessibilityNodeCentre(-1f, 200f, 800, 600, 48f))
        assertNull(circuitAccessibilityNodeCentre(801f, 200f, 800, 600, 48f))
        assertNull(circuitAccessibilityNodeCentre(100f, -1f, 800, 600, 48f))
        assertNull(circuitAccessibilityNodeCentre(100f, 601f, 800, 600, 48f))
    }

    @Test fun degenerateGeometryGetsNoNode16_F9() {
        assertNull(circuitAccessibilityNodeCentre(100f, 200f, 0, 600, 48f))
        assertNull(circuitAccessibilityNodeCentre(100f, 200f, 800, 0, 48f))
        assertNull(circuitAccessibilityNodeCentre(Float.NaN, 200f, 800, 600, 48f))
        assertNull(circuitAccessibilityNodeCentre(100f, 200f, 800, 600, 0f))
        assertNull(circuitAccessibilityNodeCentre(100f, 200f, 800, 600, -1f))
    }

    @Test fun labelAnnouncesKindThenUserLabel16_F9() {
        assertEquals("Resistor, R1", circuitComponentAccessibilityLabel("Resistor", "R1"))
        assertEquals("Resistor", circuitComponentAccessibilityLabel("Resistor", ""))
        assertEquals("Resistor", circuitComponentAccessibilityLabel("Resistor", "   "))
    }

    @Test fun canvasSourceWiresPerComponentNodes16_F9() {
        val source = java.io.File(sourceRoot(), "ui/tools/electrical/CircuitCanvas.kt").readText()
        assertTrue(source.contains("circuitAccessibilityNodeCentre("))
        assertTrue(source.contains("CustomAccessibilityAction(moveLeftLabel)"))
        assertTrue(source.contains("onClick(label = editLabel)"))
        assertTrue(source.contains("onEditComponent"))
    }

    private fun sourceRoot(): java.io.File {
        val inModule = java.io.File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else java.io.File("../app/src/main/java/com/calcsuite")
    }
}
