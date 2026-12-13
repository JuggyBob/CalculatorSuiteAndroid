package com.calcsuite.engine.calculus.ode

import com.calcsuite.core.formatNumber
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.Rat
import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.Simplifier
import com.calcsuite.engine.calculus.TOO_DEEP_MESSAGE
import kotlin.math.abs
import kotlin.math.exp

/** How the user wants the equation solved. */
enum class SolveMode(
    /** The short label shown on the chip. */
    val label: String,
    /** The full name, used where there is room for it. */
    val fullLabel: String,
) {
    SYMBOLIC("Symbolic", "Symbolic solution"),
    INITIAL_VALUE("Initial value", "Initial value problem"),
    NUMERICAL("Numerical", "Numerical approximation"),
}

/** The numerical domain and settings. */
data class NumericalSettings(
    val from: Double = 0.0,
    val to: Double = 5.0,
    val step: Double = 0.1,
    val method: NumericalMethod = NumericalMethod.RK4,
    /** An optional expression for the exact solution, for the error report. */
    val knownSolution: String? = null,
)

/** Everything the solver needs. */
data class OdeRequest(
    val equation: String,
    val mode: SolveMode = SolveMode.SYMBOLIC,
    val conditions: List<OdeCondition> = emptyList(),
    val numerical: NumericalSettings = NumericalSettings(),
    /** The independent variable when it is known; null means read it from the equation. */
    val variable: String? = null,
)

/**
 * Chooses a method for an equation and solves it.
 *
 * The dispatcher looks through the implemented methods in the order that
 * gives the most explicit answer, and when none of them applies it says
 * which method would have worked and offers the numerical route instead of
 * inventing a closed form.
 */
object OdeSolver {

    /** Solves the request. */
    fun solve(request: OdeRequest): OdeResult = try {
        solveImpl(request)
    } catch (e: StackOverflowError) {
        OdeResult.Invalid(TOO_DEEP_MESSAGE, EngineErrorMessage(EngineErrorKeysCalculus.GUARD_NESTED_TOO_DEEP))
    }

    private fun solveImpl(request: OdeRequest): OdeResult {
        val parsed = OdeParser.parse(request.equation, request.variable)
        val ode = when (parsed) {
            is CalcResult.Ok -> parsed.value
            is CalcResult.Err -> return OdeResult.Invalid(parsed.error.message, parsed.error.l10n)
        }
        val classification = OdeClassifier.classify(ode)

        // An initial value problem has to be well posed before it is attempted.
        if (request.mode == SolveMode.INITIAL_VALUE) {
            val problem = OdeConditionParser.checkSufficiency(request.conditions, ode.order)
            if (problem != null) return OdeResult.Invalid(problem)
        }

        if (request.mode == SolveMode.NUMERICAL) {
            return solveNumerically(request, ode, classification)
        }

        val symbolic = solveSymbolically(request, ode, classification)
        if (symbolic is OdeResult.Unsupported) {
            // An initial value problem still has a numerical answer.
            if (request.mode == SolveMode.INITIAL_VALUE) {
                return solveNumerically(request, ode, classification, symbolic.failure)
            }
            return symbolic
        }
        return symbolic
    }

    // ------------------------------------------------------------- symbolic

    private fun solveSymbolically(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
    ): OdeResult {
        // 1. Separable equations.
        val separable = classification.separable
        if (separable != null && ode.order == 1) {
            val separation = SeparableSolver.separate(ode, separable)
            if (separation != null) {
                return separableResult(request, ode, classification, separable, separation)
            }
        }

        // 2. Exact equations. (Before linear: standardisation (08-7) makes
        // some exact equations also classify as first-order linear, and the
        // exact potential construction is the more specific method.)
        if (classification.isExact && ode.order == 1) {
            val exact = exactResult(request, ode, classification)
            if (exact != null) return exact
        }

        // 3. First-order linear equations.
        if (classification.isFirstOrderLinear) {
            val linear = LinearFirstOrderSolver.solve(ode)
            if (linear != null) {
                return linearResult(request, ode, classification, linear)
            }
        }

        // 3. Linear equations with constant coefficients.
        if (classification.hasConstantCoefficients) {
            val constant = ConstantCoefficientSolver.solve(ode)
            if (constant != null) {
                return constantCoefficientResult(request, ode, classification, constant)
            }
        }


        // 5. Homogeneous first-order equations.
        if (classification.isHomogeneousFirstOrder && ode.order == 1) {
            val homogeneous = homogeneousResult(request, ode, classification)
            if (homogeneous != null) return homogeneous
        }

        return OdeResult.Unsupported(
            OdeFailure(
                message = unsupportedMessage(ode, classification),
                suggestedMethod = suggestedMethod(classification),
                suggestion = "The numerical route will still solve this initial value problem, " +
                    "stepping the solution forward from the starting point.",
            ),
        )
    }

    private fun unsupportedMessage(ode: ParsedOde, classification: OdeClassification): String {
        val dependent = ode.dependent
        return when {
            classification.order >= 2 && !classification.hasConstantCoefficients ->
                "This is a ${classification.order}th order equation whose coefficients are not all " +
                    "constants, so the characteristic equation does not apply, and no other " +
                    "implemented method covers it."
            classification.order >= 2 ->
                "This is a ${classification.order}th order equation with constant coefficients, " +
                    "but the particular solution could not be produced, so no closed form is given."
            OdeParser.containsVariable(ode.rhs, dependent) ->
                "This first-order equation is not separable, not linear in y, and not of the " +
                    "constant-coefficient form, so no implemented method applies to it."
            else ->
                "No implemented method applies to this equation."
        }
    }

