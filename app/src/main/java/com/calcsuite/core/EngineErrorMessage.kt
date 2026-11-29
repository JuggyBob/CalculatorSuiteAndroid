package com.calcsuite.core

/**
 * Stable identifiers for localized engine errors.
 *
 * The string value is the Android resource name in
 * `res/values/strings_errors.xml`, using `error_<category>_<tool>_<code>`.
 * Keeping the ids here (pure Kotlin, no Android types) lets engines attach a
 * key without depending on the UI layer or on generated `R` fields.
 */
object EngineErrorKey {
    const val GEOMETRY_SHAPE_INCLUDED_ANGLE_RANGE = "error_geometry_shape_included_angle_range"
    const val GEOMETRY_SHAPE_TRIANGLE_INEQUALITY = "error_geometry_shape_triangle_inequality"
    const val ALGEBRA_AVERAGE_ENTER_AT_LEAST_ONE_NUMBER = "error_algebra_average_enter_at_least_one_number"
    const val ALGEBRA_AVERAGE_COULD_NOT_READ_NUMBER = "error_algebra_average_could_not_read_number"
}

/**
 * Additive localization carrier for one engine error message.
 *
 * The English [CalcError.message] stays the canonical value: it is what every
 * engine and JVM test reads, and it is the fallback when a key is missing or a
 * template cannot be formatted. A carrier only adds a stable [key] plus
 * positional [args] for `%1$s`, `%2$s`, ... placeholders in the resource.
 *
 * Pure Kotlin: no `Context`, no Compose, no resource ids.
 */
data class EngineErrorMessage(
    val key: String,
    val args: List<Any> = emptyList(),
)
