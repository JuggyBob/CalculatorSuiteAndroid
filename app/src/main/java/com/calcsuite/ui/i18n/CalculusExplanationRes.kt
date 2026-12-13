package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import com.calcsuite.R
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Category-local registry for runtime Calculus prose. It deliberately does
 * not feed the shared ExplanationRes/EngineExplanationRes maps: the keys live
 * in strings_explain_calculus_engine.xml and are resolved only at Calculus
 * render seams. Existing CalculusExplanationL10n keys still fall back to the
 * shared registry, so the two additive layers compose without a facade edit.
 */
object CalculusExplanationRes {
    val IDS: Map<String, Int> = mapOf(
        "explain_calculus_method_definite" to R.string.explain_calculus_method_definite,
        "explain_calculus_method_definite_simpson" to R.string.explain_calculus_method_definite_simpson,
        "explain_calculus_method_definite_simpson_unconverged" to R.string.explain_calculus_method_definite_simpson_unconverged,
        "explain_calculus_method_indefinite_not_elementary" to R.string.explain_calculus_method_indefinite_not_elementary,
        "explain_calculus_method_limit_direct" to R.string.explain_calculus_method_limit_direct,
        "explain_calculus_method_limit_numeric_both" to R.string.explain_calculus_method_limit_numeric_both,
        "explain_calculus_method_limit_numeric_right" to R.string.explain_calculus_method_limit_numeric_right,
        "explain_calculus_method_limit_numeric_left" to R.string.explain_calculus_method_limit_numeric_left,
        "explain_calculus_method_limit_numeric_infinity" to R.string.explain_calculus_method_limit_numeric_infinity,
        "explain_calculus_limit_value_does_not_exist" to R.string.explain_calculus_limit_value_does_not_exist,

        "explain_calculus_work_integral_equal_limits" to R.string.explain_calculus_work_integral_equal_limits,
        "explain_calculus_work_integral_definite_range" to R.string.explain_calculus_work_integral_definite_range,
        "explain_calculus_work_integral_adaptive_simpson" to R.string.explain_calculus_work_integral_adaptive_simpson,
        "explain_calculus_work_integral_refinement_limit" to R.string.explain_calculus_work_integral_refinement_limit,
        "explain_calculus_work_integral_refinement_met" to R.string.explain_calculus_work_integral_refinement_met,
        "explain_calculus_work_integral_result_approx" to R.string.explain_calculus_work_integral_result_approx,
        "explain_calculus_work_integral_antiderivative_relation" to R.string.explain_calculus_work_integral_antiderivative_relation,
        "explain_calculus_work_integral_differentiate_check" to R.string.explain_calculus_work_integral_differentiate_check,
        "explain_calculus_work_integral_indefinite_range" to R.string.explain_calculus_work_integral_indefinite_range,
        "explain_calculus_work_integral_no_elementary" to R.string.explain_calculus_work_integral_no_elementary,
        "explain_calculus_work_integral_use_definite" to R.string.explain_calculus_work_integral_use_definite,

        "explain_calculus_work_limit_continuous" to R.string.explain_calculus_work_limit_continuous,
        "explain_calculus_work_limit_numeric_both" to R.string.explain_calculus_work_limit_numeric_both,
        "explain_calculus_work_limit_numeric_right" to R.string.explain_calculus_work_limit_numeric_right,
        "explain_calculus_work_limit_numeric_left" to R.string.explain_calculus_work_limit_numeric_left,
        "explain_calculus_work_limit_numeric_scales" to R.string.explain_calculus_work_limit_numeric_scales,
        "explain_calculus_work_limit_result" to R.string.explain_calculus_work_limit_result,
        "explain_calculus_work_limit_result_does_not_exist" to R.string.explain_calculus_work_limit_result_does_not_exist,
        "explain_calculus_work_limit_infinity_sample" to R.string.explain_calculus_work_limit_infinity_sample,
        "explain_calculus_work_limit_infinity_scales" to R.string.explain_calculus_work_limit_infinity_scales,

        "explain_calculus_work_series_range" to R.string.explain_calculus_work_series_range,
        "explain_calculus_work_series_p_rule" to R.string.explain_calculus_work_series_p_rule,
        "explain_calculus_work_series_sampled_terms" to R.string.explain_calculus_work_series_sampled_terms,
        "explain_calculus_work_series_necessary_condition" to R.string.explain_calculus_work_series_necessary_condition,
        "explain_calculus_work_series_partial_sum" to R.string.explain_calculus_work_series_partial_sum,
        "explain_calculus_work_series_terms_unreadable" to R.string.explain_calculus_work_series_terms_unreadable,
        "explain_calculus_work_series_geometric_range" to R.string.explain_calculus_work_series_geometric_range,
        "explain_calculus_work_series_geometric_rule" to R.string.explain_calculus_work_series_geometric_rule,
        "explain_calculus_work_series_ratio_test_diverges" to R.string.explain_calculus_work_series_ratio_test_diverges,
        "explain_calculus_work_series_exact_sum" to R.string.explain_calculus_work_series_exact_sum,

        "explain_calculus_work_taylor_expansion" to R.string.explain_calculus_work_taylor_expansion,
        "explain_calculus_work_taylor_constant" to R.string.explain_calculus_work_taylor_constant,
        "explain_calculus_work_taylor_coefficient" to R.string.explain_calculus_work_taylor_coefficient,
        "explain_calculus_work_taylor_derivative_undefined" to R.string.explain_calculus_work_taylor_derivative_undefined,

        "explain_calculus_work_sum_evaluated" to R.string.explain_calculus_work_sum_evaluated,
        "explain_calculus_work_sum_exact" to R.string.explain_calculus_work_sum_exact,
        "explain_calculus_work_sum_numerical" to R.string.explain_calculus_work_sum_numerical,
        "explain_calculus_work_product_range" to R.string.explain_calculus_work_product_range,
        "explain_calculus_work_product_evaluated" to R.string.explain_calculus_work_product_evaluated,

        "explain_calculus_work_roots_scanned" to R.string.explain_calculus_work_roots_scanned,
        "explain_calculus_work_roots_bisection" to R.string.explain_calculus_work_roots_bisection,
        "explain_calculus_work_roots_none" to R.string.explain_calculus_work_roots_none,
        "explain_calculus_work_roots_found" to R.string.explain_calculus_work_roots_found,
        "explain_calculus_work_roots_verified" to R.string.explain_calculus_work_roots_verified,
        "explain_calculus_work_roots_tangent" to R.string.explain_calculus_work_roots_tangent,
        "explain_calculus_work_roots_none_resolution" to R.string.explain_calculus_work_roots_none_resolution,
        "explain_calculus_work_roots_zero_segment" to R.string.explain_calculus_work_roots_zero_segment,
        "explain_calculus_work_series_convergence_unknown" to R.string.explain_calculus_work_series_convergence_unknown,

        "explain_calculus_work_extrema_derivative" to R.string.explain_calculus_work_extrema_derivative,
        "explain_calculus_work_extrema_stationary_condition" to R.string.explain_calculus_work_extrema_stationary_condition,
        "explain_calculus_work_extrema_second_derivative" to R.string.explain_calculus_work_extrema_second_derivative,
        "explain_calculus_work_extrema_classification_detail" to R.string.explain_calculus_work_extrema_classification_detail,
        "explain_calculus_work_extrema_none" to R.string.explain_calculus_work_extrema_none,
        "explain_calculus_work_extrema_endpoints_tested" to R.string.explain_calculus_work_extrema_endpoints_tested,
        "explain_calculus_work_extrema_found_endpoints" to R.string.explain_calculus_work_extrema_found_endpoints,
        "explain_calculus_work_extrema_found" to R.string.explain_calculus_work_extrema_found,

        "explain_calculus_singularity_regular" to R.string.explain_calculus_singularity_regular,
        "explain_calculus_singularity_removable" to R.string.explain_calculus_singularity_removable,
        "explain_calculus_singularity_simple_pole" to R.string.explain_calculus_singularity_simple_pole,
        "explain_calculus_singularity_pole" to R.string.explain_calculus_singularity_pole,
        "explain_calculus_singularity_essential" to R.string.explain_calculus_singularity_essential,
        "explain_calculus_singularity_unknown" to R.string.explain_calculus_singularity_unknown,

        "explain_calculus_pde_kind_heat_short" to R.string.explain_calculus_pde_kind_heat_short,
        "explain_calculus_pde_kind_wave_short" to R.string.explain_calculus_pde_kind_wave_short,
        "explain_calculus_pde_kind_laplace_short" to R.string.explain_calculus_pde_kind_laplace_short,
        "explain_calculus_pde_kind_poisson_short" to R.string.explain_calculus_pde_kind_poisson_short,
        "explain_calculus_pde_kind_heat_description" to R.string.explain_calculus_pde_kind_heat_description,
        "explain_calculus_pde_kind_wave_description" to R.string.explain_calculus_pde_kind_wave_description,
        "explain_calculus_pde_kind_laplace_description" to R.string.explain_calculus_pde_kind_laplace_description,
        "explain_calculus_pde_kind_poisson_description" to R.string.explain_calculus_pde_kind_poisson_description,

        "explain_calculus_pde_class_elliptic_label" to R.string.explain_calculus_pde_class_elliptic_label,
        "explain_calculus_pde_class_parabolic_label" to R.string.explain_calculus_pde_class_parabolic_label,
        "explain_calculus_pde_class_hyperbolic_label" to R.string.explain_calculus_pde_class_hyperbolic_label,
        "explain_calculus_pde_class_unknown_label" to R.string.explain_calculus_pde_class_unknown_label,
        "explain_calculus_pde_class_elliptic_meaning" to R.string.explain_calculus_pde_class_elliptic_meaning,
        "explain_calculus_pde_class_parabolic_meaning" to R.string.explain_calculus_pde_class_parabolic_meaning,
        "explain_calculus_pde_class_hyperbolic_meaning" to R.string.explain_calculus_pde_class_hyperbolic_meaning,
        "explain_calculus_pde_class_unknown_meaning" to R.string.explain_calculus_pde_class_unknown_meaning,

        "explain_calculus_pde_method_heat" to R.string.explain_calculus_pde_method_heat,
        "explain_calculus_pde_method_wave" to R.string.explain_calculus_pde_method_wave,
        "explain_calculus_pde_method_relaxation" to R.string.explain_calculus_pde_method_relaxation,

        "explain_calculus_pde_step_space_grid" to R.string.explain_calculus_pde_step_space_grid,
        "explain_calculus_pde_step_time_grid" to R.string.explain_calculus_pde_step_time_grid,
        "explain_calculus_pde_step_heat_update_intro" to R.string.explain_calculus_pde_step_heat_update_intro,
        "explain_calculus_pde_step_heat_update_formula" to R.string.explain_calculus_pde_step_heat_update_formula,
        "explain_calculus_pde_step_heat_r" to R.string.explain_calculus_pde_step_heat_r,
        "explain_calculus_pde_step_wave_update_intro" to R.string.explain_calculus_pde_step_wave_update_intro,
        "explain_calculus_pde_step_wave_update_formula" to R.string.explain_calculus_pde_step_wave_update_formula,
        "explain_calculus_pde_step_wave_s" to R.string.explain_calculus_pde_step_wave_s,
        "explain_calculus_pde_step_stability_holds" to R.string.explain_calculus_pde_step_stability_holds,
        "explain_calculus_pde_step_stability_fails" to R.string.explain_calculus_pde_step_stability_fails,
        "explain_calculus_pde_step_wave_rest" to R.string.explain_calculus_pde_step_wave_rest,
        "explain_calculus_pde_step_wave_velocity" to R.string.explain_calculus_pde_step_wave_velocity,
        "explain_calculus_pde_step_boundary" to R.string.explain_calculus_pde_step_boundary,
        "explain_calculus_pde_step_approximation" to R.string.explain_calculus_pde_step_approximation,

        "explain_calculus_pde_step_square_grid" to R.string.explain_calculus_pde_step_square_grid,
        "explain_calculus_pde_step_average_laplace" to R.string.explain_calculus_pde_step_average_laplace,
        "explain_calculus_pde_step_average_poisson" to R.string.explain_calculus_pde_step_average_poisson,
        "explain_calculus_pde_step_relaxation" to R.string.explain_calculus_pde_step_relaxation,
        "explain_calculus_pde_step_steady_approximation" to R.string.explain_calculus_pde_step_steady_approximation,
    )

