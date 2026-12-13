package com.calcsuite.ui.tools.finance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.finance.CompoundFrequency
import com.calcsuite.engine.finance.ContributionPlan
import com.calcsuite.engine.finance.InterestEngine
import com.calcsuite.engine.finance.InterestMode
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
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedToken
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal
import java.math.RoundingMode

private val CONTRIBUTION_FREQUENCIES = CompoundFrequency.entries.filter { !it.isContinuous }

/**
 * A contribution error only blocks the result in Compound mode: the
 * contributions panel (and its error) exists only there, so gating the
 * Simple result on it would leave a bare "—" with no visible reason.
 */
internal fun contributionErrorBlocksResult(mode: InterestMode, hasContributionError: Boolean): Boolean =
    mode == InterestMode.COMPOUND && hasContributionError

/**
 * Simple and compound interest with optional scheduled contributions, the
 * effective annual rate (EAR/APY) and a year-by-year growth table. Continuous
 * compounding and fractional periods use a double-precision fallback for the
 * final step and are shown with the ≈ marker.
 */
@Composable
fun InterestToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val finalAmountLabel = stringResource(R.string.tools_finance_interest_final_amount)
    val interestEarnedLabel = stringResource(R.string.tools_finance_interest_earned)

    var modeId by rememberSaveable { mutableStateOf(args.prefill("modeId") ?: InterestMode.COMPOUND.id) }
    var principal by rememberSaveable { mutableStateOf(args.prefill("principal") ?: "1000") }
    var rate by rememberSaveable { mutableStateOf(args.prefill("rate") ?: "5") }
    var duration by rememberSaveable { mutableStateOf(args.prefill("duration") ?: "1") }
    var durationUnit by rememberSaveable { mutableStateOf(args.prefill("durationUnit") ?: "years") }
    var compoundingId by rememberSaveable { mutableStateOf(args.prefill("compoundingId") ?: CompoundFrequency.MONTHLY.id) }
    var contributionAmount by rememberSaveable { mutableStateOf(args.prefill("contributionAmount") ?: "") }
    var contributionFrequencyId by rememberSaveable { mutableStateOf(args.prefill("contributionFrequencyId") ?: CompoundFrequency.MONTHLY.id) }
    var contributionAtBeginning by rememberSaveable { mutableStateOf(args.prefill("contributionAtBeginning")?.toBooleanStrictOrNull() ?: false) }

    val mode = InterestMode.entries.firstOrNull { it.id == modeId } ?: InterestMode.COMPOUND
    val compounding = CompoundFrequency.byId(compoundingId) ?: CompoundFrequency.MONTHLY
    val contributionFrequency = CompoundFrequency.byId(contributionFrequencyId)
        ?: CompoundFrequency.MONTHLY

    val principalValue = Num.parseOrNull(principal)
    val rateValue = Num.parseOrNull(rate)
    val durationValue = Num.parseOrNull(duration)
    val durationYears = durationValue?.let {
        if (durationUnit == "months") InterestEngine.monthsToYears(it) else it
    }
    val contributionValue = if (contributionAmount.isBlank()) null else Num.parseOrNull(contributionAmount)

    val principalError = when {
        principal.isBlank() -> stringResource(R.string.tools_finance_error_principal_required)
        principalValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        principalValue.signum() < 0 -> stringResource(R.string.tools_finance_error_principal_negative)
        else -> null
    }
    val rateError = when {
        rate.isBlank() -> stringResource(R.string.tools_finance_error_rate_required)
        rateValue == null -> stringResource(R.string.tools_finance_error_valid_rate)
        rateValue.signum() < 0 -> stringResource(R.string.tools_finance_error_rate_negative)
        else -> null
    }
    val durationError = when {
        duration.isBlank() -> stringResource(R.string.tools_finance_error_duration_required)
        durationValue == null -> stringResource(R.string.tools_finance_error_valid_number)
        durationValue.signum() < 0 -> stringResource(R.string.tools_finance_error_duration_negative)
        else -> null
    }
    val contributionError = when {
        contributionAmount.isBlank() -> null
        contributionValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        contributionValue.signum() < 0 -> stringResource(R.string.tools_finance_error_contribution_negative)
        else -> null
    }

    val contributions = if (
        mode == InterestMode.COMPOUND &&
        contributionValue != null && contributionValue.signum() > 0 &&
        contributionError == null && !contributionFrequency.isContinuous
    ) {
        ContributionPlan(
            amount = contributionValue,
            frequency = contributionFrequency,
            atBeginning = contributionAtBeginning,
        )
    } else {
        null
    }

    val result: CalcResult<com.calcsuite.engine.finance.InterestResult>? = if (
        principalValue != null && rateValue != null && durationYears != null &&
        principalError == null && rateError == null && durationError == null &&
        !contributionErrorBlocksResult(mode, contributionError != null)
    ) {
        if (mode == InterestMode.SIMPLE) {
            InterestEngine.simple(principalValue, rateValue, durationYears)
        } else {
            InterestEngine.compound(principalValue, rateValue, durationYears, compounding, contributions)
        }
    } else {
        null
    }
    val value = (result as? CalcResult.Ok<com.calcsuite.engine.finance.InterestResult>)?.value
    val resultError = (result as? CalcResult.Err)?.error

    val comparison = if (
        mode == InterestMode.COMPOUND && contributions == null &&
        principalValue != null && rateValue != null && durationYears != null &&
        principalError == null && rateError == null && durationError == null
    ) {
        InterestEngine.compare(principalValue, rateValue, durationYears, compounding)
    } else {
        null
    }
    val comparisonValue = (comparison as? CalcResult.Ok<com.calcsuite.engine.finance.InterestComparison>)?.value

    val growthRows: List<Pair<Int, BigDecimal>> = if (
        value != null && principalValue != null && rateValue != null && durationYears != null
    ) {
        val wholeYears = try {
            durationYears.setScale(0, RoundingMode.FLOOR).intValueExact()
        } catch (_: ArithmeticException) {
            0
        }
        val capped = wholeYears.coerceAtMost(50)
        val step = maxOf(1, (capped + 9) / 10)
        val milestones = buildList {
            if (capped >= 1) {
                var year = step
                while (year <= capped && size < 10) {
                    add(year)
                    year += step
                }
                if (isNotEmpty() && last() != capped) {
                    removeAt(lastIndex)
                    add(capped)
                }
            }
        }
        milestones.mapNotNull { year ->
            val years = BigDecimal.valueOf(year.toLong())
            val partial = if (mode == InterestMode.SIMPLE) {
                InterestEngine.simple(principalValue, rateValue, years)
            } else {
                InterestEngine.compound(principalValue, rateValue, years, compounding, contributions)
            }
            (partial as? CalcResult.Ok<com.calcsuite.engine.finance.InterestResult>)?.value?.let { year to it.finalAmount }
        }
    } else {
        emptyList()
    }

    // Explainer fields are resolved here; the contributions ExpandablePanel and
    // all result tables remain outside the shared card.
    val interestFormula = if (mode == InterestMode.SIMPLE) {
        "A = P · (1 + r · t ÷ 100)"
    } else {
        "A = P · (1 + r ÷ (100n))^(n·t)" +
            (if (contributions != null) " + PMT · ((1 + j)^m − 1) ÷ j" else "")
    }
    val interestMethod = if (mode == InterestMode.SIMPLE) {
        stringResource(R.string.explain_finance_interest_explanation_simple)
    } else {
        stringResource(
            R.string.explain_finance_interest_explanation_compound,
            "n",
            "j",
            "m",
        )
    }
    val interestCaption = value?.let {
        if (it.mode == InterestMode.SIMPLE) {
            stringResource(R.string.tools_finance_interest_caption_simple)
        } else if (contributions != null) {
            stringResource(
                R.string.tools_finance_interest_caption_compound_contrib,
                localizedToken(it.mode.label),
                localizedToken(compounding.label).lowercase(),
            )
        } else {
            stringResource(
                R.string.tools_finance_interest_caption_compound,
                localizedToken(it.mode.label),
                localizedToken(compounding.label).lowercase(),
            )
        }
    }
    val interestVariables = listOf(
        "P" to stringResource(R.string.explain_finance_interest_var_p),
        "r" to stringResource(R.string.explain_finance_interest_var_r),
        "t" to stringResource(R.string.explain_finance_interest_var_t),
        "n" to stringResource(R.string.explain_finance_interest_var_n),
    )
    val interestLimitations = buildList {
        add(stringResource(R.string.tools_finance_interest_note))
        if (value?.approximate == true) add(stringResource(R.string.tools_finance_interest_approx_note))
    }.joinToString("\n")

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = InterestMode.entries.map { it.id to localizedToken(it.label) },
            selected = modeId,
            onSelect = { modeId = it },
            label = stringResource(R.string.tools_finance_interest_type),
        )
        NumberField(
            label = stringResource(R.string.tools_finance_principal),
            value = principal,
            onValueChange = { principal = it },
            error = principalError,
            placeholder = "1000",
        )
        NumberField(
            label = stringResource(R.string.tools_finance_annual_interest_rate),
            value = rate,
            onValueChange = { rate = it },
            unit = "%",
            error = rateError,
            placeholder = "5",
        )
        NumberField(
            label = stringResource(R.string.tools_finance_interest_duration),
            value = duration,
            onValueChange = { duration = it },
            unit = stringResource(
                if (durationUnit == "months") R.string.tools_finance_unit_months
                else R.string.tools_finance_unit_years,
            ),
            error = durationError,
            placeholder = "1",
        )
        SegmentedChoice(
            options = listOf(
                "years" to stringResource(R.string.tools_finance_duration_years),
                "months" to stringResource(R.string.tools_finance_duration_months),
            ),
            selected = durationUnit,
            onSelect = { durationUnit = it },
            label = stringResource(R.string.tools_finance_interest_duration_unit),
        )
        if (mode == InterestMode.COMPOUND) {
            SelectField(
                label = stringResource(R.string.tools_finance_interest_compounding),
                options = CompoundFrequency.entries.map {
                    Option(it.id, localizedToken(it.label))
                },
                selected = compoundingId,
                onSelect = { compoundingId = it },
            )
        }

        if (mode == InterestMode.COMPOUND) {
            ExpandablePanel(title = stringResource(R.string.tools_finance_interest_regular_contributions)) {
                NumberField(
                    label = stringResource(R.string.tools_finance_interest_contribution_amount),
                    value = contributionAmount,
                    onValueChange = { contributionAmount = it },
                    error = contributionError,
                    placeholder = "0",
                )
                SelectField(
                    label = stringResource(R.string.tools_finance_interest_contribution_frequency),
                    options = CONTRIBUTION_FREQUENCIES.map {
                        Option(it.id, localizedToken(it.label))
                    },
                    selected = contributionFrequencyId,
                    onSelect = { contributionFrequencyId = it },
                )
                SegmentedChoice(
                    options = listOf(
                        false to stringResource(R.string.tools_finance_interest_timing_end),
                        true to stringResource(R.string.tools_finance_interest_timing_beginning),
                    ),
                    selected = contributionAtBeginning,
                    onSelect = { contributionAtBeginning = it },
                    label = stringResource(R.string.tools_finance_interest_contribution_timing),
                )
                InfoNote(stringResource(R.string.tools_finance_interest_timing_note))
            }
        }

        val savedDurationUnit = stringResource(
            if (durationUnit == "months") R.string.tools_finance_unit_months
            else R.string.tools_finance_unit_years,
        )
        val savedTitle = if (mode == InterestMode.SIMPLE) {
            stringResource(
                R.string.tools_finance_interest_saved_simple,
                Num.formatForCopy(principalValue ?: BigDecimal.ZERO),
                Num.formatForCopy(rateValue ?: BigDecimal.ZERO),
                Num.formatForCopy(durationValue ?: BigDecimal.ZERO),
                savedDurationUnit,
            )
        } else {
            stringResource(
                R.string.tools_finance_interest_saved_compound,
                Num.formatForCopy(principalValue ?: BigDecimal.ZERO),
                Num.formatForCopy(rateValue ?: BigDecimal.ZERO),
                Num.formatForCopy(durationValue ?: BigDecimal.ZERO),
                savedDurationUnit,
                localizedToken(compounding.label).lowercase(),
            )
        }
        ResultCard(
            label = stringResource(R.string.tools_finance_interest_final_amount),
            value = value?.let { fmt.num(it.finalAmount, precision = maxOf(fmt.precision, 10)) },
            approx = value?.approximate == true,
            caption = interestCaption,
            error = resultError?.let { localizedEngineError(it) },
            onCopy = { copy(it, finalAmountLabel) },
            copyValue = value?.let { Num.formatForCopy(it.finalAmount) },
            onSave = value?.let { saved ->
                {
                    args.onRecord.record(
                        savedTitle,
                        fmt.num(saved.finalAmount, precision = maxOf(fmt.precision, 10)),
                        mapOf(
                            "modeId" to modeId,
                            "principal" to principal,
                            "rate" to rate,
                            "duration" to duration,
                            "durationUnit" to durationUnit,
                            "compoundingId" to compoundingId,
                            "contributionAmount" to contributionAmount,
                            "contributionFrequencyId" to contributionFrequencyId,
                            "contributionAtBeginning" to contributionAtBeginning.toString(),
                        ),
                    )
                }
            },
        )

        if (value != null) {
            SectionCard(title = stringResource(R.string.tools_finance_interest_summary)) {
                ResultRow(
                    label = stringResource(R.string.tools_finance_interest_earned),
                    value = fmt.num(value.interestEarned, precision = maxOf(fmt.precision, 10)),
                    emphasis = true,
                    onCopy = { copy(Num.formatForCopy(value.interestEarned), interestEarnedLabel) },
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_principal),
                    value = fmt.num(value.principal, precision = maxOf(fmt.precision, 10)),
                )
                if (value.contributionsTotal.signum() > 0) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_interest_regular_contributions),
                        value = fmt.num(value.contributionsTotal, precision = maxOf(fmt.precision, 10)),
                    )
                }
                ResultRow(
                    label = stringResource(R.string.tools_finance_interest_total_contributed),
                    value = fmt.num(value.totalContributed, precision = maxOf(fmt.precision, 10)),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_interest_ear),
                    value = (if (value.effectiveRateApproximate) "≈ " else "") +
                        fmt.num(value.effectiveAnnualRatePct, precision = maxOf(fmt.precision, 4)),
                    unit = "%",
                )
                value.periods?.let { periods ->
                    ResultRow(
                        label = stringResource(R.string.tools_finance_interest_compounding_periods),
                        value = fmt.num(periods, precision = 6),
                    )
                }
            }

            if (value.approximate) {
                InfoNote(stringResource(R.string.tools_finance_interest_approx_note))
            }
        }

        if (comparisonValue != null) {
            SectionCard(title = stringResource(R.string.tools_finance_interest_comparison_title)) {
                ResultRow(
                    label = stringResource(R.string.tools_finance_interest_simple_interest),
                    value = fmt.num(comparisonValue.simpleFinal, precision = maxOf(fmt.precision, 10)),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_interest_compound_interest),
                    value = fmt.num(comparisonValue.compoundFinal, precision = maxOf(fmt.precision, 10)),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_interest_difference),
                    value = fmt.num(comparisonValue.difference, precision = maxOf(fmt.precision, 10)),
                    emphasis = true,
                )
            }
        }

        if (growthRows.isNotEmpty()) {
            SectionCard(
                title = if (mode == InterestMode.SIMPLE || contributions == null) {
                    stringResource(R.string.tools_finance_interest_growth_title)
                } else {
                    stringResource(R.string.tools_finance_interest_growth_with_contrib_title)
                },
            ) {
                growthRows.forEach { (year, amount) ->
                    ResultRow(
                        label = pluralStringResource(
                            R.plurals.tools_finance_interest_after_years,
                            year,
                            year,
                        ),
                        value = fmt.num(amount, precision = maxOf(fmt.precision, 10)),
                    )
                }
            }
        }

        InfoNote(stringResource(R.string.tools_finance_interest_note))

        ExplanationCards(
            explanation = FinanceExplanations.build(
                FinanceExplanations.Content(
                    definition = args.tool.description,
                    formula = interestFormula,
                    symbols = interestVariables,
                    method = interestMethod,
                    interpretation = interestCaption,
                    limitations = interestLimitations,
                ),
            ),
        )
    }
}
