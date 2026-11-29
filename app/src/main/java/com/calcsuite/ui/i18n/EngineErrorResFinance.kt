package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `finance` category.
 *
 * This is the only registry file a finance agent edits. Add one entry per
 * localized call site:
 *
 *     "error_finance_<tool>_<code>" to R.string.error_finance_<tool>_<code>
 *
 * then add `import com.calcsuite.R` above this object and append the matching
 * English `<string>` to `res/values/strings_errors_finance.xml`.
 * [EngineErrorRes] merges every category automatically; nothing in the shared
 * facade needs to change.
 */
object EngineErrorResFinance : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        // CurrencyEngine
        "error_finance_currency_unknown_currency" to R.string.error_finance_currency_unknown_currency,
        "error_finance_currency_amount_negative" to R.string.error_finance_currency_amount_negative,
        "error_finance_currency_no_rate" to R.string.error_finance_currency_no_rate,
        "error_finance_currency_rate_not_positive" to R.string.error_finance_currency_rate_not_positive,
        "error_finance_currency_starting_rate_zero" to R.string.error_finance_currency_starting_rate_zero,

        // CurrencyRepository / RateParser
        "error_finance_rates_provider_error" to R.string.error_finance_rates_provider_error,
        "error_finance_rates_data_missing" to R.string.error_finance_rates_data_missing,
        "error_finance_rates_no_usable_rates" to R.string.error_finance_rates_no_usable_rates,
        "error_finance_rates_unreadable" to R.string.error_finance_rates_unreadable,
        "error_finance_rates_no_rate" to R.string.error_finance_rates_no_rate,
        "error_finance_rates_rate_zero" to R.string.error_finance_rates_rate_zero,
        "error_finance_rates_invalid_code" to R.string.error_finance_rates_invalid_code,
        "error_finance_rates_http_error" to R.string.error_finance_rates_http_error,
        "error_finance_rates_no_internet" to R.string.error_finance_rates_no_internet,
        "error_finance_rates_timeout" to R.string.error_finance_rates_timeout,
        "error_finance_rates_unreachable" to R.string.error_finance_rates_unreachable,

        // InterestEngine
        "error_finance_interest_contribution_negative" to R.string.error_finance_interest_contribution_negative,
        "error_finance_interest_contribution_continuous" to R.string.error_finance_interest_contribution_continuous,
        "error_finance_interest_result_overflow" to R.string.error_finance_interest_result_overflow,
        "error_finance_interest_contribution_rate_overflow" to R.string.error_finance_interest_contribution_rate_overflow,
        "error_finance_interest_effective_rate_overflow" to R.string.error_finance_interest_effective_rate_overflow,
        "error_finance_interest_rate_negative" to R.string.error_finance_interest_rate_negative,
        "error_finance_interest_principal_negative" to R.string.error_finance_interest_principal_negative,
        "error_finance_interest_duration_negative" to R.string.error_finance_interest_duration_negative,

        // LoanEngine
        "error_finance_loan_principal_positive" to R.string.error_finance_loan_principal_positive,
        "error_finance_loan_rate_negative" to R.string.error_finance_loan_rate_negative,
        "error_finance_loan_ppy_range" to R.string.error_finance_loan_ppy_range,
        "error_finance_loan_extra_negative" to R.string.error_finance_loan_extra_negative,
        "error_finance_loan_oneoff_negative" to R.string.error_finance_loan_oneoff_negative,
        "error_finance_loan_term_or_payments" to R.string.error_finance_loan_term_or_payments,
        "error_finance_loan_term_negative" to R.string.error_finance_loan_term_negative,
        "error_finance_loan_at_least_one_payment" to R.string.error_finance_loan_at_least_one_payment,
        "error_finance_loan_term_too_long" to R.string.error_finance_loan_term_too_long,
        "error_finance_loan_oneoff_period_range" to R.string.error_finance_loan_oneoff_period_range,
        "error_finance_loan_principal_min" to R.string.error_finance_loan_principal_min,
        "error_finance_loan_payment_rounds_to_zero" to R.string.error_finance_loan_payment_rounds_to_zero,
        "error_finance_loan_payment_below_interest" to R.string.error_finance_loan_payment_below_interest,
        "error_finance_loan_not_amortising" to R.string.error_finance_loan_not_amortising,

        // TaxEngine
        "error_finance_tax_components_required" to R.string.error_finance_tax_components_required,
        "error_finance_tax_amount_negative" to R.string.error_finance_tax_amount_negative,
        "error_finance_tax_rate_negative" to R.string.error_finance_tax_rate_negative,

        // TipEngine
        "error_finance_tip_bill_negative" to R.string.error_finance_tip_bill_negative,
        "error_finance_tip_tax_negative" to R.string.error_finance_tip_tax_negative,
        "error_finance_tip_percentage_negative" to R.string.error_finance_tip_percentage_negative,
        "error_finance_tip_at_least_one_person" to R.string.error_finance_tip_at_least_one_person,
        "error_finance_tip_max_people" to R.string.error_finance_tip_max_people,
        "error_finance_tip_total_overflow" to R.string.error_finance_tip_total_overflow,

        // UnitPriceEngine
        "error_finance_unit_price_quantity_positive" to R.string.error_finance_unit_price_quantity_positive,
        "error_finance_unit_price_price_negative" to R.string.error_finance_unit_price_price_negative,
        "error_finance_unit_price_discount_range" to R.string.error_finance_unit_price_discount_range,
        "error_finance_unit_price_products_required" to R.string.error_finance_unit_price_products_required,
        "error_finance_unit_price_cross_dimension" to R.string.error_finance_unit_price_cross_dimension,
        "error_finance_unit_price_rejected" to R.string.error_finance_unit_price_rejected,
        "error_finance_unit_price_none_comparable" to R.string.error_finance_unit_price_none_comparable,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
