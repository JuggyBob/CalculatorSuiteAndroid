package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure engine-prose → resource-key mapping for one category. The English
 * literals stay in the engines; this file only carries stable keys and
 * already-formatted positional arguments. A null result keeps the English
 * item at the Compose seam.
 */
object HealthExplanationProse {
    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^The\ raw\ estimate\ \((.+?)%\)\ fell\ below\ the\ formula's\ reliable\ floor\ and\ is\ reported\ as\ (.+?)%;\ the\ value\ is\ unreliable\ at\ this\ extreme\.$""") to { LocalizedText("""explain_health_body_fat_note_clamped""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^This\ value\ falls\ in\ the\ "(.+?)"\ band\ \((.+?)\)\.$""") to { LocalizedText("""explain_health_bmi_note_band""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^MET\ values\ are\ taken\ from\ the\ (.+?)\ \(representative\ values\ by\ activity\ class\)\.$""") to { LocalizedText("""explain_health_calorie_note_source""", listOf(it.groupValues[1])) },
    )

    fun text(english: String): LocalizedText? {
        for ((regex, build) in PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return when (english) {
            """WHO adult classification: underweight below 18.5, healthy range 18.5 – under 25.0, overweight 25.0 – under 30.0, obesity class 1 at 30.0 – under 35.0, class 2 at 35.0 – under 40.0, class 3 at 40.0 and above.""" -> LocalizedText("""explain_health_bmi_note_who""")
            """BMI is a screening measure based on height and mass only; it is not a diagnosis and does not describe body composition.""" -> LocalizedText("""explain_health_bmi_note_screening""")
            """The adults-only weight classification does not apply to people under 18. BMI for children and adolescents is interpreted against age- and sex-specific growth charts, which this tool does not implement. The value shown is the same height/mass relationship, without a category.""" -> LocalizedText("""explain_health_bmi_note_minor""")
            """Category boundaries are applied to the unrounded BMI.""" -> LocalizedText("""explain_health_bmi_note_boundaries""")
            """US Navy circumference method (Hodgdon–Beckett regressions)""" -> LocalizedText("""explain_health_body_fat_method""")
            """Circumference estimates carry a measurement error of roughly ±3–4 percentage points.""" -> LocalizedText("""explain_health_body_fat_limitation_0""")
            """Accuracy differs by sex, age and ethnicity; the regressions were fitted on specific populations.""" -> LocalizedText("""explain_health_body_fat_limitation_1""")
            """The formula is statistically unreliable at the extremes (very low or very high body fat).""" -> LocalizedText("""explain_health_body_fat_limitation_2""")
            """This estimate is informational and is not a diagnosis or medical assessment.""" -> LocalizedText("""explain_health_body_fat_limitation_3""")
            """Published constants are defined for measurements in inches; centimetre inputs are converted (1 in = 2.54 cm) before the regression is evaluated.""" -> LocalizedText("""explain_health_body_fat_note_inches""")
            """Lean and fat mass are derived from the estimated percentage and the supplied body mass.""" -> LocalizedText("""explain_health_body_fat_note_mass""")
            """Energy expenditure varies with fitness, technique, terrain and body composition; treat this as an informational estimate, not a measurement.""" -> LocalizedText("""explain_health_calorie_note_variability""")
            """Gross expenditure includes the energy you would have spent at rest; net expenditure subtracts one MET (3.5 mL O₂/kg/min, ≈ 1 kcal/kg/h).""" -> LocalizedText("""explain_health_calorie_note_gross_net""")
            """Net expenditure is negative because the MET value is below 1 (less than resting metabolism).""" -> LocalizedText("""explain_health_calorie_note_negative""")
            else -> null
        }
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)
}
