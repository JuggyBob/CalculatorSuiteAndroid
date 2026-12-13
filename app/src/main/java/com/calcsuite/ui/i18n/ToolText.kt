package com.calcsuite.ui.i18n

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.data.HistoryEntry
import com.calcsuite.data.ToolCategory
import com.calcsuite.data.ToolDef
import com.calcsuite.data.ToolRegistry
import com.calcsuite.ui.navigation.HistoryOpenTarget

/**
 * Resource-backed display text for the tool catalogue.
 *
 * ToolRegistry.kt stays pure Kotlin and canonical: search, ids, routes and
 * unit tests keep using its English titles, descriptions, synonyms and
 * category labels. This file is the Compose-only bridge that resolves the
 * current locale's string for display. An unknown id falls back to the
 * canonical English text carried by the [ToolDef]/[ToolCategory] itself.
 *
 * The ids below are generated from ToolRegistry.kt; the resource names are
 * the same ids with '.' replaced by '_' (Android resource names cannot
 * contain dots).
 */

private data class ToolTextRes(
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
)

private val TOOL_TEXT: Map<String, ToolTextRes> = mapOf(
    "algebra.percentage" to ToolTextRes(R.string.tool_algebra_percentage_title, R.string.tool_algebra_percentage_description),
    "algebra.average" to ToolTextRes(R.string.tool_algebra_average_title, R.string.tool_algebra_average_description),
    "algebra.proportion" to ToolTextRes(R.string.tool_algebra_proportion_title, R.string.tool_algebra_proportion_description),
    "algebra.ratio" to ToolTextRes(R.string.tool_algebra_ratio_title, R.string.tool_algebra_ratio_description),
    "algebra.equations" to ToolTextRes(R.string.tool_algebra_equations_title, R.string.tool_algebra_equations_description),
    "algebra.gcf_lcm" to ToolTextRes(R.string.tool_algebra_gcf_lcm_title, R.string.tool_algebra_gcf_lcm_description),
    "algebra.combinations" to ToolTextRes(R.string.tool_algebra_combinations_title, R.string.tool_algebra_combinations_description),
    "algebra.primes" to ToolTextRes(R.string.tool_algebra_primes_title, R.string.tool_algebra_primes_description),
    "algebra.random" to ToolTextRes(R.string.tool_algebra_random_title, R.string.tool_algebra_random_description),
    "algebra.inequalities" to ToolTextRes(R.string.tool_algebra_inequalities_title, R.string.tool_algebra_inequalities_description),
    "geometry.shapes" to ToolTextRes(R.string.tool_geometry_shapes_title, R.string.tool_geometry_shapes_description),
    "geometry.bodies" to ToolTextRes(R.string.tool_geometry_bodies_title, R.string.tool_geometry_bodies_description),
    "convert.acceleration" to ToolTextRes(R.string.tool_convert_acceleration_title, R.string.tool_convert_acceleration_description),
    "convert.angle" to ToolTextRes(R.string.tool_convert_angle_title, R.string.tool_convert_angle_description),
    "convert.area" to ToolTextRes(R.string.tool_convert_area_title, R.string.tool_convert_area_description),
    "convert.cooking" to ToolTextRes(R.string.tool_convert_cooking_title, R.string.tool_convert_cooking_description),
    "convert.data_storage" to ToolTextRes(R.string.tool_convert_data_storage_title, R.string.tool_convert_data_storage_description),
    "convert.data_transfer" to ToolTextRes(R.string.tool_convert_data_transfer_title, R.string.tool_convert_data_transfer_description),
    "convert.energy" to ToolTextRes(R.string.tool_convert_energy_title, R.string.tool_convert_energy_description),
    "convert.force" to ToolTextRes(R.string.tool_convert_force_title, R.string.tool_convert_force_description),
    "convert.fuel" to ToolTextRes(R.string.tool_convert_fuel_title, R.string.tool_convert_fuel_description),
    "convert.length" to ToolTextRes(R.string.tool_convert_length_title, R.string.tool_convert_length_description),
    "convert.numeric_base" to ToolTextRes(R.string.tool_convert_numeric_base_title, R.string.tool_convert_numeric_base_description),
    "convert.power" to ToolTextRes(R.string.tool_convert_power_title, R.string.tool_convert_power_description),
    "convert.pressure" to ToolTextRes(R.string.tool_convert_pressure_title, R.string.tool_convert_pressure_description),
    "convert.ring_size" to ToolTextRes(R.string.tool_convert_ring_size_title, R.string.tool_convert_ring_size_description),
    "convert.roman" to ToolTextRes(R.string.tool_convert_roman_title, R.string.tool_convert_roman_description),
    "convert.shoe_size" to ToolTextRes(R.string.tool_convert_shoe_size_title, R.string.tool_convert_shoe_size_description),
    "convert.speed" to ToolTextRes(R.string.tool_convert_speed_title, R.string.tool_convert_speed_description),
    "convert.temperature" to ToolTextRes(R.string.tool_convert_temperature_title, R.string.tool_convert_temperature_description),
    "convert.time" to ToolTextRes(R.string.tool_convert_time_title, R.string.tool_convert_time_description),
    "convert.torque" to ToolTextRes(R.string.tool_convert_torque_title, R.string.tool_convert_torque_description),
    "convert.volume" to ToolTextRes(R.string.tool_convert_volume_title, R.string.tool_convert_volume_description),
    "convert.flow" to ToolTextRes(R.string.tool_convert_flow_title, R.string.tool_convert_flow_description),
    "convert.weight" to ToolTextRes(R.string.tool_convert_weight_title, R.string.tool_convert_weight_description),
    "finance.currency" to ToolTextRes(R.string.tool_finance_currency_title, R.string.tool_finance_currency_description),
    "finance.unit_price" to ToolTextRes(R.string.tool_finance_unit_price_title, R.string.tool_finance_unit_price_description),
    "finance.tax" to ToolTextRes(R.string.tool_finance_tax_title, R.string.tool_finance_tax_description),
    "finance.tip" to ToolTextRes(R.string.tool_finance_tip_title, R.string.tool_finance_tip_description),
    "finance.loan" to ToolTextRes(R.string.tool_finance_loan_title, R.string.tool_finance_loan_description),
    "finance.interest" to ToolTextRes(R.string.tool_finance_interest_title, R.string.tool_finance_interest_description),
    "health.bmi" to ToolTextRes(R.string.tool_health_bmi_title, R.string.tool_health_bmi_description),
    "health.calories" to ToolTextRes(R.string.tool_health_calories_title, R.string.tool_health_calories_description),
    "health.body_fat" to ToolTextRes(R.string.tool_health_body_fat_title, R.string.tool_health_body_fat_description),
    "datetime.age" to ToolTextRes(R.string.tool_datetime_age_title, R.string.tool_datetime_age_description),
    "datetime.add_subtract" to ToolTextRes(R.string.tool_datetime_add_subtract_title, R.string.tool_datetime_add_subtract_description),
    "datetime.interval" to ToolTextRes(R.string.tool_datetime_interval_title, R.string.tool_datetime_interval_description),
    "calculus.derivatives" to ToolTextRes(R.string.tool_calculus_derivatives_title, R.string.tool_calculus_derivatives_description),
    "calculus.integrals" to ToolTextRes(R.string.tool_calculus_integrals_title, R.string.tool_calculus_integrals_description),
    "calculus.limits" to ToolTextRes(R.string.tool_calculus_limits_title, R.string.tool_calculus_limits_description),
    "calculus.taylor" to ToolTextRes(R.string.tool_calculus_taylor_title, R.string.tool_calculus_taylor_description),
    "calculus.summations" to ToolTextRes(R.string.tool_calculus_summations_title, R.string.tool_calculus_summations_description),
    "calculus.series" to ToolTextRes(R.string.tool_calculus_series_title, R.string.tool_calculus_series_description),
    "calculus.roots" to ToolTextRes(R.string.tool_calculus_roots_title, R.string.tool_calculus_roots_description),
    "calculus.extrema" to ToolTextRes(R.string.tool_calculus_extrema_title, R.string.tool_calculus_extrema_description),
    "calculus.graph" to ToolTextRes(R.string.tool_calculus_graph_title, R.string.tool_calculus_graph_description),
    "calculus.differential_equations" to ToolTextRes(R.string.tool_calculus_differential_equations_title, R.string.tool_calculus_differential_equations_description),
    "calculus.multivariable" to ToolTextRes(R.string.tool_calculus_multivariable_title, R.string.tool_calculus_multivariable_description),
    "calculus.fourier" to ToolTextRes(R.string.tool_calculus_fourier_title, R.string.tool_calculus_fourier_description),
    "calculus.complex" to ToolTextRes(R.string.tool_calculus_complex_title, R.string.tool_calculus_complex_description),
    "calculus.pde" to ToolTextRes(R.string.tool_calculus_pde_title, R.string.tool_calculus_pde_description),
    "advanced.measure" to ToolTextRes(R.string.tool_advanced_measure_title, R.string.tool_advanced_measure_description),
    "advanced.topology" to ToolTextRes(R.string.tool_advanced_topology_title, R.string.tool_advanced_topology_description),
    "advanced.functional" to ToolTextRes(R.string.tool_advanced_functional_title, R.string.tool_advanced_functional_description),
    "advanced.programmer" to ToolTextRes(R.string.tool_advanced_programmer_title, R.string.tool_advanced_programmer_description),
    "other.mileage" to ToolTextRes(R.string.tool_other_mileage_title, R.string.tool_other_mileage_description),
    "other.electrical_circuits" to ToolTextRes(R.string.tool_other_electrical_circuits_title, R.string.tool_other_electrical_circuits_description),
)

