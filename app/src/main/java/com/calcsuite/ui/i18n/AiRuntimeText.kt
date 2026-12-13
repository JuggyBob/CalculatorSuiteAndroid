package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.ai.tool.AiToolRegistry

private val API_KEY_MISSING = Regex("No API key has been entered for (.+)\\.")
private val MODEL_MISSING = Regex("No model has been entered for (.+)\\.")
private val MODEL_TOOL_UNKNOWN =
    Regex("The model chose a tool that does not exist: \"(.*)\"\\.")
private val PROVIDER_REPLY_UNREADABLE = Regex("The reply from (.+) could not be read\\.")
private val PROVIDER_REPLY_TRUNCATED =
    Regex("The reply from (.+) was cut short\\. Try a shorter problem\\.")
private val PROVIDER_REPLY_EMPTY = Regex("The reply from (.+) was empty\\.")
private val NO_CONNECTION = Regex("There is no connection to (.+)\\.")
private val CONNECTION_WORKS =
    Regex("The connection to (.+) works, and the model (.+) answered\\.")
private val TOOL_UNKNOWN = Regex("There is no mathematical tool called \"(.*)\"\\.")
private val ARGUMENT_REQUIRED = Regex("The (.+) needs a (.+)\\.")
private val ARGUMENT_TOO_LONG = Regex("The (.+) is too long\\.")
private val TOOL_NOT_READY = Regex("The (.+) is not ready yet\\.")
private val COEFFICIENT_NUMBER = Regex("The ([abc][12]) must be a number\\.")
private val VALUE_NOT_NUMBER = Regex("\"(.*)\" is not a number\\.")
private val VARIABLE_MISMATCH =
    Regex("The variable given was \"(.*)\", but the inequality is in (.+)\\.")

private val FIXED_MESSAGES: Map<String, Int> = mapOf(
    "That picture could not be opened." to R.string.ai_runtime_picture_open_failed,
    // 25-F19 removed the JPEG/PNG/WebP-only gate, so its message is never
    // emitted any more; the table entry was deleted with it (the orphan
    // resource ai_runtime_picture_type_unsupported is left in place).
    "That picture is too large to send." to R.string.ai_runtime_picture_too_large,
    "That picture is too large to send even after resizing." to
        R.string.ai_runtime_picture_too_large_resized,
    "That picture could not be decoded." to R.string.ai_runtime_picture_decode_failed,

    "The problem is not clear enough to be worked out." to
        R.string.ai_runtime_problem_ambiguous,
    "No Calculator Suite tool can work this problem out." to
        R.string.ai_runtime_problem_unsupported,
    "The problem was not read." to R.string.ai_runtime_problem_unread,
    "The model did not choose a tool." to R.string.ai_runtime_tool_not_chosen,
    "Tell the AI feature which provider, model and key to use first." to
        R.string.ai_runtime_configure_first,
    "The reply from the model could not be read." to
        R.string.ai_runtime_model_reply_unreadable,
    "The reply from the model did not say what to do." to
        R.string.ai_runtime_model_reply_no_action,

    "The provider reported an error." to R.string.ai_runtime_provider_error,
    "The API key was refused. Check the key and try again." to
        R.string.ai_runtime_api_key_refused,
    "The provider does not have that model. Check the model name." to
        R.string.ai_runtime_model_unavailable,
    "The quota is spent or the request was made too quickly. Try again later." to
        R.string.ai_runtime_quota_exhausted,
    "The image is too large for this provider." to R.string.ai_runtime_image_too_large,
    "The provider is having trouble." to R.string.ai_runtime_provider_trouble,
    "This model cannot read images. Choose a model that supports pictures." to
        R.string.ai_runtime_model_no_vision,
    "The provider rejected the request." to R.string.ai_runtime_request_rejected,
    "The provider did not answer in time." to R.string.ai_runtime_provider_timeout,
    "The provider could not be reached." to R.string.ai_runtime_provider_unreachable,

    "Enter the name of the model first." to R.string.ai_runtime_connection_model_required,
    "Enter the API key first." to R.string.ai_runtime_connection_key_required,
    "The provider accepted the request but sent nothing back." to
        R.string.ai_runtime_connection_empty,
    "The provider answered, so the key and the model both work." to
        R.string.ai_runtime_connection_works_generic,

    "The tool could not be run." to R.string.ai_runtime_tool_run_failed,
    "The first index must be a whole number." to R.string.ai_runtime_first_index_integer,
    "The last index must be a whole number." to R.string.ai_runtime_last_index_integer,
    "That equation cannot be solved here." to R.string.ai_runtime_equation_unsupported,
    "The answer does not satisfy the two equations. Check the coefficients." to
        R.string.ai_runtime_system_verification_failed,
    "That is a system of inequalities; use the plane picture for it." to
        R.string.ai_runtime_inequality_system_unsupported,
    "The first number must be a whole number." to R.string.ai_runtime_first_number_integer,
    "The second number must be a whole number." to R.string.ai_runtime_second_number_integer,
    "The number must be a whole number." to R.string.ai_runtime_number_integer,
    "n must be a whole number." to R.string.ai_runtime_n_integer,
    "r must be a whole number." to R.string.ai_runtime_r_integer,
    "The distance needs a second vector." to R.string.ai_runtime_distance_second_vector,
    "The angle needs a second vector." to R.string.ai_runtime_angle_second_vector,
    "Those vectors have no angle between them." to R.string.ai_runtime_vectors_no_angle,
    "The inner product needs a second vector." to
        R.string.ai_runtime_inner_product_second_vector,
    "The projection needs a second vector." to R.string.ai_runtime_projection_second_vector,
    "That vector cannot be projected on." to R.string.ai_runtime_vector_not_projectable,
    "The least-squares fit needs the points as x,y pairs." to
        R.string.ai_runtime_least_squares_pairs,
    "The fit could not be made." to R.string.ai_runtime_fit_failed,
    "The vector operation must be norm, distance, angle, inner_product, projection, gram_schmidt or least_squares." to
        R.string.ai_runtime_vector_operation_invalid,
    "The point is its real and imaginary parts, separated by a comma." to
        R.string.ai_runtime_complex_point_format,
    "The real part must be a number." to R.string.ai_runtime_complex_real_number,
    "The imaginary part must be a number." to R.string.ai_runtime_complex_imaginary_number,
    "The function could not be evaluated there." to
        R.string.ai_runtime_function_evaluation_failed,
    "The interval must be longer than nothing." to R.string.ai_runtime_interval_positive,
    "The series could not be built." to R.string.ai_runtime_fourier_series_failed,
    "The equation must be heat, wave, laplace or poisson." to
        R.string.ai_runtime_pde_equation_invalid,
    "The numbers were not acceptable." to R.string.ai_runtime_numbers_invalid,
    "A set is written as its two bounds separated by a comma." to
        R.string.ai_runtime_set_format,
    "The upper bound must not be below the lower one." to R.string.ai_runtime_bound_order,
    "A vector needs at least two numbers." to R.string.ai_runtime_vector_minimum,

    // 25-F37 (Info): static engine require() messages that reach the AI UI
    // through AiToolExecutor's exception catch, previously shown verbatim
    // in English in every locale. Dynamic/platform exception messages are
    // not tabled (they have no stable canonical form); those still fall
    // back to the English text.
    "the vectors must have the same length" to R.string.ai_runtime_vectors_same_length,
    "a matrix needs at least one row and one column" to R.string.ai_runtime_matrix_minimum,
    "the matrix dimensions are too large" to R.string.ai_runtime_matrix_too_large,
    "only a square matrix has a determinant" to R.string.ai_runtime_matrix_determinant_square,
    "only a square matrix has a characteristic polynomial" to
        R.string.ai_runtime_matrix_charpoly_square,
    "only a square matrix has eigenvalues" to R.string.ai_runtime_matrix_eigenvalues_square,
)