    private fun suggestedMethod(classification: OdeClassification): OdeMethod? = when {
        classification.isHomogeneousFirstOrder -> OdeMethod.HOMOGENEOUS
        classification.isExact -> OdeMethod.EXACT
        classification.isFirstOrderLinear -> OdeMethod.FIRST_ORDER_LINEAR
        classification.separable != null -> OdeMethod.SEPARABLE
        classification.hasConstantCoefficients -> OdeMethod.CONSTANT_COEFFICIENT
        else -> null
    }

    // ------------------------------------------------------ separable result

    private fun separableResult(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
        form: SeparableForm,
        separation: SeparableSolver.Separation,
    ): OdeResult {
        val x = ode.independent
        val y = ode.dependent
        val steps = mutableListOf<String>()
        steps.add("The right-hand side separates: y′ = ${NodePrinter.print(form.a)}·${NodePrinter.print(form.b)}.")
        steps.add(
            "Dividing by ${NodePrinter.print(form.b)} and multiplying by dx gives the separated " +
                "equation dy ÷ ${NodePrinter.print(form.b)} = ${NodePrinter.print(form.a)}·dx.",
        )
        steps.add(
            "Integrating both sides: ∫ dy ÷ ${NodePrinter.print(form.b)} = ∫ ${NodePrinter.print(form.a)}·dx, " +
                "so ${NodePrinter.print(separation.gIntegral)} = ${NodePrinter.print(separation.fIntegral)} + C.",
        )

        val inversion = separation.inversion
        val general = inversion?.template?.replace("{C}", "C")
            ?: "${NodePrinter.print(separation.gIntegral)} = ${NodePrinter.print(separation.fIntegral)} + C"

        var particular: String? = null
        var constantText: String? = null
        var solutionNode: Node? = null
        val condition = request.conditions.firstOrNull { it.order == 0 }

        if (condition != null) {
            val equilibrium = separation.constantSolutions.firstOrNull { root ->
                abs(root - condition.value) <= 1e-10 * maxOf(1.0, abs(root), abs(condition.value))
            }
            if (equilibrium != null) {
                // The separated integrals divide by g(y), so they are not
                // defined at an equilibrium. Select the lost constant solution
                // explicitly instead of trying to evaluate ln|0| or 1/0.
                particular = "y = ${formatNumber(equilibrium)}"
                solutionNode = Node.Num(equilibrium)
                steps.add(
                    "The initial value y(${formatNumber(condition.at)}) = ${formatNumber(condition.value)} " +
                        "is a zero of ${NodePrinter.print(form.b)}, so the solution is the constant " +
                        "solution $particular.",
                )
            } else {
                // In the separated form the constant is additive: C = F(x₀) − G(y₀).
                val f0 = Evaluator.eval(separation.fIntegral, mapOf(x to condition.at)).valueOrNull()
                val g0 = Evaluator.eval(separation.gIntegral, mapOf(y to condition.value)).valueOrNull()
                if (f0 != null && g0 != null) {
                    val additive = f0 - g0
                    val magnitude = inversion?.constant?.invoke(additive) ?: additive
                    val shown = if (SeparableSolver.isLogarithmicInversion(separation.gIntegral, y) && condition.value < 0.0) {
                        -abs(magnitude)
                    } else {
                        magnitude
                    }
                    if (shown.isFinite()) {
                        constantText = formatNumber(shown)
                        steps.add(
                            "Using y(${formatNumber(condition.at)}) = ${formatNumber(condition.value)}: " +
                                "C = ${NodePrinter.print(separation.fIntegral)} at ${formatNumber(condition.at)} " +
                                "− ${NodePrinter.print(separation.gIntegral)} at ${formatNumber(condition.value)} = " +
                                "${formatNumber(additive)}" +
                                (if (inversion != null && shown != additive) {
                                    ", which is ${formatNumber(shown)} in the explicit form below."
                                } else {
                                    "."
                                }),
                        )
                        // 08-9: without a registered inversion the constant was
                        // shown in the steps but no particular was emitted at
                        // all. The implicit form with the constant inserted
                        // is still the particular solution.
                        particular = inversion?.template?.replace("{C}", formatNumber(shown))
                            ?: "${NodePrinter.print(separation.gIntegral)} = ${NodePrinter.print(separation.fIntegral)} + ${formatNumber(additive)}"
                        solutionNode = inversion?.node?.invoke(shown)
                    }
                }
            }
        }

        var constantNote: String? = null
        if (separation.constantSolutions.isNotEmpty()) {
            val values = separation.constantSolutions.joinToString(", ") { formatNumber(it) }
            constantNote =
                "Dividing by ${NodePrinter.print(form.b)} loses the constant solutions where it " +
                    "is zero. Those are y = $values, and they are solutions of the original " +
                    "equation as well."
            steps.add(constantNote)
        }

        return OdeResult.Solved(
            OdeSolution(
                equation = ode.display,
                method = OdeMethod.SEPARABLE,
                classification = classification,
                generalSolution = general,
                particularSolution = particular,
                constants = listOfNotNull(constantText?.let { "C" to it }),
                steps = steps,
                verification = verifyBySubstitution(ode, solutionNode, x, y, request.conditions),
                interpretation = "The solution describes how $y changes with $x for the " +
                    "separated equation, together with any constant solutions that were lost " +
                    "when the two sides were divided.",
                assumptions = buildList {
                    add("The right-hand side is a product of a factor of $x alone and a factor of $y alone.")
                    if (constantNote != null) add(constantNote)
                },
                numerical = null,
                limitation = null,
                solutionNode = solutionNode,
            ),
        )
    }

    // ----------------------------------------------------- linear result

