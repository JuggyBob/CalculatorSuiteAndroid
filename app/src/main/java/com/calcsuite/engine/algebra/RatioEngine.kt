package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.Num
import com.calcsuite.core.Rat
import com.calcsuite.core.err
import com.calcsuite.core.flatMap
import com.calcsuite.core.map
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import com.calcsuite.core.errLocalized
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra

/**
 * Ratio arithmetic.
 *
 * Terms are entered as `a : b : c`; a term may be a decimal (`1.5`), a
 * fraction (`3/4`) or a decimal with an exponent. Negative terms and zero
 * terms are rejected wherever they would make the operation meaningless.
 */
object RatioEngine {

    /** A ratio after scaling decimals away and dividing by the greatest common divisor. */
    data class SimplifiedRatio(
        val input: List<BigDecimal>,
        /** Factor used to turn the terms into integers: 10^maxScale, or the least common multiple of the denominators on the exact-fraction path. */
        val scaleFactor: BigInteger,
        /** The integer terms before the common divisor is removed. */
        val scaled: List<BigInteger>,
        /** Greatest common divisor of [scaled]. */
        val divisor: BigInteger,
        /** The simplified integer terms. */
        val terms: List<BigInteger>,
        val steps: List<String>,
    ) {
        val text: String get() = terms.joinToString(" : ")
    }

    data class ScaledRatio(
        val factor: BigDecimal,
        val input: List<BigDecimal>,
        val terms: List<BigDecimal>,
        val steps: List<String>,
    ) {
        val text: String get() = terms.joinToString(" : ") { plain(it) }
    }

    data class SplitResult(
        val total: BigDecimal,
        val terms: List<BigInteger>,
        val shares: List<BigDecimal>,
        val decimalPlaces: Int,
        /** True when every share is exact at [decimalPlaces]. */
        val exactDivision: Boolean,
        /** Amount that was shuffled one unit at a time to the largest remainders. */
        val remainderDistributed: BigDecimal,
        /** Part of the total that cannot be shown at [decimalPlaces] (usually zero). */
        val unallocatedRemainder: BigDecimal,
        val steps: List<String>,
    )

    data class UnknownPartResult(
        val terms: List<BigDecimal>,
        val knownIndex: Int,
        val unknownIndex: Int,
        val knownValue: BigDecimal,
        /** Value of one ratio unit (0-based indices). */
        val unit: BigDecimal,
        val value: BigDecimal,
        val steps: List<String>,
        val verification: String,
    )

    data class CombineResult(
        val left: List<BigInteger>,
        val right: List<BigInteger>,
        val leftScaled: List<BigInteger>,
        val rightScaled: List<BigInteger>,
        val terms: List<BigInteger>,
        val steps: List<String>,
    ) {
        val text: String get() = terms.joinToString(" : ")
    }

    enum class RatioRelation { Less, Equal, Greater }

    data class CompareResult(
        val relation: RatioRelation,
        /** a/b rounded for display only; the verdict uses exact cross multiplication. */
        val leftValue: BigDecimal,
        val rightValue: BigDecimal,
        val detail: String,
        val steps: List<String>,
    )

    // ------------------------------------------------------------------ parse

