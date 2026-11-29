package com.calcsuite.expr

/**
 * Pure catalogue of the calculator expression language.
 *
 * This is the single source of truth for canonical function names, accepted
 * aliases, arity, insertion snippets, help keys and keypad labels. It has no
 * Android or Compose dependency so it can be exercised directly from JVM tests.
 *
 * Capabilities describe which *engine* implements a function today. Only the
 * decimal `expr` stack is wired through this catalogue so far; the other
 * stacks keep their own whitelists and therefore honestly report no capability
 * here. [FunctionDef] in [Functions] is a projection of the entries that the
 * calculator's parser/evaluator consume.
 */
enum class FunctionCapability {
    EXPR_DECIMAL,
    CALCULUS_DOUBLE,
    COMPLEX,
    INEQUALITY_RAT,
    DERIVATIVE,
}

data class FunctionEntry(
    val canonical: String,
    val aliases: Set<String>,
    val minArgs: Int,
    val maxArgs: Int,
    val signature: String,
    /** Text inserted by a keypad key or autocomplete. */
    val snippet: String,
    /** Resource *name*; kept as a string to keep this file framework-free. */
    val helpKey: String,
    val description: String,
    /** Label printed on a scientific key, or null when the function is typed-only. */
    val keypadLabel: String? = null,
    val capabilities: Set<FunctionCapability> = setOf(FunctionCapability.EXPR_DECIMAL),
)

object FunctionCatalog {

    private fun help(name: String): String = "sci_fn_desc_$name"

    private fun fn(
        canonical: String,
        minArgs: Int,
        maxArgs: Int,
        signature: String,
        description: String,
        aliases: Set<String> = emptySet(),
        snippet: String = "$canonical(",
        keypadLabel: String? = null,
    ): FunctionEntry = FunctionEntry(
        canonical = canonical,
        aliases = aliases,
        minArgs = minArgs,
        maxArgs = maxArgs,
        signature = signature,
        snippet = snippet,
        helpKey = help(canonical),
        description = description,
        keypadLabel = keypadLabel,
    )

    val ALL: List<FunctionEntry> = listOf(
        fn("sin", 1, 1, "sin(x)", "Sine", keypadLabel = "sin"),
        fn("cos", 1, 1, "cos(x)", "Cosine", keypadLabel = "cos"),
        fn("tan", 1, 1, "tan(x)", "Tangent", keypadLabel = "tan"),
        fn("csc", 1, 1, "csc(x)", "Cosecant (1/sin)"),
        fn("sec", 1, 1, "sec(x)", "Secant (1/cos)"),
        fn("cot", 1, 1, "cot(x)", "Cotangent (1/tan)"),
        fn("asin", 1, 1, "asin(x)", "Arcsine (result in current angle unit)", aliases = setOf("arcsin"), keypadLabel = "sin⁻¹"),
        fn("acos", 1, 1, "acos(x)", "Arccosine", aliases = setOf("arccos"), keypadLabel = "cos⁻¹"),
        fn("atan", 1, 1, "atan(x)", "Arctangent", aliases = setOf("arctan"), keypadLabel = "tan⁻¹"),
        fn("atan2", 2, 2, "atan2(y, x)", "Angle of the point (x, y)", aliases = setOf("arctan2")),
        fn("sinh", 1, 1, "sinh(x)", "Hyperbolic sine"),
        fn("cosh", 1, 1, "cosh(x)", "Hyperbolic cosine"),
        fn("tanh", 1, 1, "tanh(x)", "Hyperbolic tangent"),
        fn("asinh", 1, 1, "asinh(x)", "Inverse hyperbolic sine", aliases = setOf("arcsinh")),
        fn("acosh", 1, 1, "acosh(x)", "Inverse hyperbolic cosine", aliases = setOf("arccosh")),
        fn("atanh", 1, 1, "atanh(x)", "Inverse hyperbolic tangent", aliases = setOf("arctanh")),
        fn("ln", 1, 1, "ln(x)", "Natural logarithm", keypadLabel = "ln"),
        fn("log", 1, 2, "log(x[, base])", "Base-10 logarithm, or log(x, base)", keypadLabel = "log"),
        fn("log10", 1, 1, "log10(x)", "Base-10 logarithm"),
        fn("log2", 1, 1, "log2(x)", "Base-2 logarithm"),
        fn("exp", 1, 1, "exp(x)", "e raised to x", keypadLabel = "eˣ"),
        fn("sqr", 1, 1, "sqr(x)", "Square of x (x²)", aliases = setOf("square")),
        fn("cube", 1, 1, "cube(x)", "Cube of x (x³)"),
        fn("pow", 2, 2, "pow(x, y)", "x raised to y (same rules as ^)"),
        fn("sqrt", 1, 1, "sqrt(x)", "Square root", aliases = setOf("√"), keypadLabel = "√"),
        fn("cbrt", 1, 1, "cbrt(x)", "Cube root", aliases = setOf("∛"), keypadLabel = "∛"),
        // Argument order is frozen: root(value, index), never root(index, value).
        fn("root", 2, 2, "root(x, n)", "n-th root of x", aliases = setOf("nroot"), keypadLabel = "ⁿ√"),
        fn("abs", 1, 1, "abs(x)", "Absolute value"),
        fn("sign", 1, 1, "sign(x)", "−1, 0 or 1"),
        fn("floor", 1, 1, "floor(x)", "Round down"),
        fn("ceil", 1, 1, "ceil(x)", "Round up"),
        fn("round", 1, 2, "round(x[, digits])", "Round half away from zero"),
        fn("fact", 1, 1, "fact(n)", "Factorial of a non-negative integer", aliases = setOf("factorial")),
        fn("ncr", 2, 2, "nCr(n, r)", "Combinations (exact integer)"),
        fn("npr", 2, 2, "nPr(n, r)", "Permutations (exact integer)"),
        fn("gcd", 2, 2, "gcd(a, b)", "Greatest common divisor"),
        fn("lcm", 2, 2, "lcm(a, b)", "Least common multiple"),
        fn("min", 1, 8, "min(a, b, …)", "Smallest value"),
        fn("max", 1, 8, "max(a, b, …)", "Largest value"),
        fn("hypot", 2, 2, "hypot(x, y)", "√(x² + y²)"),
        fn("deg", 1, 1, "deg(x)", "Convert radians to degrees"),
        fn("rad", 1, 1, "rad(x)", "Convert degrees to radians"),
    )

    private val byCanonical: Map<String, FunctionEntry> = ALL.associateBy { it.canonical }

    private val aliases: Map<String, FunctionEntry> = buildMap {
        ALL.forEach { entry ->
            entry.aliases.forEach { alias -> put(alias.lowercase(), entry) }
        }
    }

    /** Resolves a canonical name, alias, or mathematical symbol to one entry. */
    fun resolve(name: String): FunctionEntry? {
        val key = name.lowercase()
        return byCanonical[key] ?: aliases[key]
    }

    /** Every accepted spelling, used by tests and future completion. */
    fun allNames(): Set<String> = byCanonical.keys + aliases.keys

    private val constantNames = setOf("pi", "π", "e", "tau", "τ", "phi", "φ")

    /** `p` is the documented π alias; symbol spellings normalize too. */
    val CONSTANT_ALIASES: Map<String, String> = mapOf(
        "p" to "pi",
        "π" to "pi",
        "τ" to "tau",
        "φ" to "phi",
    )

    fun resolveConstant(name: String): String? {
        val key = name.lowercase()
        return CONSTANT_ALIASES[key] ?: key.takeIf { it in constantNames }
    }
}
