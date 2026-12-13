package com.calcsuite.ui.tools.calculus

import com.calcsuite.engine.advanced.ExplanationL10n
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.NodePrinter
import com.calcsuite.engine.calculus.multivariable.PointClass

/**
 * Calculus's localisation carriers. Pure Kotlin: stable keys and already
 * formatted arguments only, so providers, engines and JVM tests never need
 * Android. The canonical English fields stay in the providers; the Compose
 * render layer resolves these keys and falls back per field.
 */

/** A field resource key, built from the stable `<tool>_<field>` entry name. */
internal fun cal(entry: String, field: String, vararg args: Any): LocalizedText =
    LocalizedText("explain_calculus_${entry}_${field}", args.toList())

/** Short label for an expression the user may have left blank. */
private fun named(input: String): String = input.trim().ifBlank { "the expression" }

/**
 * The rule label at the head of an engine-produced derivative step.
 *
 * DifferentiationEngine keeps its canonical English step text (JVM tests read
 * it), so this only attaches a resource slot for the prose label. Math notation
 * inside a label is passed as an argument and stays untranslated; an unrecognised
 * label stays opaque and falls back to the English step at render time.
 */
internal fun derivativeRuleStep(variable: String, firstStep: String?): LocalizedText? = when {
    firstStep == null -> null
    firstStep.startsWith("Sum/difference rule:") ->
        cal("derivative", "step_rule_sum_difference")
    firstStep.startsWith("Product rule:") ->
        cal("derivative", "step_rule_product", "(uv)' = u'v + uv'.")
    firstStep.startsWith("Quotient rule:") ->
        cal("derivative", "step_rule_quotient", "(u/v)' = (u'v − uv') / v².")
    firstStep.startsWith("Power/chain rule:") ->
        cal("derivative", "step_rule_power_chain", variable)
    firstStep.startsWith("Chain rule:") ->
        cal("derivative", "step_rule_chain", variable)
    firstStep.startsWith("Derivative of a constant is") ->
        cal("derivative", "step_rule_constant")
    else -> null
}

object CalculusExplanationL10n {

    // ------------------------------------------------------- calculus panels

    fun derivative(
        input: String,
        variable: String,
        engineSteps: Boolean,
        firstStep: String? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.derivative",
        definition = cal("derivative", "definition"),
        symbols = (0..3).map { cal("derivative", "symbol_$it") },
        conditions = (0..2).map { cal("derivative", "condition_$it") },
        method = cal("derivative", "method"),
        // Step 0 is the rule label; step 1 is the printed derivative (notation).
        steps = if (engineSteps) {
            listOf(derivativeRuleStep(variable, firstStep), null)
        } else {
            listOf(cal("derivative", "step_no_result"))
        },
        interpretation = cal("derivative", "interpretation", named(input), variable),
        verification = cal("derivative", "verification", variable),
        limitations = cal("derivative", "limitations"),
    )

    fun integral(
        input: String,
        lowerLimit: String,
        upperLimit: String,
        engineSteps: Boolean,
        zeroWidth: Boolean,
        steps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.integral",
        definition = cal("integral", "definition"),
        symbols = (0..4).map { cal("integral", "symbol_$it") },
        conditions = (0..2).map { cal("integral", "condition_$it") },
        method = cal("integral", "method"),
        steps = if (engineSteps) {
            steps?.map(CalculusStepL10n::step) ?: emptyList()
        } else {
            listOf(cal("integral", "step_no_result"))
        },
        interpretation = cal(
            "integral", "interpretation", named(input), lowerLimit, upperLimit,
        ),
        verification = cal(
            "integral",
            if (zeroWidth) "verification_zero_width" else "verification_simpson",
        ),
        limitations = cal("integral", "limitations"),
    )

    fun limit(
        input: String,
        variable: String,
        point: String,
        engineSteps: Boolean,
        steps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.limit",
        definition = cal("limit", "definition"),
        symbols = (0..3).map { cal("limit", "symbol_$it") },
        conditions = (0..2).map { cal("limit", "condition_$it") },
        method = cal("limit", "method"),
        steps = if (engineSteps) {
            steps?.map(CalculusStepL10n::step) ?: emptyList()
        } else {
            listOf(cal("limit", "step_no_result"))
        },
        interpretation = cal("limit", "interpretation", named(input), variable, point),
        verification = cal("limit", "verification", point),
        limitations = cal("limit", "limitations"),
    )

