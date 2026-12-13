package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.Num
import com.calcsuite.core.err
import com.calcsuite.core.ok
import java.math.BigDecimal
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra

/** Deepest expression nesting accepted by the equation parser. */
private const val MAX_NESTING_DEPTH = 128

/**
 * Solves a system of two equations in two unknowns.
 *
 * The equations are written as they are in the tool: `x^2 + y = 9` and
 * `x + y = 5`. A system of two linear equations is solved with the chosen
 * method; a system with a quadratic term is solved by substitution, which
 * reduces it to one equation in one unknown.
 */
object SystemSolver {

    /**
     * Solves the system.
     *
     * @param equation1 the first equation.
     * @param equation2 the second equation.
     * @param method the method to use, or [SystemMethod.Automatic] to have a
     *   suitable one chosen.
     * @param variableX the first unknown.
     * @param variableY the second unknown.
     */
    fun solve(
        equation1: String,
        equation2: String,
        method: SystemMethod = SystemMethod.Automatic,
        variableX: String = "x",
        variableY: String = "y",
    ): CalcResult<SystemAnswer> = try {
        solveImpl(equation1, equation2, method, variableX, variableY)
    } catch (_: StackOverflowError) {
        errLocalized(
            ErrorKind.Syntax, "The equation is nested too deeply", EngineErrorKeysAlgebra.SYSTEM_NESTED_TOO_DEEPLY,
        )
    }

    private fun solveImpl(
        equation1: String,
        equation2: String,
        method: SystemMethod,
        variableX: String,
        variableY: String,
    ): CalcResult<SystemAnswer> {
        val first = when (val parsed = parseEquation(equation1, variableX, variableY)) {
            is CalcResult.Ok -> parsed.value
            is CalcResult.Err -> return errLocalized(
                ErrorKind.Syntax,
                "The first equation could not be read: ${parsed.error.message}",
                EngineErrorKeysAlgebra.SYSTEM_FIRST_EQUATION_UNREADABLE,
                parsed.error.message,
            )
        }
        val second = when (val parsed = parseEquation(equation2, variableX, variableY)) {
            is CalcResult.Ok -> parsed.value
            is CalcResult.Err -> return errLocalized(
                ErrorKind.Syntax,
                "The second equation could not be read: ${parsed.error.message}",
                EngineErrorKeysAlgebra.SYSTEM_SECOND_EQUATION_UNREADABLE,
                parsed.error.message,
            )
        }


        val available = availableMethods(first, second)
        val chosen = when (method) {
            SystemMethod.Automatic -> if (first.isLinear && second.isLinear) {
                SystemMethod.Cramer
            } else {
                SystemMethod.Substitution
            }
            else -> method
        }
        if (chosen != SystemMethod.Automatic && chosen !in available) {
            val availableText = available.joinToString(", ") { it.label }
            return errLocalized(
                ErrorKind.Domain,
                "${chosen.label} does not apply to this system. " +
                    "The methods that do are: " +
                    availableText,
                EngineErrorKeysAlgebra.SYSTEM_METHOD_NOT_APPLICABLE,
                chosen.label, availableText,
            )
        }

        return when (chosen) {
            SystemMethod.Automatic -> errLocalized(
                ErrorKind.Domain, "No method was chosen.", EngineErrorKeysAlgebra.SYSTEM_NO_METHOD_CHOSEN,
            )
            SystemMethod.Cramer -> cramer(
                first, second, equation1, equation2, available, variableX, variableY,
            )
            SystemMethod.Substitution -> substitution(
                first, second, equation1, equation2, available, variableX, variableY,
            )
            SystemMethod.Elimination -> elimination(
                first, second, equation1, equation2, available, variableX, variableY,
            )
            SystemMethod.Comparison -> comparison(
                first, second, equation1, equation2, available, variableX, variableY,
            )
        }
    }

    /**
     * The methods that apply to a system.
     *
     * Cramer's rule and the comparison method are for linear systems only:
     * they have no meaning when an equation has a square in it.
     */
    fun availableMethods(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
    ): List<SystemMethod> {
        val linear = first.isLinear && second.isLinear
        val methods = mutableListOf(SystemMethod.Automatic, SystemMethod.Substitution)
        if (linear) {
            methods.add(SystemMethod.Cramer)
            methods.add(SystemMethod.Elimination)
            methods.add(SystemMethod.Comparison)
        } else if (canEliminate(first, second)) {
            methods.add(SystemMethod.Elimination)
        }
        return methods
    }

    /** True when subtracting one equation from the other leaves one unknown. */
    private fun canEliminate(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
    ): Boolean {
        val difference = first - second
        return difference.y.signum() == 0 && difference.y2.signum() == 0 &&
            difference.xy.signum() == 0
    }

    // ------------------------------------------------------------- Cramer

