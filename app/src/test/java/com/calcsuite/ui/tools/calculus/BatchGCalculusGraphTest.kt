package com.calcsuite.ui.tools.calculus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

/**
 * Batch G regression tests for the calculus graphing Mediums.
 *
 * The drawing code itself (DrawScope) cannot run in a plain unit test, so
 * the break/ordering decisions are pinned here as pure logic, using the
 * exact sample grids and pixel mappings of the reported repros.
 */
class BatchGCalculusGraphTest {

    // ---- 29-9: integral shading range (reversed limits) ----

    @Test fun orderedIntegralRangeHandlesReversedLimits29_9() {
        assertEquals(0.0 to 3.0, orderedIntegralRange(3.0, 0.0, -10.0, 10.0))
        assertEquals(-1.0 to 1.0, orderedIntegralRange(-1.0, 1.0, -10.0, 10.0))
        assertEquals(-10.0 to 10.0, orderedIntegralRange(20.0, -20.0, -10.0, 10.0))
        assertEquals(null, orderedIntegralRange(2.0, 2.0, -10.0, 10.0))
        assertEquals(null, orderedIntegralRange(15.0, 20.0, -10.0, 10.0))
        assertEquals(null, orderedIntegralRange(Double.NaN, 1.0, -10.0, 10.0))
    }

    // ---- 29-10 / 17-F2: pixel-jump breaks in drawCurve ----

    // Screen y for the default [-10, 10]^2 view on an 800 px tall canvas.
    private fun pyDefault(y: Double) = (10.0 - y) * 40.0

    @Test fun cbrtPolePairBreaks29_10() {
        // Reported repro: cbrt(1/(x-0.37)), consecutive samples at
        // x=0.350 (y=-3.68) and x=0.375 (y=5.85); midpoint x=0.3625 has
        // y=-5.11, far off the chord. Both neighbours are inside the
        // old keep-window, so the old code joined them.
        val prevPy = pyDefault(Math.cbrt(1.0 / (0.350 - 0.37)))
        val currPy = pyDefault(Math.cbrt(1.0 / (0.375 - 0.37)))
        val midPy = pyDefault(Math.cbrt(1.0 / (0.3625 - 0.37)))
        assertTrue(shouldBreakCurveSegment(prevPy, currPy, midPy, 800.0))
    }

    @Test fun stepJumpBreaks29_10() {
        // -20 for x < 0, +20 for x >= 0, on the default view: both kept
        // by the old [-H, 2H] window and joined across the step.
        assertTrue(
            shouldBreakCurveSegment(pyDefault(-20.0), pyDefault(20.0), pyDefault(20.0), 800.0),
        )
        // A smaller step (0 -> 3 world units) is a jump too.
        assertTrue(
            shouldBreakCurveSegment(pyDefault(0.0), pyDefault(3.0), pyDefault(3.0), 800.0),
        )
    }

    @Test fun undefinedMidpointBreaksOnlyOnHugeJumps29_10() {
        // Huge jump with no usable midpoint (pole sampled exactly): break.
        assertTrue(shouldBreakCurveSegment(100.0, 900.0, null, 800.0))
        // Small step with no midpoint probe needed: keep.
        assertFalse(shouldBreakCurveSegment(100.0, 150.0, null, 800.0))
        assertFalse(shouldBreakCurveSegment(100.0, 900.0, 500.0, 800.0))
    }

    @Test fun steepContinuousSlopeIsKept29_10() {
        // f(x) = 200x on the default view: samples at x=0 (y=0) and
        // x=0.025 (y=5) jump 200 px, but the midpoint lies on the chord.
        assertFalse(
            shouldBreakCurveSegment(pyDefault(0.0), pyDefault(5.0), pyDefault(2.5), 800.0),
        )
    }

