package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Explicit, direct resource-id registry for inequality explanation prose,
 * resolved at the Compose seam. Kept separate from [ExplanationRes] and
 * [EngineExplanationRes] so the inequality keys stay in their own resource
 * file. Ids are referenced directly — never via `Resources.getIdentifier` —
 * so lint and the JVM parity test can see them.
 */
object InequalityExplanationRes {
    val IDS: Map<String, Int> = mapOf(
        // One-variable steps: opening and closing.
        "explain_inequality_step_absolute_opening" to R.string.explain_inequality_step_absolute_opening,
        "explain_inequality_step_empty_solution" to R.string.explain_inequality_step_empty_solution,
        "explain_inequality_step_solution_set" to R.string.explain_inequality_step_solution_set,
        "explain_inequality_step_union" to R.string.explain_inequality_step_union,
        "explain_inequality_step_intersect" to R.string.explain_inequality_step_intersect,
        // The seven inequality kinds.
        "explain_inequality_step_kind_rational" to R.string.explain_inequality_step_kind_rational,
        "explain_inequality_step_kind_constant" to R.string.explain_inequality_step_kind_constant,
        "explain_inequality_step_kind_linear" to R.string.explain_inequality_step_kind_linear,
        "explain_inequality_step_kind_quadratic" to R.string.explain_inequality_step_kind_quadratic,
        "explain_inequality_step_kind_cubic" to R.string.explain_inequality_step_kind_cubic,
        "explain_inequality_step_kind_quartic" to R.string.explain_inequality_step_kind_quartic,
        "explain_inequality_step_kind_polynomial" to R.string.explain_inequality_step_kind_polynomial,
        // Rearranging and the discriminant.
        "explain_inequality_step_move_to_one_side" to R.string.explain_inequality_step_move_to_one_side,
        "explain_inequality_step_already_f_zero" to R.string.explain_inequality_step_already_f_zero,
        "explain_inequality_step_quadratic_coefficients" to R.string.explain_inequality_step_quadratic_coefficients,
        "explain_inequality_step_discriminant" to R.string.explain_inequality_step_discriminant,
        "explain_inequality_step_delta_zero" to R.string.explain_inequality_step_delta_zero,
        "explain_inequality_step_repeated_root_sign" to R.string.explain_inequality_step_repeated_root_sign,
        "explain_inequality_step_delta_positive" to R.string.explain_inequality_step_delta_positive,
        "explain_inequality_step_sign_pattern_positive" to R.string.explain_inequality_step_sign_pattern_positive,
        "explain_inequality_step_sign_pattern_negative" to R.string.explain_inequality_step_sign_pattern_negative,
        "explain_inequality_step_delta_negative" to R.string.explain_inequality_step_delta_negative,
        "explain_inequality_step_everywhere_positive" to R.string.explain_inequality_step_everywhere_positive,
        "explain_inequality_step_everywhere_negative" to R.string.explain_inequality_step_everywhere_negative,
        "explain_inequality_step_no_zeros_no_poles" to R.string.explain_inequality_step_no_zeros_no_poles,
        "explain_inequality_step_test_zero_satisfies" to R.string.explain_inequality_step_test_zero_satisfies,
        "explain_inequality_step_test_zero_not_satisfies" to R.string.explain_inequality_step_test_zero_not_satisfies,
        "explain_inequality_step_every_value_solution" to R.string.explain_inequality_step_every_value_solution,
        "explain_inequality_step_no_value_solution" to R.string.explain_inequality_step_no_value_solution,
        // Zeros, poles and the sign chart.
        "explain_inequality_step_find_zeros" to R.string.explain_inequality_step_find_zeros,
        "explain_inequality_step_no_real_zeros" to R.string.explain_inequality_step_no_real_zeros,
        "explain_inequality_step_zeros_are" to R.string.explain_inequality_step_zeros_are,
        "explain_inequality_step_zeros_are_numeric" to R.string.explain_inequality_step_zeros_are_numeric,
        "explain_inequality_step_denominator_vanishes" to R.string.explain_inequality_step_denominator_vanishes,
        "explain_inequality_step_sign_each_interval" to R.string.explain_inequality_step_sign_each_interval,
        "explain_inequality_step_interval_satisfies_positive" to R.string.explain_inequality_step_interval_satisfies_positive,
        "explain_inequality_step_interval_satisfies_negative" to R.string.explain_inequality_step_interval_satisfies_negative,
        "explain_inequality_step_interval_satisfies_zero" to R.string.explain_inequality_step_interval_satisfies_zero,
        "explain_inequality_step_interval_not_satisfies_positive" to R.string.explain_inequality_step_interval_not_satisfies_positive,
        "explain_inequality_step_interval_not_satisfies_negative" to R.string.explain_inequality_step_interval_not_satisfies_negative,
        "explain_inequality_step_interval_not_satisfies_zero" to R.string.explain_inequality_step_interval_not_satisfies_zero,
        "explain_inequality_step_at_root_undefined" to R.string.explain_inequality_step_at_root_undefined,
        "explain_inequality_step_at_root_included" to R.string.explain_inequality_step_at_root_included,
        "explain_inequality_step_at_root_excluded_strict" to R.string.explain_inequality_step_at_root_excluded_strict,
        // Numeric scan fallback.
        "explain_inequality_step_non_polynomial_intro" to R.string.explain_inequality_step_non_polynomial_intro,
        "explain_inequality_step_scan_found_no_zeros" to R.string.explain_inequality_step_scan_found_no_zeros,
        "explain_inequality_step_scan_found_zeros" to R.string.explain_inequality_step_scan_found_zeros,
        "explain_inequality_step_scan_found_no_zeros_with_poles" to R.string.explain_inequality_step_scan_found_no_zeros_with_poles,
        "explain_inequality_step_scan_found_zeros_with_poles" to R.string.explain_inequality_step_scan_found_zeros_with_poles,
        "explain_inequality_step_scan_approximate" to R.string.explain_inequality_step_scan_approximate,
        "explain_inequality_step_scan_results_approximate" to R.string.explain_inequality_step_scan_results_approximate,
        // Domain and sign-chart notes.
        "explain_inequality_domain_excludes" to R.string.explain_inequality_domain_excludes,
        "explain_inequality_domain_scan_approximate" to R.string.explain_inequality_domain_scan_approximate,
        "explain_inequality_chart_note_denominator_zero" to R.string.explain_inequality_chart_note_denominator_zero,
        "explain_inequality_chart_note_undefined" to R.string.explain_inequality_chart_note_undefined,
        // Principles.
        "explain_inequality_principle_rational" to R.string.explain_inequality_principle_rational,
        "explain_inequality_principle_linear" to R.string.explain_inequality_principle_linear,
        "explain_inequality_principle_polynomial" to R.string.explain_inequality_principle_polynomial,
        "explain_inequality_principle_constant" to R.string.explain_inequality_principle_constant,
        "explain_inequality_principle_non_polynomial" to R.string.explain_inequality_principle_non_polynomial,
        "explain_inequality_principle_plane" to R.string.explain_inequality_principle_plane,
        // Two-variable steps.
        "explain_inequality_plane_step_system_one" to R.string.explain_inequality_plane_step_system_one,
        "explain_inequality_plane_step_system_many" to R.string.explain_inequality_plane_step_system_many,
        "explain_inequality_plane_step_rewrite" to R.string.explain_inequality_plane_step_rewrite,
        "explain_inequality_plane_step_boundary" to R.string.explain_inequality_plane_step_boundary,
        "explain_inequality_plane_step_test_point_on_side" to R.string.explain_inequality_plane_step_test_point_on_side,
        "explain_inequality_plane_step_test_point_off_side" to R.string.explain_inequality_plane_step_test_point_off_side,
        "explain_inequality_plane_step_shade" to R.string.explain_inequality_plane_step_shade,
        "explain_inequality_plane_step_no_overlap" to R.string.explain_inequality_plane_step_no_overlap,
        "explain_inequality_plane_step_vertices" to R.string.explain_inequality_plane_step_vertices,
        // Sign words.
        "explain_inequality_sign_positive" to R.string.explain_inequality_sign_positive,
        "explain_inequality_sign_negative" to R.string.explain_inequality_sign_negative,
        "explain_inequality_sign_zero" to R.string.explain_inequality_sign_zero,
        // Mode labels and hints.
        "explain_inequality_mode_single_label" to R.string.explain_inequality_mode_single_label,
        "explain_inequality_mode_single_hint" to R.string.explain_inequality_mode_single_hint,
        "explain_inequality_mode_compound_label" to R.string.explain_inequality_mode_compound_label,
        "explain_inequality_mode_compound_hint" to R.string.explain_inequality_mode_compound_hint,
        "explain_inequality_mode_system_label" to R.string.explain_inequality_mode_system_label,
        "explain_inequality_mode_system_hint" to R.string.explain_inequality_mode_system_hint,
        "explain_inequality_mode_two_vars_label" to R.string.explain_inequality_mode_two_vars_label,
        "explain_inequality_mode_two_vars_hint" to R.string.explain_inequality_mode_two_vars_hint,
    )

    val keys: Set<String> get() = IDS.keys

    fun idFor(key: String): Int? = IDS[key]
}

/** Resolve one localised value against its canonical English fallback. */
@Composable
fun localizedInequalityText(text: LocalizedText?, fallback: String?): String? {
    if (text == null) return fallback
    val id = InequalityExplanationRes.idFor(text.key) ?: return fallback
    val template = stringResource(id = id)
    return ExplanationFormat.format(template, text.args) ?: fallback
}

/** Non-null variant for one screen field. */
@Composable
fun localizedInequalityString(text: LocalizedText?, fallback: String): String =
    localizedInequalityText(text, fallback) ?: fallback

/** Indexed, per-item fallback for the engine's ordered step lists. */
@Composable
fun localizedInequalityNotes(
    english: List<String>,
    resolve: (String) -> LocalizedText?,
): List<String> {
    val resolved = english.map { localizedInequalityText(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}
