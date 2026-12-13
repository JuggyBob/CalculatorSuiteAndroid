package com.calcsuite.ui.i18n

/**
 * Stable engine-error keys owned by the `convert` category.
 *
 * These are add-only, pure-Kotlin ids (`error_convert_<tool>_<code>`) so engine
 * files can attach a carrier without depending on generated `R` fields. The
 * matching English value lives in `res/values/strings_errors_convert.xml` and
 * the resource id in [EngineErrorResConvert]. The composite [EngineErrorRes]
 * picks the entries up automatically; the shared facade is never edited.
 */
object EngineErrorKeysConvert {
    // Shared unit lookups (cooking, fuel, transfer and every linear family).
    const val CONVERT_UNIT_UNKNOWN_SOURCE = "error_convert_unit_unknown_source"
    const val CONVERT_UNIT_UNKNOWN_TARGET = "error_convert_unit_unknown_target"

    // Cooking.
    const val CONVERT_COOKING_CROSS_DIMENSION = "error_convert_cooking_cross_dimension"
    const val CONVERT_COOKING_DENSITY_NOT_POSITIVE = "error_convert_cooking_density_not_positive"
    const val CONVERT_COOKING_AMOUNT_NEGATIVE = "error_convert_cooking_amount_negative"

    // Fuel consumption.
    const val CONVERT_FUEL_ZERO_L_PER_100KM = "error_convert_fuel_zero_l_per_100km"
    const val CONVERT_FUEL_ZERO_INFINITE_DISTANCE = "error_convert_fuel_zero_infinite_distance"
    const val CONVERT_FUEL_CONSUMPTION_NOT_POSITIVE = "error_convert_fuel_consumption_not_positive"
    const val CONVERT_FUEL_UNKNOWN_CONSUMPTION_UNIT = "error_convert_fuel_unknown_consumption_unit"
    const val CONVERT_FUEL_DISTANCE_NOT_POSITIVE = "error_convert_fuel_distance_not_positive"
    const val CONVERT_FUEL_PRICE_NEGATIVE = "error_convert_fuel_price_negative"

    // Numeric base / two's complement.
    const val CONVERT_BASE_OUT_OF_RANGE = "error_convert_base_out_of_range"
    const val CONVERT_BASE_INPUT_TOO_LONG = "error_convert_base_input_too_long"
    const val CONVERT_BASE_EMPTY = "error_convert_base_empty"
    const val CONVERT_BASE_INVALID_DIGIT = "error_convert_base_invalid_digit"
    const val CONVERT_BASE_FIXED_WIDTH = "error_convert_base_fixed_width"
    const val CONVERT_BASE_SIGNED_OVERFLOW = "error_convert_base_signed_overflow"
    const val CONVERT_BASE_UNSIGNED_NEGATIVE = "error_convert_base_unsigned_negative"
    const val CONVERT_BASE_UNSIGNED_OVERFLOW = "error_convert_base_unsigned_overflow"
    const val CONVERT_BASE_TWOS_NEGATIVE = "error_convert_base_twos_negative"
    const val CONVERT_BASE_TWOS_OVERFLOW = "error_convert_base_twos_overflow"

    // Roman numerals.
    const val CONVERT_ROMAN_NEGATIVE = "error_convert_roman_negative"
    const val CONVERT_ROMAN_ZERO = "error_convert_roman_zero"
    const val CONVERT_ROMAN_TOO_LARGE = "error_convert_roman_too_large"
    const val CONVERT_ROMAN_OUTSIDE_RANGE = "error_convert_roman_outside_range"
    const val CONVERT_ROMAN_EMPTY = "error_convert_roman_empty"
    const val CONVERT_ROMAN_INPUT_TOO_LONG = "error_convert_roman_input_too_long"
    const val CONVERT_ROMAN_INVALID_SYMBOL = "error_convert_roman_invalid_symbol"
    const val CONVERT_ROMAN_NONSTANDARD_ABOVE_MAX = "error_convert_roman_nonstandard_above_max"
    const val CONVERT_ROMAN_NONSTANDARD_CANONICAL = "error_convert_roman_nonstandard_canonical"
    const val CONVERT_ROMAN_INVALID = "error_convert_roman_invalid"