    /** Parses `a : b : c` into two or more numeric terms. */
    fun parse(text: String): CalcResult<List<BigDecimal>> {
        val raw = text.trim()
        if (raw.isEmpty()) return errLocalized(
            ErrorKind.InvalidInput, "Enter a ratio, for example 12 : 18", EngineErrorKeysAlgebra.RATIO_ENTER_RATIO,
        )
        val tokens = raw.split(':').map { it.trim() }
        if (tokens.size < 2) {
            return errLocalized(
            ErrorKind.InvalidInput, "A ratio needs at least two terms separated by \":\"",
            EngineErrorKeysAlgebra.RATIO_NEEDS_TWO_TERMS_SEPARATED,
        )
        }
        val values = ArrayList<BigDecimal>(tokens.size)
        for (token in tokens) {
            if (token.isEmpty()) return errLocalized(
                ErrorKind.InvalidInput, "Every term must contain a number",
                EngineErrorKeysAlgebra.RATIO_EVERY_TERM_NEEDS_NUMBER,
            )
            if (token.contains('/')) {
                val pieces = token.split('/')
                if (pieces.size != 2) {
                    return errLocalized(
                    ErrorKind.InvalidInput,
                    "Could not read \"$token\" as a number or fraction",
                    EngineErrorKeysAlgebra.RATIO_COULD_NOT_READ_TERM, token,
                )
                }
                val denominator = Num.parseOrNull(pieces[1])
                if (denominator != null && denominator.signum() == 0) {
                    return errLocalized(
                    ErrorKind.DivisionByZero,
                    "The term \"$token\" has a zero denominator",
                    EngineErrorKeysAlgebra.RATIO_ZERO_DENOMINATOR, token,
                )
                }
            }
            val value = parseTerm(token)
                ?: return errLocalized(
                    ErrorKind.InvalidInput,
                    "Could not read \"$token\" as a number or fraction",
                    EngineErrorKeysAlgebra.RATIO_COULD_NOT_READ_TERM, token,
                )
            values.add(value)
        }
        return ok(values)
    }

    private fun parseTerm(token: String): BigDecimal? {
        if (token.contains('/')) {
            val pieces = token.split('/')
            if (pieces.size != 2 || pieces.any { it.isBlank() }) return null
            val numerator = Num.parseOrNull(pieces[0]) ?: return null
            val denominator = Num.parseOrNull(pieces[1]) ?: return null
            if (denominator.signum() == 0) return null
            return numerator.divide(denominator, ALG_CTX)
        }
        return Num.parseOrNull(token)
    }

    private fun validate(terms: List<BigDecimal>): CalcError? {
        if (terms.size < 2) return CalcError(
            ErrorKind.InvalidInput,
            "A ratio needs at least two terms",
            EngineErrorMessage(EngineErrorKeysAlgebra.RATIO_NEEDS_TWO_TERMS),
        )
        if (terms.any { it.signum() < 0 }) {
            return CalcError(
            ErrorKind.Domain,
            "Ratio terms must not be negative",
            EngineErrorMessage(EngineErrorKeysAlgebra.RATIO_TERMS_NOT_NEGATIVE),
        )
        }
        if (terms.any { it.signum() == 0 }) {
            return CalcError(
            ErrorKind.Domain,
            "Ratio terms must be greater than zero",
            EngineErrorMessage(EngineErrorKeysAlgebra.RATIO_TERMS_POSITIVE),
        )
        }
        return null
    }

    // --------------------------------------------------------------- simplify

    fun simplify(text: String): CalcResult<SimplifiedRatio> {
        val parsed = parse(text)
        val decimals = parsed.valueOrNull() ?: return parsed as CalcResult.Err
        val direct = simplify(decimals)
        if (direct is CalcResult.Ok) return direct
        // Repeating fraction terms (1/3) arrive at the decimal path as
        // rounded decimals. When that path cannot simplify them, re-read
        // the text exactly as rationals instead of reporting failure
        // (finding 03-2); any other failure keeps its original error.
        val rationals = parseRationalsOrNull(text) ?: return direct
        return simplifyRationals(rationals, decimals)
    }

