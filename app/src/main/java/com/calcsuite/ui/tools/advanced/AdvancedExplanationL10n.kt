package com.calcsuite.ui.tools.advanced

import com.calcsuite.engine.advanced.ExplanationL10n
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Advanced Mathematics' localisation carriers. Pure Kotlin: stable keys plus
 * already formatted arguments. The English fields stay in the screens, and the
 * Compose render layer resolves these keys with a per-field English fallback.
 */

/** A field resource key, built from the stable `<tool>_<field>` entry name. */
internal fun adv(entry: String, field: String, vararg args: Any): LocalizedText =
    LocalizedText("explain_advanced_${entry}_${field}", args.toList())

object AdvancedExplanationL10n {

    // ------------------------------------------------------ functional analysis

    fun functionalNorms(
        uText: String,
        vText: String,
        innerText: String,
        normUText: String,
        normVText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "adv.functional.norms",
        definition = adv("functional_norms", "definition"),
        conditions = (0..1).map { adv("functional_norms", "condition_$it") },
        method = adv("functional_norms", "method"),
        steps = listOf(
            adv("functional_norms", "step_vectors", uText, vText),
            adv("functional_norms", "step_inner", innerText),
            adv("functional_norms", "step_norms", normUText, normVText),
        ),
        interpretation = adv("functional_norms", "interpretation"),
        limitations = adv("functional_norms", "limitations"),
    )

    fun functionalProjection(projectionText: String, residualText: String): ExplanationL10n =
        ExplanationL10n(
            key = "adv.functional.projection",
            definition = adv("functional_projection", "definition"),
            formula = adv("functional_projection", "formula"),
            conditions = listOf(adv("functional_projection", "condition_0")),
            method = adv("functional_projection", "method"),
            steps = listOf(
                adv("functional_projection", "step_orthonormal"),
                adv("functional_projection", "step_projection", projectionText),
                adv("functional_projection", "step_residual", residualText),
            ),
            interpretation = adv("functional_projection", "interpretation"),
            verification = adv("functional_projection", "verification"),
            limitations = adv("functional_projection", "limitations"),
        )

    fun functionalOperator(eigenvaluesText: String): ExplanationL10n = ExplanationL10n(
        key = "adv.functional.operator",
        definition = adv("functional_operator", "definition"),
        formula = adv("functional_operator", "formula"),
        conditions = (0..1).map { adv("functional_operator", "condition_$it") },
        method = adv("functional_operator", "method"),
        steps = listOf(
            adv("functional_operator", "step_characteristic"),
            adv("functional_operator", "step_eigenvalues", eigenvaluesText),
        ),
        interpretation = adv("functional_operator", "interpretation"),
        limitations = adv("functional_operator", "limitations"),
    )

    fun functionalConcepts(): ExplanationL10n = ExplanationL10n(
        key = "adv.functional.concepts",
        definition = adv("functional_concepts", "definition"),
        formula = adv("functional_concepts", "formula"),
        conditions = listOf(adv("functional_concepts", "condition_0")),
        method = adv("functional_concepts", "method"),
        steps = listOf(
            adv("functional_concepts", "step_finite"),
            adv("functional_concepts", "step_function_space"),
        ),
        interpretation = adv("functional_concepts", "interpretation"),
        limitations = adv("functional_concepts", "limitations"),
    )

    // ---------------------------------------------------------- measure theory

    fun measureSets(
        firstText: String,
        firstMeasure: String,
        secondText: String,
        secondMeasure: String,
        overlapMeasure: String,
        unionMeasure: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "adv.measure.sets",
        definition = adv("measure_sets", "definition"),
        conditions = (0..1).map { adv("measure_sets", "condition_$it") },
        method = adv("measure_sets", "method"),
        steps = listOf(
            adv("measure_sets", "step_first", firstText, firstMeasure),
            adv("measure_sets", "step_second", secondText, secondMeasure),
            adv("measure_sets", "step_overlap", overlapMeasure),
            adv("measure_sets", "step_union", unionMeasure),
        ),
        interpretation = adv("measure_sets", "interpretation"),
        verification = adv("measure_sets", "verification"),
        limitations = adv("measure_sets", "limitations"),
    )

