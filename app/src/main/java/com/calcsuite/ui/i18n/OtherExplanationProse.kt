package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure engine-prose → resource-key mapping for one category. The English
 * literals stay in the engines; this file only carries stable keys and
 * already-formatted positional arguments. A null result keeps the English
 * item at the Compose seam.
 */
object OtherExplanationProse {
    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^The\ price\ is\ interpreted\ per\ (.+?),\ the\ unit\ the\ fuel\ was\ entered\ in\.$""") to { LocalizedText("""explain_other_mileage_note_price_unit""", listOf(it.groupValues[1])) },
    )

    fun text(english: String): LocalizedText? {
        for ((regex, build) in PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return when (english) {
            """Exact definitions: 1 mile = 1.609 344 km, 1 US gallon = 3.785 411 784 L, 1 imperial gallon = 4.546 09 L.""" -> LocalizedText("""explain_other_mileage_note_definitions""")
            """Trip distance, fuel economy (L/100 km, mpg), fuel consumption (km/L) and trip cost are distinct quantities and are shown separately.""" -> LocalizedText("""explain_other_mileage_note_distinct""")
            """US and imperial gallons differ by about 20%: check which gallon your pump and vehicle figures use.""" -> LocalizedText("""explain_other_mileage_note_gallons""")
            else -> null
        }
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)
}
