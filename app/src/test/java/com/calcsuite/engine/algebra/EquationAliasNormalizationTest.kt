package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcResult
import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** Function aliases are normalized to powers before the polynomial parser runs. */
class EquationAliasNormalizationTest {

    private fun polynomial(input: String, variable: String = "x"): Polynomial {
        val result = EquationEngine.parseExpression(input, variable)
        assertTrue("expected '$input' to parse, got $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun failure(input: String, variable: String = "x"): CalcResult.Err {
        val result = EquationEngine.parseExpression(input, variable)
        assertTrue("expected '$input' to fail, got $result", result is CalcResult.Err)
        return result as CalcResult.Err
    }

    // --------------------------------------------------------------- rewriting

    @Test fun squareAliasesBecomeTheSamePolynomialAsThePowerOperator() {
        val expected = polynomial("x^2 - 4")
        for (input in listOf("sqr(x) - 4", "square(x) - 4", "pow(x, 2) - 4", "(x)^2 - 4")) {
            assertEquals("'$input' must match x^2 - 4", expected, polynomial(input))
        }
    }

    @Test fun cubeAliasBecomesTheSamePolynomialAsThePowerOperator() {
        // A cubic in the variable is outside this engine's degree range; the
        // alias must reach exactly the same check as the ^ operator.
        for (input in listOf("cube(x) + 2x - 1", "pow(x, 3) + 2x - 1", "x^3 + 2x - 1")) {
            assertEquals(
                "'$input' must hit the exponent check",
                EngineErrorKeysAlgebra.COMMON_EXPONENTS_ONLY_0_1_2,
                failure(input).error.l10n?.key,
            )
        }
        // A constant cube is still exact and solves.
        assertEquals(polynomial("8"), polynomial("cube(2)"))
    }

    @Test fun powSupportsAllExponentsTheEngineCanSolve() {
        for (exponent in 0..2) {
            assertEquals(polynomial("x^$exponent + 1"), polynomial("pow(x, $exponent) + 1"))
        }
    }

    @Test fun nestedAliasesNormalizeRecursively() {
        assertEquals(polynomial("2(x^2) + 3"), polynomial("2sqr(x) + 3"))
        assertEquals(polynomial("(x + 1)^2"), polynomial("sqr(x + 1)"))
        assertEquals(polynomial("x^2 + 2x + 1"), polynomial("square(x + 1)"))
    }

    @Test fun exactConstantRootsAreFolded() {
        assertEquals(polynomial("2"), polynomial("cbrt(8)"))
        assertEquals(polynomial("-2"), polynomial("cbrt(-8)"))
        assertEquals(polynomial("2"), polynomial("root(16, 4)"))
        assertEquals(polynomial("-2"), polynomial("root(-8, 3)"))
        assertEquals(polynomial("2"), polynomial("nroot(16, 4)"))
        assertEquals(polynomial("0.5"), polynomial("root(32, -5)"))
    }

    // ------------------------------------------------------------------ solving

    @Test fun fractionalRadicandsWithExactRationalRootsAreFolded() {
        // 04-18: the radicand need not be an integer when the root is an
        // exact rational.
        assertEquals(polynomial("1.5"), polynomial("root(27/8, 3)"))
        assertEquals(polynomial("0.5"), polynomial("cbrt(0.125)"))
    }

    @Test fun nonTerminatingNegativeDegreeRootsAreRejectedNotRounded() {
        // 04-18: root(27, -1) = 1/27 does not terminate, so it must be
        // rejected like pow(3, -1), not silently rounded to 34 digits.
        // (The terminating root(32, -5) = 0.5 still folds; see above.)
        val error = failure("root(27, -1)")
        assertEquals(
            EngineErrorKeysAlgebra.EQUATION_UNSUPPORTED_FUNCTION,
            error.error.l10n?.key,
        )
    }
    @Test fun quadraticSolvingWorksThroughTheAlias() {
        val canonical = EquationEngine.solveQuadraticEquation("x^2 - 3x + 2 = 0")
        val alias = EquationEngine.solveQuadraticEquation("sqr(x) - 3x + 2 = 0")
        assertTrue(canonical is CalcResult.Ok)
        assertTrue(alias is CalcResult.Ok)
        assertEquals(
            (canonical as CalcResult.Ok).value.realRoots,
            (alias as CalcResult.Ok).value.realRoots,
        )
    }

    @Test fun linearSolvingWorksWithThePiAlias() {
        val solved = EquationEngine.solveLinearEquation("p x - p = 0")
        assertTrue(solved is CalcResult.Ok)
        assertEquals(0, (solved as CalcResult.Ok).value.root!!.compareTo(BigDecimal.ONE))
    }

    @Test fun piAliasUsesTheCalculatorValue() {
        assertEquals(0, polynomial("p").a0.compareTo(BigDecimal("3.14159265358979323846264338327950288")))
        // An explicitly chosen variable wins over the alias.
        assertEquals(BigDecimal.ONE, polynomial("p", variable = "p").a1)
    }

    // ------------------------------------------------------- explicit rejections

    @Test fun nonPolynomialRootsAreRejectedClearly() {
        for (input in listOf("cbrt(x)", "root(x, 3)", "nroot(x, 2)", "root(2, 3)")) {
            val error = failure(input)
            assertEquals(
                "'$input' must name the unsupported-function error",
                EngineErrorKeysAlgebra.EQUATION_UNSUPPORTED_FUNCTION,
                error.error.l10n?.key,
            )
            assertTrue(error.error.message.contains("polynomial"))
        }
    }

    @Test fun exponentsAboveTwoAreRejectedClearly() {
        val error = failure("pow(x, 3)")
        assertEquals(
            EngineErrorKeysAlgebra.COMMON_EXPONENTS_ONLY_0_1_2,
            error.error.l10n?.key,
        )
        // A nested cube would be a degree-9 polynomial, which the engine must
        // reject rather than silently truncate to degree 2.
        assertEquals(
            EngineErrorKeysAlgebra.COMMON_EXPONENTS_ONLY_0_1_2,
            failure("cube(cube(x))").error.l10n?.key,
        )
    }

    @Test fun nonConstantNonIntegerExponentsAreRejectedClearly() {
        assertTrue(failure("pow(x, 1.5)").error.l10n?.key == EngineErrorKeysAlgebra.EQUATION_EXPONENT_NOT_WHOLE_NUMBER)
        assertTrue(failure("pow(x, x)", variable = "x").error.message.contains("not supported"))
    }

    @Test fun unknownFunctionsKeepTheirExistingError() {
        assertTrue(failure("sqrt(x)").error.l10n?.key == EngineErrorKeysAlgebra.EQUATION_UNKNOWN_NAME)
        assertTrue(failure("sin(x)").error.l10n?.key == EngineErrorKeysAlgebra.EQUATION_UNKNOWN_NAME)
    }

    @Test fun decimalCommasStillWorkBesideFunctionArguments() {
        assertEquals(0, polynomial("2,5x").a1.compareTo(BigDecimal("2.5")))
        // "2,5" is one decimal; the next comma separates the two arguments.
        assertEquals(0, polynomial("pow(2,5, 2)").a0.compareTo(BigDecimal("6.25")))
    }
}
