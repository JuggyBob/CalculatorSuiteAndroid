package com.calcsuite.ui.tools.calculus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.advanced.ComplexAnalysis
import com.calcsuite.engine.advanced.ComplexNum
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.formatReal
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.Node
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.EngineErrorKeysCalculus
import com.calcsuite.ui.i18n.localizedCalculusString
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.tools.ToolArgs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill

/**
 * The Complex Analysis tool.
 *
 * It has two halves that are kept apart: a calculator for complex numbers,
 * which is exact arithmetic, and a workspace for complex functions, where the
 * answers are numerical and the limits of each method are stated.
 */
@Composable
fun ComplexToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        ComplexToolContent(args)
    }
}

/**
 * The mode a handed-over AI `operation` opens on (Batch F slice 25,
 * 25-F18). The executor's two operations both belong to the Function
 * section: it evaluates the function at the point and, on the same pass,
 * recomputes the Cauchy-Riemann check, so a `cauchy_riemann` hand-over
 * lands on the section that shows that check instead of the arithmetic
 * calculator. Anything else (or nothing) keeps the Calculator default.
 */
internal fun complexModeForOperationPrefill(operation: String?): String =
    when (operation?.trim()?.lowercase()?.replace("-", "_")) {
        "evaluate", "cauchy_riemann" -> "Function"
        else -> "Calculator"
    }

/** The content of the tool, without the scaffold. */
@Composable
fun ComplexToolContent(args: ToolArgs) {
    var modeName by rememberSaveable {
        mutableStateOf(complexModeForOperationPrefill(args.prefill("operation")))
    }
    val mode = modeName

    FormulaCard(
        formula = "z = a + bi\n" +
            "|z| = √(a² + b²)\n" +
            "arg z = atan2(b, a)\n" +
            "z = |z|·e^(i·arg z)\n" +
            "e^(iθ) = cos θ + i·sin θ",
        explanation = stringResource(R.string.tools_calculus_complex_formula_explanation),
        variables = listOf(
            "a, b" to stringResource(R.string.tools_calculus_complex_symbol_parts),
            "|z|" to stringResource(R.string.tools_calculus_complex_symbol_modulus),
            "arg z" to stringResource(R.string.tools_calculus_complex_symbol_argument),
        ),
    )

    SegmentedChoice(
        options = listOf(
            "Calculator" to stringResource(R.string.tools_calculus_complex_mode_calculator),
            "Function" to stringResource(R.string.tools_calculus_complex_mode_function),
            "Contour" to stringResource(R.string.tools_calculus_complex_mode_contour),
            "Residue" to stringResource(R.string.tools_calculus_complex_mode_residue),
        ),
        selected = mode,
        onSelect = { modeName = it },
        label = stringResource(R.string.tools_calculus_complex_what_to_do_label),
    )

    when (mode) {
        "Calculator" -> CalculatorSection(args)
        "Function" -> FunctionSection(args)
        "Contour" -> ContourSection(args)
        "Residue" -> ResidueSection(args)
    }
}

/**
 * The complex-number calculator.
 */
