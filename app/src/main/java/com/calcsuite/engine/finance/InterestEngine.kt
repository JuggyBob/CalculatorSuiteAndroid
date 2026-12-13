package com.calcsuite.engine.finance

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysFinance
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Compounding frequency. [periodsPerYear] is null for continuous compounding.
 */
enum class CompoundFrequency(val id: String, val label: String, val periodsPerYear: Int?) {
    ANNUAL("annual", "Annually", 1),
    SEMI_ANNUAL("semiannual", "Semi-annually", 2),
    QUARTERLY("quarterly", "Quarterly", 4),
    MONTHLY("monthly", "Monthly", 12),
    WEEKLY("weekly", "Weekly", 52),
    DAILY("daily", "Daily", 365),
    CONTINUOUS("continuous", "Continuous", null);

    val isContinuous: Boolean get() = periodsPerYear == null

    companion object {
        fun byId(id: String): CompoundFrequency? = entries.firstOrNull { it.id == id }
    }
}

enum class InterestMode(val id: String, val label: String) {
    SIMPLE("simple", "Simple"),
    COMPOUND("compound", "Compound"),
}

/**
 * Regular contributions (a savings plan).
 *
 * @param frequency how often a contribution is made; must not be continuous.
 * @param atBeginning true = beginning-of-period (annuity-due, each payment
 *        earns one extra period of interest), false = end-of-period.
 */
data class ContributionPlan(
    val amount: BigDecimal,
    val frequency: CompoundFrequency,
    val atBeginning: Boolean = false,
)

data class InterestResult(
    val mode: InterestMode,
    val principal: BigDecimal,
    val finalAmount: BigDecimal,
    val interestEarned: BigDecimal,
    /** Sum of all regular contributions made. */
    val contributionsTotal: BigDecimal,
    /** principal + contributions. */
    val totalContributed: BigDecimal,
    val effectiveAnnualRatePct: BigDecimal,
    val effectiveRateApproximate: Boolean,
    /** Compounding periods; null for continuous compounding. */
    val periods: BigDecimal?,
    /**
     * True when some step needed a double-precision fallback (fractional
     * powers or continuous compounding) — see the note on [decimalPow].
     */
    val approximate: Boolean,
)

data class InterestComparison(
    val simpleFinal: BigDecimal,
    val simpleInterest: BigDecimal,
    val compoundFinal: BigDecimal,
    val compoundInterest: BigDecimal,
    val difference: BigDecimal,
    val compoundApproximate: Boolean,
)

/**
 * Simple and compound interest.
 *
 * ## Formulas
 * - Simple: `A = P·(1 + r·t)`.
 * - Compound: `A = P·(1 + r/n)^(n·t)`; continuous `A = P·e^(r·t)`.
 * - Contributions (end of period): `FV = PMT·((1+j)^m − 1)/j`;
 *   beginning of period: `FV·(1+j)`, where `m` counts the payment times
 *   inside the horizon (see `contributionCount`): end-of-period payments at
 *   1, 2, ... periods give `floor(k·t)`; beginning-of-period payments at
 *   0, 1, ... give `floor(k·t) + 1` for fractional `k·t` and `k·t` for
 *   whole `k·t`. When compounding is periodic, `j = (1 + r/n)^(n/k) − 1` is the
 *   effective rate per contribution period (`n` = compounding periods/year,
 *   `k` = contribution periods/year). When the base compounds continuously the
 *   per-period rate is the equivalent effective rate `j = e^(r/k) − 1`.
 * - EAR: `(1 + r/n)^n − 1`, continuous `e^r − 1`. For simple interest the
 *   reported rate is the horizon-equivalent annual rate `((1 + r·t)^(1/t) − 1)`
 *   (t in years): it equals the nominal rate at t = 1 and falls below it for
 *   longer horizons, because the same nominal rate is spread over the whole
 *   term. A zero duration has no horizon to annualise and reports the nominal rate.
 *
 * ## Precision
 * Integer exponents use [BigDecimal.pow] and stay decimal. A **fractional**
 * exponent (e.g. 0.7 years compounded monthly) has no exact BigDecimal method,
 * so `decimalPow` falls back to the double-precision identity
 * `x^y = exp(ln(x)·y)` for that final step only; such results are flagged
 * [InterestResult.approximate]. Continuous compounding is always flagged.
 */
