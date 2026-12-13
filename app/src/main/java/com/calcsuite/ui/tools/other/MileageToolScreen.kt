package com.calcsuite.ui.tools.other
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.other.DistanceUnit
import com.calcsuite.engine.other.FuelUnit
import com.calcsuite.engine.other.MileageEngine
import com.calcsuite.engine.other.MileageResult
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.OtherExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedFuelUnit
import com.calcsuite.ui.i18n.localizedOtherNotes

/**
 * Trip distance, fuel economy and trip cost.
 *
 * Distance can come from two odometer readings or be entered directly; the
 * fuel is entered in litres, US gallons or imperial gallons and the optional
 * price is interpreted per selected fuel unit. Fuel economy (L/100 km, mpg),
 * fuel consumption (km/L) and cost are separate labelled quantities.
 */
@Composable
fun MileageToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val context = LocalContext.current

    var useOdometer by rememberSaveable { mutableStateOf(args.prefill("useOdometer")?.toBooleanStrictOrNull() ?: true) }
    var startOdometer by rememberSaveable { mutableStateOf(args.prefill("startOdometer") ?: "") }
    var endOdometer by rememberSaveable { mutableStateOf(args.prefill("endOdometer") ?: "") }
    var distanceText by rememberSaveable { mutableStateOf(args.prefill("distanceText") ?: "") }
    var distanceUnit by rememberSaveable { mutableStateOf(DistanceUnit.entries.firstOrNull { it.name == args.prefill("distanceUnit") } ?: DistanceUnit.KILOMETRES) }
    var fuelText by rememberSaveable { mutableStateOf(args.prefill("fuelText") ?: "") }
    var fuelUnit by rememberSaveable { mutableStateOf(FuelUnit.entries.firstOrNull { it.name == args.prefill("fuelUnit") } ?: FuelUnit.LITRES) }
    var priceText by rememberSaveable { mutableStateOf(args.prefill("priceText") ?: "") }

    val start = Num.parseOrNull(startOdometer)
    val end = Num.parseOrNull(endOdometer)
    val distance = Num.parseOrNull(distanceText)
    val fuel = Num.parseOrNull(fuelText)
    val price = Num.parseOrNull(priceText)
    val priceEntered = priceText.isNotBlank()

    val computed: CalcResult<MileageResult>? = when {
        fuel == null || (priceEntered && price == null) -> null
        useOdometer -> if (start != null && end != null) {
            MileageEngine.fromOdometer(start, end, distanceUnit, fuel, fuelUnit, price)
        } else {
            null
        }
        else -> if (distance != null) {
            MileageEngine.compute(distance, distanceUnit, fuel, fuelUnit, price)
        } else {
            null
        }
    }
    val result = (computed as? CalcResult.Ok)?.value
    val error = (computed as? CalcResult.Err)?.error?.message
    // Additive carrier: the English `error` above stays the fallback.
    val errorL10n = (computed as? CalcResult.Err)?.error?.l10n

    val fuelOptions = FuelUnit.entries.map { Option(it, localizedFuelUnit(it), null, it.symbol) }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = listOf(
                true to stringResource(R.string.tools_misc_distance_input_odometer),
                false to stringResource(R.string.tools_misc_distance_input_trip),
            ),
            selected = useOdometer,
            onSelect = { useOdometer = it },
            label = stringResource(R.string.tools_misc_label_distance_input),
        )
        SegmentedChoice(
            options = listOf(
                DistanceUnit.KILOMETRES to stringResource(R.string.tools_misc_kilometres),
                DistanceUnit.MILES to stringResource(R.string.tools_misc_miles),
            ),
            selected = distanceUnit,
            onSelect = { distanceUnit = it },
            label = stringResource(R.string.tools_misc_label_distance_unit),
        )

        if (useOdometer) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NumberField(
                    label = stringResource(R.string.tools_misc_start_odometer),
                    value = startOdometer,
                    onValueChange = { startOdometer = it },
                    unit = distanceUnit.symbol,
                    placeholder = stringResource(R.string.tools_misc_placeholder_start_odometer),
                    error = parseErrorMileage(startOdometer),
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    label = stringResource(R.string.tools_misc_end_odometer),
                    value = endOdometer,
                    onValueChange = { endOdometer = it },
                    unit = distanceUnit.symbol,
                    placeholder = stringResource(R.string.tools_misc_placeholder_end_odometer),
                    error = parseErrorMileage(endOdometer),
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            NumberField(
                label = stringResource(R.string.tools_misc_distance_input_trip),
                value = distanceText,
                onValueChange = { distanceText = it },
                unit = distanceUnit.symbol,
                placeholder = stringResource(R.string.tools_misc_placeholder_trip_distance),
                error = parseErrorMileage(distanceText),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NumberField(
                label = stringResource(R.string.tools_misc_fuel_used),
                value = fuelText,
                onValueChange = { fuelText = it },
                unit = fuelUnit.symbol,
                placeholder = stringResource(R.string.tools_misc_placeholder_fuel),
                error = parseErrorMileage(fuelText),
                modifier = Modifier.weight(1f),
            )
            SelectField(
                label = stringResource(R.string.tools_misc_fuel_unit),
                options = fuelOptions,
                selected = fuelUnit,
                onSelect = { fuelUnit = it },
                modifier = Modifier.weight(1f),
            )
        }

        NumberField(
            label = stringResource(R.string.tools_misc_price_per_unit, fuelUnit.symbol),
            value = priceText,
            onValueChange = { priceText = it },
            unit = stringResource(R.string.tools_misc_unit_per, fuelUnit.symbol),
            placeholder = stringResource(R.string.tools_misc_placeholder_price),
            error = if (priceEntered && price == null) {
                stringResource(R.string.tools_misc_error_enter_valid_number)
            } else {
                null
            },
        )

        ResultCard(
            label = stringResource(R.string.tools_misc_fuel_economy),
            value = result?.let { fmt.num(it.litresPer100Km, precision = maxOf(fmt.precision, 10)) },
            unit = "L/100 km",
            approx = true,
            caption = stringResource(R.string.tools_misc_caption_fuel_economy),
            error = localizedEngineError(errorL10n, error),
            onSave = result?.let { r ->
                {
                    val summary = if (useOdometer) {
                        str(context, 
                            R.string.tools_misc_record_mileage_odometer,
                            startOdometer,
                            endOdometer,
                            distanceUnit.symbol,
                            fuelText,
                            fuelUnit.symbol,
                        )
                    } else {
                        str(context, 
                            R.string.tools_misc_record_mileage_direct,
                            distanceText,
                            distanceUnit.symbol,
                            fuelText,
                            fuelUnit.symbol,
                        )
                    }
                    val costSuffix = r.totalCost?.let {
                        str(context, 
                            R.string.tools_misc_record_cost_suffix,
                            fmt.num(it, precision = maxOf(fmt.precision, 10)),
                        )
                    }.orEmpty()
                    args.onRecord.record(
                        summary,
                        str(context, 
                            R.string.tools_misc_record_mileage_result,
                            fmt.num(r.litresPer100Km, precision = maxOf(fmt.precision, 10)),
                            fmt.num(r.kmPerLitre, precision = maxOf(fmt.precision, 10)),
                            costSuffix,
                        ),
                        mapOf(
                            "useOdometer" to useOdometer.toString(),
                            "startOdometer" to startOdometer,
                            "endOdometer" to endOdometer,
                            "distanceText" to distanceText,
                            "distanceUnit" to distanceUnit.name,
                            "fuelText" to fuelText,
                            "fuelUnit" to fuelUnit.name,
                            "priceText" to priceText,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            ResultRow(
                label = stringResource(R.string.tools_misc_fuel_consumption),
                value = fmt.num(result.kmPerLitre, precision = maxOf(fmt.precision, 10)),
                unit = "km/L",
                emphasis = true,
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_fuel_economy),
                value = fmt.num(result.mpgUs, precision = maxOf(fmt.precision, 10)),
                unit = "mpg (US)",
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_fuel_economy),
                value = fmt.num(result.mpgImperial, precision = maxOf(fmt.precision, 10)),
                unit = "mpg (Imp)",
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_distance_input_trip),
                value = fmt.num(result.distanceKm, precision = maxOf(fmt.precision, 10)),
                unit = "km",
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_distance_input_trip),
                value = fmt.num(result.distanceMiles, precision = maxOf(fmt.precision, 10)),
                unit = "mi",
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_fuel_used),
                value = fmt.num(result.fuelLitres, precision = maxOf(fmt.precision, 10)),
                unit = "L",
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_fuel_used),
                value = fmt.num(result.fuelUsGallons, precision = maxOf(fmt.precision, 10)),
                unit = "gal (US)",
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_fuel_used),
                value = fmt.num(result.fuelImperialGallons, precision = maxOf(fmt.precision, 10)),
                unit = "gal (Imp)",
            )
            result.totalCost?.let {
                ResultRow(
                    label = stringResource(R.string.tools_misc_total_cost),
                    value = fmt.num(it, precision = maxOf(fmt.precision, 10)),
                    emphasis = true,
                )
            }
            result.costPerKm?.let {
                ResultRow(
                    label = stringResource(R.string.tools_misc_cost_per_km),
                    value = fmt.num(it, precision = maxOf(fmt.precision, 10)),
                )
            }
            result.costPerMile?.let {
                ResultRow(
                    label = stringResource(R.string.tools_misc_cost_per_mile),
                    value = fmt.num(it, precision = maxOf(fmt.precision, 10)),
                )
            }
        }

        FormulaCard(
            formula = "L/100 km = 100 × litres ÷ km        km/L = km ÷ litres        mpg = miles ÷ gallons",
            explanation = stringResource(
                R.string.explain_other_mileage_explanation,
                "1 US gal = 3.785 411 784 L, 1 Imp gal = 4.546 09 L",
            ),
            variables = listOf(
                "L" to stringResource(R.string.tools_misc_var_litres_fuel),
                "km" to stringResource(R.string.tools_misc_var_trip_distance_km),
                "mpg" to stringResource(R.string.tools_misc_var_miles_per_gallon),
            ),
        )

        localizedOtherNotes(result?.notes.orEmpty(), OtherExplanationProse::text)
            .forEach { InfoNote(it) }
        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_mileage_empty))
        }
    }
}

@Composable
private fun parseErrorMileage(raw: String): String? =
    if (raw.isBlank() || Num.parseOrNull(raw) != null) {
        null
    } else {
        stringResource(R.string.tools_misc_error_enter_valid_number)
    }


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