    fun simplify(terms: List<BigDecimal>): CalcResult<SimplifiedRatio> {
        validate(terms)?.let { return CalcResult.Err(it) }
        val maxScale = terms.maxOf { it.stripTrailingZeros().scale().coerceAtLeast(0) }
        if (maxScale > 30) {
            // A fraction such as 1/3 is parsed to a 34-significant-digit
            // rounded decimal, whose scale trips this limit even though
            // the user typed no decimals. Recover the exact rational when
            // the rounded decimal is exactly the 34-digit rounding of a
            // rational with a modest denominator; a genuine long decimal
            // does not round-trip and keeps the rejection below (03-2).
            val rationals = terms.map { term ->
                if (term.stripTrailingZeros().scale().coerceAtLeast(0) > 30) {
                    snappedRat(term)
                } else {
                    decimalToRat(term)
                }
            }
            if (rationals.none { it == null }) {
                return simplifyRationals(rationals.filterNotNull(), terms)
            }
            return errLocalized(
                ErrorKind.InvalidInput,
                "Terms with more than 30 decimal places cannot be simplified exactly",
                EngineErrorKeysAlgebra.RATIO_TOO_MANY_DECIMALS,
            )
        }
        val scaleFactor = BigInteger.TEN.pow(maxScale)
        val scaled = terms.map {
            it.stripTrailingZeros().multiply(BigDecimal(scaleFactor)).toBigIntegerExact()
        }
        val divisor = scaled.reduce { acc, value -> acc.gcd(value) }
        val simplified = scaled.map { it.divide(divisor) }
        val steps = buildList {
            if (maxScale > 0) {
                add("Multiply every term by 10^$maxScale to clear the decimals: ${scaled.joinToString(" : ")}")
            } else {
                add("The terms are already integers: ${scaled.joinToString(" : ")}")
            }
            add("Greatest common divisor of ${scaled.joinToString(", ")} is $divisor")
            add("Divide every term by $divisor: ${simplified.joinToString(" : ")}")
        }
        return ok(SimplifiedRatio(terms, scaleFactor, scaled, divisor, simplified, steps))
    }

    // ------------------------------------------ exact rational helpers (03-2)

    /** Largest denominator accepted when recovering a rounded fraction term. */
    private val SNAP_DENOMINATOR_LIMIT: BigInteger = BigInteger.valueOf(1_000_000_000_000L)

    /** The exact rational for a finite decimal, or null for absurd scales. */
    private fun decimalToRat(value: BigDecimal): Rat? {
        val stripped = value.stripTrailingZeros()
        if (stripped.scale() > 4096 || stripped.scale() < -4096) return null
        return if (stripped.scale() >= 0) {
            Rat.ofOrNull(stripped.unscaledValue(), BigInteger.TEN.pow(stripped.scale()))
        } else {
            Rat.ofOrNull(
                stripped.unscaledValue().multiply(BigInteger.TEN.pow(-stripped.scale())),
                BigInteger.ONE,
            )
        }
    }

    /**
     * Recovers a rational from a decimal that is its [ALG_CTX] rounding:
     * the continued-fraction convergents of the exact decimal are tried in
     * order, and the first whose 34-significant-digit rounding reproduces
     * the term exactly wins. Terminating decimals recover themselves; a
     * genuinely long decimal (for example thirty-one 3s) does not
     * round-trip through any modest denominator and returns null.
     */
    private fun snappedRat(value: BigDecimal): Rat? {
        if (value.signum() < 0) return null
        if (value.stripTrailingZeros().precision() > 100) return null
        val exact = decimalToRat(value) ?: return null
        var n = exact.num
        var d = exact.den
        var p0 = BigInteger.ZERO
        var p1 = BigInteger.ONE
        var q0 = BigInteger.ONE
        var q1 = BigInteger.ZERO
        repeat(128) {
            val quotient = n.divide(d)
            val remainder = n.remainder(d)
            val p = quotient.multiply(p1).add(p0)
            val q = quotient.multiply(q1).add(q0)
            if (q > SNAP_DENOMINATOR_LIMIT) return null
            val candidate = Rat.of(p, q)
            if (candidate.toBigDecimal(ALG_CTX).compareTo(value) == 0) return candidate
            if (remainder.signum() == 0) return null
            p0 = p1
            p1 = p
            q0 = q1
            q1 = q
            n = d
            d = remainder
        }
        return null
    }

    /** Exact rational for comparison: recovered fraction if any, else the exact decimal. */
    private fun ratForComparison(term: BigDecimal): Rat? = snappedRat(term) ?: decimalToRat(term)

    /** Decimal text for an exact rational when it terminates, else "num/den". */
    private fun ratText(rat: Rat): String {
        if (rat.den == BigInteger.ONE) return rat.num.toString()
        val exact = try {
            BigDecimal(rat.num).divide(BigDecimal(rat.den))
        } catch (ignored: ArithmeticException) {
            null
        }
        return if (exact != null) plain(exact) else rat.num.toString() + "/" + rat.den.toString()
    }

