package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure engine-prose → resource-key mapping for one category. The English
 * literals stay in the engines; this file only carries stable keys and
 * already-formatted positional arguments. A null result keeps the English
 * item at the Compose seam.
 */
object GeometryExplanationProse {
    /**
     * The five prose step templates emitted by [com.calcsuite.engine.geometry.ShapeEngine].
     * Every other engine step is a notation-only formula (symbols, values, units),
     * so [stepText] returns null for it and the English item is kept at the seam.
     * The matched groups are already-formatted values/formula tails, passed as
     * positional arguments; no computation happens in the resource.
     */
    private val STEP_PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^Perimeter = a \+ b \+ c ≈ (.+?), so s ≈ (.+)$""") to { LocalizedText("""explain_geometry_shape_triangle_two_sides_step_perimeter""", listOf(it.groupValues[1], it.groupValues[2])) },
        Regex("""^Angle at the p-diagonal vertices = (.+)$""") to { LocalizedText("""explain_geometry_shape_rhombus_diagonals_step_angle_p""", listOf(it.groupValues[1])) },
        Regex("""^Angle at the q-diagonal vertices = (.+)$""") to { LocalizedText("""explain_geometry_shape_rhombus_diagonals_step_angle_q""", listOf(it.groupValues[1])) },
        Regex("""^Diagonal across the θ vertices = (.+)$""") to { LocalizedText("""explain_geometry_shape_rhombus_side_angle_step_long_diagonal""", listOf(it.groupValues[1])) },
        Regex("""^Diagonal across the other vertices = (.+)$""") to { LocalizedText("""explain_geometry_shape_rhombus_side_angle_step_short_diagonal""", listOf(it.groupValues[1])) },
    )

    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText>> = listOf(
        Regex("""^The\ angle\ follows\ from\ sin\ θ\ =\ height\ /\ slanted\ side\ =\ (.+?)/(.+?)\ ≈\ (.+?)°\ \(the\ display\ is\ rounded\)\.$""") to { LocalizedText("""explain_geometry_shape_parallelogram_validation_angle""", listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3])) },
        Regex("""^C\ =\ (.+?)°\ is\ the\ angle\ between\ sides\ a\ and\ b\.$""") to { LocalizedText("""explain_geometry_shape_triangle_two_sides_validation_angle""", listOf(it.groupValues[1])) },
    )

    fun text(english: String): LocalizedText? {
        for ((regex, build) in PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return when (english) {
            """The diagonal s√2 is irrational; the displayed value is rounded.""" -> LocalizedText("""explain_geometry_shape_square_validation_0""")
            """The diagonal √(w² + h²) is rational only for special widths and heights; the displayed value is rounded.""" -> LocalizedText("""explain_geometry_shape_rectangle_validation_0""")
            """A base and a height fix the area only: infinitely many triangles share them, so the side lengths, perimeter and angles are not determined.""" -> LocalizedText("""explain_geometry_shape_triangle_base_height_validation_0""")
            """The law of cosines is evaluated with inverse trigonometry, so the angles are approximate to about 15 significant digits.""" -> LocalizedText("""explain_geometry_shape_triangle_three_sides_validation_0""")
            """The third side follows from the law of cosines; the angles are approximate to about 15 significant digits.""" -> LocalizedText("""explain_geometry_shape_triangle_two_sides_validation_precision""")
            """All values except the perimeter involve √3 and are rounded; the circumradius is exactly twice the inradius (√3/3 = 2 × √3/6).""" -> LocalizedText("""explain_geometry_shape_equilateral_triangle_validation_0""")
            """The slanted side is needed for the perimeter and angles only; the area uses base and height alone.""" -> LocalizedText("""explain_geometry_shape_parallelogram_validation_side""")
            """The diagonals depend on which way the slanted side leans, which the inputs do not fix.""" -> LocalizedText("""explain_geometry_shape_parallelogram_validation_diagonals""")
            """A rhombus with diagonals p and q has side √((p/2)² + (q/2)²); the diagonals bisect each other at a right angle.""" -> LocalizedText("""explain_geometry_shape_rhombus_diagonals_validation_0""")
            """The angles are approximate to about 15 significant digits.""" -> LocalizedText("""explain_geometry_shape_rhombus_diagonals_validation_1""")
            """The two diagonals satisfy p² + q² = 4a² for the given side a.""" -> LocalizedText("""explain_geometry_shape_rhombus_side_angle_validation_0""")
            """Values involving sin θ, cos θ and square roots are rounded.""" -> LocalizedText("""explain_geometry_shape_rhombus_side_angle_validation_1""")
            """Bases and height fix the area; provide both legs to obtain the perimeter.""" -> LocalizedText("""explain_geometry_shape_trapezoid_validation_both_legs""")
            """Both legs are required for the perimeter; only one was given.""" -> LocalizedText("""explain_geometry_shape_trapezoid_validation_one_leg""")
            """The legs do not affect the area, and the height does not follow from the legs alone.""" -> LocalizedText("""explain_geometry_shape_trapezoid_validation_area""")
            """π is used at 34-digit precision; displayed values are rounded.""" -> LocalizedText("""explain_geometry_common_validation_pi""")
            """The perimeter of a semicircle includes the straight diameter edge (arc + 2r = r(π + 2)).""" -> LocalizedText("""explain_geometry_shape_semicircle_validation_0""")
            """Semi-axis a was smaller than b; the axes were used exactly as entered (the ellipse is the same shape, rotated).""" -> LocalizedText("""explain_geometry_shape_ellipse_validation_axes""")
            """The polygon is assumed regular (all sides and angles equal); trigonometric values are computed at 34-digit precision and displayed rounded.""" -> LocalizedText("""explain_geometry_shape_polygon_validation_0""")
            """The diagonals involve √2 and √3; the displayed values are rounded.""" -> LocalizedText("""explain_geometry_body_cube_validation_0""")
            """The space diagonal √(a² + b² + c²) is shown rounded.""" -> LocalizedText("""explain_geometry_body_rectangular_prism_validation_0""")
            """Total surface area includes the flat circular base (3πr²).""" -> LocalizedText("""explain_geometry_body_hemisphere_validation_0""")
            """A right circular cylinder is assumed: the axis is perpendicular to the circular bases.""" -> LocalizedText("""explain_geometry_body_cylinder_validation_0""")
            """A right circular cone is assumed; the apex angle is the full opening angle at the tip and is approximate to about 15 significant digits.""" -> LocalizedText("""explain_geometry_body_cone_validation_0""")
            """A regular right square pyramid is assumed: the apex sits vertically above the centre of the square base and all four triangular faces are congruent.""" -> LocalizedText("""explain_geometry_body_square_pyramid_validation_0""")
            """A right prism is assumed: the three rectangular side faces rise perpendicular to an equilateral base of side a.""" -> LocalizedText("""explain_geometry_body_triangular_prism_validation_0""")
            """A regular tetrahedron is assumed: all four faces are equilateral triangles of side a and the apex lies above the centroid of the base.""" -> LocalizedText("""explain_geometry_body_tetrahedron_validation_0""")
            """The height is the perpendicular distance from the apex to the plane of the base; the volume does not depend on where the apex sits above the base.""" -> LocalizedText("""explain_geometry_body_triangular_pyramid_validation_height""")
            """The lateral faces are not determined by the base sides and the height alone — the horizontal position of the apex is needed as well.""" -> LocalizedText("""explain_geometry_body_triangular_pyramid_validation_faces""")
            else -> null
        }
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)

    /** Resolve a prose step; notation-only steps deliberately stay untranslated. */
    fun stepText(english: String): LocalizedText? {
        for ((regex, build) in STEP_PATTERNS) {
            regex.matchEntire(english)?.let { return build(it) }
        }
        return null
    }
}