    val keys: Set<String> get() = IDS.keys

    fun idFor(key: String): Int? = IDS[key]
}

/** Resolve a Calculus carrier, falling back to the existing shared registry. */
@Composable
fun localizedCalculusText(text: LocalizedText?, fallback: String?): String? =
    localizedText(
        text,
        fallback,
        { CalculusExplanationRes.idFor(it) ?: ExplanationRes.idFor(it) },
        { ExplanationRes.isPlural(it) },
    )

/** Non-null variant for one screen field. */
@Composable
fun localizedCalculusString(text: LocalizedText?, fallback: String): String =
    localizedCalculusText(text, fallback) ?: fallback

/** Indexed, per-item English fallback for ordered runtime prose. */
@Composable
fun localizedCalculusNotes(
    english: List<String>,
    resolve: (String) -> LocalizedText?,
): List<String> {
    val resolved = english.map { localizedCalculusText(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}

/**
 * Calculus-specific Explanation resolver. New runtime keys use the category
 * registry; established explanation keys continue to use ExplanationRes.
 */
@Composable
fun localizedCalculusExplanation(source: Explanation): Explanation {
    val l10n = source.l10n ?: return source

    val meanings = source.symbols.map { it.second }
    val resolvedMeanings = mutableListOf<String?>()
    for (i in meanings.indices) {
        resolvedMeanings.add(localizedCalculusText(l10n.symbols.getOrNull(i), null))
    }
    val localizedMeanings = ExplanationFallback.mergeResolved(meanings, resolvedMeanings)
    val symbols = source.symbols.mapIndexed { i, pair -> pair.first to localizedMeanings[i] }

    val resolvedConditions = mutableListOf<String?>()
    for (i in source.conditions.indices) {
        resolvedConditions.add(localizedCalculusText(l10n.conditions.getOrNull(i), null))
    }
    val conditions = ExplanationFallback.mergeResolved(source.conditions, resolvedConditions)

    val resolvedSteps = mutableListOf<String?>()
    for (i in source.steps.indices) {
        resolvedSteps.add(localizedCalculusText(l10n.steps.getOrNull(i), null))
    }
    val steps = ExplanationFallback.mergeResolved(source.steps, resolvedSteps)

    return source.copy(
        definition = localizedCalculusText(l10n.definition, source.definition),
        formula = localizedCalculusText(l10n.formula, source.formula),
        symbols = symbols,
        conditions = conditions,
        method = localizedCalculusText(l10n.method, source.method),
        steps = steps,
        interpretation = localizedCalculusText(l10n.interpretation, source.interpretation),
        verification = localizedCalculusText(l10n.verification, source.verification),
        limitations = localizedCalculusText(l10n.limitations, source.limitations),
    )
}
