package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.EngineErrorKeysFinance
import com.calcsuite.engine.finance.CurrencyCatalog
import com.calcsuite.engine.finance.Measure
import com.calcsuite.engine.finance.PriceUnit
import com.calcsuite.engine.finance.TipEngine
import java.util.Currency
import java.util.Locale

/**
 * Compose-layer token mapper for the finance engines. The engines keep their
 * canonical English enum labels; only the prose words injected into already
 * translated templates are swapped here. Symbols, SI/currency codes, formulas
 * and user-supplied product names are left untouched.
 */
object FinanceTokenL10n {
    private val IDS: Map<String, Int> = mapOf(
        // Unit-price dimensions (passed lowercased into cross-dimension errors).
        "mass" to R.string.tools_finance_dimension_mass,
        "volume" to R.string.tools_finance_dimension_volume,
        "count" to R.string.tools_finance_dimension_count,
        "length" to R.string.tools_finance_dimension_length,
        // Sale units shown in the picker and in the "group" column.
        "grams" to R.string.tools_finance_unit_grams,
        "kilograms" to R.string.tools_finance_unit_kilograms,
        "ounces" to R.string.tools_finance_unit_ounces,
        "pounds" to R.string.tools_finance_unit_pounds,
        "millilitres" to R.string.tools_finance_unit_millilitres,
        "litres" to R.string.tools_finance_unit_litres,
        "us fluid ounces" to R.string.tools_finance_unit_fluid_ounces_us,
        "metric cups (250 ml)" to R.string.tools_finance_unit_cups_metric,
        "items" to R.string.tools_finance_unit_items,
        "packs" to R.string.tools_finance_unit_packs,
        "millimetres" to R.string.tools_finance_unit_millimetres,
        "centimetres" to R.string.tools_finance_unit_centimetres,
        "metres" to R.string.tools_finance_unit_metres,
        "inches" to R.string.tools_finance_unit_inches,
        "feet" to R.string.tools_finance_unit_feet,
        // Tip rounding chips and their caption argument.
        "no rounding" to R.string.tools_finance_tip_rounding_none,
        "nearest 0.05" to R.string.tools_finance_tip_rounding_nearest_005,
        "nearest 1.00" to R.string.tools_finance_tip_rounding_nearest_100,
        // Formula words passed as arguments so the notation stays literal.
        "payment" to R.string.tools_finance_token_payment,
        "net" to R.string.tools_finance_token_net,
        "gross" to R.string.tools_finance_token_gross,
        "rate" to R.string.tools_finance_token_rate,
    )

    fun idFor(english: String): Int? = IDS[english.trim().lowercase(Locale.ROOT)]
}

/** Map one English finance token, keeping the original value when unmapped. */
@Composable
fun localizedFinanceToken(value: String): String {
    val id = FinanceTokenL10n.idFor(value) ?: return value
    return stringResource(id)
}

/** Localized label for one unit-price dimension. */
@Composable
fun localizedMeasure(measure: Measure): String = localizedFinanceToken(measure.label)

/** Localized label for one unit-price sale unit. */
@Composable
fun localizedPriceUnit(unit: PriceUnit): String = localizedFinanceToken(unit.label)

/** Localized label for one tip-rounding option. */
@Composable
fun localizedRounding(option: TipEngine.RoundingOption): String =
    localizedFinanceToken(option.label)

/**
 * Currency names come from the platform's locale-aware registry; the catalog's
 * English name is the fallback for codes the platform does not know (for
 * example the retired HRK). ISO codes and symbols are never translated.
 */
@Composable
fun localizedCurrencyName(code: String): String {
    val locale = LocalConfiguration.current.locales[0]
    val display = try {
        Currency.getInstance(code.trim().uppercase(Locale.ROOT)).getDisplayName(locale)
    } catch (_: IllegalArgumentException) {
        null
    }
    return display?.takeIf { it.isNotBlank() && it != code }
        ?: CurrencyCatalog.byCode(code)?.name
        ?: code
}

/**
 * Resolve a finance error carrier. For the cross-dimension error only the two
 * dimension arguments are mapped; the product name is user-supplied and stays
 * exactly as entered.
 */
@Composable
fun localizedFinanceError(carrier: EngineErrorMessage?, fallback: String?): String? {
    if (carrier == null) return fallback
    if (carrier.key != EngineErrorKeysFinance.UNIT_PRICE_CROSS_DIMENSION) {
        return localizedEngineError(carrier, fallback)
    }
    val args = carrier.args.mapIndexed { index, value ->
        if ((index == 1 || index == 3) && value is String) localizedFinanceToken(value) else value
    }
    return localizedEngineError(carrier.copy(args = args), fallback)
}