    /** Re-reads ratio text as exact rationals (fractions stay fractions). Null on any unreadable term. */
    private fun parseRationalsOrNull(text: String): List<Rat>? {
        val tokens = text.trim().split(':').map { it.trim() }
        if (tokens.size < 2 || tokens.any { it.isEmpty() }) return null
        val values = ArrayList<Rat>(tokens.size)
        for (token in tokens) {
            val rat = if (token.contains('/')) {
                val pieces = token.split('/')
                if (pieces.size != 2 || pieces.any { it.isBlank() }) return null
                val numerator = Num.parseOrNull(pieces[0]) ?: return null
                val denominator = Num.parseOrNull(pieces[1]) ?: return null
                if (denominator.signum() == 0) return null
                val numeratorRat = decimalToRat(numerator) ?: return null
                val denominatorRat = decimalToRat(denominator) ?: return null
                numeratorRat.divOrNull(denominatorRat) ?: return null
            } else {
                val decimal = Num.parseOrNull(token) ?: return null
                decimalToRat(decimal) ?: return null
            }
            values.add(rat)
        }
        return values
    }

    /** Simplifies exact rational terms by clearing denominators, as [simplify] does for decimals. */
    private fun simplifyRationals(
        rationals: List<Rat>,
        input: List<BigDecimal>,
    ): CalcResult<SimplifiedRatio> {
        if (rationals.size < 2) return CalcResult.Err(
            CalcError(
                ErrorKind.InvalidInput,
                "A ratio needs at least two terms",
                EngineErrorMessage(EngineErrorKeysAlgebra.RATIO_NEEDS_TWO_TERMS),
            ),
        )
        if (rationals.any { it.signum() < 0 }) return CalcResult.Err(
            CalcError(
                ErrorKind.Domain,
                "Ratio terms must not be negative",
                EngineErrorMessage(EngineErrorKeysAlgebra.RATIO_TERMS_NOT_NEGATIVE),
            ),
        )
        if (rationals.any { it.signum() == 0 }) return CalcResult.Err(
            CalcError(
                ErrorKind.Domain,
                "Ratio terms must be greater than zero",
                EngineErrorMessage(EngineErrorKeysAlgebra.RATIO_TERMS_POSITIVE),
            ),
        )
        val scaleFactor = rationals.fold(BigInteger.ONE) { acc, rat ->
            acc.divide(acc.gcd(rat.den)).multiply(rat.den)
        }
        val scaled = rationals.map { it.num.multiply(scaleFactor.divide(it.den)) }
        val divisor = scaled.reduce { acc, value -> acc.gcd(value) }
        val simplified = scaled.map { it.divide(divisor) }
        val steps = buildList {
            if (scaleFactor != BigInteger.ONE) {
                add(
                    "Multiply every term by $scaleFactor (the least common multiple of the denominators) " +
                        "to clear the fractions: ${scaled.joinToString(" : ")}",
                )
            } else {
                add("The terms are already integers: ${scaled.joinToString(" : ")}")
            }
            add("Greatest common divisor of ${scaled.joinToString(", ")} is $divisor")
            add("Divide every term by $divisor: ${simplified.joinToString(" : ")}")
        }
        return ok(SimplifiedRatio(input, scaleFactor, scaled, divisor, simplified, steps))
    }


    // ------------------------------------------------------------------ scale

    /** Multiplies every term by [factor] (a positive number), keeping the ratio equivalent. */
    fun scale(terms: List<BigDecimal>, factor: BigDecimal): CalcResult<ScaledRatio> {
        validate(terms)?.let { return CalcResult.Err(it) }
        if (factor.signum() <= 0) {
            return errLocalized(
            ErrorKind.Domain, "The scale factor must be greater than zero",
            EngineErrorKeysAlgebra.RATIO_SCALE_FACTOR_POSITIVE,
        )
        }
        val scaled = terms.map { it.multiply(factor) }
        val steps = buildList {
            add("Multiply every term of ${terms.joinToString(" : ") { plain(it) }} by ${plain(factor)}")
            add("Equivalent ratio: ${scaled.joinToString(" : ") { plain(it) }}")
        }
        return ok(ScaledRatio(factor, terms, scaled, steps))
    }

