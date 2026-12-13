package com.calcsuite.ui.tools.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.finance.TaxEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.FinanceExplanationProse
import com.calcsuite.ui.i18n.FinanceStepL10n
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotes
import com.calcsuite.ui.i18n.localizedEngineString
import java.math.BigDecimal

/** One editable tax component, serialised for [rememberSaveable]. */
private data class ComponentForm(val name: String = "", val rate: String = "") {
    fun encode(): String = listOf(name, rate).joinToString("\u001F") { it.replace('\u001F', ' ') }

    companion object {
        fun decode(raw: String): ComponentForm {
            val parts = raw.split('\u001F')
            return ComponentForm(
                name = parts.getOrElse(0) { "" },
                rate = parts.getOrElse(1) { "" },
            )
        }
    }
}

private val ComponentListSaver = listSaver<List<ComponentForm>, String>(
    save = { list -> list.map { it.encode() } },
    restore = { encoded -> encoded.map { ComponentForm.decode(it) } },
)

private data class PreparedComponent(val pair: Pair<String, BigDecimal>?, val error: String?)

private const val MAX_COMPONENTS = 6

/**
 * Sales tax / VAT / GST: add a rate to a net amount, extract the tax that is
 * already inside a gross amount, or split the rate into named components
 * (state + city + district) that all apply to the same net base.
 */
