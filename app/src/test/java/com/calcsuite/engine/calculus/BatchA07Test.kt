package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Batch A slice 07 regressions: 07-F1 poles, 07-F2 tangent/boundary/close roots, 07-F3 zero flood, 07-F4 cusp extrema. */
class BatchA07Test {

    private fun rootsOf(expr: String, from: String, to: String): List<Double> {
        val result = EquationEngine.solveRoots(expr, from, to)
        assertTrue("expected Ok for $expr, was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value.roots
    }

    private fun extremaPoints(expr: String, from: String, to: String): List<Triple<Double, Double, String>> {
        val result = EquationEngine.extrema(expr, from, to)
        assertTrue("expected Ok for $expr, was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value.points
    }

    // 07-F1: a pole is not a root.
    @Test fun tanPoleIsNotReportedAsRoot() {
        assertTrue(rootsOf("tan(x)", "1", "2").isEmpty())
    }

    @Test fun reciprocalPoleIsNotReportedAsRoot() {
        assertTrue(rootsOf("1/x", "-1", "2").isEmpty())
    }

    @Test fun genuineRootStillFound() {
        val roots = rootsOf("x^2 - 2", "0", "2")
        assertEquals(1, roots.size)
        assertEquals(1.4142135623730951, roots[0], 1e-9)
    }

    // 07-F2: tangent root found without grid luck.
    @Test fun tangentRootIsFound() {
        val roots = rootsOf("(x-1)^2", "-1", "2")
        assertTrue("expected a root near 1, was $roots", roots.any { abs(it - 1.0) < 1e-6 })
    }

    // 07-F2: root on the domain boundary.
    @Test fun domainBoundaryRootIsFound() {
        val roots = rootsOf("sqrt(x)", "-1", "3.7")
        assertTrue("expected a root near 0, was $roots", roots.any { abs(it) < 1e-6 })
    }

    // 07-F2: two roots inside one coarse scan cell.
    @Test fun closePairRootsAreBothFound() {
        val roots = rootsOf("(x-1.0002)*(x-1.0006)", "0", "2")
        assertTrue("expected root near 1.0002, was $roots", roots.any { abs(it - 1.0002) < 1e-6 })
        assertTrue("expected root near 1.0006, was $roots", roots.any { abs(it - 1.0006) < 1e-6 })
    }

    // 07-F3: identically-zero functions must not flood results.
    @Test fun identicallyZeroFunctionDoesNotFloodRoots() {
        val roots = rootsOf("0", "-1", "1")
        assertTrue("expected at most the segment endpoints, was ${roots.size} roots", roots.size <= 2)
    }

    @Test fun constantFunctionHasNoStationaryPoints() {
        assertTrue(extremaPoints("5", "-1", "1").isEmpty())
    }

    // 07-F4: cusp extremum of |x| at 0 is a local minimum.
    @Test fun cuspExtremumIsFound() {
        val points = extremaPoints("abs(x)", "-2", "2")
        assertTrue(
            "expected a minimum at 0, was $points",
            points.any { abs(it.first) < 1e-6 && it.third.contains("minimum", ignoreCase = true) },
        )
    }

    @Test fun smoothExtremumStillFound() {
        val points = extremaPoints("x^2", "-2", "2")
        assertTrue(points.any { abs(it.first) < 1e-9 && abs(it.second) < 1e-9 })
    }
}
