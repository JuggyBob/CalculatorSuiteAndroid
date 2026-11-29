package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Compose-layer mapping for English tokens that engines inject as arguments
 * into already-translated templates. No engine text is rewritten and no new
 * sentence is introduced: the surrounding sentence stays the localized one and
 * only the argument is swapped for an existing localized label (or a minimal
 * token resource where no key existed). An unmapped token falls back to the
 * canonical English string.
 */
@Composable
fun localizedToken(value: String): String = when (value) {
    // Ring sizes: reuse the localized variable-meaning labels.
    "circumference" -> stringResource(R.string.tools_misc_var_circumference)
    "diameter" -> stringResource(R.string.tools_misc_var_diameter)

    // Ring and shoe notes.
    "above" -> stringResource(R.string.tools_convert_common_token_above)
    "below" -> stringResource(R.string.tools_convert_common_token_below)

    // WHO adult BMI bands and the word-bearing ends of their ranges.
    "Underweight" -> stringResource(R.string.tools_misc_bmi_category_underweight)
    "Healthy range" -> stringResource(R.string.tools_misc_bmi_category_healthy)
    "Overweight" -> stringResource(R.string.tools_misc_bmi_category_overweight)
    "Obesity class 1" -> stringResource(R.string.tools_misc_bmi_category_obesity_1)
    "Obesity class 2" -> stringResource(R.string.tools_misc_bmi_category_obesity_2)
    "Obesity class 3" -> stringResource(R.string.tools_misc_bmi_category_obesity_3)
    "below 18.5" -> stringResource(R.string.tools_misc_bmi_range_underweight)
    "18.5 – 24.9" -> stringResource(R.string.tools_misc_bmi_range_healthy)
    "25.0 – 29.9" -> stringResource(R.string.tools_misc_bmi_range_overweight)
    "30.0 – 34.9" -> stringResource(R.string.tools_misc_bmi_range_obesity_1)
    "35.0 – 39.9" -> stringResource(R.string.tools_misc_bmi_range_obesity_2)
    "40.0 and above" -> stringResource(R.string.tools_misc_bmi_range_obesity_3)

    // Interest mode and compounding frequency chips / caption arguments.
    "Simple" -> stringResource(R.string.tools_finance_interest_mode_simple)
    "Compound" -> stringResource(R.string.tools_finance_interest_mode_compound)
    "Annually" -> stringResource(R.string.tools_finance_frequency_annual)
    "Semi-annually" -> stringResource(R.string.tools_finance_frequency_semiannual)
    "Quarterly" -> stringResource(R.string.tools_finance_frequency_quarterly)
    "Monthly" -> stringResource(R.string.tools_finance_frequency_monthly)
    "Weekly" -> stringResource(R.string.tools_finance_frequency_weekly)
    "Daily" -> stringResource(R.string.tools_finance_frequency_daily)
    "Continuous" -> stringResource(R.string.tools_finance_frequency_continuous)

    // Resistor band names used by selectors and by localized explanation steps.
    "Black" -> stringResource(R.string.tools_electrical_band_black)
    "Brown" -> stringResource(R.string.tools_electrical_band_brown)
    "Red" -> stringResource(R.string.tools_electrical_band_red)
    "Orange" -> stringResource(R.string.tools_electrical_band_orange)
    "Yellow" -> stringResource(R.string.tools_electrical_band_yellow)
    "Green" -> stringResource(R.string.tools_electrical_band_green)
    "Blue" -> stringResource(R.string.tools_electrical_band_blue)
    "Violet" -> stringResource(R.string.tools_electrical_band_violet)
    "Grey" -> stringResource(R.string.tools_electrical_band_grey)
    "White" -> stringResource(R.string.tools_electrical_band_white)
    "Silver" -> stringResource(R.string.tools_electrical_band_silver)
    "Gold" -> stringResource(R.string.tools_electrical_band_gold)

    // Existing localized distance-unit labels.
    "Miles" -> stringResource(R.string.tools_misc_miles)
    "Kilometres" -> stringResource(R.string.tools_misc_kilometres)

    // Calorie note symbol injected into a translated sentence.
    "energy" -> stringResource(R.string.explain_health_calorie_var_energy)

    // Conjunction and the two symbol-label words of the parallel-current check.
    "and" -> stringResource(R.string.tools_common_token_and)
    "branch" -> stringResource(R.string.tools_electrical_token_branch)
    "total" -> stringResource(R.string.tools_electrical_token_total)

    // Multivariable operation chips; formulas and notation are untouched.
    "Partial derivative" -> stringResource(R.string.tools_calculus_operation_partial_derivative)
    "Gradient" -> stringResource(R.string.tools_calculus_operation_gradient)
    "Directional derivative" -> stringResource(R.string.tools_calculus_operation_directional_derivative)
    "Jacobian" -> stringResource(R.string.tools_calculus_operation_jacobian)
    "Hessian" -> stringResource(R.string.tools_calculus_operation_hessian)
    "Divergence" -> stringResource(R.string.tools_calculus_operation_divergence)
    "Curl" -> stringResource(R.string.tools_calculus_operation_curl)
    "Laplacian" -> stringResource(R.string.tools_calculus_operation_laplacian)
    "Critical points" -> stringResource(R.string.tools_calculus_operation_critical_points)
    "Double integral" -> stringResource(R.string.tools_calculus_operation_double_integral)
    "Triple integral" -> stringResource(R.string.tools_calculus_operation_triple_integral)
    "Line integral" -> stringResource(R.string.tools_calculus_operation_line_integral)

    // Shoe audiences injected (lowercased) into translated conversion errors.
    "men" -> stringResource(R.string.tools_convert_shoe_audience_men).lowercase()
    "women" -> stringResource(R.string.tools_convert_shoe_audience_women).lowercase()
    "children" -> stringResource(R.string.tools_convert_shoe_audience_children).lowercase()

    // Default circuit part names injected into translated validation errors.
    // A renamed part is not in this map and keeps its own name.
    "Resistor" -> stringResource(R.string.tools_electrical_part_resistor)
    "Voltage source" -> stringResource(R.string.tools_electrical_part_voltage_source)
    "Current source" -> stringResource(R.string.tools_electrical_part_current_source)
    "Switch" -> stringResource(R.string.tools_electrical_part_switch)
    "Ground" -> stringResource(R.string.tools_electrical_part_ground)
    "a part" -> stringResource(R.string.tools_electrical_part_any)

    else -> value
}