private val CATEGORY_TEXT: Map<String, Int> = mapOf(
    "algebra" to R.string.category_algebra_label,
    "geometry" to R.string.category_geometry_label,
    "convert" to R.string.category_convert_label,
    "finance" to R.string.category_finance_label,
    "health" to R.string.category_health_label,
    "datetime" to R.string.category_datetime_label,
    "calculus" to R.string.category_calculus_label,
    "advanced" to R.string.category_advanced_label,
    "other" to R.string.category_other_label,
)

/** The localized title of a tool, falling back to its canonical English title. */
/** Resource id for a tool's localized title (plain bridge for the widget). */
fun toolTitleResId(toolId: String): Int? = TOOL_TEXT[toolId]?.title

@Composable
fun toolTitle(tool: ToolDef): String {
    val resId = TOOL_TEXT[tool.id]?.title ?: return tool.title
    return stringResource(resId)
}

/** The localized description of a tool, falling back to canonical English. */
@Composable
fun toolDescription(tool: ToolDef): String {
    val resId = TOOL_TEXT[tool.id]?.description ?: return tool.description
    return stringResource(resId)
}

/** The localized label of a category, falling back to canonical English. */
@Composable
fun categoryLabel(category: ToolCategory): String {
    val resId = CATEGORY_TEXT[category.id] ?: return category.label
    return stringResource(resId)
}

