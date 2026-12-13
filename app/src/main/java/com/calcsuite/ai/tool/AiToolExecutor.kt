package com.calcsuite.ai.tool

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.formatNumber
import com.calcsuite.core.ok
import com.calcsuite.engine.advanced.ComplexAnalysis
import com.calcsuite.engine.advanced.ComplexNum
import com.calcsuite.engine.advanced.FourierEngine
import com.calcsuite.engine.advanced.LinearAlgebra
import com.calcsuite.engine.advanced.Matrix
import com.calcsuite.engine.advanced.MeasureEngine
import com.calcsuite.engine.advanced.Interval
import com.calcsuite.engine.advanced.RealSet
import com.calcsuite.engine.advanced.PdeEngine
import com.calcsuite.engine.advanced.PdeKind
import com.calcsuite.engine.algebra.CombinatoricsEngine
import com.calcsuite.engine.algebra.GcfLcmEngine
import com.calcsuite.engine.algebra.PrimeEngine
import com.calcsuite.engine.algebra.inequality.InequalityMode
import com.calcsuite.engine.algebra.inequality.InequalityResult
import com.calcsuite.engine.algebra.inequality.InequalitySolver
import com.calcsuite.engine.algebra.inequality.SolutionSet
import com.calcsuite.engine.calculus.CalculusEngine
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.EquationEngine
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.multivariable.MultiExtras
import com.calcsuite.engine.calculus.multivariable.MultiOperation
import com.calcsuite.engine.calculus.multivariable.MultivariableEngine
import com.calcsuite.engine.calculus.multivariable.MultivariableOperations
import com.calcsuite.engine.calculus.ode.NumericalMethod
import com.calcsuite.engine.calculus.ode.NumericalSettings
import com.calcsuite.engine.calculus.ode.OdeCondition
import com.calcsuite.engine.calculus.ode.OdeRequest
import com.calcsuite.engine.calculus.ode.OdeResult
import com.calcsuite.engine.calculus.ode.OdeSolver
import com.calcsuite.engine.calculus.ode.SolveMode
import java.math.BigDecimal
import java.math.BigInteger

/**
 * The answer a tool gives.
 *
 * @param headline the answer itself, ready to show.
 * @param steps the working, when the engine produced any.
 * @param expression the engine's own rendering of the problem, when it has
 *   one. It is the engine's working, not the user's input, so it is shown
 *   apart from the problem that was asked.
 * @param approximate true when the number is a rounded or numerical answer
 *   rather than an exact one, so that it is shown as an approximation.
 * @param method how the engine found the answer, in the engine's own words.
 * @param input the exact input the engine was given, with the tool's own
 *   defaults filled in. This is what was worked out, and it is what the
 *   screen shows as the problem.
 */
data class AiToolOutcome(
    val headline: String,
    val steps: List<String> = emptyList(),
    val expression: String = "",
    val approximate: Boolean = false,
    val method: String = "",
    val input: AiToolInput? = null,
    /** Resource key for a fixed English headline; the English value stays the fallback. */
    val headlineKey: String? = null,
    /** Resource key for a fixed English method label; the English value stays the fallback. */
    val methodKey: String? = null,
)

/**
 * Runs a tool from the registry.
 *
 * The arguments are checked before anything is called, and the engine that
 * does the work is the one the tool's own screen uses, so the answer is the
 * same answer the app gives when the problem is typed in by hand.
 */
object AiToolExecutor {

    /** The longest expression that is read. */
    private const val MAX_EXPRESSION_LENGTH = 400

    /** The longest text an argument may hold. */
    private const val MAX_ARGUMENT_LENGTH = 400

    /** A variable name the equation parser can use. */
    private val ODE_VARIABLE = Regex("[A-Za-z][A-Za-z0-9_]*")

    /**
     * Runs the tool with the given arguments.
     *
     * The tool has to be one the registry knows: a name that is not in the
     * registry is refused rather than looked up.
     */
    fun run(toolId: String, arguments: Map<String, String>): CalcResult<AiToolOutcome> {
        val spec = AiToolRegistry.byId(toolId)
            ?: return err(ErrorKind.InvalidInput, "There is no mathematical tool called \"$toolId\".")
        // The arguments are checked and the tool's own defaults are filled
        // in once, here, so that the engine and the screen are working with
        // exactly the same input.
        val prepared = when (val result = prepare(spec, arguments)) {
            is CalcResult.Err -> return result
            is CalcResult.Ok -> result.value
        }
        return try {
            when (val result = execute(spec, prepared)) {
                is CalcResult.Err -> result
                is CalcResult.Ok -> ok(result.value.copy(input = AiToolInput(toolId, prepared)))
            }
        } catch (e: Exception) {
            err(ErrorKind.InvalidInput, e.message ?: "The tool could not be run.")
        }
    }