object InterestEngine {

    val MC: MathContext = MathContext(20, RoundingMode.HALF_UP)

    private val HUNDRED = BigDecimal("100")
    private val TWELVE_MONTHS = BigDecimal("12")
    private val COUNT_SNAP_ABSOLUTE = BigDecimal("1E-9")
    private val COUNT_SNAP_RELATIVE = BigDecimal("1E-12")

    /** Simple interest: `A = P·(1 + r·t)`. Contributions are compound-only. */
    fun simple(
        principal: BigDecimal,
        annualRatePct: BigDecimal,
        durationYears: BigDecimal,
    ): CalcResult<InterestResult> {
        validate(principal, annualRatePct, durationYears)?.let { return it }
        val rate = annualRatePct.divide(HUNDRED, MC)
        val growth = BigDecimal.ONE.add(rate.multiply(durationYears, MC), MC)
        val finalAmount = principal.multiply(growth, MC)
        val interest = finalAmount.subtract(principal, MC)
        // Horizon-equivalent annual rate: the constantly-compounded annual
        // rate that would produce the same growth factor over this horizon.
        // At t = 1 it is exactly the nominal rate; for other horizons it is
        // computed from the actual growth factor via decimalPow, whose
        // fractional-exponent fallback flags the result approximate.
        val equivalentEar: Pair<BigDecimal, Boolean> =
            if (durationYears.signum() == 0) {
                annualRatePct to false
            } else {
                val exponent = BigDecimal.ONE.divide(durationYears, MC)
                val annualGrowth = decimalPow(growth, exponent, MC)
                    ?: return errLocalized(
                        ErrorKind.Overflow,
                        "The effective rate is not representable",
                        EngineErrorKeysFinance.INTEREST_EFFECTIVE_RATE_OVERFLOW,
                    )
                annualGrowth.first.subtract(BigDecimal.ONE, MC)
                    .multiply(HUNDRED, MC) to annualGrowth.second
            }
        return ok(
            InterestResult(
                mode = InterestMode.SIMPLE,
                principal = principal,
                finalAmount = finalAmount,
                interestEarned = interest,
                contributionsTotal = BigDecimal.ZERO,
                totalContributed = principal,
                effectiveAnnualRatePct = equivalentEar.first,
                effectiveRateApproximate = equivalentEar.second,
                periods = null,
                approximate = false,
            ),
        )
    }

