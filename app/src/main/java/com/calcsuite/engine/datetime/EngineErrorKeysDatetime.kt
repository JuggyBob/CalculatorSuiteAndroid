package com.calcsuite.engine.datetime

/**
 * Stable error keys owned by the `datetime` category.
 *
 * This is the category-local counterpart of `EngineErrorKey` in `core`: the
 * engine attaches one of these pure string ids to its canonical English error,
 * and `EngineErrorResDatetime` maps the same id to the English resource in
 * `values/strings_errors_datetime.xml`. No Android or Compose types are
 * involved (`const val`s are inlined at compile time), so engines stay pure.
 *
 * Key naming: `error_datetime_<tool>_<code>`.
 */
object EngineErrorKeysDatetime {
    const val AGE_BIRTH_AFTER_REFERENCE = "error_datetime_age_birth_after_reference"
    const val AGE_INVALID_CALENDAR_DATE = "error_datetime_age_invalid_calendar_date"
    const val AGE_INVALID_TIME_OF_DAY = "error_datetime_age_invalid_time_of_day"
    const val DATEMATH_TIME_UNITS_NEED_START = "error_datetime_datemath_time_units_need_start"
    const val DATEMATH_SHIFT_OUT_OF_RANGE = "error_datetime_datemath_shift_out_of_range"
}