    private fun linearResult(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
        linear: LinearFirstOrderSolver.Result,
    ): OdeResult {
        val x = ode.independent
        val y = ode.dependent
        val steps = mutableListOf<String>()
        steps.add("Put the equation in the standard form y′ + P(x)·y = Q(x).")
        steps.add("  P(x) = ${NodePrinter.print(linear.p)}")
        steps.add("  Q(x) = ${NodePrinter.print(linear.q)}")
        steps.add("The integrating factor is μ(x) = e^(∫P dx) = e^(${NodePrinter.print(linear.pIntegral)}).")
        steps.add(
            "Multiplying the equation by μ turns the left-hand side into the derivative of " +
                "μ·y, because (μ·y)′ = μ·y′ + μ′·y = μ·(y′ + P·y).",
        )
        steps.add("Integrating gives μ·y = ∫ μ·Q dx + C, so y = (∫ μ·Q dx + C) ÷ μ.")

        val homogeneousText = "C·e^(−${NodePrinter.print(linear.pIntegral)})"
        var general: String
        var particular: String? = null
        var constantText: String? = null
        var solutionNode: Node? = null

        if (linear.particular != null) {
            val particularText = NodePrinter.print(linear.particular)
            general = "$particularText + $homogeneousText"
            steps.add("A particular solution is y_p = $particularText.")

            val condition = request.conditions.firstOrNull { it.order == 0 }
            if (condition != null) {
                val particularValue = Evaluator.eval(linear.particular, mapOf(x to condition.at)).valueOrNull()
                val homogeneousValue = Evaluator.eval(linear.homogeneous, mapOf(x to condition.at)).valueOrNull()
                if (particularValue != null && homogeneousValue != null && abs(homogeneousValue) > 1e-14) {
                    val c = (condition.value - particularValue) / homogeneousValue
                    constantText = formatNumber(c)
                    steps.add(
                        "Using y(${formatNumber(condition.at)}) = ${formatNumber(condition.value)}: " +
                            "C = (${formatNumber(condition.value)} − ${formatNumber(particularValue)}) ÷ " +
                            "${formatNumber(homogeneousValue)} = ${formatNumber(c)}.",
                    )
                    particular = "$particularText + ${formatNumber(c)}·e^(−${NodePrinter.print(linear.pIntegral)})"
                    solutionNode = OdeParser.addTerms(
                        linear.particular,
                        Node.Mul(Node.Num(c), linear.homogeneous),
                    )
                }
            }
        } else {
            general = "y = e^(−${NodePrinter.print(linear.pIntegral)})·(∫ e^(${NodePrinter.print(linear.pIntegral)})·${NodePrinter.print(linear.q)} dx + C)"
            steps.add(
                "The remaining integral ∫ e^(${NodePrinter.print(linear.pIntegral)})·${NodePrinter.print(linear.q)} dx " +
                    "has no elementary antiderivative, so the solution is given in this form.",
            )
        }

        return OdeResult.Solved(
            OdeSolution(
                equation = ode.display,
                method = OdeMethod.FIRST_ORDER_LINEAR,
                classification = classification,
                generalSolution = general,
                particularSolution = particular,
                constants = listOfNotNull(constantText?.let { "C" to it }),
                steps = steps,
                verification = verifyBySubstitution(ode, solutionNode, x, y, request.conditions),
                interpretation = "The solution describes how $y changes with $x for a linear " +
                    "equation: the homogeneous part is the decay or growth set by the equation, and " +
                    "the particular part is the response to the forcing term.",
                assumptions = listOf(
                    "The equation is linear in $y, so an integrating factor exists.",
                    if (linear.particular == null) {
                        "The particular solution is only given in quadrature, because the remaining " +
                            "integral has no elementary antiderivative."
                    } else {
                        "The particular solution was produced by undetermined coefficients."
                    },
                ),
                numerical = null,
                limitation = null,
                solutionNode = solutionNode,
            ),
        )
    }

    // ------------------------------------------- constant coefficient result