    /**
     * Cramer's rule: the determinant of the coefficients gives each variable.
     */
    private fun cramer(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        equation1: String,
        equation2: String,
        available: List<SystemMethod>,
        variableX: String,
        variableY: String,
    ): CalcResult<SystemAnswer> {
        val steps = mutableListOf<String>()
        steps.add("The system: $equation1  and  $equation2")
        val a1 = first.x
        val b1 = first.y
        val c1 = first.constant.negate()
        val a2 = second.x
        val b2 = second.y
        val c2 = second.constant.negate()
        steps.add(
            "Written as a₁$variableX + b₁$variableY = c₁ and a₂$variableX + b₂$variableY = c₂: " +
                "a₁ = ${plain(a1)}, b₁ = ${plain(b1)}, c₁ = ${plain(c1)}; " +
                "a₂ = ${plain(a2)}, b₂ = ${plain(b2)}, c₂ = ${plain(c2)}",
        )
        val determinant = a1.multiply(b2, CTX).subtract(a2.multiply(b1, CTX), CTX)
        steps.add(
            "The determinant D = a₁b₂ − a₂b₁ = ${plain(a1)} × ${plain(b2)} − " +
                "${plain(a2)} × ${plain(b1)} = ${plain(determinant)}",
        )
        if (determinant.signum() == 0) {
            steps.add("D = 0, so the equations are dependent or contradictory")
            // A row with both coefficients zero makes the cross-product test
            // useless: 0 = 5 can look proportional to any other row. Handle the
            // degenerate rows the same way the coefficient-based solver does.
            val row1Zero = a1.signum() == 0 && b1.signum() == 0
            val row2Zero = a2.signum() == 0 && b2.signum() == 0
            val consistent = when {
                row1Zero && row2Zero -> c1.signum() == 0 && c2.signum() == 0
                row1Zero -> c1.signum() == 0
                row2Zero -> c2.signum() == 0
                else -> a1.multiply(c2, CTX).compareTo(a2.multiply(c1, CTX)) == 0 &&
                    b1.multiply(c2, CTX).compareTo(b2.multiply(c1, CTX)) == 0
            }
            steps.add(
                if (consistent) {
                    "The two rows are proportional including the constants, so the " +
                        "equations describe the same line: every point of it is a solution"
                } else {
                    "The equations contradict each other (a zero row with a non-zero " +
                        "constant, or parallel lines), so there is no solution"
                },
            )
            return ok(
                SystemAnswer(
                    method = SystemMethod.Cramer,
                    available = available,
                    outcome = if (consistent) {
                        SystemOutcome.Infinite
                    } else {
                        SystemOutcome.NoRealSolution
                    },
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = emptyList(),
                    message = if (consistent) {
                        "Infinitely many solutions"
                    } else {
                        "No solution (the equations contradict each other)"
                    },
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        steps.add("D ≠ 0, so the two lines cross once: there is exactly one solution")
        val x = c1.multiply(b2, CTX).subtract(c2.multiply(b1, CTX), CTX)
            .divide(determinant, CTX)
        val y = a1.multiply(c2, CTX).subtract(a2.multiply(c1, CTX), CTX)
            .divide(determinant, CTX)
        steps.add(
            "$variableX = (c₁b₂ − c₂b₁) ÷ D = (${plain(c1)} × ${plain(b2)} − " +
                "${plain(c2)} × ${plain(b1)}) ÷ ${plain(determinant)} = ${plain(round(x))}",
        )
        steps.add(
            "$variableY = (a₁c₂ − a₂c₁) ÷ D = (${plain(a1)} × ${plain(c2)} − " +
                "${plain(a2)} × ${plain(c1)}) ÷ ${plain(determinant)} = ${plain(round(y))}",
        )
        val solution = x to y
        val verification = verify(first, second, listOf(solution), variableX, variableY)
        steps.addAll(verification)
        return ok(
            SystemAnswer(
                method = SystemMethod.Cramer,
                available = available,
                outcome = SystemOutcome.Unique,
                solutions = listOf(solution),
                steps = steps,
                verification = verification,
                notes = emptyList(),
                message = "One unique solution: $variableX = ${plain(round(x))}, " +
                    "$variableY = ${plain(round(y))}",
                equation1 = equation1,
                equation2 = equation2,
            ),
        )
    }

    // -------------------------------------------------------- substitution

    /**
     * Substitution: one equation is rearranged and put into the other.
     *
     * This is the method that reaches a system with a square in it: the
     * equation that is linear in one unknown is solved for that unknown and
     * put into the other one, which leaves one equation in one unknown.
     */
    private fun substitution(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        equation1: String,
        equation2: String,
        available: List<SystemMethod>,
        variableX: String,
        variableY: String,
    ): CalcResult<SystemAnswer> {
        val steps = mutableListOf<String>()
        steps.add("The system: $equation1  and  $equation2")

        // An xy term makes the coefficient of y depend on x, so rearranging
        // such an equation does not give y written in terms of x alone.
        val solveFirstForY = first.degreeInY == 1 && first.y.signum() != 0 && first.xy.signum() == 0
        val solveSecondForY = second.degreeInY == 1 && second.y.signum() != 0 && second.xy.signum() == 0
        if (!solveFirstForY && !solveSecondForY) {
            steps.add(
                "Neither equation can be solved for $variableY on its own, so this " +
                    "method does not reach the system",
            )
            return ok(
                SystemAnswer(
                    method = SystemMethod.Substitution,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = listOf(
                        "This solver reaches a system when one of the equations can be " +
                            "written as one unknown in terms of the other.",
                    ),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        val solvedFirst = solveFirstForY
        val solved = if (solvedFirst) first else second
        val other = if (solvedFirst) second else first
        val solvedName = if (solvedFirst) "first" else "second"
        val otherName = if (solvedFirst) "second" else "first"

        // y = (the rest) ÷ (the coefficient of y), with the sign moved over.
        val rest = solved.minus(BivariatePolynomial(y = solved.y)).negate()
        val yInX = rest.divide(solved.y).valueOrNull()
            ?: return errLocalized(
            ErrorKind.Domain,
            "That equation cannot be solved for $variableY",
            EngineErrorKeysAlgebra.SYSTEM_EQUATION_NOT_SOLVABLE_FOR_Y, variableY,
        )
        steps.add(
            "Take the $solvedName equation and solve it for $variableY: " +
                "$variableY = ${yInX.format(variableX, variableY)}",
        )
        steps.add(
            "Put that into the $otherName equation, so that only $variableX is left",
        )

        val substituted = other.substituteY(yInX)
        val inX = substituted.valueOrNull()
        if (inX == null) {
            steps.add(
                "Putting it in gives a polynomial of a degree above 2, which this " +
                    "solver does not reach",
            )
            return ok(
                SystemAnswer(
                    method = SystemMethod.Substitution,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = listOf("The polynomial that comes out is of too high a degree."),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        val polynomial = inX.withoutY()
        steps.add("That gives: ${polynomial.format(variableX, variableY)} = 0")
        return finishPolynomial(
            polynomial, steps, first, second, equation1, equation2, available,
            SystemMethod.Substitution, variableX, variableY,
        )
    }

    // ---------------------------------------------------------- elimination

    /**
     * Elimination: the equations are combined so that a variable cancels.
     */
    private fun elimination(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        equation1: String,
        equation2: String,
        available: List<SystemMethod>,
        variableX: String,
        variableY: String,
    ): CalcResult<SystemAnswer> {
        val steps = mutableListOf<String>()
        steps.add("The system: $equation1  and  $equation2")
        if (first.isLinear && second.isLinear) {
            val a1 = first.x
            val b1 = first.y
            val a2 = second.x
            val b2 = second.y
            steps.add(
                "Written as a₁$variableX + b₁$variableY = c₁ and a₂$variableX + b₂$variableY = c₂",
            )
            val useY = b1.signum() != 0 && b2.signum() != 0
            // When neither y coefficient can be used, x is the candidate. A
            // blank first row has a1 == 0 too, so dividing here would throw.
            val factor = if (useY) {
                b2.divide(b1, CTX)
            } else if (a1.signum() != 0) {
                a2.divide(a1, CTX)
            } else {
                BigDecimal.ZERO
            }
            if (factor.signum() == 0) {
                steps.add("Neither unknown can be cancelled out")
                return ok(
                    SystemAnswer(
                        method = SystemMethod.Elimination,
                        available = available,
                        outcome = SystemOutcome.Unsupported,
                        solutions = emptyList(),
                        steps = steps,
                        verification = emptyList(),
                        notes = emptyList(),
                        message = "This system is not one the solver reaches",
                        equation1 = equation1,
                        equation2 = equation2,
                    ),
                )
            }
            steps.add(
                "Multiply the first equation by ${plain(factor)} so that the " +
                    "${if (useY) variableY else variableX} terms are the same",
            )
            val scaled = first.multiply(BivariatePolynomial(constant = factor)).valueOrNull()
                ?: return errLocalized(
                ErrorKind.Domain, "That system is not one the solver reaches",
                EngineErrorKeysAlgebra.SYSTEM_NOT_REACHED,
            )
            val combined = scaled - second
            val eliminatedX = !useY
            val polynomial = if (eliminatedX) combined.withoutX() else combined.withoutY()
            steps.add(
                "Subtract the second equation: the ${if (eliminatedX) variableX else variableY} " +
                    "terms cancel, leaving ${polynomial.format(variableX, variableY)} = 0",
            )
            return finishPolynomial(
                polynomial, steps, first, second, equation1, equation2, available,
                SystemMethod.Elimination, variableX, variableY, eliminatedX = eliminatedX,
            )
        }

        // A system with a square in it: subtracting the equations may leave
        // one unknown.
        val difference = first - second
        if (difference.y.signum() != 0 || difference.y2.signum() != 0 ||
            difference.xy.signum() != 0
        ) {
            steps.add("Subtracting the equations does not leave one unknown")
            return ok(
                SystemAnswer(
                    method = SystemMethod.Elimination,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = listOf(
                        "Use substitution: it reaches this system when one equation can " +
                            "be written as one unknown in terms of the other.",
                    ),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        steps.add("Subtract the second equation from the first")
        val polynomial = difference.withoutY()
        steps.add("That leaves: ${polynomial.format(variableX, variableY)} = 0")
        return finishPolynomial(
            polynomial, steps, first, second, equation1, equation2, available,
            SystemMethod.Elimination, variableX, variableY,
        )
    }

    // ---------------------------------------------------------- comparison

    /**
     * Comparison: both equations are written with the same unknown on its
     * own, and the two expressions are equated.
     */
    private fun comparison(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        equation1: String,
        equation2: String,
        available: List<SystemMethod>,
        variableX: String,
        variableY: String,
    ): CalcResult<SystemAnswer> {
        val steps = mutableListOf<String>()
        steps.add("The system: $equation1  and  $equation2")
        if (first.y.signum() == 0 || second.y.signum() == 0) {
            steps.add("One of the equations cannot be written with $variableY on its own")
            return ok(
                SystemAnswer(
                    method = SystemMethod.Comparison,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = emptyList(),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        val firstY = first.minus(BivariatePolynomial(y = first.y)).negate()
            .divide(first.y).valueOrNull()
            ?: return errLocalized(
            ErrorKind.Domain,
            "That equation cannot be solved for $variableY",
            EngineErrorKeysAlgebra.SYSTEM_EQUATION_NOT_SOLVABLE_FOR_Y, variableY,
        )
        val secondY = second.minus(BivariatePolynomial(y = second.y)).negate()
            .divide(second.y).valueOrNull()
            ?: return errLocalized(
            ErrorKind.Domain,
            "That equation cannot be solved for $variableY",
            EngineErrorKeysAlgebra.SYSTEM_EQUATION_NOT_SOLVABLE_FOR_Y, variableY,
        )
        steps.add(
            "The first equation gives $variableY = ${firstY.format(variableX, variableY)}",
        )
        steps.add(
            "The second equation gives $variableY = ${secondY.format(variableX, variableY)}",
        )
        steps.add("Equate the two, because they are the same $variableY")
        val difference = firstY - secondY
        val polynomial = difference.withoutY()
        steps.add("That gives: ${polynomial.format(variableX, variableY)} = 0")
        return finishPolynomial(
            polynomial, steps, first, second, equation1, equation2, available,
            SystemMethod.Comparison, variableX, variableY,
        )
    }

    /**
     * Finishes a system whose second equation has been reduced to one
     * polynomial in one unknown.
     */
    private fun finishPolynomial(
        polynomial: BivariatePolynomial,
        steps: MutableList<String>,
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        equation1: String,
        equation2: String,
        available: List<SystemMethod>,
        method: SystemMethod,
        variableX: String,
        variableY: String,
        eliminatedX: Boolean = false,
    ): CalcResult<SystemAnswer> {
        val solvedVariable = if (eliminatedX) variableY else variableX
        val otherVariable = if (eliminatedX) variableX else variableY
        val quadraticCoefficient = if (eliminatedX) polynomial.y2 else polynomial.x2
        val linearCoefficient = if (eliminatedX) polynomial.y else polynomial.x
        val roots: List<BigDecimal>
        when {
            quadraticCoefficient.signum() != 0 -> {
                val solvedQuadratic = EquationEngine.solveQuadratic(
                    quadraticCoefficient, linearCoefficient, polynomial.constant, solvedVariable,
                )
                val value = solvedQuadratic.valueOrNull()
                    ?: return errLocalized(
                    ErrorKind.Domain, "That polynomial could not be solved",
                    EngineErrorKeysAlgebra.SYSTEM_POLYNOMIAL_NOT_SOLVED,
                )
                steps.add(
                    "It is a quadratic: the discriminant is " +
                        "${plain(value.discriminant ?: BigDecimal.ZERO)}, so " +
                        "${value.realRoots.size} real root" +
                        (if (value.realRoots.size == 1) "" else "s"),
                )
                roots = value.realRoots
            }
            linearCoefficient.signum() != 0 -> {
                steps.add("It is a linear equation in $solvedVariable")
                roots = listOf(polynomial.constant.negate().divide(linearCoefficient, CTX))
            }
            else -> {
                if (polynomial.constant.signum() != 0) {
                    // Every coefficient cancelled but a non-zero constant is
                    // left: the reduced equation is false for every x.
                    steps.add(
                        "Everything cancels except ${plain(polynomial.constant)} = 0, " +
                            "which is false for every $solvedVariable",
                    )
                    return ok(
                        SystemAnswer(
                            method = method,
                            available = available,
                            outcome = SystemOutcome.NoRealSolution,
                            solutions = emptyList(),
                            steps = steps,
                            verification = emptyList(),
                            notes = emptyList(),
                            message = "No solution (inconsistent system)",
                            equation1 = equation1,
                            equation2 = equation2,
                        ),
                    )
                }
                steps.add("Everything cancels, so the equations say the same thing")
                return ok(
                    SystemAnswer(
                        method = method,
                        available = available,
                        outcome = SystemOutcome.Infinite,
                        solutions = emptyList(),
                        steps = steps,
                        verification = emptyList(),
                        notes = emptyList(),
                        message = "Infinitely many solutions",
                        equation1 = equation1,
                        equation2 = equation2,
                    ),
                )
            }
        }
        if (roots.isEmpty()) {
            steps.add("It has no real root, so the system has no real solution")
            return ok(
                SystemAnswer(
                    method = method,
                    available = available,
                    outcome = SystemOutcome.NoRealSolution,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = listOf("The polynomial that comes out has no real root."),
                    message = "No real solution",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        // Recover the other unknown from an original equation. The equation
        // must be linear in that unknown (no square of it), but a cross term
        // is allowed: at a known root it only changes the coefficient of the
        // unknown, worked out for that root below. Setting the unknown to
        // zero to evaluate the rest would silently drop such a cross term.
        val recoveryEquations = listOf(first, second).filter { equation ->
            if (eliminatedX) {
                equation.x.signum() != 0 && equation.x2.signum() == 0
            } else {
                equation.y.signum() != 0 && equation.y2.signum() == 0
            }
        }
        if (recoveryEquations.isEmpty()) {
            val hasLinearTerm = if (eliminatedX) {
                first.x.signum() != 0 || second.x.signum() != 0
            } else {
                first.y.signum() != 0 || second.y.signum() != 0
            }
            if (!hasLinearTerm) {
                // 04-4: "no linear term" is not the same as "the other unknown
                // is absent". It may still appear squared or in a cross term,
                // in which case it is present (e.g. x^2 + y^2 = 25, y^2 = 9)
                // and infinitely many solutions must not be claimed. Only when
                // it is genuinely absent from both equations, and a root of
                // the reduced equation satisfies both originals, does every
                // value of it work.
                val otherAbsent = if (eliminatedX) {
                    first.x.signum() == 0 && first.x2.signum() == 0 && first.xy.signum() == 0 &&
                        second.x.signum() == 0 && second.x2.signum() == 0 && second.xy.signum() == 0
                } else {
                    first.y.signum() == 0 && first.y2.signum() == 0 && first.xy.signum() == 0 &&
                        second.y.signum() == 0 && second.y2.signum() == 0 && second.xy.signum() == 0
                }
                if (otherAbsent) {
                    val anyRootWorks = roots.any { root ->
                        if (eliminatedX) {
                            satisfiesBoth(first, second, BigDecimal.ZERO, root)
                        } else {
                            satisfiesBoth(first, second, root, BigDecimal.ZERO)
                        }
                    }
                    if (!anyRootWorks) {
                        steps.add(
                            "No root of the reduced equation satisfies both original equations, " +
                                "so the system has no real solution",
                        )
                        return ok(
                            SystemAnswer(
                                method = method,
                                available = available,
                                outcome = SystemOutcome.NoRealSolution,
                                solutions = emptyList(),
                                steps = steps,
                                verification = emptyList(),
                                notes = emptyList(),
                                message = "No real solution",
                                equation1 = equation1,
                                equation2 = equation2,
                            ),
                        )
                    }
                    steps.add("Neither equation contains $otherVariable, so $otherVariable is not determined")
                    return ok(
                        SystemAnswer(
                            method = method,
                            available = available,
                            outcome = SystemOutcome.Infinite,
                            solutions = emptyList(),
                            steps = steps,
                            verification = emptyList(),
                            notes = listOf("Each root of the reduced equation works for every $otherVariable"),
                            message = "Infinitely many solutions ($otherVariable is not determined)",
                            equation1 = equation1,
                            equation2 = equation2,
                        ),
                    )
                }
                // The other unknown is present only through a square or a
                // cross term: fall through to the Unsupported outcome below
                // instead of claiming it is free.
            }
            steps.add(
                "Neither equation can be solved for $otherVariable on its own, " +
                    "so this method does not reach the system",
            )
            return ok(
                SystemAnswer(
                    method = method,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = emptyList(),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        val solutions = mutableListOf<Pair<BigDecimal, BigDecimal>>()
        for (root in roots) {
            for (equation in recoveryEquations) {
                if (eliminatedX) {
                    val coefficient = equation.xy.multiply(root, CTX).add(equation.x, CTX)
                    if (coefficient.signum() == 0) continue
                    val rest = equation.y2.multiply(root, CTX).multiply(root, CTX)
                        .add(equation.y.multiply(root, CTX), CTX)
                        .add(equation.constant, CTX)
                    val x = rest.negate().divide(coefficient, CTX)
                    solutions.add(x to root)
                    steps.add("$variableY = ${plain(round(root))} gives $variableX = ${plain(round(x))}")
                } else {
                    val coefficient = equation.xy.multiply(root, CTX).add(equation.y, CTX)
                    if (coefficient.signum() == 0) continue
                    val rest = equation.x2.multiply(root, CTX).multiply(root, CTX)
                        .add(equation.x.multiply(root, CTX), CTX)
                        .add(equation.constant, CTX)
                    val y = rest.negate().divide(coefficient, CTX)
                    solutions.add(root to y)
                    steps.add("$variableX = ${plain(round(root))} gives $variableY = ${plain(round(y))}")
                }
                break
            }
        }
        if (solutions.isEmpty()) {
            steps.add(
                "Neither equation can be solved for $otherVariable on its own, " +
                    "so this method does not reach the system",
            )
            return ok(
                SystemAnswer(
                    method = method,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = emptyList(),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        val candidateVerification = verify(first, second, solutions, variableX, variableY)
        steps.addAll(candidateVerification)
        // Never return a pair that putting it back into the equations refutes.
        val distinct = solutions.filter { (x, y) -> satisfiesBoth(first, second, x, y) }.distinct()
        if (distinct.isEmpty()) {
            steps.add(
                "Neither equation can be solved for $otherVariable on its own, " +
                    "so this method does not reach the system",
            )
            return ok(
                SystemAnswer(
                    method = method,
                    available = available,
                    outcome = SystemOutcome.Unsupported,
                    solutions = emptyList(),
                    steps = steps,
                    verification = emptyList(),
                    notes = emptyList(),
                    message = "This system is not one the solver reaches",
                    equation1 = equation1,
                    equation2 = equation2,
                ),
            )
        }
        val verification = verify(first, second, distinct, variableX, variableY)
        return ok(
            SystemAnswer(
                method = method,
                available = available,
                outcome = when (distinct.size) {
                    1 -> SystemOutcome.Unique
                    else -> SystemOutcome.Multiple
                },
                solutions = distinct,
                steps = steps,
                verification = verification,
                notes = emptyList(),
                message = if (distinct.size == 1) {
                    "One solution: $variableX = ${plain(round(distinct[0].first))}, " +
                        "$variableY = ${plain(round(distinct[0].second))}"
                } else {
                    "${distinct.size} real solutions"
                },
                equation1 = equation1,
                equation2 = equation2,
            ),
        )
    }

    // ------------------------------------------------------------ helpers

    /**
     * Puts each solution back into both equations.
     */
    private fun verify(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        solutions: List<Pair<BigDecimal, BigDecimal>>,
        variableX: String,
        variableY: String,
    ): List<String> = solutions.map { (x, y) ->
        val left = first.evaluate(x, y)
        val right = second.evaluate(x, y)
        "Check $variableX = ${plain(round(x))}, $variableY = ${plain(round(y))}: " +
            "the first equation reads ${plain(round(left))} and the second " +
            "${plain(round(right))}, so " +
            if (satisfiesBoth(first, second, x, y)) {
                "both sides agree"
            } else {
                "the values differ, so the root is rounded"
            }
    }

    /**
     * True when putting the pair back into both equations gives (within a
     * tolerance scaled to the size of the terms) zero in each.
     */
    private fun satisfiesBoth(
        first: BivariatePolynomial,
        second: BivariatePolynomial,
        x: BigDecimal,
        y: BigDecimal,
    ): Boolean = satisfies(first, x, y) && satisfies(second, x, y)

    private fun satisfies(equation: BivariatePolynomial, x: BigDecimal, y: BigDecimal): Boolean {
        val tolerance = termMagnitude(equation, x, y)
            .max(BigDecimal.ONE)
            .multiply(BigDecimal("0.0000001"), CTX)
        return equation.evaluate(x, y).abs().compareTo(tolerance) < 0
    }

    /** The sum of the absolute values of the terms at a point, used to scale [satisfies]. */
    private fun termMagnitude(equation: BivariatePolynomial, x: BigDecimal, y: BigDecimal): BigDecimal {
        val xAbs = x.abs()
        val yAbs = y.abs()
        return equation.x2.abs().multiply(xAbs, CTX).multiply(xAbs, CTX)
            .add(equation.xy.abs().multiply(xAbs, CTX).multiply(yAbs, CTX), CTX)
            .add(equation.y2.abs().multiply(yAbs, CTX).multiply(yAbs, CTX), CTX)
            .add(equation.x.abs().multiply(xAbs, CTX), CTX)
            .add(equation.y.abs().multiply(yAbs, CTX), CTX)
            .add(equation.constant.abs(), CTX)
    }

    /**
     * The polynomial with the second unknown taken out.
     */
    private fun BivariatePolynomial.withoutY(): BivariatePolynomial =
        BivariatePolynomial(x2 = x2, x = x, constant = constant)

    /** The polynomial with the first unknown taken out. */
    private fun BivariatePolynomial.withoutX(): BivariatePolynomial =
        BivariatePolynomial(y2 = y2, y = y, constant = constant)

    /**
     * Reads an equation into a polynomial: the left side minus the right.
     */
    private fun parseEquation(
        text: String,
        variableX: String,
        variableY: String,
    ): CalcResult<BivariatePolynomial> {
        val parts = text.split('=')
        if (parts.size != 2) {
            return errLocalized(
            ErrorKind.Syntax, "Include one \"=\" sign", EngineErrorKeysAlgebra.SYSTEM_INCLUDE_ONE_EQUALS,
        )
        }
        return try {
            val left = BivariateParser(
                EqLexer.tokenize(parts[0].trim()),
                variableX,
                variableY,
            ).parse()
            val right = BivariateParser(
                EqLexer.tokenize(parts[1].trim()),
                variableX,
                variableY,
            ).parse()
            ok(left - right)
        } catch (failure: EqParseException) {
            if (failure.errorKey == null) {
                err(ErrorKind.Syntax, failure.message ?: "The equation could not be read")
            } else {
                errLocalized(
                    ErrorKind.Syntax,
                    failure.message ?: "The equation could not be read",
                    failure.errorKey,
                    *failure.errorArgs.toTypedArray(),
                )
            }
        } catch (_: StackOverflowError) {
            errLocalized(
            ErrorKind.Syntax, "The equation is nested too deeply", EngineErrorKeysAlgebra.SYSTEM_NESTED_TOO_DEEPLY,
        )
        }
    }

    /** The context the arithmetic is done in. */
    private val CTX = BivariatePolynomial.CTX

    /** A number as it is written in the working. */
    private fun plain(value: BigDecimal): String = value.stripTrailingZeros().toPlainString()

    /** A number rounded for the working. */
    private fun round(value: BigDecimal): BigDecimal =
        value.round(BivariatePolynomial.CTX).stripTrailingZeros()
}

/**
 * Reads an expression in two variables.
 *
 * It understands the same notation as the equation tool: decimals, the two
 * unknowns, `+ − × * ÷ /`, `^` with integer exponents 0 to 2, parentheses and
 * implicit multiplication such as `2x` or `x(y + 1)`.
 */
internal class BivariateParser(
    private val tokens: List<EqToken>,
    private val variableX: String,
    private val variableY: String,
) {
    private var position = 0

    /** How many nested expressions are currently being parsed. */
    private var nestingDepth = 0

    private inline fun <T> deeper(block: () -> T): T {
        nestingDepth++
        if (nestingDepth > MAX_NESTING_DEPTH) {
            throw EqParseException("The equation is nested too deeply", errorKey = EngineErrorKeysAlgebra.COMMON_EXPRESSION_NESTED_TOO_DEEPLY)
        }
        return try {
            block()
        } finally {
            nestingDepth--
        }
    }

    private fun peek(): EqToken = tokens[position]

    private fun advance(): EqToken = tokens[position++]

    fun parse(): BivariatePolynomial {
        if (peek() == EqToken.End) throw EqParseException("The expression is empty", errorKey = EngineErrorKeysAlgebra.COMMON_EXPRESSION_EMPTY)
        val result = parseSum()
        if (peek() != EqToken.End) throw EqParseException("There is more in the expression", errorKey = EngineErrorKeysAlgebra.SYSTEM_MORE_IN_EXPRESSION)
        return result
    }

    private fun parseSum(): BivariatePolynomial {
        var result = parseProduct()
        while (true) {
            when (peek()) {
                is EqToken.Plus -> {
                    advance()
                    result = result + parseProduct()
                }
                is EqToken.Minus -> {
                    advance()
                    result = result - parseProduct()
                }
                else -> return result
            }
        }
    }

    private fun parseProduct(): BivariatePolynomial {
        var result = parseUnary()
        while (true) {
            when (peek()) {
                is EqToken.Star -> {
                    advance()
                    result = multiplyOrFail(result, parseUnary())
                }
                is EqToken.Slash -> {
                    advance()
                    val right = parseUnary()
                    if (!right.isConstant) {
                        throw EqParseException("Only a number can be divided by", errorKey = EngineErrorKeysAlgebra.SYSTEM_ONLY_NUMBER_DIVIDED_BY)
                    }
                    result = divideOrFail(result, right.constant)
                }
                else -> {
                    // An implicit multiplication, such as 2x or x(y + 1).
                    if (startsFactor(peek())) {
                        result = multiplyOrFail(result, parseUnary())
                    } else {
                        return result
                    }
                }
            }
        }
    }

    private fun startsFactor(token: EqToken): Boolean = when (token) {
        is EqToken.Number, is EqToken.Name, is EqToken.LParen -> true
        else -> false
    }

    // A leading sign applies after any power: -x^2 is -(x^2), while a
    // parenthesised (-x)^2 squares the negative. This mirrors EqParser.
    private fun parseUnary(): BivariatePolynomial = when (peek()) {
        is EqToken.Plus -> {
            advance()
            deeper { parseUnary() }
        }
        is EqToken.Minus -> {
            advance()
            deeper { parseUnary() }.negate()
        }
        else -> parsePower()
    }

    private fun parsePower(): BivariatePolynomial {
        val base = parsePrimary()
        if (peek() is EqToken.Caret) {
            advance()
            val exponent = when (val token = advance()) {
                is EqToken.Number -> token.text.toIntOrNull()
                    ?: throw EqParseException("The exponent is not a whole number", errorKey = EngineErrorKeysAlgebra.SYSTEM_EXPONENT_NOT_WHOLE_NUMBER)
                else -> throw EqParseException("The exponent is not a number", errorKey = EngineErrorKeysAlgebra.SYSTEM_EXPONENT_NOT_NUMBER)
            }
            return when (exponent) {
                0 -> BivariatePolynomial(constant = BigDecimal.ONE)
                1 -> base
                2 -> multiplyOrFail(base, base)
                else -> throw EqParseException("Only exponents 0, 1 and 2 are supported", errorKey = EngineErrorKeysAlgebra.COMMON_EXPONENTS_ONLY_0_1_2)
            }
        }
        return base
    }

    private fun parsePrimary(): BivariatePolynomial {
        return when (val token = advance()) {
            is EqToken.Number -> {
                // 04-10: a comma between digits is a decimal comma (2,5 = 2.5),
                // as in EqParser; deleting it would read 25 instead.
                val value = Num.parseOrNull(token.text)
                    ?: throw EqParseException("\"${token.text}\" is not a number", errorKey = EngineErrorKeysAlgebra.SYSTEM_NUMBER_NOT_NUMBER, errorArgs = listOf(token.text))
                BivariatePolynomial(constant = value)
            }
            is EqToken.Name -> when {
                token.text == variableX -> BivariatePolynomial(x = BigDecimal.ONE)
                token.text == variableY -> BivariatePolynomial(y = BigDecimal.ONE)
                // 04-2: the lexer reads xy as one name; it is x*y, not an unknown.
                token.text == variableX + variableY || token.text == variableY + variableX ->
                    BivariatePolynomial(xy = BigDecimal.ONE)
                else -> throw EqParseException("\"${token.text}\" is not an unknown", errorKey = EngineErrorKeysAlgebra.SYSTEM_NAME_NOT_UNKNOWN, errorArgs = listOf(token.text))
            }
            is EqToken.LParen -> {
                val result = deeper { parseSum() }
                if (peek() !is EqToken.RParen) throw EqParseException("A bracket is not closed", errorKey = EngineErrorKeysAlgebra.SYSTEM_BRACKET_NOT_CLOSED)
                advance()
                result
            }
            else -> throw EqParseException("The expression is not complete", errorKey = EngineErrorKeysAlgebra.SYSTEM_EXPRESSION_NOT_COMPLETE)
        }
    }

    private fun multiplyOrFail(
        left: BivariatePolynomial,
        right: BivariatePolynomial,
    ): BivariatePolynomial = left.multiply(right).valueOrNull()
        ?: throw EqParseException("That expression is of too high a degree", errorKey = EngineErrorKeysAlgebra.SYSTEM_EXPRESSION_TOO_HIGH_DEGREE)

    private fun divideOrFail(
        left: BivariatePolynomial,
        divisor: BigDecimal,
    ): BivariatePolynomial = left.divide(divisor).valueOrNull()
        ?: throw EqParseException("Division by zero", errorKey = EngineErrorKeysAlgebra.COMMON_DIVISION_BY_ZERO)
}