/** Localized converter family name for the linear explanation (`family.name.lowercase()`). */
@Composable
fun localizedConverterFamily(value: String): String = when (value) {
    "acceleration" -> stringResource(R.string.tools_convert_family_acceleration)
    "angle" -> stringResource(R.string.tools_convert_family_angle)
    "area" -> stringResource(R.string.tools_convert_family_area)
    "data storage" -> stringResource(R.string.tools_convert_family_data_storage)
    "energy" -> stringResource(R.string.tools_convert_family_energy)
    "force" -> stringResource(R.string.tools_convert_family_force)
    "length" -> stringResource(R.string.tools_convert_family_length)
    "power" -> stringResource(R.string.tools_convert_family_power)
    "pressure" -> stringResource(R.string.tools_convert_family_pressure)
    "speed" -> stringResource(R.string.tools_convert_family_speed)
    "temperature" -> stringResource(R.string.tools_convert_family_temperature)
    "time" -> stringResource(R.string.tools_convert_family_time)
    "torque" -> stringResource(R.string.tools_convert_family_torque)
    "volume" -> stringResource(R.string.tools_convert_family_volume)
    "volumetric flow" -> stringResource(R.string.tools_convert_family_volumetric_flow)
    "weight & mass" -> stringResource(R.string.tools_convert_family_weight_mass)
    else -> value
}

