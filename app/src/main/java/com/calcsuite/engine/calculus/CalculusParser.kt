package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.core.ok

/**
 * Recursive-descent parser for the calculus expression syntax.
 *
 * Grammar (lowest to highest precedence):
 *   expr   := term (('+' | '−') term)*
 *   term   := factor (('*' | '×' | '·' | '/' | '÷') factor)*
 *   factor := unary ('^' factor)?            // right-associative
 *   unary  := ('−' | '+')? postfix
 *   postfix := primary ('!')*
 *   primary:= number | constant | name '(' args ')' | name | '(' expr ')'
 */
class CalculusParser(private val text: String) {

    private var pos = 0

    /** Nesting of the recursive rules (parentheses, calls, signs and powers). */
    private var depth = 0

    private fun enterRule() {
        depth++
        if (depth > MAX_EXPRESSION_DEPTH) throw ParseError(TOO_DEEP_MESSAGE)
    }

    companion object {
        private val FUNCS = CalculusFunctions.FUNCS

        fun parse(text: String): CalcResult<Node> = guarded(ErrorKind.Syntax) {
            when {
                // A very long flat expression would build a tree that later
                // walks (printing, simplifying, differentiating) cannot handle.
                text.length > MAX_EXPRESSION_LENGTH ->
                    errLocalized(ErrorKind.Syntax, "The expression is too long", EngineErrorKeysCalculus.PARSER_EXPRESSION_TOO_LONG)
                else -> try {
                    parseChecked(text)
                } catch (e: ParseError) {
                    err(ErrorKind.Syntax, e.message ?: "The expression could not be parsed")
                }
            }
        }

    private fun parseChecked(text: String): CalcResult<Node> {
        val p = CalculusParser(text)
        val node = p.parseExpr()
        p.skipSpace()
        if (!p.atEnd()) {
            return errLocalized(ErrorKind.Syntax, "Unexpected “${p.rest()}”",
                EngineErrorKeysCalculus.PARSER_UNEXPECTED_TEXT, p.rest())
        }
        return node?.let { ok(it) }
            ?: errLocalized(ErrorKind.InvalidInput, "Enter an expression", EngineErrorKeysCalculus.PARSER_ENTER_EXPRESSION)
    }
    }

    class ParseError(override val message: String) : Exception(message)

    private fun atEnd(): Boolean = pos >= text.length
    private fun rest(): String = text.substring(pos).take(12)

    private fun peek(): Char? = if (atEnd()) null else text[pos]

