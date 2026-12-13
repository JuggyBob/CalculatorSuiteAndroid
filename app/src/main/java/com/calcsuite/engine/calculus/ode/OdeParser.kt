package com.calcsuite.engine.calculus.ode

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.ok
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.TOO_DEEP_MESSAGE

/** Raised while reading a differential equation. */
class OdeParseException(message: String) : Exception(message)

/**
 * Reads a differential equation and puts it into the standard form
 *
 *     a_n·y⁽ⁿ⁾ + … + a_1·y′ + a_0·y = F(x, y, y′, …)
 *
 * The notation the tool accepts:
 *
 * - `dy/dx` and `y′` for the first derivative, `y″` and `d2y/dx2` for the
 *   second, and so on.
 * - An equation such as `y′ + y = x`, where the left-hand side is a linear
 *   combination of the derivatives of y.
 * - The right-hand side may mention x and y, and for a second-order equation
 *   y′ as well.
 *
 * The derivative notations are rewritten to short placeholder names before the
 * expression parser sees them, because the expression language has no notion
 * of a derivative.
 */
object OdeParser {

    /** The prefix used for the derivative placeholders inside the parsed tree. */
    const val DERIVATIVE_PREFIX = "yd"

    /** Above this many characters the regex rewrites and tree walks are refused. */
    const val MAX_EQUATION_LENGTH = 4_000

    /** Highest derivative order the solver can handle. */
    const val MAX_DERIVATIVE_ORDER = 10

    /** The placeholder for the n-th derivative of y. */
    fun derivativeName(order: Int): String = DERIVATIVE_PREFIX + order

    // The whitespace after the denominator is kept, so that `dy/dx = 2y` does
    // not lose the space in front of the equals sign.
    private val FRACTION_DERIVATIVE = Regex("""d\s*(\d*)\s*y\s*/\s*d\s*x(\s*)(\d*)""")
    // Both the ASCII apostrophe and the typographic prime marks are accepted.
    private val PRIME_MARKS = charArrayOf('\'', '′', '″', '‴', '⁗')
    private val PRIME_DERIVATIVE = Regex("""y((?:\s*['′″‴⁗])+)""")

