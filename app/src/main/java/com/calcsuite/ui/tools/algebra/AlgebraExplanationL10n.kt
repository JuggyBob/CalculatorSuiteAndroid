package com.calcsuite.ui.tools.algebra

import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.advanced.ExplanationL10n
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.algebra.Factorization
import com.calcsuite.engine.algebra.GcfLcmResult
import com.calcsuite.engine.algebra.PrimeCheck
import com.calcsuite.engine.algebra.ProbabilityResult
import com.calcsuite.engine.algebra.SelectionResult
import com.calcsuite.ui.i18n.AlgebraDeviceExplanationProse
import com.calcsuite.ui.i18n.AlgebraVerdictL10n
import java.math.BigInteger

/**
 * Algebra's localisation carriers. Pure Kotlin: every value here is either a
 * stable key, an already-formatted argument or an opaque engine-produced
 * string. No Android type and no resource id appears in this file, so the
 * providers and their JVM tests keep working exactly as before.
 *
 * The English fields remain the canonical text in the providers; these keys
 * are additive metadata resolved only by the Compose render layer.
 */

/** A field resource key, built from the stable `<tool>_<variant>` entry name. */
internal fun al(entry: String, field: String, vararg args: Any): LocalizedText =
    LocalizedText("explain_algebra_${entry}_${field}", args.toList())

/** A shared resource key used by more than one entry (deduplicated prose). */
private fun shared(key: String, vararg args: Any): LocalizedText =
    LocalizedText("explain_algebra_$key", args.toList())

object AlgebraExplanationL10n {

    // ------------------------------------------------------------- percentage

    fun percentage(mode: String?): ExplanationL10n {
        val entry = when (mode) {
            "PercentOf" -> "percentage_percent_of"
            "FindWhole" -> "percentage_find_whole"
            "WhatPercent" -> "percentage_what_percent"
            "Change" -> "percentage_change"
            "Original" -> "percentage_original"
            "Successive" -> "percentage_successive"
            "Points" -> "percentage_points"
            "Relative" -> "percentage_relative"
            else -> "percentage_general"
        }
        val conditions = mutableListOf(al(entry, "condition_0"))
        if (entry != "percentage_general") conditions.add(al(entry, "condition_1"))
        if (entry == "percentage_successive") conditions.add(al(entry, "condition_2"))
        return ExplanationL10n(
            key = "alg.percent.$entry",
            definition = al(entry, "definition"),
            symbols = listOf(al(entry, "symbol_0"), al(entry, "symbol_1"), al(entry, "symbol_2")),
            conditions = conditions,
            method = al(entry, "method"),
            interpretation = al(entry, "interpretation"),
            verification = al(entry, "verification"),
            limitations = al(entry, "limitations"),
        )
    }

    // ---------------------------------------------------------------- average

    fun average(mode: String?): ExplanationL10n {
        val entry = when (mode) {
            "Mean" -> "average_mean"
            "Weighted" -> "average_weighted"
            "Median" -> "average_median"
            "Mode" -> "average_mode"
            "Geometric" -> "average_geometric"
            else -> "average_general"
        }
        val conditions = when (entry) {
            "average_median" -> listOf(shared("common_at_least_one_number"), al(entry, "condition_1"))
            "average_mode" -> listOf(shared("common_at_least_one_number"), al(entry, "condition_1"))
            "average_geometric" -> listOf(al(entry, "condition_0"), shared("common_at_least_one_number"))
            "average_general" -> listOf(al(entry, "condition_0"))
            else -> listOf(al(entry, "condition_0"), al(entry, "condition_1"))
        }
        val symbols = if (entry == "average_general" || entry == "average_mode") {
            listOf(al(entry, "symbol_0"), al(entry, "symbol_1"))
        } else {
            listOf(al(entry, "symbol_0"), al(entry, "symbol_1"), al(entry, "symbol_2"))
        }
        return ExplanationL10n(
            key = "alg.avg.$entry",
            definition = al(entry, "definition"),
            symbols = symbols,
            conditions = conditions,
            method = al(entry, "method"),
            interpretation = al(entry, "interpretation"),
            verification = al(entry, "verification"),
            limitations = al(entry, "limitations"),
        )
    }