    /** Compound interest with optional regular contributions. */
    fun compound(
        principal: BigDecimal,
        annualRatePct: BigDecimal,
        durationYears: BigDecimal,
        compounding: CompoundFrequency = CompoundFrequency.ANNUAL,
        contributions: ContributionPlan? = null,
    ): CalcResult<InterestResult> {
        validate(principal, annualRatePct, durationYears)?.let { return it }
        if (contributions != null) {
            if (contributions.amount.signum() < 0) {
                return errLocalized(
                    ErrorKind.InvalidInput,
                    "Contribution amount must not be negative",
                    EngineErrorKeysFinance.INTEREST_CONTRIBUTION_NEGATIVE,
                )
            }
            if (contributions.frequency.isContinuous) {
                return errLocalized(
                    ErrorKind.InvalidInput,
                    "Regular contributions need a periodic frequency, not continuous compounding",
                    EngineErrorKeysFinance.INTEREST_CONTRIBUTION_CONTINUOUS,
                )
            }
        }

        val rate = annualRatePct.divide(HUNDRED, MC)
        var approximate = false

        // --- principal growth -------------------------------------------------
        val finalPrincipal: BigDecimal
        val periods: BigDecimal?
        if (compounding.isContinuous) {
            val exponent = rate.multiply(durationYears, MC)
            val factor = decimalExp(exponent)
                ?: return errLocalized(
                    ErrorKind.Overflow,
                    "The result is too large to represent",
                    EngineErrorKeysFinance.INTEREST_RESULT_OVERFLOW,
                )
            finalPrincipal = principal.multiply(factor, MC)
            periods = null
            approximate = true
        } else {
            val perYear = BigDecimal.valueOf(compounding.periodsPerYear!!.toLong())
            val perPeriod = rate.divide(perYear, MC)
            val n = durationYears.multiply(perYear, MC)
            val growth = decimalPow(BigDecimal.ONE.add(perPeriod, MC), n, MC)
                ?: return errLocalized(
                    ErrorKind.Overflow,
                    "The result is too large to represent",
                    EngineErrorKeysFinance.INTEREST_RESULT_OVERFLOW,
                )
            finalPrincipal = principal.multiply(growth.first, MC)
            periods = n
            approximate = approximate || growth.second
        }

        // --- regular contributions -------------------------------------------
        var contributionsTotal = BigDecimal.ZERO
        var contributionFutureValue = BigDecimal.ZERO
        if (contributions != null && contributions.amount.signum() > 0) {
            val perYear = BigDecimal.valueOf(contributions.frequency.periodsPerYear!!.toLong())
            val perPeriod = if (compounding.isContinuous) {
                val factor = decimalExp(rate.divide(perYear, MC))
                    ?: return errLocalized(
                        ErrorKind.Overflow,
                        "The contribution rate is not representable",
                        EngineErrorKeysFinance.INTEREST_CONTRIBUTION_RATE_OVERFLOW,
                    )
                approximate = true
                factor.subtract(BigDecimal.ONE, MC)
            } else {
                val compoundingPerYear = BigDecimal.valueOf(compounding.periodsPerYear!!.toLong())
                val base = BigDecimal.ONE.add(rate.divide(compoundingPerYear, MC), MC)
                val periodsPerContribution = compoundingPerYear.divide(perYear, MC)
                val growth = decimalPow(base, periodsPerContribution, MC)
                    ?: return errLocalized(
                        ErrorKind.Overflow,
                        "The contribution rate is not representable",
                        EngineErrorKeysFinance.INTEREST_CONTRIBUTION_RATE_OVERFLOW,
                    )
                approximate = approximate || growth.second
                growth.first.subtract(BigDecimal.ONE, MC)
            }
            val count = contributionCount(
                durationYears.multiply(perYear, MC),
                contributions.atBeginning,
            )
            if (count.signum() > 0) {
                val futureValue = if (perPeriod.signum() == 0) {
                    contributions.amount.multiply(count, MC)
                } else {
                    val growth = decimalPow(BigDecimal.ONE.add(perPeriod, MC), count, MC)
                        ?: return errLocalized(
                            ErrorKind.Overflow,
                            "The result is too large to represent",
                            EngineErrorKeysFinance.INTEREST_RESULT_OVERFLOW,
                        )
                    approximate = approximate || growth.second
                    contributions.amount
                        .multiply(growth.first.subtract(BigDecimal.ONE, MC), MC)
                        .divide(perPeriod, MC)
                }
                contributionFutureValue = if (contributions.atBeginning) {
                    futureValue.multiply(BigDecimal.ONE.add(perPeriod, MC), MC)
                } else {
                    futureValue
                }
                contributionsTotal = contributions.amount.multiply(count, MC)
            }
        }

        val finalAmount = finalPrincipal.add(contributionFutureValue, MC)
        val earned = finalAmount.subtract(principal, MC).subtract(contributionsTotal, MC)
        val ear = effectiveAnnualRate(rate, compounding)
            ?: return errLocalized(
                ErrorKind.Overflow,
                "The effective rate is not representable",
                EngineErrorKeysFinance.INTEREST_EFFECTIVE_RATE_OVERFLOW,
            )
        return ok(
            InterestResult(
                mode = InterestMode.COMPOUND,
                principal = principal,
                finalAmount = finalAmount,
                interestEarned = earned,
                contributionsTotal = contributionsTotal,
                totalContributed = principal.add(contributionsTotal, MC),
                effectiveAnnualRatePct = ear.first,
                effectiveRateApproximate = ear.second,
                periods = periods,
                approximate = approximate,
            ),
        )
    }