/**
 * A copy of [tool] whose title and description are localized. Tool screens
 * read these from ToolArgs, so resolving them once in ToolHostScreen makes
 * every screen localized without changing each tool screen individually.
 * The id, category, icon and synonyms are untouched.
 */
@Composable
fun localizedTool(tool: ToolDef): ToolDef {
    return tool.copy(title = toolTitle(tool), description = toolDescription(tool))
}

/**
 * Localized title, description, category and search keywords for every tool in
 * the catalogue. Resolved through [stringResource] so a language switch changes
 * the search index along with the rest of the UI. Kept outside
 * ToolRegistry.search so the registry, its ids and its JVM tests stay
 * locale-independent.
 */
@Composable
fun localizedSearchLabels(): Map<String, LocalizedSearch.Labels> = buildMap {
    // The 2D Shapes tool contains a shape picker, so its localized shape names
    // are searchable even though they are not part of the tool's own title or
    // description. This is what lets an Italian "Triangolo" query find it.
    val shapeKeywords = listOf(
        stringResource(R.string.tools_misc_shape_square),
        stringResource(R.string.tools_misc_shape_rectangle),
        stringResource(R.string.tools_misc_shape_triangle),
        stringResource(R.string.tools_misc_shape_equilateral_triangle),
        stringResource(R.string.tools_misc_shape_parallelogram),
        stringResource(R.string.tools_misc_shape_rhombus),
        stringResource(R.string.tools_misc_shape_trapezoid),
        stringResource(R.string.tools_misc_shape_circle),
        stringResource(R.string.tools_misc_shape_semicircle),
        stringResource(R.string.tools_misc_shape_ellipse),
        stringResource(R.string.tools_misc_shape_regular_polygon),
    )
    // 24-7 / 30-F3 (Low): the same treatment for the 3D Bodies tool, whose
    // localized solid names are not words a user would find in its title or
    // description either. Other tools still rely on title/description plus
    // the canonical English synonyms (a recall gap, not wrong text).
    val bodyKeywords = listOf(
        stringResource(R.string.tools_misc_body_cube),
        stringResource(R.string.tools_misc_body_rectangular_prism),
        stringResource(R.string.tools_misc_body_sphere),
        stringResource(R.string.tools_misc_body_hemisphere),
        stringResource(R.string.tools_misc_body_cylinder),
        stringResource(R.string.tools_misc_body_cone),
        stringResource(R.string.tools_misc_body_square_pyramid),
        stringResource(R.string.tools_misc_body_triangular_prism),
        stringResource(R.string.tools_misc_body_triangular_pyramid),
    )
    ToolRegistry.all.forEach { tool ->
        put(
            tool.id,
            LocalizedSearch.Labels(
                title = toolTitle(tool),
                description = toolDescription(tool),
                category = categoryLabel(tool.category),
                keywords = when (tool.id) {
                    "geometry.shapes" -> shapeKeywords
                    "geometry.bodies" -> bodyKeywords
                    else -> emptyList()
                },
            ),
        )
    }
}

