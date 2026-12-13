package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * Pure JVM checks for the engine-prose seam: every canonical English string
 * maps to a registered key, template arity matches the resource, and the
 * per-item fallback keeps untranslated English items.
 */
class EngineExplanationProseTest {

    private fun resourceFile(name: String): File {
        val inModule = File("src/main/res/values/$name")
        return if (inModule.exists()) inModule else File("../app/src/main/res/values/$name")
    }

    private val bodies: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for (category in listOf("finance", "geometry", "health", "datetime", "other", "convert")) {
            val text = resourceFile("strings_explain_$category.xml").readText()
            for (m in Regex("<string name=\"([^\"]+)\"(?:[^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(text)) {
                map[m.groupValues[1]] = m.groupValues[2]
            }
        }
        map
    }

    @Test fun everyEnglishFieldMapsToARegisteredKey() {
        val financeExplanationProse = listOf(
            """Estimate only. Fees, insurance, property taxes and rate changes are excluded, and the result is not a lender offer.""" to """explain_finance_loan_disclaimer""",
            """Every component rate is applied to the same pre-tax base and the results are added; no component is charged on another component's tax (no tax-on-tax compounding).""" to """explain_finance_tax_multi_note""",
            """Products measured in the same dimension can be compared (mass per kg, volume per L, count per item or length per m). Products in different dimensions cannot be compared.""" to """explain_finance_unit_price_cross_dimension_note""",
            """Showing the first 1200 of 1500 periods.""" to """explain_finance_loan_schedule_note""",
            """Flour is measured in mass (kg); it cannot be compared with volume (L)""" to """explain_finance_unit_price_rejected""",
            """Unavailable""" to """explain_finance_loan_payoff_unavailable""",
            """3 months""" to """explain_finance_loan_payoff_months""",
            """1 month""" to """explain_finance_loan_payoff_month""",
            """5 years""" to """explain_finance_loan_payoff_years""",
            """1 year""" to """explain_finance_loan_payoff_year""",
            """3 years 11 months""" to """explain_finance_loan_payoff_years_months""",
            """3 years 1 month""" to """explain_finance_loan_payoff_years_month""",
            """1 year 11 months""" to """explain_finance_loan_payoff_year_months""",
            """1 year 1 month""" to """explain_finance_loan_payoff_year_month""",
            """just now""" to """explain_finance_currency_age_just_now""",
            """5 minutes ago""" to """explain_finance_currency_age_minutes_ago""",
            """1 minute ago""" to """explain_finance_currency_age_minute_ago""",
            """3 hours ago""" to """explain_finance_currency_age_hours_ago""",
            """1 hour ago""" to """explain_finance_currency_age_hour_ago""",
            """2 days ago""" to """explain_finance_currency_age_days_ago""",
            """1 day ago""" to """explain_finance_currency_age_day_ago""",
            """6 months ago""" to """explain_finance_currency_age_months_ago""",
            """1 month ago""" to """explain_finance_currency_age_month_ago""",
        )
        for ((english, key) in financeExplanationProse) {
            val text = FinanceExplanationProse.text(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(key, text!!.key)
            assertNotNull("unregistered: $key", EngineExplanationRes.idFor(key))
            val raw = bodies[key] ?: error("missing resource: $key")
            val template = raw.replace("\\'", "'").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
            assertEquals("${key} arg count", text.args.size, ExplanationFormat.indices(template).size)
            assertEquals(english, ExplanationFormat.format(template, text.args))
        }

        val geometryExplanationProse = listOf(
            """The diagonal s√2 is irrational; the displayed value is rounded.""" to """explain_geometry_shape_square_validation_0""",
            """The diagonal √(w² + h²) is rational only for special widths and heights; the displayed value is rounded.""" to """explain_geometry_shape_rectangle_validation_0""",
            """A base and a height fix the area only: infinitely many triangles share them, so the side lengths, perimeter and angles are not determined.""" to """explain_geometry_shape_triangle_base_height_validation_0""",
            """The law of cosines is evaluated with inverse trigonometry, so the angles are approximate to about 15 significant digits.""" to """explain_geometry_shape_triangle_three_sides_validation_0""",
            """C = 60° is the angle between sides a and b.""" to """explain_geometry_shape_triangle_two_sides_validation_angle""",
            """The third side follows from the law of cosines; the angles are approximate to about 15 significant digits.""" to """explain_geometry_shape_triangle_two_sides_validation_precision""",
            """All values except the perimeter involve √3 and are rounded; the circumradius is exactly twice the inradius (√3/3 = 2 × √3/6).""" to """explain_geometry_shape_equilateral_triangle_validation_0""",
            """The angle follows from sin θ = height / slanted side = 3/4 ≈ 48.59° (the display is rounded).""" to """explain_geometry_shape_parallelogram_validation_angle""",
            """The slanted side is needed for the perimeter and angles only; the area uses base and height alone.""" to """explain_geometry_shape_parallelogram_validation_side""",
            """The diagonals depend on which way the slanted side leans, which the inputs do not fix.""" to """explain_geometry_shape_parallelogram_validation_diagonals""",
            """A rhombus with diagonals p and q has side √((p/2)² + (q/2)²); the diagonals bisect each other at a right angle.""" to """explain_geometry_shape_rhombus_diagonals_validation_0""",
            """The angles are approximate to about 15 significant digits.""" to """explain_geometry_shape_rhombus_diagonals_validation_1""",
            """The two diagonals satisfy p² + q² = 4a² for the given side a.""" to """explain_geometry_shape_rhombus_side_angle_validation_0""",
            """Values involving sin θ, cos θ and square roots are rounded.""" to """explain_geometry_shape_rhombus_side_angle_validation_1""",
            """Bases and height fix the area; provide both legs to obtain the perimeter.""" to """explain_geometry_shape_trapezoid_validation_both_legs""",
            """Both legs are required for the perimeter; only one was given.""" to """explain_geometry_shape_trapezoid_validation_one_leg""",
            """The legs do not affect the area, and the height does not follow from the legs alone.""" to """explain_geometry_shape_trapezoid_validation_area""",
            """π is used at 34-digit precision; displayed values are rounded.""" to """explain_geometry_common_validation_pi""",
            """The perimeter of a semicircle includes the straight diameter edge (arc + 2r = r(π + 2)).""" to """explain_geometry_shape_semicircle_validation_0""",
            """Semi-axis a was smaller than b; the axes were used exactly as entered (the ellipse is the same shape, rotated).""" to """explain_geometry_shape_ellipse_validation_axes""",
            """The polygon is assumed regular (all sides and angles equal); trigonometric values are computed at 34-digit precision and displayed rounded.""" to """explain_geometry_shape_polygon_validation_0""",
            """The diagonals involve √2 and √3; the displayed values are rounded.""" to """explain_geometry_body_cube_validation_0""",
            """The space diagonal √(a² + b² + c²) is shown rounded.""" to """explain_geometry_body_rectangular_prism_validation_0""",
            """Total surface area includes the flat circular base (3πr²).""" to """explain_geometry_body_hemisphere_validation_0""",
            """A right circular cylinder is assumed: the axis is perpendicular to the circular bases.""" to """explain_geometry_body_cylinder_validation_0""",
            """A right circular cone is assumed; the apex angle is the full opening angle at the tip and is approximate to about 15 significant digits.""" to """explain_geometry_body_cone_validation_0""",
            """A regular right square pyramid is assumed: the apex sits vertically above the centre of the square base and all four triangular faces are congruent.""" to """explain_geometry_body_square_pyramid_validation_0""",
            """A right prism is assumed: the three rectangular side faces rise perpendicular to an equilateral base of side a.""" to """explain_geometry_body_triangular_prism_validation_0""",
            """A regular tetrahedron is assumed: all four faces are equilateral triangles of side a and the apex lies above the centroid of the base.""" to """explain_geometry_body_tetrahedron_validation_0""",
            """The height is the perpendicular distance from the apex to the plane of the base; the volume does not depend on where the apex sits above the base.""" to """explain_geometry_body_triangular_pyramid_validation_height""",
            """The lateral faces are not determined by the base sides and the height alone — the horizontal position of the apex is needed as well.""" to """explain_geometry_body_triangular_pyramid_validation_faces""",
        )
        for ((english, key) in geometryExplanationProse) {
            val text = GeometryExplanationProse.text(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(key, text!!.key)
            assertNotNull("unregistered: $key", EngineExplanationRes.idFor(key))
            val raw = bodies[key] ?: error("missing resource: $key")
            val template = raw.replace("\\'", "'").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
            assertEquals("${key} arg count", text.args.size, ExplanationFormat.indices(template).size)
            assertEquals(english, ExplanationFormat.format(template, text.args))
        }

        val healthExplanationProse = listOf(
            """WHO adult classification: underweight below 18.5, healthy range 18.5 – under 25.0, overweight 25.0 – under 30.0, obesity class 1 at 30.0 – under 35.0, class 2 at 35.0 – under 40.0, class 3 at 40.0 and above.""" to """explain_health_bmi_note_who""",
            """BMI is a screening measure based on height and mass only; it is not a diagnosis and does not describe body composition.""" to """explain_health_bmi_note_screening""",
            """The adults-only weight classification does not apply to people under 18. BMI for children and adolescents is interpreted against age- and sex-specific growth charts, which this tool does not implement. The value shown is the same height/mass relationship, without a category.""" to """explain_health_bmi_note_minor""",
            """This value falls in the "Healthy range" band (18.5 – 24.9).""" to """explain_health_bmi_note_band""",
            """Category boundaries are applied to the unrounded BMI.""" to """explain_health_bmi_note_boundaries""",
            """US Navy circumference method (Hodgdon–Beckett regressions)""" to """explain_health_body_fat_method""",
            """Circumference estimates carry a measurement error of roughly ±3–4 percentage points.""" to """explain_health_body_fat_limitation_0""",
            """Accuracy differs by sex, age and ethnicity; the regressions were fitted on specific populations.""" to """explain_health_body_fat_limitation_1""",
            """The formula is statistically unreliable at the extremes (very low or very high body fat).""" to """explain_health_body_fat_limitation_2""",
            """This estimate is informational and is not a diagnosis or medical assessment.""" to """explain_health_body_fat_limitation_3""",
            """Published constants are defined for measurements in inches; centimetre inputs are converted (1 in = 2.54 cm) before the regression is evaluated.""" to """explain_health_body_fat_note_inches""",
            """The raw estimate (2.50%) fell below the formula's reliable floor and is reported as 3.0%; the value is unreliable at this extreme.""" to """explain_health_body_fat_note_clamped""",
            """Lean and fat mass are derived from the estimated percentage and the supplied body mass.""" to """explain_health_body_fat_note_mass""",
            """MET values are taken from the 2024 Adult Compendium of Physical Activities (Ainsworth et al.) (representative values by activity class).""" to """explain_health_calorie_note_source""",
            """Energy expenditure varies with fitness, technique, terrain and body composition; treat this as an informational estimate, not a measurement.""" to """explain_health_calorie_note_variability""",
            """Gross expenditure includes the energy you would have spent at rest; net expenditure subtracts one MET (3.5 mL O₂/kg/min, ≈ 1 kcal/kg/h).""" to """explain_health_calorie_note_gross_net""",
            """Net expenditure is negative because the MET value is below 1 (less than resting metabolism).""" to """explain_health_calorie_note_negative""",
        )
        for ((english, key) in healthExplanationProse) {
            val text = HealthExplanationProse.text(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(key, text!!.key)
            assertNotNull("unregistered: $key", EngineExplanationRes.idFor(key))
            val raw = bodies[key] ?: error("missing resource: $key")
            val template = raw.replace("\\'", "'").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
            assertEquals("${key} arg count", text.args.size, ExplanationFormat.indices(template).size)
            assertEquals(english, ExplanationFormat.format(template, text.args))
        }

        val dateTimeExplanationProse = listOf(
            """Years, months and days are a calendar period (completed units), not a sum of fixed-length months.""" to """explain_datetime_age_note_calendar""",
            """Total days/weeks/months are exact elapsed counts; calendar months vary from 28 to 31 days.""" to """explain_datetime_age_note_totals""",
            """Born on 29 February: in common years the next birthday is counted on 1 March (this engine's documented convention).""" to """explain_datetime_age_note_leap_day""",
            """The next birthday falls in 2027.""" to """explain_datetime_age_note_next_year""",
            """Year/month arithmetic would land on a day that does not exist in the target month, so the result is clamped to the last day of that month.""" to """explain_datetime_datemath_clamp_note""",
            """Calendar mode keeps the local wall clock: adding days moves to the same time of day, so a calendar day across a daylight-saving change can be 23 or 25 hours.""" to """explain_datetime_datemath_note_calendar""",
            """Fixed-duration mode adds exact seconds on the timeline (a week is 7 × 24 h, a day is 24 h); the two modes give the same result unless a daylight-saving transition falls inside the interval.""" to """explain_datetime_datemath_note_fixed""",
            """Fixed-duration mode is not defined for year/month shifts because calendar months have no fixed length; only calendar mode applies.""" to """explain_datetime_datemath_note_no_fixed""",
            """In Europe/London the calendar result is 23 h 0 min 0 s of real time, while the fixed-duration result is 24 h 0 min 0 s after the start (DST transition inside the interval).""" to """explain_datetime_datemath_note_dst""",
            """In Europe/London the calendar result and the fixed-duration result coincide (no DST transition in the interval).""" to """explain_datetime_datemath_note_coincide""",
            """The shift is zero, so the result equals the start.""" to """explain_datetime_datemath_note_zero""",
            """Calendar interval (years/months/days) counts whole calendar units; total elapsed days/hours/minutes/seconds count the exact time between the two moments.""" to """explain_datetime_interval_note_calendar""",
            """Weeks and days split the total elapsed days (weeks = days / 7, remainder = days % 7).""" to """explain_datetime_interval_note_weeks""",
            """Business days count Monday–Friday dates from the start (inclusive) to the end (exclusive), with no holiday calendar; public holidays are not subtracted.""" to """explain_datetime_interval_note_business""",
            """The two moments are identical, so every difference is zero.""" to """explain_datetime_interval_note_same""",
            """The calendar interval and the total elapsed days differ here because the times of day are not both midnight.""" to """explain_datetime_interval_note_times""",
            """Months are calendar months (28–31 days), so the year/month part of the calendar interval does not add up to a whole number of fixed-length months.""" to """explain_datetime_interval_note_months""",
        )
        for ((english, key) in dateTimeExplanationProse) {
            val text = DateTimeExplanationProse.text(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(key, text!!.key)
            assertNotNull("unregistered: $key", EngineExplanationRes.idFor(key))
            val raw = bodies[key] ?: error("missing resource: $key")
            val template = raw.replace("\\'", "'").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
            assertEquals("${key} arg count", text.args.size, ExplanationFormat.indices(template).size)
            assertEquals(english, ExplanationFormat.format(template, text.args))
        }

        val otherExplanationProse = listOf(
            """Exact definitions: 1 mile = 1.609 344 km, 1 US gallon = 3.785 411 784 L, 1 imperial gallon = 4.546 09 L.""" to """explain_other_mileage_note_definitions""",
            """Trip distance, fuel economy (L/100 km, mpg), fuel consumption (km/L) and trip cost are distinct quantities and are shown separately.""" to """explain_other_mileage_note_distinct""",
            """US and imperial gallons differ by about 20%: check which gallon your pump and vehicle figures use.""" to """explain_other_mileage_note_gallons""",
            """The price is interpreted per litres, the unit the fuel was entered in.""" to """explain_other_mileage_note_price_unit""",
        )
        for ((english, key) in otherExplanationProse) {
            val text = OtherExplanationProse.text(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(key, text!!.key)
            assertNotNull("unregistered: $key", EngineExplanationRes.idFor(key))
            val raw = bodies[key] ?: error("missing resource: $key")
            val template = raw.replace("\\'", "'").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
            assertEquals("${key} arg count", text.args.size, ExplanationFormat.indices(template).size)
            assertEquals(english, ExplanationFormat.format(template, text.args))
        }

        val convertExplanationProse = listOf(
            """1 g₀ = 9.80665 m/s² exactly (standard gravity, CGPM 1901).""" to """explain_convert_acceleration_note_0""",
            """1 ft/s² = 0.3048 m/s² exactly, from 1 foot = 0.3048 m.""" to """explain_convert_acceleration_note_1""",
            """180° = π rad, 400 grad = 2π rad and 1 turn = 2π rad.""" to """explain_convert_angle_note_0""",
            """1° = 60 arcminutes = 3600 arcseconds.""" to """explain_convert_angle_note_1""",
            """Negative angles (clockwise) and angles above one revolution are fully supported.""" to """explain_convert_angle_note_2""",
            """1 ha = 10 000 m² and 1 acre = 4046.8564224 m² exactly (international acre).""" to """explain_convert_area_note_0""",
            """Square foot, yard and mile factors are exact squares of the linear factors.""" to """explain_convert_area_note_1""",
            """1 byte = 8 bits exactly: 1 MB = 8 000 000 bits and 1 MiB = 8 388 608 bits.""" to """explain_convert_datastorage_note_0""",
            """Decimal prefixes (kB, MB, GB) step by 1000 as required by SI; binary prefixes (KiB, MiB, GiB) step by 1024.""" to """explain_convert_datastorage_note_1""",
            """Operating systems often show binary sizes with decimal labels — check which convention a figure follows.""" to """explain_convert_datastorage_note_2""",
            """1 kWh = 3 600 000 J and 1 Wh = 3600 J exactly.""" to """explain_convert_energy_note_0""",
            """The food Calorie printed on nutrition labels equals one kilocalorie (4184 J); it is not the small thermochemical calorie.""" to """explain_convert_energy_note_1""",
            """1 eV = 1.602176634×10⁻¹⁹ J exactly (SI 2019 definition of the elementary charge).""" to """explain_convert_energy_note_2""",
            """1 US gpm = 3.785411784 L/min = 6.30901964e-5 m³/s exactly; the Imperial gpm is larger (4.54609 L/min).""" to """explain_convert_flow_note_0""",
            """1 m³/s = 1000 L/s = 60 000 L/min.""" to """explain_convert_flow_note_1""",
            """The US gpm is used for plumbing and pumps; cfs (ft³/s) is used for rivers and large flows.""" to """explain_convert_flow_note_2""",
            """1 kgf = 9.80665 N exactly, from the standard gravity definition.""" to """explain_convert_force_note_0""",
            """1 lbf = 0.45359237 kg × 9.80665 m/s² = 4.4482216152605 N exactly.""" to """explain_convert_force_note_1""",
            """1 N = 100 000 dyn (1 dyn = 1e-5 N, CGS).""" to """explain_convert_force_note_2""",
            """1 inch = 25.4 mm exactly; 1 nautical mile = 1852 m exactly.""" to """explain_convert_length_note_0""",
            """Astronomical units, light years and parsecs use IAU 2012 exact definitions.""" to """explain_convert_length_note_1""",
            """1 mechanical hp = 550 ft·lbf/s = 745.69987158227022 W.""" to """explain_convert_power_note_0""",
            """1 metric hp (PS, cv) = 75 kgf·m/s = 735.49875 W — about 1.4% less than mechanical hp.""" to """explain_convert_power_note_1""",
            """1 BTU/h (IT) ≈ 0.293071 W, from 1 BTU_IT = 1055.05585262 J over 3600 s.""" to """explain_convert_power_note_2""",
            """1 atm = 101 325 Pa and 1 bar = 100 000 Pa exactly.""" to """explain_convert_pressure_note_0""",
            """1 atm = 760 torr; 1 torr = 101325/760 Pa exactly and equals 1 mmHg.""" to """explain_convert_pressure_note_1""",
            """1 psi = 4.4482216152605 N / 0.0254² m² = 6894.757293168361 Pa exactly.""" to """explain_convert_pressure_note_2""",
            """1 m/s = 3.6 km/h exactly (km/h is defined as 1000 m per 3600 s).""" to """explain_convert_speed_note_0""",
            """1 knot = 1852 m/h exactly (1 nautical mile = 1852 m).""" to """explain_convert_speed_note_1""",
            """1 mph = 0.44704 m/s exactly.""" to """explain_convert_speed_note_2""",
            """0 °C = 32 °F = 273.15 K, and −40 °C = −40 °F.""" to """explain_convert_temperature_note_0""",
            """Absolute zero is 0 K = −273.15 °C = −459.67 °F; values below it are rejected.""" to """explain_convert_temperature_note_1""",
            """Kelvin is the thermodynamic base unit; the same temperature interval is 1 K = 1 °C.""" to """explain_convert_temperature_note_2""",
            """The month and year entries are averages: 1 month = 30.436875 days and 1 year = 365.2425 days (mean Gregorian).""" to """explain_convert_time_note_0""",
            """Actual calendar months have 28–31 days and calendar years 365 or 366 days — use the average only for estimates.""" to """explain_convert_time_note_1""",
            """1 day = 24 h = 1440 min exactly; 1 week = 7 days exactly.""" to """explain_convert_time_note_2""",
            """Torque and energy have the same dimension but are different quantities: 1 N·m of torque is not 1 J of energy.""" to """explain_convert_torque_note_0""",
            """1 lbf·ft = 1.3558179483314004 N·m exactly (exact product of the lbf and foot definitions).""" to """explain_convert_torque_note_1""",
            """1 lbf·in = 1/12 lbf·ft = 0.1129848290276167 N·m exactly.""" to """explain_convert_torque_note_2""",
            """1 US gallon = 3.785411784 L; 1 Imperial gallon = 4.54609 L — the two gallons differ by about 20%.""" to """explain_convert_volume_note_0""",
            """1 L = 1000 mL and 1 m³ = 1000 L exactly.""" to """explain_convert_volume_note_1""",
            """US and Imperial fluid ounces, pints, quarts and gallons are different sizes; check the group before converting.""" to """explain_convert_volume_note_2""",
            """These units measure mass, not force; "weight" here means mass in everyday language.""" to """explain_convert_weight_note_0""",
            """1 lb = 0.45359237 kg exactly and 1 oz = 1/16 lb = 0.028349523125 kg exactly.""" to """explain_convert_weight_note_1""",
            """1 stone = 14 lb and 1 US short ton = 2000 lb; the long ton (UK) is 2240 lb.""" to """explain_convert_weight_note_2""",
            """subtracts from V and X (IV = 4, IX = 9)""" to """explain_convert_roman_rule_i""",
            """subtracts from L and C (XL = 40, XC = 90)""" to """explain_convert_roman_rule_x""",
            """subtracts from D and M (CD = 400, CM = 900)""" to """explain_convert_roman_rule_c""",
            """never subtracts""" to """explain_convert_roman_rule_never""",
            """Litres derived from the US gallon: 1 US gal = 3.785411784 L""" to """explain_convert_fuel_note_mpg_us""",
            """Litres derived from the Imperial gallon: 1 Imp gal = 4.54609 L""" to """explain_convert_fuel_note_mpg_uk""",
            """Litres derived from 1 mile = 1.609344 km""" to """explain_convert_fuel_note_mi_l""",
            """Within 0.05 mm of the listed diameter 18.2 mm.""" to """explain_convert_ring_note_exact""",
            """18.5 mm is 0.3 mm above the nearest row (US 8, diameter 18.2 mm).""" to """explain_convert_ring_note_nearest""",
            """Measured foot length matches the 280 mm row.""" to """explain_convert_shoe_note_exact""",
            """0.3 mm above the 280 mm row; fit varies by brand""" to """explain_convert_shoe_note_nearest""",
        )
        for ((english, key) in convertExplanationProse) {
            val text = ConvertExplanationProse.text(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(key, text!!.key)
            assertNotNull("unregistered: $key", EngineExplanationRes.idFor(key))
            val raw = bodies[key] ?: error("missing resource: $key")
            val template = raw.replace("\\'", "'").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
            assertEquals("${key} arg count", text.args.size, ExplanationFormat.indices(template).size)
            assertEquals(english, ExplanationFormat.format(template, text.args))
        }

    }

    @Test fun unknownEnglishKeepsTheEnglishFallback() {
        assertNull(GeometryExplanationProse.text("A brand new note"))
        assertEquals(
            listOf("A", "b", "c"),
            ExplanationFallback.mergeResolved(
                listOf("a", "b", "c"),
                listOf("A", null),
            ),
        )
    }
}