    private fun constantCoefficientResult(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
        result: ConstantCoefficientSolver.Result,
    ): OdeResult {
        val x = ode.independent
        val y = ode.dependent
        val steps = mutableListOf<String>()
        steps.add(
            "The equation has constant coefficients, so the homogeneous solution comes from the " +
                "characteristic equation.",
        )
        steps.add(
            "Characteristic equation: " +
                ConstantCoefficientSolver.renderPolynomial(result.characteristic, "r") + " = 0",
        )
        steps.add(
            "Its roots are " + result.roots.joinToString(", ") {
                if (it.isReal) {
                    "r = ${formatNumber(it.real)}" + if (it.multiplicity > 1) " (multiplicity ${it.multiplicity})" else ""
                } else {
                    "r = ${formatNumber(it.real)} ${if (it.imaginary < 0) "−" else "+"} ${formatNumber(abs(it.imaginary))}i"
                }
            } + ".",
        )
        steps.add("That gives the homogeneous solution y_h = ${result.homogeneous}.")

        val particularText = result.particularText
        if (particularText != null) {
            steps.add("A particular solution by undetermined coefficients is y_p = $particularText.")
        } else if (OdeParser.isZero(ode.rhs)) {
            steps.add(
                "The right-hand side is zero, so the equation is homogeneous and the general " +
                    "solution is the answer.",
            )
        } else {
            steps.add(
                "No particular solution could be produced for this forcing term, so only the " +
                    "homogeneous solution is given.",
            )
        }

        var general = result.homogeneous
        if (particularText != null) general = "$particularText + ${result.homogeneous}"
        var particular: String? = null
        var solutionNode: Node? = result.particular
        val constants = mutableListOf<Pair<String, String>>()

        // Apply the conditions by solving for the constants. For a
        // nonhomogeneous equation the particular solution and its derivatives
        // must be subtracted from the right-hand side first.
        val conditions = request.conditions.sortedBy { it.order }
        if (conditions.isNotEmpty()) {
            if (result.basis.isEmpty() || conditions.size != result.basis.size) {
                return OdeResult.Invalid("The initial conditions could not be matched to the homogeneous basis.")
            }
            val matrix = ArrayList<List<Double>>()
            val rhs = ArrayList<Double>()
            for (condition in conditions) {
                val row = ArrayList<Double>(result.basis.size)
                for (basis in result.basis) {
                    // A condition on y⁽ᵏ⁾ is a condition on the k-th derivative
                    // of the basis functions, not on the basis functions.
                    var function: Node = basis
                    repeat(condition.order) {
                        function = DifferentiationEngine.differentiate(function, x).valueOrNull()
                            ?: return OdeResult.Invalid("A basis derivative could not be formed for the conditions.")
                    }
                    val value = Evaluator.eval(function, mapOf(x to condition.at)).valueOrNull()
                        ?: return OdeResult.Invalid("A basis function could not be evaluated at the initial point.")
                    if (!value.isFinite()) return OdeResult.Invalid("The initial-condition system is not representable.")
                    row.add(value)
                }
                var particularDerivative = result.particular
                if (particularDerivative != null) {
                    repeat(condition.order) {
                        val current = particularDerivative ?: return OdeResult.Invalid("The particular solution could not be differentiated for the conditions.")
                        particularDerivative = DifferentiationEngine.differentiate(current, x).valueOrNull()
                            ?: return OdeResult.Invalid("The particular solution could not be differentiated for the conditions.")
                    }
                }
                val particularValue = particularDerivative
                    ?.let { Evaluator.eval(it, mapOf(x to condition.at)).valueOrNull() }
                    ?: if (result.particular == null) 0.0 else return OdeResult.Invalid("The particular solution is undefined at the initial point.")
                if (!particularValue.isFinite()) return OdeResult.Invalid("The particular solution is not representable at the initial point.")
                val adjusted = condition.value - particularValue
                if (!adjusted.isFinite()) return OdeResult.Invalid("The initial-condition system is not representable.")
                matrix.add(row)
                rhs.add(adjusted)
            }
            val solved = LinearSolve.solveReal(matrix, rhs)
                ?: return OdeResult.Invalid("The initial conditions could not be solved for the constants.")
            if (solved.any { !it.isFinite() }) {
                return OdeResult.Invalid("The initial-condition constants are not representable.")
            }
            solved.forEachIndexed { index, value ->
                constants.add("C${index + 1}" to formatNumber(value))
            }
            val terms = result.basis.mapIndexed { index, basis ->
                val value = solved[index]
                if (value == 0.0) null else "${formatNumber(value)}·${NodePrinter.print(basis)}"
            }.filterNotNull()
            particular = renderParticularCombination(particularText, terms)
            // The solution as a tree, for ODE and condition verification.
            var node: Node? = result.particular
            for (index in result.basis.indices) {
                val value = solved[index]
                if (value == 0.0) continue
                node = OdeParser.addTerms(node, Node.Mul(Node.Num(value), result.basis[index]))
            }
            solutionNode = node ?: Node.Num(0.0)
            steps.add(
                "After subtracting the particular solution's derivatives, the conditions give " +
                    conditions.size + " equation(s) for " + result.basis.size + " constant(s), solved to give " +
                    constants.joinToString(", ") { "${it.first} = ${it.second}" } + ".",
            )
        }

        val verification = verifyBySubstitution(ode, solutionNode, x, y, request.conditions)
        if (verification?.verified == false) {
            return OdeResult.Invalid("The computed solution did not satisfy the equation and initial conditions: ${verification.detail}")
        }

        return OdeResult.Solved(
            OdeSolution(
                equation = ode.display,
                method = OdeMethod.CONSTANT_COEFFICIENT,
                classification = classification,
                generalSolution = general,
                particularSolution = particular,
                constants = constants,
                steps = steps,
                verification = verification,
                interpretation = "The homogeneous part is the motion the equation would have " +
                    "without any forcing term; the particular part is the response to the " +
                    "forcing term.",
                assumptions = listOf(
                    "The coefficients of the derivatives are constants, so the characteristic " +
                        "equation applies.",
                    if (particularText == null) {
                        "No particular solution was produced, so the answer covers the homogeneous " +
                            "solution only."
                    } else {
                        "The particular solution was produced by undetermined coefficients."
                    },
                ),
                numerical = null,
                limitation = null,
                solutionNode = solutionNode,
            ),
        )
    }

    /** Renders a particular solution plus signed homogeneous terms. */
    private fun renderParticularCombination(particularText: String?, terms: List<String>): String {
        if (particularText == null && terms.isEmpty()) return "0"
        return buildString {
            if (particularText != null) append(particularText)
            terms.forEachIndexed { index, raw ->
                val negative = raw.startsWith("-")
                val magnitude = if (negative) raw.substring(1) else raw
                val body = magnitude.removePrefix("1·")
                when {
                    index == 0 && particularText == null -> append(if (negative) "−" else "").append(body)
                    negative -> append(" − ").append(body)
                    else -> append(" + ").append(body)
                }
            }
        }
    }

    // --------------------------------------------------------- exact result

