package com.calcsuite.engine.algebra.inequality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for mathematical feasibility versus viewport clipping. */
class LinearSystem2DTest {

    private fun plane(input: String): PlaneSystem {
        val result = InequalitySolver.solve(input, InequalityMode.TWO_VARIABLE)
        assertTrue("expected a plane result for '$input' but got $result", result is InequalityResult.Plane)
        return (result as InequalityResult.Plane).system
    }

    @Test fun aHalfPlaneOutsideTheViewportIsStillFeasibleAndUnbounded() {
        val system = plane("x > 100")
        assertTrue(system.feasible)
        assertTrue(system.unbounded)
        assertFalse("the plotting polygon must not be used as an emptiness test", system.region.isEmpty())
        assertTrue(system.region.any { it.x > 100.0 })
    }

    @Test fun contradictoryStrictHalfPlanesHaveNoBoundaryOnlySolution() {
        val system = plane("x > 0\nx < 0")
        assertFalse(system.feasible)
        assertFalse(system.unbounded)
        assertTrue(system.region.isEmpty())
    }

    @Test fun aStrictAndNonStrictPairMeetingOnlyAtTheBoundaryIsEmpty() {
        val system = plane("x > 0\nx <= 0")
        assertFalse(system.feasible)
        assertTrue(system.region.isEmpty())
    }

    @Test fun aConstantFalseConstraintIsInfeasibleWithoutAViewport() {
        val system = plane("x^0 < 0")
        assertFalse(system.feasible)
        assertTrue(system.region.isEmpty())
    }

    @Test fun aBoundedFeasibleRectangleIsNotReportedUnbounded() {
        val system = plane("x >= 0\nx <= 10\ny >= 0\ny <= 10")
        assertTrue(system.feasible)
        assertFalse(system.unbounded)
        assertFalse(system.region.isEmpty())
        assertEquals(4, system.region.distinct().size)
    }

    @Test fun aNonStrictLineWithAFreeDirectionIsFeasibleAndUnbounded() {
        val system = plane("x >= 0\nx <= 0")
        assertTrue(system.feasible)
        assertTrue(system.unbounded)
        assertFalse(system.region.isEmpty())
    }
}
