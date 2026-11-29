package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Explicit, direct resource-id registry for engine-generated explanation
 * prose resolved at the Compose seam. Kept separate from ExplanationRes so
 * the FormulaCard keys in the same resource files stay out of its registry.
 * No Context or getIdentifier lookup is used.
 */
object EngineExplanationRes {
    val IDS: Map<String, Int> = mapOf(
        """explain_finance_loan_disclaimer""" to R.string.explain_finance_loan_disclaimer,
        """explain_finance_tax_multi_note""" to R.string.explain_finance_tax_multi_note,
        """explain_finance_unit_price_cross_dimension_note""" to R.string.explain_finance_unit_price_cross_dimension_note,
        """explain_finance_loan_schedule_note""" to R.string.explain_finance_loan_schedule_note,
        """explain_finance_unit_price_rejected""" to R.string.explain_finance_unit_price_rejected,
        """explain_finance_loan_payoff_unavailable""" to R.string.explain_finance_loan_payoff_unavailable,
        """explain_finance_loan_payoff_months""" to R.string.explain_finance_loan_payoff_months,
        """explain_finance_loan_payoff_month""" to R.string.explain_finance_loan_payoff_month,
        """explain_finance_loan_payoff_years""" to R.string.explain_finance_loan_payoff_years,
        """explain_finance_loan_payoff_year""" to R.string.explain_finance_loan_payoff_year,
        """explain_finance_loan_payoff_years_months""" to R.string.explain_finance_loan_payoff_years_months,
        """explain_finance_loan_payoff_years_month""" to R.string.explain_finance_loan_payoff_years_month,
        """explain_finance_loan_payoff_year_months""" to R.string.explain_finance_loan_payoff_year_months,
        """explain_finance_loan_payoff_year_month""" to R.string.explain_finance_loan_payoff_year_month,
        """explain_finance_currency_age_just_now""" to R.string.explain_finance_currency_age_just_now,
        """explain_finance_currency_age_minutes_ago""" to R.string.explain_finance_currency_age_minutes_ago,
        """explain_finance_currency_age_minute_ago""" to R.string.explain_finance_currency_age_minute_ago,
        """explain_finance_currency_age_hours_ago""" to R.string.explain_finance_currency_age_hours_ago,
        """explain_finance_currency_age_hour_ago""" to R.string.explain_finance_currency_age_hour_ago,
        """explain_finance_currency_age_days_ago""" to R.string.explain_finance_currency_age_days_ago,
        """explain_finance_currency_age_day_ago""" to R.string.explain_finance_currency_age_day_ago,
        """explain_finance_currency_age_months_ago""" to R.string.explain_finance_currency_age_months_ago,
        """explain_finance_currency_age_month_ago""" to R.string.explain_finance_currency_age_month_ago,
        """explain_geometry_shape_square_validation_0""" to R.string.explain_geometry_shape_square_validation_0,
        """explain_geometry_shape_rectangle_validation_0""" to R.string.explain_geometry_shape_rectangle_validation_0,
        """explain_geometry_shape_triangle_base_height_validation_0""" to R.string.explain_geometry_shape_triangle_base_height_validation_0,
        """explain_geometry_shape_triangle_three_sides_validation_0""" to R.string.explain_geometry_shape_triangle_three_sides_validation_0,
        """explain_geometry_shape_triangle_two_sides_validation_angle""" to R.string.explain_geometry_shape_triangle_two_sides_validation_angle,
        """explain_geometry_shape_triangle_two_sides_validation_precision""" to R.string.explain_geometry_shape_triangle_two_sides_validation_precision,
        """explain_geometry_shape_equilateral_triangle_validation_0""" to R.string.explain_geometry_shape_equilateral_triangle_validation_0,
        """explain_geometry_shape_parallelogram_validation_angle""" to R.string.explain_geometry_shape_parallelogram_validation_angle,
        """explain_geometry_shape_parallelogram_validation_side""" to R.string.explain_geometry_shape_parallelogram_validation_side,
        """explain_geometry_shape_parallelogram_validation_diagonals""" to R.string.explain_geometry_shape_parallelogram_validation_diagonals,
        """explain_geometry_shape_rhombus_diagonals_validation_0""" to R.string.explain_geometry_shape_rhombus_diagonals_validation_0,
        """explain_geometry_shape_rhombus_diagonals_validation_1""" to R.string.explain_geometry_shape_rhombus_diagonals_validation_1,
        """explain_geometry_shape_rhombus_side_angle_validation_0""" to R.string.explain_geometry_shape_rhombus_side_angle_validation_0,
        """explain_geometry_shape_rhombus_side_angle_validation_1""" to R.string.explain_geometry_shape_rhombus_side_angle_validation_1,
        """explain_geometry_shape_trapezoid_validation_both_legs""" to R.string.explain_geometry_shape_trapezoid_validation_both_legs,
        """explain_geometry_shape_trapezoid_validation_one_leg""" to R.string.explain_geometry_shape_trapezoid_validation_one_leg,
        """explain_geometry_shape_trapezoid_validation_area""" to R.string.explain_geometry_shape_trapezoid_validation_area,
        """explain_geometry_common_validation_pi""" to R.string.explain_geometry_common_validation_pi,
        """explain_geometry_shape_semicircle_validation_0""" to R.string.explain_geometry_shape_semicircle_validation_0,
        """explain_geometry_shape_ellipse_validation_axes""" to R.string.explain_geometry_shape_ellipse_validation_axes,
        """explain_geometry_shape_polygon_validation_0""" to R.string.explain_geometry_shape_polygon_validation_0,
        """explain_geometry_body_cube_validation_0""" to R.string.explain_geometry_body_cube_validation_0,
        """explain_geometry_body_rectangular_prism_validation_0""" to R.string.explain_geometry_body_rectangular_prism_validation_0,
        """explain_geometry_body_hemisphere_validation_0""" to R.string.explain_geometry_body_hemisphere_validation_0,
        """explain_geometry_body_cylinder_validation_0""" to R.string.explain_geometry_body_cylinder_validation_0,
        """explain_geometry_body_cone_validation_0""" to R.string.explain_geometry_body_cone_validation_0,
        """explain_geometry_body_square_pyramid_validation_0""" to R.string.explain_geometry_body_square_pyramid_validation_0,
        """explain_geometry_body_triangular_prism_validation_0""" to R.string.explain_geometry_body_triangular_prism_validation_0,
        """explain_geometry_body_tetrahedron_validation_0""" to R.string.explain_geometry_body_tetrahedron_validation_0,
        """explain_geometry_body_triangular_pyramid_validation_height""" to R.string.explain_geometry_body_triangular_pyramid_validation_height,
        """explain_geometry_body_triangular_pyramid_validation_faces""" to R.string.explain_geometry_body_triangular_pyramid_validation_faces,
        // The five prose (non-notation) geometry step templates.
        """explain_geometry_shape_triangle_two_sides_step_perimeter""" to R.string.explain_geometry_shape_triangle_two_sides_step_perimeter,
        """explain_geometry_shape_rhombus_diagonals_step_angle_p""" to R.string.explain_geometry_shape_rhombus_diagonals_step_angle_p,
        """explain_geometry_shape_rhombus_diagonals_step_angle_q""" to R.string.explain_geometry_shape_rhombus_diagonals_step_angle_q,
        """explain_geometry_shape_rhombus_side_angle_step_long_diagonal""" to R.string.explain_geometry_shape_rhombus_side_angle_step_long_diagonal,
        """explain_geometry_shape_rhombus_side_angle_step_short_diagonal""" to R.string.explain_geometry_shape_rhombus_side_angle_step_short_diagonal,
        """explain_health_bmi_note_who""" to R.string.explain_health_bmi_note_who,
        """explain_health_bmi_note_screening""" to R.string.explain_health_bmi_note_screening,
        """explain_health_bmi_note_minor""" to R.string.explain_health_bmi_note_minor,
        """explain_health_bmi_note_band""" to R.string.explain_health_bmi_note_band,
        """explain_health_bmi_note_boundaries""" to R.string.explain_health_bmi_note_boundaries,
        """explain_health_body_fat_method""" to R.string.explain_health_body_fat_method,
        """explain_health_body_fat_limitation_0""" to R.string.explain_health_body_fat_limitation_0,
        """explain_health_body_fat_limitation_1""" to R.string.explain_health_body_fat_limitation_1,
        """explain_health_body_fat_limitation_2""" to R.string.explain_health_body_fat_limitation_2,
        """explain_health_body_fat_limitation_3""" to R.string.explain_health_body_fat_limitation_3,
        """explain_health_body_fat_note_inches""" to R.string.explain_health_body_fat_note_inches,
        """explain_health_body_fat_note_clamped""" to R.string.explain_health_body_fat_note_clamped,
        """explain_health_body_fat_note_mass""" to R.string.explain_health_body_fat_note_mass,
        """explain_health_calorie_note_source""" to R.string.explain_health_calorie_note_source,
        """explain_health_calorie_note_variability""" to R.string.explain_health_calorie_note_variability,
        """explain_health_calorie_note_gross_net""" to R.string.explain_health_calorie_note_gross_net,
        """explain_health_calorie_note_negative""" to R.string.explain_health_calorie_note_negative,
        """explain_datetime_age_note_calendar""" to R.string.explain_datetime_age_note_calendar,
        """explain_datetime_age_note_totals""" to R.string.explain_datetime_age_note_totals,
        """explain_datetime_age_note_leap_day""" to R.string.explain_datetime_age_note_leap_day,
        """explain_datetime_age_note_next_year""" to R.string.explain_datetime_age_note_next_year,
        """explain_datetime_datemath_clamp_note""" to R.string.explain_datetime_datemath_clamp_note,
        """explain_datetime_datemath_note_calendar""" to R.string.explain_datetime_datemath_note_calendar,
        """explain_datetime_datemath_note_fixed""" to R.string.explain_datetime_datemath_note_fixed,
        """explain_datetime_datemath_note_no_fixed""" to R.string.explain_datetime_datemath_note_no_fixed,
        """explain_datetime_datemath_note_dst""" to R.string.explain_datetime_datemath_note_dst,
        """explain_datetime_datemath_note_coincide""" to R.string.explain_datetime_datemath_note_coincide,
        """explain_datetime_datemath_note_zero""" to R.string.explain_datetime_datemath_note_zero,
        """explain_datetime_interval_note_calendar""" to R.string.explain_datetime_interval_note_calendar,
        """explain_datetime_interval_note_weeks""" to R.string.explain_datetime_interval_note_weeks,
        """explain_datetime_interval_note_business""" to R.string.explain_datetime_interval_note_business,
        """explain_datetime_interval_note_same""" to R.string.explain_datetime_interval_note_same,
        """explain_datetime_interval_note_times""" to R.string.explain_datetime_interval_note_times,
        """explain_datetime_interval_note_months""" to R.string.explain_datetime_interval_note_months,
        """explain_other_mileage_note_definitions""" to R.string.explain_other_mileage_note_definitions,
        """explain_other_mileage_note_distinct""" to R.string.explain_other_mileage_note_distinct,
        """explain_other_mileage_note_gallons""" to R.string.explain_other_mileage_note_gallons,
        """explain_other_mileage_note_price_unit""" to R.string.explain_other_mileage_note_price_unit,
        """explain_convert_acceleration_note_0""" to R.string.explain_convert_acceleration_note_0,
        """explain_convert_acceleration_note_1""" to R.string.explain_convert_acceleration_note_1,
        """explain_convert_angle_note_0""" to R.string.explain_convert_angle_note_0,
        """explain_convert_angle_note_1""" to R.string.explain_convert_angle_note_1,
        """explain_convert_angle_note_2""" to R.string.explain_convert_angle_note_2,
        """explain_convert_area_note_0""" to R.string.explain_convert_area_note_0,
        """explain_convert_area_note_1""" to R.string.explain_convert_area_note_1,
        """explain_convert_datastorage_note_0""" to R.string.explain_convert_datastorage_note_0,
        """explain_convert_datastorage_note_1""" to R.string.explain_convert_datastorage_note_1,
        """explain_convert_datastorage_note_2""" to R.string.explain_convert_datastorage_note_2,
        """explain_convert_energy_note_0""" to R.string.explain_convert_energy_note_0,
        """explain_convert_energy_note_1""" to R.string.explain_convert_energy_note_1,
        """explain_convert_energy_note_2""" to R.string.explain_convert_energy_note_2,
        """explain_convert_flow_note_0""" to R.string.explain_convert_flow_note_0,
        """explain_convert_flow_note_1""" to R.string.explain_convert_flow_note_1,
        """explain_convert_flow_note_2""" to R.string.explain_convert_flow_note_2,
        """explain_convert_force_note_0""" to R.string.explain_convert_force_note_0,
        """explain_convert_force_note_1""" to R.string.explain_convert_force_note_1,
        """explain_convert_force_note_2""" to R.string.explain_convert_force_note_2,
        """explain_convert_length_note_0""" to R.string.explain_convert_length_note_0,
        """explain_convert_length_note_1""" to R.string.explain_convert_length_note_1,
        """explain_convert_power_note_0""" to R.string.explain_convert_power_note_0,
        """explain_convert_power_note_1""" to R.string.explain_convert_power_note_1,
        """explain_convert_power_note_2""" to R.string.explain_convert_power_note_2,
        """explain_convert_pressure_note_0""" to R.string.explain_convert_pressure_note_0,
        """explain_convert_pressure_note_1""" to R.string.explain_convert_pressure_note_1,
        """explain_convert_pressure_note_2""" to R.string.explain_convert_pressure_note_2,
        """explain_convert_speed_note_0""" to R.string.explain_convert_speed_note_0,
        """explain_convert_speed_note_1""" to R.string.explain_convert_speed_note_1,
        """explain_convert_speed_note_2""" to R.string.explain_convert_speed_note_2,
        """explain_convert_temperature_note_0""" to R.string.explain_convert_temperature_note_0,
        """explain_convert_temperature_note_1""" to R.string.explain_convert_temperature_note_1,
        """explain_convert_temperature_note_2""" to R.string.explain_convert_temperature_note_2,
        """explain_convert_time_note_0""" to R.string.explain_convert_time_note_0,
        """explain_convert_time_note_1""" to R.string.explain_convert_time_note_1,
        """explain_convert_time_note_2""" to R.string.explain_convert_time_note_2,
        """explain_convert_torque_note_0""" to R.string.explain_convert_torque_note_0,
        """explain_convert_torque_note_1""" to R.string.explain_convert_torque_note_1,
        """explain_convert_torque_note_2""" to R.string.explain_convert_torque_note_2,
        """explain_convert_volume_note_0""" to R.string.explain_convert_volume_note_0,
        """explain_convert_volume_note_1""" to R.string.explain_convert_volume_note_1,
        """explain_convert_volume_note_2""" to R.string.explain_convert_volume_note_2,
        """explain_convert_weight_note_0""" to R.string.explain_convert_weight_note_0,
        """explain_convert_weight_note_1""" to R.string.explain_convert_weight_note_1,
        """explain_convert_weight_note_2""" to R.string.explain_convert_weight_note_2,
        """explain_convert_roman_rule_i""" to R.string.explain_convert_roman_rule_i,
        """explain_convert_roman_rule_x""" to R.string.explain_convert_roman_rule_x,
        """explain_convert_roman_rule_c""" to R.string.explain_convert_roman_rule_c,
        """explain_convert_roman_rule_never""" to R.string.explain_convert_roman_rule_never,
        """explain_convert_fuel_note_mpg_us""" to R.string.explain_convert_fuel_note_mpg_us,
        """explain_convert_fuel_note_mpg_uk""" to R.string.explain_convert_fuel_note_mpg_uk,
        """explain_convert_fuel_note_mi_l""" to R.string.explain_convert_fuel_note_mi_l,
        """explain_convert_ring_note_exact""" to R.string.explain_convert_ring_note_exact,
        """explain_convert_ring_note_nearest""" to R.string.explain_convert_ring_note_nearest,
        """explain_convert_shoe_note_exact""" to R.string.explain_convert_shoe_note_exact,
        """explain_convert_shoe_note_nearest""" to R.string.explain_convert_shoe_note_nearest,
        // Device-scoped additions resolved at the Compose seam.
        """explain_finance_tax_step_tax""" to R.string.explain_finance_tax_step_tax,
        """explain_finance_tax_step_gross""" to R.string.explain_finance_tax_step_gross,
        """explain_finance_tax_step_net""" to R.string.explain_finance_tax_step_net,
        """explain_finance_tax_step_tax_extract""" to R.string.explain_finance_tax_step_tax_extract,
        """explain_finance_tax_formula_single""" to R.string.explain_finance_tax_formula_single,
        """explain_health_bmi_validation_height_range""" to R.string.explain_health_bmi_validation_height_range,
        """explain_health_bmi_validation_height_positive""" to R.string.explain_health_bmi_validation_height_positive,
        """explain_health_body_fat_formula""" to R.string.explain_health_body_fat_formula,
        """explain_health_calorie_var_energy""" to R.string.explain_health_calorie_var_energy,
    )

    fun idFor(key: String): Int? = IDS[key]
}

/** Resolve one engine string or keep the canonical English fallback. */
@Composable
fun localizedEngineText(text: LocalizedText?, fallback: String?): String? {
    if (text == null) return fallback
    val id = EngineExplanationRes.idFor(text.key) ?: return fallback
    val template = stringResource(id = id)
    return ExplanationFormat.format(template, text.args) ?: fallback
}

/** Non-null variant for a single screen field. */
@Composable
fun localizedEngineString(text: LocalizedText?, fallback: String): String =
    localizedEngineText(text, fallback) ?: fallback

/** Per-item fallback for indexed engine lists (notes, validation, limitations). */
@Composable
fun localizedEngineNotes(english: List<String>, resolve: (String) -> LocalizedText?): List<String> {
    val resolved = english.map { localizedEngineText(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}
