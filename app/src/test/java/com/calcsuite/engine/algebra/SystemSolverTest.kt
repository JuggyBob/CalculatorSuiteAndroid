package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * The system solver, checked against systems whose answers are known.
 */
class SystemSolverTest {

    private fun solve(
        first: String,
        second: String,
        method: SystemMethod = SystemMethod.Automatic,
    ): SystemAnswer {
        val result = SystemSolver.solve(first, second, method)
        assertTrue(
            "the system should be solved: " +
                ((result as? CalcResult.Err)?.error?.message ?: ""),
            result is CalcResult.Ok,
        )
        return (result as CalcResult.Ok).value
    }

    private fun assertClose(message: String, expected: Double, actual: Double) {
        assertEquals(message, expected, actual, 1e-8)
    }

    private fun assertExactPair(actual: Pair<BigDecimal, BigDecimal>, expectedX: String, expectedY: String) {
        assertEquals("x", 0, actual.first.compareTo(BigDecimal(expectedX)))
        assertEquals("y", 0, actual.second.compareTo(BigDecimal(expectedY)))
    }

    // ------------------------------------------------------- the quadratic case

    @Test fun aQuadraticSystemGivesBothRealSolutions() {
        // x² + y = 9 and x + y = 5.
        // The second equation gives y = 5 − x, and so x² − x − 4 = 0,
        // whose roots are (1 ± √17)/2.
        val answer = solve("x^2 + y = 9", "x + y = 5")
        assertEquals("there are two solutions", 2, answer.solutions.size)
        val root = Math.sqrt(17.0) / 2.0
        val expected = listOf(0.5 + root to 4.5 - root, 0.5 - root to 4.5 + root)
        for (solution in answer.solutions) {
            val match = expected.minByOrNull {
                kotlin.math.abs(it.first - solution.first.toDouble()) +
                    kotlin.math.abs(it.second - solution.second.toDouble())
            }
            assertNotNull("the solution should be one of the two", match)
            assertClose("x is right", match!!.first, solution.first.toDouble())
            assertClose("y is right", match.second, solution.second.toDouble())
        }
    }

    @Test fun theQuadraticSolutionsSatisfyBothEquations() {
        val answer = solve("x^2 + y = 9", "x + y = 5")
        for ((x, y) in answer.solutions) {
            val first = x.multiply(x).add(y)
            assertClose("the first equation holds", 9.0, first.toDouble())
            assertClose("the second equation holds", 5.0, x.add(y).toDouble())
        }
    }

    @Test fun theQuadraticSystemNamesBothSolutions() {
        val answer = solve("x^2 + y = 9", "x + y = 5")
        assertTrue("the answer says there are two", answer.message.contains("2 real solutions"))
        assertEquals("both solutions are verified", 2, answer.verification.size)
    }

    @Test fun anExplicitOneBeforeTheOtherIsReadTheSame() {
        val answer = solve("1x^2 + y = 9", "x + y = 5")
        assertEquals("there are two solutions", 2, answer.solutions.size)
    }

    @Test fun aCoefficientIsWrittenOutTheSameWayTheScreenDoesIt() {
        // The screen writes the system out from the six coefficients it asks
        // for: "2x + 3y = 12" and "1x + -1y = 1".
        val answer = solve("2x + 3y = 12", "1x + -1y = 1")
        assertEquals("there is one solution", 1, answer.solutions.size)
        assertClose("x is 3", 3.0, answer.solutions[0].first.toDouble())
        assertClose("y is 2", 2.0, answer.solutions[0].second.toDouble())
    }

    @Test fun aSystemWithOneRealSolutionGivesIt() {
        // (x − 1)² + y = 1 and x + y = 1.
        // The second equation gives y = 1 − x, so (x − 1)² = x, that is
        // x² − 3x + 1 = 0, whose roots are (3 ± √5)/2.
        val answer = solve("(x - 1)^2 + y = 1", "x + y = 1")
        assertEquals("there are two solutions", 2, answer.solutions.size)
        val root = Math.sqrt(5.0) / 2.0
        val expected = listOf(1.5 + root to 1.0 - (1.5 + root), 1.5 - root to 1.0 - (1.5 - root))
        for (solution in answer.solutions) {
            val match = expected.minByOrNull {
                kotlin.math.abs(it.first - solution.first.toDouble()) +
                    kotlin.math.abs(it.second - solution.second.toDouble())
            }
            assertNotNull("the solution should be one of the two", match)
            assertClose("x is right", match!!.first, solution.first.toDouble())
            assertClose("y is right", match.second, solution.second.toDouble())
        }
    }