    @Test fun cbrtGridBreaksExactlyOnceAcrossThePole29_10() {
        // Full drawCurve grid for the default view at 1200x800 (800 steps).
        val breaks = mutableListOf<Pair<Double, Double>>()
        var prev: Triple<Double, Double, Double>? = null
        for (i in 0..800) {
            val x = -10.0 + 20.0 * i / 800
            val py = pyDefault(Math.cbrt(1.0 / (x - 0.37)))
            if (py < -800.0 || py > 1600.0) {
                prev = null
                continue
            }
            val p = prev
            if (p != null && abs(py - p.third) > 800.0 * 0.10) {
                val midX = (p.first + x) / 2.0
                val rawMid = pyDefault(Math.cbrt(1.0 / (midX - 0.37)))
                val midPy = if (rawMid in -800.0..1600.0) rawMid else null
                if (shouldBreakCurveSegment(p.third, py, midPy, 800.0)) {
                    breaks.add(p.first to x)
                }
            }
            prev = Triple(x, Math.cbrt(1.0 / (x - 0.37)), py)
        }
        assertEquals(1, breaks.size)
        assertEquals(0.35, breaks[0].first, 1e-9)
        assertEquals(0.375, breaks[0].second, 1e-9)
    }

    @Test fun zoomedReciprocalBreaksExactlyOnce17_F2_29_10() {
        // 17-F2: 1/(x-0.05) on [-50, 50]^2, 1080 px wide (720 steps),
        // 720 px tall. Samples (0, -20) -> (0.139, 11.25) were joined.
        fun py(y: Double) = (50.0 - y) * 7.2
        val breaks = mutableListOf<Pair<Double, Double>>()
        var prev: Triple<Double, Double, Double>? = null
        for (i in 0..720) {
            val x = -50.0 + 100.0 * i / 720
            val py = py(1.0 / (x - 0.05))
            if (py < -720.0 || py > 1440.0) {
                prev = null
                continue
            }
            val p = prev
            if (p != null && abs(py - p.third) > 720.0 * 0.10) {
                val midX = (p.first + x) / 2.0
                val rawMid = py(1.0 / (midX - 0.05))
                val midPy = if (rawMid in -720.0..1440.0) rawMid else null
                if (shouldBreakCurveSegment(p.third, py, midPy, 720.0)) {
                    breaks.add(p.first to x)
                }
            }
            prev = Triple(x, 1.0 / (x - 0.05), py)
        }
        assertEquals(1, breaks.size)
        assertTrue("break must straddle the pole", breaks[0].first < 0.05 && breaks[0].second > 0.05)
    }

    @Test fun sin100GridHasNoFalseBreaks29_10() {
        // Guard against over-breaking: sin(100x) on the default view at
        // 1080x720 is steep and aliased (29-15, unchanged) but continuous;
        // its midpoint deviation stays below the jump threshold.
        fun py(y: Double) = (10.0 - y) * 36.0
        var breaks = 0
        var prev: Triple<Double, Double, Double>? = null
        for (i in 0..720) {
            val x = -10.0 + 20.0 * i / 720
            val py = py(sin(100.0 * x))
            if (py < -720.0 || py > 1440.0) {
                prev = null
                continue
            }
            val p = prev
            if (p != null && abs(py - p.third) > 720.0 * 0.10) {
                val rawMid = py(sin(100.0 * (p.first + x) / 2.0))
                val midPy = if (rawMid in -720.0..1440.0) rawMid else null
                if (shouldBreakCurveSegment(p.third, py, midPy, 720.0)) breaks++
            }
            prev = Triple(x, sin(100.0 * x), py)
        }
        assertEquals(0, breaks)
    }

    // ---- 29-12: ODE blow-up pixel jumps (OdeGraph) ----

    @Test fun odeBlowUpPairIsPixelJump29_12() {
        // Square 900 px canvas, span 12 centred on the origin (the
        // OdeGraph mapping): y' = y^2 solution 1/(1-x) across x=1.
        fun px(x: Double) = 450.0 + x / (12.0 / 900.0)
        fun py(y: Double) = 450.0 - y / (12.0 / 900.0)
        assertTrue(
            isPixelJump(px(0.98), py(50.0), px(1.02), py(-50.0), 900.0),
        )
        // A normal solver step stays connected.
        assertFalse(
            isPixelJump(px(0.0), py(0.0), px(0.04), py(1.0416666666666667), 900.0),
        )
        // Non-finite screen points never join to their neighbour.
        assertTrue(isPixelJump(0.0, 0.0, Double.NaN, 0.0, 900.0))
    }

    // ---- 29-11: OdeCurve.dashed honoured ----

    @Test fun numericalCurveGetsDashEffect29_11() {
        assertNotNull(odeCurveDashPathEffect(dashed = true, density = 2f))
        assertNull(odeCurveDashPathEffect(dashed = false, density = 2f))
    }

    // ---- 29-16: PlotViewport.fitting on a non-square canvas ----