    /**
     * Checks the arguments against the tool's own list and fills in the
     * defaults.
     *
     * The result is the one set of arguments the engine will be given, and
     * the one the screen will show, so that the problem that is shown and
     * the problem that is worked out cannot drift apart.
     */
    fun prepare(
        spec: AiToolSpec,
        raw: Map<String, String>,
    ): CalcResult<Map<String, String>> {
        // 25-F15: a name the tool does not have (the model giving "lower"
        // instead of "lowerBound", say) is refused by name instead of being
        // dropped silently and the run proceeding with different data.
        val known = spec.arguments.map { it.name }.toSet()
        for ((key, givenText) in raw) {
            if (key !in known && givenText.isNotBlank()) {
                return err(
                    ErrorKind.InvalidInput,
                    "The ${spec.title.lowercase()} has no $key argument.",
                )
            }
        }
        val values = mutableMapOf<String, String>()
        for (argument in spec.arguments) {
            val given = raw[argument.name]?.trim().orEmpty()
            if (given.isEmpty()) {
                if (argument.required) {
                    return err(
                        ErrorKind.InvalidInput,
                        "The ${spec.title.lowercase()} needs a ${argument.name}.",
                    )
                }
                argument.defaultText?.let { values[argument.name] = it }
                continue
            }
            if (given.length > MAX_ARGUMENT_LENGTH) {
                return err(ErrorKind.InvalidInput, "The ${argument.name} is too long.")
            }
            // 25-F15: the argument's declared kind is checked here, once, so
            // a malformed number or name is refused by name instead of
            // reaching an engine that silently substitutes a default.
            val kindError = when (argument.kind) {
                AiArgumentKind.NUMBER ->
                    if (given.toBigDecimalOrNull() == null &&
                        given.toDoubleOrNull()?.let { !it.isNaN() } != true
                    ) {
                        "The ${argument.name} must be a number."
                    } else null
                AiArgumentKind.INTEGER ->
                    if (given.toBigIntegerOrNull() == null) {
                        "The ${argument.name} must be a whole number."
                    } else null
                AiArgumentKind.VARIABLE ->
                    if (!ODE_VARIABLE.matches(given)) {
                        "The ${argument.name} must be a variable name."
                    } else null
                AiArgumentKind.EXPRESSION -> null
            }
            if (kindError != null) {
                return err(ErrorKind.InvalidInput, kindError)
            }
            values[argument.name] = given
        }
        return ok(values)
    }

    private fun execute(
        spec: AiToolSpec,
        values: Map<String, String>,
    ): CalcResult<AiToolOutcome> {
        return when (spec.id) {
            "calculus.derivative" -> derivative(values)
            "calculus.integral" -> integral(values)
            "calculus.limit" -> limit(values)
            "calculus.summation" -> summation(values)
            "calculus.taylor" -> taylor(values)
            "calculus.series" -> series(values)
            "calculus.roots" -> roots(values)
            "calculus.extrema" -> extrema(values)
            "calculus.ode" -> ode(values)
            "calculus.partial" -> partial(values)
            "algebra.linear" -> linear(values)
            "algebra.quadratic" -> quadratic(values)
            "algebra.system" -> system(values)
            "algebra.inequality" -> inequality(spec, values)
            "algebra.gcf" -> gcf(values)
            "algebra.lcm" -> lcm(values)
            "algebra.prime" -> prime(values)
            "algebra.combinatorics" -> combinatorics(values)
            "advanced.linear_algebra" -> linearAlgebra(values)
            "advanced.measure" -> measure(values)
            "advanced.complex" -> complex(values)
            "advanced.fourier" -> fourier(values)
            "advanced.pde" -> pde(values)
            else -> err(ErrorKind.InvalidInput, "The ${spec.title.lowercase()} is not ready yet.")
        }
    }

    // ------------------------------------------------------------- calculus

