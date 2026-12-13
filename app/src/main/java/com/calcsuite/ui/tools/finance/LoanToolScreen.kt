package com.calcsuite.ui.tools.finance

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.finance.LoanEngine
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.FinanceExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineString
import java.math.BigDecimal

/** A payment frequency offered by the form; a null [periodsPerYear] means custom. */
private data class PaymentFrequency(
    val id: String,
    @StringRes val labelRes: Int,
    val periodsPerYear: Int?,
    @StringRes val unitRes: Int,
)

private val FREQUENCIES = listOf(
    PaymentFrequency("12", R.string.tools_finance_loan_monthly, 12, R.string.tools_finance_unit_per_month),
    PaymentFrequency("24", R.string.tools_finance_loan_semi_monthly, 24, R.string.tools_finance_unit_twice_a_month),
    PaymentFrequency("26", R.string.tools_finance_loan_bi_weekly, 26, R.string.tools_finance_unit_every_2_weeks),
    PaymentFrequency("52", R.string.tools_finance_loan_weekly, 52, R.string.tools_finance_unit_per_week),
    PaymentFrequency("4", R.string.tools_finance_loan_quarterly, 4, R.string.tools_finance_unit_per_quarter),
    PaymentFrequency("2", R.string.tools_finance_loan_semi_annual, 2, R.string.tools_finance_unit_per_half_year),
    PaymentFrequency("1", R.string.tools_finance_loan_annual, 1, R.string.tools_finance_unit_per_year),
    PaymentFrequency("custom", R.string.tools_finance_loan_custom, null, R.string.tools_finance_unit_per_period),
)

/**
 * Fixed-rate loan calculator: level payment, payoff time, total interest and a
 * period-by-period amortisation schedule, plus a what-if comparison when extra
 * payments are added. All money math is tracked in whole cents.
 */
