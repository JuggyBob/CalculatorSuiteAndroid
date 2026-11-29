package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure engine-prose → resource-key mapping for one category. The English
 * literals stay in the engines; this file only carries stable keys and
 * already-formatted positional arguments. A null result keeps the English
 * item at the Compose seam.
 */
object ConvertExplanationProse {
    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^(.+?)\ mm\ is\ (.+?)\ mm\ (.+?)\ the\ nearest\ row\ \(US\ (.+?),\ (.+?)\ (.+?)\ mm\)\.$""") to { LocalizedText("""explain_convert_ring_note_nearest""", listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4], it.groupValues[5], it.groupValues[6])) },
        Regex("""^(.+?)\ mm\ (.+?)\ the\ (.+?)\ mm\ row;\ fit\ varies\ by\ brand$""") to { LocalizedText("""explain_convert_shoe_note_nearest""", listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3])) },
        Regex("""^Within\ 0\.05\ mm\ of\ the\ listed\ (.+?)\ (.+?)\ mm\.$""") to { LocalizedText("""explain_convert_ring_note_exact""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^Measured\ foot\ length\ matches\ the\ (.+?)\ mm\ row\.$""") to { LocalizedText("""explain_convert_shoe_note_exact""", listOf(it.groupValues[1])) },
    )

    fun text(english: String): LocalizedText? {
        for ((regex, build) in PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return when (english) {
            """1 g₀ = 9.80665 m/s² exactly (standard gravity, CGPM 1901).""" -> LocalizedText("""explain_convert_acceleration_note_0""")
            """1 ft/s² = 0.3048 m/s² exactly, from 1 foot = 0.3048 m.""" -> LocalizedText("""explain_convert_acceleration_note_1""")
            """180° = π rad, 400 grad = 2π rad and 1 turn = 2π rad.""" -> LocalizedText("""explain_convert_angle_note_0""")
            """1° = 60 arcminutes = 3600 arcseconds.""" -> LocalizedText("""explain_convert_angle_note_1""")
            """Negative angles (clockwise) and angles above one revolution are fully supported.""" -> LocalizedText("""explain_convert_angle_note_2""")
            """1 ha = 10 000 m² and 1 acre = 4046.8564224 m² exactly (international acre).""" -> LocalizedText("""explain_convert_area_note_0""")
            """Square foot, yard and mile factors are exact squares of the linear factors.""" -> LocalizedText("""explain_convert_area_note_1""")
            """1 byte = 8 bits exactly: 1 MB = 8 000 000 bits and 1 MiB = 8 388 608 bits.""" -> LocalizedText("""explain_convert_datastorage_note_0""")
            """Decimal prefixes (kB, MB, GB) step by 1000 as required by SI; binary prefixes (KiB, MiB, GiB) step by 1024.""" -> LocalizedText("""explain_convert_datastorage_note_1""")
            """Operating systems often show binary sizes with decimal labels — check which convention a figure follows.""" -> LocalizedText("""explain_convert_datastorage_note_2""")
            """1 kWh = 3 600 000 J and 1 Wh = 3600 J exactly.""" -> LocalizedText("""explain_convert_energy_note_0""")
            """The food Calorie printed on nutrition labels equals one kilocalorie (4184 J); it is not the small thermochemical calorie.""" -> LocalizedText("""explain_convert_energy_note_1""")
            """1 eV = 1.602176634×10⁻¹⁹ J exactly (SI 2019 definition of the elementary charge).""" -> LocalizedText("""explain_convert_energy_note_2""")
            """1 US gpm = 3.785411784 L/min = 6.30901964e-5 m³/s exactly; the Imperial gpm is larger (4.54609 L/min).""" -> LocalizedText("""explain_convert_flow_note_0""")
            """1 m³/s = 1000 L/s = 60 000 L/min.""" -> LocalizedText("""explain_convert_flow_note_1""")
            """The US gpm is used for plumbing and pumps; cfs (ft³/s) is used for rivers and large flows.""" -> LocalizedText("""explain_convert_flow_note_2""")
            """1 kgf = 9.80665 N exactly, from the standard gravity definition.""" -> LocalizedText("""explain_convert_force_note_0""")
            """1 lbf = 0.45359237 kg × 9.80665 m/s² = 4.4482216152605 N exactly.""" -> LocalizedText("""explain_convert_force_note_1""")
            """1 N = 100 000 dyn (1 dyn = 1e-5 N, CGS).""" -> LocalizedText("""explain_convert_force_note_2""")
            """1 inch = 25.4 mm exactly; 1 nautical mile = 1852 m exactly.""" -> LocalizedText("""explain_convert_length_note_0""")
            """Astronomical units, light years and parsecs use IAU 2012 exact definitions.""" -> LocalizedText("""explain_convert_length_note_1""")
            """1 mechanical hp = 550 ft·lbf/s = 745.69987158227022 W.""" -> LocalizedText("""explain_convert_power_note_0""")
            """1 metric hp (PS, cv) = 75 kgf·m/s = 735.49875 W — about 1.4% less than mechanical hp.""" -> LocalizedText("""explain_convert_power_note_1""")
            """1 BTU/h (IT) ≈ 0.293071 W, from 1 BTU_IT = 1055.05585262 J over 3600 s.""" -> LocalizedText("""explain_convert_power_note_2""")
            """1 atm = 101 325 Pa and 1 bar = 100 000 Pa exactly.""" -> LocalizedText("""explain_convert_pressure_note_0""")
            """1 atm = 760 torr; 1 torr = 101325/760 Pa exactly and equals 1 mmHg.""" -> LocalizedText("""explain_convert_pressure_note_1""")
            """1 psi = 4.4482216152605 N / 0.0254² m² = 6894.757293168361 Pa exactly.""" -> LocalizedText("""explain_convert_pressure_note_2""")
            """1 m/s = 3.6 km/h exactly (km/h is defined as 1000 m per 3600 s).""" -> LocalizedText("""explain_convert_speed_note_0""")
            """1 knot = 1852 m/h exactly (1 nautical mile = 1852 m).""" -> LocalizedText("""explain_convert_speed_note_1""")
            """1 mph = 0.44704 m/s exactly.""" -> LocalizedText("""explain_convert_speed_note_2""")
            """0 °C = 32 °F = 273.15 K, and −40 °C = −40 °F.""" -> LocalizedText("""explain_convert_temperature_note_0""")
            """Absolute zero is 0 K = −273.15 °C = −459.67 °F; values below it are rejected.""" -> LocalizedText("""explain_convert_temperature_note_1""")
            """Kelvin is the thermodynamic base unit; the same temperature interval is 1 K = 1 °C.""" -> LocalizedText("""explain_convert_temperature_note_2""")
            """The month and year entries are averages: 1 month = 30.436875 days and 1 year = 365.2425 days (mean Gregorian).""" -> LocalizedText("""explain_convert_time_note_0""")
            """Actual calendar months have 28–31 days and calendar years 365 or 366 days — use the average only for estimates.""" -> LocalizedText("""explain_convert_time_note_1""")
            """1 day = 24 h = 1440 min exactly; 1 week = 7 days exactly.""" -> LocalizedText("""explain_convert_time_note_2""")
            """Torque and energy have the same dimension but are different quantities: 1 N·m of torque is not 1 J of energy.""" -> LocalizedText("""explain_convert_torque_note_0""")
            """1 lbf·ft = 1.3558179483314004 N·m exactly (exact product of the lbf and foot definitions).""" -> LocalizedText("""explain_convert_torque_note_1""")
            """1 lbf·in = 1/12 lbf·ft = 0.1129848290276167 N·m exactly.""" -> LocalizedText("""explain_convert_torque_note_2""")
            """1 US gallon = 3.785411784 L; 1 Imperial gallon = 4.54609 L — the two gallons differ by about 20%.""" -> LocalizedText("""explain_convert_volume_note_0""")
            """1 L = 1000 mL and 1 m³ = 1000 L exactly.""" -> LocalizedText("""explain_convert_volume_note_1""")
            """US and Imperial fluid ounces, pints, quarts and gallons are different sizes; check the group before converting.""" -> LocalizedText("""explain_convert_volume_note_2""")
            """These units measure mass, not force; "weight" here means mass in everyday language.""" -> LocalizedText("""explain_convert_weight_note_0""")
            """1 lb = 0.45359237 kg exactly and 1 oz = 1/16 lb = 0.028349523125 kg exactly.""" -> LocalizedText("""explain_convert_weight_note_1""")
            """1 stone = 14 lb and 1 US short ton = 2000 lb; the long ton (UK) is 2240 lb.""" -> LocalizedText("""explain_convert_weight_note_2""")
            """subtracts from V and X (IV = 4, IX = 9)""" -> LocalizedText("""explain_convert_roman_rule_i""")
            """subtracts from L and C (XL = 40, XC = 90)""" -> LocalizedText("""explain_convert_roman_rule_x""")
            """subtracts from D and M (CD = 400, CM = 900)""" -> LocalizedText("""explain_convert_roman_rule_c""")
            """never subtracts""" -> LocalizedText("""explain_convert_roman_rule_never""")
            """Litres derived from the US gallon: 1 US gal = 3.785411784 L""" -> LocalizedText("""explain_convert_fuel_note_mpg_us""")
            """Litres derived from the Imperial gallon: 1 Imp gal = 4.54609 L""" -> LocalizedText("""explain_convert_fuel_note_mpg_uk""")
            """Litres derived from 1 mile = 1.609344 km""" -> LocalizedText("""explain_convert_fuel_note_mi_l""")
            else -> null
        }
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)
}
