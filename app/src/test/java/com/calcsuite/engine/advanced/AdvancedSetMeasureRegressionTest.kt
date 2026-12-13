package com.calcsuite.engine.advanced

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regressions found while auditing the interval and measure engines.
 */
class AdvancedSetMeasureRegressionTest {

    @Test fun mergingKeepsAnEndThatWasIncluded() {
        // [0, 1] ∪ (0.5, 2] is [0, 2], not (0, 2].
        val set = RealSet.fromIntervals(
            listOf(Interval.closed(0.0, 1.0), Interval(0.5, 2.0, openFrom = true)),
        )
        assertEquals(1, set.intervals.size)
        assertTrue(set.contains(0.0))
        assertTrue(set.contains(2.0))
        assertEquals(2.0, set.measure, 1e-12)
    }

    @Test fun intervalsThatMissASharedPointStayApart() {
        // (0, 1) ∪ (1, 2) is missing the point 1; it is not the interval (0, 2).
        val set = RealSet.fromIntervals(
            listOf(
                Interval(0.0, 1.0, openTo = true),
                Interval(1.0, 2.0, openFrom = true),
            ),
        )
        assertEquals(2, set.intervals.size)
        assertFalse(set.contains(1.0))
        assertEquals(2.0, set.measure, 1e-12)
    }

    @Test fun anIncludedSharedPointSurvivesMerging() {
        // [0, 1) ∪ [1, 2] is [0, 2], including 1.
        val set = RealSet.fromIntervals(
            listOf(
                Interval(0.0, 1.0, openTo = true),
                Interval.closed(1.0, 2.0),
            ),
        )
        assertEquals(1, set.intervals.size)
        assertTrue(set.contains(1.0))
        assertEquals(2.0, set.measure, 1e-12)
    }

    @Test fun pointIntersectionsSurvive() {
        val point = RealSet.of(doubleArrayOf(0.5, 0.5))
        val segment = RealSet.of(doubleArrayOf(0.0, 1.0))
        val overlap = MeasureEngine.intersect(point, segment)
        assertEquals(1, overlap.intervals.size)
        assertTrue(overlap.contains(0.5))

        val touching = MeasureEngine.intersect(
            RealSet.of(doubleArrayOf(0.0, 1.0)),
            RealSet.of(doubleArrayOf(1.0, 2.0)),
        )
        assertTrue(touching.contains(1.0))
    }

    @Test fun intersectionTakesOpennessFromTheAttainingInterval() {
        // Finding 10-6: (0, 10) ∩ [5, 6] is [5, 6]. The endpoints 5 and 6
        // lie inside the open interval, so only the closed interval decides
        // their openness; the old code OR-ed both intervals' flags and
        // returned (5, 6).
        val overlap = MeasureEngine.intersect(
            RealSet.fromIntervals(listOf(Interval(0.0, 10.0, openFrom = true, openTo = true))),
            RealSet.of(doubleArrayOf(5.0, 6.0)),
        )
        assertEquals("[5, 6]", overlap.render())
        assertTrue(overlap.contains(5.0))
        assertTrue(overlap.contains(6.0))
        assertEquals(1.0, overlap.measure, 1e-12)

        // A point inside an open interval survives (the old code killed it).
        val point = MeasureEngine.intersect(
            RealSet.fromIntervals(listOf(Interval(0.0, 2.0, openFrom = true, openTo = true))),
            RealSet.of(doubleArrayOf(1.0, 1.0)),
        )
        assertEquals(1, point.intervals.size)
        assertTrue(point.contains(1.0))
    }

