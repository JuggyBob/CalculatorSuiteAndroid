package com.calcsuite.engine.advanced

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.CalculusParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L slice 08 regression tests for finding 08-18: PDE explanation
 * prose that misstated the schemes (the numeric core was correct).
 */
class BatchL08PdeTest {

    private fun parse(text: String) =
        (CalculusParser.parse(text) as CalcResult.Ok).value

    @Test
    fun heatAndWaveStepsStateBothTruncationOrders() {
        // 08-18: the heat scheme is O(dt) in time, the wave scheme O(dt^2);
        // both are O(dx^2) in space. The old step claimed only the space order.
        val heat = PdeEngine.solve1D(
            kind = PdeKind.HEAT,
            initial = parse("sin(pi*x)"),
            variable = "x",
            length = 1.0,
            spaceSteps = 4,
            timeSteps = 2,
            timeEnd = 0.01,
            left = 0.0,
            right = 0.0,
            alpha = 0.1,
            speed = 1.0,
        )!!
        val heatSteps = heat.steps.joinToString(" ")
        assertTrue(
            "the heat step should state both orders, but was: " + heatSteps,
            heatSteps.contains("order Δt in time and Δx² in space"),
        )
        assertFalse(
            "the old space-only claim must not remain: " + heatSteps,
            heatSteps.contains("carries a truncation error of order Δx² in space."),
        )

        val wave = PdeEngine.solve1D(
            kind = PdeKind.WAVE,
            initial = parse("sin(pi*x)"),
            variable = "x",
            length = 1.0,
            spaceSteps = 4,
            timeSteps = 2,
            timeEnd = 0.01,
            left = 0.0,
            right = 0.0,
            alpha = 0.1,
            speed = 1.0,
        )!!
        val waveSteps = wave.steps.joinToString(" ")
        assertTrue(
            "the wave step should state the dt^2 order, but was: " + waveSteps,
            waveSteps.contains("order Δt² in time for the wave equation"),
        )
    }

    @Test
    fun poissonProseStatesTheScaledSource() {
        // 08-18: the update is (neighbours - h^2 f)/4, i.e. the average
        // less h^2 f/4 - not "the average, less the source".
        assertTrue(
            "the Poisson description should carry h^2 f/4, but was: " + PdeKind.POISSON.description,
            PdeKind.POISSON.description.contains("less h²·f/4"),
        )
        val poisson = PdeEngine.solve2D(
            PdeKind.POISSON, parse("sin(pi*x)"), parse("1"), "x", "y", 1.0, 4, 500,
        )!!
        assertNotNull(poisson)
        val steps = poisson.steps.joinToString(" ")
        assertTrue(
            "the Poisson step should carry h^2 f/4, but was: " + steps,
            steps.contains("less h²·f/4"),
        )
        assertFalse(
            "the unscaled source claim must not remain: " + steps,
            steps.contains("less the source at that point"),
        )
    }

    @Test
    fun relaxationStepNamesTheSinglePointUpdate() {
        // 08-18: largestChange is the largest single-point update within
        // one Gauss-Seidel sweep, not a change between successive sweeps.
        val laplace = PdeEngine.solve2D(
            PdeKind.LAPLACE, parse("sin(pi*x)"), null, "x", "y", 1.0, 4, 500,
        )!!
        assertTrue("the fixture must converge", laplace.converged)
        val steps = laplace.steps.joinToString(" ")
        assertTrue(
            "the termination step should name the single-point update, but was: " + steps,
            steps.contains("largest single-point update in a sweep"),
        )
        assertFalse(
            "the successive-sweeps claim must not remain: " + steps,
            steps.contains("successive sweeps"),
        )
    }
}
