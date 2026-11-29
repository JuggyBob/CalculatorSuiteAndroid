package com.calcsuite.ui.tools.calculus

import com.calcsuite.engine.advanced.LocalizedText

/** Stable carriers for Calculus result badges and the non-existent limit value. */
object CalculusMethodL10n {
    private fun key(name: String): LocalizedText =
        LocalizedText("explain_calculus_method_$name")

    fun method(english: String): LocalizedText? = when (english) {
        "Definite" -> key("definite")
        "Definite (adaptive Simpson)" -> key("definite_simpson")
        "Definite (adaptive Simpson — not fully converged)" -> key("definite_simpson_unconverged")
        "Indefinite (not elementary)" -> key("indefinite_not_elementary")
        "Direct substitution" -> key("limit_direct")
        "Numerical (both sides)" -> key("limit_numeric_both")
        "Numerical (from the right)" -> key("limit_numeric_right")
        "Numerical (from the left)" -> key("limit_numeric_left")
        "Numerical (large x)" -> key("limit_numeric_infinity")
        else -> null
    }

    fun limitValue(english: String): LocalizedText? =
        if (english == "does not exist") {
            LocalizedText("explain_calculus_limit_value_does_not_exist")
        } else {
            null
        }
}
