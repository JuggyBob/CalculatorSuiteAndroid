package com.calcsuite.ui.tools.convert

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.convert.CookingEngine
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.Fmt
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.ConvertExplanations
import java.math.BigDecimal

@Composable
fun CookingToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val resultLabel = stringResource(R.string.tools_convert_result)

    var fromId by rememberSaveable {
        mutableStateOf(
            args.prefill("fromId")?.takeIf { CookingEngine.unit(it) != null } ?: "cup_us",
        )
    }
    var toId by rememberSaveable {
        mutableStateOf(
            args.prefill("toId")?.takeIf { CookingEngine.unit(it) != null } ?: "mL",
        )
    }
    var input by rememberSaveable { mutableStateOf(args.prefill("input") ?: "1") }

    val options = remember {
        CookingEngine.units.map { Option(it.id, it.label, it.group, it.symbol) }
    }
    val from = CookingEngine.unit(fromId)
    val to = CookingEngine.unit(toId)
    val parsed = Num.parseOrNull(input)
    val sameDimension = from != null && to != null && from.dimension == to.dimension
    val conversion: CalcResult<BigDecimal>? =
        if (parsed != null && sameDimension) CookingEngine.convert(parsed, fromId, toId) else null
    val resultValue = (conversion as? CalcResult.Ok)?.value
    val error = when {
        input.isBlank() -> null
        parsed == null -> stringResource(R.string.tools_convert_error_valid_number)
        !sameDimension -> stringResource(R.string.tools_convert_cooking_need_density)
        conversion is CalcResult.Err -> localizedEngineError(conversion.error)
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectField(
                label = stringResource(R.string.tools_convert_from),
                options = options,
                selected = fromId,
                onSelect = { fromId = it },
                modifier = Modifier.weight(1f),
            )
            SelectField(
                label = stringResource(R.string.tools_convert_to),
                options = options,
                selected = toId,
                onSelect = { toId = it },
                modifier = Modifier.weight(1f),
            )
        }

        NumberField(
            label = stringResource(R.string.tools_convert_cooking_amount),
            value = input,
            onValueChange = { input = it },
            unit = from?.symbol ?: "",
            error = error,
        )

        ResultCard(
            label = resultLabel,
            value = resultValue?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = to?.symbol,
            error = when {
                resultValue == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, resultLabel) },
            copyValue = resultValue?.let { Num.formatForCopy(it) },
            onSave = resultValue?.let {
                {
                    args.onRecord.record(
                        "${Num.formatForCopy(parsed!!)} ${from?.symbol} → ${to?.symbol}",
                        "${Num.formatForCopy(it)} ${to?.symbol}",
                        mapOf(
                            "fromId" to fromId,
                            "toId" to toId,
                            "input" to input,
                        ),
                    )
                }
            },
        )

        val factor = remember(fromId, toId) {
            if (sameDimension) CookingEngine.convert(BigDecimal.ONE, fromId, toId).valueOrNull() else null
        }
        if (factor != null) {
            ResultRow(
                label = "1 ${from?.symbol} =",
                value = fmt.num(factor, precision = maxOf(fmt.precision, 10)),
                unit = to?.symbol,
            )
        }

        // The density panel below is an interactive input control; it stays
        // outside the explainer together with its own InfoNote and ResultCard.
        ConvertExplanationCards(
            explanation = ConvertExplanations.build(
                formula = stringResource(R.string.explain_convert_cooking_formula),
                symbols = listOf(
                    stringResource(R.string.explain_convert_cooking_var_density_symbol) to
                        stringResource(R.string.explain_convert_cooking_var_density, "g/mL"),
                    stringResource(R.string.tools_convert_cooking_cup_us_label) to
                        stringResource(R.string.explain_convert_cooking_var_cup_us),
                    stringResource(R.string.tools_convert_cooking_cup_imp_label) to
                        stringResource(R.string.explain_convert_cooking_var_cup_imp),
                ),
                method = stringResource(R.string.explain_convert_cooking_explanation),
            ),
        )

        DensityPanel(args, fmt, fromId, toId, input, parsed)
    }
}

