package com.calcsuite.engine.advanced

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Tests for the measure computations and the topological properties.
 */
class MeasureAndTopologyTest {

    // ------------------------------------------------------------- measure

    @Test fun theMeasureOfAnIntervalIsItsLength() {
        assertEquals(2.0, MeasureEngine.measureOfInterval(0.0, 2.0), 1e-12)
        assertEquals(0.0, MeasureEngine.measureOfInterval(1.0, 1.0), 1e-12)
        assertEquals(
            Double.POSITIVE_INFINITY,
            MeasureEngine.measureOfInterval(0.0, Double.POSITIVE_INFINITY),
            1e-12,
        )
    }

    @Test fun theUnionIsTheSumLessTheOverlap() {
        val first = RealSet.of(doubleArrayOf(0.0, 2.0))
        val second = RealSet.of(doubleArrayOf(1.0, 3.0))
        val result = MeasureEngine.union(first, second)
        assertEquals(3.0, result.unionMeasure, 1e-12)
        assertEquals(1.0, result.overlapMeasure, 1e-12)
        assertEquals(4.0, result.firstMeasure + result.secondMeasure, 1e-12)
    }

    @Test fun theGeometricSeriesAddsUpToOne() {
        val series = MeasureEngine.geometricSum(0.5, 0.5, 30)
        assertEquals(1.0, series.limit, 1e-12)
        // The partial sums approach the limit from below.
        assertTrue(series.partialSums.first() < series.limit)
        assertTrue(series.partialSums.last() > series.partialSums[10])
    }

    @Test fun theIntervalsOfTheSeriesFillTheUnitInterval() {
        val intervals = MeasureEngine.geometricIntervals(12)
        val set = RealSet.fromIntervals(intervals)
        // The intervals do not overlap, so their total is the sum of their
        // lengths, which is just under 1.
        assertTrue("the total should be under 1", set.measure < 1.0)
        assertTrue("the total should be close to 1", set.measure > 0.99)
    }

    @Test fun theIntervalRowsUseTheSameRatioAsTheSeries() {
        val first = 0.5
        val ratio = 0.3
        val terms = 12
        val series = MeasureEngine.geometricSum(first, ratio, 20)
        val intervals = MeasureEngine.geometricIntervals(terms, first, ratio)
        val set = RealSet.fromIntervals(intervals)

        // The rows describe the entered series, not the hard-coded ½ example.
        assertEquals(first * ratio, intervals[1].length, 1e-12)
        val defaultRows = MeasureEngine.geometricIntervals(terms)
        assertTrue(
            "the ratio must change the rows",
            kotlin.math.abs(defaultRows[1].length - intervals[1].length) > 0.01,
        )
        // The displayed total is exactly the partial sum with the same number
        // of terms, and for a convergent ratio it is just short of the limit.
        assertEquals(series.partialSums[terms - 1], set.measure, 1e-12)
        assertEquals(series.limit, set.measure, 1e-6)
        assertTrue("the finite rows should stop short of the limit", set.measure < series.limit)
    }

    @Test fun aNegativeRatioSeriesHasSignedSumsButNoIntervalLengths() {
        // Finding 10-3: the signed series is fine (limit 1/3, alternating
        // partial sums), but its terms cannot be interval lengths. The old
        // code laid them end to end anyway, the reversed intervals were
        // dropped by fromIntervals, and the merged measure was 0.5.
        val series = MeasureEngine.geometricSum(0.5, -0.5, 20)
        assertEquals(1.0 / 3.0, series.limit, 1e-12)
        assertEquals(0.5, series.partialSums[0], 1e-12)
        assertEquals(0.25, series.partialSums[1], 1e-12)
        assertEquals(0.375, series.partialSums[2], 1e-12)
        assertThrows(IllegalArgumentException::class.java) {
            MeasureEngine.geometricIntervals(12, 0.5, -0.5)
        }
    }

    @Test fun aNegativeFirstTermHasNoIntervalLengths() {
        // Finding 10-3: lengths would all be negative; the signed series
        // limit is still -1.
        val series = MeasureEngine.geometricSum(-0.5, 0.5, 20)
        assertEquals(-1.0, series.limit, 1e-12)
        assertThrows(IllegalArgumentException::class.java) {
            MeasureEngine.geometricIntervals(12, -0.5, 0.5)
        }
    }

