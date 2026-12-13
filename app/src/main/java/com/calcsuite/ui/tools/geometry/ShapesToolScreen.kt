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
import com.calcsuite.engine.geometry.CircleMode
import com.calcsuite.engine.geometry.PolygonMode
import com.calcsuite.engine.geometry.RhombusMode
import com.calcsuite.engine.geometry.ShapeEngine
import com.calcsuite.engine.geometry.ShapeField
import com.calcsuite.engine.geometry.ShapeKind
import com.calcsuite.engine.geometry.ShapeResult
import com.calcsuite.engine.geometry.TriangleMode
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
import java.math.BigInteger

private val ShapeKind.title: String
    @Composable get() = when (this) {
        ShapeKind.SQUARE -> stringResource(R.string.tools_misc_shape_square)
        ShapeKind.RECTANGLE -> stringResource(R.string.tools_misc_shape_rectangle)
        ShapeKind.TRIANGLE -> stringResource(R.string.tools_misc_shape_triangle)
        ShapeKind.EQUILATERAL_TRIANGLE -> stringResource(R.string.tools_misc_shape_equilateral_triangle)
        ShapeKind.PARALLELOGRAM -> stringResource(R.string.tools_misc_shape_parallelogram)
        ShapeKind.RHOMBUS -> stringResource(R.string.tools_misc_shape_rhombus)
        ShapeKind.TRAPEZOID -> stringResource(R.string.tools_misc_shape_trapezoid)
        ShapeKind.CIRCLE -> stringResource(R.string.tools_misc_shape_circle)
        ShapeKind.SEMICIRCLE -> stringResource(R.string.tools_misc_shape_semicircle)
        ShapeKind.ELLIPSE -> stringResource(R.string.tools_misc_shape_ellipse)
        ShapeKind.REGULAR_POLYGON -> stringResource(R.string.tools_misc_shape_regular_polygon)
    }