    fun measureAdditivity(
        partialSumsText: String,
        limitText: String,
        totalText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "adv.measure.additivity",
        definition = adv("measure_additivity", "definition"),
        formula = adv("measure_additivity", "formula"),
        conditions = (0..1).map { adv("measure_additivity", "condition_$it") },
        method = adv("measure_additivity", "method"),
        steps = listOf(
            adv("measure_additivity", "step_partial_sums", partialSumsText),
            adv("measure_additivity", "step_limit", limitText),
            adv("measure_additivity", "step_intervals", totalText),
        ),
        interpretation = adv("measure_additivity", "interpretation"),
        verification = adv("measure_additivity", "verification"),
        limitations = adv("measure_additivity", "limitations"),
    )

    fun measureIntegrals(
        samples: Int,
        lowerText: String,
        upperText: String,
        gapText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "adv.measure.integrals",
        definition = adv("measure_integrals", "definition"),
        formula = adv("measure_integrals", "formula"),
        conditions = (0..1).map { adv("measure_integrals", "condition_$it") },
        method = adv("measure_integrals", "method"),
        steps = listOf(
            adv("measure_integrals", "step_sums", samples, lowerText, upperText),
            adv("measure_integrals", "step_gap", gapText),
        ),
        interpretation = adv("measure_integrals", "interpretation"),
        verification = adv("measure_integrals", "verification"),
        limitations = adv("measure_integrals", "limitations"),
    )

    fun measureNullSets(pointCount: Int, upperText: String): ExplanationL10n = ExplanationL10n(
        key = "adv.measure.null_sets",
        definition = adv("measure_null_sets", "definition"),
        formula = adv("measure_null_sets", "formula"),
        conditions = (0..1).map { adv("measure_null_sets", "condition_$it") },
        method = adv("measure_null_sets", "method"),
        steps = listOf(
            adv("measure_null_sets", "step_spikes", pointCount),
            adv("measure_null_sets", "step_upper", upperText),
            adv("measure_null_sets", "step_zero"),
        ),
        interpretation = adv("measure_null_sets", "interpretation"),
        verification = adv("measure_null_sets", "verification"),
        limitations = adv("measure_null_sets", "limitations"),
    )

    // ---------------------------------------------------------------- topology

    fun topologyOpenSets(
        setText: String,
        interiorText: String,
        closureText: String,
        boundaryText: String,
    ): ExplanationL10n = ExplanationL10n(
        key = "adv.topology.open_sets",
        definition = adv("topology_open_sets", "definition"),
        conditions = (0..1).map { adv("topology_open_sets", "condition_$it") },
        method = adv("topology_open_sets", "method"),
        steps = listOf(
            adv("topology_open_sets", "step_set", setText),
            adv("topology_open_sets", "step_interior", interiorText, closureText),
            adv("topology_open_sets", "step_boundary", boundaryText),
        ),
        interpretation = adv("topology_open_sets", "interpretation"),
        verification = adv("topology_open_sets", "verification"),
        limitations = adv("topology_open_sets", "limitations"),
    )

    fun topologyFinite(pointCount: Int, openSetCount: Int): ExplanationL10n = ExplanationL10n(
        key = "adv.topology.finite",
        definition = adv("topology_finite", "definition"),
        formula = adv("topology_finite", "formula"),
        conditions = listOf(adv("topology_finite", "condition_0")),
        method = adv("topology_finite", "method"),
        steps = listOf(
            adv("topology_finite", "step_points", pointCount),
            adv("topology_finite", "step_open_sets", openSetCount),
        ),
        interpretation = adv("topology_finite", "interpretation"),
        verification = adv("topology_finite", "verification"),
        limitations = adv("topology_finite", "limitations"),
    )

