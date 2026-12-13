package com.calcsuite.ui.tools.convert

import androidx.compose.foundation.layout.Arrangement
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
import com.calcsuite.engine.convert.FuelEngine
import com.calcsuite.engine.convert.FuelFamily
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
import com.calcsuite.ui.i18n.ConvertExplanationProse
import com.calcsuite.ui.i18n.ConvertExplanations
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineString
import java.math.BigDecimal

@Composable
fun FuelToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val resultLabel = stringResource(R.string.tools_convert_result)

    var fromId by rememberSaveable {
        mutableStateOf(
            args.prefill("fromId")?.takeIf { it in FuelFamily.unitIds } ?: "l_100km",
        )
    }
    var toId by rememberSaveable {
        mutableStateOf(
            args.prefill("toId")?.takeIf { it in FuelFamily.unitIds } ?: "mpg_us",
        )
    }
    var input by rememberSaveable { mutableStateOf(args.prefill("input") ?: "7.84") }

    val options = remember {
        FuelFamily.unitIds.map { Option(it, FuelFamily.label(it), null, FuelFamily.symbol(it)) }
    }
    val parsed = Num.parseOrNull(input)
    val conversion: CalcResult<BigDecimal>? = parsed?.let { FuelEngine.convert(it, fromId, toId) }
    val resultValue = (conversion as? CalcResult.Ok)?.value
    val error = when {
        input.isBlank() -> null
        parsed == null -> stringResource(R.string.tools_convert_error_valid_number)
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
            label = stringResource(R.string.tools_convert_fuel_consumption),
            value = input,
            onValueChange = { input = it },
            unit = FuelFamily.symbol(fromId),
            error = error,
        )

        ResultCard(
            label = resultLabel,
            value = resultValue?.let { fmt.num(it, precision = maxOf(fmt.precision, 10)) },
            unit = FuelFamily.symbol(toId),
            error = when {
                resultValue == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, resultLabel) },
            copyValue = resultValue?.let { Num.formatForCopy(it) },
            onSave = resultValue?.let {
                {
                    args.onRecord.record(
                        "${Num.formatForCopy(parsed!!)} ${FuelFamily.symbol(fromId)} → ${FuelFamily.symbol(toId)}",
                        "${Num.formatForCopy(it)} ${FuelFamily.symbol(toId)}",
                        mapOf(
                            "fromId" to fromId,
                            "toId" to toId,
                            "input" to input,
                        ),
                    )
                }
            },
        )

        val oneWay = remember(fromId, toId) { FuelEngine.convert(BigDecimal.ONE, fromId, toId).valueOrNull() }
        val otherWay = remember(fromId, toId) { FuelEngine.convert(BigDecimal.ONE, toId, fromId).valueOrNull() }
        if (oneWay != null && otherWay != null) {
            ResultRow(
                label = "1 ${FuelFamily.symbol(fromId)} =",
                value = fmt.num(oneWay, precision = maxOf(fmt.precision, 10)),
                unit = FuelFamily.symbol(toId),
            )
            ResultRow(
                label = "1 ${FuelFamily.symbol(toId)} =",
                value = fmt.num(otherWay, precision = maxOf(fmt.precision, 10)),
                unit = FuelFamily.symbol(fromId),
            )
        }

        // The trip calculator is an interactive panel; its formula caption and
        // engine note stay there rather than moving into the explainer.
        ConvertExplanationCards(
            explanation = ConvertExplanations.build(
                formula = "L/100 km = 100 ÷ (km/L) = 235.21 ÷ (mpg US) = 282.48 ÷ (mpg Imp)",
                method = stringResource(R.string.explain_convert_fuel_explanation),
            ),
        )

        FuelTripPanel(args, fmt)
    }
}