/**
 * Resolve canonical English AI runtime text at the screen boundary.
 *
 * The AI data layer, prompts, schemas and model output stay untouched. Known
 * app-authored failures and connection-test results use resources; provider,
 * engine or future messages that are not recognised remain byte-identical to
 * their English fallback.
 */
@Composable
fun localizedAiRuntimeMessage(message: String): String {
    val resource = FIXED_MESSAGES[message]
    if (resource != null) return stringResource(resource)

    VARIABLE_MISMATCH.matchEntire(message)?.let {
        return stringResource(
            R.string.ai_runtime_variable_mismatch,
            it.groupValues[1],
            it.groupValues[2],
        )
    }
    API_KEY_MISSING.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_api_key_missing, it.groupValues[1])
    }
    MODEL_MISSING.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_model_missing, it.groupValues[1])
    }
    MODEL_TOOL_UNKNOWN.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_model_tool_unknown, it.groupValues[1])
    }
    PROVIDER_REPLY_UNREADABLE.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_provider_reply_unreadable, it.groupValues[1])
    }
    PROVIDER_REPLY_TRUNCATED.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_provider_reply_truncated, it.groupValues[1])
    }
    PROVIDER_REPLY_EMPTY.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_provider_reply_empty, it.groupValues[1])
    }
    NO_CONNECTION.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_no_connection, it.groupValues[1])
    }
    CONNECTION_WORKS.matchEntire(message)?.let {
        return stringResource(
            R.string.ai_runtime_connection_works,
            it.groupValues[1],
            it.groupValues[2],
        )
    }
    TOOL_UNKNOWN.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_tool_unknown, it.groupValues[1])
    }
    ARGUMENT_REQUIRED.matchEntire(message)?.let { match ->
        val title = match.groupValues[1]
        val spec = AiToolRegistry.all.firstOrNull { it.title.lowercase() == title }
        if (spec != null) {
            return stringResource(
                R.string.ai_runtime_argument_required,
                AiUiText.toolTitle(spec).lowercase(),
                AiUiText.argumentLabel(match.groupValues[2]),
            )
        }
    }
    ARGUMENT_TOO_LONG.matchEntire(message)?.let {
        return stringResource(
            R.string.ai_runtime_argument_too_long,
            AiUiText.argumentLabel(it.groupValues[1]),
        )
    }
    TOOL_NOT_READY.matchEntire(message)?.let { match ->
        val spec = AiToolRegistry.all.firstOrNull {
            it.title.lowercase() == match.groupValues[1]
        }
        if (spec != null) {
            return stringResource(
                R.string.ai_runtime_tool_not_ready,
                AiUiText.toolTitle(spec).lowercase(),
            )
        }
    }
    COEFFICIENT_NUMBER.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_coefficient_number, it.groupValues[1])
    }
    VALUE_NOT_NUMBER.matchEntire(message)?.let {
        return stringResource(R.string.ai_runtime_value_not_number, it.groupValues[1])
    }

    return message
}