    /** The ×10 and ÷10 forms shown in the Scale mode. */
    fun equivalents(terms: List<BigDecimal>): CalcResult<Pair<ScaledRatio, ScaledRatio>> =
        scale(terms, BigDecimal.TEN).flatMap { up ->
            scale(terms, BigDecimal("0.1")).map { down -> Pair(up, down) }
        }

    // ------------------------------------------------------------ split total

    /**
     * Splits [total] in the given ratio. Shares are rounded down to
     * [decimalPlaces] and the leftover is handed out one unit at a time,
     * largest fractional part first.
     */
    fun splitTotal(total: BigDecimal, terms: List<BigDecimal>, decimalPlaces: Int = 2): CalcResult<SplitResult> {
        validate(terms)?.let { return CalcResult.Err(it) }
        if (total.signum() < 0) return errLocalized(
            ErrorKind.Domain, "The total must not be negative", EngineErrorKeysAlgebra.RATIO_TOTAL_NOT_NEGATIVE,
        )
        if (decimalPlaces < 0 || decimalPlaces > 12) {
            return errLocalized(
            ErrorKind.InvalidInput, "Decimal places must be between 0 and 12",
            EngineErrorKeysAlgebra.COMMON_DECIMAL_PLACES_OUT_OF_RANGE,
        )
        }
        val sum = terms.fold(BigDecimal.ZERO) { acc, value -> acc.add(value) }
        val exactShares = terms.map { total.multiply(it).divide(sum, ALG_CTX) }
        val unit = BigDecimal.ONE.movePointLeft(decimalPlaces)
        val floored = exactShares.map { it.setScale(decimalPlaces, RoundingMode.DOWN) }
        var remainder = total.subtract(floored.fold(BigDecimal.ZERO) { acc, value -> acc.add(value) })
        val exactDivision = remainder.signum() == 0
        val shares = floored.toMutableList()
        val distributed = remainder
        val order = exactShares.indices.sortedByDescending { exactShares[it].subtract(floored[it]) }
        var cursor = 0
        while (remainder.compareTo(unit) >= 0 && shares.isNotEmpty()) {
            val index = order[cursor % order.size]
            shares[index] = shares[index].add(unit)
            remainder = remainder.subtract(unit)
            cursor++
            if (cursor > 100_000) break
        }
        val steps = buildList {
            add("Sum of the ratio terms: ${terms.joinToString(" + ") { plain(it) }} = ${plain(sum)}")
            terms.forEachIndexed { index, term ->
                add(
                    "Share ${index + 1} = ${plain(total)} × ${plain(term)} ÷ ${plain(sum)} = " +
                        "${plain(roundForText(exactShares[index]))}",
                )
            }
            if (!exactDivision) {
                // 03-5: the amount actually handed out is what the loop added.
                // Any sub-unit residue (remainder < unit) cannot be represented
                // at this precision and stays unallocated.
                val handedOut = distributed.subtract(remainder)
                if (handedOut.signum() == 0) {
                    add(
                        "Round each share down to $decimalPlaces decimal place(s); the " +
                            "${plain(roundForText(distributed))} leftover is smaller than one ${plain(unit)} unit, " +
                            "so nothing can be handed out at this precision and it stays unallocated",
                    )
                } else if (remainder.signum() == 0) {
                    add(
                        "Round each share down to $decimalPlaces decimal place(s) and hand out the " +
                            "${plain(roundForText(distributed))} leftover one ${plain(unit)} at a time",
                    )
                } else {
                    add(
                        "Round each share down to $decimalPlaces decimal place(s) and hand out " +
                            "${plain(roundForText(handedOut))} of the ${plain(roundForText(distributed))} leftover " +
                            "one ${plain(unit)} at a time; the remaining ${plain(roundForText(remainder))} is smaller " +
                            "than one unit and stays unallocated",
                    )
                }
            }
            add("Shares: ${shares.joinToString(" + ") { plain(it) }}")
        }
        return ok(
            SplitResult(
                total = total,
                terms = simplify(terms).valueOrNull()?.terms ?: emptyList(),
                shares = shares,
                decimalPlaces = decimalPlaces,
                exactDivision = exactDivision,
                remainderDistributed = if (exactDivision) BigDecimal.ZERO else distributed.subtract(remainder),
                unallocatedRemainder = remainder,
                steps = steps,
            ),
        )
    }

