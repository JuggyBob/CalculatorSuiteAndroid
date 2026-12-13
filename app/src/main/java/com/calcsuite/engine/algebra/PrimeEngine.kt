package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.ok
import java.math.BigInteger
import com.calcsuite.core.errLocalized
import com.calcsuite.ui.i18n.EngineErrorKeysAlgebra

/** Result of a primality test; [proven] distinguishes a proof from a probable prime. */
data class PrimeCheck(
    val n: BigInteger,
    val isPrime: Boolean,
    val proven: Boolean,
    val explanation: String,
)

data class PrimeFactor(val prime: BigInteger, val exponent: Int)

data class Factorization(
    val n: BigInteger,
    val factors: List<PrimeFactor>,
) {
    /** e.g. `360 = 2^3 × 3^2 × 5`; `1` has no prime factors. */
    val text: String
        get() {
            val body = if (factors.isEmpty()) "1" else factors.joinToString(" × ") { factor ->
                if (factor.exponent == 1) factor.prime.toString()
                else "${factor.prime}^${factor.exponent}"
            }
            return if (factors.isEmpty()) "1 (no prime factors)" else "$n = $body"
        }
}

/**
 * Primality testing, factorization and nearest primes for arbitrary integers.
 *
 * - Below 3 317 044 064 679 887 385 961 981 the Miller-Rabin bases
 *   2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37 give a **proof**.
 * - Above that bound 40 fixed bases are used: the answer is a strong
 *   probable prime (no known counterexample, but not a proof).
 * - Factorization uses trial division by primes up to 1000, then Pollard's
 *   rho with Miller-Rabin tests.
 */
object PrimeEngine {

    private val ZERO: BigInteger = BigInteger.ZERO
    private val ONE: BigInteger = BigInteger.ONE
    private val TWO: BigInteger = BigInteger.valueOf(2L)
    private val THREE: BigInteger = BigInteger.valueOf(3L)

    /** Numbers with more digits than this are only tested, never factored. */
    const val MAX_FACTOR_DIGITS = 27

    /**
     * Numbers with more digits than this are not tested at all: above the
     * deterministic bound each candidate costs 40 Miller-Rabin modular
     * exponentiations, and the neighbour searches run this on every candidate.
     */
    const val MAX_PRIME_DIGITS = 40
    private val MAX_PRIME_VALUE: BigInteger = BigInteger.TEN.pow(MAX_PRIME_DIGITS).subtract(ONE)

    private fun exceedsPrimeLimit(n: BigInteger): Boolean = n.abs() > MAX_PRIME_VALUE

    /** Bounds on Pollard's rho so a stubborn semiprime cannot hang the tool. */
    private const val RHO_ITERATIONS_PER_BASE = 250_000
    private const val RHO_BASE_ATTEMPTS = 16

    private val SMALL_PRIMES: List<BigInteger> = run {
        val limit = 1000
        val composite = BooleanArray(limit + 1)
        val primes = ArrayList<BigInteger>()
        var i = 2
        while (i <= limit) {
            if (!composite[i]) {
                primes.add(BigInteger.valueOf(i.toLong()))
                var j = i * i
                while (j <= limit) {
                    composite[j] = true
                    j += i
                }
            }
            i++
        }
        primes
    }

    private val DETERMINISTIC_LIMIT: BigInteger = BigInteger("3317044064679887385961981")

    private val DETERMINISTIC_BASES: List<BigInteger> =
        listOf(2L, 3L, 5L, 7L, 11L, 13L, 17L, 19L, 23L, 29L, 31L, 37L).map { BigInteger.valueOf(it) }

    private val PROBABLE_BASES: List<BigInteger> = run {
        val bases = ArrayList<BigInteger>()
        var candidate = BigInteger.valueOf(2L)
        while (bases.size < 40) {
            if (isProbablePrime(candidate, 12, DETERMINISTIC_BASES) {}) bases.add(candidate)
            candidate = candidate.add(ONE)
        }
        bases
    }

    // ------------------------------------------------------------- primality