@Composable
private fun FuelTripPanel(args: ToolArgs, fmt: Fmt) {
    val copy = rememberCopyAction()
    val fuelNeededLabel = stringResource(R.string.tools_convert_fuel_needed)
    val fuelCostLabel = stringResource(R.string.tools_convert_fuel_cost)
    ExpandablePanel(title = stringResource(R.string.tools_convert_fuel_trip_panel_title)) {
        var distanceText by rememberSaveable { mutableStateOf(args.prefill("distanceText") ?: "450") }
        var consumptionText by rememberSaveable {
            mutableStateOf(args.prefill("consumptionText") ?: "7.84")
        }
        var consumptionUnit by rememberSaveable {
            mutableStateOf(
                args.prefill("consumptionUnit")?.takeIf { it in FuelFamily.unitIds } ?: "l_100km",
            )
        }
        var priceText by rememberSaveable { mutableStateOf(args.prefill("priceText") ?: "1.75") }

        val options = remember {
            FuelFamily.unitIds.map { Option(it, FuelFamily.label(it), null, FuelFamily.symbol(it)) }
        }
        val distance = Num.parseOrNull(distanceText)
        val consumption = Num.parseOrNull(consumptionText)
        val price = Num.parseOrNull(priceText)
        val trip: CalcResult<FuelEngine.TripFuel>? = if (distance != null && consumption != null && price != null) {
            FuelEngine.tripFuel(distance, consumption, consumptionUnit, price)
        } else {
            null
        }
        val tripValue = (trip as? CalcResult.Ok)?.value
        val error = when {
            distanceText.isBlank() || consumptionText.isBlank() || priceText.isBlank() -> null
            distance == null -> stringResource(R.string.tools_convert_fuel_error_valid_distance)
            consumption == null -> stringResource(R.string.tools_convert_fuel_error_valid_consumption)
            price == null -> stringResource(R.string.tools_convert_fuel_error_valid_price)
            trip is CalcResult.Err -> localizedEngineError(trip.error)
            else -> null
        }

        NumberField(
            label = stringResource(R.string.tools_convert_fuel_trip_distance),
            value = distanceText,
            onValueChange = { distanceText = it },
            unit = "km",
            error = if (distance == null && distanceText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        SelectField(
            label = stringResource(R.string.tools_convert_fuel_consumption_unit),
            options = options,
            selected = consumptionUnit,
            onSelect = { consumptionUnit = it },
        )
        NumberField(
            label = stringResource(R.string.tools_convert_fuel_consumption),
            value = consumptionText,
            onValueChange = { consumptionText = it },
            unit = FuelFamily.symbol(consumptionUnit),
            error = if (consumption == null && consumptionText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )
        NumberField(
            label = stringResource(R.string.tools_convert_fuel_price_per_litre),
            value = priceText,
            onValueChange = { priceText = it },
            unit = "per L",
            error = if (price == null && priceText.isNotBlank()) {
                stringResource(R.string.tools_convert_error_valid_number)
            } else null,
        )

        val tripRecord = stringResource(R.string.tools_convert_fuel_record_trip)
        val tripValueRecord = stringResource(R.string.tools_convert_fuel_record_trip_value)
        ResultCard(
            label = fuelNeededLabel,
            value = tripValue?.let { fmt.num(it.fuelLitres, precision = maxOf(fmt.precision, 10)) },
            unit = "L",
            error = when {
                tripValue == null && error != null -> error
                else -> null
            },
            onCopy = { copy(it, fuelNeededLabel) },
            copyValue = tripValue?.let { Num.formatForCopy(it.fuelLitres) },
            onSave = tripValue?.let {
                {
                    args.onRecord.record(
                        tripRecord.format(
                            Num.formatForCopy(distance!!), Num.formatForCopy(consumption!!),
                            FuelFamily.symbol(consumptionUnit),
                        ),
                        tripValueRecord.format(
                            Num.formatForCopy(it.fuelLitres),
                            Num.formatForCopy(Num.roundTo(it.cost, 2)),
                        ),
                        mapOf(
                            "distanceText" to distanceText,
                            "consumptionText" to consumptionText,
                            "consumptionUnit" to consumptionUnit,
                            "priceText" to priceText,
                        ),
                    )
                }
            },
        )
        if (tripValue != null) {
            ResultCard(
                label = fuelCostLabel,
                value = fmt.num(Num.roundTo(tripValue.cost, 2), precision = 10),
                caption = "cost = litres × price per litre",
                onCopy = { copy(it, fuelCostLabel) },
                copyValue = Num.formatForCopy(Num.roundTo(tripValue.cost, 2)),
            )
            if (consumptionUnit != "l_100km") {
                ResultRow(
                    label = stringResource(R.string.tools_convert_fuel_consumption_l100km),
                    value = fmt.num(tripValue.litresPer100km, precision = maxOf(fmt.precision, 10)),
                    unit = "L/100km",
                )
            }
            tripValue.note?.let { note ->
                PanelNote(localizedEngineString(ConvertExplanationProse.text(note), note))
            }
        }
    }
}