/**
 * History titles are resolved at render time: an entry keeps its canonical id,
 * so changing the language changes the label without touching stored data.
 * Ids with no tool mapping (including old single-calculator records) fall back
 * to the text saved with the entry.
 */
@Composable
fun historyToolTitle(entry: HistoryEntry): String {
    val tool = ToolRegistry.byId(entry.toolId)
    if (tool != null) return toolTitle(tool)
    // Use the same resolver as the click handler: a legacy calculator id gets
    // the calculator's own localized title, not the text saved with the entry.
    return when (HistoryOpenTarget.forToolId(entry.toolId)) {
        HistoryOpenTarget.Calculator -> stringResource(R.string.nav_calculator)
        HistoryOpenTarget.Scientific -> stringResource(R.string.sci_title)
        HistoryOpenTarget.AiSolver -> stringResource(R.string.ai_solve_title)
        is HistoryOpenTarget.Tool -> if (entry.toolId == "ai.solve") {
            stringResource(R.string.ai_solve_title)
        } else {
            entry.toolTitle
        }
    }
}

/** The history category pill, resolved at render time like [historyToolTitle]. */
@Composable
fun historyCategory(entry: HistoryEntry): String {
    val tool = ToolRegistry.byId(entry.toolId)
    if (tool != null) return categoryLabel(tool.category)
    return when (HistoryOpenTarget.forToolId(entry.toolId)) {
        HistoryOpenTarget.Calculator, HistoryOpenTarget.Scientific, HistoryOpenTarget.AiSolver ->
            stringResource(R.string.nav_calculator)
        is HistoryOpenTarget.Tool -> if (entry.toolId == "ai.solve") {
            stringResource(R.string.nav_calculator)
        } else {
            entry.category
        }
    }
}