    @Test fun aSystemWithNoRealSolutionSaysSo() {
        // x² + y = 0 and x + y = 0 give x² = x, which has real roots, so a
        // system with no real solution needs a different pair.
        // x² + y = 0 and x + y = 3 give x² − x + 3 = 0, whose discriminant
        // is 1 − 12, which is negative.
        val answer = solve("x^2 + y = 0", "x + y = 3")
        assertEquals("there is no real solution", SystemOutcome.NoRealSolution, answer.outcome)
        assertTrue("the answer says so", answer.solutions.isEmpty())
    }

    // 04-1: a leading minus applies after the power, so -x^2 is -(x^2).
    @Test fun aLeadingMinusAppliesAfterTheSquare() {
        // -x^2 + y = 0 and x + y = 1 give x^2 + x - 1 = 0, with roots
        // (-1 +/- sqrt(5))/2 and y = 1 - x for each root.
        val answer = solve("-x^2 + y = 0", "x + y = 1")
        assertEquals("there are two solutions", 2, answer.solutions.size)
        val root = Math.sqrt(5.0) / 2.0
        val expected = listOf(
            -0.5 + root to 1.5 - root,
            -0.5 - root to 1.5 + root,
        )
        for (solution in answer.solutions) {
            val match = expected.minByOrNull {
                kotlin.math.abs(it.first - solution.first.toDouble()) +
                    kotlin.math.abs(it.second - solution.second.toDouble())
            }
            assertNotNull("the solution should be one of the two", match)
            assertClose("x is right", match!!.first, solution.first.toDouble())
            assertClose("y is right", match.second, solution.second.toDouble())
        }
    }

    @Test fun aParenthesisedNegativeBaseIsStillSquared() {
        // (-x)^2 is x^2, so this is x^2 + y = 0 with x + y = 1, which is
        // x^2 - x + 1 = 0 and has no real root.
        val answer = solve("(-x)^2 + y = 0", "x + y = 1")
        assertEquals("there is no real solution", SystemOutcome.NoRealSolution, answer.outcome)
        assertTrue("the answer says so", answer.solutions.isEmpty())
    }

    @Test fun aNegativeConstantPowerIsNegative() {
        // -2^2 is -4, so the first equation is x + y = 7; with x - y = 1
        // the solution is x = 4, y = 3.
        val answer = solve("-2^2 + x + y = 3", "x - y = 1")
        assertEquals("there is one solution", 1, answer.solutions.size)
        assertClose("x is 4", 4.0, answer.solutions[0].first.toDouble())
        assertClose("y is 3", 3.0, answer.solutions[0].second.toDouble())
    }

    // 04-2: an equation with an xy term cannot be solved for y on its own.
    @Test fun substitutionDoesNotSolveForYThroughACrossTerm() {
        // y = 5 can be solved for y, and xy + y = 1 then gives x = -4/5.
        val answer = solve("xy + y = 1", "y = 5")
        assertEquals("there is one solution", SystemOutcome.Unique, answer.outcome)
        assertEquals("one solution", 1, answer.solutions.size)
        assertClose("x is -4/5", -0.8, answer.solutions[0].first.toDouble())
        assertClose("y is 5", 5.0, answer.solutions[0].second.toDouble())
    }

    @Test fun substitutionWithOnlyACrossTermEquationForYIsUnsupported() {
        // Neither equation can be written as y in terms of x alone (the
        // first still contains y after rearranging), so substitution must
        // not invent a polynomial by dropping the y terms.
        val answer = solve("xy + y = 1", "x = 2", SystemMethod.Substitution)
        assertEquals("unsupported", SystemOutcome.Unsupported, answer.outcome)
        assertTrue("no invented solution", answer.solutions.isEmpty())
    }

    // --------------------------------------------------------- the linear cases

    @Test fun aLinearSystemGivesItsOneSolution() {
        val answer = solve("2x + 3y = 12", "x - y = 1")
        assertEquals("there is one solution", 1, answer.solutions.size)
        assertClose("x is 3", 3.0, answer.solutions[0].first.toDouble())
        assertClose("y is 2", 2.0, answer.solutions[0].second.toDouble())
    }

    @Test fun anInconsistentSystemSaysThereIsNoSolution() {
        val answer = solve("2x + 3y = 12", "4x + 6y = 13")
        assertEquals("there is no solution", SystemOutcome.NoRealSolution, answer.outcome)
    }

    @Test fun aDependentSystemSaysThereAreInfinitelyMany() {
        val answer = solve("2x + 3y = 12", "4x + 6y = 24")
        assertEquals("there are infinitely many", SystemOutcome.Infinite, answer.outcome)
    }

    @Test fun everyMethodGivesTheSameSolutionForALinearSystem() {
        val methods = listOf(
            SystemMethod.Cramer,
            SystemMethod.Substitution,
            SystemMethod.Elimination,
            SystemMethod.Comparison,
        )
        for (method in methods) {
            val answer = solve("2x + 3y = 12", "x - y = 1", method)
            assertEquals("$method finds one solution", 1, answer.solutions.size)
            assertClose("$method finds x", 3.0, answer.solutions[0].first.toDouble())
            assertClose("$method finds y", 2.0, answer.solutions[0].second.toDouble())
        }
    }