/** Localized calorie activity label; speed/pace notation stays verbatim. */
@Composable
fun localizedCalorieActivity(value: String): String = when (value) {
    "Walking, 3.2 km/h (level, slow)" -> stringResource(R.string.tools_misc_calorie_act_walking_3_2)
    "Walking, 5.6 km/h (brisk)" -> stringResource(R.string.tools_misc_calorie_act_walking_5_6)
    "Running, 8 km/h (7:30 min/km)" -> stringResource(R.string.tools_misc_calorie_act_running_8)
    "Running, 10 km/h (6:00 min/km)" -> stringResource(R.string.tools_misc_calorie_act_running_10)
    "Cycling, leisure, under 16 km/h" -> stringResource(R.string.tools_misc_calorie_act_cycling_leisure)
    "Cycling, 16–19 km/h (moderate)" -> stringResource(R.string.tools_misc_calorie_act_cycling_16_19)
    "Swimming, leisure" -> stringResource(R.string.tools_misc_calorie_act_swimming_leisure)
    "Swimming laps, vigorous" -> stringResource(R.string.tools_misc_calorie_act_swimming_laps)
    "Rowing machine, moderate" -> stringResource(R.string.tools_misc_calorie_act_rowing_moderate)
    "Elliptical trainer, moderate" -> stringResource(R.string.tools_misc_calorie_act_elliptical)
    "Jump rope, moderate" -> stringResource(R.string.tools_misc_calorie_act_jump_rope)
    "Weight training (general)" -> stringResource(R.string.tools_misc_calorie_act_weight_training)
    "Yoga, Hatha" -> stringResource(R.string.tools_misc_calorie_act_yoga)
    "Pilates" -> stringResource(R.string.tools_misc_calorie_act_pilates)
    "Dancing, general" -> stringResource(R.string.tools_misc_calorie_act_dancing)
    "Hiking, general" -> stringResource(R.string.tools_misc_calorie_act_hiking)
    "Rock climbing, moderate" -> stringResource(R.string.tools_misc_calorie_act_climbing)
    "Skiing, downhill, moderate" -> stringResource(R.string.tools_misc_calorie_act_skiing_downhill)
    "Skating (ice or roller), general" -> stringResource(R.string.tools_misc_calorie_act_skating)
    "Surfing, general" -> stringResource(R.string.tools_misc_calorie_act_surfing)
    "Gardening, general" -> stringResource(R.string.tools_misc_calorie_act_gardening)
    "Housework, general" -> stringResource(R.string.tools_misc_calorie_act_housework)
    "Golf, walking and carrying clubs" -> stringResource(R.string.tools_misc_calorie_act_golf)
    "Tennis, singles" -> stringResource(R.string.tools_misc_calorie_act_tennis)
    "Basketball, game" -> stringResource(R.string.tools_misc_calorie_act_basketball)
    "Soccer, casual" -> stringResource(R.string.tools_misc_calorie_act_soccer)
    "Volleyball, game" -> stringResource(R.string.tools_misc_calorie_act_volleyball)
    "Martial arts, moderate" -> stringResource(R.string.tools_misc_calorie_act_martial_arts)
    "Table tennis" -> stringResource(R.string.tools_misc_calorie_act_table_tennis)
    else -> value
}

/** Localized calorie activity group heading. */
@Composable
fun localizedCalorieGroup(value: String): String = when (value) {
    "Walking" -> stringResource(R.string.tools_misc_calorie_group_walking)
    "Running" -> stringResource(R.string.tools_misc_calorie_group_running)
    "Cycling" -> stringResource(R.string.tools_misc_calorie_group_cycling)
    "Water" -> stringResource(R.string.tools_misc_calorie_group_water)
    "Cardio equipment" -> stringResource(R.string.tools_misc_calorie_group_cardio_equipment)
    "Strength & flexibility" -> stringResource(R.string.tools_misc_calorie_group_strength_flexibility)
    "Dance" -> stringResource(R.string.tools_misc_calorie_group_dance)
    "Outdoors" -> stringResource(R.string.tools_misc_calorie_group_outdoors)
    "Home & garden" -> stringResource(R.string.tools_misc_calorie_group_home_garden)
    "Sports" -> stringResource(R.string.tools_misc_calorie_group_sports)
    else -> value
}

/**
 * Map the resistor-band words inside a preformatted `A – B – C` row value.
 * The separator, numbers and units are notation and are kept verbatim.
 */
@Composable
fun localizedBandTokens(value: String): String {
    val parts = value.split(" – ")
    val mapped = ArrayList<String>(parts.size)
    for (part in parts) mapped.add(localizedToken(part))
    return mapped.joinToString(" – ")
}

/** Resolve an ExplanationRes value after mapping every string argument. */
@Composable
fun localizedTextWithTokens(text: LocalizedText?, fallback: String?): String? {
    if (text == null) return fallback
    val mapped = text.copy(args = text.args.map { if (it is String) localizedToken(it) else it })
    return localizedText(mapped, fallback)
}

/** Resolve an engine-prose value after mapping every string argument. */
@Composable
fun localizedEngineTextWithTokens(text: LocalizedText?, fallback: String?): String? {
    if (text == null) return fallback
    val mapped = text.copy(args = text.args.map { if (it is String) localizedToken(it) else it })
    return localizedEngineText(mapped, fallback)
}

/** Non-null variant for one screen field. */
@Composable
fun localizedEngineStringWithTokens(text: LocalizedText?, fallback: String): String =
    localizedEngineTextWithTokens(text, fallback) ?: fallback

/** Per-item fallback for indexed engine lists whose arguments may be tokens. */
@Composable
fun localizedEngineNotesWithTokens(
    english: List<String>,
    resolve: (String) -> LocalizedText?,
): List<String> {
    val resolved = english.map { localizedEngineTextWithTokens(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}

/**
 * Pure formatter for the "(base: … J per kJ)" argument. The template is read
 * with `stringResource` by the caller (in composition) and only the numeric
 * factor and notation symbols are inserted here.
 */
fun formatBaseNote(template: String, factor: String, unitSymbol: String): String =
    template.replace("%1\$s", factor).replace("%2\$s", "J").replace("%3\$s", unitSymbol)