    /**
     * Builds the potential of the exact form a1·y′ + a0·y = F.
     *
     * Moving everything to one side gives M = a0·y − F and N = a1. The parser
     * keeps N free of y, so the y-coefficient of the potential is N itself and
     * its value at y = 0 is −∫F(x,0) dx. Adding a full ∫N dy on top of ∫M dx
     * would count the overlap twice and give a wrong potential.
     */
    private fun exactResult(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
    ): OdeResult? {
        val x = ode.independent
        val y = ode.dependent
        val a0 = ode.coefficient(0) ?: Node.Num(0.0)
        val a1 = ode.coefficient(1) ?: return null
        if (OdeParser.containsVariable(a1, y)) return null

        val m = Simplifier.simplify(OdeParser.subtractTerms(Node.Mul(a0, Node.Var(y)), ode.rhs))
        val fAtZero = replaceVariable(ode.rhs, y, Node.Num(0.0))
        val q = IntegrationEngine.antiderivative(Node.Neg(fAtZero), x)
            ?.let { Simplifier.simplify(it) } ?: return null
        val potential = OdeParser.addTerms(Node.Mul(a1, Node.Var(y)), q)

        val steps = mutableListOf<String>()
        steps.add(
            "The standard form is ${NodePrinter.print(a1)}·y′ + ${NodePrinter.print(a0)}·y = F, " +
                "so M = a0·y − F = ${NodePrinter.print(m)} and N = a1 = ${NodePrinter.print(a1)}.",
        )
        steps.add(
            "The mixed partials agree, ∂M/∂y = ∂N/∂x, so the equation is exact and " +
                "a potential Φ with ∂Φ/∂x = M and ∂Φ/∂y = N exists.",
        )
        steps.add("N contains no y, so Φ = ${NodePrinter.print(a1)}·y + q(x).")
        steps.add(
            "Putting y = 0 in F leaves ${NodePrinter.print(fAtZero)}, so " +
                "q(x) = −∫F(x,0) dx = ${NodePrinter.print(q)}.",
        )
        val generalNode = Simplifier.simplify(
            Node.Div(OdeParser.addTerms(Node.Var("C"), Node.Neg(q)), a1),
        )
        val general = "y = ${NodePrinter.print(generalNode)}"
        steps.add(
            "The level curves are ${NodePrinter.print(a1)}·y + (${NodePrinter.print(q)}) = C, " +
                "hence $general.",
        )

        // Check the potential itself before using it: the classification can be
        // right while an antiderivative is not, and nothing else would catch it.
        val potentialVerification = verifyPotential(potential, m, a1, x, y) ?: return null
        if (!potentialVerification.verified) return null

        var particular: String? = null
        var constantText: String? = null
        var solutionNode: Node? = null
        val condition = request.conditions.firstOrNull { it.order == 0 }
        if (condition != null) {
            val p0 = Evaluator.eval(a1, mapOf(x to condition.at)).valueOrNull()
            val q0 = Evaluator.eval(q, mapOf(x to condition.at)).valueOrNull()
            if (p0 != null && q0 != null && p0.isFinite() && q0.isFinite() && abs(p0) > 1e-14) {
                val c = p0 * condition.value + q0
                if (c.isFinite()) {
                    constantText = formatNumber(c)
                    solutionNode = Simplifier.simplify(
                        Node.Div(OdeParser.addTerms(Node.Num(c), Node.Neg(q)), a1),
                    )
                    particular = "y = ${NodePrinter.print(solutionNode)}"
                    steps.add(
                        "Using y(${formatNumber(condition.at)}) = ${formatNumber(condition.value)}: " +
                            "C = N(x₀)·y₀ + q(x₀) = ${formatNumber(p0)}·${formatNumber(condition.value)} " +
                            "+ (${formatNumber(q0)}) = $constantText.",
                    )
                }
            }
        }

        val verification = solutionNode
            ?.let { verifyBySubstitution(ode, it, x, y, request.conditions) }
            ?: potentialVerification
        if (!verification.verified) return null

        return OdeResult.Solved(
            OdeSolution(
                equation = ode.display,
                method = OdeMethod.EXACT,
                classification = classification,
                generalSolution = general,
                particularSolution = particular,
                constants = listOfNotNull(constantText?.let { "C" to it }),
                steps = steps,
                verification = verification,
                interpretation = "The left-hand side is the derivative of a potential function, " +
                    "so the solution is a level curve of that potential.",
                assumptions = listOf(
                    "The equation is exact, so the two sides are the partial derivatives of a potential.",
                    "The derivative coefficient contains no y, so the potential is linear in y.",
                ),
                numerical = null,
                limitation = if (solutionNode == null) {
                    "No particular solution was produced, so the constant stays arbitrary."
                } else {
                    null
                },
                solutionNode = solutionNode,
            ),
        )
    }

    /** Replaces a variable everywhere in a tree, used to read F(x,0). */
    private fun replaceVariable(node: Node, name: String, value: Node): Node = when (node) {
        is Node.Num, is Node.Const -> node
        is Node.Var -> if (node.name.equals(name, ignoreCase = true)) value else node
        is Node.Neg -> Node.Neg(replaceVariable(node.a, name, value))
        is Node.Add -> Node.Add(replaceVariable(node.a, name, value), replaceVariable(node.b, name, value))
        is Node.Sub -> Node.Sub(replaceVariable(node.a, name, value), replaceVariable(node.b, name, value))
        is Node.Mul -> Node.Mul(replaceVariable(node.a, name, value), replaceVariable(node.b, name, value))
        is Node.Div -> Node.Div(replaceVariable(node.a, name, value), replaceVariable(node.b, name, value))
        is Node.Pow -> Node.Pow(replaceVariable(node.a, name, value), replaceVariable(node.b, name, value))
        is Node.Fun -> Node.Fun(node.name, node.args.map { replaceVariable(it, name, value) })
    }

