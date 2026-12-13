package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.math.BigInteger
import com.calcsuite.core.errLocalized
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra

enum class SelectionKind { Combination, Permutation }

data class SelectionResult(
    val kind: SelectionKind,
    val n: BigInteger,
    val r: BigInteger,
    val value: BigInteger,
    /** Formula with the numbers substituted. */
    val formula: String,
    val steps: List<String>,
    val note: String,
)

data class ProbabilityResult(
    val probability: BigDecimal,
    val formula: String,
    val steps: List<String>,
    val note: String,
) {
    /** 1 / probability when the probability is not zero. */
    val oneIn: BigDecimal?
        get() = if (probability.signum() > 0) BigDecimal.ONE.divide(probability, ALG_CTX) else null
}

/**
 * Exact combinatorics with [BigInteger] and probability helpers with
 * [BigDecimal].
 *
 * nCr and nPr use multiplicative products with exact interim divisions, so no
 * factorial of `n` is ever materialised and huge arguments stay fast.
 */
object CombinatoricsEngine {

    private val ZERO: BigInteger = BigInteger.ZERO
    private val ONE: BigInteger = BigInteger.ONE

    /** Iteration guard: min(r, n − r) and r may not exceed this. */
    const val MAX_ITERATIONS = 1_000_000

    /** Largest exact result accepted, in decimal digits, before printing it. */
    const val MAX_RESULT_DIGITS = 10_000

    /** Largest r whose factorial is expanded in the displayed working. */
    private const val MAX_FACTORIAL_DISPLAY = 20

    private const val LOG10_2 = 0.3010299956639812
    private const val DIGIT_MARGIN = 64.0

    /**
     * log10 of a BigInteger of any size, without rendering it as a decimal
     * string. Shifting off the top 53 bits keeps the estimate accurate even
     * when [value] is far too large for [BigInteger.toDouble].
     */
    private fun log10Approx(value: BigInteger): Double {
        val bits = value.bitLength()
        if (bits == 0) return 0.0
        if (bits <= 1000) return Math.log10(value.toDouble())
        val shift = bits - 53
        return Math.log10(value.shiftRight(shift).toDouble()) + shift * LOG10_2
    }

    /** Rejects a running result whose estimated size has passed the cap. */
    private fun tooManyDigits(log10: Double): Boolean =
        log10 + DIGIT_MARGIN > MAX_RESULT_DIGITS.toDouble()

    val CONCEPT_NOTE =
        "Combinations C(n, r) count selections where the order does not matter; " +
            "permutations P(n, r) = C(n, r) × r! count arrangements where the order does matter."

    // ------------------------------------------------------------ selections

    /** Number of ways to choose [r] items out of [n] when order does not matter. */
    fun nCr(n: BigInteger, r: BigInteger): CalcResult<BigInteger> {
        validate(n, r)?.let { return CalcResult.Err(it) }
        var k = r
        val complement = n.subtract(k)
        if (k > complement) k = complement
        if (k > BigInteger.valueOf(MAX_ITERATIONS.toLong())) {
            return errLocalized(ErrorKind.Unavailable, "The selection is too large to compute here", EngineErrorKeysAlgebra.COMBINATORICS_SELECTION_TOO_LARGE)
        }
        var result = ONE
        var index = ONE
        var log10 = 0.0
        val offset = n.subtract(k)
        while (index <= k) {
            val numerator = offset.add(index)
            log10 += log10Approx(numerator) - log10Approx(index)
            if (tooManyDigits(log10)) {
                return errLocalized(
                    ErrorKind.Unavailable,
                    "The exact selection has more than $MAX_RESULT_DIGITS digits, so it cannot be shown here",
                    EngineErrorKeysAlgebra.COMBINATORICS_EXACT_SELECTION_TOO_MANY_DIGITS,
                    MAX_RESULT_DIGITS,
                )
            }
            result = result.multiply(numerator).divide(index)
            index = index.add(ONE)
        }
        return ok(result)
    }

