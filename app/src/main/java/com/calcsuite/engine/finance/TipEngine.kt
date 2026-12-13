package com.calcsuite.engine.finance

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysFinance
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * Tip and bill-splitting math with cent-accurate allocation.
 *
 * The grand total is split with the **largest-remainder method** in whole
 * cents, so the shares always add up to the total exactly — no cent is lost
 * and no cent is invented (`115.00 / 3 → 38.34 + 38.33 + 38.33`).
 */
object TipEngine {

    val MC: MathContext = MathContext(20, RoundingMode.HALF_UP)

    private val HUNDRED = BigDecimal("100")

    /** Upper bound so the share list stays a usable UI element. */
    const val MAX_PEOPLE = 999

    /**
     * Above this many people the screen summarises the split (distinct
     * amounts with counts, plus the first rows) instead of composing one
     * row per person. The engine still calculates the exact share for
     * every person up to [MAX_PEOPLE]; this only bounds rendering.
     */
    const val MAX_DETAILED_PEOPLE = 20

    /**
     * How the grand total is rounded to a cash-friendly amount.
     *
     * Rounding is applied to the grand total only; the tip absorbs the
     * difference (it is recomputed as `total − bill − tax`). This matches how
     * restaurants round a bill, and is documented in the UI. The rounded
     * total is never taken below bill + tax: when rounding down would cross
     * that floor, the total rounds up to the next step boundary instead, so
     * the tip stays non-negative and the adjustment stays honest.
     */
    enum class RoundingOption(val id: String, val label: String, val step: BigDecimal?) {
        NONE("none", "No rounding", null),
        NEAREST_005("0.05", "Nearest 0.05", BigDecimal("0.05")),
        NEAREST_100("1.00", "Nearest 1.00", BigDecimal.ONE);

        companion object {
            fun byId(id: String): RoundingOption? = entries.firstOrNull { it.id == id }
        }
    }

    /**
     * @param bill pre-tax subtotal.
     * @param tax tax added on top of [bill]; kept separate so the "tip on
     *        pre-tax vs post-tax" choice is visible and exact.
     * @param tipOnPreTax when false the tip base is `bill + tax`.
     * Bill and tax are normalized to whole cents (HALF_UP) before the tip and
     * settlement total are calculated.
     */
    data class TipInput(
        val bill: BigDecimal,
        val tax: BigDecimal = BigDecimal.ZERO,
        val tipPct: BigDecimal,
        val people: Int,
        val tipOnPreTax: Boolean,
        val rounding: RoundingOption,
    )

    data class TipResult(
        /** The amount the percentage was applied to. */
        val tipBase: BigDecimal,
        val tip: BigDecimal,
        val total: BigDecimal,
        /** Total before the rounding option was applied. */
        val unroundedTotal: BigDecimal,
        val roundingAdjustment: BigDecimal,
        /** Split of [total]; sums to [total] exactly. */
        val shares: List<BigDecimal>,
        /** Split of [tip]; sums to [tip] exactly. */
        val tipShares: List<BigDecimal>,
        val evenSplit: Boolean,
    )

    /** One distinct amount within a split and how many people receive it. */
    data class AmountGroup(
        val amount: BigDecimal,
        val count: Int,
    )

