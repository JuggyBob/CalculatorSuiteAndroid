package com.calcsuite.ui.i18n

/**
 * Stable keys for calculator expression errors. Pure Kotlin: each value is the
 * resource name in `res/values/strings_calculator.xml`. The English message in
 * the engine stays canonical and is the fallback when a key is unresolved.
 *
 * These keys deliberately live outside the nine-category engine-error registry:
 * the expression engine is not a `CalcResult` category, and the existing
 * registry test fixes the category count at nine.
 */
object EngineErrorKeysCalculator {
    // Lexer / parser.
    const val PARSE_MALFORMED_NUMBER = "error_calc_parse_malformed_number"
    const val PARSE_EXPONENT_TOO_LARGE = "error_calc_parse_exponent_too_large"
    const val PARSE_UNEXPECTED_CHARACTER = "error_calc_parse_unexpected_character"
    const val PARSE_NESTING_TOO_DEEP = "error_calc_parse_nesting_too_deep"
    const val PARSE_EXPECTED = "error_calc_parse_expected"
    const val PARSE_EMPTY = "error_calc_parse_empty"
    const val PARSE_UNEXPECTED = "error_calc_parse_unexpected"
    const val PARSE_UNKNOWN_FUNCTION = "error_calc_parse_unknown_function"
    const val PARSE_WRONG_ARITY = "error_calc_parse_wrong_arity"
    const val PARSE_REQUIRES_PARENTHESES = "error_calc_parse_requires_parentheses"
    const val PARSE_MISSING_ARGUMENT = "error_calc_parse_missing_argument"
    const val PARSE_UNKNOWN_NAME = "error_calc_parse_unknown_name"

    // Evaluator.
    const val EVAL_REMAINDER_ZERO = "error_calc_eval_remainder_zero"
    const val EVAL_DIVISION_BY_ZERO = "error_calc_eval_division_by_zero"
    const val EVAL_EXPONENT_TOO_LARGE = "error_calc_eval_exponent_too_large"
    const val EVAL_ZERO_TO_ZERO = "error_calc_eval_zero_to_zero"
    const val EVAL_ZERO_NEGATIVE_POWER = "error_calc_eval_zero_negative_power"
    const val EVAL_NEGATIVE_NONINTEGER_POWER = "error_calc_eval_negative_noninteger_power"
    const val EVAL_POWER_NOT_REPRESENTABLE = "error_calc_eval_power_not_representable"
    const val EVAL_FACTORIAL_INTEGER = "error_calc_eval_factorial_integer"
    const val EVAL_FACTORIAL_NONNEGATIVE = "error_calc_eval_factorial_nonnegative"
    const val EVAL_FACTORIAL_TOO_LARGE = "error_calc_eval_factorial_too_large"
    const val EVAL_TAN_UNDEFINED = "error_calc_eval_tan_undefined"
    const val EVAL_CSC_UNDEFINED = "error_calc_eval_csc_undefined"
    const val EVAL_SEC_UNDEFINED = "error_calc_eval_sec_undefined"
    const val EVAL_COT_UNDEFINED = "error_calc_eval_cot_undefined"
    const val EVAL_ASIN_RANGE = "error_calc_eval_asin_range"
    const val EVAL_ACOS_RANGE = "error_calc_eval_acos_range"
    const val EVAL_ATANH_RANGE = "error_calc_eval_atanh_range"
    const val EVAL_ACOSH_RANGE = "error_calc_eval_acosh_range"
    const val EVAL_LN_POSITIVE = "error_calc_eval_ln_positive"
    const val EVAL_LOG_POSITIVE = "error_calc_eval_log_positive"
    const val EVAL_LOG_BASE = "error_calc_eval_log_base"
    const val EVAL_LOG2_POSITIVE = "error_calc_eval_log2_positive"
    const val EVAL_SQRT_NONNEGATIVE = "error_calc_eval_sqrt_nonnegative"
    const val EVAL_ROOT_DEGREE_ZERO = "error_calc_eval_root_degree_zero"
    const val EVAL_EVEN_ROOT_NONNEGATIVE = "error_calc_eval_even_root_nonnegative"
    const val EVAL_ROUND_DIGITS_INTEGER = "error_calc_eval_round_digits_integer"
    const val EVAL_ROUND_DIGITS_RANGE = "error_calc_eval_round_digits_range"
    const val EVAL_UNKNOWN_FUNCTION = "error_calc_eval_unknown_function"
    const val EVAL_ROUND_TOO_LARGE = "error_calc_eval_round_too_large"
    const val EVAL_REQUIRES_INTEGER = "error_calc_eval_requires_integer"
    const val EVAL_INTEGER_TOO_LARGE = "error_calc_eval_integer_too_large"
    const val EVAL_NCR_NONNEGATIVE = "error_calc_eval_ncr_nonnegative"
    const val EVAL_R_EXCEEDS_N = "error_calc_eval_r_exceeds_n"
    const val EVAL_N_TOO_LARGE = "error_calc_eval_n_too_large"
    const val EVAL_TERMS_LIMIT = "error_calc_eval_terms_limit"
    const val EVAL_RESULT_TOO_LARGE = "error_calc_eval_result_too_large"
    const val EVAL_ROOT_NOT_REPRESENTABLE = "error_calc_eval_root_not_representable"
    const val EVAL_FUNCTION_NOT_REPRESENTABLE = "error_calc_eval_function_not_representable"
    const val EVAL_NOT_A_NUMBER = "error_calc_eval_not_a_number"
    const val EVAL_ANGLE_NOT_REPRESENTABLE = "error_calc_eval_angle_not_representable"

    // Facade fallbacks.
    const val ENGINE_INVALID_EXPRESSION = "error_calc_engine_invalid_expression"
    const val ENGINE_TOO_DEEP = "error_calc_engine_too_deep"
    const val ENGINE_CANNOT_EVALUATE = "error_calc_engine_cannot_evaluate"
}
