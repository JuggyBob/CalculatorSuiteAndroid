package com.calcsuite.ui.i18n

/**
 * Category-owned stable identifiers for the geometry engine errors migrated in
 * the additive-localization pass.
 *
 * These are plain `String` constants (no Android or Compose types) so the
 * geometry engines can attach a carrier via `errLocalized` without touching the
 * shared `core.EngineErrorKey` object. Each value is the resource name appended
 * to `EngineErrorResGeometry.IDS` and `values/strings_errors_geometry.xml`;
 * the composite facade picks them up automatically.
 *
 * Key shape: `error_geometry_<tool>_<code>`.
 */
object EngineErrorKeysGeometry {
    const val TRIANGLE_INCLUDED_ANGLE_TOO_CLOSE =
        "error_geometry_triangle_included_angle_too_close"
    const val PARALLELOGRAM_SLANTED_SHORTER_THAN_HEIGHT =
        "error_geometry_parallelogram_slanted_shorter_than_height"
    const val RHOMBUS_ANGLE_THETA_RANGE =
        "error_geometry_rhombus_angle_theta_range"
    const val TRAPEZOID_LEG_ONE_SHORTER_THAN_HEIGHT =
        "error_geometry_trapezoid_leg_one_shorter_than_height"
    const val TRAPEZOID_LEG_TWO_SHORTER_THAN_HEIGHT =
        "error_geometry_trapezoid_leg_two_shorter_than_height"
    const val POLYGON_UNDEFINED_COTANGENT =
        "error_geometry_polygon_undefined_cotangent"
    const val POLYGON_DEGENERATE =
        "error_geometry_polygon_degenerate"
    const val POLYGON_MIN_SIDES =
        "error_geometry_polygon_min_sides"
    const val SHAPE_MUST_BE_POSITIVE =
        "error_geometry_shape_must_be_positive"
    const val BODY_TRIANGLE_INEQUALITY =
        "error_geometry_body_triangle_inequality"
    const val BODY_MUST_BE_POSITIVE =
        "error_geometry_body_must_be_positive"
}
