package com.calcsuite.ui.tools.calculus

import com.calcsuite.engine.advanced.ComplexNum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the complex-plane drawing helpers: splitting a sampled curve
 * into pieces at failed samples (29-4), grid ticks starting at the window
 * edge (17-F9), and the finiteness guard for marked points.
 */
class ComplexPlaneViewTest {

    private fun z(re: Double) = ComplexNum(re, 0.0)

    @Test fun piecesSplitWhereASampleFailedToEvaluate() {
        val pieces = splitComplexPieces(listOf(z(0.0), z(1.0), null, z(2.0), z(3.0)))
        assertEquals(listOf(listOf(z(0.0), z(1.0)), listOf(z(2.0), z(3.0))), pieces)
    }

    @Test fun nonFiniteSamplesSplitPieces() {
        val samples = listOf(
            z(0.0), z(1.0),
            ComplexNum(Double.NaN, 0.0),
            z(2.0), z(3.0),
            ComplexNum(0.0, Double.POSITIVE_INFINITY),
            z(4.0), z(5.0),
        )
        assertEquals(
            listOf(listOf(z(0.0), z(1.0)), listOf(z(2.0), z(3.0)), listOf(z(4.0), z(5.0))),
            splitComplexPieces(samples),
        )
    }

    @Test fun anIsolatedValidSampleBetweenFailuresFormsNoPiece() {
        val pieces = splitComplexPieces(listOf(null, z(0.0), null, z(1.0), z(2.0)))
        assertEquals(listOf(listOf(z(1.0), z(2.0))), pieces)
    }

    @Test fun anUnbrokenRunStaysOnePieceAndEmptyInputGivesNoPieces() {
        assertEquals(
            listOf(listOf(z(0.0), z(1.0), z(2.0))),
            splitComplexPieces(listOf(z(0.0), z(1.0), z(2.0))),
        )
        assertTrue(splitComplexPieces(emptyList()).isEmpty())
        assertTrue(splitComplexPieces(listOf(null, null)).isEmpty())
    }

    @Test fun verticalGridTicksIncludeValuesLeftOfTheCentre() {
        // Default span-8 window: the old centre-based start missed -4 and -2.
        assertEquals(listOf(-4.0, -2.0, 0.0, 2.0, 4.0), complexGridTicks(-4.0, 4.0, 2.0))
        // Panned window: ticks still start at floor(min/step)*step.
        assertEquals(listOf(-6.0, -4.0, -2.0, 0.0, 2.0), complexGridTicks(-5.3, 2.7, 2.0))
    }

    @Test fun gridTicksAreEmptyForADegenerateStep() {
        assertTrue(complexGridTicks(-4.0, 4.0, 0.0).isEmpty())
        assertTrue(complexGridTicks(-4.0, 4.0, -1.0).isEmpty())
        assertTrue(complexGridTicks(-4.0, 4.0, Double.NaN).isEmpty())
    }

    @Test fun nonFiniteMarkedPointsAreNotDrawable() {
        assertTrue(isFinitePoint(ComplexNum(1.0, -2.0)))
        assertFalse(isFinitePoint(ComplexNum(Double.NaN, 0.0)))
        assertFalse(isFinitePoint(ComplexNum(0.0, Double.NaN)))
        assertFalse(isFinitePoint(ComplexNum(Double.POSITIVE_INFINITY, 0.0)))
        assertFalse(isFinitePoint(ComplexNum(0.0, Double.NEGATIVE_INFINITY)))
    }
}
