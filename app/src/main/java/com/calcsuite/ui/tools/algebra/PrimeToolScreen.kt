package com.calcsuite.ui.tools.algebra

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.CalcResult
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.Factorization
import com.calcsuite.engine.algebra.PrimeCheck
import com.calcsuite.engine.algebra.PrimeEngine
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.components.rememberCopyAction
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.theme.LocalNumberTextStyle
import com.calcsuite.ui.tools.ToolArgs
import java.math.BigInteger
import com.calcsuite.ui.tools.prefill
import com.calcsuite.ui.i18n.AlgebraVerdictL10n
import com.calcsuite.ui.i18n.localizedDeviceString
import com.calcsuite.ui.i18n.localizedEngineError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Numbers above this many digits are not factorized live (trial/rho time). */
private const val LIVE_FACTOR_DIGIT_LIMIT = 16

/** Short pause so typing a long number does not start a run for every digit. */
private const val PRIME_DEBOUNCE_MS = 150L

/** The four answers that belong to one input, produced by one background run. */
private data class PrimeWork(
    val check: PrimeCheck?,
    val factorization: CalcResult<Factorization>?,
    val next: BigInteger?,
    val previous: BigInteger?,
)

@Composable
fun PrimeToolScreen(args: ToolArgs) {
    val fmt = rememberFmt()
    val copy = rememberCopyAction()

    var input by rememberSaveable { mutableStateOf(args.prefill("input", "number") ?: "97") }
    val n = Num.parseIntOrNull(input)
    // Mirror the engine's cap so typing more digits never starts the 40-base
    // Miller-Rabin work (or a neighbour search) on the composition thread.
    val tooLargeForPrimality = n != null && n.abs().toString().length > PrimeEngine.MAX_PRIME_DIGITS

    // The primality tests, the factorization and both neighbour searches all
    // work on BigInteger values, so they run together off the main thread.
    // A new input cancels the old run, and its answer is thrown away: the four
    // values on the screen always belong to the same number.
    var work by remember { mutableStateOf<PrimeWork?>(null) }
    var calculating by remember { mutableStateOf(false) }
    LaunchedEffect(input, n, tooLargeForPrimality) {
        work = null
        calculating = false
        if (n == null || tooLargeForPrimality) return@LaunchedEffect
        delay(PRIME_DEBOUNCE_MS)
        calculating = true
        val caller = currentCoroutineContext()
        val cancelled = {
            if (!caller.isActive) throw CancellationException()
        }
        val next = withContext(Dispatchers.Default) {
            val check = PrimeEngine.isPrime(n, cancelled)
            val factor = if (n >= BigInteger.valueOf(2L) &&
                n.toString().length <= LIVE_FACTOR_DIGIT_LIMIT
            ) {
                PrimeEngine.factorizeDetailed(n, cancelled)
            } else {
                null
            }
            val after = PrimeEngine.nextPrime(n, cancelled).valueOrNull()
            val before = PrimeEngine.previousPrime(n, cancelled)
            PrimeWork(check, factor, after, before)
        }
        if (caller.isActive) {
            work = next
            calculating = false
        }
    }
    val check = work?.check
    val factorization: CalcResult<Factorization>? = work?.factorization
    val nextPrime = work?.next
    val previousPrime = work?.previous

    val verdict: String? = when {
        n == null -> null
        check == null -> null
        check.isPrime -> stringResource(R.string.tools_algebra_prime_verdict_prime)
        n.signum() < 0 -> stringResource(R.string.tools_algebra_prime_verdict_negative)
        n.signum() == 0 -> stringResource(R.string.tools_algebra_prime_verdict_zero)
        n == BigInteger.ONE -> stringResource(R.string.tools_algebra_prime_verdict_neither)
        else -> stringResource(R.string.tools_algebra_prime_verdict_composite)
    }
    val verdictCaption: String? = when {
        check == null -> null
        !check.isPrime -> stringResource(R.string.tools_algebra_prime_caption_divisor)
        check.proven -> stringResource(R.string.tools_algebra_prime_caption_proven)
        else -> stringResource(R.string.tools_algebra_prime_caption_probable)
    }
    val inputError: String? = when {
        input.isBlank() -> stringResource(R.string.tools_algebra_error_whole_number)
        n == null -> stringResource(R.string.tools_algebra_error_valid_whole_number)
        tooLargeForPrimality -> stringResource(
            R.string.tools_algebra_prime_error_digits,
            PrimeEngine.MAX_PRIME_DIGITS,
        )
        else -> null
    }
    val verdictCopyLabel = stringResource(R.string.tools_algebra_verdict)

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        actions = {
            TextButton(onClick = { input = "97" }) { Text(stringResource(R.string.tools_algebra_reset)) }
        },
    ) {
        NumberField(
            label = stringResource(R.string.tools_algebra_number),
            value = input,
            onValueChange = { input = it },
            placeholder = "97",
            error = inputError,
        )
        if (calculating) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoNote(
            stringResource(
                R.string.tools_algebra_prime_note,
                PrimeEngine.MAX_PRIME_DIGITS,
            ),
        )

        if (check != null) {
            ResultCard(
                label = verdictCopyLabel,
                value = verdict,
                caption = verdictCaption,
                onCopy = { copy(it, verdictCopyLabel) },
                copyValue = verdict,
                onSave = verdict?.let { text ->
                    {
                    args.onRecord.record(
                        "primality of \${check.n}",
                        text,
                        mapOf("input" to input),
                    )
                }
                },
            )

            Column(Modifier.fillMaxWidth()) {
                ResultRow(stringResource(R.string.tools_algebra_number), check.n.toString())
                ResultRow(stringResource(R.string.tools_algebra_digits), check.n.abs().toString().length.toString())
                nextPrime?.let {
                    ResultRow(stringResource(R.string.tools_algebra_next_prime), it.toString())
                }
                ResultRow(
                    stringResource(R.string.tools_algebra_previous_prime),
                    previousPrime?.toString()
                        ?: stringResource(R.string.tools_algebra_prime_no_smaller),
                )
            }

            if (check.n >= BigInteger.valueOf(2L)) {
                when (factorization) {
                    is CalcResult.Ok -> {
                        val value = factorization.value
                        SectionCard(title = stringResource(R.string.tools_algebra_prime_factorization)) {
                            if (value.factors.isEmpty()) {
                                Text(
                                    stringResource(R.string.tools_algebra_prime_no_factors_text),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            value.factors.forEach { factor ->
                                ResultRow(
                                    stringResource(R.string.tools_algebra_factor),
                                    if (factor.exponent == 1) factor.prime.toString()
                                    else "${factor.prime}^${factor.exponent}",
                                )
                            }
                            Text(
                                if (value.factors.isEmpty()) {
                                    stringResource(R.string.tools_algebra_prime_no_factors_inline)
                                } else {
                                    value.factors.joinToString(" × ") { factor ->
                                        if (factor.exponent == 1) factor.prime.toString()
                                        else "${factor.prime}^${factor.exponent}"
                                    }
                                },
                                style = LocalNumberTextStyle.current.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            )
                        }
                    }
                    is CalcResult.Err -> InfoNote(
                        stringResource(
                            R.string.tools_algebra_prime_factorization_error,
                            localizedEngineError(factorization.error),
                        ),
                    )
                    null -> if (n != null && n.toString().length > LIVE_FACTOR_DIGIT_LIMIT) {
                        InfoNote(
                            stringResource(
                                R.string.tools_algebra_prime_skipped_note,
                                LIVE_FACTOR_DIGIT_LIMIT,
                            ),
                        )
                    }
                }
            }

            val stepDefinition = stringResource(R.string.tools_algebra_prime_step_definition)
            val stepProven = stringResource(R.string.tools_algebra_prime_step_proven)
            val stepProbable = stringResource(R.string.tools_algebra_prime_step_probable)
            val stepComposite = stringResource(R.string.tools_algebra_prime_step_composite)
            val divisorStep = (factorization as? CalcResult.Ok)?.value?.factors?.firstOrNull()?.let {
                stringResource(R.string.tools_algebra_prime_step_divisor_found, it.prime)
            }
            val steps = buildList {
                when {
                    check.n < BigInteger.valueOf(2L) -> add(stepDefinition)
                    check.isPrime && check.proven -> add(stepProven)
                    check.isPrime -> add(stepProbable)
                    else -> {
                        add(stepComposite)
                        divisorStep?.let { add(it) }
                    }
                }
            }
            if (steps.isNotEmpty()) StepsCard(steps)

            InfoNote(
                localizedDeviceString(check.explanation, AlgebraVerdictL10n::primeVerdict),
            )
            InfoNote(stringResource(R.string.tools_algebra_prime_select_note))
        } else if (inputError != null) {
            ResultCard(label = verdictCopyLabel, value = null, error = inputError)
        }

        FormulaCard(
            formula = stringResource(R.string.tools_algebra_prime_formula),
            explanation = stringResource(R.string.tools_algebra_prime_formula_explanation),
            variables = listOf(
                "Miller-Rabin" to stringResource(R.string.tools_algebra_prime_var_miller_rabin),
                "proven" to stringResource(R.string.tools_algebra_prime_var_proven),
            ),
        )
        SelectionContainer {
            Text(
                stringResource(R.string.tools_algebra_prime_trial_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        ExplanationCards(AlgebraExplanationsNumber.primeExplanation(check, factorization))
    }
}
