package com.calcsuite.ui.tools.calculus

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.i18n.localizedCalculusExplanation

/**
 * ExplanationCards with the Calculus category registry applied first. The
 * resolved model is passed on without l10n metadata so the shared component
 * does not attempt to resolve the category-local keys a second time.
 */
@Composable
fun CalculusExplanationCards(
    explanation: Explanation,
    stepsTitle: String = stringResource(R.string.explain_step_by_step_work_title),
) {
    ExplanationCards(
        explanation = localizedCalculusExplanation(explanation).copy(l10n = null),
        stepsTitle = stepsTitle,
    )
}