    fun calculate(input: TipInput): CalcResult<TipResult> {
        if (input.bill.signum() < 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Bill must not be negative",
                EngineErrorKeysFinance.TIP_BILL_NEGATIVE,
            )
        }
        if (input.tax.signum() < 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Tax must not be negative",
                EngineErrorKeysFinance.TIP_TAX_NEGATIVE,
            )
        }
        if (input.tipPct.signum() < 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Tip percentage must not be negative",
                EngineErrorKeysFinance.TIP_PERCENTAGE_NEGATIVE,
            )
        }
        if (input.people < 1) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "At least one person is required",
                EngineErrorKeysFinance.TIP_AT_LEAST_ONE_PERSON,
            )
        }
        if (input.people > MAX_PEOPLE) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "At most $MAX_PEOPLE people can share one bill",
                EngineErrorKeysFinance.TIP_MAX_PEOPLE,
                MAX_PEOPLE,
            )
        }

        // Settle the inputs before any percentage math. Otherwise a half-cent
        // bill can be rounded once as the total and again as the residual tip.
        val bill = input.bill.setScale(2, RoundingMode.HALF_UP)
        val tax = input.tax.setScale(2, RoundingMode.HALF_UP)
        val tipBase = if (input.tipOnPreTax) bill else bill.add(tax, MC)
        val rawTip = tipBase.multiply(input.tipPct, MC).divide(HUNDRED, MC)
        val unroundedTotal = bill.add(tax, MC).add(rawTip, MC)
        var total = applyRounding(unroundedTotal, input.rounding)
        // Rounding the total down must never cross bill + tax (that would
        // mean a negative tip, silently coerced away below with a zero
        // adjustment). Round up to the next step boundary at or above the
        // settled bill + tax instead.
        val settledBillAndTax = bill.add(tax, MC)
        val step = input.rounding.step
        if (step != null && total.compareTo(settledBillAndTax) < 0) {
            val shortfallSteps = settledBillAndTax.subtract(total, MC)
                .divide(step, 0, RoundingMode.CEILING)
            total = total.add(step.multiply(shortfallSteps), MC)
                .setScale(2, RoundingMode.HALF_UP)
        }
        val tip = total.subtract(bill, MC).subtract(tax, MC)
            .coerceAtLeastMin(BigDecimal.ZERO)
            .setScale(2, RoundingMode.HALF_UP)
        // bill, tax and tip are already cent amounts, so this is an exact sum
        // rather than a second settlement rounding step.
        val settledTotal = bill.add(tax, MC).add(tip, MC)

        val shares = split(settledTotal, input.people)
        val tipShares = split(tip, input.people)
        if (shares.isEmpty() || tipShares.isEmpty()) {
            return errLocalized(
                ErrorKind.Overflow,
                "The bill total is too large to split",
                EngineErrorKeysFinance.TIP_TOTAL_OVERFLOW,
            )
        }
        return ok(
            TipResult(
                tipBase = tipBase,
                tip = tip,
                total = settledTotal,
                unroundedTotal = unroundedTotal,
                roundingAdjustment = settledTotal.subtract(unroundedTotal, MC),
                shares = shares,
                tipShares = tipShares,
                evenSplit = shares.distinct().size <= 1,
            ),
        )
    }

    /**
     * Applies a [RoundingOption] to a total. `null` step means cents only.
     * Internal: no caller outside this package needs it. Falls back to plain
     * cent rounding rather than letting an arithmetic exception escape.
     */
    internal fun applyRounding(total: BigDecimal, option: RoundingOption): BigDecimal {
        val step = option.step ?: return total.setScale(2, RoundingMode.HALF_UP)
        if (step.signum() <= 0) return total.setScale(2, RoundingMode.HALF_UP)
        return try {
            total.divide(step, 0, RoundingMode.HALF_UP).multiply(step).setScale(2, RoundingMode.HALF_UP)
        } catch (_: ArithmeticException) {
            total.setScale(2, RoundingMode.HALF_UP)
        }
    }

    /**
     * Largest-remainder split of [total] into [people] whole-cent shares.
     * The first `totalCents mod people` shares receive one extra cent.
     * Internal: used by [calculate] and its tests only. Invalid inputs and
     * unexpected arithmetic failures yield an empty list instead of throwing.
     */
    internal fun split(total: BigDecimal, people: Int): List<BigDecimal> {
        if (people !in 1..MAX_PEOPLE) return emptyList()
        return try {
            val totalCents = total.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toBigIntegerExact()
            splitCents(totalCents, people).map { cents -> BigDecimal(cents).movePointLeft(2) }
        } catch (_: ArithmeticException) {
            emptyList()
        }
    }

    /**
     * Groups [amounts] by numeric value in first-appearance order, so a
     * largest-remainder split (at most two distinct amounts) summarises to
     * at most two groups. Pure and allocation-light: one pass over the
     * list comparing against the groups found so far.
     */
    fun groupAmounts(amounts: List<BigDecimal>): List<AmountGroup> {
        val groups = mutableListOf<AmountGroup>()
        amounts.forEach { amount ->
            val index = groups.indexOfFirst { it.amount.compareTo(amount) == 0 }
            if (index >= 0) {
                val group = groups[index]
                groups[index] = group.copy(count = group.count + 1)
            } else {
                groups.add(AmountGroup(amount, count = 1))
            }
        }
        return groups
    }

    private fun splitCents(totalCents: BigInteger, people: Int): List<BigInteger> {
        val count = BigInteger.valueOf(people.toLong())
        val base = totalCents.divide(count)
        val remainder = totalCents.remainder(count).toInt() // 0 until people
        return (0 until people).map { index ->
            if (index < remainder) base.add(BigInteger.ONE) else base
        }
    }

    private fun BigDecimal.coerceAtLeastMin(min: BigDecimal): BigDecimal =
        if (this < min) min else this
}