    /** Number of ways to arrange [r] items out of [n] when order matters. */
    fun nPr(n: BigInteger, r: BigInteger): CalcResult<BigInteger> {
        validate(n, r)?.let { return CalcResult.Err(it) }
        if (r > BigInteger.valueOf(MAX_ITERATIONS.toLong())) {
            return errLocalized(ErrorKind.Unavailable, "The arrangement is too large to compute here", EngineErrorKeysAlgebra.COMBINATORICS_ARRANGEMENT_TOO_LARGE)
        }
        var result = ONE
        var index = ZERO
        var log10 = 0.0
        while (index < r) {
            val factor = n.subtract(index)
            log10 += log10Approx(factor)
            if (tooManyDigits(log10)) {
                return errLocalized(
                    ErrorKind.Unavailable,
                    "The exact arrangement has more than $MAX_RESULT_DIGITS digits, so it cannot be shown here",
                    EngineErrorKeysAlgebra.COMBINATORICS_EXACT_ARRANGEMENT_TOO_MANY_DIGITS,
                    MAX_RESULT_DIGITS,
                )
            }
            result = result.multiply(factor)
            index = index.add(ONE)
        }
        return ok(result)
    }

    fun factorial(n: BigInteger): CalcResult<BigInteger> {
        if (n.signum() < 0) return errLocalized(ErrorKind.InvalidInput, "n must not be negative", EngineErrorKeysAlgebra.COMBINATORICS_N_NEGATIVE)
        if (n > BigInteger.valueOf(100_000L)) {
            return errLocalized(ErrorKind.Unavailable, "Factorials above 100 000! are too large for this tool", EngineErrorKeysAlgebra.COMBINATORICS_FACTORIAL_TOO_LARGE)
        }
        var result = ONE
        var index = BigInteger.valueOf(2L)
        while (index <= n) {
            result = result.multiply(index)
            index = index.add(ONE)
        }
        return ok(result)
    }

    /** nCr with a formula, an abbreviated multiplication trace and the theory note. */
    fun combinations(n: BigInteger, r: BigInteger): CalcResult<SelectionResult> {
        val computed = nCr(n, r)
        val exact = when (computed) {
            is CalcResult.Ok -> computed.value
            is CalcResult.Err -> return computed
        }
        val factors = enumerateFactors(n, r, descending = true)
        val formula = "C($n, $r) = ($factors) ÷ ${r}!"
        val steps = ArrayList<String>()
        steps.add("Set up the formula: C(n, r) = n × (n−1) × … × (n−r+1) ÷ r!")
        steps.add("Cancel both factorials: C($n, $r) = ($factors) ÷ (${countFactors(r)})")
        steps.add("Evaluate: ${plainFactorProduct(n, r, descending = true)} ÷ ${factorialValueText(r)} = $exact")
        steps.add("Order does not matter, so (a, b) is the same selection as (b, a)")
        return ok(
            SelectionResult(
                kind = SelectionKind.Combination,
                n = n,
                r = r,
                value = exact,
                formula = formula,
                steps = steps,
                note = CONCEPT_NOTE,
            ),
        )
    }

    /** nPr with a formula, an abbreviated multiplication trace and the theory note. */
    fun permutations(n: BigInteger, r: BigInteger): CalcResult<SelectionResult> {
        val computed = nPr(n, r)
        val exact = when (computed) {
            is CalcResult.Ok -> computed.value
            is CalcResult.Err -> return computed
        }
        val factors = enumerateFactors(n, r, descending = true)
        val steps = ArrayList<String>()
        steps.add("Set up the formula: P(n, r) = n × (n−1) × … × (n−r+1)")
        steps.add("Substitute: P($n, $r) = $factors")
        steps.add("Evaluate: ${plainFactorProduct(n, r, descending = true)} = $exact")
        steps.add("Order matters, so each selection can be arranged in r! = ${factorialValueText(r)} ways")
        return ok(
            SelectionResult(
                kind = SelectionKind.Permutation,
                n = n,
                r = r,
                value = exact,
                formula = "P($n, $r) = $factors",
                steps = steps,
                note = CONCEPT_NOTE,
            ),
        )
    }

