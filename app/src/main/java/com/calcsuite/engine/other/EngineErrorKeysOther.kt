package com.calcsuite.engine.other

/**
 * Pure, stable string keys for the additive localization carrier of `other`
 * engine errors.
 *
 * Kept in the `other` engine package (rather than the shared
 * `core.EngineErrorKey`) so this category owns its own ids without editing a
 * shared file. Each value is the resource name in
 * `res/values/strings_errors_other.xml`, following `error_other_<tool>_<code>`.
 * No Android types are involved, so engines and JVM tests can both use them.
 */
object EngineErrorKeysOther {

    // ------------------------------------------------------------- mileage
    const val MILEAGE_TRIP_DISTANCE_NOT_POSITIVE =
        "error_other_mileage_trip_distance_not_positive"
    const val MILEAGE_FUEL_USED_NOT_POSITIVE =
        "error_other_mileage_fuel_used_not_positive"
    const val MILEAGE_PRICE_NEGATIVE =
        "error_other_mileage_price_negative"
    const val MILEAGE_ODOMETER_NEGATIVE =
        "error_other_mileage_odometer_negative"
    const val MILEAGE_END_ODOMETER_LESS_THAN_START =
        "error_other_mileage_end_odometer_less_than_start"

    // --------------------------------------------------------------- ohms
    const val OHMS_QUANTITY_NEGATIVE =
        "error_other_ohms_quantity_negative"
    const val OHMS_PROVIDE_TWO_QUANTITIES =
        "error_other_ohms_provide_two_quantities"
    const val OHMS_VALUES_NOT_COMBINABLE =
        "error_other_ohms_values_not_combinable"
    const val OHMS_PROVIDED_VALUE_MISMATCH =
        "error_other_ohms_provided_value_mismatch"
    const val OHMS_ZERO_VOLTAGE_ZERO_CURRENT_UNDETERMINED =
        "error_other_ohms_zero_voltage_zero_current_undetermined"
    const val OHMS_ZERO_CURRENT_NONZERO_VOLTAGE_INFINITE_RESISTANCE =
        "error_other_ohms_zero_current_nonzero_voltage_infinite_resistance"
    const val OHMS_ZERO_VOLTAGE_ZERO_RESISTANCE_UNDETERMINED =
        "error_other_ohms_zero_voltage_zero_resistance_undetermined"
    const val OHMS_ZERO_RESISTANCE_NONZERO_VOLTAGE_NOT_PHYSICAL =
        "error_other_ohms_zero_resistance_nonzero_voltage_not_physical"
    const val OHMS_ZERO_VOLTAGE_ZERO_POWER_UNDETERMINED =
        "error_other_ohms_zero_voltage_zero_power_undetermined"
    const val OHMS_NONZERO_POWER_ZERO_VOLTAGE_NOT_PHYSICAL =
        "error_other_ohms_nonzero_power_zero_voltage_not_physical"
    const val OHMS_ZERO_POWER_NONZERO_VOLTAGE_INFINITE_RESISTANCE =
        "error_other_ohms_zero_power_nonzero_voltage_infinite_resistance"
    const val OHMS_ZERO_CURRENT_ZERO_POWER_UNDETERMINED =
        "error_other_ohms_zero_current_zero_power_undetermined"
    const val OHMS_NONZERO_POWER_ZERO_CURRENT_NOT_PHYSICAL =
        "error_other_ohms_nonzero_power_zero_current_not_physical"
    const val OHMS_ZERO_POWER_ZERO_RESISTANCE_UNDETERMINED =
        "error_other_ohms_zero_power_zero_resistance_undetermined"
    const val OHMS_NONZERO_POWER_ZERO_RESISTANCE_NOT_PHYSICAL =
        "error_other_ohms_nonzero_power_zero_resistance_not_physical"
}