    fun series(
        input: String,
        variable: String,
        start: String,
        end: String,
        engineSteps: Boolean,
        steps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.series",
        definition = cal("series", "definition"),
        symbols = listOf(
            cal("series", "symbol_0"), cal("series", "symbol_1"),
            cal("series", "symbol_2"), cal("series", "symbol_3"),
            cal("series", "symbol_4", variable),
        ),
        conditions = listOf(
            cal("series", "condition_0", variable),
            cal("series", "condition_1"),
            cal("series", "condition_2"),
        ),
        method = cal("series", "method", variable),
        steps = if (engineSteps) {
            steps?.map(CalculusStepL10n::step) ?: emptyList()
        } else {
            listOf(cal("series", "step_no_result"))
        },
        interpretation = cal("series", "interpretation", named(input)),
        verification = cal("series", "verification", start),
        limitations = cal("series", "limitations"),
    )

    fun taylor(
        input: String,
        variable: String,
        centre: String,
        engineSteps: Boolean,
        steps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.taylor",
        definition = cal("taylor", "definition"),
        symbols = listOf(
            cal("taylor", "symbol_0", centre),
            cal("taylor", "symbol_1"),
            cal("taylor", "symbol_2"),
            cal("taylor", "symbol_3"),
            cal("taylor", "symbol_4"),
        ),
        conditions = (0..2).map { cal("taylor", "condition_$it") },
        method = cal("taylor", "method"),
        steps = if (engineSteps) {
            steps?.map(CalculusStepL10n::step) ?: emptyList()
        } else {
            listOf(cal("taylor", "step_no_result"))
        },
        interpretation = cal("taylor", "interpretation", named(input)),
        verification = cal("taylor", "verification", centre),
        limitations = cal("taylor", "limitations"),
    )

    fun sumProduct(
        input: String,
        variable: String,
        sumSteps: List<String>?,
        productSteps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.sum_product",
        definition = cal("sum_product", "definition"),
        symbols = listOf(
            cal("sum_product", "symbol_0"), cal("sum_product", "symbol_1"),
            cal("sum_product", "symbol_2", variable),
            cal("sum_product", "symbol_3"), cal("sum_product", "symbol_4"),
        ),
        conditions = (0..2).map { cal("sum_product", "condition_$it") },
        method = cal("sum_product", "method"),
        steps = buildList {
            if (sumSteps == null) {
                add(cal("sum_product", "step_no_sum"))
            } else {
                addAll(sumSteps.map(CalculusStepL10n::step))
            }
            productSteps?.let { addAll(it.map(CalculusStepL10n::step)) }
        },
        interpretation = cal("sum_product", "interpretation", named(input)),
        verification = cal("sum_product", "verification"),
        limitations = cal("sum_product", "limitations"),
    )

    fun roots(
        input: String,
        engineSteps: Boolean,
        steps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.roots",
        definition = cal("roots", "definition"),
        symbols = (0..3).map { cal("roots", "symbol_$it") },
        conditions = (0..2).map { cal("roots", "condition_$it") },
        method = cal("roots", "method"),
        steps = if (engineSteps) {
            steps?.map(CalculusStepL10n::step) ?: emptyList()
        } else {
            listOf(cal("roots", "step_no_result"))
        },
        interpretation = cal("roots", "interpretation", named(input)),
        verification = cal("roots", "verification"),
        limitations = cal("roots", "limitations"),
    )

    fun extrema(
        input: String,
        engineSteps: Boolean,
        steps: List<String>? = null,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.extrema",
        definition = cal("extrema", "definition"),
        symbols = (0..3).map { cal("extrema", "symbol_$it") },
        conditions = (0..2).map { cal("extrema", "condition_$it") },
        method = cal("extrema", "method"),
        steps = if (engineSteps) {
            steps?.map(CalculusStepL10n::step) ?: emptyList()
        } else {
            listOf(cal("extrema", "step_no_result"))
        },
        interpretation = cal("extrema", "interpretation", named(input)),
        verification = cal("extrema", "verification"),
        limitations = cal("extrema", "limitations"),
    )