    fun isPrime(n: BigInteger, checkCancelled: () -> Unit = {}): PrimeCheck {
        if (exceedsPrimeLimit(n)) {
            return PrimeCheck(
                n = n,
                isPrime = false,
                proven = false,
                explanation = "This number has more than $MAX_PRIME_DIGITS digits, so its primality cannot be tested here",
            )
        }
        if (n < TWO) {
            val explanation = when {
                n.signum() < 0 -> "Negative numbers are not prime; a prime is greater than 1"
                n.signum() == 0 -> "0 is not prime: every integer divides it"
                else -> "1 is neither prime nor composite: a prime has exactly two divisors"
            }
            return PrimeCheck(n = n, isPrime = false, proven = true, explanation = explanation)
        }
        for (prime in SMALL_PRIMES) {
            checkCancelled()
            if (n == prime) return PrimeCheck(n = n, isPrime = true, proven = true, explanation = "$n is prime")
            if (n.mod(prime).signum() == 0) {
                return PrimeCheck(
                    n = n,
                    isPrime = false,
                    proven = true,
                    explanation = "$n is composite: it is divisible by $prime",
                )
            }
        }
        val deterministic = n < DETERMINISTIC_LIMIT
        val bases = if (deterministic) DETERMINISTIC_BASES else PROBABLE_BASES
        for (base in bases) {
            checkCancelled()
            if (base >= n) continue
            if (!isProbablePrime(n, 1, listOf(base), checkCancelled)) {
                return PrimeCheck(
                    n = n,
                    isPrime = false,
                    proven = true,
                    explanation = "$n is composite: $base is a Miller-Rabin witness against primality",
                )
            }
        }
        return if (deterministic) {
            PrimeCheck(
                n = n,
                isPrime = true,
                proven = true,
                explanation = "$n is prime (proven: the deterministic Miller-Rabin bases are exact below 3.3 × 10^24)",
            )
        } else {
            PrimeCheck(
                n = n,
                isPrime = true,
                proven = false,
                explanation = "$n passed 40 Miller-Rabin rounds with fixed bases, so it is a strong probable prime — no known counterexample",
            )
        }
    }

    /**
     * [isPrime] with an explicit [ErrorKind.Unavailable] for inputs beyond the
     * digit cap, for callers that need the shared result shape.
     */
    fun isPrimeResult(n: BigInteger, checkCancelled: () -> Unit = {}): CalcResult<PrimeCheck> {
        if (exceedsPrimeLimit(n)) {
            return errLocalized(
                ErrorKind.Unavailable,
                "Primality testing is limited to $MAX_PRIME_DIGITS-digit numbers",
                EngineErrorKeysAlgebra.PRIME_PRIMALITY_DIGIT_LIMIT,
                MAX_PRIME_DIGITS,
            )
        }
        return ok(isPrime(n, checkCancelled))
    }

    private fun isProbablePrime(
        n: BigInteger,
        rounds: Int,
        bases: List<BigInteger>,
        checkCancelled: () -> Unit,
    ): Boolean {
        if (n < TWO) return false
        if (n == TWO || n == THREE) return true
        if (n.mod(TWO).signum() == 0) return false
        for (base in bases.take(rounds)) {
            checkCancelled()
            if (base >= n) continue
            if (!passesMillerRabin(n, base, checkCancelled)) return false
        }
        return true
    }

    private fun passesMillerRabin(
        n: BigInteger,
        base: BigInteger,
        checkCancelled: () -> Unit,
    ): Boolean {
        var d = n.subtract(ONE)
        var power = 0
        while (!d.testBit(0)) {
            d = d.shiftRight(1)
            power++
        }
        var x = base.modPow(d, n)
        if (x == ONE || x == n.subtract(ONE)) return true
        repeat(power - 1) {
            checkCancelled()
            x = x.multiply(x).mod(n)
            if (x == n.subtract(ONE)) return true
        }
        return false
    }

    // ---------------------------------------------------------- factorization