    // ------------------------------------------------------------- proportion

    fun proportion(
        mode: String,
        unknownLabel: String?,
        verification: String?,
    ): ExplanationL10n {
        val entry = if (mode == "Inverse") "proportion_inverse" else "proportion_direct"
        val suffix = if (unknownLabel == null) "" else "_target"
        val args = if (unknownLabel == null) emptyArray() else arrayOf(unknownLabel)
        return ExplanationL10n(
            key = "alg.prop.$entry",
            definition = al(entry, "definition$suffix", *args),
            symbols = listOf(al(entry, "symbol_0"), al(entry, "symbol_1"), al(entry, "symbol_2")),
            conditions = listOf(al(entry, "condition_0"), al(entry, "condition_1")),
            method = al(entry, "method"),
            interpretation = al(entry, "interpretation$suffix", *args),
            // Map the engine sentence when it is one we recognise; otherwise
            // keep the canonical English item.
            verification = if (!verification.isNullOrBlank()) {
                AlgebraVerdictL10n.proportionVerification(verification)
            } else {
                al(entry, "verification")
            },
            limitations = al(entry, "limitations"),
        )
    }

    // ------------------------------------------------------------------- ratio

    fun ratio(entryMode: String?, engineVerification: Boolean): ExplanationL10n {
        val entry = when (entryMode) {
            "Simplify" -> "ratio_simplify"
            "Scale" -> "ratio_scale"
            "Split" -> "ratio_split"
            "UnknownPart" -> "ratio_unknown_part"
            "Combine" -> "ratio_combine"
            "Compare" -> "ratio_compare"
            else -> "ratio_general"
        }
        val conditions = when (entry) {
            "ratio_compare" ->
                listOf(al(entry, "condition_0"), shared("ratio_positive_terms"))
            "ratio_scale", "ratio_unknown_part" ->
                listOf(shared("ratio_positive_terms"), al(entry, "condition_1"))
            "ratio_split" -> listOf(al(entry, "condition_0"), shared("ratio_positive_terms"), al(entry, "condition_2"))
            "ratio_general" -> listOf(al(entry, "condition_0"))
            else -> listOf(al(entry, "condition_0"), al(entry, "condition_1"), al(entry, "condition_2"))
        }
        val symbols = if (entry == "ratio_general") {
            listOf(al(entry, "symbol_0"), al(entry, "symbol_1"))
        } else if (entry == "ratio_split" || entry == "ratio_unknown_part") {
            listOf(
                al(entry, "symbol_0"), al(entry, "symbol_1"),
                al(entry, "symbol_2"), al(entry, "symbol_3"),
            )
        } else {
            listOf(al(entry, "symbol_0"), al(entry, "symbol_1"), al(entry, "symbol_2"))
        }
        return ExplanationL10n(
            key = "alg.ratio.$entry",
            definition = al(entry, "definition"),
            symbols = symbols,
            conditions = conditions,
            method = al(entry, "method"),
            interpretation = al(entry, "interpretation"),
            verification = if (engineVerification) null else al(entry, "verification"),
            limitations = al(entry, "limitations"),
        )
    }

    // --------------------------------------------------------------- gcf & lcm