    fun graph(input: String, node: Node?, derivative: Node?): ExplanationL10n {
        val steps = if (node == null) {
            listOf(cal("graph", "step_parse_failure"))
        } else {
            buildList {
                add(cal("graph", "step_plotted", NodePrinter.print(node)))
                derivative?.let { add(cal("graph", "step_derivative", NodePrinter.print(it))) }
            }
        }
        return ExplanationL10n(
            key = "calc.graph",
            definition = cal("graph", "definition"),
            symbols = (0..3).map { cal("graph", "symbol_$it") },
            conditions = (0..2).map { cal("graph", "condition_$it") },
            method = cal("graph", "method"),
            steps = steps,
            interpretation = cal("graph", "interpretation", named(input)),
            verification = cal("graph", "verification"),
            limitations = cal("graph", "limitations"),
        )
    }

    // ----------------------------------------------------------- complex tool

    fun complexArithmetic(aText: String, bText: String, resultText: String): ExplanationL10n =
        ExplanationL10n(
            key = "calc.complex.arithmetic",
            definition = cal("complex_arithmetic", "definition"),
            symbols = (0..1).map { cal("complex_arithmetic", "symbol_$it") },
            conditions = listOf(cal("complex_arithmetic", "condition_0")),
            method = cal("complex_arithmetic", "method"),
            steps = listOf(
                cal("complex_arithmetic", "step_a", aText, bText),
                cal("complex_arithmetic", "step_result", resultText),
            ),
            interpretation = cal("complex_arithmetic", "interpretation"),
            limitations = cal("complex_arithmetic", "limitations"),
        )

    fun complexHolomorphic(stepText: String, residualText: String): ExplanationL10n =
        ExplanationL10n(
            key = "calc.complex.holomorphic",
            definition = cal("complex_holomorphic", "definition"),
            symbols = listOf(cal("complex_holomorphic", "symbol_0")),
            conditions = listOf(cal("complex_holomorphic", "condition_0")),
            method = cal("complex_holomorphic", "method"),
            steps = listOf(
                cal("complex_holomorphic", "step_derivatives", stepText),
                cal("complex_holomorphic", "step_residual", residualText),
            ),
            interpretation = cal("complex_holomorphic", "interpretation"),
            verification = cal("complex_holomorphic", "verification"),
            limitations = cal("complex_holomorphic", "limitations"),
        )

    fun complexContour(xText: String, yText: String, resultText: String): ExplanationL10n =
        ExplanationL10n(
            key = "calc.complex.contour",
            definition = cal("complex_contour", "definition"),
            symbols = (0..1).map { cal("complex_contour", "symbol_$it") },
            conditions = (0..1).map { cal("complex_contour", "condition_$it") },
            method = cal("complex_contour", "method"),
            steps = listOf(
                cal("complex_contour", "step_curve", xText, yText),
                cal("complex_contour", "step_integral", resultText),
            ),
            interpretation = cal("complex_contour", "interpretation"),
            limitations = cal("complex_contour", "limitations"),
        )

    fun complexResidue(): ExplanationL10n = ExplanationL10n(
        key = "calc.complex.residue",
        definition = cal("complex_residue", "definition"),
        symbols = (0..1).map { cal("complex_residue", "symbol_$it") },
        conditions = listOf(cal("complex_residue", "condition_0")),
        method = cal("complex_residue", "method"),
        // The working is the engine's own list of residue steps.
        interpretation = cal("complex_residue", "interpretation"),
        limitations = cal("complex_residue", "limitations"),
    )

    // -------------------------------------------------------------------- PDE

    fun pdeOneDimensional(
        method: String? = null,
        steps: List<String> = emptyList(),
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.pde.1d",
        definition = cal("pde_1d", "definition"),
        symbols = (0..2).map { cal("pde_1d", "symbol_$it") },
        conditions = (0..1).map { cal("pde_1d", "condition_$it") },
        method = method?.let(PdeL10n::method),
        steps = steps.map(PdeL10n::step),
        interpretation = cal("pde_1d", "interpretation"),
        verification = cal("pde_1d", "verification"),
        limitations = cal("pde_1d", "limitations"),
    )

