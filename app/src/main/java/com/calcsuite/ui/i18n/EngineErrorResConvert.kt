package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `convert` category.
 *
 * This is the only registry file a convert agent edits. Add one entry per
 * localized call site:
 *
 *     "error_convert_<tool>_<code>" to R.string.error_convert_<tool>_<code>
 *
 * then add the matching English `<string>` to `res/values/strings_errors_convert.xml`.
 * [EngineErrorRes] merges every category automatically; nothing in the shared
 * facade needs to change.
 */
object EngineErrorResConvert : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        // Shared unit lookups.
        EngineErrorKeysConvert.CONVERT_UNIT_UNKNOWN_SOURCE to R.string.error_convert_unit_unknown_source,
        EngineErrorKeysConvert.CONVERT_UNIT_UNKNOWN_TARGET to R.string.error_convert_unit_unknown_target,

        // Cooking.
        EngineErrorKeysConvert.CONVERT_COOKING_CROSS_DIMENSION to R.string.error_convert_cooking_cross_dimension,
        EngineErrorKeysConvert.CONVERT_COOKING_DENSITY_NOT_POSITIVE to R.string.error_convert_cooking_density_not_positive,
        EngineErrorKeysConvert.CONVERT_COOKING_AMOUNT_NEGATIVE to R.string.error_convert_cooking_amount_negative,

        // Fuel consumption.
        EngineErrorKeysConvert.CONVERT_FUEL_ZERO_L_PER_100KM to R.string.error_convert_fuel_zero_l_per_100km,
        EngineErrorKeysConvert.CONVERT_FUEL_ZERO_INFINITE_DISTANCE to R.string.error_convert_fuel_zero_infinite_distance,
        EngineErrorKeysConvert.CONVERT_FUEL_CONSUMPTION_NOT_POSITIVE to R.string.error_convert_fuel_consumption_not_positive,
        EngineErrorKeysConvert.CONVERT_FUEL_UNKNOWN_CONSUMPTION_UNIT to R.string.error_convert_fuel_unknown_consumption_unit,
        EngineErrorKeysConvert.CONVERT_FUEL_DISTANCE_NOT_POSITIVE to R.string.error_convert_fuel_distance_not_positive,
        EngineErrorKeysConvert.CONVERT_FUEL_PRICE_NEGATIVE to R.string.error_convert_fuel_price_negative,

        // Numeric base / two's complement.
        EngineErrorKeysConvert.CONVERT_BASE_OUT_OF_RANGE to R.string.error_convert_base_out_of_range,
        EngineErrorKeysConvert.CONVERT_BASE_INPUT_TOO_LONG to R.string.error_convert_base_input_too_long,
        EngineErrorKeysConvert.CONVERT_BASE_EMPTY to R.string.error_convert_base_empty,
        EngineErrorKeysConvert.CONVERT_BASE_INVALID_DIGIT to R.string.error_convert_base_invalid_digit,
        EngineErrorKeysConvert.CONVERT_PROGRAMMER_EMPTY to R.string.error_convert_programmer_empty,
        EngineErrorKeysConvert.CONVERT_PROGRAMMER_DIVISION_BY_ZERO to R.string.error_convert_programmer_division_by_zero,
        EngineErrorKeysConvert.CONVERT_PROGRAMMER_INVALID_EXPRESSION to R.string.error_convert_programmer_invalid_expression,
        EngineErrorKeysConvert.CONVERT_BASE_FIXED_WIDTH to R.string.error_convert_base_fixed_width,
        EngineErrorKeysConvert.CONVERT_BASE_SIGNED_OVERFLOW to R.string.error_convert_base_signed_overflow,
        EngineErrorKeysConvert.CONVERT_BASE_UNSIGNED_NEGATIVE to R.string.error_convert_base_unsigned_negative,
        EngineErrorKeysConvert.CONVERT_BASE_UNSIGNED_OVERFLOW to R.string.error_convert_base_unsigned_overflow,
        EngineErrorKeysConvert.CONVERT_BASE_TWOS_NEGATIVE to R.string.error_convert_base_twos_negative,
        EngineErrorKeysConvert.CONVERT_BASE_TWOS_OVERFLOW to R.string.error_convert_base_twos_overflow,

        // Roman numerals.
        EngineErrorKeysConvert.CONVERT_ROMAN_NEGATIVE to R.string.error_convert_roman_negative,
        EngineErrorKeysConvert.CONVERT_ROMAN_ZERO to R.string.error_convert_roman_zero,
        EngineErrorKeysConvert.CONVERT_ROMAN_TOO_LARGE to R.string.error_convert_roman_too_large,
        EngineErrorKeysConvert.CONVERT_ROMAN_OUTSIDE_RANGE to R.string.error_convert_roman_outside_range,
        EngineErrorKeysConvert.CONVERT_ROMAN_EMPTY to R.string.error_convert_roman_empty,
        EngineErrorKeysConvert.CONVERT_ROMAN_INPUT_TOO_LONG to R.string.error_convert_roman_input_too_long,
        EngineErrorKeysConvert.CONVERT_ROMAN_INVALID_SYMBOL to R.string.error_convert_roman_invalid_symbol,
        EngineErrorKeysConvert.CONVERT_ROMAN_NONSTANDARD_ABOVE_MAX to R.string.error_convert_roman_nonstandard_above_max,
        EngineErrorKeysConvert.CONVERT_ROMAN_NONSTANDARD_CANONICAL to R.string.error_convert_roman_nonstandard_canonical,
        EngineErrorKeysConvert.CONVERT_ROMAN_INVALID to R.string.error_convert_roman_invalid,

        // Ring sizes.
        EngineErrorKeysConvert.CONVERT_RING_MEASUREMENT_REQUIRED to R.string.error_convert_ring_measurement_required,
        EngineErrorKeysConvert.CONVERT_RING_MEASUREMENT_NOT_POSITIVE to R.string.error_convert_ring_measurement_not_positive,
        EngineErrorKeysConvert.CONVERT_RING_TABLE_EMPTY to R.string.error_convert_ring_table_empty,
        EngineErrorKeysConvert.CONVERT_RING_SIZE_REQUIRED to R.string.error_convert_ring_size_required,
        EngineErrorKeysConvert.CONVERT_RING_SIZE_NOT_POSITIVE to R.string.error_convert_ring_size_not_positive,
        EngineErrorKeysConvert.CONVERT_RING_UK_NOT_LISTED to R.string.error_convert_ring_uk_not_listed,
        EngineErrorKeysConvert.CONVERT_RING_UNKNOWN_SYSTEM to R.string.error_convert_ring_unknown_system,

        // Shoe sizes.
        EngineErrorKeysConvert.CONVERT_SHOE_UNKNOWN_SYSTEM to R.string.error_convert_shoe_unknown_system,
        EngineErrorKeysConvert.CONVERT_SHOE_SIZE_REQUIRED to R.string.error_convert_shoe_size_required,
        EngineErrorKeysConvert.CONVERT_SHOE_SIZE_NEGATIVE to R.string.error_convert_shoe_size_negative,
        EngineErrorKeysConvert.CONVERT_SHOE_NO_SIZES to R.string.error_convert_shoe_no_sizes,
        EngineErrorKeysConvert.CONVERT_SHOE_SIZE_NOT_LISTED to R.string.error_convert_shoe_size_not_listed,
        EngineErrorKeysConvert.CONVERT_SHOE_FOOT_LENGTH_NOT_POSITIVE to R.string.error_convert_shoe_foot_length_not_positive,
        EngineErrorKeysConvert.CONVERT_SHOE_FOOT_LENGTH_OUTSIDE_RANGE to R.string.error_convert_shoe_foot_length_outside_range,

        // Data transfer / file size.
        EngineErrorKeysConvert.CONVERT_TRANSFER_RATE_NEGATIVE to R.string.error_convert_transfer_rate_negative,
        EngineErrorKeysConvert.CONVERT_TRANSFER_FILE_SIZE_NEGATIVE to R.string.error_convert_transfer_file_size_negative,
        EngineErrorKeysConvert.CONVERT_TRANSFER_UNKNOWN_FILE_SIZE_UNIT to R.string.error_convert_transfer_unknown_file_size_unit,
        EngineErrorKeysConvert.CONVERT_TRANSFER_RATE_NOT_POSITIVE to R.string.error_convert_transfer_rate_not_positive,
        EngineErrorKeysConvert.CONVERT_TRANSFER_UNKNOWN_RATE_UNIT to R.string.error_convert_transfer_unknown_rate_unit,
        EngineErrorKeysConvert.CONVERT_TRANSFER_DURATION_NOT_POSITIVE to R.string.error_convert_transfer_duration_not_positive,
        EngineErrorKeysConvert.CONVERT_TRANSFER_DURATION_NEGATIVE to R.string.error_convert_transfer_duration_negative,

        // Linear/affine family plumbing.
        EngineErrorKeysConvert.CONVERT_UNIT_ZERO_FACTOR to R.string.error_convert_unit_zero_factor,
        EngineErrorKeysConvert.CONVERT_TEMPERATURE_BELOW_ABSOLUTE_ZERO to R.string.error_convert_temperature_below_absolute_zero,

        // Volumetric flow.
        EngineErrorKeysConvert.CONVERT_FLOW_UNKNOWN_FLOW_UNIT to R.string.error_convert_flow_unknown_flow_unit,
        EngineErrorKeysConvert.CONVERT_FLOW_TIME_NEGATIVE to R.string.error_convert_flow_time_negative,
        EngineErrorKeysConvert.CONVERT_FLOW_RATE_NEGATIVE to R.string.error_convert_flow_rate_negative,
        EngineErrorKeysConvert.CONVERT_FLOW_UNKNOWN_VOLUME_UNIT to R.string.error_convert_flow_unknown_volume_unit,
        EngineErrorKeysConvert.CONVERT_FLOW_VOLUME_NEGATIVE to R.string.error_convert_flow_volume_negative,
        EngineErrorKeysConvert.CONVERT_FLOW_RATE_NOT_POSITIVE to R.string.error_convert_flow_rate_not_positive,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
