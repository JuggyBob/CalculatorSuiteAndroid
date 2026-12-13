package com.calcsuite.engine.calculus

/**
 * The function names accepted by the calculus expression stack, and the
 * aliases that are folded into existing tree nodes before any engine sees
 * them.
 *
 * Aliases are normalised as early as possible. A call such as `sqr(x)` is
 * stored as `Node.Pow(x, 2)`, not as a `Node.Fun("sqr", …)`, so
 * differentiation, integration, limits, series and the complex evaluator all
 * keep working without a second implementation of the same function. The
 * same rewrite is applied defensively to trees built directly in code (ODE
 * solvers, PDE conditions, tests), which is why [rewrite] is public.
 */
object CalculusFunctions {

    /** Function names the parser accepts. Kept here so every consumer shares one whitelist. */
    val FUNCS: Set<String> = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "acos", "atan", "atan2",
        "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
        "ln", "log", "log2", "exp", "sqrt", "cbrt", "root",
        "abs", "sign", "floor", "ceil", "round", "min", "max", "fact",
        // Shared aliases. `root` keeps its value-first argument order; `nroot`
        // is only a different spelling of the same call.
        "sqr", "square", "cube", "pow", "nroot",
    )

    /** Aliases that are just another spelling of an existing function. */
    private val SPELLING_ALIASES = mapOf("nroot" to "root")

    /** Aliases rewritten to a power node, with their required arity. */
    private val POWER_ARITY = mapOf(
        "sqr" to 1,
        "square" to 1,
        "cube" to 1,
        "pow" to 2,
    )

    // 06-17: per-function arity. Extra arguments used to be silently
    // ignored ("sin(0, 999)" evaluated to 0, "sin()" complained that it
    // "needs 0 argument(s)"), because only a minimum was ever checked.
    private val ONE_ARG = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "acos", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
        "ln", "log2", "exp", "sqrt", "cbrt",
        "abs", "sign", "floor", "ceil", "fact",
    )
    private val ONE_OR_TWO_ARG = setOf("atan", "log", "round")
    private val TWO_ARG = setOf("atan2", "root", "nroot")
    private val AT_LEAST_ONE_ARG = setOf("min", "max")

    /**
     * The arity error for a call to [name] with [count] arguments, or null
     * when the call shape is acceptable (including unknown names, which the
     * evaluator reports separately). Power aliases take their arity from
     * [POWER_ARITY].
     */
    fun arityProblem(name: String, count: Int): String? {
        val lower = name.lowercase()
        return when {
            lower in POWER_ARITY -> POWER_ARITY[lower]
                ?.takeIf { count != it }
                ?.let { "$lower needs $it argument(s)" }
            lower in ONE_ARG -> if (count == 1) null else "$lower needs 1 argument(s)"
            lower in ONE_OR_TWO_ARG -> if (count in 1..2) null else "$lower needs 1 or 2 argument(s)"
            lower in TWO_ARG -> if (count == 2) null else "$lower needs 2 argument(s)"
            lower in AT_LEAST_ONE_ARG -> if (count >= 1) null else "$lower needs at least 1 argument(s)"
            else -> null
        }
    }

    /** Canonical function name for a spelling; unknown names are left alone. */
    fun canonical(name: String): String {
        val lower = name.lowercase()
        return SPELLING_ALIASES[lower] ?: lower
    }

    /**
     * Rewrites an alias call into the canonical tree node.
     *
     * Power aliases (`sqr`, `square`, `cube`, `pow`) become [Node.Pow] and
     * `nroot` becomes a `root` call. Returns the same node when there is no
     * rewrite, which lets callers use identity to avoid recursing.
     */
    fun rewrite(node: Node.Fun): Node = when (node.name.lowercase()) {
        "sqr", "square" -> if (node.args.size == 1) {
            Node.Pow(node.args[0], Node.Num(2.0))
        } else {
            node
        }
        "cube" -> if (node.args.size == 1) {
            Node.Pow(node.args[0], Node.Num(3.0))
        } else {
            node
        }
        "pow" -> if (node.args.size == 2) {
            Node.Pow(node.args[0], node.args[1])
        } else {
            node
        }
        "nroot" -> Node.Fun("root", node.args)
        else -> node
    }

    /**
     * Builds the node for a parsed call, checking the per-function arity
     * (06-17). The evaluator and differentiator re-check defensively for
     * trees built directly in code.
     */
    fun call(name: String, args: List<Node>): Node {
        val lower = name.lowercase()
        arityProblem(lower, args.size)?.let { problem ->
            throw IllegalArgumentException(problem)
        }
        return rewrite(Node.Fun(lower, args))
    }
}