    private fun derivative(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "x"
        checkExpression(expression)
        val result = DifferentiationEngine.derivative(expression, variable)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = value.derivative,
                        steps = value.steps,
                        expression = value.expression,
                        method = "Symbolic differentiation",
                        methodKey = "ai_method_symbolic_differentiation",
                    ),
                )
            }
        }
    }

    private fun integral(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "x"
        checkExpression(expression)
        val lower = values["lowerBound"]
        val upper = values["upperBound"]
        // 25-F13: exactly one bound is a misreading, not an indefinite
        // integral. Both or neither; never guess which was meant.
        if ((lower == null) != (upper == null)) {
            val missing = if (lower == null) "lowerBound" else "upperBound"
            return err(
                ErrorKind.InvalidInput,
                "An integral needs both bounds or neither: the $missing is missing.",
            )
        }
        val result = if (lower != null && upper != null) {
            IntegrationEngine.definite(expression, variable, lower, upper)
        } else {
            IntegrationEngine.indefinite(expression, variable)
        }
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = value.value,
                        steps = value.steps,
                        expression = value.expression,
                        approximate = !value.exact,
                        method = value.method,
                    ),
                )
            }
        }
    }

    private fun limit(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "x"
        val point = values.getValue("point")
        checkExpression(expression)
        // 25-F14: the side is part of the problem. One-sided limits (x -> 0+)
        // differ from the two-sided value whenever the sides disagree.
        val side = values["side"]?.trim()?.lowercase() ?: "both"
        val fromRight: Boolean
        val fromLeft: Boolean
        when (side) {
            "both" -> { fromRight = true; fromLeft = true }
            "right", "from_right", "fromright" -> { fromRight = true; fromLeft = false }
            "left", "from_left", "fromleft" -> { fromRight = false; fromLeft = true }
            else -> return err(
                ErrorKind.InvalidInput,
                "The side must be both, right or left.",
            )
        }
        val result = CalculusEngine.limit(expression, variable, point, fromRight = fromRight, fromLeft = fromLeft)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = value.value,
                        steps = value.steps,
                        expression = value.expression,
                        approximate = value.method.startsWith("Numerical"),
                        method = value.method,
                    ),
                )
            }
        }
    }

    private fun summation(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "n"
        checkExpression(expression)
        val result = CalculusEngine.summation(
            expression,
            variable,
            values.getValue("from"),
            values.getValue("to"),
        )
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = value.verdict,
                        steps = value.steps,
                        expression = value.expression,
                    ),
                )
            }
        }
    }

    private fun taylor(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "x"
        checkExpression(expression)
        val result = CalculusEngine.taylor(
            expression,
            variable,
            values["centre"] ?: "0",
            values["order"] ?: "5",
        )
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = value.verdict,
                        steps = value.steps,
                        expression = value.expression,
                    ),
                )
            }
        }
    }

    private fun series(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "n"
        checkExpression(expression)
        val first = values.getValue("firstTerm").trim().toLongOrNull()
            ?: return err(ErrorKind.InvalidInput, "The first index must be a whole number.")
        val last = values.getValue("lastTerm").trim().toLongOrNull()
            ?: return err(ErrorKind.InvalidInput, "The last index must be a whole number.")
        val result = CalculusEngine.series(expression, variable, first, last)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = value.verdict,
                        steps = value.steps,
                        expression = value.expression,
                    ),
                )
            }
        }
    }

    private fun roots(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        checkExpression(expression)
        val result = EquationEngine.solveRoots(
            expression,
            values.getValue("from"),
            values.getValue("to"),
        )
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                val noRoots = value.roots.isEmpty()
                ok(
                    AiToolOutcome(
                        headline = if (noRoots) {
                            "No roots were found in that interval."
                        } else {
                            value.roots.joinToString(", ") { root -> formatNumber(root) }
                        },
                        headlineKey = if (noRoots) "ai_fallback_no_roots_in_interval" else null,
                        steps = value.steps,
                        expression = value.expression,
                        approximate = true,
                        method = "Found by sampling the interval",
                        methodKey = "ai_method_found_by_sampling",
                    ),
                )
            }
        }
    }

    private fun extrema(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        checkExpression(expression)
        val result = EquationEngine.extrema(
            expression,
            values.getValue("from"),
            values.getValue("to"),
        )
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                val noPoints = value.points.isEmpty()
                ok(
                    AiToolOutcome(
                        headline = if (noPoints) {
                            "No stationary points were found in that interval."
                        } else {
                            value.points.joinToString("\n") { (x, y, kind) ->
                                "x = ${formatNumber(x)}, y = ${formatNumber(y)} ($kind)"
                            }
                        },
                        headlineKey = if (noPoints) "ai_fallback_no_stationary_points" else null,
                        steps = value.steps,
                        expression = value.expression,
                        approximate = true,
                        method = "Found by sampling the interval",
                        methodKey = "ai_method_found_by_sampling",
                    ),
                )
            }
        }
    }

    private fun ode(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val equation = values.getValue("equation")
        if (equation.length > MAX_EXPRESSION_LENGTH) {
            return err(ErrorKind.InvalidInput, "The equation is too long.")
        }

        // The variable and the initial value are part of the problem: a
        // different starting value or a different variable gives a different
        // solution. Neither may be quietly replaced by a default when the
        // model has supplied one.
        val variable = values.getValue("variable")
        if (!ODE_VARIABLE.matches(variable)) {
            return err(ErrorKind.InvalidInput, "\"$variable\" is not a variable name.")
        }
        if (variable.equals("y", ignoreCase = true)) {
            return err(
                ErrorKind.InvalidInput,
                "The independent variable cannot be y, the dependent variable.",
            )
        }
        val initialPointText = values.getValue("initialPoint")
        val initialPoint = initialPointText.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: return err(
                ErrorKind.InvalidInput,
                "The initial point \"$initialPointText\" is not a number.",
            )
        val initialValueText = values.getValue("initialValue")
        val initialValue = initialValueText.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: return err(
                ErrorKind.InvalidInput,
                "The initial value \"$initialValueText\" is not a number.",
            )
        // 25-F4: the horizon is explicit or derived from the starting point;
        // the headline states the evaluation point instead of a bare endpoint.
        val endPointText = values["endPoint"]
        val to = if (endPointText != null) {
            endPointText.toDoubleOrNull()?.takeIf { it.isFinite() }
                ?: return err(
                    ErrorKind.InvalidInput,
                    "The end point \"$endPointText\" is not a number.",
                )
        } else {
            initialPoint + 5.0
        }
        if (to <= initialPoint) {
            return err(ErrorKind.InvalidInput, "The end point must be after the initial point.")
        }
        val condition = OdeCondition(
            order = 0,
            at = initialPoint,
            value = initialValue,
            display = "y(${formatNumber(initialPoint)}) = ${formatNumber(initialValue)}",
        )
        val request = OdeRequest(
            equation = equation,
            mode = SolveMode.NUMERICAL,
            conditions = listOf(condition),
            variable = variable.lowercase(),
            numerical = NumericalSettings(
                from = initialPoint,
                to = to,
                step = 0.1,
                method = NumericalMethod.RK4,
            ),
        )
        val result = OdeSolver.solve(request)
        return when (result) {
            is OdeResult.Invalid -> err(ErrorKind.InvalidInput, result.message)
            is OdeResult.Unsupported -> err(
                ErrorKind.Unavailable,
                result.failure.message ?: "That equation cannot be solved here.",
            )
            is OdeResult.Solved -> {
                val value = result.solution
                val last = value.numerical?.points?.lastOrNull()
                val particular = value.particularSolution
                val general = value.generalSolution
                val headline = if (last != null) {
                    "y(${formatNumber(last.x)}) = ${formatNumber(last.y)} " +
                        "(starting from y(${formatNumber(initialPoint)}) = ${formatNumber(initialValue)})"
                } else {
                    particular ?: general ?: "The equation was solved."
                }
                ok(
                    AiToolOutcome(
                        headline = headline,
                        headlineKey = if (last == null && particular == null && general == null) {
                            "ai_fallback_equation_solved"
                        } else {
                            null
                        },
                        steps = value.steps,
                        expression = value.equation,
                        approximate = true,
                        method = "Solved numerically",
                        methodKey = "ai_method_solved_numerically",
                    ),
                )
            }
        }
    }

    private fun partial(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "x"
        checkExpression(expression)
        // The multivariable parser reads the variables from the text, so the
        // second variable has to be known before the expression is parsed.
        val second = values["secondVariable"]
        val variables = if (second != null) listOf(variable, second) else listOf(variable)
        val parsed: CalcResult<Node> = MultivariableEngine.parse(expression, variables)
        return when (parsed) {
            is CalcResult.Err -> parsed
            is CalcResult.Ok -> {
                val node = parsed.value
                val orderText = values.getValue("order")
                val order = orderText.toIntOrNull()
                    ?: return err(ErrorKind.InvalidInput, "The order must be a whole number.")
                val extras = MultiExtras(
                    order = order,
                    secondVariable = second,
                )
                val result = MultivariableOperations.run(
                    MultiOperation.PARTIAL,
                    node,
                    variables,
                    DoubleArray(variables.size),
                    extras,
                )
                when (result) {
                    is CalcResult.Err -> result
                    is CalcResult.Ok -> {
                        val value = result.value
                        ok(
                            AiToolOutcome(
                                headline = value.values.joinToString("\n"),
                                steps = value.explanation.steps,
                                expression = MultivariableEngine.render(node),
                            ),
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------- algebra

    private fun linear(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val equation = values.getValue("equation")
        val variable = values["variable"] ?: "x"
        val result = com.calcsuite.engine.algebra.EquationEngine.solveLinearEquation(equation, variable)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        // 25-F17: the headline names the variable that was
                        // actually solved for. 25-F16: the exact BigDecimal
                        // root is formatted directly, not through Double.
                        headline = value.root?.let { root -> "$variable = ${formatExact(root)}" }
                            ?: value.verification,
                        steps = value.steps,
                        expression = value.standardForm,
                    ),
                )
            }
        }
    }

    private fun quadratic(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val equation = values.getValue("equation")
        val variable = values["variable"] ?: "x"
        val result = com.calcsuite.engine.algebra.EquationEngine.solveQuadraticEquation(equation, variable)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                val noRoots = value.realRoots.isEmpty() && value.complexRoots.isEmpty()
                ok(
                    AiToolOutcome(
                        headline = buildString {
                            value.realRoots.forEach { root ->
                                append("$variable = ${formatExact(root)}\n")
                            }
                            value.complexRoots.forEach { root ->
                                append("$variable = ${root.text}\n")
                            }
                            if (noRoots) {
                                append("There are no roots.")
                            }
                        }.trim(),
                        headlineKey = if (noRoots) "ai_fallback_no_roots" else null,
                        steps = value.steps,
                        expression = value.standardForm,
                    ),
                )
            }
        }
    }

    private fun system(values: Map<String, String>): CalcResult<AiToolOutcome> {
        // The engine takes the six coefficients of the two equations, which
        // is what the app's own equations screen takes as well.
        val numbers = mutableMapOf<String, BigDecimal>()
        for (name in listOf("a1", "b1", "c1", "a2", "b2", "c2")) {
            val text = values.getValue(name)
            val value = text.trim().toBigDecimalOrNull()
                ?: return err(ErrorKind.InvalidInput, "The $name must be a number.")
            numbers[name] = value
        }
        val a1 = numbers.getValue("a1")
        val b1 = numbers.getValue("b1")
        val c1 = numbers.getValue("c1")
        val a2 = numbers.getValue("a2")
        val b2 = numbers.getValue("b2")
        val c2 = numbers.getValue("c2")
        val result = com.calcsuite.engine.algebra.EquationEngine.solveSystem2(a1, b1, c1, a2, b2, c2)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                val x = value.x
                val y = value.y
                // The answer is put back into the two equations, so that a
                // wrong set of coefficients is caught here rather than shown
                // as a result.
                if (x != null && y != null) {
                    // 25-F2: correct solutions can be repeating decimals held at
                    // 34-digit precision (3x = 1), so exact compareTo rejects them.
                    // Verify with a tolerance scaled to the magnitudes involved.
                    fun residualOk(lhs: BigDecimal, rhs: BigDecimal, scale: BigDecimal): Boolean {
                        val tol = scale.multiply(BigDecimal("1E-9"))
                        return lhs.subtract(rhs).abs().compareTo(tol) <= 0
                    }
                    val first = a1.multiply(x).add(b1.multiply(y))
                    val second = a2.multiply(x).add(b2.multiply(y))
                    val scale1 = a1.multiply(x).abs().add(b1.multiply(y).abs()).add(c1.abs()).add(BigDecimal.ONE)
                    val scale2 = a2.multiply(x).abs().add(b2.multiply(y).abs()).add(c2.abs()).add(BigDecimal.ONE)
                    if (!residualOk(first, c1, scale1) || !residualOk(second, c2, scale2)) {
                        return err(
                            ErrorKind.InvalidInput,
                            "The answer does not satisfy the two equations. " +
                                "Check the coefficients.",
                        )
                    }
                }
                ok(
                    AiToolOutcome(
                        headline = buildString {
                            x?.let { append("x = ${formatExact(it)}\n") }
                            y?.let { append("y = ${formatExact(it)}\n") }
                            if (x == null && y == null) append(value.message)
                        }.trim(),
                        steps = value.steps,
                        expression = value.message,
                        method = "Solved by Cramer's rule",
                        methodKey = "ai_method_cramers_rule",
                    ),
                )
            }
        }
    }

    private fun inequality(spec: AiToolSpec, values: Map<String, String>): CalcResult<AiToolOutcome> {
        val text = values.getValue("inequality")
        var result = InequalitySolver.solve(text, InequalityMode.SINGLE)
        // A bounded answer ("0 <= x <= 3") is a chain, which SINGLE refuses;
        // the AI tool has no mode to offer, so fall back to COMPOUND before failing.
        if (result is InequalityResult.Failed) {
            val compound = InequalitySolver.solve(text, InequalityMode.COMPOUND)
            if (compound is InequalityResult.Solved) result = compound
        }
        // 25-F26 (Low): the model may name a variable the text does not use.
        // prepare() fills the registry default ("x") when the model gave
        // none, so only a non-default requested variable is asserted
        // against the variable the solver actually solved in; an omitted
        // variable keeps the (correct) solved-in answer for e.g. "2t + 3 < 11".
        if (result is InequalityResult.Solved) {
            val requested = values["variable"]?.trim().orEmpty()
            val defaultVariable = spec.arguments.firstOrNull { it.name == "variable" }?.defaultText
            if (requested.isNotBlank() && requested != defaultVariable && requested != result.variable) {
                return err(
                    ErrorKind.InvalidInput,
                    "The variable given was \"$requested\", but the inequality is in ${result.variable}.",
                )
            }
        }
        return when (result) {
            is InequalityResult.Failed -> err(ErrorKind.InvalidInput, result.message)
            is InequalityResult.Solved -> {
                val value = result
                ok(
                    AiToolOutcome(
                        headline = describeSolution(value.solution),
                        headlineKey = if (value.solution.intervals.isEmpty()) {
                            "ai_fallback_no_solution"
                        } else {
                            null
                        },
                        steps = value.steps,
                        expression = text,
                    ),
                )
            }
            is InequalityResult.Plane -> err(
                ErrorKind.InvalidInput,
                "That is a system of inequalities; use the plane picture for it.",
            )
        }
    }

    private fun gcf(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val pair = parseIntegers(values.getValue("first"), values.getValue("second"))
        if (pair is CalcResult.Err) return pair
        val (first, second) = (pair as CalcResult.Ok).value
        val result = GcfLcmEngine.gcf(first, second)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> ok(
                AiToolOutcome(
                    headline = result.value.toString(),
                    expression = "$first and $second",
                ),
            )
        }
    }

    private fun lcm(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val pair = parseIntegers(values.getValue("first"), values.getValue("second"))
        if (pair is CalcResult.Err) return pair
        val (first, second) = (pair as CalcResult.Ok).value
        val result = GcfLcmEngine.lcm(first, second)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> ok(
                AiToolOutcome(
                    headline = result.value.toString(),
                    expression = "$first and $second",
                ),
            )
        }
    }

    private fun prime(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val number = values.getValue("number").trim().toBigIntegerOrNull()
            ?: return err(ErrorKind.InvalidInput, "The number must be a whole number.")
        val result = PrimeEngine.factorize(number)
        return when (result) {
            is CalcResult.Err -> result
            is CalcResult.Ok -> {
                val value = result.value
                ok(
                    AiToolOutcome(
                        headline = if (value.size == 1 && value[0] == number) {
                            "$number is prime."
                        } else {
                            value.joinToString(" × ") { factor -> factor.toString() }
                        },
                        expression = number.toString(),
                    ),
                )
            }
        }
    }

    private fun combinatorics(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val n = values.getValue("n").trim().toBigIntegerOrNull()
            ?: return err(ErrorKind.InvalidInput, "n must be a whole number.")
        val r = values.getValue("r").trim().toBigIntegerOrNull()
            ?: return err(ErrorKind.InvalidInput, "r must be a whole number.")
        val combinations = CombinatoricsEngine.nCr(n, r)
        if (combinations is CalcResult.Err) return combinations
        val permutations = CombinatoricsEngine.nPr(n, r)
        if (permutations is CalcResult.Err) return permutations
        return ok(
            AiToolOutcome(
                headline = buildString {
                    append("${(combinations as CalcResult.Ok).value} ways to choose\n")
                    append("${(permutations as CalcResult.Ok).value} ways to order them")
                },
                expression = "$n and $r",
            ),
        )
    }

    // ------------------------------------------------------------- advanced

    private fun linearAlgebra(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val operation = values.getValue("operation").lowercase().replace(' ', '_')
        // 25-F3: gram_schmidt takes any number of vectors and least_squares takes
        // points, so firstVector is only required for the two-vector operations.
        val firstText = values["firstVector"]
        val u: DoubleArray = if (firstText != null) {
            val parsedFirst = parseVector(firstText)
            if (parsedFirst is CalcResult.Err) return parsedFirst
            (parsedFirst as CalcResult.Ok).value
        } else {
            DoubleArray(0)
        }
        val second = values["secondVector"]?.let { parseVector(it) }
        if (second != null && second is CalcResult.Err) return second
        val v = (second as? CalcResult.Ok)?.value
        if (operation !in listOf("gram_schmidt", "least_squares") && firstText == null) {
            return err(ErrorKind.InvalidInput, "The $operation needs a first vector.")
        }

        return when (operation) {
            "norm" -> ok(AiToolOutcome(formatNumber(LinearAlgebra.norm(u))))
            "distance" -> {
                val other = v ?: return err(ErrorKind.InvalidInput, "The distance needs a second vector.")
                ok(AiToolOutcome(formatNumber(LinearAlgebra.distance(u, other))))
            }
            "angle" -> {
                val other = v ?: return err(ErrorKind.InvalidInput, "The angle needs a second vector.")
                val angle = LinearAlgebra.angle(u, other)
                    ?: return err(ErrorKind.InvalidInput, "Those vectors have no angle between them.")
                ok(
                    AiToolOutcome(
                        // 25-F1: LinearAlgebra.angle is in radians; the headline
                        // calls it degrees, so convert (functional screen does the same).
                        "${formatNumber(Math.toDegrees(angle))}\u00B0",
                        approximate = true,
                        method = "The angle between the two vectors",
                        methodKey = "ai_method_angle_between_vectors",
                    ),
                )
            }
            "inner_product" -> {
                val other = v ?: return err(ErrorKind.InvalidInput, "The inner product needs a second vector.")
                ok(AiToolOutcome(formatNumber(LinearAlgebra.innerProduct(u, other))))
            }
            "projection" -> {
                val other = v ?: return err(ErrorKind.InvalidInput, "The projection needs a second vector.")
                val projected = LinearAlgebra.projectOnto(u, other)
                    ?: return err(ErrorKind.InvalidInput, "That vector cannot be projected on.")
                ok(AiToolOutcome(projected.joinToString(", ") { formatNumber(it) }))
            }
            "gram_schmidt" -> {
                // 25-F3: any number of vectors via the vectors argument
                // (semicolon-separated); fall back to first/secondVector.
                val vectorsText = values["vectors"]
                val basis: List<DoubleArray> = if (vectorsText != null) {
                    val parsed = parseVectorList(vectorsText)
                    if (parsed is CalcResult.Err) return parsed
                    (parsed as CalcResult.Ok).value
                } else {
                    v?.let { listOf(u, it) } ?: listOf(u)
                }
                if (basis.isEmpty()) {
                    return err(ErrorKind.InvalidInput, "Gram-Schmidt needs at least one vector.")
                }
                val orthonormal = LinearAlgebra.gramSchmidt(basis)
                ok(
                    AiToolOutcome(
                        orthonormal.joinToString("\n") { vector ->
                            vector.joinToString(", ") { formatNumber(it) }
                        },
                    ),
                )
            }
            "least_squares" -> {
                // 25-F3: points come from the points argument (x,y pairs separated
                // by semicolons). Two vectors are NOT points: refuse that shape
                // instead of silently fitting a line through one point.
                val pointsText = values["points"]
                val points: List<Double> = if (pointsText != null) {
                    val parsed = parsePoints(pointsText)
                    if (parsed is CalcResult.Err) return parsed
                    (parsed as CalcResult.Ok).value
                } else if (v != null) {
                    return err(
                        ErrorKind.InvalidInput,
                        "For least_squares give the points in the points argument as " +
                            "x,y pairs separated by semicolons, for example 0,1; 1,3; 2,5.",
                    )
                } else {
                    u.toList()
                }
                if (points.size < 2 || points.size % 2 != 0) {
                    return err(
                        ErrorKind.InvalidInput,
                        "The least-squares fit needs the points as x,y pairs.",
                    )
                }
                val count = points.size / 2
                val matrix = Matrix(count, 2)
                val rhs = DoubleArray(count)
                for (i in 0 until count) {
                    matrix[i, 0] = points[i * 2]
                    matrix[i, 1] = 1.0
                    rhs[i] = points[i * 2 + 1]
                }
                val fit = LinearAlgebra.leastSquares(matrix, rhs)
                    ?: return err(ErrorKind.InvalidInput, "The fit could not be made.")
                // The coefficients are the slope and the intercept, in that
                // order, because the second column of the matrix is the ones.
                ok(
                    AiToolOutcome(
                        "y = ${formatNumber(fit.coefficients[0])}x + " +
                            formatNumber(fit.coefficients[1]),
                    ),
                )
            }
            else -> err(
                ErrorKind.InvalidInput,
                "The vector operation must be norm, distance, angle, inner_product, " +
                    "projection, gram_schmidt or least_squares.",
            )
        }
    }

    private fun measure(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val first = values.getValue("firstSet")
        val second = values["secondSet"]
        val parsedFirst = parseSet(first)
        if (parsedFirst is CalcResult.Err) return parsedFirst
        val set = (parsedFirst as CalcResult.Ok).value
        if (second == null) {
            return ok(
                AiToolOutcome(
                    formatNumber(MeasureEngine.measure(set)),
                    expression = first,
                ),
            )
        }
        val parsedSecond = parseSet(second)
        if (parsedSecond is CalcResult.Err) return parsedSecond
        val other = (parsedSecond as CalcResult.Ok).value
        val union = MeasureEngine.union(set, other)
        val overlap = MeasureEngine.intersect(set, other)
        return ok(
            AiToolOutcome(
                buildString {
                    append("The union measures ${formatNumber(union.unionMeasure)}\n")
                    append("The overlap measures ${formatNumber(MeasureEngine.measure(overlap))}")
                },
                expression = "$first and $second",
            ),
        )
    }

    private fun complex(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val point = values.getValue("point")
        checkExpression(expression)
        val parsed = CalculusParser.parse(expression)
        if (parsed is CalcResult.Err) return parsed
        val node = (parsed as CalcResult.Ok).value
        val parts = point.split(",").map { it.trim() }
        if (parts.size != 2) {
            return err(
                ErrorKind.InvalidInput,
                "The point is its real and imaginary parts, separated by a comma.",
            )
        }
        val real = parts[0].toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "The real part must be a number.")
        val imaginary = parts[1].toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "The imaginary part must be a number.")
        // 25-F18: the registry promises a Cauchy-Riemann check, so the
        // operation is honoured here instead of always evaluating; and the
        // expression must be a function of z, the only variable the complex
        // evaluator binds, rather than failing with a generic message.
        val operation = (values["operation"] ?: "evaluate")
            .trim().lowercase().replace("-", "_")
        if (operation !in listOf("evaluate", "cauchy_riemann")) {
            return err(
                ErrorKind.InvalidInput,
                "The operation must be evaluate or cauchy_riemann.",
            )
        }
        val variables = mutableSetOf<String>()
        collectVariables(node, variables)
        val foreign = variables - "z"
        if (foreign.isNotEmpty()) {
            return err(
                ErrorKind.InvalidInput,
                "The function must be written with z as the variable, not " +
                    "${foreign.joinToString(", ")}.",
            )
        }
        val at = ComplexNum(real, imaginary)
        if (operation == "cauchy_riemann") {
            val check = ComplexAnalysis.cauchyRiemann(node, "z", at)
                ?: return err(
                    ErrorKind.InvalidInput,
                    "The Cauchy-Riemann conditions could not be checked there.",
                )
            val verdict = if (check.holds) {
                "The Cauchy-Riemann equations hold"
            } else {
                "The Cauchy-Riemann equations do not hold"
            }
            return ok(
                AiToolOutcome(
                    headline = "$verdict at ${describeComplex(at)}.",
                    steps = listOf(
                        "u_x = ${formatNumber(check.ux)}, u_y = ${formatNumber(check.uy)}",
                        "v_x = ${formatNumber(check.vx)}, v_y = ${formatNumber(check.vy)}",
                        "u_x - v_y = ${formatNumber(check.ux - check.vy)}, " +
                            "u_y + v_x = ${formatNumber(check.uy + check.vx)}",
                    ),
                    expression = ComplexAnalysis.render(node),
                    approximate = true,
                ),
            )
        }
        val value = ComplexAnalysis.evaluate(node, "z", at)
            ?: return err(ErrorKind.InvalidInput, "The function could not be evaluated there.")
        return ok(
            AiToolOutcome(
                headline = describeComplex(value),
                expression = ComplexAnalysis.render(node),
            ),
        )
    }

    /** The variables occurring in [n], lower-cased (as the engines collect them). */
    private fun collectVariables(n: Node, into: MutableSet<String>) {
        when (n) {
            is Node.Var -> into.add(n.name.lowercase())
            is Node.Neg -> collectVariables(n.a, into)
            is Node.Add -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Sub -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Mul -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Div -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Pow -> { collectVariables(n.a, into); collectVariables(n.b, into) }
            is Node.Fun -> n.args.forEach { collectVariables(it, into) }
            is Node.Num, is Node.Const -> Unit
        }
    }

    private fun fourier(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val expression = values.getValue("expression")
        val variable = values["variable"] ?: "x"
        checkExpression(expression)
        val parsed = CalculusParser.parse(expression)
        if (parsed is CalcResult.Err) return parsed
        val node = (parsed as CalcResult.Ok).value
        // 25-F15: a present-but-malformed bound is refused, not replaced
        // by an invented interval (prepare also checks the NUMBER kind).
        val from = values.getValue("from").toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "The from must be a number.")
        val to = values.getValue("to").toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "The to must be a number.")
        // The engine takes the period of the function, which is the length of
        // the interval it is wanted over.
        val period = to - from
        if (period <= 0.0) {
            return err(ErrorKind.InvalidInput, "The interval must be longer than nothing.")
        }
        val series = FourierEngine.series(node, variable, period, harmonics = 8, from = from)
            ?: return err(ErrorKind.InvalidInput, "The series could not be built.")
        return ok(
            AiToolOutcome(
                series.render(variable),
                expression = NodePrinter.print(node),
                approximate = true,
                method = "The Fourier coefficients are worked out numerically",
                methodKey = "ai_method_fourier_numerical",
            ),
        )
    }

    private fun pde(values: Map<String, String>): CalcResult<AiToolOutcome> {
        val kind = values.getValue("equation").lowercase()
        val kindValue = when {
            kind.startsWith("heat") -> PdeKind.HEAT
            kind.startsWith("wave") -> PdeKind.WAVE
            kind.startsWith("laplace") -> PdeKind.LAPLACE
            kind.startsWith("poisson") -> PdeKind.POISSON
            else -> return err(
                ErrorKind.InvalidInput,
                "The equation must be heat, wave, laplace or poisson.",
            )
        }
        val length = values.getValue("length").toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "The length must be a number.")
        // 25-F5: numerical parameters are explicit arguments (with the
        // registry defaults stated to the model), never silent constants.
        val alpha = values["alpha"]?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.1
        val timeEnd = values["timeEnd"]?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.5
        val speed = values["speed"]?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 1.0
        val initialText = values["initial"]?.trim()?.takeIf { it.isNotEmpty() }
        return when (kindValue) {
            PdeKind.HEAT, PdeKind.WAVE -> {
                // 25-F5: never invent the initial condition.
                val initialExpr = initialText ?: return err(
                    ErrorKind.InvalidInput,
                    "The ${kindValue.name.lowercase()} equation needs an initial value in the initial argument.",
                )
                val initial = CalculusParser.parse(initialExpr)
                if (initial is CalcResult.Err) return initial
                val answer = PdeEngine.solve1DResult(
                    kind = kindValue,
                    initial = (initial as CalcResult.Ok).value,
                    variable = "x",
                    length = length,
                    spaceSteps = 40,
                    timeSteps = 200,
                    timeEnd = timeEnd,
                    left = 0.0,
                    right = 0.0,
                    alpha = alpha,
                    speed = speed,
                )
                if (answer is CalcResult.Err) return answer
                val solution = (answer as CalcResult.Ok).value
                val headlineStep = solution.steps.lastOrNull()
                ok(
                    AiToolOutcome(
                        headline = (headlineStep ?: "The field was computed.") +
                            " (alpha = ${formatNumber(alpha)}, t = ${formatNumber(timeEnd)})",
                        headlineKey = if (headlineStep == null) "ai_fallback_field_computed" else null,
                        steps = solution.steps,
                        expression = initialExpr,
                        approximate = true,
                        method = "The field is worked out numerically",
                        methodKey = "ai_method_field_numerical",
                    ),
                )
            }
            PdeKind.LAPLACE, PdeKind.POISSON -> {
                // 25-F5: never invent the boundary value or the Poisson source.
                val boundaryText = values["boundary"]?.trim()?.takeIf { it.isNotEmpty() } ?: return err(
                    ErrorKind.InvalidInput,
                    "The ${kindValue.name.lowercase()} equation needs a boundary value in the boundary argument.",
                )
                val boundary = CalculusParser.parse(boundaryText)
                if (boundary is CalcResult.Err) return boundary
                val sourceText = if (kindValue == PdeKind.POISSON) {
                    values["source"]?.trim()?.takeIf { it.isNotEmpty() } ?: return err(
                        ErrorKind.InvalidInput,
                        "Poisson's equation needs the source term in the source argument.",
                    )
                } else {
                    null
                }
                val source = if (sourceText != null) {
                    val parsed = CalculusParser.parse(sourceText)
                    if (parsed is CalcResult.Err) return parsed
                    (parsed as CalcResult.Ok).value
                } else {
                    null
                }
                val answer = PdeEngine.solve2DResult(
                    kind = kindValue,
                    boundary = (boundary as CalcResult.Ok).value,
                    source = source,
                    xVar = "x",
                    yVar = "y",
                    size = length,
                    gridPoints = 30,
                    iterations = 500,
                )
                if (answer is CalcResult.Err) return answer
                val solution = (answer as CalcResult.Ok).value
                val headlineStep = solution.steps.lastOrNull()
                ok(
                    AiToolOutcome(
                        headline = headlineStep ?: "The field was computed.",
                        headlineKey = if (headlineStep == null) "ai_fallback_field_computed" else null,
                        steps = solution.steps,
                        expression = if (sourceText != null) "u_xx + u_yy = $sourceText" else "u_xx + u_yy = f(x, y)",
                        approximate = true,
                        method = "The field is worked out numerically",
                        methodKey = "ai_method_field_numerical",
                    ),
                )
            }
        }
    }

    /**
     * A complex number, written the way the app writes one.
     */
    private fun describeComplex(value: ComplexNum): String {
        if (value.isReal) {
            return formatNumber(value.re)
        }
        val sign = if (value.im < 0) "\u2212" else "+"
        return "${formatNumber(value.re)} $sign ${formatNumber(kotlin.math.abs(value.im))}i"
    }

    /**
     * Reads a set written as its bounds separated by a comma.
     *
     * The engine works with the intervals themselves, so the text is turned
     * into one here.
     */
    private fun parseSet(text: String): CalcResult<RealSet> {
        val parts = text.split(',').map { it.trim() }
        if (parts.size != 2) {
            return err(
                ErrorKind.InvalidInput,
                "A set is written as its two bounds separated by a comma.",
            )
        }
        val from = parts[0].toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "\"${parts[0]}\" is not a number.")
        val to = parts[1].toDoubleOrNull()
            ?: return err(ErrorKind.InvalidInput, "\"${parts[1]}\" is not a number.")
        if (to < from) {
            return err(ErrorKind.InvalidInput, "The upper bound must not be below the lower one.")
        }
        return ok(RealSet(listOf(Interval(from, to))))
    }

    /**
     * The solution of an inequality, read for the user.
     *
     * Each interval is shown with its ends, so that an open end is visible
     * as an open end.
     */
    private fun describeSolution(solution: SolutionSet): String {
        if (solution.intervals.isEmpty()) {
            return "There is no solution."
        }
        return solution.intervals.joinToString("\n") { interval ->
            val low = interval.lo?.display() ?: "\u2212\u221E"
            val high = interval.hi?.display() ?: "+\u221E"
            // 25-F25 (Low): an unbounded end is open like an unclosed one;
            // the former checks treated null as closed, rendering
            // x < 3 as [-∞, 3).
            val left = if (interval.lo?.closed == true) "[" else "("
            val right = if (interval.hi?.closed == true) "]" else ")"
            "$left$low, $high$right"
        }
    }

    // ------------------------------------------------------------- helpers

    /** Reads a vector written as its numbers separated by commas. */
    private fun parseVector(text: String): CalcResult<DoubleArray> {
        val parts = text.split(',').map { it.trim() }
        if (parts.size < 2) {
            return err(ErrorKind.InvalidInput, "A vector needs at least two numbers.")
        }
        val numbers = DoubleArray(parts.size)
        for (i in parts.indices) {
            numbers[i] = parts[i].toDoubleOrNull()
                ?: return err(ErrorKind.InvalidInput, "\"${parts[i]}\" is not a number.")
        }
        return ok(numbers)
    }

    /** Reads several vectors separated by semicolons, each comma-separated. */
    private fun parseVectorList(text: String): CalcResult<List<DoubleArray>> {
        val chunks = text.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        if (chunks.isEmpty()) {
            return err(ErrorKind.InvalidInput, "No vectors were given.")
        }
        val out = mutableListOf<DoubleArray>()
        for (chunk in chunks) {
            val parsed = parseVector(chunk)
            if (parsed is CalcResult.Err) return parsed
            out.add((parsed as CalcResult.Ok).value)
        }
        return ok(out)
    }

    /** Reads least-squares points: x,y pairs separated by semicolons, flattened. */
    private fun parsePoints(text: String): CalcResult<List<Double>> {
        val vectors = parseVectorList(text)
        if (vectors is CalcResult.Err) return vectors
        val points = mutableListOf<Double>()
        for (vector in (vectors as CalcResult.Ok).value) {
            if (vector.size != 2) {
                return err(ErrorKind.InvalidInput, "Each point needs exactly two numbers (x and y).")
            }
            points.add(vector[0])
            points.add(vector[1])
        }
        return ok(points)
    }

    /** Reads two whole numbers. */
    private fun parseIntegers(
        first: String,
        second: String,
    ): CalcResult<Pair<BigInteger, BigInteger>> {
        val a = first.trim().toBigIntegerOrNull()
            ?: return err(ErrorKind.InvalidInput, "The first number must be a whole number.")
        val b = second.trim().toBigIntegerOrNull()
            ?: return err(ErrorKind.InvalidInput, "The second number must be a whole number.")
        return ok(a to b)
    }

    /**
     * An exact decimal result in the app's display convention (at most ten
     * decimal places, trailing zeros removed), formatted from the BigDecimal
     * itself so large integer parts keep every digit (25-F16). Going through
     * Double rounded values beyond ~15 significant digits.
     */
    private fun formatExact(value: BigDecimal): String {
        val scaled = value.setScale(10, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
        return if (scaled.signum() == 0) "0" else scaled.toPlainString()
    }

    /** Refuses an expression that is too long to be sensible. */
    private fun checkExpression(expression: String) {
        require(expression.length <= MAX_EXPRESSION_LENGTH) {
            "The expression is too long."
        }
    }
}
