package com.calcsuite.ui.tools.finance

import com.calcsuite.engine.advanced.Explanation

/**
 * Pure section data for the Finance explainers.
 *
 * Finance screens already produce every string they need: tool descriptions,
 * `explain_finance_*` prose, engine notes (resolved through
 * [com.calcsuite.ui.i18n.FinanceExplanationProse]) and runtime working (resolved
 * through [com.calcsuite.ui.i18n.FinanceStepL10n]). A screen resolves those
 * strings at the Compose seam and hands the results to [build]; the pure model
 * then goes to the shared [com.calcsuite.ui.components.ExplanationCards].
 *
 * No `Explanation.l10n` keys are attached: the category uses its own prose
 * resolvers, so resolving here avoids a second lookup through the shared
 * `ExplanationRes` registry (which does not carry finance keys).
 *
 * ## All prose lives in the one accordion
 *
 * The former standalone `FormulaCard` has been retired. Its three pieces move
 * into the shared explainer: [Content.formula] + [Content.symbols] become the
 * "Formula" section (formula text followed by the symbol legend), and
 * [Content.method] becomes the "Method" section. Result tables and interactive
 * controls stay outside the card on each screen.
 */
object FinanceExplanations {
    /**
     * Already-localized strings for one Finance screen. All fields except
     * [definition] are optional; the shared card simply omits empty sections.
     * The formula, symbol legend and method are carried here (they used to be
     * passed to a separate `FormulaCard`), so each appears exactly once inside
     * the one shared accordion.
     */
    data class Content(
        val definition: String,
        val formula: String? = null,
        val symbols: List<Pair<String, String>> = emptyList(),
        val conditions: List<String> = emptyList(),
        val method: String? = null,
        val steps: List<String> = emptyList(),
        val interpretation: String? = null,
        val verification: String? = null,
        val limitations: String? = null,
    )

    /**
     * Build the canonical model without touching any localization registry.
     * Blank conditions are dropped so the shared card never renders an empty
     * bullet; ordered steps are copied as-is.
     */
    fun build(content: Content): Explanation = Explanation(
        definition = content.definition,
        formula = content.formula,
        symbols = content.symbols,
        conditions = content.conditions.filter { it.isNotBlank() },
        method = content.method,
        steps = content.steps,
        interpretation = content.interpretation,
        verification = content.verification,
        limitations = content.limitations,
    )
}