    @Test fun aZeroRatioStillLaysItsIntervals() {
        // Finding 10-3 guard: nonnegative lengths are unchanged, and a zero
        // ratio leaves a single interval whose length is the partial sum.
        val intervals = MeasureEngine.geometricIntervals(3, 0.5, 0.0)
        val set = RealSet.fromIntervals(intervals)
        assertEquals(0.5, set.measure, 1e-12)
        assertEquals(
            MeasureEngine.geometricSum(0.5, 0.0, 3).partialSums[2],
            set.measure,
            1e-12,
        )
    }

    @Test fun aZeroFirstTermConvergesToZeroForAnyFiniteRatio() {
        // Finding 10-4: every term is 0, so the limit is 0 even when
        // |ratio| >= 1. The old limit test required |ratio| < 1 and returned
        // NaN (and 0 / 0 at ratio 1).
        for (ratio in listOf(2.0, 1.0, -5.0, 0.5)) {
            val series = MeasureEngine.geometricSum(0.0, ratio, 5)
            assertEquals("limit for ratio $ratio", 0.0, series.limit, 0.0)
            assertTrue("converged for ratio $ratio", series.converged)
            assertTrue(series.partialSums.all { it == 0.0 })
        }
    }

    @Test fun divergentAndNonFiniteRatiosHaveNoLimit() {
        // Finding 10-4: |ratio| >= 1 with a nonzero first term diverges, and
        // a non-finite ratio is not rescued by first == 0 (the second term
        // would be 0 * Infinity = NaN). NaN remains the no-limit sentinel.
        for ((first, ratio) in listOf(
            0.5 to 1.0,
            0.5 to 2.0,
            0.5 to -1.0,
            0.5 to Double.POSITIVE_INFINITY,
            0.5 to Double.NaN,
            0.0 to Double.POSITIVE_INFINITY,
            0.0 to Double.NaN,
        )) {
            val series = MeasureEngine.geometricSum(first, ratio, 5)
            assertTrue("limit should be NaN for first=$first ratio=$ratio", series.limit.isNaN())
            assertFalse("should not converge for first=$first ratio=$ratio", series.converged)
        }
        // The convergent positive case is unchanged.
        assertEquals(1.0, MeasureEngine.geometricSum(0.5, 0.5, 20).limit, 1e-12)
        assertTrue(MeasureEngine.geometricSum(0.5, 0.5, 20).converged)
    }

    @Test fun theDefaultRatioKeepsTheOriginalRowsAndNumbers() {
        val series = MeasureEngine.geometricSum(0.5, 0.5, 20)
        val set = RealSet.fromIntervals(MeasureEngine.geometricIntervals(12))
        assertEquals(1.0, series.limit, 1e-12)
        assertEquals(0.999755859375, set.measure, 1e-12)
        assertEquals(series.partialSums[11], set.measure, 1e-12)
        assertEquals(0.25, MeasureEngine.geometricIntervals(12)[1].length, 1e-12)
    }

    @Test fun theRiemannSumsComeTogetherForAContinuousFunction() {
        // The integral of sin from 0 to 1 is 1 − cos(1).
        val exact = 1.0 - kotlin.math.cos(1.0)
        val coarse = MeasureEngine.riemannSums({ x -> kotlin.math.sin(x) }, 0.0, 1.0, 32, 8)!!
        val fine = MeasureEngine.riemannSums({ x -> kotlin.math.sin(x) }, 0.0, 1.0, 512, 8)!!
        assertTrue("the lower sum should be under the integral", coarse.lower < exact)
        assertTrue("the upper sum should be over the integral", coarse.upper > exact)
        // The gap between the sums shrinks as the partition is refined.
        assertTrue(
            "the gap should shrink (${coarse.upper - coarse.lower} against " +
                "${fine.upper - fine.lower})",
            (fine.upper - fine.lower) < (coarse.upper - coarse.lower),
        )
        assertTrue("the fine sums should be close to the integral", fine.lower > exact - 0.01)
    }