    /** Prime factors of [n] with multiplicity, sorted ascending. `1` has none. */
    fun factorize(n: BigInteger, checkCancelled: () -> Unit = {}): CalcResult<List<BigInteger>> {
        if (n.signum() < 0) return errLocalized(
            ErrorKind.InvalidInput, "Enter a positive integer to factor", EngineErrorKeysAlgebra.PRIME_ENTER_POSITIVE_INTEGER,
        )
        if (n.signum() == 0) return errLocalized(
            ErrorKind.Domain,
            "0 has no prime factorization: every prime divides it",
            EngineErrorKeysAlgebra.PRIME_ZERO_NO_FACTORIZATION,
        )
        if (n == ONE) return ok(emptyList())
        checkCancelled()
        if (n.toString().length > MAX_FACTOR_DIGITS) {
            // 03-10: above the deterministic Miller-Rabin bound a pass is
            // only a strong probable prime. Returning [n] would present it
            // as a proven prime factor, indistinguishable from a proven
            // prime below the bound, so only proven primes are factored here.
            val primality = isPrime(n, checkCancelled)
            if (primality.isPrime && primality.proven) return ok(listOf(n))
            if (primality.isPrime) {
                return err(
                    ErrorKind.Unavailable,
                    "This number is a strong probable prime, not a proven prime, so it cannot be given as an exact factor",
                )
            }
            val (message, key) = if (exceedsPrimeLimit(n)) {
                "This number is too large to factor or test primality here" to
                    EngineErrorKeysAlgebra.PRIME_TOO_LARGE_TO_FACTOR_OR_TEST
            } else {
                "This number is too large to factor quickly; primality can still be tested" to
                    EngineErrorKeysAlgebra.PRIME_TOO_LARGE_TO_FACTOR_QUICKLY
            }
            return errLocalized(ErrorKind.Unavailable, message, key)
        }
        val factors = ArrayList<BigInteger>()
        if (!factorInto(n, factors, checkCancelled)) {
            return errLocalized(
                ErrorKind.Unavailable,
                "This number could not be factored quickly; primality can still be tested",
                EngineErrorKeysAlgebra.PRIME_COULD_NOT_FACTOR_QUICKLY,
            )
        }
        factors.sort()
        var product = ONE
        for (factor in factors) {
            checkCancelled()
            product = product.multiply(factor)
        }
        if (product != n) {
            return errLocalized(
            ErrorKind.Undefined,
            "Internal factorization check failed; no result was produced",
            EngineErrorKeysAlgebra.PRIME_INTERNAL_CHECK_FAILED,
        )
        }
        // 03-10 (same reasoning as the >27-digit branch above): a factor at
        // or above the deterministic bound was accepted by Miller-Rabin as
        // a strong probable prime only. Presenting it as an exact prime
        // factor would overclaim, so refuse instead.
        if (factors.any { it >= DETERMINISTIC_LIMIT && !isPrime(it, checkCancelled).proven }) {
            return err(
                ErrorKind.Unavailable,
                "A factor of this number is a strong probable prime, not a proven prime, so the factorization cannot be given as exact",
            )
        }
        return ok(factors)
    }

    /** [factorize] grouped into prime powers for display. */
    fun factorizeDetailed(n: BigInteger, checkCancelled: () -> Unit = {}): CalcResult<Factorization> {
        val list = factorize(n, checkCancelled)
        return when (list) {
            is CalcResult.Err -> list
            is CalcResult.Ok -> {
                val grouped = LinkedHashMap<BigInteger, Int>()
                for (factor in list.value) grouped[factor] = (grouped[factor] ?: 0) + 1
                ok(Factorization(n, grouped.map { PrimeFactor(it.key, it.value) }))
            }
        }
    }

    /** Factorization of several numbers at once (used by the GCF & LCM tool). */
    fun factorizeAll(
        values: List<BigInteger>,
        checkCancelled: () -> Unit = {},
    ): CalcResult<List<Factorization>> {
        val out = ArrayList<Factorization>(values.size)
        for (value in values) {
            checkCancelled()
            when (val factorization = factorizeDetailed(value, checkCancelled)) {
                is CalcResult.Ok -> out.add(factorization.value)
                is CalcResult.Err -> return factorization
            }
        }
        return ok(out)
    }

