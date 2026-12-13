package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure engine-prose → resource-key mapping for one category. The English
 * literals stay in the engines; this file only carries stable keys and
 * already-formatted positional arguments. A null result keeps the English
 * item at the Compose seam.
 */
object DateTimeExplanationProse {
    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^In\ (.+?)\ the\ calendar\ result\ is\ (.+?)\ of\ real\ time,\ while\ the\ fixed\-duration\ result\ is\ (.+?)\ after\ the\ start\ \(DST\ transition\ inside\ the\ interval\)\.$""") to { LocalizedText("""explain_datetime_datemath_note_dst""", listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3])) },
        Regex("""^In\ (.+?)\ the\ calendar\ result\ and\ the\ fixed\-duration\ result\ coincide\ \(no\ DST\ transition\ in\ the\ interval\)\.$""") to { LocalizedText("""explain_datetime_datemath_note_coincide""", listOf(it.groupValues[1])) },
        Regex("""^The\ next\ birthday\ falls\ in\ (.+?)\.$""") to { LocalizedText("""explain_datetime_age_note_next_year""", listOf(it.groupValues[1])) },
        Regex("""^The start local time (.+?) does not exist in (.+?) during the spring-forward gap; it was resolved forward when computing the elapsed and fixed-duration comparison\.$""") to { LocalizedText("""explain_datetime_datemath_note_start_gap""", listOf(it.groupValues[1], it.groupValues[2])) },
    )

    fun text(english: String): LocalizedText? {
        for ((regex, build) in PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return when (english) {
            """Years, months and days are a calendar period (completed units), not a sum of fixed-length months.""" -> LocalizedText("""explain_datetime_age_note_calendar""")
            """Total days/weeks/months are exact elapsed counts; calendar months vary from 28 to 31 days.""" -> LocalizedText("""explain_datetime_age_note_totals""")
            """Born on 29 February: in common years the next birthday is counted on 1 March (this engine's documented convention).""" -> LocalizedText("""explain_datetime_age_note_leap_day""")
            """Year/month arithmetic would land on a day that does not exist in the target month, so the result is clamped to the last day of that month.""" -> LocalizedText("""explain_datetime_datemath_clamp_note""")
            """Calendar mode keeps the local wall clock: adding days moves to the same time of day, so a calendar day across a daylight-saving change can be 23 or 25 hours.""" -> LocalizedText("""explain_datetime_datemath_note_calendar""")
            """Fixed-duration mode adds exact seconds on the timeline (a week is 7 × 24 h, a day is 24 h); the two modes give the same result unless a daylight-saving transition falls inside the interval.""" -> LocalizedText("""explain_datetime_datemath_note_fixed""")
            """Fixed-duration mode is not defined for year/month shifts because calendar months have no fixed length; only calendar mode applies.""" -> LocalizedText("""explain_datetime_datemath_note_no_fixed""")
            """The shift is zero, so the result equals the start.""" -> LocalizedText("""explain_datetime_datemath_note_zero""")
            """Calendar interval (years/months/days) counts whole calendar units; total elapsed days/hours/minutes/seconds count the exact time between the two moments.""" -> LocalizedText("""explain_datetime_interval_note_calendar""")
            """Weeks and days split the total elapsed days (weeks = days / 7, remainder = days % 7).""" -> LocalizedText("""explain_datetime_interval_note_weeks""")
            """Business days count Monday–Friday dates from the start (inclusive) to the end (exclusive), with no holiday calendar; public holidays are not subtracted.""" -> LocalizedText("""explain_datetime_interval_note_business""")
            """The two moments are identical, so every difference is zero.""" -> LocalizedText("""explain_datetime_interval_note_same""")
            """Months are counted by the day of month: a month starting on the 29th, 30th or 31st completes only when that day-of-month is reached again, so 31 January to 28 February is 0 completed months (28 days).""" -> LocalizedText("""explain_datetime_month_end_note""")
            """Times are treated as local wall-clock values with no time zone, so a daylight-saving change inside the interval is not applied (a spring-forward day counts as 24 hours, not 23).""" -> LocalizedText("""explain_datetime_interval_note_dst""")
            """The calendar interval and the total elapsed days differ here because the times of day are not both midnight.""" -> LocalizedText("""explain_datetime_interval_note_times""")
            """Months are calendar months (28–31 days), so the year/month part of the calendar interval does not add up to a whole number of fixed-length months.""" -> LocalizedText("""explain_datetime_interval_note_months""")
            else -> null
        }
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)
}