@Composable
private fun CalculatorSection(args: ToolArgs) {
    var realA by rememberSaveable { mutableStateOf("3") }
    var imagA by rememberSaveable { mutableStateOf("4") }
    var realB by rememberSaveable { mutableStateOf("1") }
    var imagB by rememberSaveable { mutableStateOf("2") }
    var operation by rememberSaveable { mutableStateOf("Add") }
    var power by rememberSaveable { mutableStateOf("2") }

    val a = ComplexNum(realA.trim().toDoubleOrNull() ?: 0.0, imagA.trim().toDoubleOrNull() ?: 0.0)
    val b = ComplexNum(realB.trim().toDoubleOrNull() ?: 0.0, imagB.trim().toDoubleOrNull() ?: 0.0)

    SectionCard(title = stringResource(R.string.tools_calculus_complex_two_numbers_title)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_real_a_label),
                value = realA,
                onValueChange = { realA = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_imag_a_label),
                value = imagA,
                onValueChange = { imagA = it },
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_real_b_label),
                value = realB,
                onValueChange = { realB = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_imag_b_label),
                value = imagB,
                onValueChange = { imagB = it },
                modifier = Modifier.weight(1f),
            )
        }
        SegmentedChoice(
            options = listOf(
                "Add" to "a + b",
                "Subtract" to "a − b",
                "Multiply" to "a · b",
                "Divide" to "a ÷ b",
                "Power" to "aⁿ",
            ),
            selected = operation,
            onSelect = { operation = it },
            label = stringResource(R.string.tools_calculus_complex_operation_label),
        )
        if (operation == "Power") {
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_exponent_label),
                value = power,
                onValueChange = { power = it },
                integerOnly = true,
            )
        }
    }

    val parsedExponent = power.trim().toIntOrNull()
    val validPowerExponent = parsedExponent?.let { ComplexNum.isValidPowerExponent(it) } == true
    val result = when (operation) {
        "Add" -> a + b
        "Subtract" -> a - b
        "Multiply" -> a * b
        "Divide" -> if (b.isZero) null else a / b
        else -> if (validPowerExponent) a.pow(parsedExponent!!) else null
    }

    val resultText = result?.takeIf { it.isFinite }?.cartesian() ?: "not defined"

    if (result == null) {
        ErrorNotice(
            if (operation == "Power") {
                "Enter a whole-number exponent between -${ComplexNum.MAX_POWER_EXPONENT} and ${ComplexNum.MAX_POWER_EXPONENT}."
            } else {
                stringResource(R.string.tools_calculus_complex_division_undefined)
            },
        )
    } else if (!result.isFinite) {
        ErrorNotice("The result is not finite.")
    } else {
        ResultCard(
            label = operation,
            value = result.cartesian(),
            caption = result.polar(),
            onCopy = { copied -> args.onRecord("z = ${result.cartesian()}", copied) },
            copyValue = result.cartesian(),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_real_part_label),
            value = formatReal(result.re),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_imaginary_part_label),
            value = formatReal(result.im),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_modulus_label),
            value = formatReal(result.modulus),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_argument_label),
            value = "${formatReal(result.argument * 180 / Math.PI)}°",
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_polar_form_label),
            value = result.polarRectangular(),
        )
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_conjugate_label),
            value = result.conjugate.cartesian(),
        )
    }

    SectionCard(title = stringResource(R.string.tools_calculus_complex_powers_roots_title)) {
        val rootCount = parsedExponent?.takeIf { ComplexNum.isValidRootCount(it) }
        ResultRow(label = "a²", value = finiteComplexText(a.pow(2)))
        ResultRow(label = "a³", value = finiteComplexText(a.pow(3)))
        if (validPowerExponent) {
            ResultRow(label = "aⁿ (n = $parsedExponent)", value = finiteComplexText(a.pow(parsedExponent!!)))
        } else {
            ErrorNotice(
                "Enter a whole-number exponent between -${ComplexNum.MAX_POWER_EXPONENT} and ${ComplexNum.MAX_POWER_EXPONENT}.",
            )
        }
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_principal_square_root_label),
            value = finiteComplexText(a.sqrt()),
        )
        if (rootCount != null) {
            val roots = a.roots(rootCount)
            ResultRow(
                label = pluralStringResource(
                    R.plurals.tools_calculus_complex_all_nth_roots, rootCount, rootCount,
                ),
                value = roots.joinToString("   ") { finiteComplexText(it) },
            )
        } else {
            ErrorNotice("Enter a whole-number root count between 1 and ${ComplexNum.MAX_ROOTS}.")
        }
        ResultRow(label = "e^(ia)", value = finiteComplexText(a.exp()))
        ResultRow(
            label = stringResource(R.string.tools_calculus_complex_principal_log_label),
            value = finiteComplexText(a.ln()),
        )
    }

    ExplanationCards(
        Explanation(
            definition = "Complex arithmetic extends the real numbers by adding an " +
                "imaginary part, with i² = −1. It is what the plane, the " +
                "polynomials and the exponential function need.",
            formula = "z = a + bi   ·   z·w = (ac − bd) + (ad + bc)i   ·   " +
                "z/w = z·w̄ / |w|²",
            symbols = listOf(
                "i" to "the imaginary unit, with i² = −1",
                "z̄" to "the conjugate of z, which is a − bi",
            ),
            conditions = listOf(
                "Division needs a non-zero divisor.",
            ),
            method = "The rules are the ordinary rules of arithmetic, with i² = −1 kept " +
                "track of, and the denominator is rationalised by multiplying by the " +
                "conjugate.",
            steps = listOf(
                "a = ${a.cartesian()} and b = ${b.cartesian()}.",
                "The result is $resultText.",
            ),
            interpretation = "The modulus is the distance from the origin and the " +
                "argument is the angle, so a complex number is a point and a length " +
                "with a direction.",
            verification = null,
            limitations = "The logarithm, the roots and the powers are all taken on the " +
                "principal branch, so a value with an imaginary part between −π and π. " +
                "The other values differ by multiples of 2πi.",
            l10n = CalculusExplanationL10n.complexArithmetic(
                a.cartesian(), b.cartesian(), resultText,
            ),
        ),
    )
}

