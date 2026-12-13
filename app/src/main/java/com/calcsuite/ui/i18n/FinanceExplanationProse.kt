package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure engine-prose → resource-key mapping for one category. The English
 * literals stay in the engines; this file only carries stable keys and
 * already-formatted positional arguments. A null result keeps the English
 * item at the Compose seam.
 */
object FinanceExplanationProse {
    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^(.+?)\ is\ measured\ in\ (.+?)\ \((.+?)\);\ it\ cannot\ be\ compared\ with\ (.+?)\ \((.+?)\)$""") to { LocalizedText("""explain_finance_unit_price_rejected""", listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4], it.groupValues[5])) },
        Regex("""^Showing\ the\ first\ (.+?)\ of\ (.+?)\ periods\.$""") to { LocalizedText("""explain_finance_loan_schedule_note""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^Less than a month$""") to { LocalizedText("""explain_finance_loan_payoff_less_than_month""") },
        Regex("""^(.+?)\ years\ (.+?)\ months$""") to { LocalizedText("""explain_finance_loan_payoff_years_months""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^(.+?)\ years\ (.+?)\ month$""") to { LocalizedText("""explain_finance_loan_payoff_years_month""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^(.+?)\ year\ (.+?)\ months$""") to { LocalizedText("""explain_finance_loan_payoff_year_months""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^(.+?)\ year\ (.+?)\ month$""") to { LocalizedText("""explain_finance_loan_payoff_year_month""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^(.+?)\ minutes\ ago$""") to { LocalizedText("""explain_finance_currency_age_minutes_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ minute\ ago$""") to { LocalizedText("""explain_finance_currency_age_minute_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ months\ ago$""") to { LocalizedText("""explain_finance_currency_age_months_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ hours\ ago$""") to { LocalizedText("""explain_finance_currency_age_hours_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ month\ ago$""") to { LocalizedText("""explain_finance_currency_age_month_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ hour\ ago$""") to { LocalizedText("""explain_finance_currency_age_hour_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ days\ ago$""") to { LocalizedText("""explain_finance_currency_age_days_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ day\ ago$""") to { LocalizedText("""explain_finance_currency_age_day_ago""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ months$""") to { LocalizedText("""explain_finance_loan_payoff_months""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ month$""") to { LocalizedText("""explain_finance_loan_payoff_month""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ years$""") to { LocalizedText("""explain_finance_loan_payoff_years""", listOf(it.groupValues[1])) },
        Regex("""^(.+?)\ year$""") to { LocalizedText("""explain_finance_loan_payoff_year""", listOf(it.groupValues[1])) },
    )

    fun text(english: String): LocalizedText? {
        for ((regex, build) in PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return when (english) {
            """Estimate only. Fees, insurance, property taxes and rate changes are excluded, and the result is not a lender offer.""" -> LocalizedText("""explain_finance_loan_disclaimer""")
            """Every component rate is applied to the same pre-tax base and the results are added; no component is charged on another component's tax (no tax-on-tax compounding).""" -> LocalizedText("""explain_finance_tax_multi_note""")
            """Products measured in the same dimension can be compared (mass per kg, volume per L, count per item or length per m). Products in different dimensions cannot be compared.""" -> LocalizedText("""explain_finance_unit_price_cross_dimension_note""")
            """Unavailable""" -> LocalizedText("""explain_finance_loan_payoff_unavailable""")
            """just now""" -> LocalizedText("""explain_finance_currency_age_just_now""")
            else -> null
        }
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)
}