    /** Differentiates the potential and compares it with M and N at sample points. */
    private fun verifyPotential(
        potential: Node,
        m: Node,
        n: Node,
        x: String,
        y: String,
    ): OdeVerification? {
        val px = OdeClassifier.partial(potential, x) ?: return null
        val py = OdeClassifier.partial(potential, y) ?: return null
        var worst = 0.0
        var scale = 1.0
        var compared = 0
        for (atX in listOf(0.37, 1.0, 2.0, -1.25)) {
            for (atY in listOf(0.31, 0.9, 1.7, -0.6)) {
                val env = mapOf(x to atX, y to atY)
                val pxValue = Evaluator.eval(px, env).valueOrNull() ?: continue
                val mValue = Evaluator.eval(m, env).valueOrNull() ?: continue
                val pyValue = Evaluator.eval(py, env).valueOrNull() ?: continue
                val nValue = Evaluator.eval(n, env).valueOrNull() ?: continue
                worst = maxOf(worst, abs(pxValue - mValue), abs(pyValue - nValue))
                scale = maxOf(scale, abs(pxValue), abs(mValue), abs(pyValue), abs(nValue))
                compared++
            }
        }
        // 08-15: no evaluable sample point is not a pass. Returning null
        // here is the existing "could not be checked" outcome, so the exact
        // result is abandoned instead of claiming a verified potential.
        if (compared == 0) return null
        return OdeVerification(
            verified = worst <= 1e-9 * scale,
            what = "The potential was differentiated and compared with M and N.",
            detail = "Largest potential residual: ${formatNumber(worst)}",
        )
    }

    // --------------------------------------------------- homogeneous result

    /**
     * The solution of a homogeneous first-order equation, for the case where
     * the right-hand side is linear in the ratio y/x: y' = a·(y/x) + b.
     *
     * Substituting y = v·x gives x·dv/dx = (a − 1)·v + b. For a ≠ 1 that
     * separates; for a = 1 it gives v = b·ln|x| + C (08-5: this case used to
     * return null even though it is elementary). An initial condition, when
     * one is given, is applied to fix C instead of being dropped.
     */
    private fun homogeneousResult(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
    ): OdeResult? {
        val x = ode.independent
        val y = ode.dependent
        // The right-hand side has to be a·(y/x) + b. Use the normalised form
        // y' = ... so a non-unit coefficient of y' does not distort a and b.
        val ratio = findRatio(ode.normalisedRhs, x, y) ?: return null
        val a = ratio.first
        val b = ratio.second
        val steps = mutableListOf<String>()
        steps.add("The right-hand side depends only on the ratio y/x, so the equation is homogeneous.")
        steps.add("Substitute y = v·x, so y′ = v + x·dv/dx and the equation becomes x·dv/dx = ${formatNumber(a)}·v + ${formatNumber(b)} − v.")
        val isUnitSlope = abs(a - 1.0) < 1e-12
        val general: String
        val template: (Double) -> Node
        val interpretation: String
        if (isUnitSlope && abs(b) < 1e-12) {
            steps.add("That gives x·dv/dx = 0, so v is constant and y = C·x.")
            general = "y = C·x"
            template = { c -> Node.Mul(Node.Num(c), Node.Var(x)) }
            interpretation = "Every straight line through the origin is a solution."
        } else if (isUnitSlope) {
            general = if (abs(b - 1.0) < 1e-12) {
                "y = x·(ln|x| + C)"
            } else {
                "y = x·(${formatNumber(b)}·ln|x| + C)"
            }
            template = { c ->
                Node.Mul(
                    Node.Var(x),
                    OdeParser.addTerms(
                        Node.Mul(
                            Node.Num(b),
                            Node.Fun("ln", listOf(Node.Fun("abs", listOf(Node.Var(x))))),
                        ),
                        Node.Num(c),
                    ),
                )
            }
            steps.add("Integrating gives v = ${formatNumber(b)}·ln|x| + C, so $general.")
            interpretation = "The solution curves are the straight lines of a family whose " +
                "shape is set by the ratio in the equation."
        } else {
            steps.add("Separating gives dv ÷ ((${formatNumber(a)} − 1)·v + ${formatNumber(b)}) = dx ÷ x.")
            general = "y = x·(C·x^${formatNumber(a - 1)} − ${formatNumber(b)}) ÷ ${formatNumber(a - 1)}"
            template = { c ->
                Node.Div(
                    Node.Mul(
                        Node.Var(x),
                        OdeParser.subtractTerms(
                            Node.Mul(Node.Num(c), Node.Pow(Node.Var(x), Node.Num(a - 1.0))),
                            Node.Num(b),
                        ),
                    ),
                    Node.Num(a - 1.0),
                )
            }
            steps.add("Integrating and solving for y gives $general.")
            interpretation = "The solution curves are the straight lines of a family whose " +
                "shape is set by the ratio in the equation."
        }

        // Apply an initial condition instead of dropping it (08-5). Each
        // template above is affine in its constant: template(c) =
        // template(0) + c·(template(1) − template(0)), so two evaluations at
        // the condition point determine c.
        var particular: String? = null
        var constantText: String? = null
        var solutionNode: Node? = null
        val condition = request.conditions.firstOrNull { it.order == 0 }
        if (condition != null) {
            val baseValue = Evaluator.eval(template(0.0), mapOf(x to condition.at)).valueOrNull()
            val unitValue = Evaluator.eval(template(1.0), mapOf(x to condition.at)).valueOrNull()
            if (baseValue == null || unitValue == null) {
                return OdeResult.Invalid(
                    "The initial condition could not be applied because the homogeneous " +
                        "solution is undefined at $x = ${formatNumber(condition.at)}.",
                )
            }
            val coefficientOfC = unitValue - baseValue
            if (!baseValue.isFinite() || !coefficientOfC.isFinite()) {
                return OdeResult.Invalid("The initial-condition constant is not representable.")
            }
            val c = if (coefficientOfC == 0.0) {
                if (condition.value != baseValue) {
                    return OdeResult.Invalid(
                        "No solution of this form satisfies " +
                            "y(${formatNumber(condition.at)}) = ${formatNumber(condition.value)}.",
                    )
                }
                0.0
            } else {
                (condition.value - baseValue) / coefficientOfC
            }
            if (!c.isFinite()) {
                return OdeResult.Invalid("The initial-condition constant is not representable.")
            }
            constantText = formatNumber(c)
            val nodeForCondition = template(c)
            solutionNode = nodeForCondition
            particular = "y = ${NodePrinter.print(Simplifier.simplify(nodeForCondition))}"
            steps.add(
                "Using y(${formatNumber(condition.at)}) = ${formatNumber(condition.value)} gives C = $constantText.",
            )
        }

        val verification = verifyBySubstitution(ode, solutionNode, x, y, request.conditions)
        if (verification?.verified == false) {
            return OdeResult.Invalid(
                "The computed solution did not satisfy the equation and initial conditions: ${verification.detail}",
            )
        }

        return OdeResult.Solved(
            OdeSolution(
                equation = ode.display,
                method = OdeMethod.HOMOGENEOUS,
                classification = classification,
                generalSolution = general,
                particularSolution = particular,
                constants = listOfNotNull(constantText?.let { "C" to it }),
                steps = steps,
                verification = verification,
                interpretation = interpretation,
                assumptions = listOf("The right-hand side depends only on y/x."),
                numerical = null,
                limitation = null,
                solutionNode = solutionNode,
            ),
        )
    }

