package com.calcsuite.ui.i18n

import com.calcsuite.R

/**
 * Engine error resource ids owned by the `calculus` category (including ode
 * and multivariable engines).
 *
 * This is the only registry file a calculus agent edits. Add one entry per
 * localized call site:
 *
 *     "error_calculus_<tool>_<code>" to R.string.error_calculus_<tool>_<code>
 *
 * then add `import com.calcsuite.R` above this object and append the matching
 * English `<string>` to `res/values/strings_errors_calculus.xml`.
 * [EngineErrorRes] merges every category automatically; nothing in the shared
 * facade needs to change.
 */
object EngineErrorResCalculus : EngineErrorCategoryRegistry {
    override val IDS: Map<String, Int> = mapOf(
        "error_calculus_guard_nested_too_deep" to R.string.error_calculus_guard_nested_too_deep,
        "error_calculus_parser_expression_too_long" to R.string.error_calculus_parser_expression_too_long,
        "error_calculus_parser_unexpected_text" to R.string.error_calculus_parser_unexpected_text,
        "error_calculus_parser_enter_expression" to R.string.error_calculus_parser_enter_expression,
        "error_calculus_limit_point_not_number" to R.string.error_calculus_limit_point_not_number,
        "error_calculus_limit_undetermined" to R.string.error_calculus_limit_undetermined,
        "error_calculus_series_last_index_below_first" to R.string.error_calculus_series_last_index_below_first,
        "error_calculus_series_geometric_last_index_too_large" to R.string.error_calculus_series_geometric_last_index_too_large,
        "error_calculus_series_geometric_not_representable" to R.string.error_calculus_series_geometric_not_representable,
        "error_calculus_taylor_centre_not_number" to R.string.error_calculus_taylor_centre_not_number,
        "error_calculus_taylor_order_not_whole" to R.string.error_calculus_taylor_order_not_whole,
        "error_calculus_taylor_order_out_of_range" to R.string.error_calculus_taylor_order_out_of_range,
        "error_calculus_taylor_not_defined_at" to R.string.error_calculus_taylor_not_defined_at,
        "error_calculus_taylor_differentiation_failed" to R.string.error_calculus_taylor_differentiation_failed,
        "error_calculus_series_lower_limit_not_whole" to R.string.error_calculus_series_lower_limit_not_whole,
        "error_calculus_series_upper_limit_not_whole" to R.string.error_calculus_series_upper_limit_not_whole,
        "error_calculus_series_upper_below_lower" to R.string.error_calculus_series_upper_below_lower,
        "error_calculus_summation_range_too_large" to R.string.error_calculus_summation_range_too_large,
        "error_calculus_summation_limits_too_large" to R.string.error_calculus_summation_limits_too_large,
        "error_calculus_summation_term_undefined" to R.string.error_calculus_summation_term_undefined,
        "error_calculus_summation_term_not_representable" to R.string.error_calculus_summation_term_not_representable,
        "error_calculus_summation_sum_not_representable" to R.string.error_calculus_summation_sum_not_representable,
        "error_calculus_product_range_too_large" to R.string.error_calculus_product_range_too_large,
        "error_calculus_product_limits_too_large" to R.string.error_calculus_product_limits_too_large,
        "error_calculus_product_factor_undefined" to R.string.error_calculus_product_factor_undefined,
        "error_calculus_product_factor_not_representable" to R.string.error_calculus_product_factor_not_representable,
        "error_calculus_product_not_representable" to R.string.error_calculus_product_not_representable,
        "error_calculus_derivative_needs_argument" to R.string.error_calculus_derivative_needs_argument,
        "error_calculus_derivative_no_symbolic" to R.string.error_calculus_derivative_no_symbolic,
        "error_calculus_derivative_not_defined_near" to R.string.error_calculus_derivative_not_defined_near,
        "error_calculus_derivative_numerical_not_representable" to R.string.error_calculus_derivative_numerical_not_representable,
        "error_calculus_integral_lower_not_number" to R.string.error_calculus_integral_lower_not_number,
        "error_calculus_integral_upper_not_number" to R.string.error_calculus_integral_upper_not_number,
        "error_calculus_integral_singularity" to R.string.error_calculus_integral_singularity,
        "error_calculus_integral_not_representable" to R.string.error_calculus_integral_not_representable,
        "error_calculus_equation_interval_start_not_number" to R.string.error_calculus_equation_interval_start_not_number,
        "error_calculus_equation_interval_end_not_number" to R.string.error_calculus_equation_interval_end_not_number,
        "error_calculus_equation_interval_not_increasing" to R.string.error_calculus_equation_interval_not_increasing,
        "error_calculus_extrema_scan_failed" to R.string.error_calculus_extrema_scan_failed,
        "error_calculus_ode_initial_x_not_number" to R.string.error_calculus_ode_initial_x_not_number,
        "error_calculus_ode_initial_y_not_number" to R.string.error_calculus_ode_initial_y_not_number,
        "error_calculus_ode_steps_not_whole" to R.string.error_calculus_ode_steps_not_whole,
        "error_calculus_ode_step_not_number" to R.string.error_calculus_ode_step_not_number,
        "error_calculus_ode_steps_out_of_range" to R.string.error_calculus_ode_steps_out_of_range,
        "error_calculus_ode_step_not_positive" to R.string.error_calculus_ode_step_not_positive,
        "error_calculus_ode_rhs_undefined" to R.string.error_calculus_ode_rhs_undefined,
        "error_calculus_ode_left_region" to R.string.error_calculus_ode_left_region,
        "error_calculus_ode_numerical_not_representable" to R.string.error_calculus_ode_numerical_not_representable,
        "error_calculus_multi_field_component_mismatch" to R.string.error_calculus_multi_field_component_mismatch,
        "error_calculus_multi_curl_needs_three_dims" to R.string.error_calculus_multi_curl_needs_three_dims,
        "error_calculus_multi_derivative_failed" to R.string.error_calculus_multi_derivative_failed,
        "error_calculus_multi_direction_size" to R.string.error_calculus_multi_direction_size,
        "error_calculus_multi_direction_zero" to R.string.error_calculus_multi_direction_zero,
        "error_calculus_multi_gradient_eval_failed" to R.string.error_calculus_multi_gradient_eval_failed,
        "error_calculus_multi_critical_needs_two_vars" to R.string.error_calculus_multi_critical_needs_two_vars,
        "error_calculus_multi_integral_budget" to R.string.error_calculus_multi_integral_budget,
        "error_calculus_multi_double_integral_bounds" to R.string.error_calculus_multi_double_integral_bounds,
        "error_calculus_multi_double_integral_region" to R.string.error_calculus_multi_double_integral_region,
        "error_calculus_multi_triple_integral_bounds" to R.string.error_calculus_multi_triple_integral_bounds,
        "error_calculus_multi_triple_integral_box" to R.string.error_calculus_multi_triple_integral_box,
        "error_calculus_multi_line_integral_curve" to R.string.error_calculus_multi_line_integral_curve,
        "error_calculus_multi_line_curve_diff_failed" to R.string.error_calculus_multi_line_curve_diff_failed,
        "error_calculus_multi_line_integral_curve_eval" to R.string.error_calculus_multi_line_integral_curve_eval,
        "error_calculus_multi_name_variable" to R.string.error_calculus_multi_name_variable,
        "error_calculus_multi_give_direction" to R.string.error_calculus_multi_give_direction,
        "error_calculus_multi_give_components" to R.string.error_calculus_multi_give_components,
        "error_calculus_multi_give_field_components" to R.string.error_calculus_multi_give_field_components,
        "error_calculus_multi_give_region" to R.string.error_calculus_multi_give_region,
        "error_calculus_multi_give_two_bounds" to R.string.error_calculus_multi_give_two_bounds,
        "error_calculus_multi_give_three_bounds" to R.string.error_calculus_multi_give_three_bounds,
        "error_calculus_multi_give_curve" to R.string.error_calculus_multi_give_curve,
        "error_calculus_multi_second_variable_unknown" to R.string.error_calculus_multi_second_variable_unknown,
        "error_calculus_ode_enter_equation" to R.string.error_calculus_ode_enter_equation,
        "error_calculus_ode_equation_too_long" to R.string.error_calculus_ode_equation_too_long,
        "error_calculus_complex_no_value_at_point" to R.string.error_calculus_complex_no_value_at_point,
        "error_calculus_complex_contour_integral_failed" to R.string.error_calculus_complex_contour_integral_failed,
        "error_calculus_ode_needs_initial_value" to R.string.error_calculus_ode_needs_initial_value,
        "error_calculus_ode_numerical_step_not_positive" to R.string.error_calculus_ode_numerical_step_not_positive,
        "error_calculus_ode_interval_not_increasing" to R.string.error_calculus_ode_interval_not_increasing,
        "error_calculus_ode_too_many_steps" to R.string.error_calculus_ode_too_many_steps,
        "error_calculus_pde_initial_unreadable" to R.string.error_calculus_pde_initial_unreadable,
        "error_calculus_pde_numbers_unacceptable_1d" to R.string.error_calculus_pde_numbers_unacceptable_1d,
        "error_calculus_pde_boundary_unreadable" to R.string.error_calculus_pde_boundary_unreadable,
        "error_calculus_pde_numbers_unacceptable_2d" to R.string.error_calculus_pde_numbers_unacceptable_2d,
        "error_calculus_pde_unstable_scheme" to R.string.error_calculus_pde_unstable_scheme,
    )

    override val keys: Set<String> get() = IDS.keys

    override fun idFor(key: String): Int? = IDS[key]
}
