package com.calcsuite.ui.tools.geometry

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

/** 29-5: entered proportions must survive the frame fit. */
class ShapeDiagramFitTest {

    private fun fitted(world: List<Pair<Double, Double>>): List<Offset> {
        val frame = DiagramFrame.of(Size(1080f, 588f))
        return fitWorldPoints(frame, world)
    }

    private fun dist(a: Offset, b: Offset): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    @Test fun aWideWorldStaysWideAndATallWorldStaysTall() {
        // Base 100, height 1: drawn width must dwarf drawn height.
        val flat = fitted(listOf(0.0 to 0.0, 100.0 to 0.0, 50.0 to 1.0))
        val flatWidth = dist(flat[0], flat[1])
        val flatHeight = abs(flat[2].y - flat[0].y)
        assertEquals(100.0, flatWidth.toDouble() / flatHeight.toDouble(), 12.0)

        // Base 1, height 100: the inverse.
        val tall = fitted(listOf(0.0 to 0.0, 1.0 to 0.0, 0.5 to 100.0))
        val tallWidth = dist(tall[0], tall[1])
        val tallHeight = abs(tall[2].y - tall[0].y)
        assertEquals(100.0, tallHeight.toDouble() / tallWidth.toDouble(), 12.0)
    }

    @Test fun equalSidesStayEqual() {
        // Equilateral side 5: all three drawn edges equal.
        val pts = fitted(listOf(0.0 to 0.0, 5.0 to 0.0, 2.5 to 4.330127))
        val ab = dist(pts[0], pts[1])
        val bc = dist(pts[1], pts[2])
        val ca = dist(pts[2], pts[0])
        assertEquals(ab, bc, 0.01f)
        assertEquals(bc, ca, 0.01f)
    }

    @Test fun negativeWorldCoordinatesAreCentred() {
        // A 170-degree included angle puts the apex at negative x.
        val rad = Math.toRadians(170.0)
        val world = listOf(
            0.0 to 0.0,
            3.0 * kotlin.math.cos(rad) to 3.0 * kotlin.math.sin(rad),
            4.0 to 0.0,
        )
        val pts = fitted(world)
        // All points inside the canvas frame area.
        assertTruePtsInside(pts)
    }

    private fun assertTruePtsInside(pts: List<Offset>) {
        for (p in pts) {
            assertEquals(true, p.x in 0f..1080f && p.y in 0f..588f)
            assertEquals(true, abs(p.x) < 1080f && abs(p.y) < 588f)
        }
    }
}