    /** Returns false when Pollard's rho gives up, so callers never hang. */
    private fun factorInto(
        n: BigInteger,
        out: MutableList<BigInteger>,
        checkCancelled: () -> Unit,
    ): Boolean {
        checkCancelled()
        if (n == ONE) return true
        if (isPrime(n, checkCancelled).isPrime) {
            out.add(n)
            return true
        }
        var remaining = n
        for (prime in SMALL_PRIMES) {
            checkCancelled()
            while (remaining.mod(prime).signum() == 0) {
                out.add(prime)
                remaining = remaining.divide(prime)
            }
            if (remaining == ONE) return true
        }
        if (remaining == ONE) return true
        if (isPrime(remaining, checkCancelled).isPrime) {
            out.add(remaining)
            return true
        }
        val divisor = pollardRho(remaining, checkCancelled) ?: return false
        return factorInto(divisor, out, checkCancelled) &&
            factorInto(remaining.divide(divisor), out, checkCancelled)
    }

    /**
     * Pollard's rho with Floyd cycle detection; deterministic c = 1, 2, 3, …
     * Returns null when no factor was found within the bounded effort.
     */
    private fun pollardRho(n: BigInteger, checkCancelled: () -> Unit): BigInteger? {
        if (n.mod(TWO).signum() == 0) return TWO
        if (n.mod(THREE).signum() == 0) return THREE
        var c = ONE
        repeat(RHO_BASE_ATTEMPTS) {
            checkCancelled()
            var x = TWO
            var y = TWO
            var divisor = ONE
            var iterations = 0
            while (divisor == ONE && iterations < RHO_ITERATIONS_PER_BASE) {
                checkCancelled()
                x = x.multiply(x).add(c).mod(n)
                y = y.multiply(y).add(c).mod(n)
                y = y.multiply(y).add(c).mod(n)
                divisor = x.subtract(y).abs().gcd(n)
                iterations++
            }
            if (divisor != ONE && divisor != n) return divisor
            c = c.add(ONE)
        }
        return null
    }

    // ------------------------------------------------------------- neighbours

    /** Smallest prime strictly greater than [n]. */
    fun nextPrime(n: BigInteger, checkCancelled: () -> Unit = {}): CalcResult<BigInteger> {
        if (exceedsPrimeLimit(n)) {
            return errLocalized(
                ErrorKind.Unavailable,
                "Prime search is limited to $MAX_PRIME_DIGITS-digit numbers",
                EngineErrorKeysAlgebra.PRIME_SEARCH_DIGIT_LIMIT,
                MAX_PRIME_DIGITS,
            )
        }
        var candidate = n.add(ONE)
        if (candidate <= TWO) return ok(TWO)
        if (!candidate.testBit(0)) candidate = candidate.add(ONE)
        while (candidate <= MAX_PRIME_VALUE) {
            checkCancelled()
            if (isPrime(candidate, checkCancelled).isPrime) return ok(candidate)
            candidate = candidate.add(TWO)
        }
        return errLocalized(
            ErrorKind.Unavailable,
            "The next prime is beyond the $MAX_PRIME_DIGITS-digit search limit",
            EngineErrorKeysAlgebra.PRIME_NEXT_BEYOND_LIMIT,
            MAX_PRIME_DIGITS,
        )
    }

    /** Largest prime strictly smaller than [n], or null when n ≤ 2. */
    fun previousPrime(n: BigInteger, checkCancelled: () -> Unit = {}): BigInteger? {
        if (exceedsPrimeLimit(n) || n <= TWO) return null
        var candidate = n.subtract(ONE)
        if (candidate == TWO) return TWO
        if (!candidate.testBit(0)) candidate = candidate.subtract(ONE)
        while (candidate >= TWO) {
            checkCancelled()
            if (isPrime(candidate, checkCancelled).isPrime) return candidate
            candidate = candidate.subtract(TWO)
        }
        return null
    }

    /** [previousPrime] with an explicit [ErrorKind.Unavailable] beyond the cap. */
    fun previousPrimeResult(n: BigInteger, checkCancelled: () -> Unit = {}): CalcResult<BigInteger?> {
        if (exceedsPrimeLimit(n)) {
            return errLocalized(
                ErrorKind.Unavailable,
                "Prime search is limited to $MAX_PRIME_DIGITS-digit numbers",
                EngineErrorKeysAlgebra.PRIME_SEARCH_DIGIT_LIMIT,
                MAX_PRIME_DIGITS,
            )
        }
        return ok(previousPrime(n, checkCancelled))
    }
}
