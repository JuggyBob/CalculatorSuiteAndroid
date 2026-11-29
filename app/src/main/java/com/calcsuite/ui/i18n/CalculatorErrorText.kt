package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import com.calcsuite.R
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Explicit id registry for calculator expression errors. Kept separate from
 * `EngineErrorRes` so the nine-category engine-error registry and its JVM
 * parity tests stay untouched; ids are referenced directly (never via
 * `getIdentifier`) so lint can see them.
 */
object CalculatorErrorRes {
    val IDS: Map<String, Int> = mapOf(
        EngineErrorKeysCalculator.PARSE_MALFORMED_NUMBER to R.string.error_calc_parse_malformed_number,
        EngineErrorKeysCalculator.PARSE_EXPONENT_TOO_LARGE to R.string.error_calc_parse_exponent_too_large,
        EngineErrorKeysCalculator.PARSE_UNEXPECTED_CHARACTER to R.string.error_calc_parse_unexpected_character,
        EngineErrorKeysCalculator.PARSE_NESTING_TOO_DEEP to R.string.error_calc_parse_nesting_too_deep,
        EngineErrorKeysCalculator.PARSE_EXPECTED to R.string.error_calc_parse_expected,
        EngineErrorKeysCalculator.PARSE_EMPTY to R.string.error_calc_parse_empty,
        EngineErrorKeysCalculator.PARSE_UNEXPECTED to R.string.error_calc_parse_unexpected,
        EngineErrorKeysCalculator.PARSE_UNKNOWN_FUNCTION to R.string.error_calc_parse_unknown_function,
        EngineErrorKeysCalculator.PARSE_WRONG_ARITY to R.string.error_calc_parse_wrong_arity,
        EngineErrorKeysCalculator.PARSE_REQUIRES_PARENTHESES to R.string.error_calc_parse_requires_parentheses,
        EngineErrorKeysCalculator.PARSE_MISSING_ARGUMENT to R.string.error_calc_parse_missing_argument,
        EngineErrorKeysCalculator.PARSE_UNKNOWN_NAME to R.string.error_calc_parse_unknown_name,

        EngineErrorKeysCalculator.EVAL_REMAINDER_ZERO to R.string.error_calc_eval_remainder_zero,
        EngineErrorKeysCalculator.EVAL_DIVISION_BY_ZERO to R.string.error_calc_eval_division_by_zero,
        EngineErrorKeysCalculator.EVAL_EXPONENT_TOO_LARGE to R.string.error_calc_eval_exponent_too_large,
        EngineErrorKeysCalculator.EVAL_ZERO_TO_ZERO to R.string.error_calc_eval_zero_to_zero,
        EngineErrorKeysCalculator.EVAL_ZERO_NEGATIVE_POWER to R.string.error_calc_eval_zero_negative_power,
        EngineErrorKeysCalculator.EVAL_NEGATIVE_NONINTEGER_POWER to R.string.error_calc_eval_negative_noninteger_power,
        EngineErrorKeysCalculator.EVAL_POWER_NOT_REPRESENTABLE to R.string.error_calc_eval_power_not_representable,
        EngineErrorKeysCalculator.EVAL_FACTORIAL_INTEGER to R.string.error_calc_eval_factorial_integer,
        EngineErrorKeysCalculator.EVAL_FACTORIAL_NONNEGATIVE to R.string.error_calc_eval_factorial_nonnegative,
        EngineErrorKeysCalculator.EVAL_FACTORIAL_TOO_LARGE to R.string.error_calc_eval_factorial_too_large,
        EngineErrorKeysCalculator.EVAL_TAN_UNDEFINED to R.string.error_calc_eval_tan_undefined,
        EngineErrorKeysCalculator.EVAL_CSC_UNDEFINED to R.string.error_calc_eval_csc_undefined,
        EngineErrorKeysCalculator.EVAL_SEC_UNDEFINED to R.string.error_calc_eval_sec_undefined,
        EngineErrorKeysCalculator.EVAL_COT_UNDEFINED to R.string.error_calc_eval_cot_undefined,
        EngineErrorKeysCalculator.EVAL_ASIN_RANGE to R.string.error_calc_eval_asin_range,
        EngineErrorKeysCalculator.EVAL_ACOS_RANGE to R.string.error_calc_eval_acos_range,
        EngineErrorKeysCalculator.EVAL_ATANH_RANGE to R.string.error_calc_eval_atanh_range,
        EngineErrorKeysCalculator.EVAL_ACOSH_RANGE to R.string.error_calc_eval_acosh_range,
        EngineErrorKeysCalculator.EVAL_LN_POSITIVE to R.string.error_calc_eval_ln_positive,
        EngineErrorKeysCalculator.EVAL_LOG_POSITIVE to R.string.error_calc_eval_log_positive,
        EngineErrorKeysCalculator.EVAL_LOG_BASE to R.string.error_calc_eval_log_base,
        EngineErrorKeysCalculator.EVAL_LOG2_POSITIVE to R.string.error_calc_eval_log2_positive,
        EngineErrorKeysCalculator.EVAL_SQRT_NONNEGATIVE to R.string.error_calc_eval_sqrt_nonnegative,
        EngineErrorKeysCalculator.EVAL_ROOT_DEGREE_ZERO to R.string.error_calc_eval_root_degree_zero,
        EngineErrorKeysCalculator.EVAL_EVEN_ROOT_NONNEGATIVE to R.string.error_calc_eval_even_root_nonnegative,
        EngineErrorKeysCalculator.EVAL_ROUND_DIGITS_INTEGER to R.string.error_calc_eval_round_digits_integer,
        EngineErrorKeysCalculator.EVAL_ROUND_DIGITS_RANGE to R.string.error_calc_eval_round_digits_range,
        EngineErrorKeysCalculator.EVAL_UNKNOWN_FUNCTION to R.string.error_calc_eval_unknown_function,
        EngineErrorKeysCalculator.EVAL_ROUND_TOO_LARGE to R.string.error_calc_eval_round_too_large,
        EngineErrorKeysCalculator.EVAL_REQUIRES_INTEGER to R.string.error_calc_eval_requires_integer,
        EngineErrorKeysCalculator.EVAL_INTEGER_TOO_LARGE to R.string.error_calc_eval_integer_too_large,
        EngineErrorKeysCalculator.EVAL_NCR_NONNEGATIVE to R.string.error_calc_eval_ncr_nonnegative,
        EngineErrorKeysCalculator.EVAL_R_EXCEEDS_N to R.string.error_calc_eval_r_exceeds_n,
        EngineErrorKeysCalculator.EVAL_N_TOO_LARGE to R.string.error_calc_eval_n_too_large,
        EngineErrorKeysCalculator.EVAL_TERMS_LIMIT to R.string.error_calc_eval_terms_limit,
        EngineErrorKeysCalculator.EVAL_RESULT_TOO_LARGE to R.string.error_calc_eval_result_too_large,
        EngineErrorKeysCalculator.EVAL_ROOT_NOT_REPRESENTABLE to R.string.error_calc_eval_root_not_representable,
        EngineErrorKeysCalculator.EVAL_FUNCTION_NOT_REPRESENTABLE to R.string.error_calc_eval_function_not_representable,
        EngineErrorKeysCalculator.EVAL_NOT_A_NUMBER to R.string.error_calc_eval_not_a_number,
        EngineErrorKeysCalculator.EVAL_ANGLE_NOT_REPRESENTABLE to R.string.error_calc_eval_angle_not_representable,

        EngineErrorKeysCalculator.ENGINE_INVALID_EXPRESSION to R.string.error_calc_engine_invalid_expression,
        EngineErrorKeysCalculator.ENGINE_TOO_DEEP to R.string.error_calc_engine_too_deep,
        EngineErrorKeysCalculator.ENGINE_CANNOT_EVALUATE to R.string.error_calc_engine_cannot_evaluate,
    )

    fun idFor(key: String): Int? = IDS[key]
}

/** Resolve one calculator error carrier, keeping the canonical English on miss. */
@Composable
fun localizedCalculatorError(carrier: EngineErrorMessage?, fallback: String?): String? =
    localizedText(
        carrier?.let { LocalizedText(it.key, it.args) },
        fallback,
        { CalculatorErrorRes.idFor(it) },
    )
