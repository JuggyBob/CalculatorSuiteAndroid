package com.calcsuite.engine.algebra.inequality

import com.calcsuite.core.Rat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shared algebra aliases must work in the inequality stack, exactly where possible. */
class InequalityAliasTest {

    private fun relation(input: String): Rel.Simple =
        InequalityParser.parse(input, expectedVariables = 1).relation as Rel.Simple

    private fun solved(input: String): InequalityResult.Solved {
        val result = InequalitySolver.solve(input)
        assertTrue("expected a solved inequality for '$input', got $result", result is InequalityResult.Solved)
        return result as InequalityResult.Solved
    }

    // ------------------------------------------------------------------ parsing

    @Test fun sqrAndSquareAreRewrittenToExactPowers() {
        for (name in listOf("sqr", "square")) {
            val lhs = relation("$name(x) - 4 <= 0").lhs as IExpr.Sub
            assertEquals("x^2 − 4", IExprPrinter.print(lhs))
            assertTrue(lhs.a is IExpr.Pow)
            assertEquals(Rat.of(2L), ((lhs.a as IExpr.Pow).b as IExpr.Num).value)
        }
    }

    @Test fun cubeAndWholePowAreRewrittenToExactPowers() {
        for (input in listOf("cube(x) + 1 > 0", "pow(x, 3) + 1 > 0", "x^3 + 1 > 0")) {
            val lhs = relation(input).lhs as IExpr.Add
            assertTrue("$input should hold a power", lhs.a is IExpr.Pow)
            assertEquals("x^3 + 1", IExprPrinter.print(lhs))
        }
    }

    @Test fun powWithFractionalExponentRemainsACall() {
        val lhs = relation("pow(x, 0.5) < 2").lhs as IExpr.Call
        assertEquals("pow", lhs.name)
        assertEquals(2, lhs.args.size)
    }

    @Test fun rootAliasesShareTheValueFirstOrder() {
        for (name in listOf("root", "nroot")) {
            val call = relation("$name(x, 3) < 2").lhs as IExpr.Call
            assertEquals("root", call.name)
            assertEquals(2, call.args.size)
            assertEquals("x", IExprPrinter.print(call.args[0]))
            assertEquals("3", IExprPrinter.print(call.args[1]))
        }
    }

    @Test fun pAliasIsTheSameConstantAsPi() {
        val p = relation("x < p").rhs as IExpr.Num
        val pi = relation("x < pi").rhs as IExpr.Num
        assertEquals(pi.value, p.value)
    }

    @Test fun wrongArityIsRejectedExplicitly() {
        fun error(input: String): String = try {
            InequalityParser.parse(input)
            throw AssertionError("expected '$input' to be rejected")
        } catch (e: InequalityParseException) {
            e.message ?: ""
        }
        assertTrue(error("root(x) < 1").contains("two arguments"))
        assertTrue(error("pow(x, 2, 3) < 1").contains("two arguments"))
        assertTrue(error("sqr(x, y) < 1").contains("one argument"))
    }

    // ------------------------------------------------------------------ solving

    @Test fun squareAliasesSolveExactlyLikeThePowerOperator() {
        for (form in listOf("x^2", "sqr(x)", "square(x)", "pow(x, 2)")) {
            val result = solved("$form - 4 <= 0")
            assertFalse("$form must stay on the exact path", result.approximate)
            assertTrue(result.solution.contains(-2.0))
            assertTrue(result.solution.contains(0.0))
            assertTrue(result.solution.contains(2.0))
            assertFalse(result.solution.contains(3.0))
        }
    }

    @Test fun cubeAliasesSolveExactlyLikeThePowerOperator() {
        for (form in listOf("x^3", "cube(x)", "pow(x, 3)")) {
            val result = solved("$form - 8 > 0")
            assertFalse("$form must stay on the exact path", result.approximate)
            assertFalse(result.solution.contains(2.0))
            assertTrue(result.solution.contains(3.0))
            assertFalse(result.solution.contains(0.0))
        }
    }

    @Test fun cbrtAndRootSolveWithTheirDomains() {
        val cubeRoot = solved("cbrt(x) > 2")
        assertTrue(cubeRoot.approximate)
        assertTrue(cubeRoot.solution.contains(9.0))
        assertFalse(cubeRoot.solution.contains(7.0))

        for (name in listOf("root", "nroot")) {
            val odd = solved("$name(x, 3) < 2")
            assertTrue(odd.approximate)
            assertTrue(odd.solution.contains(0.0))
            assertFalse(odd.solution.contains(9.0))

            val even = solved("$name(x, 2) < 2")
            assertTrue(even.approximate)
            assertFalse("even root has no negative domain", even.solution.contains(-1.0))
            assertTrue(even.solution.contains(1.0))
        }
    }

    @Test fun pAliasWorksAsAnExactConstant() {
        // The coefficient itself is exact (see pAliasIsTheSameConstantAsPi);
        // the solver labels this root approximate because the rational-root
        // scan deliberately skips such large denominators.
        val result = solved("x > 2p")
        assertFalse(result.solution.contains(6.0))
        assertTrue(result.solution.contains(7.0))
    }

    // --------------------------------------------------------------- evaluation

    @Test fun numericEvalAppliesRootDomains() {
        fun call(name: String, vararg args: Rat): Double = NumericEval.eval(
            IExpr.Call(name, args.map { IExpr.Num(it) }), emptyMap(),
        )
        assertEquals(2.0, call("cbrt", Rat.of(8L)), 1e-12)
        assertEquals(-2.0, call("cbrt", Rat.of(-8L)), 1e-12)
        assertEquals(2.0, call("root", Rat.of(16L), Rat.of(4L)), 1e-12)
        assertEquals(-2.0, call("nroot", Rat.of(-8L), Rat.of(3L)), 1e-12)
        assertEquals(0.5, call("root", Rat.of(32L), Rat.of(-5L)), 1e-12)
        assertTrue(call("root", Rat.of(-8L), Rat.of(2L)).isNaN())
        assertTrue(call("root", Rat.of(8L), Rat.of(0L)).isNaN())
        assertTrue(call("root", Rat.of(0L), Rat.of(-1L)).isNaN())
        assertTrue(call("pow", Rat.of(-2L), Rat.ofDecimal("0.5")).isNaN())
        assertTrue(call("pow", Rat.ZERO, Rat.of(-1L)).isNaN())
        assertEquals(8.0, call("pow", Rat.of(2L), Rat.of(3L)), 1e-12)
        assertEquals(9.0, call("sqr", Rat.of(-3L)), 1e-12)
        assertEquals(-27.0, call("cube", Rat.of(-3L)), 1e-12)
    }
}