    // ----------------------------------------------------------- unknown part

    /** Finds one term of a ratio split from another share: value = known × term ÷ knownTerm. */
    fun unknownPart(
        terms: List<BigDecimal>,
        knownIndex: Int,
        knownValue: BigDecimal,
        unknownIndex: Int,
    ): CalcResult<UnknownPartResult> {
        validate(terms)?.let { return CalcResult.Err(it) }
        if (knownIndex !in terms.indices || unknownIndex !in terms.indices) {
            return errLocalized(
            ErrorKind.InvalidInput, "Term numbers must be between 1 and ${terms.size}",
            EngineErrorKeysAlgebra.RATIO_TERM_NUMBERS_OUT_OF_RANGE, terms.size,
        )
        }
        if (knownIndex == unknownIndex) {
            return errLocalized(
            ErrorKind.InvalidInput, "Choose two different terms", EngineErrorKeysAlgebra.RATIO_CHOOSE_TWO_DIFFERENT_TERMS,
        )
        }
        if (knownValue.signum() <= 0) {
            return errLocalized(
            ErrorKind.Domain, "The known share must be greater than zero",
            EngineErrorKeysAlgebra.RATIO_KNOWN_SHARE_POSITIVE,
        )
        }
        val unit = knownValue.divide(terms[knownIndex], ALG_CTX)
        val value = terms[unknownIndex].multiply(unit, ALG_CTX)
        val steps = buildList {
            add("Ratio: ${terms.joinToString(" : ") { plain(it) }}")
            add("One ratio unit = ${plain(knownValue)} ÷ ${plain(terms[knownIndex])} = ${plain(roundForText(unit))}")
            add("Term ${unknownIndex + 1} = ${plain(terms[unknownIndex])} × ${plain(roundForText(unit))} = ${plain(roundForText(value))}")
        }
        val verification =
            "${plain(roundForText(knownValue))} : ${plain(roundForText(value))} keeps the ratio " +
                "${terms.joinToString(" : ") { plain(it) }}"
        return ok(
            UnknownPartResult(terms, knownIndex, unknownIndex, knownValue, unit, value, steps, verification),
        )
    }

    // ---------------------------------------------------------------- combine

    /**
     * Chains two ratios through their linking term: `a:b` and `b:c` become
     * `a:b:c`. The linking term must represent the same quantity, so both
     * ratios are rescaled to the least common multiple of the two linking
     * terms before merging.
     */
    fun combine(first: List<BigDecimal>, second: List<BigDecimal>): CalcResult<CombineResult> {
        validate(first)?.let { return CalcResult.Err(it) }
        validate(second)?.let { return CalcResult.Err(it) }
        val left = simplify(first).valueOrNull() ?: return errLocalized(
            ErrorKind.InvalidInput, "Could not simplify the first ratio",
            EngineErrorKeysAlgebra.RATIO_COULD_NOT_SIMPLIFY_FIRST,
        )
        val right = simplify(second).valueOrNull() ?: return errLocalized(
            ErrorKind.InvalidInput, "Could not simplify the second ratio",
            EngineErrorKeysAlgebra.RATIO_COULD_NOT_SIMPLIFY_SECOND,
        )
        val link = left.terms.last().gcd(right.terms.first()).let { gcd ->
            left.terms.last().divide(gcd).multiply(right.terms.first())
        }
        val leftScaled = left.terms.map { it.multiply(link).divide(left.terms.last()) }
        val rightScaled = right.terms.map { it.multiply(link).divide(right.terms.first()) }
        val merged = leftScaled + rightScaled.drop(1)
        val common = merged.reduce { acc, value -> acc.gcd(value) }
        val terms = merged.map { it.divide(common) }
        val steps = buildList {
            add("Simplify both ratios: ${left.text} and ${right.text}")
            add("The linking terms are ${left.terms.last()} and ${right.terms.first()}; their LCM is $link")
            add("Rescale: ${leftScaled.joinToString(" : ")} and ${rightScaled.joinToString(" : ")}")
            add("Merge through the common term: $link")
            if (common != BigInteger.ONE) add("Divide by the common divisor $common: ${terms.joinToString(" : ")}")
            add("Combined ratio: ${terms.joinToString(" : ")}")
        }
        return ok(CombineResult(left.terms, right.terms, leftScaled, rightScaled, terms, steps))
    }