    @Test fun fittingWideCanvasShowsEveryPoint29_16() {
        val points = listOf(0.0 to 0.0, 10.0 to 10.0)
        val fitted = PlotViewport.fitting(points, widthPx = 1000.0, heightPx = 200.0)
        // Needs span >= 10 * (1000/200) * 1.16 so the visible height
        // (span * 200/1000 = 11.6) covers the y-range 10 with margin.
        assertEquals(58.0, fitted.span, 1e-9)
        val (yMin, yMax) = fitted.verticalRange(200.0, 1000.0)
        assertTrue(yMin <= 0.0 && yMax >= 10.0)
        assertTrue(fitted.xMin <= 0.0 && fitted.xMax >= 10.0)
        // Square-canvas behaviour (the current callers) is unchanged.
        assertEquals(11.6, PlotViewport.fitting(points).span, 1e-9)
    }

    @Test fun fittingExtremePointsFallBack29_16() {
        // Finite points whose range overflows double: fall back, never
        // return an infinite-span window.
        assertEquals(
            PlotViewport.Default,
            PlotViewport.fitting(listOf(-1e308 to 0.0, 1e308 to 0.0)),
        )
        // Same-sign extremes must not overflow the centre to infinity.
        val single = PlotViewport.fitting(listOf(1e308 to 1e308))
        assertEquals(1e308, single.centreX, 0.0)
        assertTrue(single.span.isFinite())
    }

    // ---- Low companions in the same files ----

    @Test fun slopeDirectionOverflow29_22() {
        val steep = slopeDirection(1e200)
        assertEquals(-1.0, steep.second, 1e-12)
        assertTrue(abs(steep.first) < 1e-150)
        assertEquals(1.0, kotlin.math.hypot(steep.first, steep.second), 1e-12)
        val huge = slopeDirection(1e308)
        assertEquals(-1.0, huge.second, 1e-12)
        // Ordinary slopes are unchanged.
        val flat = slopeDirection(0.0)
        assertEquals(1.0, flat.first, 1e-12)
        assertEquals(0.0, flat.second, 1e-12)
    }

    @Test fun combinedPanZoomUsesNewScale29_21() {
        // Pan 100x60 px together with a 2x pinch about the centre of a
        // 1000x600 canvas: pan must convert with the NEW spans (10/1000,
        // 10/600), not the old ones, or the picture drifts by the zoom.
        val v = GraphViewport.transform(
            GraphView.Default, 500.0, 300.0, 100.0, 60.0, 2.0, 1000.0, 600.0,
        )
        assertEquals(-6.0, v.xMin, 1e-9)
        assertEquals(4.0, v.xMax, 1e-9)
        assertEquals(-4.0, v.yMin, 1e-9)
        assertEquals(6.0, v.yMax, 1e-9)
    }

    // 17-F8 (Batch J): the tick list behind CalculusGraph labels and grid
    // lines starts at the first step multiple at or below the minimum, so
    // ticks left/below an off-centre window edge are included.
    @Test fun gridTicksStartAtOrBelowTheWindowEdge17_F8() {
        // 4.0 is outside the window, so the list stops at 2.0.
        assertEquals(
            listOf(-4.0, -2.0, 0.0, 2.0),
            gridTickValues(-3.2, 3.2, 2.0),
        )
        assertEquals(
            listOf(-4.0, -2.0, 0.0, 2.0, 4.0),
            gridTickValues(-3.2, 4.0, 2.0),
        )
        assertEquals(
            listOf(0.0, 0.5, 1.0, 1.5, 2.0),
            gridTickValues(0.0, 2.0, 0.5),
        )
        assertEquals(listOf(-10.0, -5.0, 0.0, 5.0, 10.0), gridTickValues(-10.0, 10.0, 5.0))
    }

    @Test fun gridTicksAreEmptyForDegenerateInput17_F8() {
        assertTrue(gridTickValues(0.0, 10.0, 0.0).isEmpty())
        assertTrue(gridTickValues(0.0, 10.0, -1.0).isEmpty())
        assertTrue(gridTickValues(10.0, 0.0, 1.0).isEmpty())
        assertTrue(gridTickValues(Double.NaN, 10.0, 1.0).isEmpty())
        assertTrue(gridTickValues(0.0, Double.POSITIVE_INFINITY, 1.0).isEmpty())
    }
}