    /**
     * Recognises a right-hand side of the form `a·(y/x) + b`.
     */
    private fun findRatio(node: Node, x: String, y: String): Pair<Double, Double>? {
        fun isVar(candidate: Node, name: String): Boolean =
            candidate is Node.Var && candidate.name.equals(name, ignoreCase = true)

        // The coefficient a when a term is exactly a·(y/x), else null.
        fun ratioCoefficient(term: Node): Double? {
            if (term is Node.Div && isVar(term.a, y) && isVar(term.b, x)) return 1.0
            if (term is Node.Neg) return ratioCoefficient(term.a)?.let { -it }
            if (term is Node.Mul) {
                val left = OdeParser.numericValue(term.a)
                val rightFactor = term.b
                if (left != null && rightFactor is Node.Div &&
                    isVar(rightFactor.a, y) && isVar(rightFactor.b, x)
                ) {
                    return left
                }
                val right = OdeParser.numericValue(term.b)
                val leftFactor = term.a
                if (right != null && leftFactor is Node.Div &&
                    isVar(leftFactor.a, y) && isVar(leftFactor.b, x)
                ) {
                    return right
                }
            }
            if (term is Node.Div && isVar(term.b, x)) {
                val numerator = term.a
                if (numerator is Node.Mul) {
                    val coefficient = OdeParser.numericValue(numerator.a)
                    if (coefficient != null && isVar(numerator.b, y)) return coefficient
                }
            }
            return null
        }

        return when (node) {
            is Node.Add -> {
                val leftCoefficient = ratioCoefficient(node.a)
                val rightConstant = OdeParser.numericValue(node.b)
                if (leftCoefficient != null && rightConstant != null) {
                    leftCoefficient to rightConstant
                } else {
                    val rightCoefficient = ratioCoefficient(node.b)
                    val leftConstant = OdeParser.numericValue(node.a)
                    if (rightCoefficient != null && leftConstant != null) {
                        rightCoefficient to leftConstant
                    } else {
                        null
                    }
                }
            }
            is Node.Sub -> {
                val leftCoefficient = ratioCoefficient(node.a)
                val rightConstant = OdeParser.numericValue(node.b)
                if (leftCoefficient != null && rightConstant != null) {
                    leftCoefficient to -rightConstant
                } else {
                    val rightCoefficient = ratioCoefficient(node.b)
                    val leftConstant = OdeParser.numericValue(node.a)
                    if (rightCoefficient != null && leftConstant != null) {
                        -rightCoefficient to leftConstant
                    } else {
                        null
                    }
                }
            }
            else -> ratioCoefficient(node)?.let { it to 0.0 }
        }
    }
    // ------------------------------------------------------- numerical route

    private fun solveNumerically(
        request: OdeRequest,
        ode: ParsedOde,
        classification: OdeClassification,
        fallback: OdeFailure? = null,
    ): OdeResult {
        // 08-1: the numerical stepper is first-order only. Refusing here keeps
        // a higher-order equation (and its derivative conditions) from being
        // silently stepped as y' = y⁽ⁿ⁾, in NUMERICAL mode and in the
        // INITIAL_VALUE fallback alike.
        if (ode.order != 1) {
            return OdeResult.Invalid(
                "The numerical stepper only integrates first-order equations, " +
                    "but this equation has order ${ode.order}.",
            )
        }
        val condition = request.conditions.firstOrNull { it.order == 0 }
        val x0 = condition?.at ?: request.numerical.from
        val y0 = condition?.value ?: 0.0
        if (condition == null && request.mode == SolveMode.INITIAL_VALUE) {
            return OdeResult.Invalid("An initial value problem needs a starting value y(x₀) = …",
                EngineErrorMessage(EngineErrorKeysCalculus.ODE_NEEDS_INITIAL_VALUE))
        }
        val settings = request.numerical
        if (settings.step <= 0.0) {
            return OdeResult.Invalid("The step size must be greater than zero.",
                EngineErrorMessage(EngineErrorKeysCalculus.ODE_NUMERICAL_STEP_NOT_POSITIVE))
        }
        if (settings.to <= settings.from) {
            return OdeResult.Invalid("The end of the interval must be greater than its start.",
                EngineErrorMessage(EngineErrorKeysCalculus.ODE_INTERVAL_NOT_INCREASING))
        }
        // Check the real starting point, not just settings.from: the initial
        // condition may lie far outside the requested interval.
        val needed = (settings.to - x0) / settings.step
        if (!needed.isFinite() || needed <= 0.0 || needed > NumericalOdeSolver.MAX_STEPS) {
            val count = if (needed.isFinite()) needed.toLong().toString() else "an excessive number of"
            return OdeResult.Invalid(
                "That would take $count steps, which is more than the tool will run. " +
                    "Use a larger step or a shorter interval.",
                EngineErrorMessage(EngineErrorKeysCalculus.ODE_TOO_MANY_STEPS, listOf(count)),
            )
        }

        val known = settings.knownSolution
            ?.let { CalculusParserBridge.parse(it).valueOrNull() }
        val numerical = NumericalOdeSolver.solve(
            ode = ode,
            method = settings.method,
            x0 = x0,
            y0 = y0,
            to = settings.to,
            step = settings.step,
            knownSolution = known,
        )
        // An undefined slope or overflowing step is an invalid problem, not a
        // solved one. The numerical result carries the failure location/reason.
        numerical.failure?.let { return OdeResult.Invalid(it) }

        val stepsText = mutableListOf<String>()
        stepsText.addAll(numerical.steps)
        if (fallback != null) {
            stepsText.add("No closed form was produced: ${fallback.message}")
        }

        return OdeResult.Solved(
            OdeSolution(
                equation = ode.display,
                method = OdeMethod.NUMERICAL,
                classification = classification,
                generalSolution = null,
                particularSolution = null,
                constants = emptyList(),
                steps = stepsText,
                verification = null,
                interpretation = "This is an approximation, not an exact solution. The values " +
                    "are the best the chosen method can give at the step size used; halving the " +
                    "step brings them closer to the true solution.",
                assumptions = listOf(
                    "The solution is approximated, not solved exactly.",
                    "The method is ${settings.method.label}, which is ${settings.method.order} " +
                        "order accurate.",
                ),
                numerical = numerical,
                limitation = "A numerical solution is only as good as its step size and method.",
            ),
        )
    }

