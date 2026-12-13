package com.calcsuite.ui.tools.algebra

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.GcfLcmEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.localizedEngineError

@Composable
fun GcfLcmToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()

    var input by rememberSaveable { mutableStateOf(args.prefill("input") ?: "18, 24") }

    val parsed = GcfLcmEngine.parseIntegers(input)
    val values = (parsed as? CalcResult.Ok)?.value
    val parseError = (parsed as? CalcResult.Err)?.error?.message
    val parseErrorL10n = (parsed as? CalcResult.Err)?.error?.l10n

    val report = remember(fmt, input) {
        values?.let { GcfLcmEngine.analyze(it).valueOrNull() }
    }
    val gcfCopyLabel = stringResource(R.string.tools_algebra_gcf_copy_cd)

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        actions = {
            TextButton(onClick = { input = "18, 24" }) { Text(stringResource(R.string.tools_algebra_reset)) }
        },
    ) {
        PlainField(
            label = stringResource(R.string.tools_algebra_gcf_numbers),
            value = input,
            onValueChange = { input = it },
            placeholder = "18, 24, 36",
            error = localizedEngineError(parseErrorL10n, parseError),
            singleLine = false,
            monospace = true,
        )
        InfoNote(stringResource(R.string.tools_algebra_gcf_note))

        if (report != null) {
            val savedTitle = stringResource(
                R.string.tools_algebra_gcf_saved_title,
                report.values.joinToString(", "),
            )
            val savedValue = stringResource(
                R.string.tools_algebra_gcf_saved_value,
                report.gcf,
                report.lcm,
            )
            ResultCard(
                label = pluralStringResource(
                    R.plurals.tools_algebra_gcf_result_label,
                    report.values.size,
                    report.values.size,
                ),
                value = report.gcf.toString(),
                caption = if (report.lcm.signum() == 0) {
                    stringResource(R.string.tools_algebra_gcf_lcm_zero_caption)
                } else {
                    null
                },
                onCopy = { copy(it, gcfCopyLabel) },
                copyValue = report.gcf.toString(),
                onSave = { args.onRecord.record(savedTitle, savedValue, mapOf("input" to input)) },
            )

            Column(Modifier.fillMaxWidth()) {
                ResultRow(
                    stringResource(R.string.tools_algebra_gcf_least_common_multiple),
                    report.lcm.toString(),
                    emphasis = true,
                )
                ResultRow(stringResource(R.string.tools_algebra_count), report.values.size.toString())
                ResultRow(stringResource(R.string.tools_algebra_values), report.values.joinToString(", "))
            }

            if (report.factorizations.isNotEmpty()) {
                SectionCard(title = stringResource(R.string.tools_algebra_gcf_prime_factorizations)) {
                    report.factorizations.forEach { factorization ->
                        ResultRow(
                            factorization.n.toString(),
                            factorization.factors.joinToString(" × ") { factor ->
                                if (factor.exponent == 1) factor.prime.toString()
                                else "${factor.prime}^${factor.exponent}"
                            },
                        )
                    }
                }
            }

        } else if (parseError != null) {
            ResultCard(
                label = stringResource(R.string.tools_algebra_results),
                value = null,
                error = localizedEngineError(parseErrorL10n, parseError),
            )
        }

        FormulaCard(
            formula = "gcd(a, b) via Euclid;  lcm(a, b) = |a × b| ÷ gcd(a, b)",
            explanation = stringResource(R.string.tools_algebra_gcf_formula_explanation),
            variables = listOf(
                "gcd" to stringResource(R.string.tools_algebra_gcf_var_gcd),
                "lcm" to stringResource(R.string.tools_algebra_gcf_var_lcm),
            ),
        )
        InfoNote(stringResource(R.string.tools_algebra_gcf_exact_note))

        ExplanationCards(AlgebraExplanationsNumber.gcfLcmExplanation(report))
    }
}
