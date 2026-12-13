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
import com.calcsuite.engine.health.BmiEngine
import com.calcsuite.engine.health.BmiResult
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.HealthExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotesWithTokens
import com.calcsuite.ui.i18n.localizedToken
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/**
 * Body mass index with metric/imperial entry, an explicit age band so the
 * adults-only WHO classification is never applied to under-18s, and the
 * healthy weight band for the given height. Results are computed live.
 */
@Composable
fun BmiToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val context = LocalContext.current

    var metric by rememberSaveable { mutableStateOf(args.prefill("metric")?.toBooleanStrictOrNull() ?: true) }
    var isMinor by rememberSaveable { mutableStateOf(args.prefill("isMinor")?.toBooleanStrictOrNull() ?: false) }
    var mass by rememberSaveable { mutableStateOf(args.prefill("mass") ?: "") }
    var heightCm by rememberSaveable { mutableStateOf(args.prefill("heightCm") ?: "") }
    var feet by rememberSaveable { mutableStateOf(args.prefill("feet") ?: "") }
    var inches by rememberSaveable { mutableStateOf(args.prefill("inches") ?: "") }

    val massValue = Num.parseOrNull(mass)
    val heightValue = Num.parseOrNull(heightCm)
    val feetValue = Num.parseIntOrNull(feet)
        ?.takeIf { it.signum() >= 0 && it <= BigInteger.valueOf(20) }
        ?.toInt()
    val inchesValue = Num.parseOrNull(inches)

    val computed: CalcResult<BmiResult>? = when {
        metric -> if (massValue != null && heightValue != null) {
            BmiEngine.compute(massValue, heightValue.movePointLeft(2), isMinor)
        } else {
            null
        }
        else -> if (massValue != null && inchesValue != null && feetValue != null) {
            BmiEngine.computeImperial(massValue, feetValue, inchesValue, isMinor)
        } else {
            null
        }
    }
    val result = (computed as? CalcResult.Ok)?.value
    val calcError = (computed as? CalcResult.Err)?.error

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SegmentedChoice(
            options = listOf(
                true to stringResource(R.string.tools_misc_metric),
                false to stringResource(R.string.tools_misc_imperial),
            ),
            selected = metric,
            onSelect = { newMetric ->
                if (newMetric != metric) {
                    mass = convertBmiMassText(mass, fromMetric = metric)
                }
                metric = newMetric
            },
            label = stringResource(R.string.tools_misc_label_unit_system),
        )

        if (metric) {
            NumberField(
                label = stringResource(R.string.tools_misc_body_mass),
                value = mass,
                onValueChange = { mass = it },
                unit = "kg",
                placeholder = stringResource(R.string.tools_misc_placeholder_mass_kg),
                error = parseError(mass),
            )
            NumberField(
                label = stringResource(R.string.tools_misc_height),
                value = heightCm,
                onValueChange = { heightCm = it },
                unit = "cm",
                placeholder = stringResource(R.string.tools_misc_placeholder_height_cm),
                error = parseError(heightCm),
            )
        } else {
            NumberField(
                label = stringResource(R.string.tools_misc_body_mass),
                value = mass,
                onValueChange = { mass = it },
                unit = "lb",
                placeholder = stringResource(R.string.tools_misc_placeholder_mass_lb),
                error = parseError(mass),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NumberField(
                    label = stringResource(R.string.tools_misc_height_feet),
                    value = feet,
                    onValueChange = { feet = it },
                    unit = "ft",
                    placeholder = stringResource(R.string.tools_misc_placeholder_feet),
                    integerOnly = true,
                    error = if (feet.isNotBlank() && feetValue == null) {
                        stringResource(R.string.tools_misc_error_height_feet)
                    } else {
                        null
                    },
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    label = stringResource(R.string.tools_misc_height_inches),
                    value = inches,
                    onValueChange = { inches = it },
                    unit = "in",
                    placeholder = stringResource(R.string.tools_misc_placeholder_inches),
                    error = parseError(inches),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        SegmentedChoice(
            options = listOf(
                false to stringResource(R.string.tools_misc_age_adult),
                true to stringResource(R.string.tools_misc_age_under_18),
            ),
            selected = isMinor,
            onSelect = { isMinor = it },
            label = stringResource(R.string.tools_misc_age_band),
        )
        if (isMinor) {
            InfoNote(stringResource(R.string.tools_misc_info_bmi_minor))
        }

        // Resolved during composition: onSave is a plain callback, not a composable.
        val minorSuffix = stringResource(R.string.tools_misc_record_minor_suffix)
        val categoryLabel = result?.category?.let { localizedToken(it.label) }
        val categoryRange = result?.category?.let { localizedToken(it.range) }
        ResultCard(
            label = stringResource(R.string.tools_misc_body_mass_index),
            value = result?.let { fmt.num(it.bmi, precision = maxOf(fmt.precision, 10)) },
            approx = true,
            caption = result?.let { r ->
                r.category?.let {
                    stringResource(
                        R.string.tools_misc_caption_bmi_category,
                        categoryLabel ?: it.label,
                        categoryRange ?: it.range,
                    )
                }
            },
            error = calcError?.let { localizedEngineError(it) },
            onCopy = { copy(it, "BMI") },
            copyValue = result?.let { Num.formatForCopy(it.bmi) },
            onSave = result?.let { r ->
                {
                    val suffix = if (isMinor) minorSuffix else ""
                    val summary = if (metric) {
                        str(context, R.string.tools_misc_record_bmi_metric, mass, heightCm, suffix)
                    } else {
                        str(context, R.string.tools_misc_record_bmi_imperial, mass, feet, inches, suffix)
                    }
                    val text = str(context, 
                        R.string.tools_misc_record_bmi_value,
                        fmt.num(r.bmi, precision = maxOf(fmt.precision, 10)),
                    ) + (
                        r.category?.let {
                            str(
                                context,
                                R.string.tools_misc_record_bmi_category_suffix,
                                categoryLabel ?: it.label,
                            )
                        } ?: str(context, R.string.tools_misc_record_bmi_no_classification)
                        )
                    args.onRecord.record(
                        summary,
                        text,
                        mapOf(
                            "metric" to metric.toString(),
                            "isMinor" to isMinor.toString(),
                            "mass" to mass,
                            "heightCm" to heightCm,
                            "feet" to feet,
                            "inches" to inches,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            SectionBody(result, metric)
        }

        FormulaCard(
            formula = "BMI = mass(kg) ÷ height(m)²\nBMI = 703 × mass(lb) ÷ height(in)²",
            explanation = stringResource(
                R.string.explain_health_bmi_explanation,
                "703",
                "1 lb = 0.453 592 37 kg, 1 in = 2.54 cm",
            ),
            variables = listOf(
                "kg" to stringResource(R.string.tools_misc_var_body_mass_kg),
                "m" to stringResource(R.string.tools_misc_var_height_metres),
                "lb" to stringResource(R.string.tools_misc_var_body_mass_pounds),
                "in" to stringResource(R.string.tools_misc_var_height_inches),
            ),
        )

        localizedEngineNotesWithTokens(result?.notes.orEmpty(), HealthExplanationProse::text)
            .forEach { InfoNote(it) }
        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_bmi_empty))
        }
    }
}

@Composable
private fun SectionBody(result: BmiResult, metric: Boolean) {
    val fmt = rememberFmt()
    ResultRow(
        label = stringResource(R.string.tools_misc_category_who),
        value = result.category?.let { "${localizedToken(it.label)} — ${localizedToken(it.range)}" }
            ?: stringResource(R.string.tools_misc_not_applied_minor),
    )
    ResultRow(
        label = stringResource(R.string.tools_misc_healthy_weight_range),
        value = "${fmt.num(result.healthyMinKg.setScale(1, RoundingMode.HALF_UP))} – " +
            fmt.num(result.healthyMaxKg.setScale(1, RoundingMode.HALF_UP)),
        unit = "kg",
    )
    if (!metric) {
        val lbFactor = BigDecimal("0.45359237")
        ResultRow(
            label = stringResource(R.string.tools_misc_healthy_weight_range),
            value = "${fmt.num(result.healthyMinKg.divide(lbFactor, Num.EVAL_CONTEXT).setScale(1, RoundingMode.HALF_UP))} – " +
                fmt.num(result.healthyMaxKg.divide(lbFactor, Num.EVAL_CONTEXT).setScale(1, RoundingMode.HALF_UP)),
            unit = "lb",
        )
    }
}

/** Blank fields carry no error while the user is still typing. */
@Composable
private fun parseError(raw: String): String? =
    if (raw.isBlank() || Num.parseOrNull(raw) != null) {
        null
    } else {
        stringResource(R.string.tools_misc_error_enter_valid_number)
    }


/**
 * Converts a typed body-mass between kg and lb when the unit system
 * toggles, so the same number is never silently reinterpreted in the
 * other system. Blank or unparseable text is returned unchanged;
 * the result is rounded to at most 4 decimal places. Exact pound
 * definition (1 lb = 0.45359237 kg), matching BmiEngine.
 */
internal fun convertBmiMassText(raw: String, fromMetric: Boolean): String {
    val value = Num.parseOrNull(raw) ?: return raw
    val converted = if (fromMetric) {
        value.divide(BigDecimal("0.45359237"), Num.EVAL_CONTEXT)
    } else {
        value.multiply(BigDecimal("0.45359237"))
    }
    return converted.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
