package com.calcsuite.ui.tools.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.data.RateParser
import com.calcsuite.data.RatesSnapshot
import com.calcsuite.engine.finance.CurrencyCatalog
import com.calcsuite.engine.finance.CurrencyEngine
import com.calcsuite.ui.LocalApp
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.FinanceExplanationProse
import com.calcsuite.ui.i18n.localizedCurrencyName
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineString
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** `d MMM yyyy, HH:mm` in the device locale — used for rate timestamps. */
private fun formatTimestamp(millis: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))

/** Resolve the engine's human-readable rate age for the current locale. */
@Composable
private fun describeAge(ageMillis: Long): String {
    val english = CurrencyEngine.describeAge(ageMillis)
    return localizedEngineString(FinanceExplanationProse.text(english), english)
}

/**
 * Currency converter with live reference rates and an offline cache.
 *
 * Rates come from [com.calcsuite.data.CurrencyRepository] (cached in DataStore,
 * refreshed from the provider). The screen always shows *something*: cached
 * rates while the network is down, a clear staleness warning after 24 h and
 * the exact date the shown rates were fetched.
 */
@Composable
fun CurrencyToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val convertedAmountLabel = stringResource(R.string.tools_finance_currency_converted_amount)
    val rateLabel = stringResource(R.string.tools_finance_currency_rate)
    val repository = LocalApp.current.currency
    val scope = rememberCoroutineScope()

    var amount by rememberSaveable { mutableStateOf(args.prefill("amount") ?: "1") }
    var fromCode by rememberSaveable { mutableStateOf(args.prefill("fromCode") ?: "USD") }
    var toCode by rememberSaveable { mutableStateOf(args.prefill("toCode") ?: "EUR") }

    val cached by repository.cached.collectAsState(initial = null)
    var snapshot by remember { mutableStateOf<RatesSnapshot?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<CalcError?>(null) }

    // Keep the newest cached snapshot when no refresh has happened yet.
    LaunchedEffect(cached) {
        if (snapshot == null && cached != null) snapshot = cached
    }

    // First composition: read the cache once; only fetch when there is none.
    LaunchedEffect(Unit) {
        val cachedFirst = try {
            repository.cached.first()
        } catch (_: Exception) {
            null
        }
        if (cachedFirst != null) {
            if (snapshot == null) snapshot = cachedFirst
        } else {
            refreshing = true
            when (val result = repository.refresh()) {
                is CalcResult.Ok -> snapshot = result.value
                is CalcResult.Err -> refreshError = result.error
            }
            refreshing = false
        }
    }

    fun refresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            refreshError = null
            when (val result = repository.refresh()) {
                is CalcResult.Ok -> snapshot = result.value
                is CalcResult.Err -> refreshError = result.error
            }
            refreshing = false
        }
    }

    val fromCurrency = CurrencyCatalog.byCode(fromCode)
    val toCurrency = CurrencyCatalog.byCode(toCode)
    val options = CurrencyCatalog.currencies.map { currency ->
        Option(
            value = currency.code,
            label = "${currency.code} — ${localizedCurrencyName(currency.code)}",
            group = null,
            symbol = currency.symbol,
        )
    }

    val parsed = Num.parseOrNull(amount)
    val conversion = remember(parsed, fromCode, toCode, snapshot) {
        val active = snapshot
        if (parsed == null || active == null) null
        else CurrencyEngine.convert(parsed, fromCode, toCode, active)
    }
    val inverseRate = remember(fromCode, toCode, snapshot) {
        val active = snapshot
        if (active == null) null else CurrencyEngine.pairRate(toCode, fromCode, active)
    }
    val fieldError = when {
        amount.isBlank() -> null
        parsed == null -> stringResource(R.string.tools_finance_error_valid_number)
        parsed.signum() < 0 -> stringResource(R.string.tools_finance_error_amount_negative)
        else -> null
    }
    val panelError = when {
        conversion is CalcResult.Err -> conversion.error.message
        snapshot == null -> stringResource(R.string.tools_finance_currency_error_rates_unavailable)
        else -> null
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelectField(
                label = stringResource(R.string.tools_finance_currency_from),
                options = options,
                selected = fromCode,
                onSelect = { fromCode = it },
                modifier = Modifier.weight(1f),
                searchPlaceholder = stringResource(R.string.tools_finance_currency_search_placeholder),
            )
            IconButton(
                onClick = {
                    val previousFrom = fromCode
                    fromCode = toCode
                    toCode = previousFrom
                    (conversion as? CalcResult.Ok<CurrencyEngine.Conversion>)?.let { input ->
                        amount = Num.formatForCopy(input.value.exactResult)
                    }
                },
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    Icons.Filled.SwapVert,
                    contentDescription = stringResource(R.string.tools_finance_currency_swap_cd),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            SelectField(
                label = stringResource(R.string.tools_finance_currency_to),
                options = options,
                selected = toCode,
                onSelect = { toCode = it },
                modifier = Modifier.weight(1f),
                searchPlaceholder = stringResource(R.string.tools_finance_currency_search_placeholder),
            )
        }

        NumberField(
            label = stringResource(R.string.tools_finance_currency_amount),
            value = amount,
            onValueChange = { amount = it },
            unit = fromCurrency?.symbol,
            error = fieldError,
        )

        val value = (conversion as? CalcResult.Ok<CurrencyEngine.Conversion>)?.value

        // Explainer fields resolved at this seam; rate tables, refresh controls
        // and staleness notices stay outside the shared card.
        val currencyFormula = stringResource(R.string.explain_finance_currency_formula)
        val currencyCaption = value?.let {
            pluralStringResource(
                R.plurals.tools_finance_currency_settled_to,
                it.to.minorUnits,
                it.to.minorUnits,
                it.to.code,
            )
        }
        val currencyVariables = listOf(
            "rate(x)" to stringResource(R.string.explain_finance_currency_var_rate, "x"),
        )
        val currencyMethod = stringResource(R.string.explain_finance_currency_explanation)
        val currencyLimitations = stringResource(R.string.tools_finance_currency_reference_rates_note)

        ResultCard(
            label = stringResource(R.string.tools_finance_currency_converted_amount),
            value = value?.displayResult?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = toCode,
            caption = currencyCaption,
            error = if (value == null) {
                localizedEngineError((conversion as? CalcResult.Err)?.error?.l10n, panelError)
            } else {
                null
            },
            onCopy = { copy(it, convertedAmountLabel) },
            copyValue = value?.exactResult?.let { Num.formatForCopy(it) },
            onSave = value?.let {
                {
                    args.onRecord.record(
                        "${Num.formatForCopy(it.amount)} ${it.from.code} → ${it.to.code}",
                        "${fmt.num(it.displayResult, precision = maxOf(fmt.precision, 10))} ${it.to.code}",
                        mapOf(
                            "amount" to amount,
                            "fromCode" to fromCode,
                            "toCode" to toCode,
                        ),
                    )
                }
            },
        )

        if (value != null) {
            Column {
                ResultRow(
                    label = stringResource(R.string.tools_finance_currency_rate_label, value.from.code),
                    value = CurrencyEngine.formatRate(value.pairRate),
                    unit = value.to.code,
                    emphasis = true,
                )
                (inverseRate as? CalcResult.Ok<BigDecimal>)?.let { inverse ->
                    ResultRow(
                        label = stringResource(R.string.tools_finance_currency_rate_label, value.to.code),
                        value = CurrencyEngine.formatRate(inverse.value),
                        unit = value.from.code,
                    )
                }
                ResultRow(
                    label = stringResource(R.string.tools_finance_currency_full_precision_rate),
                    value = Num.formatForCopy(value.pairRate),
                    onCopy = { copy(Num.formatForCopy(value.pairRate), rateLabel) },
                )
            }
        }

        SectionCard(title = stringResource(R.string.tools_finance_currency_rate_data)) {
            val active = snapshot
            if (active != null) {
                val status = CurrencyEngine.statusOf(active)
                ResultRow(
                    label = stringResource(R.string.tools_finance_currency_last_updated),
                    value = formatTimestamp(active.fetchedAtMillis),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_currency_fetched),
                    value = describeAge(status.ageMillis),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_currency_provider_update),
                    value = formatTimestamp(active.providerUpdatedAtMillis),
                )
                ResultRow(
                    label = stringResource(R.string.tools_finance_currency_source),
                    value = if (active.sourceLabel == RateParser.SOURCE_LABEL) {
                        stringResource(
                            R.string.tools_finance_currency_source_label,
                            stringResource(R.string.tools_finance_currency_provider_reference_rates),
                        )
                    } else {
                        active.sourceLabel
                    },
                )
                if (status.stale) {
                    ErrorNotice(
                        stringResource(
                            R.string.tools_finance_currency_rates_stale,
                            formatTimestamp(active.fetchedAtMillis),
                        ),
                    )
                } else {
                    InfoNote(
                        stringResource(
                            R.string.tools_finance_currency_cached_rates,
                            describeAge(status.ageMillis),
                        ),
                    )
                }
            } else {
                InfoNote(stringResource(R.string.tools_finance_currency_no_cached_rates))
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = { refresh() }, enabled = !refreshing) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        stringResource(
                            if (refreshing) R.string.tools_finance_currency_refreshing
                            else R.string.tools_finance_currency_refresh,
                        ),
                    )
                }
                if (refreshing) {
                    Text(
                        stringResource(R.string.tools_finance_currency_keeping_rates),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            refreshError?.let { ErrorNotice(localizedEngineError(it)) }
        }

        InfoNote(
            stringResource(R.string.tools_finance_currency_reference_rates_note),
            icon = Icons.Filled.Warning,
            tint = MaterialTheme.colorScheme.tertiary,
        )

        ExplanationCards(
            explanation = FinanceExplanations.build(
                FinanceExplanations.Content(
                    definition = args.tool.description,
                    formula = currencyFormula,
                    symbols = currencyVariables,
                    method = currencyMethod,
                    interpretation = currencyCaption,
                    limitations = currencyLimitations,
                ),
            ),
        )
    }
}
