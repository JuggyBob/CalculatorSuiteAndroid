package com.calcsuite.ui.tools.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.finance.TipEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Pill
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedRounding
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import java.math.BigDecimal

/**
 * Tip calculator with a bill split that always adds up: the grand total is
 * divided in whole cents with the largest-remainder method, so
 * `115.00 / 3 → 38.34 + 38.33 + 38.33` and no cent is lost or invented.
 */
@Composable
fun TipToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val copyTotalLabel = stringResource(R.string.tools_finance_total)
    val copyBillLabel = stringResource(R.string.tools_finance_tip_bill_row)
    val copyTaxLabel = stringResource(R.string.tools_finance_tax_tax)
    val copyTipLabel = stringResource(R.string.tools_finance_tip_tip)

    var bill by rememberSaveable { mutableStateOf(args.prefill("bill") ?: "100") }
    var tax by rememberSaveable { mutableStateOf(args.prefill("tax") ?: "") }
    var tipPct by rememberSaveable { mutableStateOf(args.prefill("tipPct") ?: "15") }
    var people by rememberSaveable { mutableStateOf(args.prefill("people") ?: "1") }
    var tipOnPreTax by rememberSaveable { mutableStateOf(args.prefill("tipOnPreTax")?.toBooleanStrictOrNull() ?: true) }
    var roundingId by rememberSaveable { mutableStateOf(args.prefill("roundingId") ?: TipEngine.RoundingOption.NONE.id) }

    val billValue = Num.parseOrNull(bill)
    val taxValue = if (tax.isBlank()) BigDecimal.ZERO else Num.parseOrNull(tax)
    val tipValue = if (tipPct.isBlank()) BigDecimal.ZERO else Num.parseOrNull(tipPct)
    val peopleBig = Num.parseIntOrNull(if (people.isBlank()) "" else people)
    val peopleValue = peopleBig?.let {
        if (it.bitLength() > 31) Int.MAX_VALUE else it.toInt()
    }
    val rounding = TipEngine.RoundingOption.byId(roundingId) ?: TipEngine.RoundingOption.NONE

    val billError = when {
        bill.isBlank() -> stringResource(R.string.tools_finance_tip_error_bill_required)
        billValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        billValue.signum() < 0 -> stringResource(R.string.tools_finance_tip_error_bill_negative)
        else -> null
    }
    val taxError = when {
        tax.isBlank() -> null
        taxValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        taxValue.signum() < 0 -> stringResource(R.string.tools_finance_tip_error_tax_negative)
        else -> null
    }
    val tipError = when {
        tipPct.isBlank() -> null
        tipValue == null -> stringResource(R.string.tools_finance_error_valid_percentage)
        tipValue.signum() < 0 -> stringResource(R.string.tools_finance_tip_error_tip_negative)
        else -> null
    }
    val peopleError = when {
        people.isBlank() -> stringResource(R.string.tools_finance_tip_error_people_required)
        peopleValue == null -> stringResource(R.string.tools_finance_error_whole_number)
        peopleValue < 1 -> stringResource(R.string.tools_finance_tip_error_min_people)
        peopleValue > TipEngine.MAX_PEOPLE -> pluralStringResource(
            R.plurals.tools_finance_tip_error_max_people,
            TipEngine.MAX_PEOPLE,
            TipEngine.MAX_PEOPLE,
        )
        else -> null
    }

    val result: CalcResult<TipEngine.TipResult>? = if (
        billValue != null && taxValue != null && tipValue != null && peopleValue != null &&
        billError == null && taxError == null && tipError == null && peopleError == null
    ) {
        TipEngine.calculate(
            TipEngine.TipInput(
                bill = billValue,
                tax = taxValue,
                tipPct = tipValue,
                people = peopleValue,
                tipOnPreTax = tipOnPreTax,
                rounding = rounding,
            ),
        )
    } else {
        null
    }
    val value = (result as? CalcResult.Ok<TipEngine.TipResult>)?.value
    val resultError = (result as? CalcResult.Err)?.error

    // Explainer fields resolved at this seam; the breakdown tables stay outside.
    val tipFormula = stringResource(R.string.explain_finance_tip_formula)
    val tipMethod = stringResource(R.string.explain_finance_tip_explanation)
    val tipCaption = if (value != null && rounding != TipEngine.RoundingOption.NONE) {
        stringResource(
            R.string.tools_finance_tip_rounded_caption,
            fmt.num(value.unroundedTotal, precision = 10),
            localizedRounding(rounding).lowercase(),
        )
    } else {
        stringResource(R.string.tools_finance_tip_caption)
    }
    val tipVariables = listOf(
        "base" to stringResource(R.string.explain_finance_tip_var_base),
        "shares" to stringResource(R.string.explain_finance_tip_var_shares),
    )
    val tipLimitations = stringResource(R.string.tools_finance_tip_note)

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        NumberField(
            label = stringResource(R.string.tools_finance_tip_bill),
            value = bill,
            onValueChange = { bill = it },
            error = billError,
            placeholder = "100",
        )
        NumberField(
            label = stringResource(R.string.tools_finance_tip_tax),
            value = tax,
            onValueChange = { tax = it },
            error = taxError,
            placeholder = "0",
        )
        NumberField(
            label = stringResource(R.string.tools_finance_tip_tip),
            value = tipPct,
            onValueChange = { tipPct = it },
            unit = "%",
            error = tipError,
            placeholder = "15",
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("10", "15", "18", "20").forEach { preset ->
                TextButton(onClick = { tipPct = preset }) {
                    Text(stringResource(R.string.tools_finance_tip_preset, preset))
                }
            }
        }
        NumberField(
            label = stringResource(R.string.tools_finance_tip_split_between),
            value = people,
            onValueChange = { people = it },
            integerOnly = true,
            error = peopleError,
            placeholder = "1",
        )
        ToggleRow(
            label = stringResource(R.string.tools_finance_tip_on_pre_tax),
            checked = tipOnPreTax,
            onCheckedChange = { tipOnPreTax = it },
            description = stringResource(R.string.tools_finance_tip_pre_tax_description),
        )
        SegmentedChoice(
            options = TipEngine.RoundingOption.entries.map { it.id to localizedRounding(it) },
            selected = roundingId,
            onSelect = { roundingId = it },
            label = stringResource(R.string.tools_finance_tip_round_total),
        )

        val savedTitle = stringResource(
            R.string.tools_finance_tip_saved,
            Num.formatForCopy(billValue ?: BigDecimal.ZERO),
            Num.formatForCopy(tipValue ?: BigDecimal.ZERO),
            peopleValue ?: 1,
        )
        ResultCard(
            label = stringResource(R.string.tools_finance_tip_total_to_pay),
            value = value?.let { fmt.num(it.total, precision = maxOf(fmt.precision, 10)) },
            approx = false,
            caption = tipCaption,
            error = resultError?.let { localizedEngineError(it) },
            onCopy = { copy(it, copyTotalLabel) },
            copyValue = value?.let { Num.formatForCopy(it.total) },
            onSave = value?.let { saved ->
                {
                    args.onRecord.record(
                        savedTitle,
                        fmt.num(saved.total, precision = maxOf(fmt.precision, 10)),
                        mapOf(
                            "bill" to bill,
                            "tax" to tax,
                            "tipPct" to tipPct,
                            "people" to people,
                            "tipOnPreTax" to tipOnPreTax.toString(),
                            "roundingId" to roundingId,
                        ),
                    )
                }
            },
        )

        if (value != null) {
            SectionCard(title = stringResource(R.string.tools_finance_breakdown)) {
                ResultRow(
                    label = stringResource(R.string.tools_finance_tip_bill_row),
                    value = fmt.num(billValue ?: BigDecimal.ZERO, precision = 10),
                    onCopy = { copy(Num.formatForCopy(billValue ?: BigDecimal.ZERO), copyBillLabel) },
                )
                if ((taxValue ?: BigDecimal.ZERO).signum() > 0) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_tax),
                        value = fmt.num(taxValue ?: BigDecimal.ZERO, precision = 10),
                        onCopy = { copy(Num.formatForCopy(taxValue ?: BigDecimal.ZERO), copyTaxLabel) },
                    )
                }
                ResultRow(
                    label = stringResource(
                        R.string.tools_finance_tip_tip_row,
                        fmt.num(tipValue ?: BigDecimal.ZERO, precision = 4),
                    ),
                    value = fmt.num(value.tip, precision = 10),
                    emphasis = true,
                    onCopy = { copy(Num.formatForCopy(value.tip), copyTipLabel) },
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_tip_applied_to),
                    value = fmt.num(value.tipBase, precision = 10),
                    unit = stringResource(
                        if (tipOnPreTax) R.string.tools_finance_tip_unit_pre_tax
                        else R.string.tools_finance_tip_unit_bill_tax,
                    ),
                )
                if (rounding != TipEngine.RoundingOption.NONE) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tip_rounding_adjustment),
                        value = fmt.num(value.roundingAdjustment, precision = 10),
                    )
                }
                ResultRow(
                    label = stringResource(R.string.tools_finance_total),
                    value = fmt.num(value.total, precision = 10),
                    emphasis = true,
                )
            }

            if (peopleValue != null && peopleValue > 1) {
                val smallest = value.shares.minOrNull() ?: BigDecimal.ZERO
                val extraPayers = value.shares.count { it > smallest }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (value.evenSplit) {
                        Pill(stringResource(R.string.tools_finance_tip_even_split))
                    } else {
                        Pill(
                            stringResource(
                                R.string.tools_finance_tip_uneven_pill,
                                extraPayers,
                                value.shares.size,
                            ),
                        )
                    }
                }
                SectionCard(
                    title = stringResource(R.string.tools_finance_tip_split_title, value.shares.size),
                ) {
                    // Above MAX_DETAILED_PEOPLE the summary rows carry the
                    // grouped distinct amounts (a largest-remainder split has
                    // at most two) and the person rows are capped, instead of
                    // composing one row and one mega joined string per person.
                    // The grouped strings are memoised on the result so a
                    // recomposition does not re-format every share.
                    val detailed = value.shares.size <= TipEngine.MAX_DETAILED_PEOPLE
                    val groupedShares = remember(value, fmt) {
                        if (detailed) {
                            ""
                        } else {
                            TipEngine.groupAmounts(value.shares)
                                .joinToString(" / ") { group ->
                                    "${fmt.num(group.amount, precision = 10)} ×${group.count}"
                                }
                        }
                    }
                    val groupedTipShares = remember(value, fmt) {
                        if (detailed) {
                            ""
                        } else {
                            TipEngine.groupAmounts(value.tipShares)
                                .joinToString(" / ") { group ->
                                    "${fmt.num(group.amount, precision = 10)} ×${group.count}"
                                }
                        }
                    }
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tip_per_person),
                        value = if (value.evenSplit) {
                            fmt.num(value.shares.first(), precision = 10)
                        } else if (detailed) {
                            value.shares.joinToString(" / ") { fmt.num(it, precision = 10) }
                        } else {
                            groupedShares
                        },
                        emphasis = true,
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tip_tip_per_person),
                        value = if (value.evenSplit) {
                            fmt.num(value.tipShares.first(), precision = 10)
                        } else if (detailed) {
                            value.tipShares.joinToString(" / ") { fmt.num(it, precision = 10) }
                        } else {
                            groupedTipShares
                        },
                    )
                    val visibleShares = if (detailed) {
                        value.shares
                    } else {
                        value.shares.take(TipEngine.MAX_DETAILED_PEOPLE)
                    }
                    visibleShares.forEachIndexed { index, share ->
                        val personCopyLabel = stringResource(
                            R.string.tools_finance_tip_person_clipboard_label,
                            index + 1,
                        )
                        ResultRow(
                            label = stringResource(
                                R.string.tools_finance_tip_person_row,
                                index + 1,
                                fmt.num(value.tipShares[index], precision = 10),
                            ),
                            value = fmt.num(share, precision = 10),
                            onCopy = { copy(Num.formatForCopy(share), personCopyLabel) },
                        )
                    }
                    if (!detailed) {
                        val hiddenCount = value.shares.size - TipEngine.MAX_DETAILED_PEOPLE
                        Text(
                            pluralStringResource(R.plurals.common_more_count, hiddenCount, hiddenCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 30.dp),
                        )
                    }
                }
            }
        }

        InfoNote(stringResource(R.string.tools_finance_tip_note))

        ExplanationCards(
            explanation = FinanceExplanations.build(
                FinanceExplanations.Content(
                    definition = args.tool.description,
                    formula = tipFormula,
                    symbols = tipVariables,
                    method = tipMethod,
                    interpretation = tipCaption,
                    limitations = tipLimitations,
                ),
            ),
        )
    }
}
