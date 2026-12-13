package com.calcsuite.ui.tools.geometry
import androidx.annotation.StringRes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import android.content.Context
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.core.Num
import com.calcsuite.engine.geometry.BodyEngine
import com.calcsuite.engine.geometry.BodyField
import com.calcsuite.engine.geometry.BodyKind
import com.calcsuite.engine.geometry.BodyResult
import com.calcsuite.engine.geometry.TriangularPyramidMode
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.GeometryExplanationProse
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedEngineNotes
import com.calcsuite.ui.i18n.localizedGeometryQuantity
import java.math.BigDecimal

private val BodyKind.title: String
    @Composable get() = when (this) {
        BodyKind.CUBE -> stringResource(R.string.tools_misc_body_cube)
        BodyKind.RECTANGULAR_PRISM -> stringResource(R.string.tools_misc_body_rectangular_prism)
        BodyKind.SPHERE -> stringResource(R.string.tools_misc_body_sphere)
        BodyKind.HEMISPHERE -> stringResource(R.string.tools_misc_body_hemisphere)
        BodyKind.CYLINDER -> stringResource(R.string.tools_misc_body_cylinder)
        BodyKind.CONE -> stringResource(R.string.tools_misc_body_cone)
        BodyKind.SQUARE_PYRAMID -> stringResource(R.string.tools_misc_body_square_pyramid)
        BodyKind.TRIANGULAR_PRISM -> stringResource(R.string.tools_misc_body_triangular_prism)
        BodyKind.TRIANGULAR_PYRAMID -> stringResource(R.string.tools_misc_body_triangular_pyramid)
    }

