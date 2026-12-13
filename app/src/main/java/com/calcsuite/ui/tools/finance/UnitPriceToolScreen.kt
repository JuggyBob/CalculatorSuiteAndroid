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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.finance.Measure
import com.calcsuite.engine.finance.ProductInput
import com.calcsuite.engine.finance.PriceUnit
import com.calcsuite.engine.finance.UnitPriceComparison
import com.calcsuite.engine.finance.UnitPriceEngine
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.Pill
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.FinanceExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineString
import com.calcsuite.ui.i18n.localizedFinanceError
import com.calcsuite.ui.i18n.localizedMeasure
import com.calcsuite.ui.i18n.localizedPriceUnit
import java.math.BigDecimal

/** One editable product line, serialised for [rememberSaveable]. */
internal data class ProductForm(
    val name: String = "",
    val price: String = "",
    val quantity: String = "1",
    val unitId: String = PriceUnit.KILOGRAM.id,
    val discount: String = "",
) {
    fun encode(): String = listOf(name, price, quantity, unitId, discount)
        .joinToString("\u001F") { it.replace('\u001F', ' ') }

    companion object {
        fun decode(raw: String): ProductForm {
            val parts = raw.split('\u001F')
            return ProductForm(
                name = parts.getOrElse(0) { "" },
                price = parts.getOrElse(1) { "" },
                quantity = parts.getOrElse(2) { "1" },
                unitId = parts.getOrElse(3) { PriceUnit.KILOGRAM.id },
                discount = parts.getOrElse(4) { "" },
            )
        }
    }
}

private val ProductListSaver = listSaver<List<ProductForm>, String>(
    save = { forms -> forms.map { it.encode() } },
    restore = { encoded -> encoded.map { ProductForm.decode(it) } },
)

/** A parsed product or the field-level reason it could not be used yet. */
private data class PreparedProduct(
    val input: ProductInput?,
    val priceError: String? = null,
    val quantityError: String? = null,
    val discountError: String? = null,
)

private fun defaultUnitFor(dimension: Measure): PriceUnit = when (dimension) {
    Measure.MASS -> PriceUnit.KILOGRAM
    Measure.VOLUME -> PriceUnit.LITRE
    Measure.COUNT -> PriceUnit.ITEM
    Measure.LENGTH -> PriceUnit.METRE
}

/**
 * Remaps every product whose unit belongs to another dimension (or is
 * unknown) to [dimension]'s default unit, keeping name/price/quantity/
 * discount text untouched. Products already in [dimension] keep their
 * chosen unit (e.g. grams), so switching dimension never orphans a form
 * with a cross-dimension unit the engine would reject.
 */
internal fun remapProductFormsForDimension(
    forms: List<ProductForm>,
    dimension: Measure,
): List<ProductForm> {
    val fallbackId = defaultUnitFor(dimension).id
    return forms.map { form ->
        val unit = PriceUnit.byId(form.unitId)
        if (unit != null && unit.measure == dimension) form else form.copy(unitId = fallbackId)
    }
}

/** A practical cap on comparison rows so a pasted list cannot grow forever. */
private const val MAX_PRODUCTS = 50

/**
 * "Which pack is actually cheaper?" — several products are normalised to the
 * same comparison unit (per kg, per L, per item, per m) and ranked by unit
 * price. The cheapest flag always follows the normalised price, never the
 * package price.
 */