    @Test fun eliminationCanCancelXAndRecoverItAfterwards() {
        // x = 1 and 2x + y = 3. Elimination cancels x, leaving y = 1;
        // the original first equation then recovers x = 1.
        val answer = solve("x = 1", "2x + y = 3", SystemMethod.Elimination)
        assertEquals(SystemOutcome.Unique, answer.outcome)
        assertEquals(1, answer.solutions.size)
        assertExactPair(answer.solutions.single(), "1", "1")
    }

    // 04-3: recovering the second unknown must keep the xy term.
    @Test fun eliminationRecoversYThroughACrossTerm() {
        // Subtracting leaves x^2 - 2 = 0, and xy + y = 1 gives y = 1/(x+1)
        // for each root, not the y = 1 obtained by dropping the xy term.
        val answer = solve("xy + y + x^2 = 3", "xy + y = 1", SystemMethod.Elimination)
        assertEquals("there are two solutions", 2, answer.solutions.size)
        val root = Math.sqrt(2.0)
        val expected = listOf(root to root - 1.0, -root to -root - 1.0)
        for (solution in answer.solutions) {
            val match = expected.minByOrNull {
                kotlin.math.abs(it.first - solution.first.toDouble()) +
                    kotlin.math.abs(it.second - solution.second.toDouble())
            }
            assertNotNull("the solution should be one of the two", match)
            assertClose("x is right", match!!.first, solution.first.toDouble())
            assertClose("y is right", match.second, solution.second.toDouble())
        }
        assertTrue(
            "both solutions check out: " + answer.verification.joinToString(" "),
            answer.verification.all { it.contains("both sides agree") },
        )
    }

    @Test fun eliminationDoesNotRecoverYThroughASquareOfY() {
        // Subtracting leaves x^2 - 2 = 0, but both equations are quadratic
        // in y, so neither gives y on its own for a root: unsupported
        // rather than a pair that fails its own check.
        val answer = solve("x^2 + y^2 + y = 5", "y^2 + y = 3", SystemMethod.Elimination)
        assertEquals("unsupported", SystemOutcome.Unsupported, answer.outcome)
        assertTrue("no invented solution", answer.solutions.isEmpty())
    }

    @Test fun everyMethodHasItsOwnWorking() {
        val wordings = listOf(
            SystemMethod.Cramer,
            SystemMethod.Substitution,
            SystemMethod.Elimination,
            SystemMethod.Comparison,
        ).associateWith { method ->
            solve("2x + 3y = 12", "x - y = 1", method).steps.joinToString(" ")
        }
        val cramer = wordings.getValue(SystemMethod.Cramer)
        assertTrue("Cramer names the determinant: $cramer", cramer.contains("determinant"))
        val substitution = wordings.getValue(SystemMethod.Substitution)
        assertTrue(
            "substitution names the equation it rearranged: $substitution",
            substitution.contains("solve it for") || substitution.contains("Put that into"),
        )
        assertTrue(
            "substitution does not use Cramer's wording: $substitution",
            !substitution.contains("determinant"),
        )
        val elimination = wordings.getValue(SystemMethod.Elimination)
        assertTrue(
            "elimination says the terms cancel: $elimination",
            elimination.contains("cancel"),
        )
        assertTrue(
            "elimination does not use Cramer's wording: $elimination",
            !elimination.contains("determinant"),
        )
        val comparison = wordings.getValue(SystemMethod.Comparison)
        assertTrue("comparison equates the two: $comparison", comparison.contains("Equate"))
    }

    @Test fun theSolutionIsVerifiedInBothEquations() {
        val answer = solve("2x + 3y = 12", "x - y = 1")
        assertEquals("the solution is checked", 1, answer.verification.size)
        assertTrue(
            "the check says both sides agree: ${answer.verification.first()}",
            answer.verification.first().contains("both sides agree"),
        )
    }

    // ---------------------------------------------------------- the methods

    @Test fun cramerIsNotOfferedForANonlinearSystem() {
        val answer = solve("x^2 + y = 9", "x + y = 5")
        assertTrue(
            "Cramer is not offered: ${answer.available}",
            SystemMethod.Cramer !in answer.available,
        )
        assertTrue(
            "substitution is offered: ${answer.available}",
            SystemMethod.Substitution in answer.available,
        )
    }

