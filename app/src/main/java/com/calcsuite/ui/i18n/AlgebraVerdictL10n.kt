package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.algebra.PrimeEngine

/**
 * Recognises the engine's primality and proportion verdict sentences and
 * returns the stable explanation key plus the already-extracted numbers. The
 * canonical English stays in the engine; a sentence this mapper does not know
 * is rendered unchanged by the caller.
 */
object AlgebraVerdictL10n {

    private fun key(name: String, vararg args: Any): LocalizedText =
        LocalizedText(name, args.toList())

    fun primeVerdict(english: String?): LocalizedText? {
        if (english == null) return null
        if (english == "This number has more than ${PrimeEngine.MAX_PRIME_DIGITS} digits, " +
            "so its primality cannot be tested here"
        ) {
            return key("explain_algebra_prime_verdict_digit_limit", PrimeEngine.MAX_PRIME_DIGITS)
        }
        when (english) {
            "Negative numbers are not prime; a prime is greater than 1" ->
                return key("explain_algebra_prime_verdict_negative")
            "0 is not prime: every integer divides it" ->
                return key("explain_algebra_prime_verdict_zero")
            "1 is neither prime nor composite: a prime has exactly two divisors" ->
                return key("explain_algebra_prime_verdict_one")
        }
        Regex("""^(\d+) is prime$""").matchEntire(english)?.let {
            return key("explain_algebra_prime_verdict_prime", it.groupValues[1])
        }
        Regex("""^(\d+) is composite: it is divisible by (\d+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_prime_verdict_composite_divisor",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^(\d+) is composite: (\d+) is a Miller-Rabin witness against primality$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_prime_verdict_composite_witness",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^(\d+) is prime \(proven: the deterministic Miller-Rabin bases are exact below 3\.3 × 10\^24\)$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_prime_verdict_proven", it.groupValues[1])
            }
        Regex("""^(\d+) passed 40 Miller-Rabin rounds with fixed bases, so it is a strong probable prime — no known counterexample$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_prime_verdict_probable", it.groupValues[1])
            }
        return null
    }

    fun proportionVerification(english: String?): LocalizedText? {
        if (english == null) return null
        Regex("""^Both cross products are (.+) — the proportion holds exactly$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_proportion_verdict_exact", it.groupValues[1])
            }
        Regex("""^Both cross products agree at 34 significant digits \((.+) ≈ (.+)\)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_proportion_verdict_agree",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^Cross products differ: (.+) vs (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_proportion_verdict_differ", it.groupValues[1], it.groupValues[2])
        }
        return null
    }
}