    fun pdeTwoDimensional(
        method: String? = null,
        steps: List<String> = emptyList(),
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.pde.2d",
        definition = cal("pde_2d", "definition"),
        symbols = (0..1).map { cal("pde_2d", "symbol_$it") },
        conditions = (0..1).map { cal("pde_2d", "condition_$it") },
        method = method?.let(PdeL10n::method),
        steps = steps.map(PdeL10n::step),
        interpretation = cal("pde_2d", "interpretation"),
        verification = cal("pde_2d", "verification"),
        limitations = cal("pde_2d", "limitations"),
    )

    // ---------------------------------------------------------------- Fourier

    fun fourierSeries(
        periodText: String,
        a0Text: String,
        cosine: List<String>,
        sine: List<String>,
        rendered: String,
        errorText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.fourier.series",
        definition = cal("fourier_series", "definition"),
        symbols = (0..2).map { cal("fourier_series", "symbol_$it") },
        conditions = (0..1).map { cal("fourier_series", "condition_$it") },
        method = cal("fourier_series", "method"),
        steps = buildList {
            add(cal("fourier_series", "step_basis", periodText))
            add(cal("fourier_series", "step_constant"))
            add(cal("fourier_series", "step_a0", a0Text))
            for (n in cosine.indices) {
                val k = n + 1
                add(cal("fourier_series", "step_a", k, cosine[n]))
                add(cal("fourier_series", "step_b", k, sine[n]))
            }
            add(cal("fourier_series", "step_truncated"))
            add(cal("fourier_series", "step_rendered", rendered))
            add(cal("fourier_series", "step_rms", errorText))
        },
        interpretation = cal("fourier_series", "interpretation"),
        verification = cal("fourier_series", "verification", errorText),
        limitations = cal("fourier_series", "limitations"),
    )

    // amplitudeText is FrequencyBin.magnitude, which since 09-13 carries the
    // single-sided amplitude (|X_k|/n at DC/Nyquist, 2|X_k|/n elsewhere);
    // the step templates say "amplitude", never a bare magnitude.
    fun fourierTransform(
        sampleCount: Int,
        intervalText: String,
        strongestIndex: Int?,
        frequencyText: String?,
        amplitudeText: String?,
        spacingText: String,
    ): ExplanationL10n {
        val steps = mutableListOf<LocalizedText>(
            cal("fourier_transform", "step_samples", sampleCount, intervalText),
            cal("fourier_transform", "step_formula"),
        )
        if (strongestIndex != null && frequencyText != null && amplitudeText != null) {
            steps.add(
                cal(
                    "fourier_transform", "step_largest",
                    strongestIndex, frequencyText, amplitudeText,
                ),
            )
        }
        steps.add(cal("fourier_transform", "step_spacing", spacingText))
        return ExplanationL10n(
            key = "calc.fourier.transform",
            definition = cal("fourier_transform", "definition"),
            symbols = (0..2).map { cal("fourier_transform", "symbol_$it") },
            conditions = (0..2).map { cal("fourier_transform", "condition_$it") },
            method = cal("fourier_transform", "method"),
            steps = steps,
            interpretation = cal("fourier_transform", "interpretation"),
            limitations = cal("fourier_transform", "limitations"),
        )
    }

    // ---------------------------------------------------------- multivariable

    fun multiPartial(
        variable: String,
        multipleOthers: Boolean,
        pointText: String?,
        valueText: String?,
    ): ExplanationL10n {
        // One interpolated derivative line sits between the prose steps.
        val steps = mutableListOf<LocalizedText?>(
            cal(
                "multi_partial",
                if (multipleOthers) "step_hold_plural" else "step_hold_single",
                variable,
            ),
            null,
        )
        if (pointText != null && valueText != null) {
            steps.add(cal("multi_partial", "step_value", pointText, valueText))
        }
        return ExplanationL10n(
            key = "calc.multi.partial",
            definition = cal("multi_partial", "definition"),
            symbols = (0..2).map { cal("multi_partial", "symbol_$it") },
            conditions = (0..1).map { cal("multi_partial", "condition_$it") },
            method = cal("multi_partial", "method"),
            steps = steps,
            interpretation = cal("multi_partial", "interpretation", variable),
            verification = pointText?.let { cal("multi_partial", "verification", it) },
            limitations = cal("multi_partial", "limitations"),
        )
    }