    /**
     * Parses [text] into a [ParsedOde].
     *
     * When [independent] is given it is the independent variable the equation
     * is written in; the parser then reads `dy/dt` for `t` instead of guessing
     * the variable from the right-hand side. Leaving it out keeps the usual
     * `x` notation and inference.
     */
    fun parse(text: String, independent: String? = null): CalcResult<ParsedOde> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return errLocalized(ErrorKind.InvalidInput, "Enter a differential equation.", EngineErrorKeysCalculus.ODE_ENTER_EQUATION)
        }
        // Check before any regex runs: a huge equation can make repeated
        // replacement scans needlessly slow.
        if (trimmed.length > MAX_EQUATION_LENGTH) {
            return errLocalized(ErrorKind.InvalidInput, "The equation is too long", EngineErrorKeysCalculus.ODE_EQUATION_TOO_LONG)
        }
        return try {
            ok(parseChecked(trimmed, independent))
        } catch (e: OdeParseException) {
            err(ErrorKind.Syntax, e.message ?: "The equation could not be read.")
        } catch (e: StackOverflowError) {
            errLocalized(ErrorKind.Syntax, TOO_DEEP_MESSAGE, EngineErrorKeysCalculus.GUARD_NESTED_TOO_DEEP)
        }
    }

    private fun parseChecked(text: String, independent: String?): ParsedOde {
        val (leftText, rightText) = splitAtEquals(text)
        if (leftText.isBlank() || rightText.isBlank()) {
            throw OdeParseException("Write the equation with an equals sign, for example dy/dx = 2y.")
        }

        val requested = independent?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val fractionPattern = fractionDerivative(requested)
        val (leftRewritten, rightRewritten) = splitAtEquals(rewriteDerivatives(text, fractionPattern))
        val leftNode = parseExpression(leftRewritten, "the left-hand side")
        val rightNode = parseExpression(rightRewritten, "the right-hand side")

        val dependent = findDependentName(leftNode) ?: "y"
        val name = requested ?: findIndependentVariable(leftNode, rightNode, dependent)
        if (name.equals(dependent, ignoreCase = true)) {
            throw OdeParseException("The independent variable must not be the dependent variable $dependent.")
        }

        val terms = flattenSum(leftNode)
        val coefficients = mutableMapOf<Int, Node>()
        var remainder: Node? = null

        for (term in terms) {
            val derivative = derivativeTerm(term)
            if (derivative != null) {
                val (order, coefficient) = derivative
                if (containsVariable(coefficient, dependent) || containsDerivative(coefficient)) {
                    throw OdeParseException("The coefficient of a derivative must not depend on y.")
                }
                val existing = coefficients[order]
                coefficients[order] = if (existing == null) coefficient else addTerms(existing, coefficient)
                continue
            }
            // A term of the form c·y is the coefficient of y itself.
            val linearInY = linearTermInY(term, dependent)
            if (linearInY != null) {
                val existing = coefficients[0]
                coefficients[0] = if (existing == null) linearInY else addTerms(existing, linearInY)
                continue
            }
            // Anything else belongs on the right-hand side.
            remainder = addTerms(remainder, term)
        }

        // 08-7: bring linear terms in y and its derivatives from the
        // right-hand side into the coefficients, so the stored form is the
        // standard one: y' = x + y is read as y' - y = x and y'' = -y as
        // y'' + y = 0. Before this, rhsMentionsY gates rejected both
        // canonical forms as not linear / not constant-coefficient.
        //
        // The one preservation case: a first-order right-hand side that
        // already separates (no factor mentions both variables, e.g.
        // y' = 2y or y' = x*y) is left untouched, so the separable route
        // and its read-out keep working exactly as before. For order >= 2
        // there is no separable route, so linear terms always move.
        val lhsOrder = coefficients.keys.filter { it >= 1 }.maxOrNull()
        var rhsBase = rightNode
        if (lhsOrder != null) {
            val rhsFactors = flattenProduct(rightNode)
            val rhsSeparableShaped = !isZero(rightNode) && rhsFactors.none { factor ->
                containsVariable(factor, dependent) && containsVariable(factor, name)
            }
            if (lhsOrder >= 2 || !rhsSeparableShaped) {
                val remaining = mutableListOf<Node>()
                var movedAny = false
                for (term in flattenSum(rightNode)) {
                    val movable = movableRhsTerm(term, dependent)
                    if (movable == null) {
                        remaining.add(term)
                    } else {
                        movedAny = true
                        val (movableOrder, movableCoefficient) = movable
                        val contribution = negatedTerm(movableCoefficient)
                        val existing = coefficients[movableOrder]
                        val existingValue = existing?.let { numericValue(it) }
                        val contributionValue = numericValue(contribution)
                        coefficients[movableOrder] = when {
                            existing == null -> contribution
                            existingValue != null && contributionValue != null ->
                                Node.Num(existingValue + contributionValue)
                            else -> addTerms(existing, contribution)
                        }
                    }
                }
                if (movedAny) rhsBase = combineTerms(remaining)
            }
        }

        if (coefficients.isEmpty()) {
            throw OdeParseException("The left-hand side has to contain y or one of its derivatives.")
        }
        val order = coefficients.keys.filter { it >= 1 }.maxOrNull()
            ?: throw OdeParseException("The left-hand side has to contain a derivative of y.")
        if (order > MAX_DERIVATIVE_ORDER) {
            throw OdeParseException("The derivative order must not exceed $MAX_DERIVATIVE_ORDER")
        }

        // Move the extra terms across.
        val rhs = if (remainder == null) rhsBase else subtractTerms(rhsBase, remainder)

        val leading = coefficients[order]!!
        val ordered = (0..order).map { coefficients[it] }

        // y⁽ⁿ⁾ = (F − Σ aₖ·y⁽ᵏ⁾) / aₙ
        var solvedFor = rhs
        for (k in 0 until order) {
            val coefficient = ordered[k] ?: continue
            // The zeroth derivative is y itself.
            val term = if (k == 0) {
                Node.Mul(coefficient, Node.Var(dependent))
            } else {
                Node.Mul(coefficient, Node.Var(derivativeName(k)))
            }
            solvedFor = subtractTerms(solvedFor, term)
        }
        val normalised = if (isConstantOne(leading)) solvedFor else Node.Div(solvedFor, leading)

        return ParsedOde(
            original = text,
            independent = name,
            dependent = dependent,
            order = order,
            coefficients = ordered,
            rhs = rhs,
            normalisedRhs = normalised,
            display = renderEquation(text, fractionPattern),
        )
    }

    // ------------------------------------------------------------- rewriting

    /**
     * Rewrites the derivative notations into placeholder names.
     *
     * `dy/dx` becomes `yd1`, `y″` becomes `yd2`, and so on. The expression
     * parser then sees ordinary identifiers.
     */
    fun rewriteDerivatives(text: String): String = rewriteDerivatives(text, FRACTION_DERIVATIVE)

    /**
     * The fraction-derivative pattern for one independent variable. The normal
     * `x` pattern is reused; a named variable is escaped before it goes into
     * the regex so names such as `t` or `time` are read literally.
     */
    private fun fractionDerivative(independent: String?): Regex =
        if (independent == null || independent.equals("x", ignoreCase = true)) {
            FRACTION_DERIVATIVE
        } else {
            Regex("""d\s*(\d*)\s*y\s*/\s*d\s*${Regex.escape(independent)}(\s*)(\d*)""", RegexOption.IGNORE_CASE)
        }

    private fun rewriteDerivatives(text: String, fractionPattern: Regex): String {
        if (text.length > MAX_EQUATION_LENGTH) {
            throw OdeParseException("The equation is too long")
        }
        var out = fractionPattern.replace(text) { match ->
            val first = checkedDerivativeOrder(match.groupValues[1])
            val second = checkedDerivativeOrder(match.groupValues[3])
            val order = maxOf(first, second, 1)
            // The whitespace after the denominator is kept, so the space in
            // front of the equals sign survives.
            derivativeName(order) + match.groupValues[2]
        }
        out = PRIME_DERIVATIVE.replace(out) { match ->
            val order = match.value.count { it in PRIME_MARKS }
            if (order > MAX_DERIVATIVE_ORDER) {
                throw OdeParseException("The derivative order must not exceed $MAX_DERIVATIVE_ORDER")
            }
            derivativeName(order)
        }
        return out
    }

    /**
     * Reads a derivative order written in digits. An empty group means the
     * plain first derivative. A number too large for an Int used to wrap to
     * zero through `toIntOrNull() ?: 0` and was then coerced to first order;
     * it is now reported as an error instead.
     */
    private fun checkedDerivativeOrder(digits: String): Int {
        if (digits.isEmpty()) return 0
        val value = digits.toIntOrNull()
            ?: throw OdeParseException("The derivative order must not exceed $MAX_DERIVATIVE_ORDER")
        if (value > MAX_DERIVATIVE_ORDER) {
            throw OdeParseException("The derivative order must not exceed $MAX_DERIVATIVE_ORDER")
        }
        return value
    }

    /** Splits an equation at its equals sign. */
    private fun splitAtEquals(text: String): Pair<String, String> {
        val index = text.indexOf('=')
        if (index < 0) {
            throw OdeParseException("Write the equation with an equals sign, for example dy/dx = 2y.")
        }
        if (text.indexOf('=', index + 1) >= 0) {
            throw OdeParseException("The equation has more than one equals sign.")
        }
        return text.substring(0, index) to text.substring(index + 1)
    }

    private fun parseExpression(text: String, what: String): Node {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            throw OdeParseException("The $what is empty.")
        }
        return when (val parsed = CalculusParser.parse(trimmed)) {
            is CalcResult.Ok -> parsed.value
            is CalcResult.Err -> throw OdeParseException(
                "The $what could not be read: ${parsed.error.message}",
            )
        }
    }

    // ----------------------------------------------------------- tree helpers

    /** Splits an addition into its terms, keeping the sign of each. */
    fun flattenSum(node: Node): List<Node> = when (node) {
        is Node.Add -> flattenSum(node.a) + flattenSum(node.b)
        is Node.Sub -> flattenSum(node.a) + flattenSum(node.b).map { Node.Neg(it) }
        else -> listOf(node)
    }

    /** Adds two trees, folding a zero term away. */
    fun addTerms(a: Node?, b: Node): Node = when {
        a == null -> b
        isZero(a) -> b
        isZero(b) -> a
        else -> Node.Add(a, b)
    }

    /** Subtracts two trees. */
    fun subtractTerms(a: Node, b: Node): Node = when {
        isZero(b) -> a
        else -> Node.Sub(a, b)
    }

    /** True when the tree is exactly zero. */
    fun isZero(node: Node): Boolean = when (node) {
        is Node.Num -> node.value == 0.0
        is Node.Neg -> isZero(node.a)
        is Node.Add -> isZero(node.a) && isZero(node.b)
        is Node.Sub -> isZero(node.a) && isZero(node.b)
        is Node.Mul -> isZero(node.a) || isZero(node.b)
        else -> false
    }

    /** True when the tree is exactly one. */
    fun isConstantOne(node: Node): Boolean = node is Node.Num && node.value == 1.0

    /** True when the tree is a plain number. */
    fun isNumber(node: Node): Boolean = node is Node.Num

    /** The value of a plain number, or null. */
    fun numberValue(node: Node?): Double? = (node as? Node.Num)?.value

    /**
     * The value of a tree that is a constant number, or null.
     *
     * A constant can arrive as `3`, as `−3` or as `2·3`, and all three mean
     * the same thing, so the sign and the product are taken into account.
     */
    fun numericValue(node: Node?): Double? = when (node) {
        null -> null
        is Node.Num -> node.value
        is Node.Neg -> numericValue(node.a)?.let { -it }
        is Node.Mul -> {
            val a = numericValue(node.a)
            val b = numericValue(node.b)
            if (a == null || b == null) null else a * b
        }
        is Node.Div -> {
            val a = numericValue(node.a)
            val b = numericValue(node.b)
            if (a == null || b == null || b == 0.0) null else a / b
        }
        else -> null
    }

    /** The variables the tree mentions. */
    fun variables(node: Node, into: MutableSet<String> = mutableSetOf()): Set<String> {
        when (node) {
            is Node.Num -> Unit
            is Node.Var -> into.add(node.name.lowercase())
            is Node.Const -> Unit
            is Node.Neg -> variables(node.a, into)
            is Node.Add -> { variables(node.a, into); variables(node.b, into) }
            is Node.Sub -> { variables(node.a, into); variables(node.b, into) }
            is Node.Mul -> { variables(node.a, into); variables(node.b, into) }
            is Node.Div -> { variables(node.a, into); variables(node.b, into) }
            is Node.Pow -> { variables(node.a, into); variables(node.b, into) }
            is Node.Fun -> node.args.forEach { variables(it, into) }
        }
        return into
    }

    /** True when the tree mentions [name]. */
    fun containsVariable(node: Node, name: String): Boolean =
        variables(node).any { it.equals(name, ignoreCase = true) }

    /** True when the tree mentions one of the derivative placeholders. */
    fun containsDerivative(node: Node): Boolean =
        variables(node).any { it.startsWith(DERIVATIVE_PREFIX) }

    /** The multiplicative factors of a tree. */
    fun flattenProduct(node: Node): List<Node> = when (node) {
        is Node.Mul -> flattenProduct(node.a) + flattenProduct(node.b)
        else -> listOf(node)
    }

    /** The term with its sign flipped, without a double negation. */
    private fun negatedTerm(node: Node): Node = if (node is Node.Neg) node.a else Node.Neg(node)

    /**
     * Reassembles sum terms into one tree, keeping subtractions readable
     * (a negated term becomes a subtraction rather than an addition).
     */
    private fun combineTerms(terms: List<Node>): Node {
        var acc: Node? = null
        for (term in terms) {
            val current = acc
            acc = when {
                current == null -> term
                isZero(current) || isZero(term) -> if (isZero(current)) term else current
                term is Node.Neg -> Node.Sub(current, term.a)
                else -> Node.Add(current, term)
            }
        }
        return acc ?: Node.Num(0.0)
    }

    /**
     * The (order, coefficient) a right-hand side term contributes to the
     * standard form when it is linear in y or in a derivative of y, or
     * null when the term must stay on the right-hand side. A term whose
     * coefficient itself mentions y or a derivative is nonlinear and
     * stays; a malformed derivative term stays too, as it did before.
     */
    private fun movableRhsTerm(term: Node, dependent: String): Pair<Int, Node>? {
        val derivative = try {
            derivativeTerm(term)
        } catch (e: OdeParseException) {
            null
        }
        if (derivative != null) {
            val (order, coefficient) = derivative
            if (!containsVariable(coefficient, dependent) && !containsDerivative(coefficient)) {
                return order to coefficient
            }
        }
        val linear = linearTermInY(term, dependent) ?: return null
        return 0 to linear
    }

    /**
     * Splits a term into the derivative it holds and the coefficient in front
     * of it, or returns null when the term holds no derivative.
     */
    private fun derivativeTerm(term: Node): Pair<Int, Node>? {
        // A term may carry a leading negation, as in "- 3y′", so the sign is
        // taken off the front before the factors are looked at.
        val negated = term is Node.Neg
        val inner = if (negated) term.a else term
        val factors = flattenProduct(inner)
        val derivative = factors.filter { it is Node.Var && it.name.startsWith(DERIVATIVE_PREFIX) }
        if (derivative.isEmpty()) return null
        if (derivative.size > 1) {
            throw OdeParseException("A term cannot contain more than one derivative.")
        }
        val name = (derivative.first() as Node.Var).name
        val order = name.removePrefix(DERIVATIVE_PREFIX).toIntOrNull()
            ?: throw OdeParseException("\"$name\" does not name a derivative of y.")
        if (order < 1) {
            throw OdeParseException("\"$name\" does not name a derivative of y.")
        }
        if (order > MAX_DERIVATIVE_ORDER) {
            throw OdeParseException("The derivative order must not exceed $MAX_DERIVATIVE_ORDER")
        }
        val rest = factors.filter { it !== derivative.first() }
        val coefficient = when (rest.size) {
            0 -> Node.Num(1.0)
            1 -> rest.first()
            else -> {
                var acc: Node = rest.first()
                for (factor in rest.drop(1)) acc = Node.Mul(acc, factor)
                acc
            }
        }
        return order to if (negated) Node.Neg(coefficient) else coefficient
    }

    /**
     * Splits a term that is a multiple of y itself into its coefficient, or
     * returns null when the term is not of that shape.
     */
    private fun linearTermInY(term: Node, dependent: String): Node? {
        val negated = term is Node.Neg
        val inner = if (negated) term.a else term
        val factors = flattenProduct(inner)
        val ys = factors.filter { it is Node.Var && it.name.equals(dependent, ignoreCase = true) }
        if (ys.size != 1) return null
        val rest = factors.filter { it !== ys.first() }
        val coefficient = when (rest.size) {
            0 -> Node.Num(1.0)
            1 -> rest.first()
            else -> rest.drop(1).fold(rest.first()) { acc, factor -> Node.Mul(acc, factor) }
        }
        if (containsVariable(coefficient, dependent) || containsDerivative(coefficient)) return null
        return if (negated) Node.Neg(coefficient) else coefficient
    }

    /** Finds the name of the variable the derivatives are taken of. */
    private fun findDependentName(node: Node): String? = when (node) {
        is Node.Var -> if (node.name.startsWith(DERIVATIVE_PREFIX)) "y" else null
        is Node.Neg -> findDependentName(node.a)
        is Node.Add -> findDependentName(node.a) ?: findDependentName(node.b)
        is Node.Sub -> findDependentName(node.a) ?: findDependentName(node.b)
        is Node.Mul -> findDependentName(node.a) ?: findDependentName(node.b)
        is Node.Div -> findDependentName(node.a) ?: findDependentName(node.b)
        is Node.Pow -> findDependentName(node.a) ?: findDependentName(node.b)
        is Node.Fun -> node.args.firstNotNullOfOrNull { findDependentName(it) }
        else -> null
    }

    /** Finds the independent variable: the one that is not the dependent one. */
    private fun findIndependentVariable(left: Node, right: Node, dependent: String): String {
        val all = variables(left) + variables(right)
        val plain = all.filter {
            !it.startsWith(DERIVATIVE_PREFIX) && !it.equals(dependent, ignoreCase = true)
        }
        return plain.firstOrNull() ?: "x"
    }

    /** The marks used for the first, second and third derivatives. */
    private val DERIVATIVE_MARKS = listOf("", "′", "″", "‴", "⁗")

    /** Renders the equation for display, with the placeholders turned back into y. */
    private fun renderEquation(text: String, fractionPattern: Regex = FRACTION_DERIVATIVE): String {
        val rewritten = rewriteDerivatives(text, fractionPattern)
        val (left, right) = splitAtEquals(rewritten)
        val leftText = restoreMarks(NodePrinter.print(parseExpression(left, "the left-hand side")))
        val rightText = restoreMarks(NodePrinter.print(parseExpression(right, "the right-hand side")))
        return "$leftText = $rightText"
    }

    /** Turns `yd2` back into `y″`. */
    private fun restoreMarks(text: String): String {
        var out = text
        for (order in 4 downTo 1) {
            out = out.replace(derivativeName(order), "y" + DERIVATIVE_MARKS[order])
        }
        return out
    }
}
