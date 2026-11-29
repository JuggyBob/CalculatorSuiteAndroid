package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.ExplanationL10n
import com.calcsuite.engine.advanced.LocalizedText
import java.util.IllegalFormatException
import java.util.Locale

/**
 * Pure list-merge rule shared by the Compose resolver and its JVM tests.
 * Localised items are positional: a missing index, or a `null` item for an
 * engine-produced value, keeps the English item at that index. Extra
 * localised items beyond the English list are ignored.
 */
object ExplanationFallback {
    fun <T : Any> mergeResolved(english: List<T>, resolved: List<T?>): List<T> {
        val result = mutableListOf<T>()
        for (i in english.indices) {
            result.add(resolved.getOrNull(i) ?: english[i])
        }
        return result
    }
}

/**
 * Pure formatting helper behind the Compose resolver. A template is only
 * accepted when its explicit positional placeholders (`%1$s`, `%2$d`, ...) are
 * exactly `1..args.size`; a mismatch is reported as `null` so the caller can
 * keep the original English field. Keeping this pure makes the formatting and
 * fallback rules JVM-testable without a device.
 */
object ExplanationFormat {
    private val placeholder = Regex("%(\\d+)\\$")

    /** The set of 1-based argument indexes used by [template]. */
    fun indices(template: String): Set<Int> =
        placeholder.findAll(template).map { it.groupValues[1].toInt() }.toSet()

    /** Format [template] in the device locale, or `null` on an argument mismatch. */
    fun format(template: String, args: List<Any>): String? =
        format(template, args, Locale.getDefault())

    /**
     * Locale-injected variant of [format]. Engine notation must keep ASCII
     * digits even when the device locale uses another numeral system; passing
     * [Locale.ROOT] explicitly makes that guarantee directly testable on the
     * JVM without changing the Compose-facing default.
     */
    fun format(template: String, args: List<Any>, locale: Locale): String? {
        val needed = indices(template)
        if (needed.isEmpty()) {
            return if (args.isEmpty()) template else null
        }
        if (needed != (1..args.size).toSet()) return null
        return try {
            @Suppress("SpreadOperator")
            String.format(locale, template, *args.toTypedArray())
        } catch (_: IllegalFormatException) {
            null
        }
    }
}

/**
 * Resolve one localised value against a canonical English fallback. Missing
 * key, missing id, invalid plural quantity and argument mismatch all return
 * [fallback], so a screen can never show a blank or half-formatted explanation.
 */
@Composable
fun localizedText(text: LocalizedText?, fallback: String?): String? =
    localizedText(text, fallback, { ExplanationRes.idFor(it) }, { ExplanationRes.isPlural(it) })

/**
 * Registry-injected variant of [localizedText]. Other additive localization
 * layers (for example engine errors) reuse the same fallback and formatting
 * rules with their own explicit id registry instead of [ExplanationRes].
 */
@Composable
fun localizedText(
    text: LocalizedText?,
    fallback: String?,
    idFor: (String) -> Int?,
    isPlural: (String) -> Boolean = { false },
): String? {
    // Indexed fields (conditions, symbol meanings, steps) pass a null fallback
    // on purpose: the caller merges the result with the English item. A null
    // fallback must not suppress a valid localization — only a missing text,
    // id, plural count or argument mismatch may do that.
    if (text == null) return fallback
    val id = idFor(text.key) ?: return fallback
    val template = if (isPlural(text.key)) {
        val count = text.quantity ?: return fallback
        pluralStringResource(id = id, count = count)
    } else {
        stringResource(id = id)
    }
    return ExplanationFormat.format(template, text.args) ?: fallback
}

/**
 * A copy of [source] with every localisable field resolved for the current
 * locale. With no [Explanation.l10n] the very same instance is returned, so
 * the English rendering is byte-identical to the pre-localisation app.
 */
@Composable
fun localizedExplanation(source: Explanation): Explanation {
    val l10n: ExplanationL10n = source.l10n ?: return source

    val meanings = source.symbols.map { it.second }
    val resolvedMeanings = mutableListOf<String?>()
    for (i in meanings.indices) {
        resolvedMeanings.add(localizedText(l10n.symbols.getOrNull(i), null))
    }
    val localizedMeanings = ExplanationFallback.mergeResolved(meanings, resolvedMeanings)
    val symbols = source.symbols.mapIndexed { i, pair -> pair.first to localizedMeanings[i] }

    val resolvedConditions = mutableListOf<String?>()
    for (i in source.conditions.indices) {
        resolvedConditions.add(localizedText(l10n.conditions.getOrNull(i), null))
    }
    val conditions = ExplanationFallback.mergeResolved(source.conditions, resolvedConditions)

    val resolvedSteps = mutableListOf<String?>()
    for (i in source.steps.indices) {
        resolvedSteps.add(localizedText(l10n.steps.getOrNull(i), null))
    }
    val steps = ExplanationFallback.mergeResolved(source.steps, resolvedSteps)

    return source.copy(
        definition = localizedText(l10n.definition, source.definition),
        formula = localizedText(l10n.formula, source.formula),
        symbols = symbols,
        conditions = conditions,
        method = localizedText(l10n.method, source.method),
        steps = steps,
        interpretation = localizedText(l10n.interpretation, source.interpretation),
        verification = localizedText(l10n.verification, source.verification),
        limitations = localizedText(l10n.limitations, source.limitations),
    )
}