    /**
     * Mixed-partial variant (08-2): [order] differentiations with respect to
     * [variable] first, then one with respect to [secondVariable]. Steps stay
     * positional with the engine's English list: prose, the notation line
     * (null, stays English), then the optional value line.
     */
    fun multiMixedPartial(
        variable: String,
        secondVariable: String,
        order: Int,
        pointText: String?,
        valueText: String?,
    ): ExplanationL10n {
        val steps = mutableListOf<LocalizedText?>(
            if (order == 1) {
                cal("multi_partial_mixed", "step_mixed_hold", variable, secondVariable)
            } else {
                cal(
                    "multi_partial_mixed", "step_mixed_hold_repeated",
                    variable, order, secondVariable,
                )
            },
            null,
        )
        if (pointText != null && valueText != null) {
            steps.add(cal("multi_partial_mixed", "step_value", pointText, valueText))
        }
        return ExplanationL10n(
            key = "calc.multi.partial_mixed",
            definition = cal("multi_partial_mixed", "definition"),
            symbols = (0..3).map { cal("multi_partial_mixed", "symbol_$it") },
            conditions = (0..1).map { cal("multi_partial_mixed", "condition_$it") },
            method = cal("multi_partial_mixed", "method", variable, secondVariable),
            steps = steps,
            interpretation = cal(
                "multi_partial_mixed", "interpretation", variable, secondVariable,
            ),
            verification = pointText?.let {
                cal("multi_partial_mixed", "verification", it)
            },
            limitations = cal("multi_partial_mixed", "limitations"),
        )
    }

    fun multiGradient(
        vectorText: String,
        partialLines: Int,
        pointText: String?,
        valueText: String?,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.gradient",
        definition = cal("multi_gradient", "definition"),
        symbols = listOf(cal("multi_gradient", "symbol_0")),
        conditions = listOf(cal("multi_gradient", "condition_0")),
        method = cal("multi_gradient", "method"),
        steps = buildList {
            add(cal("multi_gradient", "step_intro"))
            // One rendered partial derivative per variable stays in English.
            repeat(partialLines) { add(null) }
            add(cal("multi_gradient", "step_vector", vectorText))
            if (pointText != null && valueText != null) {
                add(cal("multi_gradient", "step_at_point", pointText, valueText))
            } else {
                add(cal("multi_gradient", "step_no_point"))
            }
        },
        interpretation = cal("multi_gradient", "interpretation"),
        verification = pointText?.let { cal("multi_gradient", "verification", it) },
        limitations = cal("multi_gradient", "limitations"),
    )

    fun multiDirectional(normalise: Boolean, pointText: String): ExplanationL10n =
        ExplanationL10n(
            key = "calc.multi.directional",
            definition = cal("multi_directional", "definition"),
            symbols = (0..1).map { cal("multi_directional", "symbol_$it") },
            conditions = (0..1).map { cal("multi_directional", "condition_$it") },
            method = cal("multi_directional", "method"),
            steps = buildList {
                add(
                    cal(
                        "multi_directional",
                        if (normalise) "step_normalised" else "step_as_given",
                    ),
                )
                // The normalised unit-vector line is notation.
                if (normalise) add(null)
                add(cal("multi_directional", "step_dot_product"))
            },
            interpretation = cal("multi_directional", "interpretation"),
            verification = cal("multi_directional", "verification", pointText),
            limitations = cal("multi_directional", "limitations"),
        )

