package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.ai.AiProvider
import com.calcsuite.ai.tool.AiToolOutcome
import com.calcsuite.ai.tool.AiToolSpec

/**
 * Resource-backed display text for the AI feature.
 *
 * [AiToolSpec]/[AiArgument] data, [AiToolOutcome] and [AiProvider] stay pure
 * Kotlin and canonical: tool ids, argument names, model prompts and tool
 * schemas are untouched, and the JVM tests keep reading the English values.
 * This bridge resolves the current locale's string at the four UI seams that
 * show that canonical text. An unknown id, name or key falls back to the
 * canonical English value carried by the data itself.
 */
object AiUiText {

    private val TOOL_TITLES: Map<String, Int> = mapOf(
        "calculus.derivative" to R.string.ai_tool_title_derivative,
        "calculus.integral" to R.string.ai_tool_title_integral,
        "calculus.limit" to R.string.ai_tool_title_limit,
        "calculus.summation" to R.string.ai_tool_title_summation,
        "calculus.taylor" to R.string.ai_tool_title_taylor_series,
        "calculus.series" to R.string.ai_tool_title_series_convergence,
        "calculus.roots" to R.string.ai_tool_title_roots,
        "calculus.extrema" to R.string.ai_tool_title_extrema,
        "calculus.ode" to R.string.ai_tool_title_differential_equation,
        "calculus.partial" to R.string.ai_tool_title_partial_derivative,
        "algebra.linear" to R.string.ai_tool_title_linear_equation,
        "algebra.quadratic" to R.string.ai_tool_title_quadratic_equation,
        "algebra.system" to R.string.ai_tool_title_two_equations_two_unknowns,
        "algebra.inequality" to R.string.ai_tool_title_inequality,
        "algebra.gcf" to R.string.ai_tool_title_highest_common_factor,
        "algebra.lcm" to R.string.ai_tool_title_lowest_common_multiple,
        "algebra.prime" to R.string.ai_tool_title_prime_factorisation,
        "algebra.combinatorics" to R.string.ai_tool_title_combinations_and_permutations,
        "advanced.linear_algebra" to R.string.ai_tool_title_vectors_and_matrices,
        "advanced.measure" to R.string.ai_tool_title_measure_of_a_set,
        "advanced.complex" to R.string.ai_tool_title_complex_numbers,
        "advanced.fourier" to R.string.ai_tool_title_fourier_series,
        "advanced.pde" to R.string.ai_tool_title_partial_differential_equation,
    )

    /** The argument name is also the model's key, so the map key stays exact. */
    private val ARGUMENT_LABELS: Map<String, Int> = mapOf(
        "expression" to R.string.ai_arg_expression,
        "variable" to R.string.ai_arg_variable,
        "lowerBound" to R.string.ai_arg_lower_bound,
        "upperBound" to R.string.ai_arg_upper_bound,
        "point" to R.string.ai_arg_point,
        "from" to R.string.ai_arg_from,
        "to" to R.string.ai_arg_to,
        "firstTerm" to R.string.ai_arg_first_term,
        "lastTerm" to R.string.ai_arg_last_term,
        "centre" to R.string.ai_arg_centre,
        "order" to R.string.ai_arg_order,
        "equation" to R.string.ai_arg_equation,
        "initialPoint" to R.string.ai_arg_initial_point,
        "initialValue" to R.string.ai_arg_initial_value,
        "secondVariable" to R.string.ai_arg_second_variable,
        "a1" to R.string.ai_arg_a1,
        "b1" to R.string.ai_arg_b1,
        "c1" to R.string.ai_arg_c1,
        "a2" to R.string.ai_arg_a2,
        "b2" to R.string.ai_arg_b2,
        "c2" to R.string.ai_arg_c2,
        "inequality" to R.string.ai_arg_inequality,
        "first" to R.string.ai_arg_first,
        "second" to R.string.ai_arg_second,
        "number" to R.string.ai_arg_number,
        "n" to R.string.ai_arg_n,
        "r" to R.string.ai_arg_r,
        "operation" to R.string.ai_arg_operation,
        "firstVector" to R.string.ai_arg_first_vector,
        "secondVector" to R.string.ai_arg_second_vector,
        "firstSet" to R.string.ai_arg_first_set,
        "secondSet" to R.string.ai_arg_second_set,
        "initial" to R.string.ai_arg_initial,
        "boundary" to R.string.ai_arg_boundary,
        "length" to R.string.ai_arg_length,
    )

    /** Eight distinct notes; the three hosted-model providers share one key. */
    private val VISION_NOTES: Map<String, Int> = mapOf(
        "openai" to R.string.ai_vision_note_openai,
        "anthropic" to R.string.ai_vision_note_anthropic,
        "gemini" to R.string.ai_vision_note_gemini,
        "openrouter" to R.string.ai_vision_note_hosted_many,
        "deepseek" to R.string.ai_vision_note_deepseek,
        "groq" to R.string.ai_vision_note_groq,
        "mistral" to R.string.ai_vision_note_mistral,
        "xai" to R.string.ai_vision_note_xai,
        "together" to R.string.ai_vision_note_hosted_many,
        "fireworks" to R.string.ai_vision_note_hosted_many,
    )

    /** The 13 fixed engine-produced labels carried by [AiToolOutcome]. */
    private val OUTCOME_LABELS: Map<String, Int> = mapOf(
        "ai_method_symbolic_differentiation" to R.string.ai_method_symbolic_differentiation,
        "ai_fallback_no_roots_in_interval" to R.string.ai_fallback_no_roots_in_interval,
        "ai_method_found_by_sampling" to R.string.ai_method_found_by_sampling,
        "ai_fallback_no_stationary_points" to R.string.ai_fallback_no_stationary_points,
        "ai_fallback_equation_solved" to R.string.ai_fallback_equation_solved,
        "ai_method_solved_numerically" to R.string.ai_method_solved_numerically,
        "ai_fallback_no_roots" to R.string.ai_fallback_no_roots,
        "ai_method_cramers_rule" to R.string.ai_method_cramers_rule,
        "ai_method_angle_between_vectors" to R.string.ai_method_angle_between_vectors,
        "ai_method_fourier_numerical" to R.string.ai_method_fourier_numerical,
        "ai_fallback_field_computed" to R.string.ai_fallback_field_computed,
        "ai_method_field_numerical" to R.string.ai_method_field_numerical,
        "ai_fallback_no_solution" to R.string.ai_fallback_no_solution,
    )

    /** The localized title of a tool, falling back to its canonical English title. */
    @Composable
    fun toolTitle(spec: AiToolSpec): String {
        val resId = TOOL_TITLES[spec.id] ?: return spec.title
        return stringResource(resId)
    }

    /**
     * The localized label of an argument. [name] is the model-facing key and is
     * also the fallback label, so the schema is never changed by this bridge.
     */
    @Composable
    fun argumentLabel(name: String): String {
        val resId = ARGUMENT_LABELS[name] ?: return name
        return stringResource(resId)
    }

    /** The localized vision note of a provider, with its English note as fallback. */
    @Composable
    fun visionNote(provider: AiProvider): String {
        val resId = VISION_NOTES[provider.id] ?: return provider.visionNote
        return stringResource(resId)
    }

    /** A fixed outcome headline or method label, with the inline English value as fallback. */
    @Composable
    fun outcomeText(key: String?, fallback: String): String {
        if (key == null) return fallback
        val resId: Int = OUTCOME_LABELS[key] ?: return fallback
        return stringResource(resId)
    }
}
