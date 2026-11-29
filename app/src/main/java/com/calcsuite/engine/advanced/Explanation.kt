package com.calcsuite.engine.advanced

/**
 * The sections of an explanation.
 *
 * Every new tool builds its explanation from this model, so the tools read
 * the same way: what the thing is, the formula that is used and what its
 * symbols mean, the conditions the method needs, the working, what the
 * result means, how it was checked, and what it does not cover.
 *
 * The text is always taken from the calculation that actually ran, so the
 * explanation and the result cannot drift apart.
 */
data class Explanation(
    /** What the mathematical object or operation is. */
    val definition: String? = null,
    /** The formula being used. */
    val formula: String? = null,
    /** The symbols of the formula, and what they stand for. */
    val symbols: List<Pair<String, String>> = emptyList(),
    /** The assumptions the method needs. */
    val conditions: List<String> = emptyList(),
    /** Why the method applies here. */
    val method: String? = null,
    /** The working, step by step. */
    val steps: List<String> = emptyList(),
    /** What the result means. */
    val interpretation: String? = null,
    /** The independent check of the result. */
    val verification: String? = null,
    /** Whether the result is symbolic, numerical or illustrative, and what it does not cover. */
    val limitations: String? = null,
    /**
     * Optional additive localisation metadata. The nine prose fields above stay
     * canonical English so engines, providers and JVM tests never need Android;
     * the Compose render layer resolves [l10n] into the current locale and falls
     * back to the English field when a key is missing or invalid.
     */
    val l10n: ExplanationL10n? = null,
) {
    /** True when there is nothing to show. */
    val isEmpty: Boolean
        get() = definition == null && formula == null && conditions.isEmpty() &&
            method == null && steps.isEmpty() && interpretation == null &&
            verification == null && limitations == null
}

/**
 * One localisable prose value. [key] is a stable resource key (see
 * [com.calcsuite.ui.i18n.ExplanationRes]); [args] are already-formatted values
 * for the positional placeholders `%1$s`, `%2$d`, ... in the resource. A
 * [quantity] selects a `<plurals>` resource instead of a plain string.
 *
 * Pure Kotlin: no `Context`, no Android UI, no resource ids.
 */
data class LocalizedText(
    val key: String,
    val args: List<Any> = emptyList(),
    val quantity: Int? = null,
)

/**
 * Localisation carrier attached alongside an [Explanation]'s English text.
 *
 * Every field is optional: `null` (or a short list) means "keep the English"
 * for that slot. Lists are positional — item *i* localises item *i* of the
 * matching English list, and a missing index falls back to that English item.
 * [key] is the stable entry id used by tests and tooling; it does not decide
 * which resource is read, each [LocalizedText] does that.
 */
data class ExplanationL10n(
    val key: String,
    val definition: LocalizedText? = null,
    val formula: LocalizedText? = null,
    val symbols: List<LocalizedText?> = emptyList(),
    val conditions: List<LocalizedText?> = emptyList(),
    val method: LocalizedText? = null,
    /** Indexed like [Explanation.steps]; `null` marks an engine-produced step. */
    val steps: List<LocalizedText?> = emptyList(),
    val interpretation: LocalizedText? = null,
    val verification: LocalizedText? = null,
    val limitations: LocalizedText? = null,
)