@Composable
fun TaxToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val copyAmountLabel = stringResource(R.string.tools_finance_currency_amount)
    val copyTaxLabel = stringResource(R.string.tools_finance_tax_tax)
    val defaultStateName = stringResource(R.string.tools_finance_tax_default_state)
    val defaultCityName = stringResource(R.string.tools_finance_tax_default_city)

    var opId by rememberSaveable { mutableStateOf(args.prefill("opId") ?: "add") }
    var useMultiple by rememberSaveable { mutableStateOf(args.prefill("useMultiple")?.toBooleanStrictOrNull() ?: false) }
    var amount by rememberSaveable { mutableStateOf(args.prefill("amount") ?: "100") }
    var rate by rememberSaveable { mutableStateOf(args.prefill("rate") ?: "10") }
    var components by rememberSaveable(stateSaver = ComponentListSaver) {
        mutableStateOf(
            buildList {
                var i = 0
                while (true) {
                    val raw = args.prefill("component$i") ?: break
                    add(ComponentForm.decode(raw))
                    i++
                }
            }.takeIf { it.isNotEmpty() } ?: listOf(
                ComponentForm(defaultStateName, "5"),
                ComponentForm(defaultCityName, "2"),
            ),
        )
    }
    val adding = opId == "add"

    val amountValue = Num.parseOrNull(amount)
    val rateValue = Num.parseOrNull(rate)
    val amountError = when {
        amount.isBlank() -> stringResource(R.string.tools_finance_tax_error_amount_required)
        amountValue == null -> stringResource(R.string.tools_finance_error_valid_amount)
        amountValue.signum() < 0 -> stringResource(R.string.tools_finance_error_amount_negative)
        else -> null
    }
    val rateError = when {
        useMultiple -> null
        rate.isBlank() -> stringResource(R.string.tools_finance_tax_error_rate_required)
        rateValue == null -> stringResource(R.string.tools_finance_error_valid_rate)
        rateValue.signum() < 0 -> stringResource(R.string.tools_finance_error_rate_negative)
        else -> null
    }

    val preparedComponents = components.map { component ->
        val value = Num.parseOrNull(component.rate)
        val error = when {
            component.rate.isBlank() -> stringResource(R.string.tools_finance_tax_error_rate_blank)
            value == null -> stringResource(R.string.tools_finance_error_valid_rate)
            value.signum() < 0 -> stringResource(R.string.tools_finance_error_rate_negative)
            else -> null
        }
        PreparedComponent(
            pair = if (value != null && error == null) component.name to value else null,
            error = error,
        )
    }
    val componentPairs = preparedComponents.mapNotNull { it.pair }
    val componentsReady = useMultiple &&
        components.isNotEmpty() &&
        componentPairs.size == components.size

    val singleResult: CalcResult<TaxEngine.Breakdown>? =
        if (!useMultiple && amountValue != null && rateValue != null && amountError == null && rateError == null) {
            if (adding) TaxEngine.addTax(amountValue, rateValue)
            else TaxEngine.extractTax(amountValue, rateValue)
        } else {
            null
        }
    val multipleResult: CalcResult<TaxEngine.MultiBreakdown>? =
        if (useMultiple && amountValue != null && componentsReady && amountError == null) {
            if (adding) TaxEngine.addComponents(amountValue, componentPairs)
            else TaxEngine.extractComponents(amountValue, componentPairs)
        } else {
            null
        }

    val amountLabel = stringResource(
        if (adding) R.string.tools_finance_tax_net_amount else R.string.tools_finance_tax_gross_amount,
    )
    val keyLabel = stringResource(
        if (adding) R.string.tools_finance_tax_gross_short else R.string.tools_finance_tax_net_short,
    )

    // Resolve the explainer prose once at this seam; formula, symbol legend and
    // method all go into the one shared accordion below.
    val netWord = stringResource(R.string.tools_finance_token_net)
    val grossWord = stringResource(R.string.tools_finance_token_gross)
    val taxBreakdown = (singleResult as? CalcResult.Ok<TaxEngine.Breakdown>)?.value
    val taxSteps = if (!useMultiple && taxBreakdown != null) {
        if (adding) {
            listOf(
                "tax = ${fmt.num(taxBreakdown.net, precision = 10)} × " +
                    "${fmt.num(rateValue ?: BigDecimal.ZERO, precision = 10)}% = " +
                    fmt.num(taxBreakdown.tax, precision = 10),
                "gross = ${fmt.num(taxBreakdown.net, precision = 10)} + " +
                    "${fmt.num(taxBreakdown.tax, precision = 10)} = " +
                    fmt.num(taxBreakdown.gross, precision = 10),
            )
        } else {
            listOf(
                "net = ${fmt.num(taxBreakdown.gross, precision = 10)} ÷ " +
                    "(1 + ${fmt.num(rateValue ?: BigDecimal.ZERO, precision = 10)}%) = " +
                    fmt.num(taxBreakdown.net, precision = 10),
                "tax = ${fmt.num(taxBreakdown.gross, precision = 10)} − " +
                    "${fmt.num(taxBreakdown.net, precision = 10)} = " +
                    fmt.num(taxBreakdown.tax, precision = 10),
            )
        }
    } else {
        emptyList()
    }
    val localizedTaxSteps = localizedEngineNotes(taxSteps, FinanceStepL10n::taxStep)
    val taxFormula = if (adding) {
        if (useMultiple) {
            stringResource(R.string.explain_finance_tax_formula_multi_add, grossWord, netWord)
        } else {
            stringResource(R.string.explain_finance_tax_formula_single)
        }
    } else {
        if (useMultiple) {
            stringResource(R.string.explain_finance_tax_formula_multi_extract, netWord, grossWord)
        } else {
            stringResource(R.string.explain_finance_tax_formula_extract, netWord, grossWord)
        }
    }
    val taxMethod = if (useMultiple) {
        stringResource(R.string.explain_finance_tax_explanation_multi, "5% + 2%", "7%")
    } else {
        stringResource(
            R.string.explain_finance_tax_explanation_single,
            "7.25",
            "7.25%",
            "HALF_UP",
        )
    }
    val taxVariables = listOf(
        "r" to stringResource(R.string.explain_finance_tax_var_r),
        "net" to stringResource(R.string.explain_finance_tax_var_net),
        "gross" to stringResource(R.string.explain_finance_tax_var_gross),
    )
    val taxConditions = buildList {
        add(localizedEngineString(FinanceExplanationProse.text(TaxEngine.MULTI_NOTE), TaxEngine.MULTI_NOTE))
        if (!adding) {
            add(
                stringResource(
                    R.string.tools_finance_tax_extract_note_localized,
                    netWord,
                    grossWord,
                    stringResource(R.string.tools_finance_token_rate),
                ),
            )
        }
    }
    val taxLimitations = stringResource(R.string.tools_finance_tax_disclaimer_note)
    val taxCaption = stringResource(
        if (useMultiple) R.string.tools_finance_tax_exact_caption_components
        else R.string.tools_finance_tax_exact_caption,
    )

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = listOf(
                "add" to stringResource(R.string.tools_finance_tax_add),
                "extract" to stringResource(R.string.tools_finance_tax_extract),
            ),
            selected = opId,
            onSelect = { opId = it },
            label = stringResource(R.string.tools_finance_tax_question),
        )
        ToggleRow(
            label = stringResource(R.string.tools_finance_tax_split_rate),
            checked = useMultiple,
            onCheckedChange = { useMultiple = it },
            description = stringResource(R.string.tools_finance_tax_split_description),
        )

        NumberField(
            label = amountLabel,
            value = amount,
            onValueChange = { amount = it },
            error = amountError,
            placeholder = "100",
        )

        if (!useMultiple) {
            NumberField(
                label = stringResource(R.string.tools_finance_tax_rate),
                value = rate,
                onValueChange = { rate = it },
                unit = "%",
                error = rateError,
                placeholder = "10",
            )
        } else {
            SectionCard(title = stringResource(R.string.tools_finance_tax_components)) {
                components.forEachIndexed { index, component ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlainField(
                            label = stringResource(R.string.tools_finance_tax_component_name),
                            value = component.name,
                            onValueChange = { value ->
                                components = components.toMutableList()
                                    .also { it[index] = component.copy(name = value) }
                            },
                            placeholder = stringResource(R.string.tools_finance_tax_default_state),
                            modifier = Modifier.weight(1f),
                        )
                        NumberField(
                            label = stringResource(R.string.tools_finance_tax_component_rate),
                            value = component.rate,
                            onValueChange = { value ->
                                components = components.toMutableList()
                                    .also { it[index] = component.copy(rate = value) }
                            },
                            unit = "%",
                            error = preparedComponents[index].error,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { components = components.filterIndexed { i, _ -> i != index } },
                            enabled = components.size > 1,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(
                                    R.string.tools_finance_tax_remove_component_cd,
                                    index + 1,
                                ),
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { components = components + ComponentForm() },
                    enabled = components.size < MAX_COMPONENTS,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.tools_finance_tax_add_component))
                }
            }
        }

        if (!useMultiple) {
            val value = taxBreakdown
            val keyAmount = value?.let { if (adding) it.gross else it.net }
            val error = (singleResult as? CalcResult.Err)?.error
            val savedTitle = stringResource(
                R.string.tools_finance_tax_saved_single,
                Num.formatForCopy(amountValue ?: BigDecimal.ZERO),
                Num.formatForCopy(rateValue ?: BigDecimal.ZERO),
                stringResource(
                    if (adding) R.string.tools_finance_tax_saved_added
                    else R.string.tools_finance_tax_saved_extracted,
                ),
            )
            ResultCard(
                label = keyLabel,
                value = keyAmount?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
                approx = false,
                caption = stringResource(R.string.tools_finance_tax_exact_caption),
                error = error?.let { localizedEngineError(it) },
                onCopy = { copy(it, copyAmountLabel) },
                copyValue = keyAmount?.let { Num.formatForCopy(it) },
                onSave = keyAmount?.let { saved ->
                    {
                        args.onRecord.record(
                            savedTitle,
                            fmt.num(saved, precision = maxOf(fmt.precision, 10)),
                            (listOf(
                                "opId" to opId,
                                "useMultiple" to useMultiple.toString(),
                                "amount" to amount,
                                "rate" to rate,
                            ) + components.mapIndexed { i, c -> "component$i" to c.encode() }).toMap(),
                        )
                    }
                },
            )

            if (value != null) {
                val receipt = TaxEngine.settleReceipt(value)
                SectionCard(title = stringResource(R.string.tools_finance_tax_receipt)) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_net),
                        value = fmt.num(receipt.net, precision = maxOf(fmt.precision, 10)),
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_tax),
                        value = fmt.num(receipt.tax, precision = maxOf(fmt.precision, 10)),
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_total),
                        value = fmt.num(receipt.gross, precision = maxOf(fmt.precision, 10)),
                        emphasis = true,
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_rate_applied),
                        value = fmt.num(rateValue ?: BigDecimal.ZERO, precision = maxOf(fmt.precision, 4)),
                        unit = "%",
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_tax_exact),
                        value = fmt.num(value.tax, precision = maxOf(fmt.precision, 10)),
                        onCopy = { copy(Num.formatForCopy(value.tax), copyTaxLabel) },
                    )
                }
                StepsCard(steps = localizedTaxSteps)
            }
        } else {
            val value = (multipleResult as? CalcResult.Ok<TaxEngine.MultiBreakdown>)?.value
            val keyAmount = value?.let { if (adding) it.gross else it.net }
            val error = (multipleResult as? CalcResult.Err)?.error
            val savedTitle = stringResource(
                R.string.tools_finance_tax_saved_multiple,
                Num.formatForCopy(amountValue ?: BigDecimal.ZERO),
                components.size,
                stringResource(
                    if (adding) R.string.tools_finance_tax_saved_multiple_added
                    else R.string.tools_finance_tax_saved_multiple_extracted,
                ),
            )
            ResultCard(
                label = keyLabel,
                value = keyAmount?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
                caption = stringResource(R.string.tools_finance_tax_exact_caption_components),
                error = error?.let { localizedEngineError(it) },
                onCopy = { copy(it, copyAmountLabel) },
                copyValue = keyAmount?.let { Num.formatForCopy(it) },
                onSave = keyAmount?.let { saved ->
                    {
                        args.onRecord.record(
                            savedTitle,
                            fmt.num(saved, precision = maxOf(fmt.precision, 10)),
                            (listOf(
                                "opId" to opId,
                                "useMultiple" to useMultiple.toString(),
                                "amount" to amount,
                                "rate" to rate,
                            ) + components.mapIndexed { i, c -> "component$i" to c.encode() }).toMap(),
                        )
                    }
                },
            )

            if (value != null) {
                val receipt = TaxEngine.settleReceipt(value)
                SectionCard(title = stringResource(R.string.tools_finance_breakdown)) {
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_net),
                        value = fmt.num(receipt.net, precision = maxOf(fmt.precision, 10)),
                    )
                    receipt.components.forEach { component ->
                        ResultRow(
                            label = stringResource(
                                R.string.tools_finance_tax_component_row_label,
                                component.name,
                                fmt.num(component.ratePct, precision = 4),
                            ),
                            value = fmt.num(component.tax, precision = maxOf(fmt.precision, 10)),
                        )
                    }
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_total_tax),
                        value = fmt.num(receipt.totalTax, precision = maxOf(fmt.precision, 10)),
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_total),
                        value = fmt.num(receipt.gross, precision = maxOf(fmt.precision, 10)),
                        emphasis = true,
                    )
                    ResultRow(
                        label = stringResource(R.string.tools_finance_tax_combined_rate),
                        value = fmt.num(value.combinedRatePct, precision = maxOf(fmt.precision, 4)),
                        unit = "%",
                    )
                }
            }
        }

        InfoNote(localizedEngineString(FinanceExplanationProse.text(TaxEngine.MULTI_NOTE), TaxEngine.MULTI_NOTE))
        if (!adding) {
            InfoNote(
                stringResource(
                    R.string.tools_finance_tax_extract_note_localized,
                    stringResource(R.string.tools_finance_token_net),
                    stringResource(R.string.tools_finance_token_gross),
                    stringResource(R.string.tools_finance_token_rate),
                ),
            )
        }
        InfoNote(stringResource(R.string.tools_finance_tax_disclaimer_note))

        ExplanationCards(
            explanation = FinanceExplanations.build(
                FinanceExplanations.Content(
                    definition = args.tool.description,
                    formula = taxFormula,
                    symbols = taxVariables,
                    conditions = taxConditions,
                    method = taxMethod,
                    steps = localizedTaxSteps,
                    interpretation = taxCaption,
                    limitations = taxLimitations,
                ),
            ),
        )
    }
}
