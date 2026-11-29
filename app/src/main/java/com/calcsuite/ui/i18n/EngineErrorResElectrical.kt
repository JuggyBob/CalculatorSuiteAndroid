package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `electrical` category.
 *
 * This is the only registry file an electrical agent edits. Add one entry per
 * localized call site:
 *
 *     "error_electrical_<tool>_<code>" to R.string.error_electrical_<tool>_<code>
 *
 * and append the matching English `<string>` to
 * `res/values/strings_errors_electrical.xml`. [EngineErrorRes] merges every
 * category automatically; nothing in the shared facade needs to change.
 */
object EngineErrorResElectrical : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        "error_electrical_extras_value_negative" to R.string.error_electrical_extras_value_negative,
        "error_electrical_extras_bands_min_three" to R.string.error_electrical_extras_bands_min_three,
        "error_electrical_extras_bands_first_two_digits" to R.string.error_electrical_extras_bands_first_two_digits,
        "error_electrical_extras_bands_third_multiplier" to R.string.error_electrical_extras_bands_third_multiplier,
        "error_electrical_extras_resistance_positive" to R.string.error_electrical_extras_resistance_positive,
        "error_electrical_extras_bands_multiplier_unavailable" to R.string.error_electrical_extras_bands_multiplier_unavailable,
        "error_electrical_extras_capacitance_positive" to R.string.error_electrical_extras_capacitance_positive,
        "error_electrical_extras_voltage_negative" to R.string.error_electrical_extras_voltage_negative,
        "error_electrical_extras_both_values_positive" to R.string.error_electrical_extras_both_values_positive,
        "error_electrical_extras_timeconstant_kind" to R.string.error_electrical_extras_timeconstant_kind,
        "error_electrical_extras_ac_frequency_positive" to R.string.error_electrical_extras_ac_frequency_positive,
        "error_electrical_extras_ac_inductance_negative" to R.string.error_electrical_extras_ac_inductance_negative,
        "error_electrical_calculators_add_resistor" to R.string.error_electrical_calculators_add_resistor,
        "error_electrical_component_resistance_positive" to R.string.error_electrical_component_resistance_positive,
        "error_electrical_calculators_series_resistance_positive" to R.string.error_electrical_calculators_series_resistance_positive,
        "error_electrical_calculators_add_parallel_resistor" to R.string.error_electrical_calculators_add_parallel_resistor,
        "error_electrical_calculators_both_resistances_positive" to R.string.error_electrical_calculators_both_resistances_positive,
        "error_electrical_calculators_finite_numbers" to R.string.error_electrical_calculators_finite_numbers,
        "error_electrical_calculators_network_resistance_positive" to R.string.error_electrical_calculators_network_resistance_positive,
        "error_electrical_circuit_parts_limit" to R.string.error_electrical_circuit_parts_limit,
        "error_electrical_circuit_wires_limit" to R.string.error_electrical_circuit_wires_limit,
        "error_electrical_circuit_needs_ground" to R.string.error_electrical_circuit_needs_ground,
        "error_electrical_circuit_resistance_number" to R.string.error_electrical_circuit_resistance_number,
        "error_electrical_circuit_voltage_number" to R.string.error_electrical_circuit_voltage_number,
        "error_electrical_circuit_current_number" to R.string.error_electrical_circuit_current_number,
        "error_electrical_circuit_short_circuited" to R.string.error_electrical_circuit_short_circuited,
        "error_electrical_circuit_nothing_to_solve" to R.string.error_electrical_circuit_nothing_to_solve,
        "error_electrical_circuit_unsolvable" to R.string.error_electrical_circuit_unsolvable,
        "error_electrical_circuit_capacitance_number" to R.string.error_electrical_circuit_capacitance_number,
        "error_electrical_circuit_inductance_number" to R.string.error_electrical_circuit_inductance_number,
        "error_electrical_circuit_ideal_short_inconsistent" to R.string.error_electrical_circuit_ideal_short_inconsistent,
        "error_electrical_circuit_numeric_overflow" to R.string.error_electrical_circuit_numeric_overflow,
        "error_electrical_circuit_integrity_invalid" to R.string.error_electrical_circuit_integrity_invalid,
        "error_electrical_component_capacitance_positive" to R.string.error_electrical_component_capacitance_positive,
        "error_electrical_component_inductance_positive" to R.string.error_electrical_component_inductance_positive,
        "error_electrical_component_power_rating_finite" to R.string.error_electrical_component_power_rating_finite,
        "error_electrical_component_power_rating_nonnegative" to R.string.error_electrical_component_power_rating_nonnegative,
        "error_electrical_circuit_component_id_required" to R.string.error_electrical_circuit_component_id_required,
        "error_electrical_circuit_wire_id_required" to R.string.error_electrical_circuit_wire_id_required,
        "error_electrical_circuit_duplicate_id" to R.string.error_electrical_circuit_duplicate_id,
        "error_electrical_circuit_non_finite_position" to R.string.error_electrical_circuit_non_finite_position,
        "error_electrical_circuit_non_finite_rotation" to R.string.error_electrical_circuit_non_finite_rotation,
        "error_electrical_circuit_rotation_out_of_range" to R.string.error_electrical_circuit_rotation_out_of_range,
        "error_electrical_circuit_same_endpoint" to R.string.error_electrical_circuit_same_endpoint,
        "error_electrical_circuit_route_point_limit" to R.string.error_electrical_circuit_route_point_limit,
        "error_electrical_circuit_total_route_point_limit" to R.string.error_electrical_circuit_total_route_point_limit,
        "error_electrical_circuit_route_too_short" to R.string.error_electrical_circuit_route_too_short,
        "error_electrical_circuit_route_non_finite" to R.string.error_electrical_circuit_route_non_finite,
        "error_electrical_circuit_route_duplicate_point" to R.string.error_electrical_circuit_route_duplicate_point,
        "error_electrical_circuit_manual_route_not_orthogonal" to R.string.error_electrical_circuit_manual_route_not_orthogonal,
        "error_electrical_validator_circuit_empty" to R.string.error_electrical_validator_circuit_empty,
        "error_electrical_validator_wire_broken" to R.string.error_electrical_validator_wire_broken,
        "error_electrical_validator_dangling" to R.string.error_electrical_validator_dangling,
        "error_electrical_validator_no_ground" to R.string.error_electrical_validator_no_ground,
        "error_electrical_validator_no_resistance" to R.string.error_electrical_validator_no_resistance,
        "error_electrical_validator_no_voltage" to R.string.error_electrical_validator_no_voltage,
        "error_electrical_validator_no_current" to R.string.error_electrical_validator_no_current,
        "error_electrical_validator_no_capacitance" to R.string.error_electrical_validator_no_capacitance,
        "error_electrical_validator_no_inductance" to R.string.error_electrical_validator_no_inductance,
        "error_electrical_validator_ammeter_series" to R.string.error_electrical_validator_ammeter_series,
        "error_electrical_validator_voltmeter_parallel" to R.string.error_electrical_validator_voltmeter_parallel,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