    /** `EAR = (1 + r/n)^n − 1` (continuous: `e^r − 1`), returned in percent. */
    fun effectiveAnnualRatePct(
        annualRatePct: BigDecimal,
        compounding: CompoundFrequency,
    ): CalcResult<BigDecimal> {
        if (annualRatePct.signum() < 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Rate must not be negative",
                EngineErrorKeysFinance.INTEREST_RATE_NEGATIVE,
            )
        }
        val rate = annualRatePct.divide(HUNDRED, MC)
        val result = effectiveAnnualRate(rate, compounding)
            ?: return errLocalized(
                ErrorKind.Overflow,
                "The effective rate is not representable",
                EngineErrorKeysFinance.INTEREST_EFFECTIVE_RATE_OVERFLOW,
            )
        return ok(result.first)
    }

    /** Simple vs compound for the same principal, rate and duration. */
    fun compare(
        principal: BigDecimal,
        annualRatePct: BigDecimal,
        durationYears: BigDecimal,
        compounding: CompoundFrequency = CompoundFrequency.ANNUAL,
    ): CalcResult<InterestComparison> {
        val simpleResult = simple(principal, annualRatePct, durationYears)
        if (simpleResult is CalcResult.Err) return simpleResult
        val compoundResult = compound(principal, annualRatePct, durationYears, compounding)
        if (compoundResult is CalcResult.Err) return compoundResult
        val simpleValue = (simpleResult as CalcResult.Ok).value
        val compoundValue = (compoundResult as CalcResult.Ok).value
        return ok(
            InterestComparison(
                simpleFinal = simpleValue.finalAmount,
                simpleInterest = simpleValue.interestEarned,
                compoundFinal = compoundValue.finalAmount,
                compoundInterest = compoundValue.interestEarned,
                difference = compoundValue.finalAmount.subtract(simpleValue.finalAmount, MC),
                compoundApproximate = compoundValue.approximate,
            ),
        )
    }

    /** Converts a duration given in months into years. */
    fun monthsToYears(months: BigDecimal): BigDecimal = months.divide(TWELVE_MONTHS, MC)

    // -------------------------------------------------------------- internals

    /**
     * Number of contributions whose payment time falls inside the horizon.
     *
     * End-of-period payments fall at 1, 2, ... contribution periods, so a
     * horizon of [raw] periods (durationYears times periodsPerYear) contains
     * floor(raw) of them (exactly that number when raw is whole).
     * Beginning-of-period payments fall at 0, 1, ..., so a fractional
     * horizon contains floor(raw) + 1 (the payment at time 0 plus one per
     * whole period started) and a whole horizon of raw periods contains raw
     * of them (times 0..raw-1, preserving the standard annuity-due over
     * whole periods; a zero horizon contains none). [raw] must not be
     * negative (callers validate the duration first).
     */
    private fun contributionCount(raw: BigDecimal, atBeginning: Boolean): BigDecimal {
        val periods = snapToWholePeriods(raw)
        val whole = periods.setScale(0, RoundingMode.FLOOR)
        return if (!atBeginning || periods.compareTo(whole) == 0) {
            whole
        } else {
            whole.add(BigDecimal.ONE)
        }
    }

    /**
     * Snaps [raw] to the nearest whole number when it is within division
     * noise of it, so a duration entered as whole months (converted to
     * years at 20 digits, e.g. 1 month = 0.08333... years) counts as the
     * whole number of periods it names instead of just under it. The
     * tolerance is the larger of an absolute 1E-9 periods and a relative
     * 1E-12 of [raw]; a horizon genuinely that close to a whole number of
     * periods is indistinguishable from one that names it.
     */
    private fun snapToWholePeriods(raw: BigDecimal): BigDecimal {
        val nearest = raw.setScale(0, RoundingMode.HALF_UP)
        val difference = raw.subtract(nearest).abs()
        val relative = raw.abs().multiply(COUNT_SNAP_RELATIVE, MC)
        val tolerance = if (relative > COUNT_SNAP_ABSOLUTE) relative else COUNT_SNAP_ABSOLUTE
        return if (difference <= tolerance) nearest else raw
    }

    private fun validate(
        principal: BigDecimal,
        annualRatePct: BigDecimal,
        durationYears: BigDecimal,
    ): CalcResult<Nothing>? = when {
        principal.signum() < 0 -> errLocalized(
            ErrorKind.InvalidInput,
            "Principal must not be negative",
            EngineErrorKeysFinance.INTEREST_PRINCIPAL_NEGATIVE,
        )
        annualRatePct.signum() < 0 -> errLocalized(
            ErrorKind.InvalidInput,
            "Rate must not be negative",
            EngineErrorKeysFinance.INTEREST_RATE_NEGATIVE,
        )
        durationYears.signum() < 0 -> errLocalized(
            ErrorKind.InvalidInput,
            "Duration must not be negative",
            EngineErrorKeysFinance.INTEREST_DURATION_NEGATIVE,
        )
        else -> null
    }

    /** Returns (EAR in percent, approximate) or null when not representable. */
    private fun effectiveAnnualRate(
        rate: BigDecimal,
        compounding: CompoundFrequency,
    ): Pair<BigDecimal, Boolean>? {
        if (compounding.isContinuous) {
            val factor = decimalExp(rate) ?: return null
            return factor.subtract(BigDecimal.ONE, MC).multiply(HUNDRED, MC) to true
        }
        val perYear = BigDecimal.valueOf(compounding.periodsPerYear!!.toLong())
        val perPeriod = rate.divide(perYear, MC)
        val growth = decimalPow(BigDecimal.ONE.add(perPeriod, MC), perYear, MC) ?: return null
        return growth.first.subtract(BigDecimal.ONE, MC).multiply(HUNDRED, MC) to growth.second
    }

    /**
     * `base^exponent` in decimal arithmetic.
     *
     * Integer exponents are exact for the 20-digit [MC] (BigDecimal.pow).
     * **Fractional exponents have no exact BigDecimal method**: this falls back
     * to `exp(ln(x)·y)` in double precision for the final step, and the returned
     * `approximate` flag is true. Returns null when the result is not finite
     * (overflow) or an arithmetic step fails, so callers can report it instead
     * of emitting Infinity or letting an exception escape.
     */
    internal fun decimalPow(
        base: BigDecimal,
        exponent: BigDecimal,
        mc: MathContext = MC,
    ): Pair<BigDecimal, Boolean>? {
        // 0^negative would divide by zero in the exact path; the double path
        // also treats it as non-finite, so report "not representable" instead.
        if (base.signum() == 0 && exponent.signum() < 0) return null
        return try {
            val stripped = exponent.stripTrailingZeros()
            val exactLimit = BigDecimal.valueOf(100_000L)
            // Compare before converting: toBigIntegerExact() on something like
            // 1e1000000000 would try to build a billion-digit BigInteger.
            if (stripped.scale() <= 0 && stripped.abs() <= exactLimit) {
                val integer = try {
                    stripped.toBigIntegerExact()
                } catch (_: ArithmeticException) {
                    null
                }
                if (integer != null) {
                    val e = integer.toInt()
                    val result = if (e >= 0) {
                        base.pow(e, mc)
                    } else {
                        BigDecimal.ONE.divide(base.pow(-e, mc), mc)
                    }
                    return result to false
                }
            }
            doublePow(base, exponent)
        } catch (_: ArithmeticException) {
            null
        }
    }

    /** `e^x` in double precision; null when not finite. */
    internal fun decimalExp(x: BigDecimal): BigDecimal? {
        val value = Math.exp(x.toDouble())
        return if (value.isFinite()) BigDecimal.valueOf(value) else null
    }

    private fun doublePow(base: BigDecimal, exponent: BigDecimal): Pair<BigDecimal, Boolean>? {
        val x = base.toDouble()
        val y = exponent.toDouble()
        if (!x.isFinite() || !y.isFinite() || x < 0.0) return null
        val value = Math.pow(x, y) // exp(ln(x)·y) — double fallback, marked approximate
        return if (value.isFinite()) BigDecimal.valueOf(value) to true else null
    }
}
