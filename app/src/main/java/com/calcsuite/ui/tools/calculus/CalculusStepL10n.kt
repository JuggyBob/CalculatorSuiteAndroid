package com.calcsuite.ui.tools.calculus

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure recogniser for the canonical English working emitted by the eight
 * Calculus panels. Math expressions, intervals, numbers and symbols are opaque
 * positional arguments; an unknown sentence keeps the engine's English text.
 */
object CalculusStepL10n {
    private fun key(name: String, vararg args: Any): LocalizedText =
        LocalizedText("explain_calculus_work_$name", args.toList())

    private val integralDefiniteRange =
        Regex("""^∫ from (\S+) to (\S+) of (.+) d(\S+)$""")
    private val antiderivativeRelation =
        Regex("""^An antiderivative F satisfies F'\((\S+)\) = (.+)\.$""")
    private val indefiniteRange =
        Regex("""^∫ (.+) d(\S+) = (.+) \+ C$""")
    private val noElementary =
        Regex("""^(.+) has no elementary antiderivative\.$""")

    private val limitContinuous =
        Regex("""^The function is continuous at the point, so lim = f\((.+)\) = (.+)$""")
    private val limitResult =
        Regex("""^lim\((\S+) → (\S+)\) = (.+)$""")

    private val seriesRange =
        Regex("""^∑ from (\S+) to (\S+) of (.+)$""")
    private val geometricRange =
        Regex("""^∑ from (\S+) to (\S+) of r\^(\S+) with r = (.+)$""")
    private val geometricRule =
        Regex("""^Geometric series converges when \|r\| < 1; here \|r\| = (.+)\.$""")
    private val sampledTerms =
        Regex("""^Terms: (.+), … , (.+)$""")
    private val partialSum =
        Regex("""^Partial sum = (.+)$""")
    private val exactSum =
        Regex("""^Exact sum = \(r\^(\S+) − r\^(\S+)\) ÷ \(1 − r\) = (.+)$""")

    private val taylorExpansion =
        Regex("""^Maclaurin/Taylor expansion of (.+) about (\S+) = (\S+)$""")
    private val taylorConstant =
        Regex("""^f\(a\) = (.+)$""")
    private val taylorCoefficient =
        Regex("""^\(f\^(\d+) / (\d+)!\) = (.+?)  →  (.+)$""")
    private val taylorUndefined =
        Regex("""^The (\d+)-th derivative is undefined at the centre\.$""")

    private val sumEvaluated =
        Regex("""^Evaluated (\d+) terms → (.+)$""")
    private val productRange =
        Regex("""^∏ from (\S+) to (\S+) of (.+)$""")
    private val productEvaluated =
        Regex("""^Evaluated (\d+) factors → (.+)$""")

    private val rootsScanned =
        Regex("""^Scanned \[(.+), (.+)\] for sign changes of (.+) = 0\.$""")
    private val rootsFound =
        Regex("""^Found (\d+) root\(s\)\.$""")
    private val rootsNoneResolution =
        Regex("""^No root was found in this interval at a scan resolution of (\S+) \u2014 try a wider range, or a narrower interval around a suspected tangent root\.$""")
    private val rootsZeroSegment =
        Regex("""^(.+) is zero at every sampled point between (\S+) and (\S+) \(identically zero there\), so it is reported by those endpoints, not once per sample\.$""")

    private val extremaDerivative =
        Regex("""^Differentiate: f'\(x\) = (.+)\.$""")
    private val extremaStationary =
        Regex("""^Stationary points satisfy f'\(x\) = 0 inside \[(.+), (.+)\]\.$""")
    private val extremaFound =
        Regex("""^Found (\d+) stationary point\(s\)\.$""")
    private val extremaFoundEndpoints =
        Regex("""^Found (\d+) point\(s\), including endpoint extrema\.$""")