    private fun validate(n: BigInteger, r: BigInteger): com.calcsuite.core.CalcError? {
        if (n.signum() < 0) return com.calcsuite.core.CalcError(
            ErrorKind.InvalidInput,
            "n must not be negative",
            EngineErrorMessage(EngineErrorKeysAlgebra.COMBINATORICS_N_NEGATIVE),
        )
        if (r.signum() < 0) return com.calcsuite.core.CalcError(
            ErrorKind.InvalidInput,
            "r must not be negative",
            EngineErrorMessage(EngineErrorKeysAlgebra.COMBINATORICS_R_NEGATIVE),
        )
        if (r > n) return com.calcsuite.core.CalcError(
            ErrorKind.InvalidInput,
            "r must not exceed n",
            EngineErrorMessage(EngineErrorKeysAlgebra.COMBINATORICS_R_EXCEEDS_N),
        )
        return null
    }

    private fun enumerateFactorCount(r: BigInteger): Int = r.min(BigInteger.valueOf(12L)).toInt()

    private fun enumerateFactors(n: BigInteger, r: BigInteger, descending: Boolean): String {
        val count = enumerateFactorCount(r)
        if (count == 0) return "1"
        val factors = ArrayList<String>(count)
        var index = 0
        while (index < count) {
            val value = if (descending) n.subtract(BigInteger.valueOf(index.toLong()))
            else n.subtract(r).add(ONE).add(BigInteger.valueOf(index.toLong()))
            factors.add(value.toString())
            index++
        }
        val body = factors.joinToString(" × ")
        return if (r > BigInteger.valueOf(count.toLong())) "$body × …" else body
    }

    private fun countFactors(r: BigInteger): String {
        val count = enumerateFactorCount(r)
        if (count == 0) return "1"
        val body = (1..count).joinToString(" × ")
        return if (r > BigInteger.valueOf(count.toLong())) "$body × …" else body
    }

    /**
     * Product of the numerator factors for the displayed working, as text.
     *
     * The exact value is computed separately by [nCr]/[nPr] using
     * `min(r, n − r)`; this helper only illustrates the formula. It therefore
     * materialises at most [enumerateFactorCount] factors (the same number the
     * formula shows) and abbreviates the rest, so a large `r` such as
     * C(10^12, 10^12 − 1) cannot turn a one-step calculation into a hang.
     */
    private fun plainFactorProduct(n: BigInteger, r: BigInteger, descending: Boolean): String {
        val count = enumerateFactorCount(r)
        var result = ONE
        var index = ZERO
        while (index < BigInteger.valueOf(count.toLong())) {
            val value = if (descending) n.subtract(index) else n.subtract(r).add(ONE).add(index)
            result = result.multiply(value)
            index = index.add(ONE)
        }
        return if (r > BigInteger.valueOf(count.toLong())) "$result × …" else result.toString()
    }

    /**
     * r! as shown in the working. Only small factorials are expanded: building
     * 100 000! just to print it would cost hundreds of thousands of growing
     * multiplications and a ~456 000-digit string, long after the answer was
     * known. Larger factorials stay symbolic.
     */
    private fun factorialValueText(r: BigInteger): String {
        if (r > BigInteger.valueOf(MAX_FACTORIAL_DISPLAY.toLong())) {
            return "$r! (not expanded)"
        }
        val factorial = factorial(r)
        return when (factorial) {
            is CalcResult.Ok -> factorial.value.toString()
            is CalcResult.Err -> "r!"
        }
    }

    // ----------------------------------------------------------- probability

