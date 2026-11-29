package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.Explanation

/**
 * Pure screen-layer section data for converter explainers.
 *
 * Converters have no engine-produced [Explanation]: their explanation prose
 * lives in `FormulaCard` bodies, family/engine notes and the shared
 * `explain_convert_*` strings. This builder assembles those already-resolved
 * strings into the canonical [Explanation] model so screens can render them
 * through the shared explainer card instead of stacking `FormulaCard` and
 * `InfoNote` surfaces.
 *
 * Every argument is a plain `String` resolved on the Compose side (via
 * `stringResource`, `localizedEngineNotes` or `localizedEngineString`). This
 * keeps the builder free of Android dependencies and leaves the canonical
 * English text byte-identical for JVM tests. No `Explanation.l10n` keys are
 * attached: converter prose is resolved at the seam by
 * [ConvertExplanationProse] and the existing engine helpers, and the shared
 * `ExplanationRes` registry intentionally does not carry converter keys.
 */
object ConvertExplanations {
    /**
     * Build the explanation shown under a converter's result table.
     *
     * @param formula notation from the current `FormulaCard` (may be null when
     *   the tool has no formula to show).
     * @param symbols symbol/meaning pairs from the current `FormulaCard`; the
     *   notation is the key and the already-localised meaning is the value.
     * @param method the already-resolved `explain_convert_*_explanation` prose.
     * @param notes already-resolved family/engine notes; shown as a bulleted
     *   "Notes" section instead of a run of standalone `InfoNote`s.
     * @param limitations optional scope prose (currently unused by converters).
     */
    fun build(
        formula: String? = null,
        symbols: List<Pair<String, String>> = emptyList(),
        method: String? = null,
        notes: List<String> = emptyList(),
        limitations: String? = null,
    ): Explanation = Explanation(
        formula = formula,
        symbols = symbols,
        method = method,
        conditions = notes,
        limitations = limitations,
    )
}