    fun step(english: String): LocalizedText? {
        when (english) {
            "The limits are equal, so the area under the curve is zero." ->
                return key("integral_equal_limits")
            "The interval is integrated numerically with adaptive Simpson refinement." ->
                return key("integral_adaptive_simpson")
            "The refinement depth limit was reached before the error target was met; " +
                "this value is an estimate only." -> return key("integral_refinement_limit")
            "The refinement met the error target." -> return key("integral_refinement_met")
            "Differentiate the result to check it." -> return key("integral_differentiate_check")
            "Use Definite integral for a numerical value over an interval." ->
                return key("integral_use_definite")

            "Direct substitution gives 0/0 or an undefined value, so the limit is taken " +
                "numerically from both sides." -> return key("limit_numeric_both")
            "Direct substitution gives 0/0 or an undefined value, so the limit is taken " +
                "numerically from the right." -> return key("limit_numeric_right")
            "Direct substitution gives 0/0 or an undefined value, so the limit is taken " +
                "numerically from the left." -> return key("limit_numeric_left")
            "Direct substitution is undefined, so the limit is taken from multiple " +
                "nearby scales from both sides." -> return key("limit_numeric_scales")
            "Evaluated at x = ±10⁶, ±10⁷, … to observe the behaviour at infinity." ->
                return key("limit_infinity_sample")
            "Evaluated at several separated magnitudes of x to test convergence, " +
                "growth and oscillation." -> return key("limit_infinity_scales")

            "A p-series converges exactly when its exponent is less than −1." ->
                return key("series_p_rule")
            "A necessary condition for convergence is that the terms approach 0." ->
                return key("series_necessary_condition")
            "The terms could not be evaluated" -> return key("series_terms_unreadable")
            "The ratio test shows the terms do not shrink, so the sum has no finite value." ->
                return key("series_ratio_test_diverges")

            "The result is exact (constant term)." -> return key("sum_exact")
            "The result is a numerical accumulation." -> return key("sum_numerical")

            "Each bracket is refined by bisection." -> return key("roots_bisection")
            "Each bracket is refined by bisection, and a candidate is only kept when the function is actually near zero there \u2014 a pole that merely changes sign is not a root." ->
                return key("roots_verified")
            "Tangent roots (where the graph touches zero without crossing) and roots on a domain edge are looked for separately." ->
                return key("roots_tangent")
            "Convergence of the infinite series was not determined." ->
                return key("series_convergence_unknown")
            "No root was found in this interval — try a wider range." -> return key("roots_none")

            "Each is classified with the second derivative f''(x)." ->
                return key("extrema_second_derivative")
            "Each is classified with f''(x); when that is zero, higher derivatives " +
                "and the sign change of f'(x) are checked." ->
                return key("extrema_classification_detail")
            "No stationary point was found in this interval." -> return key("extrema_none")
            "The interval endpoints are also tested and reported when they give the largest or smallest value found." ->
                return key("extrema_endpoints_tested")
        }

        integralDefiniteRange.matchEntire(english)?.let {
            return key(
                "integral_definite_range",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        antiderivativeRelation.matchEntire(english)?.let {
            return key("integral_antiderivative_relation", it.groupValues[1], it.groupValues[2])
        }
        indefiniteRange.matchEntire(english)?.let {
            return key(
                "integral_indefinite_range",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        noElementary.matchEntire(english)?.let {
            return key("integral_no_elementary", it.groupValues[1])
        }
        Regex("""^Result ≈ (.+)$""").matchEntire(english)?.let {
            return key("integral_result_approx", it.groupValues[1])
        }

        limitContinuous.matchEntire(english)?.let {
            return key("limit_continuous", it.groupValues[1], it.groupValues[2])
        }
        limitResult.matchEntire(english)?.let {
            val verdict = it.groupValues[3]
            return if (verdict == "does not exist") {
                key("limit_result_does_not_exist", it.groupValues[1], it.groupValues[2])
            } else {
                key("limit_result", it.groupValues[1], it.groupValues[2], verdict)
            }
        }

        // The geometric sentence also has the general summation-range shape.
        geometricRange.matchEntire(english)?.let {
            return key(
                "series_geometric_range",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        seriesRange.matchEntire(english)?.let {
            return key("series_range", it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        geometricRule.matchEntire(english)?.let {
            return key("series_geometric_rule", it.groupValues[1])
        }
        sampledTerms.matchEntire(english)?.let {
            return key("series_sampled_terms", it.groupValues[1], it.groupValues[2])
        }
        partialSum.matchEntire(english)?.let {
            return key("series_partial_sum", it.groupValues[1])
        }
        exactSum.matchEntire(english)?.let {
            return key(
                "series_exact_sum",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }

        taylorExpansion.matchEntire(english)?.let {
            return key(
                "taylor_expansion",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        taylorConstant.matchEntire(english)?.let {
            return key("taylor_constant", it.groupValues[1])
        }
        taylorCoefficient.matchEntire(english)?.let {
            return key(
                "taylor_coefficient",
                it.groupValues[1].toInt(), it.groupValues[2].toInt(),
                it.groupValues[3], it.groupValues[4],
            )
        }
        taylorUndefined.matchEntire(english)?.let {
            return key("taylor_derivative_undefined", it.groupValues[1].toInt())
        }

        sumEvaluated.matchEntire(english)?.let {
            return key("sum_evaluated", it.groupValues[1].toInt(), it.groupValues[2])
        }
        productRange.matchEntire(english)?.let {
            return key("product_range", it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        productEvaluated.matchEntire(english)?.let {
            return key("product_evaluated", it.groupValues[1].toInt(), it.groupValues[2])
        }

        rootsScanned.matchEntire(english)?.let {
            return key(
                "roots_scanned",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        rootsFound.matchEntire(english)?.let {
            return key("roots_found", it.groupValues[1].toInt())
        }
        rootsNoneResolution.matchEntire(english)?.let {
            return key("roots_none_resolution", it.groupValues[1])
        }
        rootsZeroSegment.matchEntire(english)?.let {
            return key("roots_zero_segment", it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }

        extremaDerivative.matchEntire(english)?.let {
            return key("extrema_derivative", it.groupValues[1])
        }
        extremaStationary.matchEntire(english)?.let {
            return key(
                "extrema_stationary_condition",
                it.groupValues[1], it.groupValues[2],
            )
        }
        extremaFound.matchEntire(english)?.let {
            return key("extrema_found", it.groupValues[1].toInt())
        }
        extremaFoundEndpoints.matchEntire(english)?.let {
            return key("extrema_found_endpoints", it.groupValues[1].toInt())
        }
        return null
    }
}
