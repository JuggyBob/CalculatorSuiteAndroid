package com.calcsuite.ui.tools.algebra

import com.calcsuite.engine.algebra.inequality.InequalityMode
import com.calcsuite.engine.algebra.inequality.PlanePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Regression tests for slice-20 Medium findings (Batch F). */
class Slice20MediumTest {

    // ---- 20-F11: plane tick labels ------------------------------------------

    @Test
    fun f11_zoomedTickLabelsAreNotDuplicated() {
        val step = gridStep(0.4)
        assertEquals(0.05, step, 1e-12)
        assertEquals("0.05", formatTick(0.05, step, Locale.US))
        assertEquals("0.10", formatTick(0.10, step, Locale.US))
        assertEquals("0.00", formatTick(-0.0, step, Locale.US))
    }

    @Test
    fun f11_tickLabelsUseLocaleDecimalMark() {
        assertEquals("0,05", formatTick(0.05, 0.05, Locale.GERMANY))
        assertEquals("2", formatTick(2.0, 2.0, Locale.US))
        assertEquals(2, tickDecimals(0.05))
        assertEquals(1, tickDecimals(0.5))
        assertEquals(0, tickDecimals(2.0))
    }

    // ---- 20-F04: plane corner count and initial fit --------------------------

    @Test
    fun f04_cornerCountOnlyForBoundedFeasibleRegions() {
        assertEquals(4, planeCornerCount(feasible = true, unbounded = false, regionSize = 4))
        assertNull(planeCornerCount(feasible = true, unbounded = true, regionSize = 4))
        assertNull(planeCornerCount(feasible = false, unbounded = false, regionSize = 0))
        assertNull(planeCornerCount(feasible = true, unbounded = false, regionSize = 1))
    }

    @Test
    fun f04_fitPlaneViewExpandsToIncludeOutsideRegion() {
        val region = listOf(
            PlanePoint(100.0, 0.0),
            PlanePoint(110.0, 0.0),
            PlanePoint(110.0, 10.0),
            PlanePoint(100.0, 10.0),
        )
        val fitted = fitPlaneView(region, PlaneView.Default)
        assertTrue(fitted.xMin <= 100.0 && fitted.xMax >= 110.0)
        assertTrue(fitted.yMin <= 0.0 && fitted.yMax >= 10.0)
    }

    @Test
    fun f04_fitPlaneViewKeepsViewWhenInsideOrEmpty() {
        assertEquals(PlaneView.Default, fitPlaneView(listOf(PlanePoint(1.0, 1.0)), PlaneView.Default))
        assertEquals(PlaneView.Default, fitPlaneView(emptyList(), PlaneView.Default))
    }

    // ---- 20-F06: probe point parsing -----------------------------------------

    @Test
    fun f06_probeCoordinatesAcceptCommaDecimals() {
        assertEquals(1.5, parseProbeCoordinate("1,5")!!, 1e-12)
        assertEquals(PlanePoint(1.5, -2.5), probePointOrNull("1,5", "-2,5"))
    }

    @Test
    fun f06_probeCoordinatesRejectNonFiniteOrBlank() {
        assertNull(parseProbeCoordinate("NaN"))
        assertNull(parseProbeCoordinate("Infinity"))
        assertNull(probePointOrNull("1,5", ""))
        assertNull(probePointOrNull("x", "1"))
    }

    // ---- 20-F09: hidden inequality expressions -------------------------------

    @Test
    fun f09_onlyVisibleExpressionsFeedTheSolver() {
        val lines = listOf("x > 1", "y > 2", "x < 3")
        assertEquals("x > 1", activeInequalityExpressions(lines, InequalityMode.SINGLE))
        assertEquals("x > 1\ny > 2", activeInequalityExpressions(lines, InequalityMode.TWO_VARIABLE))
        assertEquals("x > 1\ny > 2\nx < 3", activeInequalityExpressions(lines, InequalityMode.SYSTEM))
        assertEquals(1, inequalityVisibleCount(InequalityMode.COMPOUND, 3))
        assertEquals(2, inequalityVisibleCount(InequalityMode.SYSTEM, 1))
    }
}
