package com.calcsuite.engine.algebra

import com.calcsuite.expr.Consts

/**
 * The function and constant spellings shared by the two algebra expression
 * surfaces (inequalities and equations).
 *
 * The calculator and calculus stacks have their own catalogs; this object is
 * deliberately scoped to algebra so neither of them has to change. Both algebra
 * parsers resolve names through here, which keeps aliases identical and makes
 * the polynomial equation tool's supported subset explicit.
 *
 * Canonical argument order is the app-wide one: `root(value, degree)` and
 * `pow(base, exponent)`. `nroot` is only a spelling of `root`, never a reversed
 * argument order.
 */
object AlgebraFunctionAliases {

    /** One-letter spelling of π, accepted by both algebra surfaces. */
    const val PI_ALIAS = "p"

    /** The same value the calculator and calculus engines use for π. */
    val PI_VALUE = Consts.PI

    /** Exact decimal text for the π alias, shared by both parsers. */
    val PI_TEXT: String = PI_VALUE.toPlainString()

    /** Unary spellings understood by the inequality stack. */
    val UNARY: Set<String> = setOf(
        "sqrt", "cbrt", "abs", "ln", "log", "log2", "exp",
        "sin", "cos", "tan", "asin", "acos", "atan",
        "sign", "floor", "ceil", "round", "fact",
        "sqr", "square", "cube",
    )

    /** Binary spellings understood by both algebra surfaces. */
    val BINARY: Set<String> = setOf("root", "nroot", "pow")

    /** Every function spelling this layer knows about. */
    val ALL: Set<String> = UNARY + BINARY

    /**
     * The subset the degree-0/1/2 polynomial equation tool can normalize.
     * Roots other than exact constant roots are reported as unsupported rather
     * than silently approximated.
     */
    val EQUATION_FUNCTIONS: Set<String> = setOf(
        "sqr", "square", "cube", "cbrt", "root", "nroot", "pow",
    )

    /**
     * Largest integer exponent the inequality solver can keep exact. Matches
     * the cap in the rational-function converter; beyond it the numeric path
     * takes over.
     */
    const val MAX_EXACT_EXPONENT = 64

    /** Case-insensitive lookup of a function's argument count. */
    fun arity(name: String): Int? = when (name.lowercase()) {
        in UNARY -> 1
        in BINARY -> 2
        else -> null
    }

    /** Resolves a spelling to the single name stored in an expression tree. */
    fun canonical(name: String): String = when (val lower = name.lowercase()) {
        "square" -> "sqr"
        "nroot" -> "root"
        else -> lower
    }

    fun isConstantAlias(name: String): Boolean = name.equals(PI_ALIAS, ignoreCase = true)

    fun isEquationFunction(name: String): Boolean = name.lowercase() in EQUATION_FUNCTIONS

    /** `sqr`/`square`/`cube` are exact powers, not function calls. */
    fun isPowerAlias(name: String): Boolean = canonical(name) in setOf("sqr", "cube")
}
