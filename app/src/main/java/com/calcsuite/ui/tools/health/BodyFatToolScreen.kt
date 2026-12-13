package com.calcsuite.ui.tools.health
import android.content.Context
import androidx.annotation.StringRes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.health.BodyFatEngine
import com.calcsuite.engine.health.BodyFatInput
import com.calcsuite.engine.health.BodyFatResult
import com.calcsuite.engine.health.FormulaVariant
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.HealthExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotes
import com.calcsuite.ui.i18n.localizedEngineString

/**
 * Body fat estimate with the US Navy circumference method.
 *
 * The screen labels the sex-specific choice as a "formula variant" because
 * the published regression differs: the two measurement sets were fitted
 * separately and are not interchangeable. All circumferences are in
 * centimetres (the metric version of the published constants).
 */
@Composable
fun BodyFatToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val context = LocalContext.current

    var variant by rememberSaveable { mutableStateOf(FormulaVariant.entries.firstOrNull { it.name == args.prefill("variant") } ?: FormulaVariant.MALE) }
    var height by rememberSaveable { mutableStateOf(args.prefill("height") ?: "") }
    var neck by rememberSaveable { mutableStateOf(args.prefill("neck") ?: "") }
    var abdomen by rememberSaveable { mutableStateOf(args.prefill("abdomen") ?: "") }
    var waist by rememberSaveable { mutableStateOf(args.prefill("waist") ?: "") }
    var hip by rememberSaveable { mutableStateOf(args.prefill("hip") ?: "") }
    var bodyMass by rememberSaveable { mutableStateOf(args.prefill("bodyMass") ?: "") }

    val heightValue = Num.parseOrNull(height)
    val neckValue = Num.parseOrNull(neck)
    val abdomenValue = Num.parseOrNull(abdomen)
    val waistValue = Num.parseOrNull(waist)
    val hipValue = Num.parseOrNull(hip)
    val massValue = Num.parseOrNull(bodyMass)
    val massEntered = bodyMass.isNotBlank()

    val computed: CalcResult<BodyFatResult>? =
        if ((massEntered && massValue == null) || heightValue == null || neckValue == null) {
            // A non-blank but unparseable optional mass suppresses the result so
            // the invalid field and the result area never contradict each other.
            null
        } else {
            when (variant) {
                FormulaVariant.MALE -> if (abdomenValue != null) {
                    BodyFatEngine.estimate(
                        BodyFatInput(
                            variant = variant,
                            heightCm = heightValue,
                            neckCm = neckValue,
                            abdomenCm = abdomenValue,
                            bodyMassKg = massValue,
                        ),
                    )
                } else {
                    null
                }
                FormulaVariant.FEMALE -> if (waistValue != null && hipValue != null) {
                    BodyFatEngine.estimate(
                        BodyFatInput(
                            variant = variant,
                            heightCm = heightValue,
                            neckCm = neckValue,
                            waistCm = waistValue,
                            hipCm = hipValue,
                            bodyMassKg = massValue,
                        ),
                    )
                } else {
                    null
                }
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
                FormulaVariant.MALE to stringResource(R.string.tools_misc_variant_male),
                FormulaVariant.FEMALE to stringResource(R.string.tools_misc_variant_female),
            ),
            selected = variant,
            onSelect = { variant = it },
            label = stringResource(R.string.tools_misc_label_formula_variant),
        )
        InfoNote(stringResource(R.string.tools_misc_info_us_navy))

        NumberField(
            label = stringResource(R.string.tools_misc_height),
            value = height,
            onValueChange = { height = it },
            unit = "cm",
            placeholder = stringResource(R.string.tools_misc_placeholder_body_height),
            error = parseErrorBody(height),
        )
        NumberField(
            label = stringResource(R.string.tools_misc_neck_circumference),
            value = neck,
            onValueChange = { neck = it },
            unit = "cm",
            placeholder = stringResource(R.string.tools_misc_placeholder_neck),
            error = parseErrorBody(neck),
        )
        when (variant) {
            FormulaVariant.MALE -> NumberField(
                label = stringResource(R.string.tools_misc_abdomen_circumference),
                value = abdomen,
                onValueChange = { abdomen = it },
                unit = "cm",
                placeholder = stringResource(R.string.tools_misc_placeholder_abdomen),
                error = parseErrorBody(abdomen),
            )
            FormulaVariant.FEMALE -> {
                NumberField(
                    label = stringResource(R.string.tools_misc_waist_circumference),
                    value = waist,
                    onValueChange = { waist = it },
                    unit = "cm",
                    placeholder = stringResource(R.string.tools_misc_placeholder_waist),
                    error = parseErrorBody(waist),
                )
                NumberField(
                    label = stringResource(R.string.tools_misc_hip_circumference),
                    value = hip,
                    onValueChange = { hip = it },
                    unit = "cm",
                    placeholder = stringResource(R.string.tools_misc_placeholder_hip),
                    error = parseErrorBody(hip),
                )
            }
        }

        ExpandablePanel(title = stringResource(R.string.tools_misc_optional_mass_panel)) {
            NumberField(
                label = stringResource(R.string.tools_misc_body_mass_optional),
                value = bodyMass,
                onValueChange = { bodyMass = it },
                unit = "kg",
                placeholder = stringResource(R.string.tools_misc_placeholder_body_mass),
                error = if (massEntered && massValue == null) {
                    stringResource(R.string.tools_misc_error_enter_valid_number)
                } else {
                    null
                },
            )
            InfoNote(stringResource(R.string.tools_misc_info_mass_split))
        }

        ResultCard(
            label = stringResource(R.string.tools_misc_estimated_body_fat),
            value = result?.let { fmt.num(it.percent, precision = maxOf(fmt.precision, 10)) },
            unit = "%",
            approx = true,
            caption = result?.let {
                localizedEngineString(HealthExplanationProse.text(it.methodName), it.methodName)
            },
            error = calcError?.let { localizedEngineError(it) },
            onSave = result?.let { r ->
                {
                    val measurements = when (variant) {
                        FormulaVariant.MALE -> str(context, 
                            R.string.tools_misc_record_measurements_male,
                            height,
                            neck,
                            abdomen,
                        )
                        FormulaVariant.FEMALE -> str(context, 
                            R.string.tools_misc_record_measurements_female,
                            height,
                            neck,
                            waist,
                            hip,
                        )
                    }
                    val variantWord = str(context, 
                        if (variant == FormulaVariant.MALE) {
                            R.string.tools_misc_record_male
                        } else {
                            R.string.tools_misc_record_female
                        },
                    )
                    val summary = str(context, R.string.tools_misc_record_body_fat, variantWord, measurements)
                    args.onRecord.record(
                        summary,
                        str(context, 
                            R.string.tools_misc_record_body_fat_value,
                            fmt.num(r.percent, precision = maxOf(fmt.precision, 10)),
                        ),
                        mapOf(
                            "variant" to variant.name,
                            "height" to height,
                            "neck" to neck,
                            "abdomen" to abdomen,
                            "waist" to waist,
                            "hip" to hip,
                            "bodyMass" to bodyMass,
                        ),
                    )
                }
            },
        )

        if (result != null) {
            ResultRow(
                label = stringResource(R.string.tools_misc_method),
                value = localizedEngineString(
                    HealthExplanationProse.text(result.methodName),
                    result.methodName,
                ),
            )
            result.fatMassKg?.let {
                ResultRow(
                    label = stringResource(R.string.tools_misc_fat_mass),
                    value = fmt.num(it, precision = maxOf(fmt.precision, 10)),
                    unit = "kg",
                )
            }
            result.leanMassKg?.let {
                ResultRow(
                    label = stringResource(R.string.tools_misc_lean_mass),
                    value = fmt.num(it, precision = maxOf(fmt.precision, 10)),
                    unit = "kg",
                )
            }
            SectionCard(title = stringResource(R.string.tools_misc_limitations)) {
                localizedEngineNotes(result.limitations, HealthExplanationProse::text)
                    .forEach { limitation ->
                        Text(
                            stringResource(R.string.tools_misc_bullet_compact, limitation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
            }
            localizedEngineNotes(result.notes, HealthExplanationProse::text)
                .forEach { InfoNote(it) }
        }

        FormulaCard(
            formula = stringResource(
                R.string.explain_health_body_fat_formula,
                stringResource(R.string.tools_misc_body_fat_men),
                stringResource(R.string.tools_misc_body_fat_women),
            ),
            explanation = stringResource(
                R.string.explain_health_bodyfat_explanation,
                "1 in = 2.54 cm",
            ),
            variables = listOf(
                "abdomen" to stringResource(R.string.tools_misc_var_abdomen_men),
                "waist" to stringResource(R.string.tools_misc_var_waist_women),
                "hip" to stringResource(R.string.tools_misc_var_hip_women),
                "neck" to stringResource(R.string.tools_misc_var_neck_circumference),
                "height" to stringResource(R.string.tools_misc_var_body_height),
            ),
        )

        if (result == null) {
            InfoNote(stringResource(R.string.tools_misc_info_bodyfat_empty))
        }
    }
}

@Composable
private fun parseErrorBody(raw: String): String? =
    if (raw.isBlank() || Num.parseOrNull(raw) != null) {
        null
    } else {
        stringResource(R.string.tools_misc_error_enter_valid_number)
    }


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