    fun multiJacobian(): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.jacobian",
        definition = cal("multi_jacobian", "definition"),
        symbols = (0..1).map { cal("multi_jacobian", "symbol_$it") },
        conditions = listOf(cal("multi_jacobian", "condition_0")),
        method = cal("multi_jacobian", "method"),
        steps = listOf(cal("multi_jacobian", "step_intro")),
        interpretation = cal("multi_jacobian", "interpretation"),
        limitations = cal("multi_jacobian", "limitations"),
    )

    fun multiHessian(
        pointText: String?,
        determinantText: String?,
        secondDerivativeLines: Int,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.hessian",
        definition = cal("multi_hessian", "definition"),
        symbols = (0..1).map { cal("multi_hessian", "symbol_$it") },
        conditions = (0..1).map { cal("multi_hessian", "condition_$it") },
        method = cal("multi_hessian", "method"),
        steps = buildList {
            add(cal("multi_hessian", "step_intro"))
            // One line per second partial derivative stays in English.
            repeat(secondDerivativeLines) { add(null) }
            if (pointText != null && determinantText != null) {
                    add(cal("multi_hessian", "step_determinant", pointText, determinantText))
                } else {
                    add(cal("multi_hessian", "step_no_point"))
                }
            },
            interpretation = cal("multi_hessian", "interpretation"),
            limitations = cal("multi_hessian", "limitations"),
        )

    fun multiDivergence(
        rendered: String,
        componentLines: Int,
        pointText: String?,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.divergence",
        definition = cal("multi_divergence", "definition"),
        symbols = (0..1).map { cal("multi_divergence", "symbol_$it") },
        conditions = listOf(cal("multi_divergence", "condition_0")),
        method = cal("multi_divergence", "method"),
        steps = buildList {
            repeat(componentLines) { add(null) }
            add(cal("multi_divergence", "step_sum", rendered))
        },
            interpretation = cal("multi_divergence", "interpretation"),
            verification = pointText?.let { cal("multi_divergence", "verification", it) },
            limitations = cal("multi_divergence", "limitations"),
        )

    fun multiCurl(
        pointText: String?,
        valueText: String?,
        componentLines: Int,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.curl",
        definition = cal("multi_curl", "definition"),
        symbols = (0..1).map { cal("multi_curl", "symbol_$it") },
        conditions = listOf(cal("multi_curl", "condition_0")),
        method = cal("multi_curl", "method"),
        steps = buildList {
            add(cal("multi_curl", "step_intro"))
            // The curl formula and each component line stay in English.
            repeat(1 + componentLines) { add(null) }
            if (pointText != null && valueText != null) {
                add(cal("multi_curl", "step_at_point", pointText, valueText))
            }
        },
            interpretation = cal("multi_curl", "interpretation"),
            verification = pointText?.let { cal("multi_curl", "verification", it) },
            limitations = cal("multi_curl", "limitations"),
        )

    fun multiLaplacian(
        rendered: String,
        variableLines: Int,
        pointText: String?,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.laplacian",
        definition = cal("multi_laplacian", "definition"),
        symbols = listOf(cal("multi_laplacian", "symbol_0")),
        conditions = listOf(cal("multi_laplacian", "condition_0")),
        method = cal("multi_laplacian", "method"),
        steps = buildList {
            repeat(variableLines) { add(null) }
            add(cal("multi_laplacian", "step_sum", rendered))
        },
            interpretation = cal("multi_laplacian", "interpretation"),
            verification = pointText?.let { cal("multi_laplacian", "verification", it) },
            limitations = cal("multi_laplacian", "limitations"),
        )

    /** One classified critical point, formatted for the carriers below. */
    data class CriticalPointText(
        val pointText: String,
        val valueText: String,
        val classification: PointClass,
    )

    /**
     * Carrier for one result row "(x, y), f = v — Local minimum" etc. The
     * values list itself stays canonical English in the engine; screens that
     * render MultiResult classifications resolve this carrier with the
     * English row as fallback, the same pattern as ComplexSingularityL10n.label.
     */
    fun criticalPointRow(
        pointText: String,
        valueText: String,
        classification: PointClass,
    ): LocalizedText = cal(
        "multi_critical",
        "row_" + classification.name.lowercase(),
        pointText, valueText,
    )

    /** Carrier for the "No critical point found" result row. */
    fun multiCriticalEmptyRow(): LocalizedText = cal("multi_critical", "row_empty")

    // The second-derivative-test reasons are fixed sentences per class in
    // MultivariableEngine.classify(); DEGENERATE has no such reason today,
    // so its step keeps the English fallback (null).
    // The leading indent is an argument, as in PdeL10n: aapt trims leading
    // whitespace from string resources, so a template cannot carry it.
    private fun criticalReason(classification: PointClass): LocalizedText? = when (
        classification
    ) {
        PointClass.MINIMUM -> cal("multi_critical", "step_reason_minimum", "    ")
        PointClass.MAXIMUM -> cal("multi_critical", "step_reason_maximum", "    ")
        PointClass.SADDLE -> cal("multi_critical", "step_reason_saddle", "    ")
        PointClass.INCONCLUSIVE ->
            cal("multi_critical", "step_reason_inconclusive", "    ")
        PointClass.DEGENERATE -> null
    }

    fun multiCritical(
        regionText: String,
        noPoints: Boolean,
        points: List<CriticalPointText> = emptyList(),
    ): ExplanationL10n =
        ExplanationL10n(
            key = "calc.multi.critical",
            definition = cal("multi_critical", "definition"),
            conditions = (0..1).map { cal("multi_critical", "condition_$it") },
            method = cal("multi_critical", "method"),
            steps = buildList {
                add(cal("multi_critical", "step_intro"))
                add(cal("multi_critical", "step_region", regionText))
                if (noPoints) {
                    add(cal("multi_critical", "step_empty"))
                } else {
                    // Positional with the engine steps: point line, reason line.
                    for (point in points) {
                        add(
                            cal(
                                "multi_critical",
                                "step_point_" + point.classification.name.lowercase(),
                                "  ", point.pointText, point.valueText,
                            ),
                        )
                        add(criticalReason(point.classification))
                    }
                }
            },
            interpretation = cal("multi_critical", "interpretation"),
            verification = cal(
                "multi_critical",
                if (noPoints) "verification_none" else "verification_classified",
            ),
            limitations = cal("multi_critical", "limitations"),
        )

    fun multiDoubleIntegral(
        firstText: String,
        secondText: String,
        thirdText: String,
        fourthText: String,
        innerVariable: String,
        outerVariable: String,
        valueText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.double_integral",
        definition = cal("multi_double_integral", "definition"),
        symbols = (0..1).map { cal("multi_double_integral", "symbol_$it") },
        conditions = (0..1).map { cal("multi_double_integral", "condition_$it") },
        method = cal("multi_double_integral", "method"),
        steps = listOf(
            cal(
                "multi_double_integral", "step_region",
                firstText, secondText, thirdText, fourthText,
            ),
            cal("multi_double_integral", "step_inner", innerVariable, outerVariable),
            cal("multi_double_integral", "step_result", valueText),
        ),
        interpretation = cal("multi_double_integral", "interpretation"),
        verification = cal("multi_double_integral", "verification"),
        limitations = cal("multi_double_integral", "limitations"),
    )

    fun multiTripleIntegral(
        boxText: String,
        innermost: String,
        middle: String,
        outermost: String,
        valueText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.triple_integral",
        definition = cal("multi_triple_integral", "definition"),
        symbols = (0..1).map { cal("multi_triple_integral", "symbol_$it") },
        conditions = listOf(cal("multi_triple_integral", "condition_0")),
        method = cal("multi_triple_integral", "method"),
        steps = listOf(
            cal("multi_triple_integral", "step_box", boxText),
            cal("multi_triple_integral", "step_order", innermost, middle, outermost),
            cal("multi_triple_integral", "step_result", valueText),
        ),
        interpretation = cal("multi_triple_integral", "interpretation"),
        limitations = cal("multi_triple_integral", "limitations"),
    )

    fun multiLineIntegral(
        curveXText: String,
        curveYText: String,
        fromText: String,
        toText: String,
        valueText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "calc.multi.line_integral",
        definition = cal("multi_line_integral", "definition"),
        symbols = (0..1).map { cal("multi_line_integral", "symbol_$it") },
        conditions = listOf(cal("multi_line_integral", "condition_0")),
        method = cal("multi_line_integral", "method"),
        steps = listOf(
            cal(
                "multi_line_integral", "step_curve",
                curveXText, curveYText, fromText, toText,
            ),
            cal("multi_line_integral", "step_arc"),
            null, // the written-out integral is notation
            cal("multi_line_integral", "step_result", valueText),
        ),
        interpretation = cal("multi_line_integral", "interpretation"),
        limitations = cal("multi_line_integral", "limitations"),
    )
}
