package com.calcsuite.engine.electrical

/**
 * Stable localization keys for electrical engine error messages.
 *
 * Pure Kotlin ids (no Android types), so the engines can attach a carrier
 * without depending on the UI layer. Each id is the Android resource name in
 * `res/values/strings_errors_electrical.xml`, following
 * `error_electrical_<tool>_<code>`. The English `CalcError.message` remains the
 * canonical value and the fallback for every JVM assertion; these keys only
 * add a stable handle for the screen resolver.
 */
object EngineErrorKeysElectrical {

    // ------------------------------------------------------- ElectricalExtras

    const val EXTRAS_VALUE_NEGATIVE = "error_electrical_extras_value_negative"
    const val EXTRAS_BANDS_MIN_THREE = "error_electrical_extras_bands_min_three"
    const val EXTRAS_BANDS_FIRST_TWO_DIGITS = "error_electrical_extras_bands_first_two_digits"
    const val EXTRAS_BANDS_THIRD_MULTIPLIER = "error_electrical_extras_bands_third_multiplier"
    const val EXTRAS_RESISTANCE_POSITIVE = "error_electrical_extras_resistance_positive"
    const val EXTRAS_BANDS_MULTIPLIER_UNAVAILABLE = "error_electrical_extras_bands_multiplier_unavailable"
    const val EXTRAS_CAPACITANCE_POSITIVE = "error_electrical_extras_capacitance_positive"
    const val EXTRAS_VOLTAGE_NEGATIVE = "error_electrical_extras_voltage_negative"
    const val EXTRAS_BOTH_VALUES_POSITIVE = "error_electrical_extras_both_values_positive"
    const val EXTRAS_TIMECONSTANT_KIND = "error_electrical_extras_timeconstant_kind"
    const val EXTRAS_AC_FREQUENCY_POSITIVE = "error_electrical_extras_ac_frequency_positive"
    const val EXTRAS_AC_INDUCTANCE_NEGATIVE = "error_electrical_extras_ac_inductance_negative"

    // -------------------------------------------------- ElectricalCalculators

    const val CALCULATORS_ADD_RESISTOR = "error_electrical_calculators_add_resistor"
    /** "The resistance of %1$s must be greater than zero." — calculators and validator. */
    const val COMPONENT_RESISTANCE_POSITIVE = "error_electrical_component_resistance_positive"
    const val CALCULATORS_SERIES_RESISTANCE_POSITIVE = "error_electrical_calculators_series_resistance_positive"
    const val CALCULATORS_ADD_PARALLEL_RESISTOR = "error_electrical_calculators_add_parallel_resistor"
    const val CALCULATORS_BOTH_RESISTANCES_POSITIVE = "error_electrical_calculators_both_resistances_positive"
    const val CALCULATORS_FINITE_NUMBERS = "error_electrical_calculators_finite_numbers"
    const val CALCULATORS_NETWORK_RESISTANCE_POSITIVE = "error_electrical_calculators_network_resistance_positive"

    // ------------------------------------------------- DcSolver / circuit-wide

    /** Shared by DcSolver and CircuitValidator; %1$s is the part limit. */
    const val CIRCUIT_PARTS_LIMIT = "error_electrical_circuit_parts_limit"
    const val CIRCUIT_WIRES_LIMIT = "error_electrical_circuit_wires_limit"
    const val CIRCUIT_NEEDS_GROUND = "error_electrical_circuit_needs_ground"
    const val CIRCUIT_RESISTANCE_NUMBER = "error_electrical_circuit_resistance_number"
    const val CIRCUIT_VOLTAGE_NUMBER = "error_electrical_circuit_voltage_number"
    const val CIRCUIT_CURRENT_NUMBER = "error_electrical_circuit_current_number"
    const val CIRCUIT_SHORT_CIRCUITED = "error_electrical_circuit_short_circuited"
    const val CIRCUIT_NOTHING_TO_SOLVE = "error_electrical_circuit_nothing_to_solve"
    const val CIRCUIT_UNSOLVABLE = "error_electrical_circuit_unsolvable"
    const val CIRCUIT_CAPACITANCE_NUMBER = "error_electrical_circuit_capacitance_number"
    const val CIRCUIT_INDUCTANCE_NUMBER = "error_electrical_circuit_inductance_number"
    const val CIRCUIT_IDEAL_SHORT_INCONSISTENT = "error_electrical_circuit_ideal_short_inconsistent"
    const val CIRCUIT_NUMERIC_OVERFLOW = "error_electrical_circuit_numeric_overflow"
    const val CIRCUIT_INTEGRITY_INVALID = "error_electrical_circuit_integrity_invalid"