@Composable
private fun DensityPanel(
    args: ToolArgs,
    fmt: Fmt,
    fromId: String,
    toId: String,
    input: String,
    parsed: BigDecimal?,
) {
    val copy = rememberCopyAction()
    val resultLabel = stringResource(R.string.tools_convert_result)
    ExpandablePanel(title = stringResource(R.string.tools_convert_cooking_density_panel_title)) {
        var ingredientName by rememberSaveable {
            mutableStateOf(
                args.prefill("ingredientName")?.takeIf { CookingEngine.ingredient(it) != null }
                    ?: CookingEngine.ingredients.first().name,
            )
        }
        var densityText by rememberSaveable { mutableStateOf(args.prefill("densityText") ?: "1.0") }

        val ingredientOptions = remember {
            CookingEngine.ingredients.map { Option(it.name, it.name) }
        }
        val density = Num.parseOrNull(densityText)
        val from = CookingEngine.unit(fromId)
        val to = CookingEngine.unit(toId)
        val conversion: CalcResult<BigDecimal>? =
            if (parsed != null && density != null) {
                CookingEngine.convertWithDensity(parsed, fromId, toId, density)
            } else {
                null
            }
        val resultValue = (conversion as? CalcResult.Ok)?.value
        val error = when {
            input.isBlank() || densityText.isBlank() -> null
            parsed == null -> stringResource(R.string.tools_convert_cooking_error_valid_amount)
            density == null -> stringResource(R.string.tools_convert_cooking_error_valid_density)
            conversion is CalcResult.Err -> localizedEngineError(conversion.error)
            else -> null
        }

        SelectField(
            label = stringResource(R.string.tools_convert_cooking_ingredient),
            options = ingredientOptions,
            selected = ingredientName,
            onSelect = { name ->
                ingredientName = name
                CookingEngine.ingredient(name)?.let { densityText = it.densityGPerMl.toPlainString() }
            },
        )
        NumberField(
            label = stringResource(R.string.tools_convert_cooking_density),
            value = densityText,
            onValueChange = { densityText = it },
            unit = "g/mL",
            error = if (density == null && densityText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                ResultRow(
                    label = stringResource(R.string.tools_convert_from),
                    value = from?.label ?: fromId,
                    unit = from?.symbol,
                )
            }
            Column(Modifier.weight(1f)) {
                ResultRow(
                    label = stringResource(R.string.tools_convert_to),
                    value = to?.label ?: toId,
                    unit = to?.symbol,
                )
            }
        }
        val densityRecord = stringResource(R.string.tools_convert_cooking_record_density, densityText)
        ResultCard(
            label = stringResource(R.string.tools_convert_cooking_result_with_density),
            value = resultValue?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = to?.symbol,
            caption = stringResource(
                R.string.tools_convert_cooking_caption,
                ingredientName.lowercase(),
                densityText.ifBlank { "?" },
            ),
            error = when {
                resultValue == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, resultLabel) },
            copyValue = resultValue?.let { Num.formatForCopy(it) },
            onSave = resultValue?.let {
                {
                    args.onRecord.record(
                        "${Num.formatForCopy(parsed!!)} ${from?.symbol} ${fromId} → ${to?.symbol} $densityRecord",
                        "${Num.formatForCopy(it)} ${to?.symbol}",
                        mapOf(
                            "fromId" to fromId,
                            "toId" to toId,
                            "input" to input,
                            "ingredientName" to ingredientName,
                            "densityText" to densityText,
                        ),
                    )
                }
            },
        )
        PanelNote(stringResource(R.string.tools_convert_cooking_density_info))
        ResultRow(
            label = stringResource(R.string.tools_convert_cooking_water_reference),
            value = "${fmt.num(BigDecimal.ONE, precision = 4)} g/mL",
        )
    }
}
