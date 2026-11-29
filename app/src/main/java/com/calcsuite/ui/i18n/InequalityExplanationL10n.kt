package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Pure, category-localised carrier for the inequality engine's step-by-step
 * prose. The engine stays pure Kotlin and keeps its canonical English strings
 * byte-identical (the JVM tests assert substrings of them); this mapper only
 * recognises those strings and returns stable resource keys with already
 * extracted positional arguments. A null result means "keep the English
 * item" at the Compose seam.
 *
 * The split between prose and notation follows the rest of the app: whole
 * equations, intervals, root lists, symbols and numbers are passed as opaque
 * `%1$s` / `%2$d` arguments, so a translation never has to parse mathematics.
 * Words that cannot be an argument — the seven inequality kinds, the sign
 * words inside a row and the two verdicts — have their own resources.
 */
object InequalityExplanationL10n {

    private fun lt(key: String, vararg args: Any): LocalizedText = LocalizedText(key, args.toList())

    /** Exact, argument-free English values. */
    private val STATIC: Map<String, String> = mapOf(
        // One-variable steps and chart/domain notes.
        "The expression contains an absolute value, so it is split into the cases that " +
            "an absolute value creates, and the answer is where they overlap." to
            "explain_inequality_step_absolute_opening",
        "No value satisfies every condition, so the solution set is empty." to
            "explain_inequality_step_empty_solution",
        "Take the union with the previous set: a value qualifies if either part is satisfied." to
            "explain_inequality_step_union",
        "Intersect with the previous set: a value qualifies only if every part is satisfied." to
            "explain_inequality_step_intersect",
        "The sign does not change at a repeated root: the quadratic keeps the sign of its " +
            "leading coefficient on both sides of it." to "explain_inequality_step_repeated_root_sign",
        "Δ > 0, so the quadratic crosses the axis twice: it has two distinct real roots, " +
            "x = (−b ± √Δ) ÷ 2a." to "explain_inequality_step_delta_positive",
        "Δ < 0, so the quadratic never crosses the axis: it has no real roots." to
            "explain_inequality_step_delta_negative",
        "There are no real zeros, so f never passes through zero." to
            "explain_inequality_step_no_real_zeros",
        "This inequality uses a function that cannot be rearranged into a polynomial, " +
            "so it is solved by scanning the number line." to
            "explain_inequality_step_non_polynomial_intro",
        "Scanning for where f changes sign found no zeros." to
            "explain_inequality_step_scan_found_no_zeros",
        "A scan can miss zeros that fall between two sample points, so the critical points " +
            "below are approximate." to "explain_inequality_step_scan_approximate",
        "These results come from a numerical scan, so the critical points are approximate." to
            "explain_inequality_step_scan_results_approximate",
        "The domain was found by scanning, so it is approximate." to
            "explain_inequality_domain_scan_approximate",
        "the denominator is zero here, so this point is excluded" to
            "explain_inequality_chart_note_denominator_zero",
        "the expression is undefined here, so this point is excluded" to
            "explain_inequality_chart_note_undefined",
        // Two-variable steps.
        "Shade the required side of every boundary and keep the region where all of them overlap." to
            "explain_inequality_plane_step_shade",
        "The shaded sides do not overlap anywhere, so the system has no solution." to
            "explain_inequality_plane_step_no_overlap",
        // Principles.
        "A rational expression changes sign only where its numerator is zero or its denominator " +
            "is zero. Those points split the number line into intervals, and on each interval the " +
            "sign is fixed. Testing one point per interval therefore settles the whole inequality." to
            "explain_inequality_principle_rational",
        "A linear expression changes sign exactly once, at its single zero. That zero splits the " +
            "number line into two intervals with opposite signs, so testing one point on each side " +
            "settles it." to "explain_inequality_principle_linear",
        "A polynomial changes sign only at its real zeros. Those zeros split the number line into " +
            "intervals, and because the sign is continuous it cannot change inside an interval — so " +
            "testing one point per interval settles the whole inequality. A zero is included only " +
            "when the comparison allows equality." to "explain_inequality_principle_polynomial",
        "The expression does not depend on the variable, so either every value satisfies the " +
            "inequality or none does." to "explain_inequality_principle_constant",
        "The expression is not a polynomial, so it is solved by scanning the number line for the " +
            "points where it is zero or undefined and testing the sign between them. The result " +
            "is approximate." to "explain_inequality_principle_non_polynomial",
        "Each linear inequality is one side of a line, and the solution of the system is where all " +
            "those sides overlap. Testing one point on each side of a line tells you which side to " +
            "shade, and the overlapping region is the set of points that satisfy every inequality " +
            "at once." to "explain_inequality_principle_plane",
        // Sign words and mode labels/hints.
        "positive" to "explain_inequality_sign_positive",
        "negative" to "explain_inequality_sign_negative",
        "zero" to "explain_inequality_sign_zero",
        "Single" to "explain_inequality_mode_single_label",
        "One inequality in one variable, for example 2x + 3 < 11" to
            "explain_inequality_mode_single_hint",
        "Compound" to "explain_inequality_mode_compound_label",
        "One chain, for example -2 < 3x + 1 <= 10" to
            "explain_inequality_mode_compound_hint",
        "System" to "explain_inequality_mode_system_label",
        "Several inequalities, one in each field, all of which must hold" to
            "explain_inequality_mode_system_hint",
        "Two vars" to "explain_inequality_mode_two_vars_label",
        "Linear inequalities in x and y, for example y > 2x - 1" to
            "explain_inequality_mode_two_vars_hint",
    )