    // ------------------------------------------- Component values and meters

    const val COMPONENT_CAPACITANCE_POSITIVE = "error_electrical_component_capacitance_positive"
    const val COMPONENT_INDUCTANCE_POSITIVE = "error_electrical_component_inductance_positive"
    const val COMPONENT_POWER_RATING_FINITE = "error_electrical_component_power_rating_finite"
    const val COMPONENT_POWER_RATING_NONNEGATIVE = "error_electrical_component_power_rating_nonnegative"

    // ------------------------------------------------ Integrity and wire routes

    const val CIRCUIT_COMPONENT_ID_REQUIRED = "error_electrical_circuit_component_id_required"
    const val CIRCUIT_WIRE_ID_REQUIRED = "error_electrical_circuit_wire_id_required"
    const val CIRCUIT_DUPLICATE_ID = "error_electrical_circuit_duplicate_id"
    const val CIRCUIT_NON_FINITE_POSITION = "error_electrical_circuit_non_finite_position"
    const val CIRCUIT_NON_FINITE_ROTATION = "error_electrical_circuit_non_finite_rotation"
    const val CIRCUIT_ROTATION_OUT_OF_RANGE = "error_electrical_circuit_rotation_out_of_range"
    const val CIRCUIT_SAME_ENDPOINT = "error_electrical_circuit_same_endpoint"
    const val CIRCUIT_ROUTE_POINT_LIMIT = "error_electrical_circuit_route_point_limit"
    const val CIRCUIT_TOTAL_ROUTE_POINT_LIMIT = "error_electrical_circuit_total_route_point_limit"
    const val CIRCUIT_ROUTE_TOO_SHORT = "error_electrical_circuit_route_too_short"
    const val CIRCUIT_ROUTE_NON_FINITE = "error_electrical_circuit_route_non_finite"
    const val CIRCUIT_ROUTE_DUPLICATE_POINT = "error_electrical_circuit_route_duplicate_point"
    const val CIRCUIT_MANUAL_ROUTE_NOT_ORTHOGONAL = "error_electrical_circuit_manual_route_not_orthogonal"

    // ------------------------------------------------------ CircuitValidator

    const val VALIDATOR_CIRCUIT_EMPTY = "error_electrical_validator_circuit_empty"
    const val VALIDATOR_WIRE_BROKEN = "error_electrical_validator_wire_broken"
    const val VALIDATOR_DANGLING = "error_electrical_validator_dangling"
    const val VALIDATOR_NO_GROUND = "error_electrical_validator_no_ground"
    const val VALIDATOR_NO_RESISTANCE = "error_electrical_validator_no_resistance"
    const val VALIDATOR_NO_VOLTAGE = "error_electrical_validator_no_voltage"
    const val VALIDATOR_NO_CURRENT = "error_electrical_validator_no_current"
    const val VALIDATOR_NO_CAPACITANCE = "error_electrical_validator_no_capacitance"
    const val VALIDATOR_NO_INDUCTANCE = "error_electrical_validator_no_inductance"
    const val VALIDATOR_AMMETER_SERIES = "error_electrical_validator_ammeter_series"
    const val VALIDATOR_VOLTMETER_PARALLEL = "error_electrical_validator_voltmeter_parallel"
}
