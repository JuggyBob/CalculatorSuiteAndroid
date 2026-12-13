package com.calcsuite.expr

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.err
import com.calcsuite.core.ok
import com.calcsuite.ui.i18n.EngineErrorKeysCalculator

/**
 * Facade for the expression engine used by the standard and scientific
 * calculators.
 *
 * ## Language
 * - Numbers: `12`, `3.5`, `1.5e-9` (a `.` is always the decimal separator
 *   inside expressions; the UI inserts the locale separator and converts).
 * - Operators: `+  −  ×  ÷  ^  mod`, unary `±`, postfix `!` (factorial) and
 *   `%` (percent). `^` is right-associative and binds tighter than unary minus
 *   (`−2^2 = −4`).
 * - Implicit multiplication: `2π`, `3(4+5)`, `(1+2)(3+4)`, `2sin(30)`.
 *   It binds left-to-right at the same precedence as `÷` (`1/2pi` is
 *   `(1/2)·π`), so write `1/(2pi)` for the reciprocal of a product.
 * - A bare single-argument function takes the following unary/power
 *   expression as its argument (`sin 30^2` is `sin(30^2)`); a following
 *   implicit product or quotient applies to the call result (`sin pi/2`
 *   is `sin(pi)/2`), so write `sin(2*pi)` / `sin(pi/2)` for compound
 *   arguments.
 * - `mod` is the truncated remainder (sign of the dividend, decimals
 *   allowed): `-5 mod 3` is `-2` and `5.5 mod 2` is `1.5`.
 * - Percent convention: in `a + b%` and `a − b%` the percentage refers to the
 *   left operand (`200 + 10% = 220`); elsewhere `b%` is simply `b/100`.
 * - Functions require parentheses unless they take exactly one argument, in
 *   which case a bare argument is accepted (`sin 30`); see [Functions.ALL].
 * - Constants: π, τ, φ, pi, tau, phi, e.
 */
object ExpressionEngine {

    fun evaluate(input: String, angleMode: AngleMode = AngleMode.DEG): CalcResult<EvalValue> {
        val expr = try {
            ExpressionParser(input).parse()
        } catch (e: ExprParseException) {
            // 02-17: resource-limit (nesting) failures are Overflow in both
            // the parser and the evaluator, not Syntax here and Overflow
            // there depending on the expression shape.
            val kind = if (e.l10n?.key == EngineErrorKeysCalculator.PARSE_NESTING_TOO_DEEP) {
                ErrorKind.Overflow
            } else {
                ErrorKind.Syntax
            }
            return err(
                kind,
                e.message ?: "Invalid expression",
                e.l10n ?: EngineErrorMessage(EngineErrorKeysCalculator.ENGINE_INVALID_EXPRESSION),
            )
        } catch (_: StackOverflowError) {
            // Depth limits normally catch this first; keep a final net so a
            // pathological input can never take down the app.
            return err(
                ErrorKind.Overflow,
                "Expression is too deeply nested",
                EngineErrorMessage(EngineErrorKeysCalculator.ENGINE_TOO_DEEP),
            )
        }
        return evaluate(expr, angleMode)
    }

    /**
     * Evaluates an already parsed expression. The optional depth override is
     * for advanced callers that build ASTs themselves.
     */
    internal fun evaluate(
        expr: Expr,
        angleMode: AngleMode = AngleMode.DEG,
        maxDepth: Int = EvalLimits.MAX_DEPTH,
    ): CalcResult<EvalValue> = try {
        ok(Evaluator(angleMode, maxDepth).eval(expr))
    } catch (e: EvalException) {
        err(
            e.kind,
            e.message ?: "Cannot evaluate expression",
            e.l10n ?: EngineErrorMessage(EngineErrorKeysCalculator.ENGINE_CANNOT_EVALUATE),
        )
    } catch (_: ArithmeticException) {
        err(
            ErrorKind.Overflow,
            "The result is too large to compute",
            EngineErrorMessage(EngineErrorKeysCalculator.EVAL_RESULT_TOO_LARGE),
        )
    } catch (_: StackOverflowError) {
        err(
            ErrorKind.Overflow,
            "Expression is too deeply nested",
            EngineErrorMessage(EngineErrorKeysCalculator.ENGINE_TOO_DEEP),
        )
    }

    /** Expression source for display of a stored history entry. */
    fun prettify(input: String): String =
        input.replace("*", "×").replace("/", "÷").replace("-", "−")
}
