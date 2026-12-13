package com.calcsuite.ui.tools.advanced

import com.calcsuite.engine.advanced.Interval
import com.calcsuite.engine.advanced.PlaneRegion
import com.calcsuite.engine.advanced.RealSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 29-7/29-8: topology pictures must show the entered set/region. */
class TopologyPictureTest {

    // ---- 29-8 number line ----

    @Test fun lineWindowFitsEnteredSet() {
        val bounds = topologyLineBounds(RealSet(listOf(Interval.closed(0.0, 10.0))))
        assertEquals(-1.4, bounds.start, 1e-9)
        assertEquals(11.4, bounds.endInclusive, 1e-9)
        // A set outside the old fixed -1..6 window is no longer truncated.
        val shifted = topologyLineBounds(RealSet(listOf(Interval.closed(-30.0, -20.0))))
        assertTrue(shifted.start < -30.0 && shifted.endInclusive > -20.0)
        assertEquals(-20.0, shifted.endInclusive - 1.4, 1e-9)
    }

    @Test fun lineWindowHandlesSinglePoint() {
        val bounds = topologyLineBounds(RealSet(listOf(Interval.closed(5.0, 5.0))))
        // Equal ends expand by 1, then the 14% margin applies.
        assertEquals(3.72, bounds.start, 1e-9)
        assertEquals(6.28, bounds.endInclusive, 1e-9)
    }

    @Test fun endpointsRememberOpenAndClosed() {
        val open = topologyEndpoints(RealSet(listOf(Interval(0.0, 1.0, openFrom = true, openTo = true))))
        assertEquals(listOf(0.0 to false, 1.0 to false), open)
        val halfOpen = topologyEndpoints(RealSet(listOf(Interval(0.0, 1.0, openFrom = false, openTo = true))))
        assertEquals(listOf(0.0 to true, 1.0 to false), halfOpen)
        // Shared end: included by the second interval, so filled.
        val merged = topologyEndpoints(
            RealSet(
                listOf(
                    Interval(0.0, 1.0, openFrom = true, openTo = true),
                    Interval.closed(1.0, 2.0),
                ),
            ),
        )
        assertEquals(listOf(0.0 to false, 1.0 to true, 2.0 to true), merged)
    }

    @Test fun openEndsShortenTheBar() {
        val inset = 10f
        assertEquals(110f to 500f, topologyBarSpan(100f, 500f, openFrom = true, openTo = false, inset))
        assertEquals(100f to 490f, topologyBarSpan(100f, 500f, openFrom = false, openTo = true, inset))
        assertEquals(100f to 500f, topologyBarSpan(100f, 500f, openFrom = false, openTo = false, inset))
        // Narrower than the rings: no bar (and no spurious dot) at all.
        assertNull(topologyBarSpan(100f, 115f, openFrom = true, openTo = true, inset))
    }

    @Test fun ticksAreNiceInsideTheWindow() {
        val ticks = topologyLineTicks(-1.4, 11.4)
        assertEquals(listOf(0.0, 2.0, 4.0, 6.0, 8.0, 10.0), ticks.map { kotlin.math.round(it * 1e9) / 1e9 })
        assertTrue(topologyLineTicks(5.0, 5.0).isEmpty())
    }

    // ---- 29-7 region picture ----

    @Test fun regionBoundsIncludeCentreAndOrigin() {
        val disc = PlaneRegion(
            kind = PlaneRegion.Kind.DISC, centreX = 2.0, centreY = 1.0, radius = 2.0,
        )
        // Disc spans x in [0, 4], y in [-1, 3]; origin already inside.
        assertEquals(listOf(0.0, 4.0, -1.0, 3.0), topologyRegionBounds(disc))
        val far = PlaneRegion(
            kind = PlaneRegion.Kind.DISC, centreX = -10.0, centreY = 5.0, radius = 1.0,
        )
        val bounds = topologyRegionBounds(far)
        assertEquals(-11.0, bounds[0], 1e-9)
        assertEquals(0.0, bounds[1], 1e-9) // expanded to include the origin
        assertEquals(0.0, bounds[2], 1e-9)
        assertEquals(6.0, bounds[3], 1e-9)
    }

    @Test fun regionCentreIsMappedThroughFit() {
        val right = PlaneRegion(
            kind = PlaneRegion.Kind.DISC, centreX = 2.0, centreY = 1.0, radius = 2.0,
        )
        val left = right.copy(centreX = -2.0)
        val fitRight = topologyRegionFit(right, 800f, 600f)
        val fitLeft = topologyRegionFit(left, 800f, 600f)
        val centreRight = fitRight.point(2.0, 1.0)
        val centreLeft = fitLeft.point(-2.0, 1.0)
        // Centre sits right-and-up of the drawn origin for (2, 1), and
        // left-and-up for (-2, 1): the entered centre is visible.
        assertTrue(centreRight.x > fitRight.origin.x)
        assertTrue(centreRight.y < fitRight.origin.y)
        assertTrue(centreLeft.x < fitLeft.origin.x)
        assertTrue(centreLeft.y < fitLeft.origin.y)
        // Uniform scale: radius in pixels is radius * scale on both sides.
        assertEquals(
            (centreRight.x - fitRight.origin.x).toDouble(),
            2.0 * fitRight.scale.toDouble(),
            1e-3,
        )
    }

    @Test fun halfPlaneSideFollowsSignOfA() {
        val base = PlaneRegion(kind = PlaneRegion.Kind.HALF_PLANE)
        assertEquals(1, topologyHalfPlaneSide(base.copy(a = 1.0)))
        assertEquals(-1, topologyHalfPlaneSide(base.copy(a = -1.0)))
        // Distinct from the whole plane: bounds are a finite window around
        // the line x = 0, and the fill is drawn on one side only.
        assertEquals(listOf(-4.0, 4.0, -4.0, 4.0), topologyRegionBounds(base))
    }

    @Test fun emptyRegionHasNeutralBounds() {
        val empty = PlaneRegion(kind = PlaneRegion.Kind.DISC).copy(isEmptyRegion = true)
        assertEquals(listOf(-1.0, 1.0, -1.0, 1.0), topologyRegionBounds(empty))
    }
}