    @Test fun theRulerFunctionHasAPositiveFiniteGapThatShrinksWithRefinement() {
        // A single finite partition leaves a positive gap, so it cannot decide
        // integrability on its own. What matters is that the gap shrinks as the
        // partition is refined: the upper sums tend to 0 and the integral is 0.
        val ruler: (Double) -> Double = { x ->
            val fraction = x - kotlin.math.floor(x)
            if (fraction <= 1e-9) {
                1.0
            } else {
                val q = (1.0 / fraction).toInt()
                if (kotlin.math.abs(q * fraction - 1.0) < 1e-6) 1.0 / q else 0.0
            }
        }
        val coarse = MeasureEngine.riemannSums(ruler, 0.0, 1.0, 16, 16)!!
        val fine = MeasureEngine.riemannSums(ruler, 0.0, 1.0, 256, 16)!!
        // The lower sums are almost zero, because the function is zero almost
        // everywhere, while the upper sums fall as the partition is refined.
        assertTrue("the lower sums are almost zero", coarse.lower < 0.2)
        assertTrue(
            "the upper sums should fall (${coarse.upper} against ${fine.upper})",
            fine.upper < coarse.upper,
        )
        assertTrue(
            "the gap should shrink (${coarse.upper - coarse.lower} against " +
                "${fine.upper - fine.lower})",
            (fine.upper - fine.lower) < (coarse.upper - coarse.lower),
        )
    }

    @Test fun aFiniteSpikeHasZeroIntegralEvenWhenSampled() {
        val spike = MeasureEngine.spikeFunction(listOf(0.5))
        assertEquals(1.0, spike(0.5), 0.0)
        assertEquals(0.0, spike(0.5 + 1e-13), 0.0)
        assertEquals(0.0, MeasureEngine.finitePointSpikeIntegral(listOf(0.5)), 0.0)
        val sums = MeasureEngine.riemannSums(spike, 0.0, 1.0, 200, 4)!!
        assertTrue("a sampled upper sum need not be the integral", sums.upper > 0.0)
    }

    @Test fun aFiniteSetIsANullSet() {
        assertTrue(MeasureEngine.isNull(RealSet.of(doubleArrayOf(0.5, 0.5))))
        assertFalse(MeasureEngine.isNull(RealSet.of(doubleArrayOf(0.0, 1.0))))
    }

    // ------------------------------------------------------------- topology

    @Test fun aClosedIntervalIsClosedButNotOpen() {
        val set = RealSet.of(doubleArrayOf(0.0, 1.0))
        assertTrue("a closed interval is closed", set.isClosed())
        assertFalse("a closed interval is not open", set.isOpen())
    }

    @Test fun anOpenIntervalIsOpenButNotClosed() {
        val set = RealSet.fromIntervals(listOf(Interval(0.0, 1.0, openFrom = true, openTo = true)))
        assertTrue("an open interval is open", set.isOpen())
        assertFalse("an open interval is not closed", set.isClosed())
        assertTrue("the closure of an open interval is closed", set.closure().isClosed())
        assertEquals(1.0, set.measure, 1e-12)
    }

    @Test fun aClosedBoundedSetIsCompact() {
        val set = RealSet.of(doubleArrayOf(0.0, 1.0))
        assertTrue("a closed bounded set is compact", set.isCompact())
        assertFalse(
            "an unbounded set is not compact",
            RealSet.of(doubleArrayOf(0.0, Double.POSITIVE_INFINITY)).isCompact(),
        )
    }

    @Test fun intervalsMissingTheirSharedPointAreDisconnected() {
        val set = RealSet.fromIntervals(
            listOf(
                Interval(0.0, 1.0, openFrom = true, openTo = true),
                Interval(1.0, 2.0, openFrom = true, openTo = true),
            ),
        )
        assertFalse("(0,1) ∪ (1,2) is separated by the missing point 1", set.isConnected())
        assertEquals("[0, 2]", set.derivedSet().render())
    }

