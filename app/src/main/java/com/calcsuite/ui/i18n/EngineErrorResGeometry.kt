package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `geometry` category.
 *
 * This is the only registry file a geometry agent edits. Add one entry per
 * localized call site:
 *
 *     "error_geometry_<tool>_<code>" to R.string.error_geometry_<tool>_<code>
 *
 * and append the matching English `<string>` to
 * `res/values/strings_errors_geometry.xml`. [EngineErrorRes] merges every
 * category automatically; nothing in the shared facade needs to change.
 */
object EngineErrorResGeometry : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        "error_geometry_shape_included_angle_range" to R.string.error_geometry_shape_included_angle_range,
        "error_geometry_shape_triangle_inequality" to R.string.error_geometry_shape_triangle_inequality,
        "error_geometry_triangle_included_angle_too_close" to
            R.string.error_geometry_triangle_included_angle_too_close,
        "error_geometry_parallelogram_slanted_shorter_than_height" to
            R.string.error_geometry_parallelogram_slanted_shorter_than_height,
        "error_geometry_rhombus_angle_theta_range" to R.string.error_geometry_rhombus_angle_theta_range,
        "error_geometry_trapezoid_leg_one_shorter_than_height" to
            R.string.error_geometry_trapezoid_leg_one_shorter_than_height,
        "error_geometry_trapezoid_leg_two_shorter_than_height" to
            R.string.error_geometry_trapezoid_leg_two_shorter_than_height,
        "error_geometry_polygon_undefined_cotangent" to R.string.error_geometry_polygon_undefined_cotangent,
        "error_geometry_polygon_degenerate" to R.string.error_geometry_polygon_degenerate,
        "error_geometry_polygon_min_sides" to R.string.error_geometry_polygon_min_sides,
        "error_geometry_shape_must_be_positive" to R.string.error_geometry_shape_must_be_positive,
        "error_geometry_body_triangle_inequality" to R.string.error_geometry_body_triangle_inequality,
        "error_geometry_body_must_be_positive" to R.string.error_geometry_body_must_be_positive,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
