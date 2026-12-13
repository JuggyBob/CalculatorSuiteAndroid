package com.calcsuite.core

/**
 * Stable key constants for health engine errors.
 *
 * Pure Kotlin (no Android types) so the health engines can attach a carrier
 * without depending on the UI layer or on generated `R` fields. The English
 * values live in `res/values/strings_errors_health.xml` and are registered in
 * `ui/i18n/EngineErrorResHealth`. Keys follow `error_health_<tool>_<code>`.
 */
object EngineErrorKeysHealth {
    // BMI (engine BmiEngine)
    const val BMI_HEIGHT_NOT_POSITIVE = "error_health_bmi_height_not_positive"
    const val BMI_HEIGHT_OUT_OF_RANGE = "error_health_bmi_height_out_of_range"
    const val BMI_BODY_MASS_NOT_POSITIVE = "error_health_bmi_body_mass_not_positive"
    const val BMI_BODY_MASS_OUT_OF_RANGE = "error_health_bmi_body_mass_out_of_range"
    const val BMI_INCHES_UNDER_TWELVE = "error_health_bmi_inches_under_twelve"

    // Body fat (engine BodyFatEngine)
    const val BODYFAT_HEIGHT_NOT_POSITIVE = "error_health_bodyfat_height_not_positive"
    const val BODYFAT_NECK_NOT_POSITIVE = "error_health_bodyfat_neck_not_positive"
    const val BODYFAT_MALE_ABDOMEN_MISSING = "error_health_bodyfat_male_abdomen_missing"
    const val BODYFAT_ABDOMEN_NOT_POSITIVE = "error_health_bodyfat_abdomen_not_positive"
    const val BODYFAT_ABDOMEN_NOT_GREATER_THAN_NECK = "error_health_bodyfat_abdomen_not_greater_than_neck"
    const val BODYFAT_FEMALE_WAIST_MISSING = "error_health_bodyfat_female_waist_missing"
    const val BODYFAT_FEMALE_HIP_MISSING = "error_health_bodyfat_female_hip_missing"
    const val BODYFAT_WAIST_NOT_POSITIVE = "error_health_bodyfat_waist_not_positive"
    const val BODYFAT_HIP_NOT_POSITIVE = "error_health_bodyfat_hip_not_positive"
    const val BODYFAT_WAIST_PLUS_HIP_NOT_GREATER_THAN_NECK =
        "error_health_bodyfat_waist_plus_hip_not_greater_than_neck"
    const val BODYFAT_MEASUREMENTS_OUT_OF_RANGE = "error_health_bodyfat_measurements_out_of_range"
    const val BODYFAT_BODY_MASS_NOT_POSITIVE = "error_health_bodyfat_body_mass_not_positive"

    // Calorie (engine CalorieEngine)
    const val CALORIE_UNKNOWN_ACTIVITY = "error_health_calorie_unknown_activity"
    const val CALORIE_BODY_MASS_NOT_POSITIVE = "error_health_calorie_body_mass_not_positive"
    const val CALORIE_BODY_MASS_OUT_OF_RANGE = "error_health_calorie_body_mass_out_of_range"
    const val CALORIE_DURATION_NOT_POSITIVE = "error_health_calorie_duration_not_positive"
    const val CALORIE_MET_NOT_POSITIVE = "error_health_calorie_met_not_positive"
}

/**
 * An English validation message together with its stable localization key.
 *
 * Used by health validation helpers whose result is handed to `errLocalized`
 * at the `CalcResult.Err` call site: the canonical English text is unchanged,
 * the key is attached additively.
 */
data class HealthValidationMessage(val message: String, val key: String)