    @Test fun theDerivedSetContainsAllLimitPointsNotJustEndpoints() {
        val closed = RealSet.of(doubleArrayOf(0.0, 1.0))
        assertEquals("[0, 1]", closed.derivedSet().render())
        assertTrue(RealSet.of(doubleArrayOf(0.5, 0.5)).derivedSet().isEmpty)
    }

    @Test fun anIntervalIsConnectedButTwoPiecesAreNot() {
        assertTrue("one interval is connected", RealSet.of(doubleArrayOf(0.0, 1.0)).isConnected())
        assertFalse(
            "two separated pieces are not connected",
            RealSet.fromIntervals(
                listOf(Interval.closed(0.0, 1.0), Interval.closed(2.0, 3.0)),
            ).isConnected(),
        )
    }

    @Test fun theInteriorAndTheClosureAreRight() {
        val set = RealSet.fromIntervals(
            listOf(Interval.closed(0.0, 1.0), Interval.closed(2.0, 3.0)),
        )
        assertEquals(2, set.interior().intervals.size)
        assertEquals(0.0, set.interior().intervals[0].from, 1e-12)
        assertEquals(1.0, set.interior().intervals[0].to, 1e-12)
        // The boundary is the four ends.
        assertEquals(4, set.boundary().intervals.size)
    }

    @Test fun aFiniteSpaceHasItsOpenSets() {
        // A valid nested-neighbourhood topology: {a}, {a,b}, {a,b,c}.
        val space = FiniteSpace(
            points = listOf("a", "b", "c"),
            neighbourhoods = listOf(listOf(0), listOf(0, 1), listOf(0, 1, 2)),
        )
        val open = space.openSets()
        assertEquals(4, open.size)
        assertTrue("the empty set is open", open.any { it.isEmpty() })
        assertTrue("the whole space is open", open.any { it.size == 3 })
        assertTrue("the smallest neighbourhood is open", open.any { it == setOf(0) })
        assertTrue("b alone is not open", open.none { it == setOf(1) })
    }

    @Test fun aFiniteSpaceCanBeDisconnected() {
        // The two-point space with the discrete topology splits into two open
        // parts, so it is not connected.
        val space = FiniteSpace(
            points = listOf("a", "b"),
            neighbourhoods = listOf(listOf(0), listOf(1)),
        )
        assertFalse("the discrete two-point space is not connected", space.isConnected())
        assertEquals(4, space.openSets().size)
    }

    @Test fun aFiniteSpaceFindsTheInteriorAndTheClosure() {
        val space = FiniteSpace(
            points = listOf("a", "b", "c"),
            neighbourhoods = listOf(listOf(0), listOf(0, 1), listOf(0, 1, 2)),
        )
        // The interior of {a, b} contains {a, b}, which is open.
        val interior = space.interior(setOf(0, 1))
        assertTrue("a is in the interior", 0 in interior)
        assertTrue("b is in the interior", 1 in interior)
        // The closure of {b} is {b, c}: every neighbourhood of c contains b.
        val closure = space.closure(setOf(1))
        assertTrue("b is in the closure of b", 1 in closure)
        assertTrue("c is in the closure of b", 2 in closure)
    }

    @Test fun theComplementOfASetIsRight() {
        val inside = RealSet.of(doubleArrayOf(1.0, 2.0))
        val outside = MeasureEngine.complement(inside, doubleArrayOf(0.0, 3.0))
        assertEquals(2, outside.intervals.size)
        assertTrue("the complement should not contain 1", !outside.contains(1.0))
        assertTrue("the complement should contain 0", outside.contains(0.0))
        assertTrue("the complement should contain 3", outside.contains(3.0))
        assertEquals(2.0, outside.measure, 1e-12)
    }

    @Test fun theHomeomorphismsCanBeUndone() {
        for (example in Homeomorphism.examples()) {
            // The disc/square example is two-dimensional and is checked by
            // theDiscAndSquareAreJoinedByTheRadialMap below (10-9); the old
            // test skipped it by name because its lambdas were placeholders.
            val map = example.map ?: continue
            val inverse = example.inverse ?: continue
            for (u in listOf(0.1, 0.35, 0.5, 0.72, 0.9)) {
                val back = map(inverse(u))
                assertEquals(
                    "the map and its inverse should undo each other for $u",
                    u,
                    back,
                    1e-9,
                )
            }
        }
    }