    /**
     * Binomial probability of exactly [k] successes in [n] independent trials
     * with success probability [p]: C(n, k) · pᵏ · (1 − p)^(n−k).
     */
    fun probabilityOfExactlySuccesses(n: BigInteger, k: BigInteger, p: BigDecimal): CalcResult<ProbabilityResult> {
        if (n.signum() < 0) return errLocalized(ErrorKind.InvalidInput, "n must not be negative", EngineErrorKeysAlgebra.COMBINATORICS_N_NEGATIVE)
        if (k.signum() < 0) return errLocalized(ErrorKind.InvalidInput, "k must not be negative", EngineErrorKeysAlgebra.COMBINATORICS_K_NEGATIVE)
        if (k > n) return errLocalized(ErrorKind.InvalidInput, "k must not exceed n", EngineErrorKeysAlgebra.COMBINATORICS_K_EXCEEDS_N)
        if (p.signum() < 0 || p > BigDecimal.ONE) {
            return errLocalized(ErrorKind.Domain, "The probability must be between 0 and 1", EngineErrorKeysAlgebra.COMBINATORICS_PROBABILITY_OUT_OF_RANGE)
        }
        if (n > BigInteger.valueOf(100_000L)) {
            return errLocalized(ErrorKind.Unavailable, "n is too large for this probability calculation", EngineErrorKeysAlgebra.COMBINATORICS_N_TOO_LARGE_FOR_PROBABILITY)
        }
        val computed = nCr(n, k)
        val choices = when (computed) {
            is CalcResult.Ok -> computed.value
            // 03-9: the exact C(n, k) may exceed the digit cap while the
            // probability itself is an ordinary small number. Fall back to
            // the term-to-term recurrence instead of giving up.
            is CalcResult.Err -> return binomialByRecurrence(n, k, p)
        }
        val success = p.pow(k.toInt(), ALG_CTX)
        val failure = BigDecimal.ONE.subtract(p).pow(n.subtract(k).toInt(), ALG_CTX)
        val probability = BigDecimal(choices).multiply(success, ALG_CTX).multiply(failure, ALG_CTX)
        val steps = listOf(
            "Binomial model: $n independent trials, each succeeding with probability ${plain(p)}",
            "C($n, $k) = $choices arrangements of exactly $k successes",
            "p^k = ${plain(roundForText(success))} and (1 − p)^(n−k) = ${plain(roundForText(failure))}",
            "Probability = $choices × ${plain(roundForText(success))} × ${plain(roundForText(failure))} = " +
                plain(roundForText(probability, 20)),
        )
        return ok(
            ProbabilityResult(
                probability = probability,
                formula = "P(X = $k) = C($n, $k) · p^k · (1 − p)^(n − k)",
                steps = steps,
                note = "The binomial model assumes independent trials with a constant success probability p",
            ),
        )
    }