    @Test fun complementKeepsSingletonPointsAtTheCursor() {
        // Finding 10-7: complement of (0, 1) in [0, 3] is {0} ∪ [1, 3]; the
        // old code dropped the singleton at the bounding interval's low end.
        val atLow = MeasureEngine.complement(
            RealSet.fromIntervals(listOf(Interval(0.0, 1.0, openFrom = true, openTo = true))),
            doubleArrayOf(0.0, 3.0),
        )
        assertEquals(2, atLow.intervals.size)
        assertTrue("0 is uncovered", atLow.contains(0.0))
        assertFalse("1/2 is covered", atLow.contains(0.5))
        assertTrue(atLow.contains(1.0))
        assertEquals(2.0, atLow.measure, 1e-12)

        // Complement of [0, 1) ∪ (1, 2] in [0, 3] is {1} ∪ (2, 3]: the point
        // missed between the two touching-open ends survives.
        val between = MeasureEngine.complement(
            RealSet.fromIntervals(
                listOf(
                    Interval(0.0, 1.0, openTo = true),
                    Interval(1.0, 2.0, openFrom = true),
                ),
            ),
            doubleArrayOf(0.0, 3.0),
        )
        assertEquals(2, between.intervals.size)
        assertTrue("1 is uncovered", between.contains(1.0))
        assertFalse(between.contains(0.0))
        assertFalse(between.contains(2.0))
        assertTrue(between.contains(3.0))
        assertEquals(1.0, between.measure, 1e-12)

        // Complement of [0, 3) in [0, 3] is {3}.
        val atHigh = MeasureEngine.complement(
            RealSet.fromIntervals(listOf(Interval(0.0, 3.0, openTo = true))),
            doubleArrayOf(0.0, 3.0),
        )
        assertEquals(1, atHigh.intervals.size)
        assertTrue("3 is uncovered", atHigh.contains(3.0))
        assertFalse(atHigh.contains(0.0))
        assertEquals(0.0, atHigh.measure, 1e-12)
    }

    @Test fun complementIsClippedToTheBoundingInterval() {
        val right = MeasureEngine.complement(
            RealSet.of(doubleArrayOf(2.0, 5.0)), doubleArrayOf(0.0, 3.0),
        )
        assertEquals(1, right.intervals.size)
        assertTrue(right.contains(0.0))
        // The set is closed, so 2 belongs to it and not to its complement.
        assertFalse(right.contains(2.0))
        // Clipping to [0, 3] keeps the part of [2, 5] outside the window out.
        assertFalse(right.contains(3.0))
        assertEquals(2.0, right.measure, 1e-12)

        val left = MeasureEngine.complement(
            RealSet.of(doubleArrayOf(-2.0, 1.0)), doubleArrayOf(0.0, 3.0),
        )
        assertFalse(left.contains(0.0))
        assertEquals(2.0, left.measure, 1e-12)
    }

    @Test fun aMultiPieceComplementLeavesTheSharedPointsOut() {
        val set = RealSet.of(doubleArrayOf(0.0, 1.0), doubleArrayOf(2.0, 3.0))
        val rest = MeasureEngine.complement(set, doubleArrayOf(0.0, 4.0))
        assertEquals(2, rest.intervals.size)
        assertFalse(rest.contains(1.0))
        assertFalse(rest.contains(2.0))
        assertEquals(2.0, rest.measure, 1e-12)
    }

    @Test fun riemannSumsRejectAnEmptySampling() {
        assertNull(MeasureEngine.riemannSums({ 1.0 }, 0.0, 1.0, 4, 0))
        assertNull(MeasureEngine.riemannSums({ Double.NaN }, 0.0, 1.0, 4, 2))
    }

    @Test fun aRectangleHasTheAreaItIsDrawnWith() {
        val region = PlaneRegion(
            PlaneRegion.Kind.RECTANGLE, centreX = 1.0, centreY = 2.0, radius = 3.0,
        )
        assertEquals(36.0, region.area, 1e-12)
    }

    @Test fun anUnboundedSetHasNoInfiniteBoundaryPoint() {
        val halfLine = RealSet.of(doubleArrayOf(0.0, Double.POSITIVE_INFINITY))
        val boundary = halfLine.boundary()
        assertEquals(1, boundary.intervals.size)
        assertEquals(0.0, boundary.intervals[0].from, 1e-12)
        assertTrue(RealSet.WHOLE.boundary().isEmpty)
    }

    @Test fun anIntervalWithNonFiniteBoundsIsRejected() {
        assertNull(parseInterval("[0, Infinity]"))
        assertNull(parseInterval("[NaN, 1]"))
    }
}