    fun topologyPlane(regionText: String, areaText: String): ExplanationL10n = ExplanationL10n(
        key = "adv.topology.plane",
        definition = adv("topology_plane", "definition"),
        formula = adv("topology_plane", "formula"),
        conditions = listOf(adv("topology_plane", "condition_0")),
        method = adv("topology_plane", "method"),
        steps = listOf(
            adv("topology_plane", "step_region", regionText),
            adv("topology_plane", "step_area", areaText),
        ),
        interpretation = adv("topology_plane", "interpretation"),
        verification = adv("topology_plane", "verification"),
        limitations = adv("topology_plane", "limitations"),
    )

    fun topologyShapes(): ExplanationL10n = ExplanationL10n(
        key = "adv.topology.shapes",
        definition = adv("topology_shapes", "definition"),
        formula = adv("topology_shapes", "formula"),
        conditions = (0..1).map { adv("topology_shapes", "condition_$it") },
        method = adv("topology_shapes", "method"),
        steps = listOf(
            adv("topology_shapes", "step_line_interval"),
            adv("topology_shapes", "step_square_disc"),
        ),
        interpretation = adv("topology_shapes", "interpretation"),
        limitations = adv("topology_shapes", "limitations"),
    )

    /** The `examples()` prose that is rendered outside the ExplanationCards. */
    fun topologyExampleName(index: Int): LocalizedText =
        adv("topology_example_$index", "name")

    fun topologyExampleNote(index: Int): LocalizedText =
        adv("topology_example_$index", "note")

    /** The two endpoint labels; notation-only examples have no resource key. */
    fun topologyExampleFrom(index: Int): LocalizedText =
        adv("topology_example_$index", "from")

    fun topologyExampleTo(index: Int): LocalizedText =
        adv("topology_example_$index", "to")
// ------------------------------------------------------ programmer mode

    fun programmer(resultText: String, wordBits: Int, signedText: String): ExplanationL10n =
        ExplanationL10n(
            key = "adv.programmer.expression",
            definition = adv("programmer", "definition"),
            conditions = (0..1).map { adv("programmer", "condition_$it") },
            method = adv("programmer", "method"),
            steps = listOf(
                adv("programmer", "step_result", resultText),
                adv("programmer", "step_signed", wordBits, signedText),
            ),
            interpretation = adv("programmer", "interpretation"),
            limitations = adv("programmer", "limitations"),
        )
}

/**
 * Localised carrier for the plane-region strings the engine renders as literal
 * English. `PlaneRegion` keeps its canonical `Kind.label` and `render()` text;
 * this only recognises their exact shapes and carries a stable key plus the
 * numeric/notation arguments, so a translated template keeps the numbers and
 * set notation untouched. An unrecognised string is left as the English
 * fallback by the caller.
 */
object AdvancedRegionL10n {
    private val square = Regex("""^the square \[(.+?), (.+?)\] × \[(.+?), (.+?)\]$""")
    private val disc = Regex("""^the disc of radius (.+?) about \((.+?), (.+?)\)$""")
    private val halfPlane = Regex("""^the half plane (.+)$""")

    /** The four names shown in the shape selector. */
    fun shapeLabel(label: String): LocalizedText? = when (label) {
        "Rectangle" -> adv("topology_shape", "rectangle")
        "Disc" -> adv("topology_shape", "disc")
        "Half plane" -> adv("topology_shape", "half_plane")
        "The whole plane" -> adv("topology_shape", "whole_plane")
        else -> null
    }

    /** The result/interior/closure descriptions, with numbers kept as args. */
    fun regionRender(english: String): LocalizedText? {
        square.matchEntire(english)?.let {
            return adv(
                "topology_region", "square",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        disc.matchEntire(english)?.let {
            return adv(
                "topology_region", "disc",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        halfPlane.matchEntire(english)?.let {
            return adv("topology_region", "half_plane", it.groupValues[1])
        }
        return when (english) {
            "the whole plane" -> adv("topology_region", "whole_plane")
            else -> null
        }
    }

}