    /**
     * Binomial probability via the pmf recurrence
     * P(X = j + 1) = P(X = j) × (n − j) ÷ (j + 1) × p ÷ (1 − p), starting
     * from P(X = 0) = (1 − p)^n (03-9). Used only when the exact C(n, k)
     * exceeds the display cap; every step is rounded to [ALG_CTX], so the
     * accumulated relative error stays far below the displayed precision.
     */
    private fun binomialByRecurrence(n: BigInteger, k: BigInteger, p: BigDecimal): CalcResult<ProbabilityResult> {
        val trials = n.toInt()
        val successes = k.toInt()
        val probability = when {
            p.signum() == 0 -> if (successes == 0) BigDecimal.ONE else BigDecimal.ZERO
            p.compareTo(BigDecimal.ONE) == 0 -> if (successes == trials) BigDecimal.ONE else BigDecimal.ZERO
            else -> {
                val failure = BigDecimal.ONE.subtract(p)
                val odds = p.divide(failure, ALG_CTX)
                var term = failure.pow(trials, ALG_CTX)
                var j = 0
                while (j < successes) {
                    term = term
                        .multiply(BigDecimal.valueOf((trials - j).toLong()), ALG_CTX)
                        .divide(BigDecimal.valueOf((j + 1).toLong()), ALG_CTX)
                        .multiply(odds, ALG_CTX)
                    j++
                }
                term
            }
        }
        val steps = listOf(
            "Binomial model: $n independent trials, each succeeding with probability ${plain(p)}",
            "C($n, $k) has more than $MAX_RESULT_DIGITS digits, so it is not expanded; the probability " +
                "is built with the recurrence P(X = j + 1) = P(X = j) × (n − j) ÷ (j + 1) × p ÷ (1 − p), " +
                "starting from P(X = 0) = (1 − p)^n",
            "Probability = " + plain(roundForText(probability, 20)),
        )
        return ok(
            ProbabilityResult(
                probability = probability,
                formula = "P(X = $k) = C($n, $k) · p^k · (1 − p)^(n − k)",
                steps = steps,
                note = "The binomial model assumes independent trials with a constant success probability p",
            ),
        )
    }
    /**
     * Hypergeometric selection probability: exactly [exactFavorable] of the
     * [draws] drawn items are among the [favorable] special items of a
     * population of [total] — e.g. a lottery draw.
     */
    fun selectionProbability(
        total: BigInteger,
        favorable: BigInteger,
        draws: BigInteger,
        exactFavorable: BigInteger,
    ): CalcResult<ProbabilityResult> {
        if (total.signum() < 0) return errLocalized(ErrorKind.InvalidInput, "The population must not be negative", EngineErrorKeysAlgebra.COMBINATORICS_POPULATION_NEGATIVE)
        if (favorable.signum() < 0 || favorable > total) {
            return errLocalized(ErrorKind.InvalidInput, "The number of special items must be between 0 and the population", EngineErrorKeysAlgebra.COMBINATORICS_SPECIAL_ITEMS_OUT_OF_RANGE)
        }
        if (draws.signum() < 0 || draws > total) {
            return errLocalized(ErrorKind.InvalidInput, "The number of drawn items must be between 0 and the population", EngineErrorKeysAlgebra.COMBINATORICS_DRAWN_ITEMS_OUT_OF_RANGE)
        }
        if (exactFavorable.signum() < 0 || exactFavorable > draws || exactFavorable > favorable) {
            return errLocalized(ErrorKind.InvalidInput, "The matches must be between 0 and min(drawn, special)", EngineErrorKeysAlgebra.COMBINATORICS_MATCHES_OUT_OF_RANGE)
        }
        val failures = draws.subtract(exactFavorable)
        val missPool = total.subtract(favorable)
        val denominatorComputed = nCr(total, draws)
        val denominator = when (denominatorComputed) {
            is CalcResult.Ok -> denominatorComputed.value
            is CalcResult.Err -> return denominatorComputed
        }
        val hitsComputed = nCr(favorable, exactFavorable)
        val hits = when (hitsComputed) {
            is CalcResult.Ok -> hitsComputed.value
            is CalcResult.Err -> return hitsComputed
        }
        val missesComputed = if (failures > missPool) ok(ZERO) else nCr(missPool, failures)
        val misses = when (missesComputed) {
            is CalcResult.Ok -> missesComputed.value
            is CalcResult.Err -> return missesComputed
        }
        val numerator = hits.multiply(misses)
        val probability = BigDecimal(numerator).divide(BigDecimal(denominator), ALG_CTX)
        // 03-6: when more non-special items are needed than exist, the
        // outcome is impossible. C(missPool, failures) would have r > n, so
        // the working must say so instead of printing it.
        val impossible = failures > missPool
        val steps = if (impossible) {
            listOf(
                "Exact matches: $exactFavorable of $draws drawn items are among the $favorable special items",
                "Favourable selections: drawing $failures non-special items is impossible because only " +
                    "$missPool non-special items exist, so there are 0 such selections",
                "All selections: C($total, $draws) = $denominator",
                "Probability = 0 ÷ $denominator = " + plain(roundForText(probability, 20)),
            )
        } else {
            listOf(
                "Exact matches: $exactFavorable of $draws drawn items are among the $favorable special items",
                "Favourable selections: C($favorable, $exactFavorable) × C($missPool, $failures) = " +
                    "$hits × $misses = $numerator",
                "All selections: C($total, $draws) = $denominator",
                "Probability = $numerator ÷ $denominator = " + plain(roundForText(probability, 20)),
            )
        }
        return ok(
            ProbabilityResult(
                probability = probability,
                formula = if (impossible) {
                    "P = 0 (drawing $failures non-special items from only $missPool is impossible)"
                } else {
                    "P = C($favorable, $exactFavorable) · C(${total.subtract(favorable)}, $failures) ÷ C($total, $draws)"
                },
                steps = steps,
                note = "Every subset of $draws items is equally likely; drawing is without replacement (hypergeometric)",
            ),
        )
    }
}
