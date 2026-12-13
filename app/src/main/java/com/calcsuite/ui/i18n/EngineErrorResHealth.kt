package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `health` category.
 *
 * This is the only registry file a health agent edits. Add one entry per
 * localized call site:
 *
 *     "error_health_<tool>_<code>" to R.string.error_health_<tool>_<code>
 *
 * then add `import com.calcsuite.R` above this object and append the matching
 * English `<string>` to `res/values/strings_errors_health.xml`.
 * [EngineErrorRes] merges every category automatically; nothing in the shared
 * facade needs to change.
 */
object EngineErrorResHealth : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        // BMI
        "error_health_bmi_height_not_positive" to R.string.error_health_bmi_height_not_positive,
        "error_health_bmi_height_out_of_range" to R.string.error_health_bmi_height_out_of_range,
        "error_health_bmi_body_mass_not_positive" to R.string.error_health_bmi_body_mass_not_positive,
        "error_health_bmi_body_mass_out_of_range" to R.string.error_health_bmi_body_mass_out_of_range,
    "error_health_bmi_inches_under_twelve" to R.string.error_health_bmi_inches_under_twelve,

        // Body fat
        "error_health_bodyfat_height_not_positive" to R.string.error_health_bodyfat_height_not_positive,
        "error_health_bodyfat_neck_not_positive" to R.string.error_health_bodyfat_neck_not_positive,
        "error_health_bodyfat_male_abdomen_missing" to R.string.error_health_bodyfat_male_abdomen_missing,
        "error_health_bodyfat_abdomen_not_positive" to R.string.error_health_bodyfat_abdomen_not_positive,
        "error_health_bodyfat_abdomen_not_greater_than_neck" to
            R.string.error_health_bodyfat_abdomen_not_greater_than_neck,
        "error_health_bodyfat_female_waist_missing" to R.string.error_health_bodyfat_female_waist_missing,
        "error_health_bodyfat_female_hip_missing" to R.string.error_health_bodyfat_female_hip_missing,
        "error_health_bodyfat_waist_not_positive" to R.string.error_health_bodyfat_waist_not_positive,
        "error_health_bodyfat_hip_not_positive" to R.string.error_health_bodyfat_hip_not_positive,
        "error_health_bodyfat_waist_plus_hip_not_greater_than_neck" to
            R.string.error_health_bodyfat_waist_plus_hip_not_greater_than_neck,
        "error_health_bodyfat_measurements_out_of_range" to
            R.string.error_health_bodyfat_measurements_out_of_range,
        "error_health_bodyfat_body_mass_not_positive" to R.string.error_health_bodyfat_body_mass_not_positive,

        // Calorie
        "error_health_calorie_unknown_activity" to R.string.error_health_calorie_unknown_activity,
        "error_health_calorie_body_mass_not_positive" to R.string.error_health_calorie_body_mass_not_positive,
        "error_health_calorie_body_mass_out_of_range" to R.string.error_health_calorie_body_mass_out_of_range,
        "error_health_calorie_duration_not_positive" to R.string.error_health_calorie_duration_not_positive,
        "error_health_calorie_met_not_positive" to R.string.error_health_calorie_met_not_positive,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