    private fun skipSpace() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }

    private fun match(vararg symbols: String): String? {
        skipSpace()
        for (s in symbols) {
            if (text.startsWith(s, pos)) {
                pos += s.length
                return s
            }
        }
        return null
    }

    private fun error(message: String): CalcResult<Node> =
        err(ErrorKind.Syntax, message)

    private fun parseExpr(): Node? {
        var left = parseTerm() ?: return null
        while (true) {
            skipSpace()
            when {
                match("+") != null -> {
                    val right = parseTerm() ?: return null
                    left = Node.Add(left, right)
                }
                match("-", "−", "–") != null -> {
                    val right = parseTerm() ?: return null
                    left = Node.Sub(left, right)
                }
                else -> return left
            }
        }
    }

    private fun parseTerm(): Node? {
        var left = parseFactor() ?: return null
        while (true) {
            skipSpace()
            when {
                match("/", "÷") != null -> {
                    val right = parseFactor() ?: return null
                    left = Node.Div(left, right)
                }
                // explicit multiplication, and implicit (2x, 2π, 2(x+1))
                match("*", "×", "·") != null -> {
                    val right = parseFactor() ?: return null
                    left = Node.Mul(left, right)
                }
                startsImplicitFactor() -> {
                    val right = parseFactor() ?: return null
                    left = Node.Mul(left, right)
                }
                else -> return left
            }
        }
    }

    /** True when the upcoming token begins a factor and is adjacent (no operator). */
    private fun startsImplicitFactor(): Boolean {
        skipSpace()
        val c = peek() ?: return false
        if (c.isDigit() || c == '.') return true
        if (c == '(' || c == 'π' || c == 'τ' || c == 'φ') return true
        if (c == '−' || c == '-') return false
        if (!c.isLetter()) return false
        var i = pos
        while (i < text.length && text[i].isLetter()) i++
        val word = text.substring(pos, i)
        if (word.isEmpty()) return false
        // Skip whitespace: "2 sin(30)" is implicit multiplication too.
        var j = i
        while (j < text.length && text[j].isWhitespace()) j++
        val next = text.getOrNull(j)
        val lower = word.lowercase()
        return when {
            // A function call or a lone function name is still a factor: 2sin(30), 2sin 30.
            lower in FUNCS -> true
            Constants.value(word) != null -> true
            // A bare variable is a factor: 2x, 3xy. "e" followed by digits is a number.
            lower == "e" && next?.let { it.isDigit() || it == '.' } == true -> false
            else -> true
        }
    }

    private fun parseFactor(): Node? = parseUnary()

    /**
     * Reads a signed factor.
     *
     * The power is read inside the sign, so that the sign binds looser than
     * the power: -x^2 is -(x^2), which is what the grammar at the top of
     * this file says and what the printer's own text assumes. A sign that
     * comes before another sign is a sign of the whole of what follows.
     */
    private fun parseUnary(): Node? {
        skipSpace()
        if (match("-", "−") != null) {
            enterRule()
            val operand = try {
                parseUnary() ?: return null
            } finally {
                depth--
            }
            return Node.Neg(operand)
        }
        match("+")
        val base = parsePostfix() ?: return null
        skipSpace()
        if (match("^") != null) {
            // Powers are right-associative, so a long chain recurses here.
            enterRule()
            val exp = try {
                parseFactor() ?: return null
            } finally {
                depth--
            }
            return Node.Pow(base, exp)
        }
        return base
    }

    private fun parsePostfix(): Node? {
        var node = parsePrimary() ?: return null
        while (true) {
            skipSpace()
            if (peek() == '!') {
                pos++
                node = Node.Fun("fact", listOf(node))
            } else {
                return node
            }
        }
    }

    private fun parsePrimary(): Node? {
        skipSpace()
        if (atEnd()) return null
        val c = peek()!!

        if (match("(") != null) {
            enterRule()
            val inner = try {
                parseExpr() ?: throw ParseError("Missing expression inside parentheses")
            } finally {
                depth--
            }
            if (match(")") == null) throw ParseError("Missing closing parenthesis")
            return inner
        }
        if (c.isDigit() || c == '.') return parseNumber()
        if (c.isLetter() || c == 'π' || c == 'τ' || c == 'φ') return parseName()
        throw ParseError("Unexpected “$c”")
    }

    private fun parseNumber(): Node {
        val start = pos
        while (!atEnd() && (text[pos].isDigit() || text[pos] == '.')) pos++
        // scientific notation
        if (!atEnd() && (text[pos] == 'e' || text[pos] == 'E')) {
            val save = pos
            pos++
            if (!atEnd() && (text[pos] == '+' || text[pos] == '-')) pos++
            if (!atEnd() && text[pos].isDigit()) {
                while (!atEnd() && text[pos].isDigit()) pos++
            } else {
                pos = save
            }
        }
        val s = text.substring(start, pos)
        val v = s.toDoubleOrNull() ?: throw ParseError("“$s” is not a number")
        // 1e400 parses as Infinity in Kotlin/Java; that must be an input error,
        // not a number that later prints as “∞”.
        if (!v.isFinite()) throw ParseError("“$s” is not a finite number")
        return Node.Num(v)
    }

    private fun parseName(): Node {
        val start = pos
        while (!atEnd() && (text[pos].isLetterOrDigit() || text[pos] == '_')) pos++
        var word = text.substring(start, pos)
        // unicode constants
        if (word.isEmpty()) {
            val c = text[pos]
            pos++
            return Node.Const(c.toString())
        }
        val lower = word.lowercase()
        // Constants win over function names when they are written bare
        // (e and p are both a constant and a function name).
        if (lower == "e" && pos < text.length && !text[pos].isLetterOrDigit()) {
            return Node.Const(word)
        }
        if (lower == "p") return Node.Const("pi")
        skipSpace()
        if (peek() == '(') {
            if (Constants.value(lower) != null) return Node.Const(word)
            if (lower !in FUNCS) throw ParseError("Unknown function “$word”")
            pos++ // consume '('
            val args = mutableListOf<Node>()
            enterRule()
            try {
                skipSpace()
                if (peek() == ')') {
                    pos++
                } else {
                    while (true) {
                        val arg = parseExpr() ?: throw ParseError("Missing argument for $word")
                        args.add(arg)
                        skipSpace()
                        if (match(",") != null) continue
                        if (match(")") != null) break
                        throw ParseError("Missing closing parenthesis in $word(…)")
                    }
                }
            } finally {
                depth--
            }
            // Fold aliases into existing nodes before any engine sees the
            // tree: sqr/square/cube/pow become powers, nroot becomes root.
            return try {
                CalculusFunctions.call(lower, args)
            } catch (e: IllegalArgumentException) {
                throw ParseError(e.message ?: "Invalid arguments for $word")
            }
        }
        Constants.value(word)?.let { return Node.Const(word) }
        if (lower in FUNCS) {
            return Node.Fun(CalculusFunctions.canonical(lower), emptyList()) // will error on eval
        }
        return Node.Var(word)
    }
}