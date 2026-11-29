package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysFinance
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.data.RateLimits
import com.calcsuite.data.RateParser
import com.calcsuite.data.RatesSnapshot
import com.calcsuite.engine.finance.CompoundFrequency
import com.calcsuite.engine.finance.ContributionPlan
import com.calcsuite.engine.finance.CurrencyEngine
import com.calcsuite.engine.finance.InterestEngine
import com.calcsuite.engine.finance.LoanEngine
import com.calcsuite.engine.finance.Measure
import com.calcsuite.engine.finance.PriceUnit
import com.calcsuite.engine.finance.ProductInput
import com.calcsuite.engine.finance.TaxEngine
import com.calcsuite.engine.finance.TipEngine
import com.calcsuite.engine.finance.UnitPriceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * Finance-only guards for the additive engine-error localization layer.
 *
 * Every migrated call site keeps its exact English message and `ErrorKind`;
 * the carrier is checked against the English resource template so that
 * positional args reproduce the canonical string byte for byte. No Android
 * runtime and no Compose are involved.
 */
class EngineErrorFinanceTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    private fun englishBodies(): Map<String, String> {
        val file = File(valuesDir(), "strings_errors_finance.xml")
        assertTrue("finance error resource missing", file.isFile)
        return Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .associate { it.groupValues[1] to it.groupValues[2].replace("\\\"", "\"") }
    }

    private fun assertKeyRegistered(key: String) {
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
        assertNotNull("finance registry missing $key", EngineErrorResFinance.idFor(key))
    }

    /** Key, English message, arg parity and byte-exact English fallback in one guard. */
    private fun assertResolved(
        bodies: Map<String, String>,
        result: CalcResult.Err,
        key: String,
        expectedEnglish: String,
    ) {
        assertKeyRegistered(key)
        assertEquals("exact English for $key", expectedEnglish, result.error.message)
        val carrier = result.error.l10n
        assertNotNull("missing carrier for $key", carrier)
        assertEquals("carrier key for $key", key, carrier!!.key)
        val template = bodies[key]
        assertNotNull("no English template for $key", template)
        assertEquals(
            "arg parity for $key",
            ExplanationFormat.indices(template!!).size,
            carrier.args.size,
        )
        assertEquals(
            "English fallback reproduction for $key",
            result.error.message,
            EngineErrorFallback.resolve(template, carrier.args, result.error.message),
        )
    }

    /** All 54 finance keys: registered, owned by finance and English-canonical. */
    @Test
    fun allFinanceKeysAreRegisteredAndEnglishCanonical() {
        val bodies = englishBodies()
        val expected = mapOf(
            EngineErrorKeysFinance.CURRENCY_UNKNOWN_CURRENCY to "Unknown currency %1\$s",
            EngineErrorKeysFinance.CURRENCY_AMOUNT_NEGATIVE to "Amount must not be negative",
            EngineErrorKeysFinance.CURRENCY_NO_RATE to "No exchange rate available for %1\$s",
            EngineErrorKeysFinance.CURRENCY_RATE_NOT_POSITIVE to "The rate for %1\$s is not positive",
            EngineErrorKeysFinance.CURRENCY_STARTING_RATE_ZERO to "The starting rate is zero",
            EngineErrorKeysFinance.RATES_PROVIDER_ERROR to "Rate provider reported an error",
            EngineErrorKeysFinance.RATES_DATA_MISSING to "Rate data was missing from the provider response",
            EngineErrorKeysFinance.RATES_NO_USABLE_RATES to "The provider returned no usable rates",
            EngineErrorKeysFinance.RATES_UNREADABLE to "The exchange-rate data could not be read",
            EngineErrorKeysFinance.RATES_NO_RATE to "No rate available for %1\$s",
            EngineErrorKeysFinance.RATES_RATE_ZERO to "The rate for %1\$s is zero",
            EngineErrorKeysFinance.RATES_INVALID_CODE to "Choose a three-letter currency code",
            EngineErrorKeysFinance.RATES_HTTP_ERROR to "Exchange-rate service returned HTTP %1\$s",
            EngineErrorKeysFinance.RATES_NO_INTERNET to "No internet connection",
            EngineErrorKeysFinance.RATES_TIMEOUT to "The exchange-rate service timed out",
            EngineErrorKeysFinance.RATES_UNREACHABLE to "Could not reach the exchange-rate service",
            EngineErrorKeysFinance.INTEREST_CONTRIBUTION_NEGATIVE to "Contribution amount must not be negative",
            EngineErrorKeysFinance.INTEREST_CONTRIBUTION_CONTINUOUS to
                "Regular contributions need a periodic frequency, not continuous compounding",
            EngineErrorKeysFinance.INTEREST_RESULT_OVERFLOW to "The result is too large to represent",
            EngineErrorKeysFinance.INTEREST_CONTRIBUTION_RATE_OVERFLOW to "The contribution rate is not representable",
            EngineErrorKeysFinance.INTEREST_EFFECTIVE_RATE_OVERFLOW to "The effective rate is not representable",
            EngineErrorKeysFinance.INTEREST_RATE_NEGATIVE to "Rate must not be negative",
            EngineErrorKeysFinance.INTEREST_PRINCIPAL_NEGATIVE to "Principal must not be negative",
            EngineErrorKeysFinance.INTEREST_DURATION_NEGATIVE to "Duration must not be negative",
            EngineErrorKeysFinance.LOAN_PRINCIPAL_POSITIVE to "Principal must be greater than zero",
            EngineErrorKeysFinance.LOAN_RATE_NEGATIVE to "Interest rate must not be negative",
            EngineErrorKeysFinance.LOAN_PPY_RANGE to "Payments per year must be between 1 and 366",
            EngineErrorKeysFinance.LOAN_EXTRA_NEGATIVE to "Extra payment must not be negative",
            EngineErrorKeysFinance.LOAN_ONEOFF_NEGATIVE to "One-off extra payment must not be negative",
            EngineErrorKeysFinance.LOAN_TERM_OR_PAYMENTS to "Enter a term or a number of payments",
            EngineErrorKeysFinance.LOAN_TERM_NEGATIVE to "Term must not be negative",
            EngineErrorKeysFinance.LOAN_AT_LEAST_ONE_PAYMENT to "The loan must have at least one payment",
            EngineErrorKeysFinance.LOAN_TERM_TOO_LONG to "The term is too long (at most %1\$s payments)",
            EngineErrorKeysFinance.LOAN_ONEOFF_PERIOD_RANGE to
                "The one-off payment period must be between 1 and %1\$s",
            EngineErrorKeysFinance.LOAN_PRINCIPAL_MIN to "Principal must be at least 0.01",
            EngineErrorKeysFinance.LOAN_PAYMENT_ROUNDS_TO_ZERO to
                "The payment rounds to zero; increase the principal or shorten the term",
            EngineErrorKeysFinance.LOAN_PAYMENT_BELOW_INTEREST to
                "The periodic payment does not cover the interest; check the rate and term",
            EngineErrorKeysFinance.LOAN_NOT_AMORTISING to
                "The loan does not amortise with these payments; check the inputs",
            EngineErrorKeysFinance.TAX_COMPONENTS_REQUIRED to "Add at least one tax component",
            EngineErrorKeysFinance.TAX_AMOUNT_NEGATIVE to "Amount must not be negative",
            EngineErrorKeysFinance.TAX_RATE_NEGATIVE to "Rate must not be negative",
            EngineErrorKeysFinance.TIP_BILL_NEGATIVE to "Bill must not be negative",
            EngineErrorKeysFinance.TIP_TAX_NEGATIVE to "Tax must not be negative",
            EngineErrorKeysFinance.TIP_PERCENTAGE_NEGATIVE to "Tip percentage must not be negative",
            EngineErrorKeysFinance.TIP_AT_LEAST_ONE_PERSON to "At least one person is required",
            EngineErrorKeysFinance.TIP_MAX_PEOPLE to "At most %1\$s people can share one bill",
            EngineErrorKeysFinance.TIP_TOTAL_OVERFLOW to "The bill total is too large to split",
            EngineErrorKeysFinance.UNIT_PRICE_QUANTITY_POSITIVE to "Quantity must be greater than zero",
            EngineErrorKeysFinance.UNIT_PRICE_PRICE_NEGATIVE to "Price must not be negative",
            EngineErrorKeysFinance.UNIT_PRICE_DISCOUNT_RANGE to "Discount must be between 0 and 100",
            EngineErrorKeysFinance.UNIT_PRICE_PRODUCTS_REQUIRED to "Add at least one product to compare",
            EngineErrorKeysFinance.UNIT_PRICE_CROSS_DIMENSION to
                "%1\$s is measured in %2\$s (%3\$s); it cannot be compared with %4\$s (%5\$s)",
            EngineErrorKeysFinance.UNIT_PRICE_REJECTED to "%1\$s: %2\$s",
            EngineErrorKeysFinance.UNIT_PRICE_NONE_COMPARABLE to "No products could be compared",
        )
        assertEquals("every finance key has one canonical template", expected.keys, bodies.keys)
        for ((key, template) in expected) {
            assertKeyRegistered(key)
            assertEquals("English template for $key", template, bodies[key])
            if (ExplanationFormat.indices(template).isEmpty()) {
                assertEquals("static $key must not carry args", template, EngineErrorFallback.resolve(template, emptyList(), "fallback"))
            }
        }
    }

    @Test
    fun currencyErrorsKeepEnglishAndArgParity() {
        val bodies = englishBodies()
        val snapshot = RatesSnapshot("USD", mapOf("EUR" to BigDecimal("0.9")), 0L, 0L, "test")

        assertResolved(
            bodies,
            CurrencyEngine.convert(BigDecimal.ONE, "XXX", "EUR", snapshot) as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_UNKNOWN_CURRENCY,
            "Unknown currency XXX",
        )
        assertResolved(
            bodies,
            CurrencyEngine.convert(BigDecimal.ONE, "USD", "XXX", snapshot) as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_UNKNOWN_CURRENCY,
            "Unknown currency XXX",
        )
        assertResolved(
            bodies,
            CurrencyEngine.roundToMinorUnits(BigDecimal.ONE, "XXX") as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_UNKNOWN_CURRENCY,
            "Unknown currency XXX",
        )
        assertResolved(
            bodies,
            CurrencyEngine.convert(BigDecimal("-1"), "USD", "EUR", snapshot) as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_AMOUNT_NEGATIVE,
            "Amount must not be negative",
        )
        assertResolved(
            bodies,
            CurrencyEngine.convert(BigDecimal.ONE, "USD", "CHF", snapshot) as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_NO_RATE,
            "No exchange rate available for CHF",
        )
        val zeroRate = snapshot.copy(rates = mapOf("EUR" to BigDecimal.ZERO))
        assertResolved(
            bodies,
            CurrencyEngine.convert(BigDecimal.ONE, "USD", "EUR", zeroRate) as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_RATE_NOT_POSITIVE,
            "The rate for EUR is not positive",
        )
        assertResolved(
            bodies,
            CurrencyEngine.percentChange(BigDecimal.ZERO, BigDecimal.ONE) as CalcResult.Err,
            EngineErrorKeysFinance.CURRENCY_STARTING_RATE_ZERO,
            "The starting rate is zero",
        )
    }

    @Test
    fun rateProviderErrorsKeepEnglishAndArgParity() {
        val bodies = englishBodies()

        assertResolved(
            bodies,
            RateParser.parse("""{"result":"error"}""", 0L) as CalcResult.Err,
            EngineErrorKeysFinance.RATES_PROVIDER_ERROR,
            "Rate provider reported an error",
        )
        assertResolved(
            bodies,
            RateParser.parse("""{"result":"success","base_code":"USD"}""", 0L) as CalcResult.Err,
            EngineErrorKeysFinance.RATES_DATA_MISSING,
            "Rate data was missing from the provider response",
        )
        assertResolved(
            bodies,
            RateParser.parse("""{"result":"success","base_code":"USD","rates":{}}""", 0L) as CalcResult.Err,
            EngineErrorKeysFinance.RATES_NO_USABLE_RATES,
            "The provider returned no usable rates",
        )
        assertResolved(
            bodies,
            RateParser.parse("not json", 0L) as CalcResult.Err,
            EngineErrorKeysFinance.RATES_UNREADABLE,
            "The exchange-rate data could not be read",
        )
        val snapshot = RatesSnapshot("USD", mapOf("EUR" to BigDecimal.ZERO), 0L, 0L, "test")
        assertResolved(
            bodies,
            RateParser.convert(BigDecimal.ONE, "XXX", "EUR", snapshot) as CalcResult.Err,
            EngineErrorKeysFinance.RATES_NO_RATE,
            "No rate available for XXX",
        )
        // rateFor(base) is always 1, so the zero-rate branch needs a non-base `from`.
        val zeroBaseSnapshot = RatesSnapshot("EUR", mapOf("USD" to BigDecimal.ZERO), 0L, 0L, "test")
        assertResolved(
            bodies,
            RateParser.convert(BigDecimal.ONE, "USD", "EUR", zeroBaseSnapshot) as CalcResult.Err,
            EngineErrorKeysFinance.RATES_RATE_ZERO,
            "The rate for USD is zero",
        )

        // A provider-supplied reason is external text: keep it verbatim, no carrier.
        val external = RateParser.parse(
            """{"result":"error","error-type":"unsupported-code"}""",
            0L,
        ) as CalcResult.Err
        assertEquals("unsupported-code", external.error.message)
        assertNull(external.error.l10n)

        // The locally supplied default is localizable; exercise its static template.
        assertKeyRegistered(EngineErrorKeysFinance.RATES_INVALID_CODE)
        assertEquals(RateLimits.INVALID_CODE_MESSAGE, bodies[EngineErrorKeysFinance.RATES_INVALID_CODE])

        // HTTP status is notation: one positional arg reproduces the English bytes.
        val httpKey = EngineErrorKeysFinance.RATES_HTTP_ERROR
        val httpCarrier = EngineErrorMessage(httpKey, listOf(503))
        assertEquals(1, ExplanationFormat.indices(bodies[httpKey]!!).size)
        assertEquals(
            "Exchange-rate service returned HTTP 503",
            EngineErrorFallback.resolve(bodies[httpKey], httpCarrier.args, "fallback"),
        )
    }

    @Test
    fun interestErrorsKeepEnglishAndArgParity() {
        val bodies = englishBodies()
        val one = BigDecimal.ONE
        val minus = BigDecimal("-1")

        assertResolved(
            bodies,
            InterestEngine.simple(minus, one, one) as CalcResult.Err,
            EngineErrorKeysFinance.INTEREST_PRINCIPAL_NEGATIVE,
            "Principal must not be negative",
        )
        assertResolved(
            bodies,
            InterestEngine.simple(one, minus, one) as CalcResult.Err,
            EngineErrorKeysFinance.INTEREST_RATE_NEGATIVE,
            "Rate must not be negative",
        )
        assertResolved(
            bodies,
            InterestEngine.simple(one, one, minus) as CalcResult.Err,
            EngineErrorKeysFinance.INTEREST_DURATION_NEGATIVE,
            "Duration must not be negative",
        )
        assertResolved(
            bodies,
            InterestEngine.compound(
                one, one, one, CompoundFrequency.ANNUAL,
                ContributionPlan(minus, CompoundFrequency.MONTHLY),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.INTEREST_CONTRIBUTION_NEGATIVE,
            "Contribution amount must not be negative",
        )
        assertResolved(
            bodies,
            InterestEngine.compound(
                one, one, one, CompoundFrequency.ANNUAL,
                ContributionPlan(one, CompoundFrequency.CONTINUOUS),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.INTEREST_CONTRIBUTION_CONTINUOUS,
            "Regular contributions need a periodic frequency, not continuous compounding",
        )
        assertResolved(
            bodies,
            InterestEngine.effectiveAnnualRatePct(minus, CompoundFrequency.ANNUAL) as CalcResult.Err,
            EngineErrorKeysFinance.INTEREST_RATE_NEGATIVE,
            "Rate must not be negative",
        )
    }

    @Test
    fun loanErrorsKeepEnglishAndArgParity() {
        val bodies = englishBodies()
        val one = BigDecimal.ONE

        assertResolved(
            bodies,
            LoanEngine.compute(LoanEngine.LoanInput(BigDecimal.ZERO, one, numberOfPayments = 12)) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_PRINCIPAL_POSITIVE,
            "Principal must be greater than zero",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(LoanEngine.LoanInput(BigDecimal("1000"), BigDecimal("-1"), numberOfPayments = 12)) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_RATE_NEGATIVE,
            "Interest rate must not be negative",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(LoanEngine.LoanInput(BigDecimal("1000"), one, numberOfPayments = 12, paymentsPerYear = 0)) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_PPY_RANGE,
            "Payments per year must be between 1 and 366",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(
                LoanEngine.LoanInput(BigDecimal("1000"), one, numberOfPayments = 12, extraPerPeriod = BigDecimal("-1")),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_EXTRA_NEGATIVE,
            "Extra payment must not be negative",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(
                LoanEngine.LoanInput(BigDecimal("1000"), one, numberOfPayments = 12, oneOffExtra = BigDecimal("-1")),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_ONEOFF_NEGATIVE,
            "One-off extra payment must not be negative",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(LoanEngine.LoanInput(BigDecimal("1000"), one)) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_TERM_OR_PAYMENTS,
            "Enter a term or a number of payments",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(
                LoanEngine.LoanInput(BigDecimal("1000"), one, termYears = BigDecimal("-1"), numberOfPayments = 12),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_TERM_NEGATIVE,
            "Term must not be negative",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(LoanEngine.LoanInput(BigDecimal("1000"), one, numberOfPayments = 0)) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_AT_LEAST_ONE_PAYMENT,
            "The loan must have at least one payment",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(
                LoanEngine.LoanInput(BigDecimal("1000"), one, numberOfPayments = LoanEngine.MAX_PERIODS + 1),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_TERM_TOO_LONG,
            "The term is too long (at most 12000 payments)",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(
                LoanEngine.LoanInput(
                    BigDecimal("1000"), one, numberOfPayments = 12,
                    oneOffExtra = one, oneOffAtPeriod = 13,
                ),
            ) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_ONEOFF_PERIOD_RANGE,
            "The one-off payment period must be between 1 and 12",
        )
        assertResolved(
            bodies,
            LoanEngine.compute(LoanEngine.LoanInput(BigDecimal("0.001"), one, numberOfPayments = 12)) as CalcResult.Err,
            EngineErrorKeysFinance.LOAN_PRINCIPAL_MIN,
            "Principal must be at least 0.01",
        )
    }

    @Test
    fun taxAndTipErrorsKeepEnglishAndArgParity() {
        val bodies = englishBodies()
        val one = BigDecimal.ONE

        assertResolved(
            bodies,
            TaxEngine.addTax(BigDecimal("-1"), one) as CalcResult.Err,
            EngineErrorKeysFinance.TAX_AMOUNT_NEGATIVE,
            "Amount must not be negative",
        )
        assertResolved(
            bodies,
            TaxEngine.addTax(one, BigDecimal("-1")) as CalcResult.Err,
            EngineErrorKeysFinance.TAX_RATE_NEGATIVE,
            "Rate must not be negative",
        )
        assertResolved(
            bodies,
            TaxEngine.addComponents(one, emptyList()) as CalcResult.Err,
            EngineErrorKeysFinance.TAX_COMPONENTS_REQUIRED,
            "Add at least one tax component",
        )
        assertResolved(
            bodies,
            TaxEngine.extractComponents(one, emptyList()) as CalcResult.Err,
            EngineErrorKeysFinance.TAX_COMPONENTS_REQUIRED,
            "Add at least one tax component",
        )

        fun tip(
            bill: BigDecimal = one,
            tax: BigDecimal = BigDecimal.ZERO,
            pct: BigDecimal = BigDecimal("15"),
            people: Int = 1,
        ) = TipEngine.calculate(
            TipEngine.TipInput(
                bill = bill, tax = tax, tipPct = pct, people = people,
                tipOnPreTax = true, rounding = TipEngine.RoundingOption.NONE,
            ),
        )

        assertResolved(
            bodies,
            tip(bill = BigDecimal("-1")) as CalcResult.Err,
            EngineErrorKeysFinance.TIP_BILL_NEGATIVE,
            "Bill must not be negative",
        )
        assertResolved(
            bodies,
            tip(tax = BigDecimal("-1")) as CalcResult.Err,
            EngineErrorKeysFinance.TIP_TAX_NEGATIVE,
            "Tax must not be negative",
        )
        assertResolved(
            bodies,
            tip(pct = BigDecimal("-1")) as CalcResult.Err,
            EngineErrorKeysFinance.TIP_PERCENTAGE_NEGATIVE,
            "Tip percentage must not be negative",
        )
        assertResolved(
            bodies,
            tip(people = 0) as CalcResult.Err,
            EngineErrorKeysFinance.TIP_AT_LEAST_ONE_PERSON,
            "At least one person is required",
        )
        assertResolved(
            bodies,
            tip(people = TipEngine.MAX_PEOPLE + 1) as CalcResult.Err,
            EngineErrorKeysFinance.TIP_MAX_PEOPLE,
            "At most 999 people can share one bill",
        )
    }

    @Test
    fun unitPriceErrorsAndRejectionsKeepEnglishAndArgParity() {
        val bodies = englishBodies()
        val one = BigDecimal.ONE

        fun product(
            name: String = "Item",
            price: BigDecimal = one,
            quantity: BigDecimal = one,
            unit: PriceUnit = PriceUnit.KILOGRAM,
            discount: BigDecimal = BigDecimal.ZERO,
        ) = ProductInput(name, price, quantity, unit, discount)

        assertResolved(
            bodies,
            UnitPriceEngine.normalise(product(quantity = BigDecimal.ZERO)) as CalcResult.Err,
            EngineErrorKeysFinance.UNIT_PRICE_QUANTITY_POSITIVE,
            "Quantity must be greater than zero",
        )
        assertResolved(
            bodies,
            UnitPriceEngine.normalise(product(price = BigDecimal("-1"))) as CalcResult.Err,
            EngineErrorKeysFinance.UNIT_PRICE_PRICE_NEGATIVE,
            "Price must not be negative",
        )
        assertResolved(
            bodies,
            UnitPriceEngine.normalise(product(discount = BigDecimal("100"))) as CalcResult.Err,
            EngineErrorKeysFinance.UNIT_PRICE_DISCOUNT_RANGE,
            "Discount must be between 0 and 100",
        )
        assertResolved(
            bodies,
            UnitPriceEngine.compare(Measure.MASS, emptyList()) as CalcResult.Err,
            EngineErrorKeysFinance.UNIT_PRICE_PRODUCTS_REQUIRED,
            "Add at least one product to compare",
        )

        val cross = UnitPriceEngine.compare(
            Measure.MASS, listOf(product(name = "Milk", unit = PriceUnit.LITRE)),
        ) as CalcResult.Err
        assertResolved(
            bodies,
            cross,
            EngineErrorKeysFinance.UNIT_PRICE_CROSS_DIMENSION,
            "Milk is measured in volume (L); it cannot be compared with mass (kg)",
        )

        val rejected = UnitPriceEngine.compare(
            Measure.MASS, listOf(product(name = "Flour", quantity = BigDecimal.ZERO)),
        ) as CalcResult.Err
        assertResolved(
            bodies,
            rejected,
            EngineErrorKeysFinance.UNIT_PRICE_REJECTED,
            "Flour: Quantity must be greater than zero",
        )
        val carrier = rejected.error.l10n!!
        assertEquals(listOf("Flour", "Quantity must be greater than zero"), carrier.args)
    }

    @Test
    fun unresolvedKeysAndBadArgumentsStillFallBackToEnglish() {
        assertNull(EngineErrorRes.idFor("error_finance_currency_does_not_exist"))
        assertEquals(
            "English",
            EngineErrorFallback.resolve(null as EngineErrorMessage?, "%1\$s", "English"),
        )
        val badArgs = EngineErrorMessage(
            EngineErrorKeysFinance.UNIT_PRICE_CROSS_DIMENSION,
            listOf("Milk"),
        )
        assertEquals(
            "English",
            EngineErrorFallback.resolve(
                badArgs,
                englishBodies()[badArgs.key],
                "English",
            ),
        )
    }
}
