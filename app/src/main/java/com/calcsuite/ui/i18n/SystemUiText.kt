package com.calcsuite.ui.i18n

import android.content.Context
import androidx.annotation.StringRes
import com.calcsuite.R

/**
 * Render-time localization for the equation-system result card, notes and
 * method picker. `SystemAnswer` keeps its canonical English strings; this
 * mapper recognises those exact shapes and returns a resource id plus already
 * extracted arguments. An unknown string falls back to the English original.
 */
object SystemUiText {

    data class Resolved(@StringRes val res: Int, val args: List<Any> = emptyList())

    fun status(english: String): Resolved? {
        Regex("""^Infinitely many solutions \((.+?) is not determined\)$""").matchEntire(english)?.let {
            return Resolved(
                R.string.tools_algebra_system_status_undetermined,
                listOf(it.groupValues[1]),
            )
        }
        Regex("""^One unique solution: (.+?) = (.+?), (.+?) = (.+?)$""").matchEntire(english)?.let {
            return Resolved(
                R.string.tools_algebra_system_status_unique,
                listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4]),
            )
        }
        Regex("""^One solution: (.+?) = (.+?), (.+?) = (.+?)$""").matchEntire(english)?.let {
            return Resolved(
                R.string.tools_algebra_system_status_one,
                listOf(it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4]),
            )
        }
        Regex("""^(\d+) real solutions$""").matchEntire(english)?.let {
            return Resolved(
                R.string.tools_algebra_system_status_multiple,
                listOf(it.groupValues[1].toInt()),
            )
        }
        return when (english) {
            "Infinitely many solutions" -> Resolved(R.string.tools_algebra_system_status_infinitely_many)
            "No solution (the equations contradict each other)" ->
                Resolved(R.string.tools_algebra_system_status_no_solution_conflict)
            "No solution (inconsistent system)" ->
                Resolved(R.string.tools_algebra_system_status_no_solution_inconsistent)
            "No real solution" -> Resolved(R.string.tools_algebra_system_status_no_real)
            "This system is not one the solver reaches" ->
                Resolved(R.string.tools_algebra_system_status_not_reached)
            else -> null
        }
    }

    fun methodLabel(english: String): Resolved? = when (english) {
        "Automatic" -> Resolved(R.string.tools_algebra_system_method_automatic)
        "Cramer's rule" -> Resolved(R.string.tools_algebra_system_method_cramer)
        "Substitution" -> Resolved(R.string.tools_algebra_system_method_substitution)
        "Elimination" -> Resolved(R.string.tools_algebra_system_method_elimination)
        "Comparison" -> Resolved(R.string.tools_algebra_system_method_comparison)
        else -> null
    }

    fun methodDescription(english: String): Resolved? = when (english) {
        "The method that suits the equations, chosen for you." ->
            Resolved(R.string.tools_algebra_system_method_desc_automatic)
        "The determinant of the coefficients gives each variable directly." ->
            Resolved(R.string.tools_algebra_system_method_desc_cramer)
        "One equation is rearranged and put into the other." ->
            Resolved(R.string.tools_algebra_system_method_desc_substitution)
        "The equations are combined so that a variable cancels out." ->
            Resolved(R.string.tools_algebra_system_method_desc_elimination)
        "Both equations are written with the same variable on its own, and equated." ->
            Resolved(R.string.tools_algebra_system_method_desc_comparison)
        else -> null
    }
}

/** Resolve one canonical English system string against the current locale. */
fun Context.localizedSystemText(
    english: String,
    resolve: (String) -> SystemUiText.Resolved?,
): String {
    val resolved = resolve(english) ?: return english
    return if (resolved.args.isEmpty()) {
        getString(resolved.res)
    } else {
        @Suppress("SpreadOperator")
        getString(resolved.res, *resolved.args.toTypedArray())
    }
}
