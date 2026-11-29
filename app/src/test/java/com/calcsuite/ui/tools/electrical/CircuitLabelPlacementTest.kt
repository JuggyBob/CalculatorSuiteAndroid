package com.calcsuite.ui.tools.electrical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** On-canvas text must stay legible without changing any displayed value. */
class CircuitLabelPlacementTest {

    private fun box(
        key: String,
        left: Float,
        top: Float,
        width: Float = 40f,
        height: Float = 12f,
        priority: Int = CIRCUIT_LABEL_VALUE_PRIORITY,
    ) = CircuitLabelBox(key, left, top, left + width, top + height, priority)

    private fun overlaps(a: CircuitLabelBox, b: CircuitLabelBox, gap: Float = 2f) =
        a.visible && b.visible &&
            a.left < b.right + gap && b.left < a.right + gap &&
            a.top < b.bottom + gap && b.top < a.bottom + gap

    @Test fun separateLabelsKeepTheirOriginalPositions() {
        val first = box("R1:name", 0f, 0f, priority = CIRCUIT_LABEL_NAME_PRIORITY)
        val second = box("R1:value", 0f, 60f)
        val resolved = resolveCircuitLabelBoxes(listOf(first, second)).associateBy { it.key }

        assertEquals(first, resolved["R1:name"])
        assertEquals(second, resolved["R1:value"])
    }

    @Test fun aComponentNameWinsOverAnOverlappingValue() {
        val name = box("C1:name", 10f, 10f, priority = CIRCUIT_LABEL_NAME_PRIORITY)
        val value = box("C1:value", 10f, 10f, width = 100f)
        val resolved = resolveCircuitLabelBoxes(listOf(value, name)).associateBy { it.key }

        assertEquals("the name is never moved", name, resolved["C1:name"])
        val placedValue = resolved["C1:value"]!!
        assertFalse("the two are not drawn on top of each other", overlaps(name, placedValue))
        assertTrue("the value keeps its box even when it is hidden", placedValue.right - placedValue.left == 100f)
    }

    @Test fun crowdedValuesAreStackedOrHiddenWithoutOverlap() {
        val boxes = List(6) { index ->
            box("R$index:value", 0f, 0f, width = 120f)
        }
        val resolved = resolveCircuitLabelBoxes(boxes)

        assertEquals("every label is accounted for", boxes.size, resolved.size)
        for (first in resolved.indices) {
            for (second in first + 1 until resolved.size) {
                assertFalse(
                    "visible labels do not overlap ($first, $second)",
                    overlaps(resolved[first], resolved[second]),
                )
            }
        }
        // A hidden readout is dropped from the drawing only; the caller's value
        // string is untouched because the resolver works on rectangles alone.
        assertTrue("at least one fitting label survived", resolved.any { it.visible })
    }

    @Test fun aHiddenBoxDoesNotBlockLaterLabels() {
        val boxes = listOf(
            box("A:name", 0f, 0f, priority = CIRCUIT_LABEL_NAME_PRIORITY),
            box("A:value", 0f, 0f),
            box("B:name", 0f, 0f, priority = CIRCUIT_LABEL_NAME_PRIORITY),
        )
        val resolved = resolveCircuitLabelBoxes(boxes).associateBy { it.key }

        assertFalse(overlaps(resolved["A:name"]!!, resolved["B:name"]!!))
        assertTrue("both names survive", resolved["A:name"]!!.visible && resolved["B:name"]!!.visible)
    }
}