    // ----------------------------------------------------------- verification

    /**
     * Substitutes the solution back into the equation and measures the residual.
     *
     * The solution is differentiated with the engine's own differentiation, so
     * the check is a real one: the derivative of the answer is compared with the
     * right-hand side of the equation, at a few points along the solution.
     */
    private fun verifyBySubstitution(
        ode: ParsedOde,
        solutionNode: Node?,
        x: String,
        y: String,
        conditions: List<OdeCondition>,
    ): OdeVerification? {
        if (solutionNode == null) return null
        if (OdeParser.containsVariable(solutionNode, y)) return null

        // Keep every derivative tree so both the ODE residual and each initial
        // condition can be checked against the same symbolic solution.
        val derivatives = ArrayList<Node>(ode.order + 1)
        derivatives.add(solutionNode)
        repeat(ode.order) {
            val next = DifferentiationEngine.differentiate(derivatives.last(), x).valueOrNull()
                ?: return null
            derivatives.add(next)
        }

        var worstOde = 0.0
        var odeScale = 1.0
        var checkedOde = 0
        val samplePoints = (conditions.map { it.at } + listOf(0.4, 0.9, 1.3)).distinct()
        for (at in samplePoints) {
            val values = derivatives.map { Evaluator.eval(it, mapOf(x to at)).valueOrNull() }
            if (values.any { it == null }) continue
            val finiteValues = values.filterNotNull()
            val environment = mutableMapOf(x to at, y to finiteValues[0])
            // OdeParser uses yd1, yd2, ... for y′, y″, ... .
            for (order in 1..ode.order) environment[OdeParser.derivativeName(order)] = finiteValues[order]
            val left = finiteValues[ode.order]
            val right = Evaluator.eval(ode.normalisedRhs, environment).valueOrNull() ?: continue
            val residual = abs(left - right)
            if (residual > worstOde) worstOde = residual
            odeScale = maxOf(odeScale, abs(left), abs(right))
            checkedOde++
        }

        var worstCondition = 0.0
        var conditionScale = 1.0
        for (condition in conditions) {
            val derivative = derivatives.getOrNull(condition.order) ?: return OdeVerification(
                verified = false,
                what = "The initial conditions could not be checked.",
                detail = "No derivative of order ${condition.order} was available.",
            )
            val actual = Evaluator.eval(derivative, mapOf(x to condition.at)).valueOrNull()
                ?: return OdeVerification(
                    verified = false,
                    what = "The initial conditions could not be checked.",
                    detail = "The solution is undefined at an initial-condition point.",
                )
            val residual = abs(actual - condition.value)
            worstCondition = maxOf(worstCondition, residual)
            conditionScale = maxOf(conditionScale, abs(actual), abs(condition.value))
        }

        if (checkedOde == 0 && conditions.isEmpty()) return null
        // 08-15: zero evaluable ODE samples is not a pass. Without this, a
        // solution whose equation is undefined at every sample point (for
        // example one mentioning an unbound parameter variable) counted as
        // verified as long as the initial conditions checked out.
        val odeVerified = checkedOde > 0 && worstOde <= 1e-6 * odeScale
        val conditionsVerified = worstCondition <= 1e-6 * conditionScale
        val detail = buildList {
            if (checkedOde > 0) {
                add("Largest ODE residual: ${formatNumber(worstOde)}")
            } else {
                add("No ODE sample point could be evaluated.")
            }
            if (conditions.isNotEmpty()) add("Largest initial-condition residual: ${formatNumber(worstCondition)}")
        }.joinToString("; ")
        return OdeVerification(
            verified = odeVerified && conditionsVerified,
            what = "The solution was differentiated and checked against the equation" +
                if (conditions.isNotEmpty()) " and every initial condition." else ".",
            detail = detail,
        )
    }
}

/** A small bridge so the ODE code can reach the expression parser. */
internal object CalculusParserBridge {
    fun parse(text: String): CalcResult<Node> =
        com.calcsuite.engine.calculus.CalculusParser.parse(text)
}
