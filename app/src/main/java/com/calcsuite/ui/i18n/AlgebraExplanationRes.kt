package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import com.calcsuite.R
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Additive registry for algebra engine-prose keys.
 *
 * The older algebra explanation keys remain owned by [ExplanationRes]. This
 * registry contains only the new equation/ratio/random working carriers, so it
 * can evolve without editing the shared registry. [resolveId] checks both
 * owners explicitly and never performs a dynamic resource lookup.
 */
object AlgebraExplanationRes {
    val IDS: Map<String, Int> = mapOf(
        // Linear equations.
        "explain_algebra_equations_linear_step_identity_same" to R.string.explain_algebra_equations_linear_step_identity_same,
        "explain_algebra_equations_linear_step_identity_every" to R.string.explain_algebra_equations_linear_step_identity_every,
        "explain_algebra_equations_linear_step_contradiction_cancel" to R.string.explain_algebra_equations_linear_step_contradiction_cancel,
        "explain_algebra_equations_linear_step_contradiction_false" to R.string.explain_algebra_equations_linear_step_contradiction_false,
        "explain_algebra_equations_linear_check_identity" to R.string.explain_algebra_equations_linear_check_identity,
        "explain_algebra_equations_linear_check_contradiction" to R.string.explain_algebra_equations_linear_check_contradiction,
        "explain_algebra_equations_linear_check_rounded" to R.string.explain_algebra_equations_linear_check_rounded,

        // Quadratic equations and their linear fallback.
        "explain_algebra_equations_quadratic_step_standard_form" to R.string.explain_algebra_equations_quadratic_step_standard_form,
        "explain_algebra_equations_quadratic_step_coefficients" to R.string.explain_algebra_equations_quadratic_step_coefficients,
        "explain_algebra_equations_quadratic_step_discriminant" to R.string.explain_algebra_equations_quadratic_step_discriminant,
        "explain_algebra_equations_quadratic_step_two_real_roots" to R.string.explain_algebra_equations_quadratic_step_two_real_roots,
        "explain_algebra_equations_quadratic_step_real_formula" to R.string.explain_algebra_equations_quadratic_step_real_formula,
        "explain_algebra_equations_quadratic_step_real_values" to R.string.explain_algebra_equations_quadratic_step_real_values,
        "explain_algebra_equations_quadratic_step_double_root" to R.string.explain_algebra_equations_quadratic_step_double_root,
        "explain_algebra_equations_quadratic_step_double_value" to R.string.explain_algebra_equations_quadratic_step_double_value,
        "explain_algebra_equations_quadratic_step_no_real_root" to R.string.explain_algebra_equations_quadratic_step_no_real_root,
        "explain_algebra_equations_quadratic_step_complex_roots" to R.string.explain_algebra_equations_quadratic_step_complex_roots,
        "explain_algebra_equations_quadratic_note_double_root" to R.string.explain_algebra_equations_quadratic_note_double_root,
        "explain_algebra_equations_quadratic_note_complex_approximate" to R.string.explain_algebra_equations_quadratic_note_complex_approximate,
        "explain_algebra_equations_quadratic_note_real_approximate" to R.string.explain_algebra_equations_quadratic_note_real_approximate,
        "explain_algebra_equations_quadratic_check_real" to R.string.explain_algebra_equations_quadratic_check_real,
        "explain_algebra_equations_quadratic_check_no_real" to R.string.explain_algebra_equations_quadratic_check_no_real,
        "explain_algebra_equations_quadratic_linear_step_fallback" to R.string.explain_algebra_equations_quadratic_linear_step_fallback,
        "explain_algebra_equations_quadratic_linear_step_identity" to R.string.explain_algebra_equations_quadratic_linear_step_identity,
        "explain_algebra_equations_quadratic_linear_step_contradiction" to R.string.explain_algebra_equations_quadratic_linear_step_contradiction,
        "explain_algebra_equations_quadratic_linear_step_value" to R.string.explain_algebra_equations_quadratic_linear_step_value,
        "explain_algebra_equations_quadratic_linear_check_identity" to R.string.explain_algebra_equations_quadratic_linear_check_identity,
        "explain_algebra_equations_quadratic_linear_check_contradiction" to R.string.explain_algebra_equations_quadratic_linear_check_contradiction,
        "explain_algebra_equations_quadratic_linear_check_value" to R.string.explain_algebra_equations_quadratic_linear_check_value,
        "explain_algebra_equations_quadratic_linear_note_fallback" to R.string.explain_algebra_equations_quadratic_linear_note_fallback,

        // Two-equation systems.
        "explain_algebra_equations_system_step_equations" to R.string.explain_algebra_equations_system_step_equations,
        "explain_algebra_equations_system_step_coefficients" to R.string.explain_algebra_equations_system_step_coefficients,
        "explain_algebra_equations_system_step_coefficients_short" to R.string.explain_algebra_equations_system_step_coefficients_short,
        "explain_algebra_equations_system_step_determinant" to R.string.explain_algebra_equations_system_step_determinant,
        "explain_algebra_equations_system_step_determinant_zero" to R.string.explain_algebra_equations_system_step_determinant_zero,
        "explain_algebra_equations_system_step_same_line" to R.string.explain_algebra_equations_system_step_same_line,
        "explain_algebra_equations_system_step_contradiction" to R.string.explain_algebra_equations_system_step_contradiction,
        "explain_algebra_equations_system_step_unique" to R.string.explain_algebra_equations_system_step_unique,
        "explain_algebra_equations_system_step_x" to R.string.explain_algebra_equations_system_step_x,
        "explain_algebra_equations_system_step_y" to R.string.explain_algebra_equations_system_step_y,
        "explain_algebra_equations_system_check_agree" to R.string.explain_algebra_equations_system_check_agree,
        "explain_algebra_equations_system_check_rounded" to R.string.explain_algebra_equations_system_check_rounded,
        "explain_algebra_equations_system_step_substitution_unavailable" to R.string.explain_algebra_equations_system_step_substitution_unavailable,
        "explain_algebra_equations_system_note_substitution_unavailable" to R.string.explain_algebra_equations_system_note_substitution_unavailable,
        "explain_algebra_equations_system_step_solve_for_y_first" to R.string.explain_algebra_equations_system_step_solve_for_y_first,
        "explain_algebra_equations_system_step_solve_for_y_second" to R.string.explain_algebra_equations_system_step_solve_for_y_second,
        "explain_algebra_equations_system_step_substitute_first" to R.string.explain_algebra_equations_system_step_substitute_first,
        "explain_algebra_equations_system_step_substitute_second" to R.string.explain_algebra_equations_system_step_substitute_second,
        "explain_algebra_equations_system_step_substitution_degree" to R.string.explain_algebra_equations_system_step_substitution_degree,
        "explain_algebra_equations_system_note_substitution_degree" to R.string.explain_algebra_equations_system_note_substitution_degree,
        "explain_algebra_equations_system_step_result" to R.string.explain_algebra_equations_system_step_result,
        "explain_algebra_equations_system_step_no_cancel" to R.string.explain_algebra_equations_system_step_no_cancel,
        "explain_algebra_equations_system_step_multiply_first" to R.string.explain_algebra_equations_system_step_multiply_first,
        "explain_algebra_equations_system_step_subtract_second" to R.string.explain_algebra_equations_system_step_subtract_second,
        "explain_algebra_equations_system_step_subtract_not_one_unknown" to R.string.explain_algebra_equations_system_step_subtract_not_one_unknown,
        "explain_algebra_equations_system_note_use_substitution" to R.string.explain_algebra_equations_system_note_use_substitution,
        "explain_algebra_equations_system_step_subtract_first_from_second" to R.string.explain_algebra_equations_system_step_subtract_first_from_second,
        "explain_algebra_equations_system_step_leaves" to R.string.explain_algebra_equations_system_step_leaves,
        "explain_algebra_equations_system_step_comparison_unavailable" to R.string.explain_algebra_equations_system_step_comparison_unavailable,
        "explain_algebra_equations_system_step_comparison_first" to R.string.explain_algebra_equations_system_step_comparison_first,
        "explain_algebra_equations_system_step_comparison_second" to R.string.explain_algebra_equations_system_step_comparison_second,
        "explain_algebra_equations_system_step_equate" to R.string.explain_algebra_equations_system_step_equate,
        "explain_algebra_equations_system_step_quadratic_one" to R.string.explain_algebra_equations_system_step_quadratic_one,
        "explain_algebra_equations_system_step_quadratic_many" to R.string.explain_algebra_equations_system_step_quadratic_many,
        "explain_algebra_equations_system_step_linear" to R.string.explain_algebra_equations_system_step_linear,
        "explain_algebra_equations_system_step_constant_false" to R.string.explain_algebra_equations_system_step_constant_false,
        "explain_algebra_equations_system_step_everything_cancels" to R.string.explain_algebra_equations_system_step_everything_cancels,
        "explain_algebra_equations_system_step_no_real_root" to R.string.explain_algebra_equations_system_step_no_real_root,
        "explain_algebra_equations_system_note_no_real_root" to R.string.explain_algebra_equations_system_note_no_real_root,
        "explain_algebra_equations_system_step_y_undetermined" to R.string.explain_algebra_equations_system_step_y_undetermined,
        "explain_algebra_equations_system_note_y_free" to R.string.explain_algebra_equations_system_note_y_free,
        "explain_algebra_equations_system_step_solution_pair" to R.string.explain_algebra_equations_system_step_solution_pair,

        // Ratio working and result captions.
        "explain_algebra_ratio_simplify_step_decimals" to R.string.explain_algebra_ratio_simplify_step_decimals,
        "explain_algebra_ratio_scale_step_multiply" to R.string.explain_algebra_ratio_scale_step_multiply,
        "explain_algebra_ratio_scale_step_equivalent" to R.string.explain_algebra_ratio_scale_step_equivalent,
        "explain_algebra_ratio_split_step_sum" to R.string.explain_algebra_ratio_split_step_sum,
        "explain_algebra_ratio_split_step_share" to R.string.explain_algebra_ratio_split_step_share,
        "explain_algebra_ratio_split_step_round" to R.string.explain_algebra_ratio_split_step_round,
        "explain_algebra_ratio_split_step_shares" to R.string.explain_algebra_ratio_split_step_shares,
        "explain_algebra_ratio_unknown_step_ratio" to R.string.explain_algebra_ratio_unknown_step_ratio,
        "explain_algebra_ratio_unknown_step_unit" to R.string.explain_algebra_ratio_unknown_step_unit,
        "explain_algebra_ratio_unknown_step_term" to R.string.explain_algebra_ratio_unknown_step_term,
        "explain_algebra_ratio_unknown_verification" to R.string.explain_algebra_ratio_unknown_verification,
        "explain_algebra_ratio_combine_step_simplify" to R.string.explain_algebra_ratio_combine_step_simplify,
        "explain_algebra_ratio_combine_step_link" to R.string.explain_algebra_ratio_combine_step_link,
        "explain_algebra_ratio_combine_step_rescale" to R.string.explain_algebra_ratio_combine_step_rescale,
        "explain_algebra_ratio_combine_step_merge" to R.string.explain_algebra_ratio_combine_step_merge,
        "explain_algebra_ratio_combine_step_divisor" to R.string.explain_algebra_ratio_combine_step_divisor,
        "explain_algebra_ratio_combine_step_result" to R.string.explain_algebra_ratio_combine_step_result,
        "explain_algebra_ratio_compare_detail_less" to R.string.explain_algebra_ratio_compare_detail_less,
        "explain_algebra_ratio_compare_detail_equal" to R.string.explain_algebra_ratio_compare_detail_equal,
        "explain_algebra_ratio_compare_detail_greater" to R.string.explain_algebra_ratio_compare_detail_greater,
        "explain_algebra_ratio_compare_step_fractions" to R.string.explain_algebra_ratio_compare_step_fractions,
        "explain_algebra_ratio_compare_step_cross" to R.string.explain_algebra_ratio_compare_step_cross,
        "explain_algebra_ratio_compare_step_exact" to R.string.explain_algebra_ratio_compare_step_exact,

        // Random-generator notes.
        "explain_algebra_random_note_bounds_swapped" to R.string.explain_algebra_random_note_bounds_swapped,
        "explain_algebra_random_note_unique_pool_any" to R.string.explain_algebra_random_note_unique_pool_any,
        "explain_algebra_random_note_unique_pool_even" to R.string.explain_algebra_random_note_unique_pool_even,
        "explain_algebra_random_note_unique_pool_odd" to R.string.explain_algebra_random_note_unique_pool_odd,
        "explain_algebra_random_note_unique" to R.string.explain_algebra_random_note_unique,
        "explain_algebra_random_note_endpoints" to R.string.explain_algebra_random_note_endpoints,
        "explain_algebra_random_note_decimals" to R.string.explain_algebra_random_note_decimals,
        "explain_algebra_random_note_secure" to R.string.explain_algebra_random_note_secure,
        "explain_algebra_random_note_seeded" to R.string.explain_algebra_random_note_seeded,
        "explain_algebra_random_note_unseeded" to R.string.explain_algebra_random_note_unseeded,
    )

