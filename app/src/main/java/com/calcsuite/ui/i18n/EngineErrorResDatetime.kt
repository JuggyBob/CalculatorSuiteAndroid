package com.calcsuite.ui.i18n

import com.calcsuite.R
import com.calcsuite.engine.datetime.EngineErrorKeysDatetime

/**
 * Engine error resource ids owned by the `datetime` category.
 *
 * This is the only registry file a datetime agent edits. Add one entry per
 * localized call site:
 *
 *     "error_datetime_<tool>_<code>" to R.string.error_datetime_<tool>_<code>
 *
 * then add `import com.calcsuite.R` above this object and append the matching
 * English `<string>` to `res/values/strings_errors_datetime.xml`.
 * [EngineErrorRes] merges every category automatically; nothing in the shared
 * facade needs to change.
 */
object EngineErrorResDatetime : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        EngineErrorKeysDatetime.AGE_BIRTH_AFTER_REFERENCE to R.string.error_datetime_age_birth_after_reference,
        EngineErrorKeysDatetime.AGE_INVALID_CALENDAR_DATE to R.string.error_datetime_age_invalid_calendar_date,
        EngineErrorKeysDatetime.AGE_INVALID_TIME_OF_DAY to R.string.error_datetime_age_invalid_time_of_day,
        EngineErrorKeysDatetime.DATEMATH_TIME_UNITS_NEED_START to R.string.error_datetime_datemath_time_units_need_start,
        EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE to R.string.error_datetime_datemath_shift_out_of_range,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