    fun gcfLcm(
        report: GcfLcmResult?,
        interpretation: String,
        verification: String,
        steps: List<String>,
    ): ExplanationL10n {
        val fallbackSteps = report == null || report.steps.isEmpty()
        val count = report?.values?.count { it.signum() != 0 } ?: 0
        val gcf = report?.gcf
        val lcm = report?.lcm
        val interpretationKey = when {
            report == null || gcf == null || lcm == null -> al("gcf_lcm", "interpretation_none")
            lcm.signum() == 0 -> al("gcf_lcm", "interpretation_zero", gcf)
            else -> al("gcf_lcm", "interpretation", gcf, lcm)
        }
        val verificationKey = when {
            report == null || gcf == null || lcm == null -> al("gcf_lcm", "verification_none")
            report.values.size == 2 -> {
                val product = report.values[0].abs().multiply(report.values[1].abs())
                al(
                    "gcf_lcm", "verification_pair", gcf, lcm, gcf.multiply(lcm),
                    report.values[0].abs(), report.values[1].abs(), product,
                )
            }
            else -> {
                val absolute = report.values.filter { it.signum() != 0 }.map { it.abs() }
                val divides = gcf.signum() != 0 && absolute.all { it.mod(gcf).signum() == 0 }
                val contains = lcm.signum() == 0 || absolute.all { lcm.mod(it).signum() == 0 }
                if (divides && contains) {
                    al("gcf_lcm", "verification_check", count, gcf, lcm)
                } else {
                    al("gcf_lcm", "verification_failed")
                }
            }
        }
        return ExplanationL10n(
            key = "alg.number.gcf_lcm",
            definition = al("gcf_lcm", "definition"),
            symbols = (0..3).map { al("gcf_lcm", "symbol_$it") },
            conditions = (0..3).map { al("gcf_lcm", "condition_$it") },
            method = al("gcf_lcm", "method"),
            steps = if (fallbackSteps) {
                (0..2).map { al("gcf_lcm", "step_$it") }
            } else {
                List(steps.size) { null }
            },
            interpretation = interpretationKey.takeIf { interpretation.isNotBlank() },
            verification = verificationKey.takeIf { verification.isNotBlank() },
            limitations = al("gcf_lcm", "limitations"),
        )
    }

    // --------------------------------------------------------- combinatorics

    fun combinatorics(
        probabilityMode: Boolean,
        permutationMode: Boolean,
        engineSteps: Boolean,
        value: String?,
        precision: Int,
    ): ExplanationL10n {
        val variant = when {
            probabilityMode -> "probability"
            permutationMode -> "permutation"
            else -> "combination"
        }
        val prefix = "combinations_$variant"
        val generic = if (probabilityMode) "combinations_probability" else "combinations"
        val interpretationKey = when (variant) {
            "probability" -> al(prefix, "interpretation")
            else -> if (value == null) {
                al(prefix, "interpretation_none")
            } else {
                al(prefix, "interpretation", value)
            }
        }
        return ExplanationL10n(
            key = "alg.number.combinations.$variant",
            definition = al(prefix, "definition"),
            // The formula is pure notation (including the engine's appended
            // formula), so it has no key and stays byte-identical in English.
            symbols = (0..4).map { al(generic, "symbol_$it") },
            conditions = listOf(
                al("combinations", "condition_0"),
                al("combinations", "condition_1"),
                al("combinations", "condition_2"),
                al("combinations", "condition_3"),
            ),
            method = al(prefix, "method"),
            steps = if (engineSteps) {
                emptyList()
            } else {
                (0..2).map { al(prefix, "step_$it") }
            },
            interpretation = interpretationKey,
            verification = if (probabilityMode) {
                al("combinations_probability", "verification")
            } else {
                al("combinations", "selection_verification")
            },
            limitations = al("combinations", "limitations", precision),
        )
    }

    // ------------------------------------------------------------------ primes

    fun prime(check: PrimeCheck?, factorization: CalcResult<Factorization>?): ExplanationL10n {
        val steps = mutableListOf<LocalizedText?>()
        if (check == null) {
            steps.add(al("prime", "step_0"))
            steps.add(al("prime", "step_1"))
            steps.add(al("prime", "step_2"))
        } else {
            steps.add(al("prime", "step_number", check.n))
            steps.add(
                if (check.n < BigInteger.valueOf(2L)) al("prime", "step_below_two")
                else al("prime", "step_small"),
            )
            steps.add(
                when {
                    !check.isPrime -> al("prime", "step_composite")
                    check.proven -> al("prime", "step_proven")
                    else -> al("prime", "step_probable")
                },
            )
            when (factorization) {
                is CalcResult.Ok -> steps.add(al("prime", "step_powers", factorization.value.text))
                is CalcResult.Err -> steps.add(al("prime", "step_factorisation", factorization.error.message))
                null -> Unit
            }
        }
        val verification = when (factorization) {
            is CalcResult.Ok -> al("prime", "verification_ok", factorization.value.text)
            is CalcResult.Err -> al("prime", "verification_err", factorization.error.message)
            null -> al("prime", "verification_none")
        }
        return ExplanationL10n(
            key = "alg.number.prime",
            definition = al("prime", "definition"),
            symbols = (0..4).map { al("prime", "symbol_$it") },
            conditions = (0..3).map { al("prime", "condition_$it") },
            method = al("prime", "method"),
            steps = steps,
            // The engine's verdict is now mapped to a stable resource; an
            // unrecognised sentence keeps the canonical English.
            interpretation = if (check?.explanation != null) {
                AlgebraVerdictL10n.primeVerdict(check.explanation)
            } else {
                al("prime", "interpretation_none")
            },
            verification = verification,
            limitations = al("prime", "limitations"),
        )
    }