/**
 * The complex-function workspace: evaluation, the Cauchy–Riemann check and
 * the picture.
 */
@Composable
private fun FunctionSection(args: ToolArgs) {
    var functionText by rememberSaveable {
        mutableStateOf(args.prefill("functionText", "expression") ?: "z^2")
    }
    var pointReal by rememberSaveable {
        mutableStateOf(args.prefill("pointReal") ?: "1")
    }
    var pointImag by rememberSaveable {
        mutableStateOf(args.prefill("pointImag") ?: "1")
    }
    var view by remember { mutableStateOf(PlotViewport(span = 8.0)) }

    val parsed = remember(functionText) {
        when (val result = CalculusParser.parse(functionText)) {
            is CalcResult.Ok -> result.value
            is CalcResult.Err -> null
        }
    }
    val parseError = remember(functionText) {
        when (val result = CalculusParser.parse(functionText)) {
            is CalcResult.Ok -> null
            is CalcResult.Err -> result.error
        }
    }

    var outcome by remember { mutableStateOf<CalcResult<Pair<ComplexNum, ComplexAnalysis.CauchyRiemannCheck?>>?>(null) }
    LaunchedEffect(parsed, pointReal, pointImag) {
        if (parsed == null) {
            outcome = null
            return@LaunchedEffect
        }
        val point = ComplexNum(
            pointReal.trim().toDoubleOrNull() ?: 0.0,
            pointImag.trim().toDoubleOrNull() ?: 0.0,
        )
        outcome = withContext(Dispatchers.Default) {
            val value = ComplexAnalysis.evaluate(parsed, "z", point)
            val check = ComplexAnalysis.cauchyRiemann(parsed, "z", point)
            if (value == null) {
                CalcResult.Err(
                    com.calcsuite.core.CalcError(
                        com.calcsuite.core.ErrorKind.Domain,
                        "The function has no value at that point.",
                        EngineErrorMessage(EngineErrorKeysCalculus.COMPLEX_NO_VALUE_AT_POINT),
                    ),
                )
            } else {
                CalcResult.Ok(value to check)
            }
        }
    }

    SectionCard(title = stringResource(R.string.tools_calculus_the_function_title)) {
        PlainField(
            label = "f(z) =",
            value = functionText,
            onValueChange = { functionText = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_complex_placeholder_z2),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_real_part_of_z_label),
                value = pointReal,
                onValueChange = { pointReal = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_imaginary_part_of_z_label),
                value = pointImag,
                onValueChange = { pointImag = it },
                modifier = Modifier.weight(1f),
            )
        }
        parseError?.let { ErrorNotice(localizedEngineError(it)) }
        InfoNote(stringResource(R.string.tools_calculus_complex_function_note))
    }

    when (val current = outcome) {
        null -> if (parseError == null) InfoNote(stringResource(R.string.tools_calculus_working))
        is CalcResult.Err -> ErrorNotice(localizedEngineError(current.error))
        is CalcResult.Ok -> {
            val (value, check) = current.value
            ResultCard(
                label = "f(z)",
                value = value.cartesian(),
                caption = value.polar(),
            )
            ResultRow(
                label = stringResource(R.string.tools_calculus_complex_modulus_label),
                value = formatReal(value.modulus),
            )
            ResultRow(
                label = stringResource(R.string.tools_calculus_complex_argument_label),
                value = "${formatReal(value.argument * 180 / Math.PI)}°",
            )
            if (check != null) {
                ResultRow(
                    label = stringResource(R.string.tools_calculus_complex_cauchy_residual_label),
                    value = formatReal(check.residual),
                )
                ResultRow(
                    label = "uₓ, u_y",
                    value = "${formatReal(check.ux)}, ${formatReal(check.uy)}",
                )
                ResultRow(
                    label = "vₓ, v_y",
                    value = "${formatReal(check.vx)}, ${formatReal(check.vy)}",
                )
            }
            ExplanationCards(
                Explanation(
                    definition = "A complex function is holomorphic where it can be " +
                        "differentiated as a complex function. The Cauchy–Riemann " +
                        "equations are the condition for that.",
                    formula = "uₓ = v_y   and   u_y = −vₓ",
                    symbols = listOf(
                        "u, v" to "the real and imaginary parts of the function",
                    ),
                    conditions = listOf(
                        "The function has to be defined and differentiable in a " +
                            "neighbourhood of the point, away from any branch cut.",
                    ),
                    method = "The four partial derivatives are taken by finite " +
                        "differences with a small step, and the two sides of each " +
                        "equation are compared.",
                    steps = listOf(
                        "The function was evaluated at the point, and the partial " +
                            "derivatives were taken with a step of " +
                            (check?.step?.let { formatReal(it) } ?: "1e-5") + ".",
                        "The residual |uₓ − v_y| + |u_y + vₓ| is " +
                            (check?.let { formatReal(it.residual) } ?: "not available") + ".",
                    ),
                    interpretation = "When the residual is small the two equations hold " +
                        "to within the precision of the check, which is what you would " +
                        "expect of a function that is holomorphic there.",
                    verification = "The residual is a direct numerical check of the two " +
                        "equations at that point.",
                    limitations = "This is a numerical check at one point, not a proof. A " +
                        "single point where the equations happen to hold says nothing " +
                        "about the function elsewhere, and the finite differences can " +
                        "be fooled by a function that is not differentiable.",
                    l10n = CalculusExplanationL10n.complexHolomorphic(
                        check?.step?.let { formatReal(it) } ?: "1e-5",
                        check?.let { formatReal(it.residual) } ?: "not available",
                    ),
                ),
            )
        }
    }

    // The picture: the image of a circle under the function.
    SectionCard(title = stringResource(R.string.tools_calculus_complex_plane_title)) {
        // The circle that is mapped is fixed: it is the unit circle about
        // the origin, so that moving the picture only shows a different
        // part of the same image and never changes the function.
        // 29-4: keep failed samples in the sequence and split into pieces
        // at them, so no chord is drawn across a pole or branch jump.
        val image = remember(parsed) {
            if (parsed == null) {
                emptyList()
            } else {
                val steps = 160
                val samples = (0..steps).map { i ->
                    val angle = 2 * Math.PI * i / steps
                    // The unit circle, which is the standard curve to map.
                    val z = ComplexNum(Math.cos(angle), Math.sin(angle))
                    ComplexAnalysis.evaluate(parsed, "z", z)
                }
                splitComplexPieces(samples)
            }
        }
        ComplexPlaneView(
            points = listOf(
                ComplexNum(0.0, 0.0) to Color(0xFFFFC46B),
            ),
            curves = image,
            view = view,
            onViewChange = { view = it },
            // A square picture, so the complex plane is not stretched.
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { view = PlotViewport(span = 8.0) }) {
                Text(stringResource(R.string.tools_calculus_reset_view))
            }
        }
        Text(
            stringResource(R.string.tools_calculus_complex_plane_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The contour integral.
 */
@Composable
private fun ContourSection(args: ToolArgs) {
    var functionText by rememberSaveable { mutableStateOf("1/z") }
    var xText by rememberSaveable { mutableStateOf("cos(t)") }
    var yText by rememberSaveable { mutableStateOf("sin(t)") }
    var from by rememberSaveable { mutableStateOf("0") }
    var to by rememberSaveable { mutableStateOf("6.283185307179586") }
    var view by remember { mutableStateOf(PlotViewport(span = 8.0)) }

    val parsed = remember(functionText) {
        when (val result = CalculusParser.parse(functionText)) {
            is CalcResult.Ok -> result.value
            is CalcResult.Err -> null
        }
    }
    val curveX = remember(xText) {
        when (val result = CalculusParser.parse(xText)) {
            is CalcResult.Ok -> result.value
            is CalcResult.Err -> null
        }
    }
    val curveY = remember(yText) {
        when (val result = CalculusParser.parse(yText)) {
            is CalcResult.Ok -> result.value
            is CalcResult.Err -> null
        }
    }

    var outcome by remember { mutableStateOf<CalcResult<ComplexNum>?>(null) }
    LaunchedEffect(parsed, curveX, curveY, from, to) {
        if (parsed == null || curveX == null || curveY == null) {
            outcome = null
            return@LaunchedEffect
        }
        outcome = withContext(Dispatchers.Default) {
            val contour = ComplexAnalysis.Contour(
                x = curveX,
                y = curveY,
                from = from.trim().toDoubleOrNull() ?: 0.0,
                to = to.trim().toDoubleOrNull() ?: 0.0,
                description = "the curve (x(t), y(t))",
            )
            val value = ComplexAnalysis.contourIntegral(parsed, "z", contour)
            if (value == null) {
                CalcResult.Err(
                    com.calcsuite.core.CalcError(
                        com.calcsuite.core.ErrorKind.Domain,
                        "The integral could not be evaluated along the whole curve.",
                        EngineErrorMessage(EngineErrorKeysCalculus.COMPLEX_CONTOUR_INTEGRAL_FAILED),
                    ),
                )
            } else {
                CalcResult.Ok(value)
            }
        }
    }

    SectionCard(title = stringResource(R.string.tools_calculus_complex_function_contour_title)) {
        PlainField(
            label = "f(z) =",
            value = functionText,
            onValueChange = { functionText = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_complex_placeholder_one_over_z),
        )
        PlainField(
            label = "x(t)",
            value = xText,
            onValueChange = { xText = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_complex_placeholder_cos_t),
        )
        PlainField(
            label = "y(t)",
            value = yText,
            onValueChange = { yText = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_complex_placeholder_sin_t),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_from_t_label),
                value = from,
                onValueChange = { from = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_to_t_label),
                value = to,
                onValueChange = { to = it },
                modifier = Modifier.weight(1f),
            )
        }
        InfoNote(
            stringResource(R.string.tools_calculus_complex_contour_note),
        )
    }

    when (val current = outcome) {
        null -> InfoNote(stringResource(R.string.tools_calculus_working))
        is CalcResult.Err -> ErrorNotice(localizedEngineError(current.error))
        is CalcResult.Ok -> {
            ResultCard(
                label = "∮ f(z) dz",
                value = current.value.cartesian(),
                caption = stringResource(R.string.tools_calculus_complex_contour_caption),
                approx = true,
            )
            ExplanationCards(
                Explanation(
                    definition = "A contour integral adds up the values of a complex " +
                        "function along a curve in the complex plane.",
                    formula = "∮ᴄ f(z) dz = ∫ₐᵇ f(z(t))·z′(t) dt",
                    symbols = listOf(
                        "C" to "the contour, given by z(t)",
                        "z′(t)" to "the derivative of the curve, which carries the " +
                            "direction and the length of each little piece",
                    ),
                    conditions = listOf(
                        "The function has to be defined along the whole contour.",
                        "The result depends on the direction the contour is traversed, " +
                            "and on which contour is taken.",
                    ),
                    method = "The function is pulled back onto the curve, multiplied by " +
                        "the derivative of the curve, and integrated with an adaptive " +
                        "Simpson rule.",
                    steps = listOf(
                        "The curve is (x(t), y(t)) = ($xText, $yText).",
                        "The integral was evaluated to ${current.value.cartesian()}.",
                    ),
                    interpretation = "When the function has a pole inside a simple closed " +
                        "contour, the integral is 2πi times the residue, and the value " +
                        "does not depend on the exact shape of the contour.",
                    verification = null,
                    limitations = "The result is a numerical approximation of the " +
                        "contour integral, not a closed form.",
                    l10n = CalculusExplanationL10n.complexContour(
                        xText, yText, current.value.cartesian(),
                    ),
                ),
            )
        }
    }

    SectionCard(title = stringResource(R.string.tools_calculus_complex_contour_title)) {
        // 29-4: keep failed samples in the sequence and split into pieces
        // at them, so an undefined stretch of the contour is a gap in the
        // picture, not a chord joining its two ends.
        val pieces = remember(curveX, curveY, from, to) {
            if (curveX == null || curveY == null) {
                emptyList()
            } else {
                val steps = 90
                val samples = (0..steps).map { i ->
                    val t = (from.trim().toDoubleOrNull() ?: 0.0) +
                        ((to.trim().toDoubleOrNull() ?: 0.0) - (from.trim().toDoubleOrNull() ?: 0.0)) * i / steps
                    val x = com.calcsuite.engine.calculus.Evaluator.eval(curveX, mapOf("t" to t))
                        .valueOrNull()
                    val y = com.calcsuite.engine.calculus.Evaluator.eval(curveY, mapOf("t" to t))
                        .valueOrNull()
                    if (x == null || y == null || !x.isFinite() || !y.isFinite()) {
                        null
                    } else {
                        ComplexNum(x, y)
                    }
                }
                splitComplexPieces(samples)
            }
        }
        ComplexPlaneView(
            points = emptyList(),
            curves = pieces,
            view = view,
            onViewChange = { view = it },
            // A square picture, so the complex plane is not stretched.
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { view = PlotViewport(span = 8.0) }) {
                Text(stringResource(R.string.tools_calculus_reset_view))
            }
        }
    }
}