    private val KIND_KEYS: Map<String, String> = mapOf(
        "rational inequality" to "explain_inequality_step_kind_rational",
        "constant inequality" to "explain_inequality_step_kind_constant",
        "linear inequality" to "explain_inequality_step_kind_linear",
        "quadratic inequality" to "explain_inequality_step_kind_quadratic",
        "cubic inequality" to "explain_inequality_step_kind_cubic",
        "quartic inequality" to "explain_inequality_step_kind_quartic",
    )

    /**
     * Templated English values. Each pattern is anchored with `matchEntire`, so
     * an unknown or reflowed sentence is never partially matched: it falls
     * back to the canonical English item instead.
     */
    private val PATTERNS: List<Pair<Regex, (MatchResult) -> LocalizedText?>> = listOf(
        Regex("""^The solution set is (.+)\.$""") to { m -> lt("explain_inequality_step_solution_set", m.groupValues[1]) },

        Regex("""^This is a polynomial inequality of degree (\d+) in (.+)\.$""") to { m ->
            lt("explain_inequality_step_kind_polynomial", m.groupValues[1].toInt(), m.groupValues[2])
        },
        Regex("""^This is a (.+) in (.+)\.$""") to { m ->
            KIND_KEYS[m.groupValues[1]]?.let { lt(it, m.groupValues[2]) }
        },

        Regex("""^Move everything to one side: (.+)\.$""") to { m ->
            lt("explain_inequality_step_move_to_one_side", m.groupValues[1])
        },
        Regex("""^The inequality is already of the form (.+)\.$""") to { m ->
            lt("explain_inequality_step_already_f_zero", m.groupValues[1])
        },
        Regex("""^f\(([^)]+)\) is the quadratic (.+), so a = (.+), b = (.+) and c = (.+)\.$""") to { m ->
            lt(
                "explain_inequality_step_quadratic_coefficients",
                m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4], m.groupValues[5],
            )
        },
        Regex("""^Its discriminant is (.+)\.$""") to { m ->
            lt("explain_inequality_step_discriminant", m.groupValues[1])
        },
        Regex("""^Δ = 0, so the quadratic touches the axis at one point: it has one repeated root, (.+)\.$""") to { m ->
            lt("explain_inequality_step_delta_zero", m.groupValues[1])
        },
        Regex("""^The sign changes at each of them, and because the leading coefficient is (.+), the quadratic is (positive|negative) outside the two roots and (positive|negative) between them\.$""") to { m ->
            // The two words are opposites; the one outside the roots names the variant.
            lt("explain_inequality_step_sign_pattern_${m.groupValues[2]}", m.groupValues[1])
        },
        Regex("""^The sign is the sign of the leading coefficient everywhere, so the quadratic is (positive|negative) for every value of (.+)\.$""") to { m ->
            lt("explain_inequality_step_everywhere_${m.groupValues[1]}", m.groupValues[2])
        },
        Regex("""^f\(([^)]+)\) has no zeros and no poles, so its sign is the same everywhere\.$""") to { m ->
            lt("explain_inequality_step_no_zeros_no_poles", m.groupValues[1])
        },
        Regex("""^Testing ([A-Za-z]\w*) = 0 gives f = (.+), which (satisfies|does not satisfy) the inequality\.$""") to { m ->
            val key = if (m.groupValues[3] == "satisfies") {
                "explain_inequality_step_test_zero_satisfies"
            } else {
                "explain_inequality_step_test_zero_not_satisfies"
            }
            lt(key, m.groupValues[1], m.groupValues[2])
        },
        Regex("""^So (every|no) value of (.+) is a solution\.$""") to { m ->
            val key = if (m.groupValues[1] == "every") {
                "explain_inequality_step_every_value_solution"
            } else {
                "explain_inequality_step_no_value_solution"
            }
            lt(key, m.groupValues[2])
        },
        Regex("""^Find where (.+)\.$""") to { m -> lt("explain_inequality_step_find_zeros", m.groupValues[1]) },
        Regex("""^The zeros are (.+) \((\d+) of them found numerically\)\.$""") to { m ->
            lt("explain_inequality_step_zeros_are_numeric", m.groupValues[1], m.groupValues[2].toInt())
        },
        Regex("""^The zeros are (.+)\.$""") to { m -> lt("explain_inequality_step_zeros_are", m.groupValues[1]) },
        Regex("""^The denominator vanishes at (.+), so those points are not in the domain and are always excluded\.$""") to { m ->
            lt("explain_inequality_step_denominator_vanishes", m.groupValues[1])
        },
        Regex("""^The sign of (.+) on each interval decides the answer\.$""") to { m ->
            lt("explain_inequality_step_sign_each_interval", m.groupValues[1])
        },
        Regex("""^On (.+), f = (.+) → (positive|negative|zero) — (satisfies|does not satisfy) the inequality\.$""") to { m ->
            val verdict = if (m.groupValues[4] == "satisfies") "satisfies" else "not_satisfies"
            lt("explain_inequality_step_interval_${verdict}_${m.groupValues[3]}", m.groupValues[1], m.groupValues[2])
        },
        Regex("""^At ([A-Za-z]\w*) = (.+) the expression is undefined, so it is excluded\.$""") to { m ->
            lt("explain_inequality_step_at_root_undefined", m.groupValues[1], m.groupValues[2])
        },
        Regex("""^At ([A-Za-z]\w*) = (.+), f = 0, so the point is included\.$""") to { m ->
            lt("explain_inequality_step_at_root_included", m.groupValues[1], m.groupValues[2])
        },
        Regex("""^At ([A-Za-z]\w*) = (.+), f = 0, so the point is excluded by the strict comparison\.$""") to { m ->
            lt("explain_inequality_step_at_root_excluded_strict", m.groupValues[1], m.groupValues[2])
        },
        Regex("""^Scanning for where f changes sign found (\d+) zero\(s\) and (\d+) point\(s\) where f is undefined\.$""") to { m ->
            lt("explain_inequality_step_scan_found_zeros_with_poles", m.groupValues[1].toInt(), m.groupValues[2].toInt())
        },
        Regex("""^Scanning for where f changes sign found no zeros and (\d+) point\(s\) where f is undefined\.$""") to { m ->
            lt("explain_inequality_step_scan_found_no_zeros_with_poles", m.groupValues[1].toInt())
        },
        Regex("""^Scanning for where f changes sign found (\d+) zero\(s\)\.$""") to { m ->
            lt("explain_inequality_step_scan_found_zeros", m.groupValues[1].toInt())
        },
        Regex("""^The domain excludes (.+), where the denominator is zero\.$""") to { m ->
            lt("explain_inequality_domain_excludes", m.groupValues[1])
        },
        Regex("""^This is a system of (\d+) linear (?:inequality|inequalitys|inequalities) in (.+) and (.+)\.$""") to { m ->
            if (m.groupValues[1] == "1") {
                lt("explain_inequality_plane_step_system_one", m.groupValues[2], m.groupValues[3])
            } else {
                lt("explain_inequality_plane_step_system_many", m.groupValues[1].toInt(), m.groupValues[2], m.groupValues[3])
            }
        },
        Regex("""^Rewrite “(.+)” as (.+)\.$""") to { m ->
            lt("explain_inequality_plane_step_rewrite", m.groupValues[1], m.groupValues[2])
        },
        Regex("""^Its boundary is the line (.+)\.$""") to { m ->
            lt("explain_inequality_plane_step_boundary", m.groupValues[1])
        },
        Regex("""^The feasible region has the corner points (.+)\.$""") to { m ->
            lt("explain_inequality_plane_step_vertices", m.groupValues[1])
        },
        Regex("""^Test the point \(0, 0\): the left side is (.+), which is (.+)$""") to { m ->
            val key = if (m.groupValues[2] == "on the required side, so that side is shaded.") {
                "explain_inequality_plane_step_test_point_on_side"
            } else {
                "explain_inequality_plane_step_test_point_off_side"
            }
            lt(key, m.groupValues[1])
        },
    )

    /** Resolve one canonical English value, or null to keep the English item. */
    fun text(english: String): LocalizedText? {
        STATIC[english]?.let { return lt(it) }
        for ((regex, build) in PATTERNS) {
            // A pattern can recognise the shape but reject the value (an
            // unknown kind, for instance). Keep looking in that case.
            regex.matchEntire(english)?.let { build(it) }?.let { return it }
        }
        return null
    }

    fun texts(english: List<String>): List<LocalizedText?> = english.map(::text)

    // Named seams used by the screen; all share the one mapping table so a
    // sentence cannot be localised differently depending on where it appears.
    fun step(english: String): LocalizedText? = text(english)
    fun planeStep(english: String): LocalizedText? = text(english)
    fun principle(english: String): LocalizedText? = text(english)
    fun domainNote(english: String): LocalizedText? = text(english)
    fun chartNote(english: String): LocalizedText? = text(english)
    fun sign(english: String): LocalizedText? = text(english)
    fun modeLabel(english: String): LocalizedText? = text(english)
    fun modeHint(english: String): LocalizedText? = text(english)
}
