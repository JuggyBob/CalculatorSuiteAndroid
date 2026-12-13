package com.calcsuite.engine.advanced

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L slice 10 regression tests: findings 10-10 (the whole real line
 * is clopen) and 10-11 (degenerate PlaneRegion discs/squares).
 */
class BatchL10Test {

    @Test
    fun theWholeRealLineIsOpenAndClosed() {
        // 10-10: R is clopen. WHOLE stores both infinite ends as open, and
        // the old flag test therefore reported it as not closed.
        assertTrue(RealSet.WHOLE.isOpen())
        assertTrue(RealSet.WHOLE.isClosed())
        assertFalse("the whole line is unbounded, hence not compact", RealSet.WHOLE.isCompact())
        // A half-line with a finite closed end is closed but not open; the
        // infinite end must not overturn either verdict.
        val halfLine = RealSet.of(doubleArrayOf(0.0, Double.POSITIVE_INFINITY))
        assertTrue(halfLine.isClosed())
        assertFalse(halfLine.isOpen())
        val openHalfLine = RealSet.fromIntervals(
            listOf(Interval(0.0, Double.POSITIVE_INFINITY, openFrom = true)),
        )
        assertTrue(openHalfLine.isOpen())
        assertFalse(openHalfLine.isClosed())
        // The empty set stays clopen.
        assertTrue(RealSet.EMPTY.isOpen())
        assertTrue(RealSet.EMPTY.isClosed())
    }

    @Test
    fun degenerateDiscsAndSquaresAreEmptySets() {
        // 10-11: an open disc of radius 0 is the empty set - open and
        // closed with area 0 - not "not closed" with a disc render.
        val openPoint = PlaneRegion(PlaneRegion.Kind.DISC, radius = 0.0)
        assertTrue(openPoint.isOpen())
        assertTrue("the empty set is closed", openPoint.isClosed())
        assertEquals(0.0, openPoint.area, 0.0)
        assertEquals("∅", openPoint.render())
        assertEquals("∅", openPoint.closure().render())
        assertTrue(openPoint.closure().isClosed())
        assertEquals("∅", openPoint.boundary().render())

        // A closed disc of radius 0 is the centre point: closed, not open.
        val closedPoint = PlaneRegion(PlaneRegion.Kind.DISC, radius = 0.0, includeBoundary = true)
        assertFalse(closedPoint.isOpen())
        assertTrue(closedPoint.isClosed())
        assertEquals(0.0, closedPoint.area, 0.0)
        assertTrue(closedPoint.render().contains("radius 0"))

        // Negative radii contain no points at all; the old area pi*r^2
        // reported a positive area for a disc that does not exist.
        val negativeDisc = PlaneRegion(PlaneRegion.Kind.DISC, radius = -1.0)
        assertTrue(negativeDisc.isOpen())
        assertTrue(negativeDisc.isClosed())
        assertEquals(0.0, negativeDisc.area, 0.0)
        assertEquals("∅", negativeDisc.render())

        val negativeSquare = PlaneRegion(PlaneRegion.Kind.RECTANGLE, radius = -1.0)
        assertEquals(0.0, negativeSquare.area, 0.0)
        assertEquals("∅", negativeSquare.render())

        // Ordinary regions are unchanged.
        val disc = PlaneRegion(PlaneRegion.Kind.DISC, radius = 2.0)
        assertTrue(disc.isOpen())
        assertFalse(disc.isClosed())
        assertEquals(Math.PI * 4.0, disc.area, 1e-12)
    }
}