/**
 * The residue at a point.
 */
@Composable
private fun ResidueSection(args: ToolArgs) {
    var functionText by rememberSaveable { mutableStateOf("1/z") }
    var pointReal by rememberSaveable { mutableStateOf("0") }
    var pointImag by rememberSaveable { mutableStateOf("0") }

    val parsed = remember(functionText) {
        when (val result = CalculusParser.parse(functionText)) {
            is CalcResult.Ok -> result.value
            is CalcResult.Err -> null
        }
    }

    var outcome by remember { mutableStateOf<CalcResult<ComplexAnalysis.SingularityResult>?>(null) }
    LaunchedEffect(parsed, pointReal, pointImag) {
        if (parsed == null) {
            outcome = null
            return@LaunchedEffect
        }
        outcome = withContext(Dispatchers.Default) {
            val point = ComplexNum(
                pointReal.trim().toDoubleOrNull() ?: 0.0,
                pointImag.trim().toDoubleOrNull() ?: 0.0,
            )
            CalcResult.Ok(ComplexAnalysis.singularity(parsed, "z", point))
        }
    }

    SectionCard(title = stringResource(R.string.tools_calculus_complex_function_point_title)) {
        PlainField(
            label = "f(z) =",
            value = functionText,
            onValueChange = { functionText = it },
            monospace = true,
            placeholder = stringResource(R.string.tools_calculus_complex_placeholder_one_over_z),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_real_part_z0_label),
                value = pointReal,
                onValueChange = { pointReal = it },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.tools_calculus_complex_imaginary_part_z0_label),
                value = pointImag,
                onValueChange = { pointImag = it },
                modifier = Modifier.weight(1f),
            )
        }
    }

    when (val current = outcome) {
        null -> InfoNote(stringResource(R.string.tools_calculus_working))
        is CalcResult.Err -> ErrorNotice(localizedEngineError(current.error))
        is CalcResult.Ok -> {
            val result = current.value
            ResultCard(
                label = stringResource(R.string.tools_calculus_complex_point_label),
                value = localizedCalculusString(
                    ComplexSingularityL10n.label(result.classification),
                    result.classification.label,
                ),
                caption = result.residue?.let {
                stringResource(R.string.tools_calculus_complex_residue_caption, it.cartesian())
            },
            )
            ResultRow(
                label = stringResource(R.string.tools_calculus_complex_order_of_pole_label),
                value = result.order.toString(),
            )
            ExplanationCards(
                Explanation(
                    definition = "A residue is the coefficient of (z − z₀)⁻¹ in the " +
                        "expansion of a function near a pole. It is what the residue " +
                        "theorem counts.",
                    formula = "res(f, z₀) = lim(z→z₀) (z − z₀)ᵏ·f(z), where k is the order " +
                        "of the pole",
                    symbols = listOf(
                        "z₀" to "the point being examined",
                        "k" to "the order of the pole",
                    ),
                    conditions = listOf(
                        "The point has to be a singularity of the function for a residue " +
                            "to matter.",
                    ),
                    method = "The limit of (z − z₀)ᵏ·f(z) is taken along several " +
                        "directions with a shrinking step, and the values are averaged.",
                    steps = result.steps,
                    interpretation = "The residue theorem says that the integral of the " +
                        "function around a simple closed contour is 2πi times the sum of " +
                        "the residues of the poles inside it.",
                    verification = null,
                    limitations = "The residue is a numerical estimate from a limit, and " +
                        "the limit is taken only along a few directions. It is not a " +
                        "symbolic calculation of the coefficient.",
                    l10n = CalculusExplanationL10n.complexResidue(),
                ),
            )
        }
    }
}

/** Non-finite complex results are errors, not ordinary calculator values. */
private fun finiteComplexText(value: ComplexNum): String =
    if (value.isFinite) value.cartesian() else "undefined"