@Composable
fun LoanToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val paymentLabel = stringResource(R.string.tools_finance_loan_payment_clipboard_label)
    val totalPaidLabel = stringResource(R.string.tools_finance_loan_total_paid)
    val totalInterestLabel = stringResource(R.string.tools_finance_loan_total_interest)
    val interestSavedLabel = stringResource(R.string.tools_finance_loan_interest_saved)

    var principal by rememberSaveable { mutableStateOf(args.prefill("principal") ?: "200000") }
    var rate by rememberSaveable { mutableStateOf(args.prefill("rate") ?: "5") }
    var termMode by rememberSaveable { mutableStateOf(args.prefill("termMode") ?: "years") }
    var termYears by rememberSaveable { mutableStateOf(args.prefill("termYears") ?: "30") }
    var termPayments by rememberSaveable { mutableStateOf(args.prefill("termPayments") ?: "360") }
    var frequencyId by rememberSaveable { mutableStateOf(args.prefill("frequencyId") ?: "12") }
    var customPpy by rememberSaveable { mutableStateOf(args.prefill("customPpy") ?: "12") }
    var extraPerPeriod by rememberSaveable { mutableStateOf(args.prefill("extraPerPeriod") ?: "") }
    var oneOffExtra by rememberSaveable { mutableStateOf(args.prefill("oneOffExtra") ?: "") }
    var oneOffAtPeriod by rememberSaveable { mutableStateOf(args.prefill("oneOffAtPeriod") ?: "1") }
    var scheduleLimitId by rememberSaveable { mutableStateOf("24") }

    val principalValue = Num.parseOrNull(principal)
    val rateValue = Num.parseOrNull(rate)
    val termYearsValue = Num.parseOrNull(termYears)
    val termPaymentsBig = Num.parseIntOrNull(termPayments)
    val termPaymentsValue = termPaymentsBig?.let {
        if (it.bitLength() > 31) Int.MAX_VALUE else it.toInt()
    }
    val frequency = FREQUENCIES.firstOrNull { it.id == frequencyId } ?: FREQUENCIES.first()
    val frequencyLabel = stringResource(frequency.labelRes)
    val frequencyUnit = stringResource(frequency.unitRes)
    val frequencyOptions = FREQUENCIES.map { Option(it.id, stringResource(it.labelRes)) }
    val customPpyBig = Num.parseIntOrNull(customPpy)
    val customPpyValue = customPpyBig?.let {
        if (it.bitLength() > 31) Int.MAX_VALUE else it.toInt()
    }
    val periodsPerYear = frequency.periodsPerYear ?: customPpyValue
    val extraValue = if (extraPerPeriod.isBlank()) BigDecimal.ZERO else Num.parseOrNull(extraPerPeriod)
    val oneOffValue = if (oneOffExtra.isBlank()) BigDecimal.ZERO else Num.parseOrNull(oneOffExtra)
    val oneOffPeriodBig = Num.parseIntOrNull(oneOffAtPeriod)
    val oneOffPeriodValue = oneOffPeriodBig?.let {
        if (it.bitLength() > 31) Int.MAX_VALUE else it.toInt()
    }

    val principalError = when {
        principal.isBlank() -> stringResource(R.string.tools_finance_loan_error_amount_required)
        principalValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        principalValue.signum() <= 0 -> stringResource(R.string.tools_finance_loan_error_principal_positive)
        else -> null
    }
    val rateError = when {
        rate.isBlank() -> stringResource(R.string.tools_finance_loan_error_rate_required)
        rateValue == null -> stringResource(R.string.tools_finance_error_valid_rate)
        rateValue.signum() < 0 -> stringResource(R.string.tools_finance_loan_error_rate_negative)
        else -> null
    }
    val termError = when (termMode) {
        "years" -> when {
            termYears.isBlank() -> stringResource(R.string.tools_finance_loan_error_term_required)
            termYearsValue == null -> stringResource(R.string.tools_finance_loan_error_valid_years)
            termYearsValue.signum() <= 0 -> stringResource(R.string.tools_finance_loan_error_term_positive)
            else -> null
        }
        else -> when {
            termPayments.isBlank() -> stringResource(R.string.tools_finance_loan_error_payments_required)
            termPaymentsValue == null -> stringResource(R.string.tools_finance_error_whole_number)
            termPaymentsValue <= 0 -> stringResource(R.string.tools_finance_loan_error_at_least_one_payment)
            else -> null
        }
    }
    val ppyError = when {
        frequency.periodsPerYear != null -> null
        customPpy.isBlank() -> stringResource(R.string.tools_finance_loan_error_ppy_required)
        customPpyValue == null -> stringResource(R.string.tools_finance_error_whole_number)
        customPpyValue !in 1..366 -> stringResource(R.string.tools_finance_loan_error_ppy_range)
        else -> null
    }
    val extraError = when {
        extraPerPeriod.isBlank() -> null
        extraValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        extraValue.signum() < 0 -> stringResource(R.string.tools_finance_loan_error_extra_negative)
        else -> null
    }
    val oneOffError = when {
        oneOffExtra.isBlank() -> null
        oneOffValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        oneOffValue.signum() < 0 -> stringResource(R.string.tools_finance_loan_error_oneoff_negative)
        else -> null
    }
    val oneOffPeriodError = when {
        oneOffExtra.isBlank() || oneOffPeriodBig == null -> null
        oneOffPeriodValue == null -> stringResource(R.string.tools_finance_error_whole_number)
        oneOffPeriodValue < 1 -> stringResource(R.string.tools_finance_loan_error_min_one)
        else -> null
    }

    val input = if (
        principalValue != null && rateValue != null &&
        periodsPerYear != null && periodsPerYear in 1..366 &&
        principalError == null && rateError == null && ppyError == null &&
        termError == null && extraError == null && oneOffError == null && oneOffPeriodError == null &&
        (if (termMode == "years") termYearsValue != null else termPaymentsValue != null)
    ) {
        LoanEngine.LoanInput(
            principal = principalValue,
            annualRatePct = rateValue,
            termYears = if (termMode == "years") termYearsValue else null,
            numberOfPayments = if (termMode == "payments") termPaymentsValue else null,
            paymentsPerYear = periodsPerYear,
            extraPerPeriod = extraValue ?: BigDecimal.ZERO,
            oneOffExtra = oneOffValue ?: BigDecimal.ZERO,
            oneOffAtPeriod = oneOffPeriodValue ?: 1,
            includeSchedule = true,
        )
    } else {
        null
    }
    val result: CalcResult<LoanEngine.LoanResult>? = input?.let { LoanEngine.compute(it) }
    val loan = (result as? CalcResult.Ok<LoanEngine.LoanResult>)?.value
    val resultError = (result as? CalcResult.Err)?.error
    val hasExtras = (extraValue ?: BigDecimal.ZERO).signum() > 0 || (oneOffValue ?: BigDecimal.ZERO).signum() > 0
    val baseResult: CalcResult<LoanEngine.LoanResult>? = if (input != null && hasExtras) {
        LoanEngine.compute(input.copy(extraPerPeriod = BigDecimal.ZERO, oneOffExtra = BigDecimal.ZERO))
    } else {
        null
    }
    val baseLoan = (baseResult as? CalcResult.Ok<LoanEngine.LoanResult>)?.value

    // Explainer text is resolved once at this seam. Result tables and the
    // interactive amortisation-schedule panel stay outside the shared card.
    val loanCaption = loan?.let {
        stringResource(
            R.string.tools_finance_loan_payoff_caption,
            payoffLabel(it.payoffPeriods, periodsPerYear ?: 12),
            it.payoffPeriods,
        )
    }
    val loanSteps = if (loan != null) {
        listOf(
            stringResource(
                R.string.tools_finance_loan_step_rate,
                fmt.num(rateValue ?: BigDecimal.ZERO, precision = 4),
                periodsPerYear ?: 12,
                fmt.num(
                    (rateValue ?: BigDecimal.ZERO)
                        .divide(BigDecimal("100"), LoanEngine.MC)
                        .divide(BigDecimal.valueOf((periodsPerYear ?: 12).toLong()), LoanEngine.MC),
                    precision = 8,
                ),
            ),
            stringResource(
                R.string.tools_finance_loan_step_payments,
                loan.contractualPayments,
            ),
            stringResource(
                R.string.tools_finance_loan_step_payment_localized,
                stringResource(R.string.tools_finance_token_payment),
                fmt.num(loan.scheduledPayment, precision = maxOf(fmt.precision, 10)),
                frequencyUnit,
            ),
        )
    } else {
        emptyList()
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        NumberField(
            label = stringResource(R.string.tools_finance_loan_amount),
            value = principal,
            onValueChange = { principal = it },
            error = principalError,
            placeholder = "200000",
        )
        NumberField(
            label = stringResource(R.string.tools_finance_annual_interest_rate),
            value = rate,
            onValueChange = { rate = it },
            unit = "%",
            error = rateError,
            placeholder = "5",
        )
        SelectField(
            label = stringResource(R.string.tools_finance_loan_payment_frequency),
            options = frequencyOptions,
            selected = frequencyId,
            onSelect = { frequencyId = it },
        )
        if (frequency.periodsPerYear == null) {
            NumberField(
                label = stringResource(R.string.tools_finance_loan_payments_per_year),
                value = customPpy,
                onValueChange = { customPpy = it },
                integerOnly = true,
                error = ppyError,
                placeholder = "12",
            )
        }
        SegmentedChoice(
            options = listOf(
                "years" to stringResource(R.string.tools_finance_loan_term_years),
                "payments" to stringResource(R.string.tools_finance_loan_no_of_payments),
            ),
            selected = termMode,
            onSelect = { termMode = it },
            label = stringResource(R.string.tools_finance_loan_term),
        )
        if (termMode == "years") {
            NumberField(
                label = stringResource(R.string.tools_finance_loan_term_field),
                value = termYears,
                onValueChange = { termYears = it },
                unit = stringResource(R.string.tools_finance_unit_years),
                error = termError,
                placeholder = "30",
            )
        } else {
            NumberField(
                label = stringResource(R.string.tools_finance_loan_number_of_payments),
                value = termPayments,
                onValueChange = { termPayments = it },
                integerOnly = true,
                error = termError,
                placeholder = "360",
            )
        }

        ExpandablePanel(title = stringResource(R.string.tools_finance_loan_extra_payments)) {
            NumberField(
                label = stringResource(R.string.tools_finance_loan_extra_per_payment),
                value = extraPerPeriod,
                onValueChange = { extraPerPeriod = it },
                error = extraError,
                placeholder = "0",
            )
            NumberField(
                label = stringResource(R.string.tools_finance_loan_oneoff_extra),
                value = oneOffExtra,
                onValueChange = { oneOffExtra = it },
                error = oneOffError,
                placeholder = "0",
            )
            NumberField(
                label = stringResource(R.string.tools_finance_loan_oneoff_period),
                value = oneOffAtPeriod,
                onValueChange = { oneOffAtPeriod = it },
                integerOnly = true,
                error = oneOffPeriodError,
                placeholder = "1",
            )
        }

        val savedTitle = stringResource(
            if (hasExtras) R.string.tools_finance_loan_saved_extras
            else R.string.tools_finance_loan_saved_base,
            Num.formatForCopy(principalValue ?: BigDecimal.ZERO),
            Num.formatForCopy(rateValue ?: BigDecimal.ZERO),
            frequencyLabel,
            loan?.contractualPayments ?: 0,
        )
        ResultCard(
            label = stringResource(R.string.tools_finance_loan_scheduled_payment),
            value = loan?.let { fmt.num(it.scheduledPayment, precision = maxOf(fmt.precision, 10)) },
            unit = frequencyUnit,
            caption = loanCaption,
            error = resultError?.let { localizedEngineError(it) },
            onCopy = { copy(it, paymentLabel) },
            copyValue = loan?.let { Num.formatForCopy(it.scheduledPayment) },
            onSave = loan?.let { saved ->
                {
                    args.onRecord.record(
                        savedTitle,
                        "${fmt.num(saved.scheduledPayment, precision = maxOf(fmt.precision, 10))} " +
                            frequencyUnit,
                        mapOf(
                            "principal" to principal,
                            "rate" to rate,
                            "termMode" to termMode,
                            "termYears" to termYears,
                            "termPayments" to termPayments,
                            "frequencyId" to frequencyId,
                            "customPpy" to customPpy,
                            "extraPerPeriod" to extraPerPeriod,
                            "oneOffExtra" to oneOffExtra,
                            "oneOffAtPeriod" to oneOffAtPeriod,
                        ),
                    )
                }
            },
        )

        if (loan != null) {
            SectionCard(title = stringResource(R.string.tools_finance_loan_totals)) {
                ResultRow(
                    label = stringResource(R.string.tools_finance_principal),
                    value = fmt.num(loan.principal, precision = maxOf(fmt.precision, 10)),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_loan_total_paid),
                    value = fmt.num(loan.totalPaid, precision = maxOf(fmt.precision, 10)),
                    onCopy = { copy(Num.formatForCopy(loan.totalPaid), totalPaidLabel) },
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_loan_total_interest),
                    value = fmt.num(loan.totalInterest, precision = maxOf(fmt.precision, 10)),
                    emphasis = true,
                    onCopy = { copy(Num.formatForCopy(loan.totalInterest), totalInterestLabel) },
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_loan_payoff_time),
                    value = payoffLabel(loan.payoffPeriods, periodsPerYear ?: 12),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_loan_contractual_payments),
                    value = loan.contractualPayments.toString(),
                )
                if (loan.zeroInterest) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_interest_label),
                        value = stringResource(R.string.tools_finance_loan_zero_interest_value),
                    )
                }
                loan.schedule.lastOrNull()?.let { last ->
                    ResultRow(
                        label = stringResource(R.string.tools_finance_loan_final_payment),
                        value = fmt.num(last.payment, precision = maxOf(fmt.precision, 10)),
                    )
                }
            }

            if (baseLoan != null) {
                val interestSaved = baseLoan.totalInterest.subtract(loan.totalInterest)
                val periodsSaved = baseLoan.payoffPeriods - loan.payoffPeriods
                SectionCard(title = stringResource(R.string.tools_finance_loan_extra_effect_title)) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_loan_interest_saved),
                        value = fmt.num(interestSaved, precision = maxOf(fmt.precision, 10)),
                        emphasis = true,
                        onCopy = { copy(Num.formatForCopy(interestSaved), interestSavedLabel) },
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_loan_payoff_shortened),
                        value = stringResource(
                            R.string.tools_finance_loan_shortened_value,
                            payoffLabel(periodsSaved.coerceAtLeast(0), periodsPerYear ?: 12),
                            periodsSaved.coerceAtLeast(0),
                        ),
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_loan_without_extras),
                        value = fmt.num(baseLoan.totalInterest, precision = maxOf(fmt.precision, 10)),
                        unit = stringResource(R.string.tools_finance_loan_total_interest_unit),
                    )
                }
            }

            StepsCard(steps = loanSteps)

            ExpandablePanel(
                title = pluralStringResource(
                    R.plurals.tools_finance_loan_schedule_title,
                    loan.schedule.size,
                    loan.schedule.size,
                ),
            ) {
                SegmentedChoice(
                    options = listOf(
                        "12" to "12",
                        "24" to "24",
                        "60" to "60",
                        "all" to stringResource(R.string.tools_finance_all),
                    ),
                    selected = scheduleLimitId,
                    onSelect = { scheduleLimitId = it },
                    label = stringResource(R.string.tools_finance_loan_show_periods),
                )
                val visible = when (scheduleLimitId) {
                    "12" -> loan.schedule.take(12)
                    "24" -> loan.schedule.take(24)
                    "60" -> loan.schedule.take(60)
                    else -> loan.schedule
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                ) {
                    items(visible, key = { it.period }) { row ->
                        ResultRow(
                            label = stringResource(R.string.tools_finance_loan_period, row.period),
                            value = fmt.num(row.payment, precision = maxOf(fmt.precision, 10)),
                            unit = stringResource(
                                R.string.tools_finance_loan_schedule_detail,
                                fmt.num(row.interest, precision = maxOf(fmt.precision, 10)),
                                fmt.num(row.balance, precision = maxOf(fmt.precision, 10)),
                            ),
                        )
                    }
                }
                LoanEngine.scheduleNote(loan)?.let { note ->
                    InfoNote(localizedEngineString(FinanceExplanationProse.text(note), note))
                }
            }
        }

        InfoNote(localizedEngineString(FinanceExplanationProse.text(LoanEngine.DISCLAIMER), LoanEngine.DISCLAIMER))

        val loanFormula = stringResource(
            R.string.explain_finance_loan_formula_payment,
            stringResource(R.string.tools_finance_token_payment),
        )
        val loanMethod = stringResource(R.string.explain_finance_loan_explanation, "HALF_UP")
        val loanVariables = listOf(
            "P" to stringResource(R.string.explain_finance_loan_var_p),
            "i" to stringResource(R.string.explain_finance_loan_var_i),
            "n" to stringResource(R.string.explain_finance_loan_var_n),
        )
        ExplanationCards(
            explanation = FinanceExplanations.build(
                FinanceExplanations.Content(
                    definition = args.tool.description,
                    formula = loanFormula,
                    symbols = loanVariables,
                    method = loanMethod,
                    steps = loanSteps,
                    interpretation = loanCaption,
                    limitations = localizedEngineString(
                        FinanceExplanationProse.text(LoanEngine.DISCLAIMER),
                        LoanEngine.DISCLAIMER,
                    ),
                ),
            ),
        )
    }
}

/** Resolve the engine's payoff label (including "Unavailable") for the current locale. */
@Composable
private fun payoffLabel(periods: Int, paymentsPerYear: Int): String {
    val english = LoanEngine.payoffLabel(periods, paymentsPerYear)
    return localizedEngineString(FinanceExplanationProse.text(english), english)
}
