package com.calcsuite.engine.finance

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class TipEngineTest {

    private fun ok(result: CalcResult<TipEngine.TipResult>): TipEngine.TipResult {
        assertTrue("Expected success but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun errorKind(result: CalcResult<*>): ErrorKind {
        assertTrue("Expected failure but was $result", result is CalcResult.Err)
        return (result as CalcResult.Err).error.kind
    }

    private fun assertMoney(expected: String, actual: BigDecimal, message: String = "") {
        assertEquals(
            "$message expected $expected but was $actual",
            0,
            actual.compareTo(BigDecimal(expected)),
        )
    }

    private fun sum(values: List<BigDecimal>): BigDecimal =
        values.fold(BigDecimal.ZERO) { acc, value -> acc.add(value) }

    @Test
    fun twentyPercentOnFifty() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("50"),
                    tipPct = BigDecimal("20"),
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("10", result.tip)
        assertMoney("60", result.total)
        assertMoney("50", result.tipBase)
    }

    @Test
    fun zeroPercentIsValid() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("80"),
                    tipPct = BigDecimal("0"),
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("0", result.tip)
        assertMoney("80", result.total)
    }

    @Test
    fun subCentBillIsSettledOnce() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("0.005"),
                    tax = BigDecimal.ZERO,
                    tipPct = BigDecimal.ZERO,
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("0.01", result.tipBase)
        assertMoney("0.00", result.tip)
        assertMoney("0.01", result.total)
        assertMoney(
            result.total.toPlainString(),
            result.tipBase.add(result.tip),
            "total is exactly the settled bill plus tip",
        )
        assertEquals(2, result.total.scale())
    }

    @Test
    fun subCentTaxIsNormalizedBeforeTipAndTotalMath() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal.ZERO,
                    tax = BigDecimal("0.005"),
                    tipPct = BigDecimal.ZERO,
                    people = 1,
                    tipOnPreTax = false,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("0.01", result.tipBase)
        assertMoney("0.00", result.tip)
        assertMoney("0.01", result.total)
    }

    @Test
    fun roundingDownBelowBillRoundsUpToTheNextStep() {
        // 10.40 rounded to the nearest 1.00 would be 10.00, below the bill:
        // the total must round UP to 11.00 (tip 0.60) instead of silently
        // abandoning the rounding and reporting a zero adjustment.
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("10.40"),
                    tax = BigDecimal.ZERO,
                    tipPct = BigDecimal.ZERO,
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NEAREST_100,
                ),
            ),
        )
        assertMoney("11.00", result.total)
        assertMoney("0.60", result.tip)
        assertMoney("0.60", result.roundingAdjustment)
    }

    @Test
    fun roundingDownBelowBillWithFiveCentStepRoundsUp() {
        // 10.01 to the nearest 0.05 is 10.00, below the bill: up to 10.05.
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("10.01"),
                    tax = BigDecimal.ZERO,
                    tipPct = BigDecimal.ZERO,
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NEAREST_005,
                ),
            ),
        )
        assertMoney("10.05", result.total)
        assertMoney("0.04", result.tip)
        assertMoney("0.04", result.roundingAdjustment)
    }

    @Test
    fun threeWaySplitOf115AllocatesEveryCent() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("100"),
                    tipPct = BigDecimal("15"),
                    people = 3,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("15", result.tip)
        assertMoney("115", result.total)
        assertEquals(3, result.shares.size)
        assertMoney("38.34", result.shares[0], "first share carries the odd cent")
        assertMoney("38.33", result.shares[1], "second share")
        assertMoney("38.33", result.shares[2], "third share")
        assertMoney("115.00", sum(result.shares), "shares sum exactly to the total")
        assertEquals(false, result.evenSplit)
    }

    @Test
    fun evenSplitIsDetected() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("90"),
                    tipPct = BigDecimal("10"),
                    people = 3,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("99", result.total)
        assertTrue(result.evenSplit)
        assertEquals(3, result.shares.size)
        result.shares.forEach { assertMoney("33", it) }
    }

    @Test
    fun tipOnPreTaxVersusPostTax() {
        val preTax = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("100"),
                    tax = BigDecimal("10"),
                    tipPct = BigDecimal("20"),
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("100", preTax.tipBase)
        assertMoney("20", preTax.tip)
        assertMoney("130", preTax.total)

        val postTax = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("100"),
                    tax = BigDecimal("10"),
                    tipPct = BigDecimal("20"),
                    people = 1,
                    tipOnPreTax = false,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("110", postTax.tipBase)
        assertMoney("22", postTax.tip)
        assertMoney("132", postTax.total)
    }

    @Test
    fun roundingToFiveCents() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("43.21"),
                    tipPct = BigDecimal("18"),
                    people = 1,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NEAREST_005,
                ),
            ),
        )
        // 43.21 × 1.18 = 50.9878 → nearest 0.05 = 51.00, tip absorbs the cent.
        assertMoney("51.00", result.total)
        assertMoney("7.79", result.tip)
        assertEquals(0, result.total.remainder(BigDecimal("0.05")).compareTo(BigDecimal.ZERO))
    }

    @Test
    fun roundingToWholeUnit() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("40"),
                    tipPct = BigDecimal("10"),
                    people = 2,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NEAREST_100,
                ),
            ),
        )
        assertMoney("44.00", result.total)
        assertMoney("4.00", result.tip)
        assertMoney("22.00", result.shares[0])
        assertMoney("22.00", result.shares[1])
    }

    @Test
    fun zeroPeopleRejected() {
        val result = TipEngine.calculate(
            TipEngine.TipInput(
                bill = BigDecimal("10"),
                tipPct = BigDecimal("10"),
                people = 0,
                tipOnPreTax = true,
                rounding = TipEngine.RoundingOption.NONE,
            ),
        )
        assertEquals(ErrorKind.InvalidInput, errorKind(result))
        assertEquals("At least one person is required", (result as CalcResult.Err).error.message)
    }

    @Test
    fun negativeBillRejected() {
        val result = TipEngine.calculate(
            TipEngine.TipInput(
                bill = BigDecimal("-5"),
                tipPct = BigDecimal("10"),
                people = 1,
                tipOnPreTax = true,
                rounding = TipEngine.RoundingOption.NONE,
            ),
        )
        assertEquals(ErrorKind.InvalidInput, errorKind(result))
    }

    @Test
    fun negativePercentageRejected() {
        val result = TipEngine.calculate(
            TipEngine.TipInput(
                bill = BigDecimal("5"),
                tipPct = BigDecimal("-1"),
                people = 1,
                tipOnPreTax = true,
                rounding = TipEngine.RoundingOption.NONE,
            ),
        )
        assertEquals(ErrorKind.InvalidInput, errorKind(result))
    }

    @Test
    fun splitHelperAllocatesCents() {
        val shares = TipEngine.split(BigDecimal("10.00"), 3)
        assertMoney("3.34", shares[0])
        assertMoney("3.33", shares[1])
        assertMoney("3.33", shares[2])
        assertMoney("10.00", sum(shares))
    }

    @Test
    fun splitWithInvalidPeopleReturnsEmptyInsteadOfThrowing() {
        assertTrue(TipEngine.split(BigDecimal("10.00"), 0).isEmpty())
        assertTrue(TipEngine.split(BigDecimal("10.00"), -3).isEmpty())
        assertTrue(TipEngine.split(BigDecimal("10.00"), TipEngine.MAX_PEOPLE + 1).isEmpty())
        assertEquals(3, TipEngine.split(BigDecimal("10.00"), 3).size)
    }

    @Test
    fun roundingFallsBackToCentsForUnknownOptions() {
        assertMoney("1.23", TipEngine.applyRounding(BigDecimal("1.234"), TipEngine.RoundingOption.NONE))
        assertMoney("1.25", TipEngine.applyRounding(BigDecimal("1.234"), TipEngine.RoundingOption.NEAREST_005))
    }

    @Test
    fun tipSharesAlsoSumExactly() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("99.99"),
                    tipPct = BigDecimal("17.5"),
                    people = 4,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertMoney("17.50", result.tip)
        assertMoney(result.tip.toPlainString(), sum(result.tipShares), "tip shares sum to the tip")
        assertMoney(result.total.toPlainString(), sum(result.shares), "total shares sum to the total")
    }

    @Test
    fun groupAmountsSummarises999WaySplit() {
        val result = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("100"),
                    tipPct = BigDecimal("15"),
                    people = TipEngine.MAX_PEOPLE,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertEquals(TipEngine.MAX_PEOPLE, result.shares.size)

        // 11500 cents / 999 = 11 remainder 511; 1500 cents / 999 = 1 remainder 501.
        val shareGroups = TipEngine.groupAmounts(result.shares)
        assertEquals(2, shareGroups.size)
        assertMoney("0.12", shareGroups[0].amount)
        assertEquals(511, shareGroups[0].count)
        assertMoney("0.11", shareGroups[1].amount)
        assertEquals(488, shareGroups[1].count)

        val tipGroups = TipEngine.groupAmounts(result.tipShares)
        assertEquals(2, tipGroups.size)
        assertMoney("0.02", tipGroups[0].amount)
        assertEquals(501, tipGroups[0].count)
        assertMoney("0.01", tipGroups[1].amount)
        assertEquals(498, tipGroups[1].count)

        val groupedTotal = shareGroups.fold(BigDecimal.ZERO) { acc, group ->
            acc.add(group.amount.multiply(BigDecimal(group.count)))
        }
        assertMoney(result.total.toPlainString(), groupedTotal, "grouped shares still sum to the total")
    }

    @Test
    fun groupAmountsMergesNonAdjacentAndKeepsFirstAppearanceOrder() {
        val groups = TipEngine.groupAmounts(
            listOf("3.34", "3.33", "3.34", "3.33", "3.33").map { BigDecimal(it) },
        )
        assertEquals(2, groups.size)
        assertMoney("3.34", groups[0].amount)
        assertEquals(2, groups[0].count)
        assertMoney("3.33", groups[1].amount)
        assertEquals(3, groups[1].count)
    }

    @Test
    fun groupAmountsUsesNumericEqualityAcrossScales() {
        val groups = TipEngine.groupAmounts(
            listOf(BigDecimal("1.0"), BigDecimal("1.00"), BigDecimal("2.5")),
        )
        assertEquals(2, groups.size)
        assertMoney("1", groups[0].amount)
        assertEquals(2, groups[0].count)
        assertEquals(1, groups[1].count)
    }

    @Test
    fun groupAmountsEmptyReturnsEmpty() {
        assertTrue(TipEngine.groupAmounts(emptyList()).isEmpty())
    }

    @Test
    fun detailedPeopleCapBoundsRenderingNotCalculation() {
        assertEquals(20, TipEngine.MAX_DETAILED_PEOPLE)
        assertTrue(TipEngine.MAX_DETAILED_PEOPLE < TipEngine.MAX_PEOPLE)

        val atCap = ok(
            TipEngine.calculate(
                TipEngine.TipInput(
                    bill = BigDecimal("100"),
                    tipPct = BigDecimal("15"),
                    people = TipEngine.MAX_DETAILED_PEOPLE,
                    tipOnPreTax = true,
                    rounding = TipEngine.RoundingOption.NONE,
                ),
            ),
        )
        assertEquals(TipEngine.MAX_DETAILED_PEOPLE, atCap.shares.size)
        assertEquals(1, TipEngine.groupAmounts(atCap.shares).size)
    }
}
