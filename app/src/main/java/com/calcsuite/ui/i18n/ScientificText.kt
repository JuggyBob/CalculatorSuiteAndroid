package com.calcsuite.ui.i18n

import androidx.annotation.StringRes
import com.calcsuite.R

/**
 * Maps the scientific help panel's canonical English prose to resource ids.
 *
 * Function names, signatures, symbols and mathematical examples stay as the
 * engine defines them; only the descriptive sentences and operator meanings
 * are routed through resources. A null result keeps the canonical English.
 */
object ScientificText {

    @StringRes
    fun description(name: String): Int? = when (name) {
        "sin" -> R.string.sci_fn_desc_sin
        "cos" -> R.string.sci_fn_desc_cos
        "tan" -> R.string.sci_fn_desc_tan
        "csc" -> R.string.sci_fn_desc_csc
        "sec" -> R.string.sci_fn_desc_sec
        "cot" -> R.string.sci_fn_desc_cot
        "asin" -> R.string.sci_fn_desc_asin
        "acos" -> R.string.sci_fn_desc_acos
        "atan" -> R.string.sci_fn_desc_atan
        "atan2" -> R.string.sci_fn_desc_atan2
        "sinh" -> R.string.sci_fn_desc_sinh
        "cosh" -> R.string.sci_fn_desc_cosh
        "tanh" -> R.string.sci_fn_desc_tanh
        "asinh" -> R.string.sci_fn_desc_asinh
        "acosh" -> R.string.sci_fn_desc_acosh
        "atanh" -> R.string.sci_fn_desc_atanh
        "ln" -> R.string.sci_fn_desc_ln
        "log" -> R.string.sci_fn_desc_log
        "log10" -> R.string.sci_fn_desc_log10
        "log2" -> R.string.sci_fn_desc_log2
        "exp" -> R.string.sci_fn_desc_exp
        "sqr" -> R.string.sci_fn_desc_sqr
        "cube" -> R.string.sci_fn_desc_cube
        "pow" -> R.string.sci_fn_desc_pow
        "sqrt" -> R.string.sci_fn_desc_sqrt
        "cbrt" -> R.string.sci_fn_desc_cbrt
        "root" -> R.string.sci_fn_desc_root
        "abs" -> R.string.sci_fn_desc_abs
        "sign" -> R.string.sci_fn_desc_sign
        "floor" -> R.string.sci_fn_desc_floor
        "ceil" -> R.string.sci_fn_desc_ceil
        "round" -> R.string.sci_fn_desc_round
        "fact" -> R.string.sci_fn_desc_fact
        "ncr" -> R.string.sci_fn_desc_ncr
        "npr" -> R.string.sci_fn_desc_npr
        "gcd" -> R.string.sci_fn_desc_gcd
        "lcm" -> R.string.sci_fn_desc_lcm
        "min" -> R.string.sci_fn_desc_min
        "max" -> R.string.sci_fn_desc_max
        "hypot" -> R.string.sci_fn_desc_hypot
        "deg" -> R.string.sci_fn_desc_deg
        "rad" -> R.string.sci_fn_desc_rad
        else -> null
    }

    @StringRes
    fun operatorMeaning(english: String): Int? = when (english) {
        "Arithmetic" -> R.string.sci_op_meaning_arithmetic
        "Power, right-associative: 2^3^2 = 2^9" -> R.string.sci_op_meaning_power
        "Remainder of the integer division (mod key)" -> R.string.sci_op_meaning_mod
        "Toggle the sign of the number at the cursor" -> R.string.sci_op_meaning_sign
        "Postfix factorial, exact for integers up to 10000!" -> R.string.sci_op_meaning_factorial
        "Percent of the left term: 200 + 10% = 220" -> R.string.sci_op_meaning_percent
        "Implicit multiplication" -> R.string.sci_op_meaning_implicit
        else -> null
    }

    /** The only operator example containing prose ("or"); notation stays. */
    @StringRes
    fun operatorUsage(symbol: String): Int? =
        if (symbol == "±") R.string.sci_op_usage_sign else null
}
