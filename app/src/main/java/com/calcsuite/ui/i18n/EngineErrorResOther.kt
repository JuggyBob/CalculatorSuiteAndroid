package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `other` category.
 *
 * This is the only registry file an `other` agent edits. Add one entry per
 * localized call site:
 *
 *     "error_other_<tool>_<code>" to R.string.error_other_<tool>_<code>
 *
 * then add `import com.calcsuite.R` above this object and append the matching
 * English `<string>` to `res/values/strings_errors_other.xml`.
 * [EngineErrorRes] merges every category automatically; nothing in the shared
 * facade needs to change.
 */
object EngineErrorResOther : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        "error_other_mileage_trip_distance_not_positive" to R.string.error_other_mileage_trip_distance_not_positive,
        "error_other_mileage_fuel_used_not_positive" to R.string.error_other_mileage_fuel_used_not_positive,
        "error_other_mileage_price_negative" to R.string.error_other_mileage_price_negative,
        "error_other_mileage_odometer_negative" to R.string.error_other_mileage_odometer_negative,
        "error_other_mileage_end_odometer_less_than_start" to R.string.error_other_mileage_end_odometer_less_than_start,

        "error_other_ohms_quantity_negative" to R.string.error_other_ohms_quantity_negative,
        "error_other_ohms_provide_two_quantities" to R.string.error_other_ohms_provide_two_quantities,
        "error_other_ohms_values_not_combinable" to R.string.error_other_ohms_values_not_combinable,
        "error_other_ohms_provided_value_mismatch" to R.string.error_other_ohms_provided_value_mismatch,
        "error_other_ohms_zero_voltage_zero_current_undetermined" to R.string.error_other_ohms_zero_voltage_zero_current_undetermined,
        "error_other_ohms_zero_current_nonzero_voltage_infinite_resistance" to R.string.error_other_ohms_zero_current_nonzero_voltage_infinite_resistance,
        "error_other_ohms_zero_voltage_zero_resistance_undetermined" to R.string.error_other_ohms_zero_voltage_zero_resistance_undetermined,
        "error_other_ohms_zero_resistance_nonzero_voltage_not_physical" to R.string.error_other_ohms_zero_resistance_nonzero_voltage_not_physical,
        "error_other_ohms_zero_voltage_zero_power_undetermined" to R.string.error_other_ohms_zero_voltage_zero_power_undetermined,
        "error_other_ohms_nonzero_power_zero_voltage_not_physical" to R.string.error_other_ohms_nonzero_power_zero_voltage_not_physical,
        "error_other_ohms_zero_power_nonzero_voltage_infinite_resistance" to R.string.error_other_ohms_zero_power_nonzero_voltage_infinite_resistance,
        "error_other_ohms_zero_current_zero_power_undetermined" to R.string.error_other_ohms_zero_current_zero_power_undetermined,
        "error_other_ohms_nonzero_power_zero_current_not_physical" to R.string.error_other_ohms_nonzero_power_zero_current_not_physical,
        "error_other_ohms_zero_power_zero_resistance_undetermined" to R.string.error_other_ohms_zero_power_zero_resistance_undetermined,
        "error_other_ohms_nonzero_power_zero_resistance_not_physical" to R.string.error_other_ohms_nonzero_power_zero_resistance_not_physical,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