    // ---------------------------------------------------------------- compare

    /**
     * Compares two-term ratios. The verdict is exact (cross multiplication);
     * [CompareResult.leftValue] and [CompareResult.rightValue] are decimal
     * quotients rounded to 12 significant digits just for display.
     */
    fun compare(first: List<BigDecimal>, second: List<BigDecimal>): CalcResult<CompareResult> {
        validate(first)?.let { return CalcResult.Err(it) }
        validate(second)?.let { return CalcResult.Err(it) }
        if (first.size != 2 || second.size != 2) {
            return errLocalized(
            ErrorKind.InvalidInput,
            "Comparison needs two-term ratios, for example 2 : 3 and 4 : 6",
            EngineErrorKeysAlgebra.RATIO_COMPARISON_NEEDS_TWO_TERMS,
        )
        }
        // Cross-multiply exactly. Parsed fraction terms such as 1/3 arrive
        // as rounded decimals, so each term is first recovered as a
        // rational when it is exactly the 34-digit rounding of one
        // (finding 03-2); otherwise its exact decimal rational is used.
        // Falls back to decimal cross-multiplication if a term cannot
        // be converted at all.
        val firstRats = listOfNotNull(ratForComparison(first[0]), ratForComparison(first[1]))
        val secondRats = listOfNotNull(ratForComparison(second[0]), ratForComparison(second[1]))
        val useRats = firstRats.size == 2 && secondRats.size == 2
        val leftProduct = first[0].multiply(second[1])
        val rightProduct = second[0].multiply(first[1])
        val leftProductRat = if (useRats) firstRats[0] * secondRats[1] else null
        val rightProductRat = if (useRats) secondRats[0] * firstRats[1] else null
        val relation = if (leftProductRat != null && rightProductRat != null) {
            when (leftProductRat.compareTo(rightProductRat)) {
                -1 -> RatioRelation.Less
                0 -> RatioRelation.Equal
                else -> RatioRelation.Greater
            }
        } else when (leftProduct.compareTo(rightProduct)) {
            -1 -> RatioRelation.Less
            0 -> RatioRelation.Equal
            else -> RatioRelation.Greater
        }
        val leftProductText = leftProductRat?.let { ratText(it) } ?: plain(leftProduct)
        val rightProductText = rightProductRat?.let { ratText(it) } ?: plain(rightProduct)
        val leftValue = first[0].divide(first[1], ALG_CTX)
        val rightValue = second[0].divide(second[1], ALG_CTX)
        val displayLeft = plain(roundForText(leftValue))
        val displayRight = plain(roundForText(rightValue))
        val verb = when (relation) {
            RatioRelation.Less -> "is smaller than"
            RatioRelation.Equal -> "equals"
            RatioRelation.Greater -> "is greater than"
        }
        val detail = "${first.joinToString(" : ") { plain(it) }} $verb " +
            "${second.joinToString(" : ") { plain(it) }}  ($displayLeft vs $displayRight)"
        val steps = buildList {
            add("Compare the values as fractions: ${plain(first[0])}/${plain(first[1])} and ${plain(second[0])}/${plain(second[1])}")
            add(
                "Cross multiply: ${plain(first[0])} × ${plain(second[1])} = $leftProductText and " +
                    "${plain(second[0])} × ${plain(first[1])} = $rightProductText",
            )
            add("The comparison is exact (no tolerance); the decimal values shown are rounded for display")
        }
        return ok(CompareResult(relation, leftValue, rightValue, detail, steps))
    }
}