    val keys: Set<String> get() = IDS.keys

    /** Id owned by this additive registry only. */
    fun idFor(key: String): Int? = IDS[key]

    /** Resolve both the additive algebra keys and the pre-existing algebra keys. */
    fun resolveId(key: String): Int? = IDS[key] ?: ExplanationRes.idFor(key)
}

/** Resolve algebra engine prose while retaining the exact English fallback. */
@Composable
fun localizedAlgebraText(text: LocalizedText?, fallback: String?): String? =
    localizedText(text, fallback, AlgebraExplanationRes::resolveId, ExplanationRes::isPlural)

/** Non-null variant for one algebra engine sentence. */
@Composable
fun localizedAlgebraString(english: String, resolve: (String) -> LocalizedText?): String =
    localizedAlgebraText(resolve(english), null) ?: english

/** Indexed, per-item fallback for ordered algebra working/notes. */
@Composable
fun localizedAlgebraNotes(
    english: List<String>,
    resolve: (String) -> LocalizedText?,
): List<String> {
    val resolved = english.map { localizedAlgebraText(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}

/**
 * Resolve additive algebra step carriers before the shared ExplanationCards
 * seam. The shared resolver later leaves these already-localized strings as
 * fallbacks when their keys are intentionally absent from ExplanationRes.
 */
@Composable
fun withLocalizedAlgebraSteps(source: Explanation): Explanation {
    val l10n = source.l10n ?: return source
    val resolved = source.steps.indices.map { index ->
        localizedAlgebraText(l10n.steps.getOrNull(index), null)
    }
    return source.copy(steps = ExplanationFallback.mergeResolved(source.steps, resolved))
}
