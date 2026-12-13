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

    @Test fun clampedToCanvasShiftsAnOverflowingBoxBackInside() {
        val pastLeftAndBottom = box("R1:name", left = -20f, top = 90f, width = 40f, height = 12f)
        val clamped = pastLeftAndBottom.clampedToCanvas(200f, 100f)
        assertEquals(0f, clamped.left, 0.001f)
        assertEquals(40f, clamped.right, 0.001f)
        assertEquals(88f, clamped.top, 0.001f)
        assertEquals(100f, clamped.bottom, 0.001f)

        val pastRight = box("R1:value", left = 180f, top = 10f, width = 40f, height = 12f)
        val clampedRight = pastRight.clampedToCanvas(200f, 100f)
        assertEquals(160f, clampedRight.left, 0.001f)
        assertEquals(200f, clampedRight.right, 0.001f)
        assertEquals(10f, clampedRight.top, 0.001f)
    }

    @Test fun clampedToCanvasLeavesAnInsideBoxAndAZeroCanvasUnchanged() {
        val inside = box("R1:name", left = 10f, top = 10f, width = 40f, height = 12f)
        assertEquals(inside, inside.clampedToCanvas(200f, 100f))
        assertEquals("a zero-sized canvas (pre-layout) must not collapse boxes to the origin", inside, inside.clampedToCanvas(0f, 0f))
    }

    @Test fun aWideReadoutNearTheRightEdgeIsShiftedBackInsideTheCanvas() {
        val value = box("R1:value", left = 180f, top = 10f, width = 120f, height = 12f)
        val resolved = resolveCircuitLabelBoxes(listOf(value), canvasWidth = 200f, canvasHeight = 100f).single()

        assertTrue("the readout is kept", resolved.visible)
        assertEquals(80f, resolved.left, 0.001f)
        assertEquals(200f, resolved.right, 0.001f)
        assertEquals(10f, resolved.top, 0.001f)
    }

    @Test fun labelsPastTheLeftTopAndBottomEdgesAreShiftedInsideTheCanvas() {
        val name = box("R1:name", left = -30f, top = -5f, priority = CIRCUIT_LABEL_NAME_PRIORITY)
        val value = box("R1:value", left = 10f, top = 95f)
        val resolved = resolveCircuitLabelBoxes(listOf(name, value), canvasWidth = 200f, canvasHeight = 100f).associateBy { it.key }

        assertEquals(0f, resolved.getValue("R1:name").left, 0.001f)
        assertEquals(0f, resolved.getValue("R1:name").top, 0.001f)
        assertEquals(88f, resolved.getValue("R1:value").top, 0.001f)
        assertEquals(100f, resolved.getValue("R1:value").bottom, 0.001f)
    }

    @Test fun aLabelWiderThanTheCanvasIsPinnedToTheLeftEdge() {
        val wide = box("R1:value", left = 50f, top = 10f, width = 300f, height = 12f)
        val resolved = resolveCircuitLabelBoxes(listOf(wide), canvasWidth = 200f, canvasHeight = 100f).single()

        assertTrue("the label is kept and starts at the left edge", resolved.visible)
        assertEquals(0f, resolved.left, 0.001f)
        assertEquals(300f, resolved.right, 0.001f)
    }

    @Test fun stackedLabelsAtTheBottomEdgeStayInsideAndDoNotOverlap() {
        val boxes = List(3) { index -> box("R" + index + ":value", left = 10f, top = 95f, width = 120f) }
        val resolved = resolveCircuitLabelBoxes(boxes, canvasWidth = 200f, canvasHeight = 100f)

        assertEquals("every label is accounted for", boxes.size, resolved.size)
        for (label in resolved) {
            assertTrue("label is visible: " + label.key, label.visible)
            assertTrue("label is inside the canvas: " + label.key, label.left >= 0f && label.right <= 200f && label.top >= 0f && label.bottom <= 100f)
        }
        for (first in resolved.indices) {
            for (second in first + 1 until resolved.size) {
                assertFalse("visible labels do not overlap", overlaps(resolved[first], resolved[second]))
            }
        }
    }

    @Test fun clampingBeforeOverlapResolutionKeepsEdgeLabelsApart() {
        val boxes = listOf(
            box("A:value", left = 180f, top = 10f, width = 40f),
            box("B:value", left = 180f, top = 10f, width = 40f),
        )
        val resolved = resolveCircuitLabelBoxes(boxes, canvasWidth = 200f, canvasHeight = 100f).associateBy { it.key }

        val first = resolved.getValue("A:value")
        val second = resolved.getValue("B:value")
        assertTrue("both labels survive", first.visible && second.visible)
        assertEquals(200f, first.right, 0.001f)
        assertEquals(200f, second.right, 0.001f)
        assertFalse("clamped labels are not drawn on top of each other", overlaps(first, second))
    }

    @Test fun withoutCanvasBoundsPlacementIsUnchanged() {
        val stray = box("R1:value", left = 500f, top = 500f, width = 120f)
        val resolved = resolveCircuitLabelBoxes(listOf(stray)).single()

        assertEquals(stray, resolved)
    }
}