@Composable
fun UnitPriceToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val unitPriceCopyLabel = stringResource(R.string.tools_finance_unit_price_clipboard_label)

    var dimensionId by rememberSaveable { mutableStateOf(args.prefill("dimensionId") ?: Measure.MASS.id) }
    var forms by rememberSaveable(stateSaver = ProductListSaver) {
        mutableStateOf(
            buildList {
                var i = 0
                while (true) {
                    val raw = args.prefill("product$i") ?: break
                    add(ProductForm.decode(raw))
                    i++
                }
            }.takeIf { it.isNotEmpty() } ?: listOf(ProductForm(), ProductForm()),
        )
    }
    val dimension = Measure.byId(dimensionId) ?: Measure.MASS

    val prepared: List<PreparedProduct> = forms.mapIndexed { index, form ->
        val unit = PriceUnit.byId(form.unitId) ?: PriceUnit.KILOGRAM
        val price = Num.parseOrNull(form.price)
        val quantity = Num.parseOrNull(form.quantity)
        val discountText = form.discount.trim()
        val discount = if (discountText.isEmpty()) BigDecimal.ZERO else Num.parseOrNull(discountText)
        val priceError = if (form.price.isNotBlank() && price == null) {
            stringResource(R.string.tools_finance_unit_price_error_price)
        } else null
        val quantityError = if (form.quantity.isNotBlank() && quantity == null) {
            stringResource(R.string.tools_finance_unit_price_error_quantity)
        } else null
        val discountError = if (discountText.isNotEmpty() && discount == null) {
            stringResource(R.string.tools_finance_error_valid_percentage)
        } else null
        val input = if (
            price != null && quantity != null && discount != null &&
            priceError == null && quantityError == null && discountError == null
        ) {
            ProductInput(
                name = form.name.trim().ifBlank {
                    stringResource(R.string.tools_finance_unit_price_product, index + 1)
                },
                price = price,
                quantity = quantity,
                unit = unit,
                discountPercent = discount,
            )
        } else {
            null
        }
        PreparedProduct(input, priceError, quantityError, discountError)
    }
    val inputs = prepared.mapNotNull { it.input }

    val comparison = if (inputs.isEmpty()) null else UnitPriceEngine.compare(dimension, inputs)
    val unitOptions = PriceUnit.entries.map { unit ->
        Option(unit.id, localizedPriceUnit(unit), group = localizedMeasure(unit.measure), symbol = unit.symbol)
    }

    // Explainer fields resolved at this seam; product editors, ranked rows and
    // rejected-product notices stay outside the shared card.
    val unitPriceBest = (comparison as? CalcResult.Ok<UnitPriceComparison>)?.value?.best
    val unitPriceFormula = stringResource(R.string.explain_finance_unit_price_formula)
    val unitPriceMethod = stringResource(R.string.explain_finance_unit_price_explanation)
    val unitPriceConditions = listOf(
        stringResource(R.string.tools_finance_unit_price_dimension_note),
        localizedEngineString(
            FinanceExplanationProse.text(UnitPriceEngine.CROSS_DIMENSION_NOTE),
            UnitPriceEngine.CROSS_DIMENSION_NOTE,
        ),
    )

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = Measure.entries.map { it.id to localizedMeasure(it) },
            selected = dimensionId,
            onSelect = { id ->
                val newDimension = Measure.byId(id) ?: Measure.MASS
                dimensionId = id
                forms = remapProductFormsForDimension(forms, newDimension)
            },
            label = stringResource(R.string.tools_finance_unit_price_compare_by),
        )
        InfoNote(stringResource(R.string.tools_finance_unit_price_dimension_note))

        forms.forEachIndexed { index, form ->
            SectionCard(
                title = stringResource(R.string.tools_finance_unit_price_product, index + 1),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PlainField(
                        label = stringResource(R.string.tools_finance_unit_price_name),
                        value = form.name,
                        onValueChange = { value ->
                            forms = forms.toMutableList().also { it[index] = form.copy(name = value) }
                        },
                        placeholder = stringResource(R.string.tools_finance_unit_price_name_placeholder),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            forms = forms.filterIndexed { i, _ -> i != index }
                        },
                        enabled = forms.size > 1,
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(
                                R.string.tools_finance_unit_price_remove_cd,
                                index + 1,
                            ),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NumberField(
                        label = stringResource(R.string.tools_finance_unit_price_price),
                        value = form.price,
                        onValueChange = { value ->
                            forms = forms.toMutableList().also { it[index] = form.copy(price = value) }
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = "2.50",
                        error = prepared[index].priceError,
                    )
                    NumberField(
                        label = stringResource(R.string.tools_finance_unit_price_quantity),
                        value = form.quantity,
                        onValueChange = { value ->
                            forms = forms.toMutableList().also { it[index] = form.copy(quantity = value) }
                        },
                        modifier = Modifier.weight(1f),
                        unit = PriceUnit.byId(form.unitId)?.symbol,
                        error = prepared[index].quantityError,
                    )
                }
                SelectField(
                    label = stringResource(R.string.tools_finance_unit_price_unit),
                    options = unitOptions,
                    selected = form.unitId,
                    onSelect = { value ->
                        forms = forms.toMutableList().also { it[index] = form.copy(unitId = value) }
                    },
                )
                NumberField(
                    label = stringResource(R.string.tools_finance_unit_price_discount),
                    value = form.discount,
                    onValueChange = { value ->
                        forms = forms.toMutableList().also { it[index] = form.copy(discount = value) }
                    },
                    unit = "%",
                    placeholder = "0",
                    error = prepared[index].discountError,
                )
            }
        }

        OutlinedButton(
            onClick = {
                if (forms.size < MAX_PRODUCTS) {
                    forms = forms + ProductForm(unitId = defaultUnitFor(dimension).id)
                }
            },
            enabled = forms.size < MAX_PRODUCTS,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.tools_finance_unit_price_add_product))
        }

        when (comparison) {
            null -> InfoNote(stringResource(R.string.tools_finance_unit_price_empty))

            is CalcResult.Err -> ErrorNotice(
                localizedFinanceError(comparison.error.l10n, comparison.error.message)
                    ?: comparison.error.message,
            )

            is CalcResult.Ok -> {
                val value = comparison.value
                val best = value.best
                if (best != null) {
                    val savedTitle = pluralStringResource(
                        R.plurals.tools_finance_unit_price_saved_title,
                        value.rows.size,
                        value.rows.size,
                        localizedMeasure(value.dimension).lowercase(),
                    )
                    val savedBest = stringResource(
                        R.string.tools_finance_unit_price_saved_best,
                        best.product.name,
                        fmt.num(best.unitPrice, precision = maxOf(fmt.precision, 8)),
                        value.dimension.baseSymbol,
                    )
                    ResultCard(
                        label = stringResource(R.string.tools_finance_unit_price_best_value),
                        value = fmt.num(best.unitPrice, precision = maxOf(fmt.precision, 8)),
                        unit = stringResource(
                            R.string.tools_finance_unit_price_per_base,
                            value.dimension.baseSymbol,
                        ),
                        caption = stringResource(
                            R.string.tools_finance_unit_price_best_caption,
                            best.product.name,
                            fmt.num(best.effectivePrice),
                            fmt.num(best.product.quantity),
                            best.product.unit.symbol,
                            fmt.num(best.quantityInBase, precision = maxOf(fmt.precision, 8)),
                            value.dimension.baseSymbol,
                        ),
                        onCopy = { copy(it, unitPriceCopyLabel) },
                        copyValue = Num.formatForCopy(best.unitPrice),
                        onSave = {
                            args.onRecord.record(
                                savedTitle,
                                savedBest,
                                (listOf("dimensionId" to dimensionId) +
                                    forms.mapIndexed { i, form -> "product$i" to form.encode() }).toMap(),
                            )
                        },
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pill(
                        text = stringResource(
                            R.string.tools_finance_unit_price_cheapest,
                            best?.product?.name ?: "—",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (value.rows.size > 1) {
                        Pill(
                            pluralStringResource(
                                R.plurals.tools_finance_unit_price_comparable_count,
                                value.rows.size,
                                value.rows.size,
                            ),
                        )
                    }
                }

                value.rows.forEach { row ->
                    ResultRow(
                        label = if (row.product.discountPercent.signum() > 0) {
                            stringResource(
                                R.string.tools_finance_unit_price_row_label_discount,
                                row.rank,
                                row.product.name,
                                fmt.num(row.effectivePrice),
                                fmt.num(row.product.quantity),
                                row.product.unit.symbol,
                                fmt.num(row.product.discountPercent),
                            )
                        } else {
                            stringResource(
                                R.string.tools_finance_unit_price_row_label,
                                row.rank,
                                row.product.name,
                                fmt.num(row.effectivePrice),
                                fmt.num(row.product.quantity),
                                row.product.unit.symbol,
                            )
                        },
                        value = fmt.num(row.unitPrice, precision = maxOf(fmt.precision, 8)),
                        unit = stringResource(
                            R.string.tools_finance_unit_price_per_base,
                            value.dimension.baseSymbol,
                        ),
                        emphasis = row.bestValue,
                        onCopy = { copy(Num.formatForCopy(row.unitPrice), unitPriceCopyLabel) },
                    )
                }

                if (value.rejected.isNotEmpty()) {
                    value.rejected.forEach { rejected ->
                        // The nested normalization error already has a localized
                        // carrier. Resolve it first and feed the translated reason
                        // into the two-argument "name: reason" template, keeping
                        // the canonical English message as the final fallback.
                        val reason = localizedEngineError(rejected.reasonL10n, null)
                        val carrier = rejected.l10n
                        val text = if (reason != null && carrier != null) {
                            localizedEngineError(
                                carrier.copy(
                                    args = listOf(carrier.args.getOrNull(0) ?: "", reason),
                                ),
                                rejected.message,
                            ) ?: rejected.message
                        } else {
                            localizedEngineError(carrier, rejected.message) ?: rejected.message
                        }
                        ErrorNotice(text)
                    }
                }
            }
        }

        InfoNote(
            localizedEngineString(
                FinanceExplanationProse.text(UnitPriceEngine.CROSS_DIMENSION_NOTE),
                UnitPriceEngine.CROSS_DIMENSION_NOTE,
            ),
        )
        InfoNote(stringResource(R.string.tools_finance_unit_price_discount_note))

        ExplanationCards(
            explanation = FinanceExplanations.build(
                FinanceExplanations.Content(
                    definition = args.tool.description,
                    formula = unitPriceFormula,
                    // This tool's formula has no symbol legend of its own.
                    symbols = emptyList(),
                    conditions = unitPriceConditions,
                    method = unitPriceMethod,
                    interpretation = stringResource(
                        R.string.tools_finance_unit_price_cheapest,
                        unitPriceBest?.product?.name ?: "—",
                    ),
                    limitations = stringResource(R.string.tools_finance_unit_price_discount_note),
                ),
            ),
        )
    }
}
