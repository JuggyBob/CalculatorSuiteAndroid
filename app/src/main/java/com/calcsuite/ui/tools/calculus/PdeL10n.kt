package com.calcsuite.ui.tools.calculus

import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.advanced.PdeClassification
import com.calcsuite.engine.advanced.PdeKind
import java.util.Locale

/** Pure carriers for PDE labels, descriptions, classification, methods and working. */
object PdeL10n {
    private fun key(name: String, vararg args: Any): LocalizedText =
        LocalizedText("explain_calculus_pde_$name", args.toList())

    fun shortLabel(kind: PdeKind): LocalizedText = key("kind_${kind.name.lowercase(Locale.ROOT)}_short")

    fun description(kind: PdeKind): LocalizedText =
        key("kind_${kind.name.lowercase(Locale.ROOT)}_description")

    fun classificationLabel(kind: PdeClassification.Kind): LocalizedText =
        key("class_${kind.name.lowercase(Locale.ROOT)}_label")

    fun classificationMeaning(kind: PdeClassification.Kind): LocalizedText =
        key("class_${kind.name.lowercase(Locale.ROOT)}_meaning")

    fun method(english: String): LocalizedText? = when (english) {
        "Forward differences in time, central differences in space" -> key("method_heat")
        "The standard three-level wave scheme" -> key("method_wave")
        "Repeated relaxation (the Gauss–Seidel sweep) on the grid" -> key("method_relaxation")
        else -> null
    }

    private val spaceGrid =
        Regex("""^The interval \[0, (.+)\] is divided into (\d+) equal parts, so Δx = (.+)\.$""")
    private val timeGrid =
        Regex("""^The time \[0, (.+)\] is divided into (\d+) steps, so Δt = (.+)\.$""")
    private val heatR = Regex("""^Here r = (.+)\.$""")
    private val waveS = Regex("""^Here s = (.+)\.$""")
    private val stabilityHolds =
        Regex("""^The stability condition holds: (.+) ≤ (.+)\.$""")
    private val stabilityFails =
        Regex("""^The stability condition does not hold: (.+) is above (.+)\. The result would blow up, so a smaller step in time is needed\.$""")
    private val boundary =
        Regex("""^The boundary values (.+) and (.+) are held at the ends at every step, so the boundary conditions are satisfied exactly\.$""")
    private val squareGrid =
        Regex("""^The square \[0, (.+)\]² is divided into (\d+) equal parts in each direction, so h = (.+)\.$""")
    private val relaxation =
        Regex("""^The relaxation was repeated until the largest single-point update in a sweep fell below (.+), after (\d+) sweeps\.$""")

    fun step(english: String): LocalizedText? {
        when (english) {
            "For the heat equation the update is" -> return key("step_heat_update_intro")
            "  uᵢ^{n+1} = uᵢⁿ + r·(uᵢ₊₁ⁿ − 2·uᵢⁿ + uᵢ₋₁ⁿ),  with r = α·Δt ÷ Δx²." ->
                return key("step_heat_update_formula", "  ")
            "For the wave equation the update is" -> return key("step_wave_update_intro")
            "  uᵢ^{n+1} = 2·uᵢⁿ − uᵢ^{n−1} + s²·(uᵢ₊₁ⁿ − 2·uᵢⁿ + uᵢ₋₁ⁿ),  with s = c·Δt ÷ Δx." ->
                return key("step_wave_update_formula", "  ")
            "No initial velocity was given, so the wave starts at rest." ->
                return key("step_wave_rest")
            "The initial velocity is used in the first step, through the second-order " +
                "expansion of the solution." -> return key("step_wave_velocity")
            "The result is a numerical approximation; the finite-difference scheme " +
                "carries a truncation error of order Δt in time and Δx² in space " +
                "(order Δt² in time for the wave equation)." ->
                return key("step_approximation")
            "At each interior point the equation says the value is the average of " +
                "the four neighbours." -> return key("step_average_laplace")
            "At each interior point the equation says the value is the average of " +
                "the four neighbours, less h²·f/4 there (f is the source at that point)." ->
                return key("step_average_poisson")
            "The result is a numerical approximation of the steady state." ->
                return key("step_steady_approximation")
        }

        spaceGrid.matchEntire(english)?.let {
            return key(
                "step_space_grid",
                it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[3],
            )
        }
        timeGrid.matchEntire(english)?.let {
            return key(
                "step_time_grid",
                it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[3],
            )
        }
        heatR.matchEntire(english)?.let {
            return key("step_heat_r", it.groupValues[1])
        }
        waveS.matchEntire(english)?.let {
            return key("step_wave_s", it.groupValues[1])
        }
        stabilityHolds.matchEntire(english)?.let {
            return key("step_stability_holds", it.groupValues[1], it.groupValues[2])
        }
        stabilityFails.matchEntire(english)?.let {
            return key(
                "step_stability_fails",
                it.groupValues[1], it.groupValues[2],
            )
        }
        boundary.matchEntire(english)?.let {
            return key("step_boundary", it.groupValues[1], it.groupValues[2])
        }
        squareGrid.matchEntire(english)?.let {
            return key(
                "step_square_grid",
                it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[3],
            )
        }
        relaxation.matchEntire(english)?.let {
            return key(
                "step_relaxation",
                it.groupValues[1], it.groupValues[2].toInt(),
            )
        }
        return null
    }
}
