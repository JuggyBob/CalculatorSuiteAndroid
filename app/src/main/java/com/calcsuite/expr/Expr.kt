package com.calcsuite.expr

import java.math.BigDecimal

/** Angle unit used by trigonometric functions. */
enum class AngleMode { DEG, RAD, GRAD }

/** Operator tokens of the expression language. */
enum class BinOp(val symbol: String) {
    Add("+"), Sub("−"), Mul("×"), Div("÷"), Pow("^"), Mod("mod")
}

enum class UnOp(val symbol: String) { Neg("−"), Pos("+") }

enum class PostOp(val symbol: String) { Factorial("!"), Percent("%") }

/** Abstract syntax tree produced by [ExpressionParser]. */
sealed interface Expr {
    data class Num(val value: BigDecimal) : Expr
    data class Const(val name: String, val value: BigDecimal) : Expr
    data class Unary(val op: UnOp, val operand: Expr) : Expr
    data class Binary(val op: BinOp, val left: Expr, val right: Expr) : Expr
    data class Postfix(val op: PostOp, val operand: Expr) : Expr
    data class Call(val name: String, val args: List<Expr>) : Expr
}

/** Definition of a named function in the expression language. */
data class FunctionDef(
    val name: String,
    val minArgs: Int,
    val maxArgs: Int,
    /** Arity shown in help text. */
    val signature: String,
    val description: String,
)

/** Definition of a named constant. */
data class ConstantDef(val name: String, val value: BigDecimal, val description: String)

object Consts {
    val PI: BigDecimal = BigDecimal("3.14159265358979323846264338327950288")
    val E: BigDecimal = BigDecimal("2.71828182845904523536028747135266250")
    val TAU: BigDecimal = PI.multiply(BigDecimal("2"))
    val PHI: BigDecimal = BigDecimal("1.61803398874989484820458683436563812")

    val ALL: List<ConstantDef> = listOf(
        ConstantDef("pi", PI, "π ≈ 3.14159"),
        ConstantDef("π", PI, "π ≈ 3.14159"),
        ConstantDef("e", E, "e ≈ 2.71828"),
        ConstantDef("tau", TAU, "τ = 2π"),
        ConstantDef("τ", TAU, "τ = 2π"),
        ConstantDef("phi", PHI, "Golden ratio φ"),
        ConstantDef("φ", PHI, "Golden ratio φ"),
    )

    /**
     * Looks up a constant by canonical name or alias (`p` → π, `π` → pi, …).
     * Alias resolution lives in [FunctionCatalog] so docs and parser agree.
     */
    fun find(name: String): ConstantDef? {
        val key = name.lowercase()
        val canonical = FunctionCatalog.resolveConstant(key) ?: key
        return ALL.firstOrNull { it.name == canonical }
    }
}

object Functions {
    /** Canonical entries projected from [FunctionCatalog]; aliases are not listed. */
    val ALL: List<FunctionDef> = FunctionCatalog.ALL.map {
        FunctionDef(it.canonical, it.minArgs, it.maxArgs, it.signature, it.description)
    }

    private val byName: Map<String, FunctionDef> = ALL.associateBy { it.name }

    /** Resolves aliases through the catalog, then returns the canonical definition. */
    fun find(name: String): FunctionDef? =
        FunctionCatalog.resolve(name)?.let { byName[it.canonical] }

    /**
     * The subset that has a dedicated key on the scientific keypad, paired with
     * the label printed on that key. Used by the help panel so the documented
     * list matches what the user can actually press.
     *
     * The old `"log10" to "10ˣ"` entry was a lie: that key inserts `10^(`,
     * not a `log10(...)` call. `log10` is now a real typed-only function.
     */
    val KEYPAD: Map<String, String> = FunctionCatalog.ALL.mapNotNull { entry ->
        entry.keypadLabel?.let { entry.canonical to it }
    }.toMap()

    /** Function names reachable by typing but with no dedicated keypad key. */
    val TYPED_ONLY: Set<String> = ALL.map { it.name }.toSet() - KEYPAD.keys

    /**
     * Operators and postfix/unary syntax accepted by the parser. These are part
     * of the calculator but are not functions, so they are listed separately in
     * the help panel (previously `mod` was documented nowhere).
     */
    val OPERATORS: List<Triple<String, String, String>> = listOf(
        Triple("+ − × ÷", "a + b, a − b, a × b, a ÷ b", "Arithmetic"),
        Triple("^", "a^b", "Power, right-associative: 2^3^2 = 2^9"),
        Triple("mod", "a mod b", "Remainder (sign of the dividend); binds like × and ÷ (mod key)"),
        Triple("±", "(±)5 or 5(±)", "Toggle the sign of the number at the cursor"),
        Triple("!", "5!", "Postfix factorial, exact for integers up to 10000!"),
        Triple("%", "200 + 10%", "Percent of the left term: 200 + 10% = 220"),
        Triple("×", "2π, 3(4+5), 2sin(30)", "Implicit multiplication"),
    )
}