/** 2D shapes: pick a shape, fill its dimensions, calculate area and friends. */
@Composable
fun ShapesToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()
    val context = LocalContext.current

    var kind by rememberSaveable { mutableStateOf(ShapeKind.entries.firstOrNull { it.name == args.prefill("kind") } ?: ShapeKind.SQUARE) }
    var triangleMode by rememberSaveable { mutableStateOf(TriangleMode.entries.firstOrNull { it.name == args.prefill("triangleMode") } ?: TriangleMode.THREE_SIDES) }
    var circleMode by rememberSaveable { mutableStateOf(CircleMode.entries.firstOrNull { it.name == args.prefill("circleMode") } ?: CircleMode.RADIUS) }
    var rhombusMode by rememberSaveable { mutableStateOf(RhombusMode.entries.firstOrNull { it.name == args.prefill("rhombusMode") } ?: RhombusMode.DIAGONALS) }
    var polygonMode by rememberSaveable { mutableStateOf(PolygonMode.entries.firstOrNull { it.name == args.prefill("polygonMode") } ?: PolygonMode.SIDE) }
    var unitText by rememberSaveable { mutableStateOf(args.prefill("unitText") ?: "cm") }
    var inputs by rememberSaveable { mutableStateOf(args.prefillValues.filterKeys { it.startsWith("input_") }.mapKeys { it.key.removePrefix("input_") }) }
    var outcome by remember { mutableStateOf<ShapeOutcome?>(null) }

    val kindTitle = kind.title
    val unitLabel = unitText.trim().ifBlank { stringResource(R.string.tools_misc_unit_word) }
    val angleUnit = stringResource(R.string.tools_misc_angle_unit)
    val fields = fieldsFor(kind, triangleMode, circleMode, rhombusMode, polygonMode)
    val fieldErrors = fields.mapNotNull { field ->
        val raw = inputs[field.id]?.trim().orEmpty()
        fieldError(field, raw)?.let { field.id to it }
    }.toMap()
    val shapeOptions = ShapeKind.entries.map { Option(it, it.title) }
    val resultPrecision = maxOf(fmt.precision, 10)

    fun reset() {
        inputs = emptyMap()
        outcome = null
    }

    fun calculate() {
        val parsed = mutableMapOf<String, BigDecimal>()
        var sides = 6
        var failure: String? = null
        for (field in fields) {
            val raw = inputs[field.id]?.trim().orEmpty()
            if (raw.isEmpty()) {
                if (!field.optional) {
                    failure = str(context, R.string.tools_misc_error_enter_value_for, field.label)
                    break
                }
                continue
            }
            if (field.id == "sides") {
                sides = Num.parseIntOrNull(raw)?.toInt() ?: 6
            } else {
                val value = Num.parseOrNull(raw)
                if (value == null) {
                    failure = str(context, R.string.tools_misc_error_enter_valid_number_for, field.label)
                    break
                }
                parsed[field.id] = value
            }
        }
        if (failure == null && fieldErrors.isNotEmpty()) {
            failure = str(context, R.string.tools_misc_error_fix_highlighted)
        }
        if (failure != null) {
            outcome = ShapeOutcome(null, failure, "")
            return
        }
        val computed = compute(
            kind = kind,
            triangleMode = triangleMode,
            circleMode = circleMode,
            rhombusMode = rhombusMode,
            polygonMode = polygonMode,
            values = parsed,
            sides = sides,
        )
        outcome = when (computed) {
            is CalcResult.Ok -> ShapeOutcome(
                result = computed.value,
                error = null,
                inputSummary = summarize(context, fields, inputs, kindTitle, unitLabel),
                // 20-F08: snapshot the unit so later edits cannot rewrite it.
                unitLabel = unitLabel,
            )
            is CalcResult.Err -> ShapeOutcome(null, computed.error.message, "", computed.error.l10n)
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
            label = stringResource(R.string.tools_misc_label_shape),
            options = shapeOptions,
            selected = kind,
            onSelect = {
                kind = it
                outcome = null
            },
        )

        when (kind) {
            ShapeKind.TRIANGLE -> SegmentedChoice(
                options = listOf(
                    TriangleMode.THREE_SIDES to stringResource(R.string.tools_misc_triangle_mode_three_sides),
                    TriangleMode.BASE_HEIGHT to stringResource(R.string.tools_misc_triangle_mode_base_height),
                    TriangleMode.TWO_SIDES_INCLUDED_ANGLE to
                        stringResource(R.string.tools_misc_triangle_mode_two_sides_angle),
                ),
                selected = triangleMode,
                onSelect = {
                    triangleMode = it
                    outcome = null
                },
                label = stringResource(R.string.tools_misc_question_triangle_given),
            )
            ShapeKind.CIRCLE -> SegmentedChoice(
                options = listOf(
                    CircleMode.RADIUS to stringResource(R.string.tools_misc_radius),
                    CircleMode.DIAMETER to stringResource(R.string.tools_misc_diameter),
                    CircleMode.CIRCUMFERENCE to stringResource(R.string.tools_misc_circumference),
                ),
                selected = circleMode,
                onSelect = {
                    circleMode = it
                    outcome = null
                },
                label = stringResource(R.string.tools_misc_question_what_know),
            )
            ShapeKind.RHOMBUS -> SegmentedChoice(
                options = listOf(
                    RhombusMode.DIAGONALS to stringResource(R.string.tools_misc_diagonals),
                    RhombusMode.SIDE_ANGLE to stringResource(R.string.tools_misc_rhombus_mode_side_angle),
                ),
                selected = rhombusMode,
                onSelect = {
                    rhombusMode = it
                    outcome = null
                },
                label = stringResource(R.string.tools_misc_question_rhombus_given),
            )
            ShapeKind.REGULAR_POLYGON -> SegmentedChoice(
                options = listOf(
                    PolygonMode.SIDE to stringResource(R.string.tools_misc_side_length),
                    PolygonMode.CIRCUMRADIUS to stringResource(R.string.tools_misc_circumradius),
                ),
                selected = polygonMode,
                onSelect = {
                    polygonMode = it
                    outcome = null
                },
                label = stringResource(R.string.tools_misc_question_polygon_given),
            )
            else -> Unit
        }

        SectionCard(title = stringResource(R.string.tools_misc_section_diagram, kindTitle)) {
            ShapeDiagram(
                kind = kind,
                triangleMode = triangleMode,
                circleMode = circleMode,
                rhombusMode = rhombusMode,
                polygonMode = polygonMode,
                values = inputs,
                unit = unitText.trim(),
                angleUnit = angleUnit,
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
                    // Angles are degrees; the editable length unit never applies.
                    unit = if (field.id == "angle") {
                        angleUnit
                    } else {
                        unitText.trim().ifBlank { null }
                    },
                    error = fieldErrors[field.id],
                    integerOnly = field.id == "sides",
                    placeholder = if (field.id == "sides") {
                        stringResource(R.string.tools_misc_placeholder_sides)
                    } else {
                        null
                    },
                    imeAction = ImeAction.Done,
                )
            }
            InfoNote(
                stringResource(R.string.tools_misc_info_area_unit, unitLabel, unitLabel),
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
            val areaLabel = stringResource(R.string.tools_misc_area)
            // 20-F08: the result belongs to the unit at Calculate time.
            val shownUnit = current.unitLabel.ifBlank { unitLabel }
            ResultCard(
                label = areaLabel,
                value = primary?.let { fmt.num(it, precision = resultPrecision) },
                unit = "$shownUnit²",
                error = localizedEngineError(current.errorL10n, current.error),
                onCopy = if (primary != null) {
                    { copy(Num.formatForCopy(primary), areaLabel) }
                } else {
                    null
                },
                copyValue = primary?.let { Num.formatForCopy(it) },
                onSave = if (primary != null) {
                    {
                        args.onRecord.record(
                            current.inputSummary,
                            str(context, 
                                R.string.tools_misc_record_area,
                                Num.formatForCopy(primary),
                                shownUnit,
                            ),
                            (listOf(
                                "kind" to kind.name,
                                "triangleMode" to triangleMode.name,
                                "circleMode" to circleMode.name,
                                "rhombusMode" to rhombusMode.name,
                                "polygonMode" to polygonMode.name,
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

        val formula = formulaFor(kind, triangleMode, circleMode, rhombusMode, polygonMode)
        FormulaCard(
            formula = formula.formula,
            explanation = formula.explanation,
            variables = formula.variables,
        )

        InfoNote(stringResource(R.string.tools_misc_info_diagram_shapes))
    }
}

private class ShapeOutcome(
    val result: ShapeResult?,
    val error: String?,
    val inputSummary: String,
    /** Optional additive carrier; the English [error] remains the fallback. */
    val errorL10n: EngineErrorMessage? = null,
    /** Unit label captured at Calculate time (20-F08); "" on error outcomes. */
    val unitLabel: String = "",
)

private class FormulaSpec(
    val formula: String,
    val explanation: String,
    val variables: List<Pair<String, String>>,
)

// ------------------------------------------------------------------ inputs

@Composable
private fun fieldsFor(
    kind: ShapeKind,
    triangleMode: TriangleMode,
    circleMode: CircleMode,
    rhombusMode: RhombusMode,
    polygonMode: PolygonMode,
): List<ShapeField> = when (kind) {
    ShapeKind.SQUARE -> listOf(ShapeField("side", stringResource(R.string.tools_misc_field_side_s)))
    ShapeKind.RECTANGLE -> listOf(
        ShapeField("width", stringResource(R.string.tools_misc_field_width_w)),
        ShapeField("height", stringResource(R.string.tools_misc_field_height_h)),
    )
    ShapeKind.TRIANGLE -> when (triangleMode) {
        TriangleMode.BASE_HEIGHT -> listOf(
            ShapeField("base", stringResource(R.string.tools_misc_field_base_b)),
            ShapeField("height", stringResource(R.string.tools_misc_field_height_h)),
        )
        TriangleMode.THREE_SIDES -> listOf(
            ShapeField("sideA", stringResource(R.string.tools_misc_field_side_a)),
            ShapeField("sideB", stringResource(R.string.tools_misc_field_side_b)),
            ShapeField("sideC", stringResource(R.string.tools_misc_field_side_c)),
        )
        TriangleMode.TWO_SIDES_INCLUDED_ANGLE -> listOf(
            ShapeField("sideA", stringResource(R.string.tools_misc_field_side_a)),
            ShapeField("sideB", stringResource(R.string.tools_misc_field_side_b)),
            ShapeField("angle", stringResource(R.string.tools_misc_field_included_angle_c)),
        )
    }
    ShapeKind.EQUILATERAL_TRIANGLE -> listOf(
        ShapeField("side", stringResource(R.string.tools_misc_field_side_s)),
    )
    ShapeKind.PARALLELOGRAM -> listOf(
        ShapeField("base", stringResource(R.string.tools_misc_field_base_b)),
        ShapeField("height", stringResource(R.string.tools_misc_field_height_h)),
        ShapeField("side", stringResource(R.string.tools_misc_field_slanted_side_a), optional = true),
    )
    ShapeKind.RHOMBUS -> when (rhombusMode) {
        RhombusMode.DIAGONALS -> listOf(
            ShapeField("diagP", stringResource(R.string.tools_misc_field_diagonal_p)),
            ShapeField("diagQ", stringResource(R.string.tools_misc_field_diagonal_q)),
        )
        RhombusMode.SIDE_ANGLE -> listOf(
            ShapeField("side", stringResource(R.string.tools_misc_field_side_a)),
            ShapeField("angle", stringResource(R.string.tools_misc_field_angle_theta)),
        )
    }
    ShapeKind.TRAPEZOID -> listOf(
        ShapeField("baseA", stringResource(R.string.tools_misc_field_base_a)),
        ShapeField("baseB", stringResource(R.string.tools_misc_field_base_b)),
        ShapeField("height", stringResource(R.string.tools_misc_field_height_h)),
        ShapeField("leg1", stringResource(R.string.tools_misc_field_leg_1), optional = true),
        ShapeField("leg2", stringResource(R.string.tools_misc_field_leg_2), optional = true),
    )
    ShapeKind.CIRCLE -> when (circleMode) {
        CircleMode.RADIUS -> listOf(ShapeField("radius", stringResource(R.string.tools_misc_field_radius_r)))
        CircleMode.DIAMETER -> listOf(
            ShapeField("diameter", stringResource(R.string.tools_misc_field_diameter_d)),
        )
        CircleMode.CIRCUMFERENCE -> listOf(
            ShapeField("circumference", stringResource(R.string.tools_misc_field_circumference_c)),
        )
    }
    ShapeKind.SEMICIRCLE -> listOf(
        ShapeField("radius", stringResource(R.string.tools_misc_field_radius_r)),
    )
    ShapeKind.ELLIPSE -> listOf(
        ShapeField("semiMajor", stringResource(R.string.tools_misc_field_semi_axis_a)),
        ShapeField("semiMinor", stringResource(R.string.tools_misc_field_semi_axis_b)),
    )
    ShapeKind.REGULAR_POLYGON -> when (polygonMode) {
        PolygonMode.SIDE -> listOf(
            ShapeField("sides", stringResource(R.string.tools_misc_field_number_of_sides)),
            ShapeField("side", stringResource(R.string.tools_misc_field_side_s)),
        )
        PolygonMode.CIRCUMRADIUS -> listOf(
            ShapeField("sides", stringResource(R.string.tools_misc_field_number_of_sides)),
            ShapeField("circumradius", stringResource(R.string.tools_misc_field_circumradius_r)),
        )
    }
}

@Composable
private fun fieldError(field: ShapeField, raw: String): String? {
    if (raw.isEmpty()) return null
    if (field.id == "sides") {
        val sides = Num.parseIntOrNull(raw)
            ?: return stringResource(R.string.tools_misc_error_whole_number)
        if (sides < BigInteger.valueOf(3)) {
            return stringResource(R.string.tools_misc_error_polygon_min_sides)
        }
        if (sides > BigInteger.valueOf(10_000)) {
            return stringResource(R.string.tools_misc_error_polygon_max_sides)
        }
        return null
    }
    val value = Num.parseOrNull(raw)
        ?: return stringResource(R.string.tools_misc_error_enter_valid_number)
    if (value.signum() <= 0) {
        return stringResource(R.string.tools_misc_error_must_be_positive, field.label)
    }
    return null
}

// ------------------------------------------------------------- calculation

private fun compute(
    kind: ShapeKind,
    triangleMode: TriangleMode,
    circleMode: CircleMode,
    rhombusMode: RhombusMode,
    polygonMode: PolygonMode,
    values: Map<String, BigDecimal>,
    sides: Int,
): CalcResult<ShapeResult> = when (kind) {
    ShapeKind.SQUARE -> ShapeEngine.square(values.getValue("side"))
    ShapeKind.RECTANGLE -> ShapeEngine.rectangle(values.getValue("width"), values.getValue("height"))
    ShapeKind.TRIANGLE -> when (triangleMode) {
        TriangleMode.BASE_HEIGHT ->
            ShapeEngine.triangleBaseHeight(values.getValue("base"), values.getValue("height"))
        TriangleMode.THREE_SIDES -> ShapeEngine.triangleThreeSides(
            values.getValue("sideA"),
            values.getValue("sideB"),
            values.getValue("sideC"),
        )
        TriangleMode.TWO_SIDES_INCLUDED_ANGLE -> ShapeEngine.triangleTwoSidesAngle(
            values.getValue("sideA"),
            values.getValue("sideB"),
            values.getValue("angle"),
        )
    }
    ShapeKind.EQUILATERAL_TRIANGLE -> ShapeEngine.equilateralTriangle(values.getValue("side"))
    ShapeKind.PARALLELOGRAM -> ShapeEngine.parallelogram(
        values.getValue("base"),
        values.getValue("height"),
        values["side"],
    )
    ShapeKind.RHOMBUS -> when (rhombusMode) {
        RhombusMode.DIAGONALS ->
            ShapeEngine.rhombusFromDiagonals(values.getValue("diagP"), values.getValue("diagQ"))
        RhombusMode.SIDE_ANGLE ->
            ShapeEngine.rhombusFromSideAngle(values.getValue("side"), values.getValue("angle"))
    }
    ShapeKind.TRAPEZOID -> ShapeEngine.trapezoid(
        values.getValue("baseA"),
        values.getValue("baseB"),
        values.getValue("height"),
        values["leg1"],
        values["leg2"],
    )
    ShapeKind.CIRCLE -> ShapeEngine.circle(
        circleMode,
        when (circleMode) {
            CircleMode.RADIUS -> values.getValue("radius")
            CircleMode.DIAMETER -> values.getValue("diameter")
            CircleMode.CIRCUMFERENCE -> values.getValue("circumference")
        },
    )
    ShapeKind.SEMICIRCLE -> ShapeEngine.semicircle(values.getValue("radius"))
    ShapeKind.ELLIPSE -> ShapeEngine.ellipse(values.getValue("semiMajor"), values.getValue("semiMinor"))
    ShapeKind.REGULAR_POLYGON -> when (polygonMode) {
        PolygonMode.SIDE -> ShapeEngine.regularPolygonFromSide(sides, values.getValue("side"))
        PolygonMode.CIRCUMRADIUS ->
            ShapeEngine.regularPolygonFromCircumradius(sides, values.getValue("circumradius"))
    }
}

private fun summarize(
    context: Context,
    fields: List<ShapeField>,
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
private fun formulaFor(
    kind: ShapeKind,
    triangleMode: TriangleMode,
    circleMode: CircleMode,
    rhombusMode: RhombusMode,
    polygonMode: PolygonMode,
): FormulaSpec = when (kind) {
    ShapeKind.SQUARE -> FormulaSpec(
        "A = s²    P = 4s    d = s√2",
        stringResource(R.string.explain_geometry_shape_square_explanation, "s"),
        listOf(
            "s" to stringResource(R.string.tools_misc_var_side_length),
            "A" to stringResource(R.string.tools_misc_var_area),
            "P" to stringResource(R.string.tools_misc_var_perimeter),
            "d" to stringResource(R.string.tools_misc_var_diagonal_irrational),
        ),
    )
    ShapeKind.RECTANGLE -> FormulaSpec(
        "A = w × h    P = 2(w + h)    d = √(w² + h²)",
        stringResource(R.string.explain_geometry_shape_rectangle_explanation, "w", "h"),
        listOf(
            "w" to stringResource(R.string.tools_misc_var_width),
            "h" to stringResource(R.string.tools_misc_var_height),
            "d" to stringResource(R.string.tools_misc_var_diagonal),
        ),
    )
    ShapeKind.TRIANGLE -> when (triangleMode) {
        TriangleMode.BASE_HEIGHT -> FormulaSpec(
            "A = ½ × b × h",
            stringResource(R.string.explain_geometry_shape_triangle_base_height_explanation),
            listOf(
                "b" to stringResource(R.string.tools_misc_var_base),
                "h" to stringResource(R.string.tools_misc_var_perpendicular_height),
                "A" to stringResource(R.string.tools_misc_var_area),
            ),
        )
        TriangleMode.THREE_SIDES -> FormulaSpec(
            "s = (a + b + c)/2    A = √(s(s − a)(s − b)(s − c))",
            stringResource(R.string.explain_geometry_shape_triangle_three_sides_explanation),
            listOf(
                "a, b, c" to stringResource(R.string.tools_misc_var_side_lengths),
                "s" to stringResource(R.string.tools_misc_var_semi_perimeter),
                "A" to stringResource(R.string.tools_misc_var_area),
            ),
        )
        TriangleMode.TWO_SIDES_INCLUDED_ANGLE -> FormulaSpec(
            "A = ½ab·sin C    c = √(a² + b² − 2ab·cos C)",
            stringResource(R.string.explain_geometry_shape_triangle_two_sides_angle_explanation),
            listOf(
                "a, b" to stringResource(R.string.tools_misc_var_two_known_sides),
                "C" to stringResource(R.string.tools_misc_var_angle_between),
                "c" to stringResource(R.string.tools_misc_var_third_side),
            ),
        )
    }
    ShapeKind.EQUILATERAL_TRIANGLE -> FormulaSpec(
        "A = (√3/4)s²    P = 3s    h = (√3/2)s    r = s√3/6    R = s√3/3",
        stringResource(R.string.explain_geometry_shape_equilateral_triangle_explanation, "s"),
        listOf(
            "s" to stringResource(R.string.tools_misc_var_side_length),
            "h" to stringResource(R.string.tools_misc_var_height),
            "r" to stringResource(R.string.tools_misc_var_inradius),
            "R" to stringResource(R.string.tools_misc_var_circumradius),
        ),
    )
    ShapeKind.PARALLELOGRAM -> FormulaSpec(
        "A = b × h    P = 2(b + a)",
        stringResource(R.string.explain_geometry_shape_parallelogram_explanation),
        listOf(
            "b" to stringResource(R.string.tools_misc_var_base),
            "h" to stringResource(R.string.tools_misc_var_height),
            "a" to stringResource(R.string.tools_misc_var_slanted_side),
            "A" to stringResource(R.string.tools_misc_var_area),
        ),
    )
    ShapeKind.RHOMBUS -> when (rhombusMode) {
        RhombusMode.DIAGONALS -> FormulaSpec(
            "A = p·q/2    a = √((p/2)² + (q/2)²)    P = 4a",
            stringResource(
                R.string.explain_geometry_shape_rhombus_diagonals_explanation,
                "p",
                "q",
            ),
            listOf(
                "p, q" to stringResource(R.string.tools_misc_var_diagonals),
                "a" to stringResource(R.string.tools_misc_var_side_length),
                "A" to stringResource(R.string.tools_misc_var_area),
            ),
        )
        RhombusMode.SIDE_ANGLE -> FormulaSpec(
            "A = a²·sin θ    d± = a√(2 ± 2cos θ)    P = 4a",
            stringResource(
                R.string.explain_geometry_shape_rhombus_side_angle_explanation,
                "a",
                "θ",
                "2a·cos(θ/2)",
                "2a·sin(θ/2)",
            ),
            listOf(
                "a" to stringResource(R.string.tools_misc_var_side_length),
                "θ" to stringResource(R.string.tools_misc_var_interior_angle),
                "d±" to stringResource(R.string.tools_misc_var_two_diagonals),
            ),
        )
    }
    ShapeKind.TRAPEZOID -> FormulaSpec(
        "A = (a + b)/2 × h    P = a + b + c + d",
        stringResource(
            R.string.explain_geometry_shape_trapezoid_explanation,
            "a",
            "b",
            "h",
            "c",
            "d",
        ),
        listOf(
            "a, b" to stringResource(R.string.tools_misc_var_parallel_sides),
            "h" to stringResource(R.string.tools_misc_var_height_between),
            "c, d" to stringResource(R.string.tools_misc_var_legs),
            "A" to stringResource(R.string.tools_misc_var_area),
        ),
    )
    ShapeKind.CIRCLE -> FormulaSpec(
        "A = πr²    C = 2πr    d = 2r",
        stringResource(R.string.explain_geometry_shape_circle_explanation, "r"),
        listOf(
            "r" to stringResource(R.string.tools_misc_var_radius),
            "d" to stringResource(R.string.tools_misc_var_diameter),
            "C" to stringResource(R.string.tools_misc_var_circumference),
            "A" to stringResource(R.string.tools_misc_var_area),
        ),
    )
    ShapeKind.SEMICIRCLE -> FormulaSpec(
        "A = πr²/2    arc = πr    P = πr + 2r",
        stringResource(R.string.explain_geometry_shape_semicircle_explanation),
        listOf(
            "r" to stringResource(R.string.tools_misc_var_radius),
            "arc" to stringResource(R.string.explain_geometry_shape_semicircle_var_arc),
            "A" to stringResource(R.string.tools_misc_var_area),
            "P" to stringResource(R.string.tools_misc_var_perimeter_arc_diameter),
        ),
    )
    ShapeKind.ELLIPSE -> FormulaSpec(
        "A = πab    P ≈ π[3(a + b) − √((3a + b)(a + 3b))]",
        stringResource(R.string.explain_geometry_shape_ellipse_explanation, "a", "b"),
        listOf(
            "a" to stringResource(R.string.tools_misc_var_semi_axis_horizontal),
            "b" to stringResource(R.string.tools_misc_var_semi_axis_vertical),
            "A" to stringResource(R.string.tools_misc_var_area),
            "P" to stringResource(R.string.tools_misc_var_perimeter),
        ),
    )
    ShapeKind.REGULAR_POLYGON -> when (polygonMode) {
        PolygonMode.SIDE -> FormulaSpec(
            "A = (n/4)s²·cot(π/n)    P = n·s    ρ = s/(2·tan(π/n))",
            stringResource(R.string.explain_geometry_shape_polygon_side_explanation, "n", "s"),
            listOf(
                "n" to stringResource(R.string.tools_misc_var_number_of_sides),
                "s" to stringResource(R.string.tools_misc_var_side_length),
                "ρ" to stringResource(R.string.tools_misc_var_apothem),
                "A" to stringResource(R.string.tools_misc_var_area),
            ),
        )
        PolygonMode.CIRCUMRADIUS -> FormulaSpec(
            "A = (n/2)R²·sin(2π/n)    s = 2R·sin(π/n)",
            stringResource(
                R.string.explain_geometry_shape_polygon_circumradius_explanation,
                "n",
                "R",
            ),
            listOf(
                "n" to stringResource(R.string.tools_misc_var_number_of_sides),
                "R" to stringResource(R.string.tools_misc_var_circumradius),
                "s" to stringResource(R.string.tools_misc_var_side_length),
                "A" to stringResource(R.string.tools_misc_var_area),
            ),
        )
    }
}


private fun str(context: Context, @StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