    @Test fun theDiscAndSquareAreJoinedByTheRadialMap() {
        // Finding 10-9: the filled disc (|(x,y)| <= 1) and the filled square
        // [-1, 1]² are joined by the radial map. The old example claimed
        // circle -> square with the scaling inverted: (√2/2, √2/2) went to
        // (0.5, 0.5), inside the square, not onto its boundary.
        val example = Homeomorphism.examples().last()
        assertEquals("A disc and a square", example.name)
        assertNull("a 2-D example has no 1-D map lambda", example.map)
        assertNull("a 2-D example has no 1-D inverse lambda", example.inverse)
        val map = example.mapPoint!!
        val inverse = example.inversePoint!!

        // A boundary point of the disc lands on the square's corner.
        val corner = map(kotlin.math.sqrt(2.0) / 2, kotlin.math.sqrt(2.0) / 2)
        assertEquals(1.0, corner.first, 1e-12)
        assertEquals(1.0, corner.second, 1e-12)
        // The centre stays put, and points on an axis keep their coordinate.
        assertEquals(0.0 to 0.0, map(0.0, 0.0))
        assertEquals(0.5, map(0.5, 0.0).first, 1e-12)
        assertEquals(0.0, map(0.5, 0.0).second, 1e-12)

        // Interior disc points land inside the square and round-trip.
        for ((x, y) in listOf(0.25 to 0.25, 0.1 to -0.4, -0.6 to 0.3, 0.0 to -0.9)) {
            val q = map(x, y)
            assertTrue("|q.x| <= 1 for ($x, $y)", abs(q.first) <= 1.0)
            assertTrue("|q.y| <= 1 for ($x, $y)", abs(q.second) <= 1.0)
            val back = inverse(q.first, q.second)
            assertEquals("round-trip x for ($x, $y)", x, back.first, 1e-12)
            assertEquals("round-trip y for ($x, $y)", y, back.second, 1e-12)
        }
        // Square points land in the disc and round-trip the other way too.
        for ((x, y) in listOf(1.0 to 0.25, -0.75 to -0.75, 0.3 to 1.0)) {
            val p = inverse(x, y)
            assertTrue("p should be in the unit disc", kotlin.math.hypot(p.first, p.second) <= 1.0 + 1e-12)
            val back = map(p.first, p.second)
            assertEquals("round-trip x for ($x, $y)", x, back.first, 1e-12)
            assertEquals("round-trip y for ($x, $y)", y, back.second, 1e-12)
        }
    }

    @Test fun theFirstHomeomorphismLandsInTheOpenInterval() {
        val example = Homeomorphism.examples().first()
        for (x in listOf(-5.0, -1.0, 0.0, 1.0, 5.0)) {
            val u = example.map!!(x)
            assertTrue("the image should be inside (0, 1), but it was $u", u > 0.0 && u < 1.0)
        }
    }

    @Test fun aClosedRectangleHasAnOpenInteriorAndClosedClosure() {
        val region = PlaneRegion(PlaneRegion.Kind.RECTANGLE, radius = 2.0)
        assertFalse("the rendered closed square is not open", region.isOpen())
        assertTrue(region.isClosed())
        assertTrue(region.interior().isOpen())
        assertFalse(region.interior().isClosed())
        assertTrue(region.closure().isClosed())
        assertFalse(region.boundary().isOpen())
        assertTrue(region.boundary().isClosed())
        assertEquals(0.0, region.boundary().area, 1e-12)
        assertTrue(region.boundary().interior().isEmptyRegion)
    }

    @Test fun aDiscIsOpenButNotClosed() {
        val region = PlaneRegion(PlaneRegion.Kind.DISC, radius = 2.0)
        assertTrue("a disc is open", region.isOpen())
        assertFalse("a disc is not closed", region.isClosed())
        assertTrue("a disc is connected", region.isConnected())
        assertEquals(4 * Math.PI, region.area, 1e-12)
    }
}
