package com.calcsuite.ui.tools.health
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.health.CalorieEngine
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToggleRow
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.HealthExplanationProse
import com.calcsuite.ui.i18n.localizedCalorieActivity
import com.calcsuite.ui.i18n.localizedCalorieGroup
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotesWithTokens
import java.math.BigDecimal

/**
 * Calorie burn estimated with MET values (2024 Adult Compendium source class).
 * The activity picker is searchable; a custom MET value can override it from
 * the advanced panel. Gross and net expenditure are reported as separate,
 * clearly labelled quantities.
 */
@Composable
fun CalorieToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val context = LocalContext.current

    var useKg by rememberSaveable { mutableStateOf(args.prefill("useKg")?.toBooleanStrictOrNull() ?: true) }
    var mass by rememberSaveable { mutableStateOf(args.prefill("mass") ?: "") }
    var activityId by rememberSaveable { mutableStateOf(args.prefill("activityId") ?: CalorieEngine.activities.first().id) }
    var minutes by rememberSaveable { mutableStateOf(args.prefill("minutes") ?: "") }
    var useCustomMet by rememberSaveable { mutableStateOf(args.prefill("useCustomMet")?.toBooleanStrictOrNull() ?: false) }
    var customMet by rememberSaveable { mutableStateOf(args.prefill("customMet") ?: "") }

    val activity = CalorieEngine.activity(activityId)
    // Resolved in composition so picker, group headings and saved records follow locale changes.
    val localizedActivityLabel = activity?.let { localizedCalorieActivity(it.label) }
    val massValue = Num.parseOrNull(mass)
    val minutesValue = Num.parseOrNull(minutes)
    val customMetValue = Num.parseOrNull(customMet)

    // Non-positive masses deliberately reach the engine so its validation
    // message ("Body mass must be greater than zero") is shown in the result card.
    val massKg: BigDecimal? = massValue?.let {
        if (useKg) it else it.multiply(BigDecimal("0.45359237"), Num.EVAL_CONTEXT)
    }
    val metValue: BigDecimal? = if (useCustomMet) customMetValue else activity?.met

    val computed: CalcResult<CalorieEngine.Result>? = when {
        massKg == null || minutesValue == null || metValue == null -> null
        useCustomMet -> CalorieEngine.compute(massKg, minutesValue, metValue)
        else -> CalorieEngine.computeForActivity(activityId, massKg, minutesValue)
    }
    val result = (computed as? CalcResult.Ok)?.value
    val calcError = (computed as? CalcResult.Err)?.error

    val options = CalorieEngine.activities.map {
        Option(
            it.id,
            localizedCalorieActivity(it.label),
            localizedCalorieGroup(it.group),
            "${fmt.num(it.met)} MET",
        )
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NumberField(
                label = stringResource(R.string.tools_misc_body_mass),
                value = mass,
                onValueChange = { mass = it },
                unit = if (useKg) "kg" else "lb",
                placeholder = stringResource(
                    if (useKg) {
                        R.string.tools_misc_placeholder_mass_kg
                    } else {
                        R.string.tools_misc_placeholder_mass_lb
                    },
                ),
                error = parseErrorCal(mass),
                modifier = Modifier.weight(1f),
            )
            SegmentedChoice(
                options = listOf(true to "kg", false to "lb"),
                selected = useKg,
                onSelect = { useKg = it },
                label = stringResource(R.string.tools_misc_unit),
                modifier = Modifier.weight(1f),
            )
        }

        SelectField(
            label = stringResource(R.string.tools_misc_activity),
            options = options,
            selected = activityId,
            onSelect = { activityId = it },
            searchPlaceholder = stringResource(R.string.tools_misc_search_activities),
        )

        NumberField(
            label = stringResource(R.string.tools_misc_duration),
            value = minutes,
            onValueChange = { minutes = it },
            unit = "min",
            placeholder = stringResource(R.string.tools_misc_placeholder_duration),
            error = parseErrorCal(minutes),
        )

        ExpandablePanel(title = stringResource(R.string.tools_misc_custom_met_panel)) {
            ToggleRow(
                label = stringResource(R.string.tools_misc_use_custom_met),
                checked = useCustomMet,
                onCheckedChange = { useCustomMet = it },
                description = stringResource(R.string.tools_misc_custom_met_description),
            )
            NumberField(
                label = stringResource(R.string.tools_misc_met_value),
                value = customMet,
                onValueChange = { customMet = it },
                unit = "MET",
                enabled = useCustomMet,
                error = if (useCustomMet) parseErrorCal(customMet) else null,
            )
        }

        ResultCard(
            label = stringResource(R.string.tools_misc_gross_energy),
            value = result?.let { fmt.num(it.grossKcal, precision = maxOf(fmt.precision, 10)) },
            unit = "kcal",
            approx = true,
            caption = result?.let {
                stringResource(
                    R.string.tools_misc_caption_gross,
                    fmt.num(it.met),
                    fmt.num(it.minutes),
                )
            },
            error = calcError?.let { localizedEngineError(it) },
            onSave = result?.let { r ->
                {
                    val what = if (useCustomMet) {
                        str(context, R.string.tools_misc_custom_met_prefix, fmt.num(r.met))
                    } else {
                        localizedActivityLabel ?: str(context, R.string.tools_misc_activity_fallback)
                    }
                    val summary = str(context, 
                        R.string.tools_misc_record_calories,
                        mass,
                        if (useKg) "kg" else "lb",
                        fmt.num(r.minutes),
                        what,
                    )
                    args.onRecord.record(
                        summary,
                        str(context, 
                            R.string.tools_misc_record_calorie_value,
                            fmt.num(r.grossKcal, precision = maxOf(fmt.precision, 10)),
                            fmt.num(r.netKcal, precision = maxOf(fmt.precision, 10)),
                        ),
                        mapOf(
                            "useKg" to useKg.toString(),
                            "mass" to mass,
                            "activityId" to activityId,
                            "minutes" to minutes,
                            "useCustomMet" to useCustomMet.toString(),
                            "customMet" to customMet,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            ResultRow(
                label = stringResource(R.string.tools_misc_net_activity),
                value = fmt.num(result.netKcal, precision = maxOf(fmt.precision, 10)),
                unit = "kcal",
                emphasis = true,
            )
            ResultRow(
                label = stringResource(R.string.tools_misc_rate),
                value = fmt.num(result.kcalPerMinute, precision = maxOf(fmt.precision, 10)),
                unit = "kcal/min",
            )
            ResultRow(label = stringResource(R.string.tools_misc_met_value_used), value = fmt.num(result.met))
            ResultRow(
                label = stringResource(R.string.tools_misc_body_mass_used),
                value = fmt.num(result.massKg, precision = maxOf(fmt.precision, 10)),
                unit = "kg",
            )
        }

        FormulaCard(
            formula = "gross kcal = MET × 3.5 × kg ÷ 200 × minutes\nnet kcal = (MET − 1) × 3.5 × kg ÷ 200 × minutes",
            explanation = stringResource(
                R.string.explain_health_calorie_explanation,
                "3.5 mL O₂ per kg per minute, ≈ 1 kcal per kg per hour",
            ),
            variables = listOf(
                "MET" to stringResource(R.string.tools_misc_var_activity_intensity),
                "kg" to stringResource(R.string.tools_misc_var_body_mass_kg),
                "minutes" to stringResource(R.string.tools_misc_var_duration_activity),
            ),
        )

        localizedEngineNotesWithTokens(result?.notes.orEmpty(), HealthExplanationProse::text)
            .forEach { InfoNote(it) }
        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_calorie_empty))
        }
    }
}

@Composable
private fun parseErrorCal(raw: String): String? =
    if (raw.isBlank() || Num.parseOrNull(raw) != null) {
        null
    } else {
        stringResource(R.string.tools_misc_error_enter_valid_number)
    }


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
