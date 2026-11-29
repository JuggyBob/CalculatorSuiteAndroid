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
     * Builds the node for a parsed call, checking the arity of power aliases.
     * Non-alias calls keep the parser's existing "arity is checked at
     * evaluation" behaviour.
     */
    fun call(name: String, args: List<Node>): Node {
        val lower = name.lowercase()
        POWER_ARITY[lower]?.let { expected ->
            if (args.size != expected) {
                throw IllegalArgumentException("$lower needs $expected argument(s)")
            }
        }
        return rewrite(Node.Fun(lower, args))
    }
}
