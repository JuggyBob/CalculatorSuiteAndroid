package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R

/**
 * Pure English-label → resource-id registry for the quantity / unavailable
 * labels emitted by the geometry engines. The engines stay pure Kotlin and
 * keep the canonical English strings (tests and history rely on them); this
 * mapping is applied only at the geometry screen seam.
 *
 * Labels containing the literal word `unit` are templates with `%1$s`: the
 * screen resolves them with the user's unit string. `°`, `count`, `π`, `√`
 * and all other symbols/notation stay verbatim in the resource.
 */
object GeometryQuantityLabels {
    private val IDS: Map<String, Int> = mapOf(
        // 2D shapes (32 distinct)
        "Perimeter (unit)" to R.string.tools_misc_quantity_perimeter,
        "Diagonal (unit)" to R.string.tools_misc_quantity_diagonal,
        "Side lengths (unit)" to R.string.tools_misc_quantity_side_lengths,
        "Angles (°)" to R.string.tools_misc_quantity_angles_deg,
        "Semi-perimeter (unit)" to R.string.tools_misc_quantity_semi_perimeter,
        "Angle A (opposite a) (°)" to R.string.tools_misc_quantity_angle_a_opposite_a,
        "Angle B (opposite b) (°)" to R.string.tools_misc_quantity_angle_b_opposite_b,
        "Angle C (opposite c) (°)" to R.string.tools_misc_quantity_angle_c_opposite_c,
        "Third side c (unit)" to R.string.tools_misc_quantity_third_side_c,
        "Height (unit)" to R.string.tools_misc_quantity_height,
        "Inradius (unit)" to R.string.tools_misc_quantity_inradius,
        "Circumradius (unit)" to R.string.tools_misc_quantity_circumradius,
        "Acute angle (°)" to R.string.tools_misc_quantity_acute_angle,
        "Obtuse angle (°)" to R.string.tools_misc_quantity_obtuse_angle,
        "Diagonals (unit)" to R.string.tools_misc_quantity_diagonals,
        "Side (unit)" to R.string.tools_misc_quantity_side,
        "Angle at diagonal p vertices (°)" to R.string.tools_misc_quantity_angle_at_diag_p_vertices,
        "Angle at diagonal q vertices (°)" to R.string.tools_misc_quantity_angle_at_diag_q_vertices,
        "Diagonal across θ vertices (unit)" to R.string.tools_misc_quantity_diag_across_theta_vertices,
        "Diagonal across other vertices (unit)" to R.string.tools_misc_quantity_diag_across_other_vertices,
        "Obtuse angle (180° − θ) (°)" to R.string.tools_misc_quantity_obtuse_angle_180_minus_theta,
        "Midline (unit)" to R.string.tools_misc_quantity_midline,
        "Circumference (unit)" to R.string.tools_misc_quantity_circumference,
        "Radius (unit)" to R.string.tools_misc_quantity_radius,
        "Diameter (unit)" to R.string.tools_misc_quantity_diameter,
        "Arc length (unit)" to R.string.tools_misc_quantity_arc_length,
        "Perimeter (Ramanujan) (unit)" to R.string.tools_misc_quantity_perimeter_ramanujan,
        "Eccentricity" to R.string.tools_misc_quantity_eccentricity,
        "Apothem (unit)" to R.string.tools_misc_quantity_apothem,
        "Interior angle (°)" to R.string.tools_misc_quantity_interior_angle,
        "Exterior angle (°)" to R.string.tools_misc_quantity_exterior_angle,
        "Diagonals (count)" to R.string.tools_misc_quantity_diagonals_count,
        // 3D bodies (14 distinct; "Height (unit)" is shared with 2D shapes)
        "Total surface area (unit²)" to R.string.tools_misc_quantity_total_surface_area,
        "Lateral surface area (unit²)" to R.string.tools_misc_quantity_lateral_surface_area,
        "Face diagonal (unit)" to R.string.tools_misc_quantity_face_diagonal,
        "Space diagonal (unit)" to R.string.tools_misc_quantity_space_diagonal,
        "Base area (unit²)" to R.string.tools_misc_quantity_base_area,
        "Surface area (unit²)" to R.string.tools_misc_quantity_surface_area,
        "Great-circle circumference (unit)" to R.string.tools_misc_quantity_great_circle_circumference,
        "Curved surface area (unit²)" to R.string.tools_misc_quantity_curved_surface_area,
        "Slant height (unit)" to R.string.tools_misc_quantity_slant_height,
        "Apex angle (°)" to R.string.tools_misc_quantity_apex_angle,
        "Lateral edge (unit)" to R.string.tools_misc_quantity_lateral_edge,
        "Face area (unit²)" to R.string.tools_misc_quantity_face_area,
        "Base perimeter (unit)" to R.string.tools_misc_quantity_base_perimeter,
        "Slant heights (unit)" to R.string.tools_misc_quantity_slant_heights,
    )

    fun idFor(english: String): Int? = IDS[english]

    /** True when the English label uses the `unit` placeholder (a `%1$s` template). */
    fun takesUnit(english: String): Boolean = english.contains("unit")

    val keys: Set<String> get() = IDS.keys
}

/** Resolve a result label, keeping the canonical English label as fallback. */
@Composable
fun localizedGeometryQuantity(english: String, unitLabel: String): String {
    val id = GeometryQuantityLabels.idFor(english) ?: return english.replace("unit", unitLabel)
    return if (GeometryQuantityLabels.takesUnit(english)) {
        stringResource(id, unitLabel)
    } else {
        stringResource(id)
    }
}