/**
 * A history entry's input summary, resolved at render time like
 * [historyToolTitle]. A few entries were stored with English prose instead of
 * a stable id; recognizing that exact stored text lets a language switch fix
 * old entries too. Anything else is kept verbatim (it may be user text).
 */
private val RANDOM_INTEGER_INPUT = Regex("""^(\d+) integer\(s\) in \[(.*), (.*)\](.*)$""")
private val RANDOM_DECIMAL_INPUT =
    Regex("""^(\d+) decimal\(s\) in \[(.*), (.*)\] with (.*) decimal place\(s\)$""")

@StringRes
private fun randomSuffixLabel(suffix: String): Int? = when (suffix) {
    ", unique" -> R.string.history_input_random_suffix_unique
    ", even" -> R.string.history_input_random_suffix_even
    ", odd" -> R.string.history_input_random_suffix_odd
    else -> null
}

/**
 * 24-6 (Low): the stable recipe-mode token stored in a ratio entry's values
 * ("mode"), mapped to the same saved-label resources RatioToolScreen used at
 * record time. Unknown tokens have no label and keep the stored summary.
 */
internal fun ratioSavedLabelRes(modeName: String): Int? = when (modeName) {
    "Simplify" -> R.string.tools_algebra_ratio_saved_simplify
    "Scale" -> R.string.tools_algebra_ratio_saved_scale
    "Split" -> R.string.tools_algebra_ratio_saved_split
    "UnknownPart" -> R.string.tools_algebra_ratio_saved_unknown
    "Combine" -> R.string.tools_algebra_ratio_saved_combine
    "Compare" -> R.string.tools_algebra_ratio_saved_compare
    else -> null
}

@Composable
fun historyInput(entry: HistoryEntry): String {
    if (entry.toolId == "ai.solve" && entry.input == "Problem solved from a picture") {
        return stringResource(R.string.history_input_ai_picture)
    }
    // 24-6 (Low): a ratio entry's input is "<mode label>: <ratios>" with the
    // label resolved in the record-time locale. The stable mode token in
    // values lets the label be re-resolved in the current locale; the rest
    // after the first ": " is numeric notation and is kept verbatim.
    // Entries saved without values keep their stored text. Other tools with
    // the same pattern (percentage, average, equations, tax, interest)
    // still keep the recording language: their saved titles embed formatted
    // numbers, so re-deriving them here would duplicate screen formatting.
    if (entry.toolId == "algebra.ratio") {
        val labelRes = ratioSavedLabelRes(entry.values["mode"].orEmpty()) ?: return entry.input
        val separator = entry.input.indexOf(": ")
        if (separator < 0) return entry.input
        return stringResource(labelRes) + ": " + entry.input.substring(separator + 2)
    }
    if (entry.toolId == "algebra.random") {
        val integerMatch = RANDOM_INTEGER_INPUT.matchEntire(entry.input)
        if (integerMatch != null) {
            val suffix = integerMatch.groupValues[4]
            val suffixRes = if (suffix.isEmpty()) null else randomSuffixLabel(suffix)
            if (suffix.isNotEmpty() && suffixRes == null) return entry.input
            val count = integerMatch.groupValues[1].toIntOrNull() ?: return entry.input
            val suffixText = if (suffixRes == null) "" else stringResource(suffixRes)
            return stringResource(
                R.string.history_input_random_integer,
                count,
                integerMatch.groupValues[2],
                integerMatch.groupValues[3],
                suffixText,
            )
        }
        val decimalMatch = RANDOM_DECIMAL_INPUT.matchEntire(entry.input)
        if (decimalMatch != null) {
            val count = decimalMatch.groupValues[1].toIntOrNull() ?: return entry.input
            return stringResource(
                R.string.history_input_random_decimal,
                count,
                decimalMatch.groupValues[2],
                decimalMatch.groupValues[3],
                decimalMatch.groupValues[4],
            )
        }
    }
    return entry.input
}
