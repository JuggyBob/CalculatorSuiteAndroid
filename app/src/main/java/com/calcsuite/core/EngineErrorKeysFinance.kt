package com.calcsuite.core

/**
 * Stable localization keys for finance engine errors.
 *
 * These are the finance-only counterpart of [EngineErrorKey]; keeping them in
 * their own append-only object lets the finance category migrate in parallel
 * without touching the shared key file. Every value is the Android resource
 * name in `res/values/strings_errors_finance.xml`, using
 * `error_finance_<tool>_<code>`. Pure Kotlin: no Android types, so engines can
 * reference the keys without depending on the UI layer.
 */
object EngineErrorKeysFinance {

    // CurrencyEngine
    const val CURRENCY_UNKNOWN_CURRENCY = "error_finance_currency_unknown_currency"
    const val CURRENCY_AMOUNT_NEGATIVE = "error_finance_currency_amount_negative"
    const val CURRENCY_NO_RATE = "error_finance_currency_no_rate"
    const val CURRENCY_RATE_NOT_POSITIVE = "error_finance_currency_rate_not_positive"
    const val CURRENCY_STARTING_RATE_ZERO = "error_finance_currency_starting_rate_zero"

    // CurrencyRepository / RateParser (finance exchange-rate provider)
    const val RATES_PROVIDER_ERROR = "error_finance_rates_provider_error"
    const val RATES_DATA_MISSING = "error_finance_rates_data_missing"
    const val RATES_NO_USABLE_RATES = "error_finance_rates_no_usable_rates"
    const val RATES_UNREADABLE = "error_finance_rates_unreadable"
    const val RATES_NO_RATE = "error_finance_rates_no_rate"
    const val RATES_RATE_ZERO = "error_finance_rates_rate_zero"
    const val RATES_INVALID_CODE = "error_finance_rates_invalid_code"
    const val RATES_HTTP_ERROR = "error_finance_rates_http_error"
    const val RATES_NO_INTERNET = "error_finance_rates_no_internet"
    const val RATES_TIMEOUT = "error_finance_rates_timeout"
    const val RATES_UNREACHABLE = "error_finance_rates_unreachable"

    // InterestEngine
    const val INTEREST_CONTRIBUTION_NEGATIVE = "error_finance_interest_contribution_negative"
    const val INTEREST_CONTRIBUTION_CONTINUOUS = "error_finance_interest_contribution_continuous"
    const val INTEREST_RESULT_OVERFLOW = "error_finance_interest_result_overflow"
    const val INTEREST_CONTRIBUTION_RATE_OVERFLOW = "error_finance_interest_contribution_rate_overflow"
    const val INTEREST_EFFECTIVE_RATE_OVERFLOW = "error_finance_interest_effective_rate_overflow"
    const val INTEREST_RATE_NEGATIVE = "error_finance_interest_rate_negative"
    const val INTEREST_PRINCIPAL_NEGATIVE = "error_finance_interest_principal_negative"
    const val INTEREST_DURATION_NEGATIVE = "error_finance_interest_duration_negative"

    // LoanEngine
    const val LOAN_PRINCIPAL_POSITIVE = "error_finance_loan_principal_positive"
    const val LOAN_RATE_NEGATIVE = "error_finance_loan_rate_negative"
    const val LOAN_PPY_RANGE = "error_finance_loan_ppy_range"
    const val LOAN_EXTRA_NEGATIVE = "error_finance_loan_extra_negative"
    const val LOAN_ONEOFF_NEGATIVE = "error_finance_loan_oneoff_negative"
    const val LOAN_TERM_OR_PAYMENTS = "error_finance_loan_term_or_payments"
    const val LOAN_TERM_NEGATIVE = "error_finance_loan_term_negative"
    const val LOAN_AT_LEAST_ONE_PAYMENT = "error_finance_loan_at_least_one_payment"
    const val LOAN_TERM_TOO_LONG = "error_finance_loan_term_too_long"
    const val LOAN_ONEOFF_PERIOD_RANGE = "error_finance_loan_oneoff_period_range"
    const val LOAN_PRINCIPAL_MIN = "error_finance_loan_principal_min"
    const val LOAN_PAYMENT_ROUNDS_TO_ZERO = "error_finance_loan_payment_rounds_to_zero"
    const val LOAN_PAYMENT_BELOW_INTEREST = "error_finance_loan_payment_below_interest"
    const val LOAN_NOT_AMORTISING = "error_finance_loan_not_amortising"

    // TaxEngine
    const val TAX_COMPONENTS_REQUIRED = "error_finance_tax_components_required"
    const val TAX_AMOUNT_NEGATIVE = "error_finance_tax_amount_negative"
    const val TAX_RATE_NEGATIVE = "error_finance_tax_rate_negative"

    // TipEngine
    const val TIP_BILL_NEGATIVE = "error_finance_tip_bill_negative"
    const val TIP_TAX_NEGATIVE = "error_finance_tip_tax_negative"
    const val TIP_PERCENTAGE_NEGATIVE = "error_finance_tip_percentage_negative"
    const val TIP_AT_LEAST_ONE_PERSON = "error_finance_tip_at_least_one_person"
    const val TIP_MAX_PEOPLE = "error_finance_tip_max_people"
    const val TIP_TOTAL_OVERFLOW = "error_finance_tip_total_overflow"

    // UnitPriceEngine
    const val UNIT_PRICE_QUANTITY_POSITIVE = "error_finance_unit_price_quantity_positive"
    const val UNIT_PRICE_PRICE_NEGATIVE = "error_finance_unit_price_price_negative"
    const val UNIT_PRICE_DISCOUNT_RANGE = "error_finance_unit_price_discount_range"
    const val UNIT_PRICE_PRODUCTS_REQUIRED = "error_finance_unit_price_products_required"
    const val UNIT_PRICE_CROSS_DIMENSION = "error_finance_unit_price_cross_dimension"
    const val UNIT_PRICE_REJECTED = "error_finance_unit_price_rejected"
    const val UNIT_PRICE_NONE_COMPARABLE = "error_finance_unit_price_none_comparable"
}