    // Ring sizes.
    const val CONVERT_RING_MEASUREMENT_REQUIRED = "error_convert_ring_measurement_required"
    const val CONVERT_RING_MEASUREMENT_NOT_POSITIVE = "error_convert_ring_measurement_not_positive"
    const val CONVERT_RING_TABLE_EMPTY = "error_convert_ring_table_empty"
    const val CONVERT_RING_SIZE_REQUIRED = "error_convert_ring_size_required"
    const val CONVERT_RING_SIZE_NOT_POSITIVE = "error_convert_ring_size_not_positive"
    const val CONVERT_RING_UK_NOT_LISTED = "error_convert_ring_uk_not_listed"
    const val CONVERT_RING_UNKNOWN_SYSTEM = "error_convert_ring_unknown_system"

    // Shoe sizes.
    const val CONVERT_SHOE_UNKNOWN_SYSTEM = "error_convert_shoe_unknown_system"
    const val CONVERT_SHOE_SIZE_REQUIRED = "error_convert_shoe_size_required"
    const val CONVERT_SHOE_SIZE_NEGATIVE = "error_convert_shoe_size_negative"
    const val CONVERT_SHOE_NO_SIZES = "error_convert_shoe_no_sizes"
    const val CONVERT_SHOE_SIZE_NOT_LISTED = "error_convert_shoe_size_not_listed"
    const val CONVERT_SHOE_FOOT_LENGTH_NOT_POSITIVE = "error_convert_shoe_foot_length_not_positive"
    const val CONVERT_SHOE_FOOT_LENGTH_OUTSIDE_RANGE = "error_convert_shoe_foot_length_outside_range"

    // Data transfer / file size.
    const val CONVERT_TRANSFER_RATE_NEGATIVE = "error_convert_transfer_rate_negative"
    const val CONVERT_TRANSFER_FILE_SIZE_NEGATIVE = "error_convert_transfer_file_size_negative"
    const val CONVERT_TRANSFER_UNKNOWN_FILE_SIZE_UNIT = "error_convert_transfer_unknown_file_size_unit"
    const val CONVERT_TRANSFER_RATE_NOT_POSITIVE = "error_convert_transfer_rate_not_positive"
    const val CONVERT_TRANSFER_UNKNOWN_RATE_UNIT = "error_convert_transfer_unknown_rate_unit"
    const val CONVERT_TRANSFER_DURATION_NOT_POSITIVE = "error_convert_transfer_duration_not_positive"
    const val CONVERT_TRANSFER_DURATION_NEGATIVE = "error_convert_transfer_duration_negative"

    // Linear/affine family plumbing.
    const val CONVERT_UNIT_ZERO_FACTOR = "error_convert_unit_zero_factor"
    const val CONVERT_TEMPERATURE_BELOW_ABSOLUTE_ZERO = "error_convert_temperature_below_absolute_zero"

    // Volumetric flow.
    const val CONVERT_FLOW_UNKNOWN_FLOW_UNIT = "error_convert_flow_unknown_flow_unit"
    const val CONVERT_FLOW_TIME_NEGATIVE = "error_convert_flow_time_negative"
    const val CONVERT_FLOW_RATE_NEGATIVE = "error_convert_flow_rate_negative"
    const val CONVERT_FLOW_UNKNOWN_VOLUME_UNIT = "error_convert_flow_unknown_volume_unit"
    const val CONVERT_FLOW_VOLUME_NEGATIVE = "error_convert_flow_volume_negative"
    const val CONVERT_FLOW_RATE_NOT_POSITIVE = "error_convert_flow_rate_not_positive"

    // Programmer-mode expressions (advanced.programmer).
    const val CONVERT_PROGRAMMER_EMPTY = "error_convert_programmer_empty"
    const val CONVERT_PROGRAMMER_DIVISION_BY_ZERO = "error_convert_programmer_division_by_zero"
    const val CONVERT_PROGRAMMER_INVALID_EXPRESSION = "error_convert_programmer_invalid_expression"
}