    // ------------------------------------------------------------------ random

    fun random(
        decimalMode: Boolean,
        notes: List<String>,
        summary: List<Pair<String, String>>,
        lastAction: String,
        generated: List<String>,
        secure: Boolean,
        seeded: Boolean,
        unique: Boolean,
    ): ExplanationL10n {
        val steps = mutableListOf<LocalizedText?>()
        steps.addAll(notes.map { AlgebraDeviceExplanationProse.random(it) })
        if (lastAction.isNotBlank()) steps.add(al("random", "step_action", lastAction))
        if (summary.isNotEmpty()) {
            steps.add(al("random", "step_summary", summary.joinToString("; ") { "${it.first} = ${it.second}" }))
        }
        if (generated.isNotEmpty()) {
            steps.add(
                LocalizedText(
                    "explain_algebra_random_draw_count",
                    listOf(generated.size, generated.take(3).joinToString(", ")),
                    generated.size,
                ),
            )
        }
        if (notes.isEmpty() && lastAction.isBlank() && summary.isEmpty() && generated.isEmpty()) {
            steps.add(al("random", "step_empty"))
        }
        // Four whole-sentence variants keep the conditional fragments in the
        // resource so translators see the complete sentence.
        val interpretation = when {
            generated.isNotEmpty() && unique -> al("random", "interpretation_run_unique")
            generated.isNotEmpty() -> al("random", "interpretation_run")
            unique -> al("random", "interpretation_unique")
            else -> al("random", "interpretation")
        }
        return ExplanationL10n(
            key = "alg.number.random",
            definition = al("random", if (decimalMode) "decimal_definition" else "integer_definition"),
            symbols = (0..4).map { al("random", "symbol_$it") },
            conditions = (0..3).map { al("random", "condition_$it") },
            method = al("random", "method"),
            steps = steps,
            interpretation = interpretation,
            verification = al(
                "random",
                when {
                    secure -> "verification_secure"
                    seeded -> "verification_seeded"
                    else -> "verification_unseeded"
                },
            ),
            limitations = al("random", "limitations"),
        )
    }

    // -------------------------------------------------------------- equations

    fun equations(mode: String, systemMethod: String?): ExplanationL10n {
        val entry = when (mode) {
            "Quadratic" -> "equations_quadratic"
            "System" -> "equations_system"
            else -> "equations_linear"
        }
        val conditions = when (entry) {
            "equations_quadratic" -> listOf(al(entry, "condition_0"), al(entry, "condition_1"))
            else -> listOf(al(entry, "condition_0"))
        }
        val symbols = when (entry) {
            "equations_linear" -> listOf(al(entry, "symbol_0"), al(entry, "symbol_1"), al(entry, "symbol_2"))
            "equations_quadratic" -> (0..3).map { al(entry, "symbol_$it") }
            else -> (0..2).map { al(entry, "symbol_$it") }
        }
        val formulaKey = if (entry == "equations_system") {
            when (systemMethod) {
                "Automatic" -> al(entry, "formula_automatic")
                "Substitution" -> al(entry, "formula_substitution")
                "Elimination" -> al(entry, "formula_elimination")
                "Comparison" -> al(entry, "formula_comparison")
                else -> null // Cramer is pure notation.
            }
        } else {
            null // Linear/quadratic formulas and engine steps are notation.
        }
        return ExplanationL10n(
            key = "alg.equations.$entry",
            definition = al(entry, "definition"),
            formula = formulaKey,
            symbols = symbols,
            conditions = conditions,
            method = al(entry, "method"),
            // The working comes from EquationEngine and stays English.
            interpretation = al(entry, "interpretation"),
            verification = null,
            limitations = al(entry, "limitations"),
        )
    }
}