/** 3D bodies: pick a solid, fill its dimensions, calculate volume and surface. */
@Composable
fun BodiesToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val context = LocalContext.current

    var kind by rememberSaveable { mutableStateOf(BodyKind.entries.firstOrNull { it.name == args.prefill("kind") } ?: BodyKind.CUBE) }
    var pyramidMode by rememberSaveable { mutableStateOf(TriangularPyramidMode.entries.firstOrNull { it.name == args.prefill("pyramidMode") } ?: TriangularPyramidMode.REGULAR_TETRAHEDRON) }
    var unitText by rememberSaveable { mutableStateOf(args.prefill("unitText") ?: "cm") }
    var inputs by rememberSaveable { mutableStateOf(args.prefillValues.filterKeys { it.startsWith("input_") }.mapKeys { it.key.removePrefix("input_") }) }
    var outcome by remember { mutableStateOf<BodyOutcome?>(null) }

    val kindTitle = kind.title
    val unitLabel = unitText.trim().ifBlank { stringResource(R.string.tools_misc_unit_word) }
    val fields = fieldsFor(kind, pyramidMode)
    val fieldErrors = fields.mapNotNull { field ->
        val raw = inputs[field.id]?.trim().orEmpty()
        fieldError(field, raw)?.let { field.id to it }
    }.toMap()
    val bodyOptions = BodyKind.entries.map { Option(it, it.title) }
    val resultPrecision = maxOf(fmt.precision, 10)

    fun reset() {
        inputs = emptyMap()
        outcome = null
    }

    fun calculate() {
        val parsed = mutableMapOf<String, BigDecimal>()
        var failure: String? = null
        for (field in fields) {
            val raw = inputs[field.id]?.trim().orEmpty()
            if (raw.isEmpty()) {
                failure = str(context, R.string.tools_misc_error_enter_value_for, field.label)
                break
            }
            val value = Num.parseOrNull(raw)
            if (value == null) {
                failure = str(context, R.string.tools_misc_error_enter_valid_number_for, field.label)
                break
            }
            parsed[field.id] = value
        }
        if (failure == null && fieldErrors.isNotEmpty()) {
            failure = str(context, R.string.tools_misc_error_fix_highlighted)
        }
        if (failure != null) {
            outcome = BodyOutcome(null, failure, "")
            return
        }
        val computed = compute(kind, pyramidMode, parsed)
        outcome = when (computed) {
            is CalcResult.Ok -> BodyOutcome(
                result = computed.value,
                error = null,
                inputSummary = summarize(context, fields, inputs, kindTitle, unitLabel),
                // 20-F08: snapshot the unit so later edits cannot rewrite it.
                unitLabel = unitLabel,
            )
            is CalcResult.Err -> BodyOutcome(null, computed.error.message, "", computed.error.l10n)
        }
    }

    // Reopening a saved entry restores parameters; recompute once so the
    // result matches the saved problem instead of a blank outcome.
    LaunchedEffect(Unit) {
        if (args.prefillValues.isNotEmpty()) calculate()
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        SelectField(
            label = stringResource(R.string.tools_misc_solid),
            options = bodyOptions,
            selected = kind,
            onSelect = {
                kind = it
                outcome = null
            },
        )

        if (kind == BodyKind.TRIANGULAR_PYRAMID) {
            SegmentedChoice(
                options = listOf(
                    TriangularPyramidMode.REGULAR_TETRAHEDRON to
                        stringResource(R.string.tools_misc_pyramid_tetrahedron),
                    TriangularPyramidMode.GENERAL to
                        stringResource(R.string.tools_misc_pyramid_base_height),
                ),
                selected = pyramidMode,
                onSelect = {
                    pyramidMode = it
                    outcome = null
                },
                label = stringResource(R.string.tools_misc_question_which_pyramid),
            )
        }

        SectionCard(title = stringResource(R.string.tools_misc_section_diagram, kindTitle)) {
            BodyDiagram(
                kind = kind,
                pyramidMode = pyramidMode,
                values = inputs,
                unit = unitText.trim(),
            )
        }

        SectionCard(title = stringResource(R.string.tools_misc_inputs)) {
            PlainField(
                label = stringResource(R.string.tools_misc_length_unit),
                value = unitText,
                onValueChange = { unitText = it },
                placeholder = stringResource(R.string.tools_misc_placeholder_length_unit),
                imeAction = ImeAction.Next,
            )
            fields.forEach { field ->
                NumberField(
                    label = if (field.optional) {
                        stringResource(R.string.tools_misc_optional_suffix, field.label)
                    } else {
                        field.label
                    },
                    value = inputs[field.id].orEmpty(),
                    onValueChange = { text -> inputs = inputs + (field.id to text) },
                    unit = unitText.trim().ifBlank { null },
                    error = fieldErrors[field.id],
                    imeAction = ImeAction.Done,
                )
            }
            InfoNote(
                stringResource(R.string.tools_misc_info_volume_unit, unitLabel, unitLabel, unitLabel),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { calculate() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.tools_misc_calculate))
            }
            OutlinedButton(onClick = { reset() }) {
                Text(stringResource(R.string.tools_misc_reset))
            }
        }

        val current = outcome
        if (current != null) {
            val result = current.result
            val primary = result?.primary
            val volumeLabel = stringResource(R.string.tools_misc_volume)
            // 20-F08: the result belongs to the unit at Calculate time.
            val shownUnit = current.unitLabel.ifBlank { unitLabel }
            ResultCard(
                label = volumeLabel,
                value = primary?.let { fmt.num(it, precision = resultPrecision) },
                unit = "$shownUnit³",
                error = localizedEngineError(current.errorL10n, current.error),
                onCopy = if (primary != null) {
                    { copy(Num.formatForCopy(primary), volumeLabel) }
                } else {
                    null
                },
                copyValue = primary?.let { Num.formatForCopy(it) },
                onSave = if (primary != null) {
                    {
                        args.onRecord.record(
                            current.inputSummary,
                            str(context, 
                                R.string.tools_misc_record_volume,
                                Num.formatForCopy(primary),
                                shownUnit,
                            ),
                            (listOf(
                                "kind" to kind.name,
                                "pyramidMode" to pyramidMode.name,
                                "unitText" to unitText,
                            ) + inputs.entries.map { "input_${it.key}" to it.value }).toMap(),
                        )
                    }
                } else {
                    null
                },
            )
            if (result != null) {
                result.quantities.forEach { (label, value) ->
                    val shownLabel = localizedGeometryQuantity(label, shownUnit)
                    ResultRow(
                        label = shownLabel,
                        value = fmt.num(value, precision = resultPrecision),
                        onCopy = { copy(Num.formatForCopy(value), shownLabel) },
                    )
                }
                if (result.unavailable.isNotEmpty()) {
                    SectionCard(title = stringResource(R.string.tools_misc_unavailable_title)) {
                        Text(
                            stringResource(R.string.tools_misc_unavailable_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        result.unavailable.forEach { item ->
                            Text(
                                stringResource(
                                    R.string.tools_misc_bullet_item,
                                    localizedGeometryQuantity(item, shownUnit),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                localizedEngineNotes(result.validation, GeometryExplanationProse::text)
                    .forEach { InfoNote(it) }
                // Only the five prose steps are localized; notation stays English.
                StepsCard(localizedEngineNotes(result.steps, GeometryExplanationProse::stepText))
            }
        }

        val formula = formulaFor(kind, pyramidMode)
        FormulaCard(
            formula = formula.formula,
            explanation = formula.explanation,
            variables = formula.variables,
        )

        InfoNote(stringResource(R.string.tools_misc_info_diagram_bodies))
    }
}

private class BodyOutcome(
    val result: BodyResult?,
    val error: String?,
    val inputSummary: String,
    /** Optional additive carrier; the English [error] remains the fallback. */
    val errorL10n: EngineErrorMessage? = null,
    /** Unit label captured at Calculate time (20-F08); "" on error outcomes. */
    val unitLabel: String = "",
)

// ------------------------------------------------------------------ inputs

@Composable
private fun fieldsFor(kind: BodyKind, pyramidMode: TriangularPyramidMode): List<BodyField> =
    when (kind) {
        BodyKind.CUBE -> listOf(BodyField("a", stringResource(R.string.tools_misc_field_edge_a)))
        BodyKind.RECTANGULAR_PRISM -> listOf(
            BodyField("a", stringResource(R.string.tools_misc_field_edge_a)),
            BodyField("b", stringResource(R.string.tools_misc_field_edge_b)),
            BodyField("c", stringResource(R.string.tools_misc_field_edge_c)),
        )
        BodyKind.SPHERE -> listOf(BodyField("radius", stringResource(R.string.tools_misc_field_radius_r)))
        BodyKind.HEMISPHERE -> listOf(BodyField("radius", stringResource(R.string.tools_misc_field_radius_r)))
        BodyKind.CYLINDER -> listOf(
            BodyField("radius", stringResource(R.string.tools_misc_field_radius_r)),
            BodyField("height", stringResource(R.string.tools_misc_field_height_h)),
        )
        BodyKind.CONE -> listOf(
            BodyField("radius", stringResource(R.string.tools_misc_field_radius_r)),
            BodyField("height", stringResource(R.string.tools_misc_field_height_h)),
        )
        BodyKind.SQUARE_PYRAMID -> listOf(
            BodyField("baseEdge", stringResource(R.string.tools_misc_field_base_edge_a)),
            BodyField("height", stringResource(R.string.tools_misc_field_height_h)),
        )
        BodyKind.TRIANGULAR_PRISM -> listOf(
            BodyField("baseEdge", stringResource(R.string.tools_misc_field_base_edge_a)),
            BodyField("height", stringResource(R.string.tools_misc_field_height_h)),
        )
        BodyKind.TRIANGULAR_PYRAMID -> when (pyramidMode) {
            TriangularPyramidMode.REGULAR_TETRAHEDRON ->
                listOf(BodyField("a", stringResource(R.string.tools_misc_field_edge_a)))
            TriangularPyramidMode.GENERAL -> listOf(
                BodyField("sideA", stringResource(R.string.tools_misc_field_base_side_a)),
                BodyField("sideB", stringResource(R.string.tools_misc_field_base_side_b)),
                BodyField("sideC", stringResource(R.string.tools_misc_field_base_side_c)),
                BodyField("height", stringResource(R.string.tools_misc_field_height_h)),
            )
        }
    }

@Composable
private fun fieldError(field: BodyField, raw: String): String? {
    if (raw.isEmpty()) return null
    val value = Num.parseOrNull(raw)
        ?: return stringResource(R.string.tools_misc_error_enter_valid_number)
    if (value.signum() <= 0) {
        return stringResource(R.string.tools_misc_error_must_be_positive, field.label)
    }
    return null
}

// ------------------------------------------------------------- calculation

private fun compute(
    kind: BodyKind,
    pyramidMode: TriangularPyramidMode,
    values: Map<String, BigDecimal>,
): CalcResult<BodyResult> = when (kind) {
    BodyKind.CUBE -> BodyEngine.cube(values.getValue("a"))
    BodyKind.RECTANGULAR_PRISM ->
        BodyEngine.rectangularPrism(values.getValue("a"), values.getValue("b"), values.getValue("c"))
    BodyKind.SPHERE -> BodyEngine.sphere(values.getValue("radius"))
    BodyKind.HEMISPHERE -> BodyEngine.hemisphere(values.getValue("radius"))
    BodyKind.CYLINDER -> BodyEngine.cylinder(values.getValue("radius"), values.getValue("height"))
    BodyKind.CONE -> BodyEngine.cone(values.getValue("radius"), values.getValue("height"))
    BodyKind.SQUARE_PYRAMID ->
        BodyEngine.squarePyramid(values.getValue("baseEdge"), values.getValue("height"))
    BodyKind.TRIANGULAR_PRISM ->
        BodyEngine.triangularPrism(values.getValue("baseEdge"), values.getValue("height"))
    BodyKind.TRIANGULAR_PYRAMID -> when (pyramidMode) {
        TriangularPyramidMode.REGULAR_TETRAHEDRON ->
            BodyEngine.regularTetrahedron(values.getValue("a"))
        TriangularPyramidMode.GENERAL -> BodyEngine.triangularPyramid(
            values.getValue("sideA"),
            values.getValue("sideB"),
            values.getValue("sideC"),
            values.getValue("height"),
        )
    }
}

private fun summarize(
    context: Context,
    fields: List<BodyField>,
    inputs: Map<String, String>,
    kindTitle: String,
    unitLabel: String,
): String {
    val parts = fields.mapNotNull { field ->
        inputs[field.id]?.trim()?.takeIf { it.isNotEmpty() }?.let {
            str(context, R.string.tools_misc_summary_field, field.label, it)
        }
    }
    val unitPart = if (unitLabel == str(context, R.string.tools_misc_unit_word)) {
        ""
    } else {
        str(context, R.string.tools_misc_summary_unit_suffix, unitLabel)
    }
    return str(context, R.string.tools_misc_summary_shape, kindTitle, parts.joinToString(", "), unitPart)
}

// ----------------------------------------------------------------- formula

@Composable
private fun formulaFor(kind: BodyKind, pyramidMode: TriangularPyramidMode): BodyFormulaSpec =
    when (kind) {
        BodyKind.CUBE -> BodyFormulaSpec(
            "V = a³    S = 6a²    S_lat = 4a²    d = a√3",
            stringResource(R.string.explain_geometry_body_cube_explanation, "a"),
            listOf(
                "a" to stringResource(R.string.tools_misc_var_edge),
                "V" to stringResource(R.string.tools_misc_var_volume),
                "S" to stringResource(R.string.tools_misc_var_total_surface),
                "S_lat" to stringResource(R.string.tools_misc_var_lateral_surface),
            ),
        )
        BodyKind.RECTANGULAR_PRISM -> BodyFormulaSpec(
            "V = abc    S = 2(ab + bc + ca)    d = √(a² + b² + c²)",
            stringResource(
                R.string.explain_geometry_body_rectangular_prism_explanation,
                "a",
                "b",
                "c",
            ),
            listOf(
                "a, b, c" to stringResource(R.string.tools_misc_var_edges),
                "V" to stringResource(R.string.tools_misc_var_volume),
                "S" to stringResource(R.string.tools_misc_var_total_surface),
                "d" to stringResource(R.string.tools_misc_var_space_diagonal),
            ),
        )
        BodyKind.SPHERE -> BodyFormulaSpec(
            "V = (4/3)πr³    S = 4πr²    C = 2πr",
            stringResource(
                R.string.explain_geometry_body_sphere_explanation,
                "r",
                "C",
            ),
            listOf(
                "r" to stringResource(R.string.tools_misc_var_radius),
                "V" to stringResource(R.string.tools_misc_var_volume),
                "S" to stringResource(R.string.tools_misc_var_surface),
            ),
        )
        BodyKind.HEMISPHERE -> BodyFormulaSpec(
            "V = (2/3)πr³    S_curved = 2πr²    S = 3πr²    base = πr²",
            stringResource(R.string.explain_geometry_body_hemisphere_explanation),
            listOf(
                "r" to stringResource(R.string.tools_misc_var_radius),
                "V" to stringResource(R.string.tools_misc_var_volume),
                "S" to stringResource(R.string.tools_misc_var_total_surface),
            ),
        )
        BodyKind.CYLINDER -> BodyFormulaSpec(
            "V = πr²h    S_lat = 2πrh    S = 2πr(r + h)",
            stringResource(R.string.explain_geometry_body_cylinder_explanation, "r", "h"),
            listOf(
                "r" to stringResource(R.string.tools_misc_var_base_radius),
                "h" to stringResource(R.string.tools_misc_var_height),
                "V" to stringResource(R.string.tools_misc_var_volume),
                "S_lat" to stringResource(R.string.tools_misc_var_lateral_surface),
            ),
        )
        BodyKind.CONE -> BodyFormulaSpec(
            "l = √(r² + h²)    V = πr²h/3    S_lat = πrl    S = πr(r + l)",
            stringResource(R.string.explain_geometry_body_cone_explanation, "l"),
            listOf(
                "r" to stringResource(R.string.tools_misc_var_base_radius),
                "h" to stringResource(R.string.tools_misc_var_height),
                "l" to stringResource(R.string.tools_misc_var_slant_height),
                "V" to stringResource(R.string.tools_misc_var_volume),
            ),
        )
        BodyKind.SQUARE_PYRAMID -> BodyFormulaSpec(
            "l = √(h² + (a/2)²)    V = a²h/3    S_lat = 2a·l    S = a² + 2a·l",
            stringResource(R.string.explain_geometry_body_square_pyramid_explanation),
            listOf(
                "a" to stringResource(R.string.tools_misc_var_base_edge),
                "h" to stringResource(R.string.tools_misc_var_height),
                "l" to stringResource(R.string.tools_misc_var_slant_height_face),
                "V" to stringResource(R.string.tools_misc_var_volume),
            ),
        )
        BodyKind.TRIANGULAR_PRISM -> BodyFormulaSpec(
            "base = (√3/4)a²    V = base × h    S_lat = 3ah    S = 2·base + S_lat",
            stringResource(R.string.explain_geometry_body_triangular_prism_explanation, "a"),
            listOf(
                "a" to stringResource(R.string.tools_misc_var_base_edge),
                "h" to stringResource(R.string.tools_misc_var_prism_height),
                "V" to stringResource(R.string.tools_misc_var_volume),
                "S" to stringResource(R.string.tools_misc_var_total_surface),
            ),
        )
        BodyKind.TRIANGULAR_PYRAMID -> when (pyramidMode) {
            TriangularPyramidMode.REGULAR_TETRAHEDRON -> BodyFormulaSpec(
                "V = a³/(6√2)    S = √3a²    h = a√6/3",
                stringResource(R.string.explain_geometry_body_tetrahedron_explanation, "a"),
                listOf(
                    "a" to stringResource(R.string.tools_misc_var_edge),
                    "V" to stringResource(R.string.tools_misc_var_volume),
                    "S" to stringResource(R.string.tools_misc_var_total_surface),
                    "h" to stringResource(R.string.tools_misc_var_height),
                ),
            )
            TriangularPyramidMode.GENERAL -> BodyFormulaSpec(
                "s = (a + b + c)/2    base = √(s(s − a)(s − b)(s − c))    V = base × h/3",
                stringResource(
                    R.string.explain_geometry_body_general_pyramid_explanation,
                    "h",
                ),
                listOf(
                    "a, b, c" to stringResource(R.string.tools_misc_var_base_sides),
                    "h" to stringResource(R.string.tools_misc_var_perpendicular_height),
                    "V" to stringResource(R.string.tools_misc_var_volume),
                ),
            )
        }
    }

private class BodyFormulaSpec(
    val formula: String,
    val explanation: String,
    val variables: List<Pair<String, String>>,
)


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