    @Test fun choosingAMethodThatDoesNotApplyIsRefusedWithAReason() {
        val result = SystemSolver.solve("x^2 + y = 9", "x + y = 5", SystemMethod.Cramer)
        assertTrue("the method is refused", result is CalcResult.Err)
        val message = (result as CalcResult.Err).error.message
        assertTrue("the reason names the method: $message", message.contains("Cramer"))
        assertTrue("the reason says what applies: $message", message.contains("Substitution"))
    }

    @Test fun theAutomaticMethodPicksSuitably() {
        val linear = solve("2x + 3y = 12", "x - y = 1")
        assertEquals("a linear system uses Cramer's rule", SystemMethod.Cramer, linear.method)
        val quadratic = solve("x^2 + y = 9", "x + y = 5")
        assertEquals(
            "a system with a square uses substitution",
            SystemMethod.Substitution,
            quadratic.method,
        )
    }

    // -------------------------------------------------------------- the input

    @Test fun anEquationThatCannotBeReadIsRefused() {
        val result = SystemSolver.solve("2x + ", "x + y = 5")
        assertTrue("the equation is refused", result is CalcResult.Err)
    }

    @Test fun anEquationWithTwoEqualsSignsIsRefused() {
        val result = SystemSolver.solve("2x = 3 = 4", "x + y = 5")
        assertTrue("the equation is refused", result is CalcResult.Err)
    }

    @Test fun anUnknownNameIsRefused() {
        val result = SystemSolver.solve("2z + 3y = 12", "x + y = 1")
        assertTrue("the equation is refused", result is CalcResult.Err)
    }

    @Test fun inconsistentParallelLinesAreNotInfiniteForEveryMethod() {
        for (method in listOf(
            SystemMethod.Cramer,
            SystemMethod.Substitution,
            SystemMethod.Elimination,
            SystemMethod.Comparison,
        )) {
            val answer = solve("x + y = 1", "x + y = 2", method)
            assertEquals(
                "$method must see the contradiction: ${answer.message}",
                SystemOutcome.NoRealSolution,
                answer.outcome,
            )
        }
    }

    @Test fun aContradictoryZeroRowIsNotReportedAsInfinite() {
        val answer = solve("0 = 5", "0 = 0", SystemMethod.Cramer)
        assertEquals(SystemOutcome.NoRealSolution, answer.outcome)
    }

    @Test fun eliminationDoesNotDivideByZeroOnABlankRow() {
        val answer = solve("0 = 0", "2x + y = 3", SystemMethod.Elimination)
        assertEquals(SystemOutcome.Unsupported, answer.outcome)
    }

    @Test fun aSystemWithoutYDoesNotDivideByZero() {
        val answer = solve("x^2 = 4", "x = 2", SystemMethod.Elimination)
        assertEquals(SystemOutcome.Infinite, answer.outcome)
        assertTrue(answer.message.contains("not determined"))
    }

    // 04-4: a root of the reduced equation that satisfies neither original
    // equation is no solution at all, not "infinitely many".
    @Test fun aRootSatisfyingNeitherEquationIsNotReportedAsInfinite() {
        val answer = solve("x^2 = 4", "x = 3", SystemMethod.Elimination)
        assertEquals("x = 3 does not satisfy x^2 = 4", SystemOutcome.NoRealSolution, answer.outcome)
        assertTrue(answer.solutions.isEmpty())
    }

    // 04-4: y^2 present means y is determined up to sign; claiming it is
    // free is wrong, and this method does not recover it, so Unsupported.
    @Test fun aSquareOfTheOtherVariableIsNotReportedAsInfinite() {
        val answer = solve("x^2 + y^2 = 25", "y^2 = 9", SystemMethod.Elimination)
        assertEquals("y is not free here", SystemOutcome.Unsupported, answer.outcome)
        assertTrue(answer.solutions.isEmpty())
    }

    // 04-10: a decimal comma is a decimal separator, not a digit to delete.
    @Test fun aDecimalCommaCoefficientIsReadAsADecimal() {
        val answer = solve("2,5x + y = 5", "x + y = 3")
        assertEquals(SystemOutcome.Unique, answer.outcome)
        assertEquals(1, answer.solutions.size)
        assertClose("x", 4.0 / 3.0, answer.solutions[0].first.toDouble())
        assertClose("y", 5.0 / 3.0, answer.solutions[0].second.toDouble())
    }

    @Test fun theFailureMessageNamesTheEquationThatWasActuallyRead() {
        // The old mutable parse-failure field could report a previous call's reason.
        SystemSolver.solve("2x + ", "x + y = 5")
        val result = SystemSolver.solve("x + y = 5", "2x = 3 = 4")
        assertTrue("the system should be refused", result is CalcResult.Err)
        val message = (result as CalcResult.Err).error.message
        assertTrue("the message should name the second equation: $message", message.contains("second"))
        assertTrue("the message should give the real reason: $message", message.contains("one \"=\""))
    }
}
