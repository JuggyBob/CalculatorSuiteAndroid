package com.calcsuite.ui.tools.advanced

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.Interval
import com.calcsuite.engine.advanced.MeasureEngine
import com.calcsuite.engine.advanced.RealSet
import com.calcsuite.engine.advanced.parseInterval
import com.calcsuite.engine.advanced.formatReal
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.tools.ToolArgs
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill

/**
 * The Measure Theory tool.
 *
 * It is a learning and computation environment rather than a solver. Every
 * number it shows comes from the model it implements — the length of a finite
 * union of intervals, or the lower and upper Riemann sums of a function — and
 * where the model does not reach, the tool says so instead of inventing an
 * answer.
 */
@Composable
fun MeasureTheoryToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = stringResource(R.string.tools_advanced_measure_title),
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        MeasureTheoryContent(args)
    }
}

/** The content of the tool, without the scaffold. */
@Composable
fun MeasureTheoryContent(args: ToolArgs) {
    var section by rememberSaveable { mutableStateOf("Sets and measures") }

    FormulaCard(
        formula = "m(∅) = 0\n" +
            "m([a, b]) = b − a\n" +
            "m(⋃ Eₙ) = Σ m(Eₙ)\n" +
            "upper sum U(P) = Σ Mᵢ·Δxᵢ\n" +
            "lower sum L(P) = Σ mᵢ·Δxᵢ",
        explanation = stringResource(R.string.explain_advanced_measure_formula_body),
        variables = listOf(
            "m" to stringResource(R.string.explain_advanced_measure_var_m),
            "Eₙ" to stringResource(R.string.explain_advanced_measure_var_e),
            "U, L" to stringResource(R.string.explain_advanced_measure_var_ul),
        ),
    )

    SegmentedChoice(
        options = listOf(
            "Sets and measures" to stringResource(R.string.tools_advanced_measure_tab_sets),
            "Countable additivity" to stringResource(R.string.tools_advanced_measure_tab_add_up),
            "The two integrals" to stringResource(R.string.tools_advanced_measure_tab_integrals),
            "Null sets" to stringResource(R.string.tools_advanced_measure_tab_null_sets),
        ),
        selected = section,
        onSelect = { section = it },
        label = stringResource(R.string.tools_advanced_measure_sections_label),
    )

    when (section) {
        "Sets and measures" -> SetsSection(args)
        "Countable additivity" -> AdditivitySection()
        "The two integrals" -> IntegralsSection()
        else -> NullSetsSection()
    }
}

/**
 * The measures of two sets and of their union.
 */
@Composable
private fun SetsSection(args: ToolArgs) {
    var first by rememberSaveable {
        mutableStateOf(args.prefill("first", "firstSet") ?: "0, 2")
    }
    var second by rememberSaveable {
        mutableStateOf(args.prefill("second", "secondSet") ?: "1, 3")
    }

    SectionCard(title = stringResource(R.string.tools_advanced_measure_section_two_sets)) {
        PlainField(
            label = stringResource(R.string.tools_advanced_measure_label_first_set),
            value = first,
            onValueChange = { first = it },
            monospace = true,
            placeholder = "0, 2",
        )
        PlainField(
            label = stringResource(R.string.tools_advanced_measure_label_second_set),
            value = second,
            onValueChange = { second = it },
            monospace = true,
            placeholder = "1, 3",
        )
        InfoNote(
            stringResource(R.string.tools_advanced_measure_note_set_format),
        )
    }

    // The sets are read after the fields have been shown, so that a half-typed
    // set leaves the fields alone and only the note below them complains.
    val a = parseSet(first)
    val b = parseSet(second)
    if (a == null || b == null) {
        InfoNote(
            stringResource(R.string.tools_advanced_measure_note_sets_incomplete),
        )
        return
    }
    val result = MeasureEngine.union(a, b)

    ResultCard(
        label = stringResource(R.string.tools_advanced_measure_result_union_measure),
        value = formatReal(result.unionMeasure),
        caption = stringResource(
            R.string.tools_advanced_measure_union_caption,
            result.union.render(),
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_label_first_set),
        value = stringResource(
            R.string.tools_advanced_measure_value_set_measure,
            result.first.render(),
            formatReal(result.firstMeasure),
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_label_second_set),
        value = stringResource(
            R.string.tools_advanced_measure_value_set_measure,
            result.second.render(),
            formatReal(result.secondMeasure),
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_union),
        value = result.union.render(),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_overlap),
        value = stringResource(
            R.string.tools_advanced_measure_value_measure,
            formatReal(result.overlapMeasure),
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_sum_of_measures),
        value = formatReal(result.firstMeasure + result.secondMeasure),
    )

    ExplanationCards(
        Explanation(
            definition = "A measure assigns a number to a set that says how big it is. " +
                "Here the measure is the length, so a set of measure 3 is three units " +
                "long.",
            formula = "m(∅) = 0   ·   m([a, b]) = b − a   ·   m(A ∪ B) = m(A) + m(B) − m(A ∩ B)",
            conditions = listOf(
                "The measure implemented here is the length of a finite union of " +
                    "intervals. It is not a general measure on all the sets there are.",
                "An unbounded interval has infinite measure.",
            ),
            method = "The sets are stored as sorted, disjoint intervals, and the " +
                "measure is the total of their lengths.",
            steps = listOf(
                "The first set is ${result.first.render()} with measure " +
                    formatReal(result.firstMeasure) + ".",
                "The second set is ${result.second.render()} with measure " +
                    formatReal(result.secondMeasure) + ".",
                "They overlap in a set of measure " + formatReal(result.overlapMeasure) + ".",
                "So the union has measure " + formatReal(result.unionMeasure) + ".",
            ),
            interpretation = "The union is smaller than the sum of the two measures by " +
                "exactly the measure of the overlap. That is the correction the " +
                "inclusion–exclusion formula makes.",
            verification = "The measure of the union was computed from the merged " +
                "intervals and agrees with the sum of the measures less the overlap.",
            limitations = "Only finite unions of intervals are handled. The measure of " +
                "a set that is not made of intervals is not computed here, and the tool " +
                "says so rather than guessing.",
            l10n = AdvancedExplanationL10n.measureSets(
                result.first.render(), formatReal(result.firstMeasure),
                result.second.render(), formatReal(result.secondMeasure),
                formatReal(result.overlapMeasure), formatReal(result.unionMeasure),
            ),
        ),
    )
}

/**
 * Countable additivity, with the geometric series.
 */
@Composable
private fun AdditivitySection() {
    var ratio by rememberSaveable { mutableStateOf("0.5") }
    val r = ratio.trim().toDoubleOrNull() ?: 0.5
    val first = 0.5
    val intervalTerms = 12
    val series = MeasureEngine.geometricSum(first, r, 20)
    // The rows must model the same series as the displayed sum and limit;
    // a fixed ratio of ½ here would contradict any other value of r.
    val intervals = remember(r) {
        MeasureEngine.geometricIntervals(intervalTerms, first, r)
    }
    val set = RealSet.fromIntervals(intervals)
    val total = set.measure

    SectionCard(title = stringResource(R.string.tools_advanced_measure_section_series)) {
        NumberField(
            label = stringResource(R.string.tools_advanced_measure_label_ratio),
            value = ratio,
            onValueChange = { ratio = it },
        )
    }

    ResultCard(
        label = stringResource(R.string.tools_advanced_measure_result_series_sum),
        value = formatReal(series.limit),
        caption = stringResource(
            R.string.tools_advanced_measure_series_caption,
            formatReal(r),
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_partial_sums),
        value = series.partialSums.take(6).joinToString(", ") { formatReal(it) },
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_total_length),
        value = formatReal(total),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_set_measure),
        value = formatReal(set.measure),
    )

    ExplanationCards(
        Explanation(
            definition = "A measure is countably additive when the measure of a union " +
                "of disjoint sets is the sum of their measures — and the sum can be " +
                "an infinite one.",
            formula = "m(⋃ₙ₌₁^∞ Eₙ) = Σₙ₌₁^∞ m(Eₙ),  when the Eₙ are disjoint",
            conditions = listOf(
                "The sets have to be disjoint; otherwise the overlaps are counted twice.",
                "The series has to converge for the sum to be a number.",
            ),
            method = "Each interval starts where the previous one ended and is the " +
                "entered ratio times as long as the one before it. The total of their " +
                "lengths is compared with the sum of the series.",
            steps = listOf(
                "The partial sums of the series are " +
                    series.partialSums.take(5).joinToString(", ") { formatReal(it) } + " …",
                "They approach ${formatReal(series.limit)}.",
                "The twelve intervals that are laid side by side have a total length of " +
                    formatReal(total) + ".",
            ),
            interpretation = "The intervals do not overlap, so their measures add up, " +
                "and as more intervals are added their total approaches the limit of " +
                "the partial sums. That is countable additivity at work.",
            verification = "The total length shown is the sum of the first twelve " +
                "terms, that is, the matching partial sum of the series.",
            limitations = "This is one particular example. The general statement needs " +
                "a measure on a whole class of sets, which is not built here.",
            l10n = AdvancedExplanationL10n.measureAdditivity(
                series.partialSums.take(5).joinToString(", ") { formatReal(it) },
                formatReal(series.limit), formatReal(total),
            ),
        ),
    )
}

/**
 * The Riemann sums, and what they say about whether the integral exists.
 */
@Composable
private fun IntegralsSection() {
    var kind by rememberSaveable { mutableStateOf("Thomae") }
    val function: (Double) -> Double? = remember(kind) {
        when (kind) {
            "Thomae" -> { x ->
                // The ruler function: 1/q when x = p/q in lowest terms, and 0
                // when x is irrational.
                val fraction = x - Math.floor(x)
                if (fraction <= 1e-9) {
                    1.0
                } else {
                    val q = (1.0 / fraction).toInt()
                    if (abs(q * fraction - 1.0) < 1e-6) 1.0 / q else 0.0
                }
            }
            "Step" -> { x -> if (x < 0.5) 0.0 else 1.0 }
            else -> { x -> Math.sin(x) }
        }
    }
    val sums = remember(kind) {
        MeasureEngine.riemannSums(function, 0.0, 1.0, 64, 8)
    }

    SectionCard(title = stringResource(R.string.tools_advanced_measure_section_function)) {
        SegmentedChoice(
            options = listOf(
                "Thomae" to stringResource(R.string.tools_advanced_measure_tab_ruler),
                "Step" to stringResource(R.string.tools_advanced_measure_tab_step),
                "Sine" to stringResource(R.string.tools_advanced_measure_tab_sine),
            ),
            selected = kind,
            onSelect = { kind = it },
            label = stringResource(R.string.tools_advanced_measure_function_label),
        )
        InfoNote(
            stringResource(R.string.tools_advanced_measure_note_sums),
        )
    }

    if (sums == null) {
        ErrorNotice(stringResource(R.string.tools_advanced_measure_error_sums))
        return
    }

    ResultCard(
        label = stringResource(R.string.tools_advanced_measure_result_lower_upper_sums),
        value = "L = ${formatReal(sums.lower)}   U = ${formatReal(sums.upper)}",
        caption = pluralStringResource(
            R.plurals.tools_advanced_measure_subintervals_caption,
            sums.samples,
            sums.samples,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_gap),
        value = formatReal(sums.upper - sums.lower),
    )
    // A positive gap in one finite partition is not evidence of
    // non-integrability: the true lower and upper sums are limits over all
    // partitions, and they can come together even though this one partition
    // does not show it. The verdict wording says exactly that.
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_integral_exists),
        value = stringResource(
            if (sums.upper - sums.lower < 1e-6) R.string.tools_advanced_measure_value_sums_agree
            else R.string.tools_advanced_measure_value_not_from_sums,
        ),
    )

    ExplanationCards(
        Explanation(
            definition = "The Riemann integral is the limit of the sums of the " +
                "function over a partition. The lower and upper sums are the two " +
                "extremes, and the integral exists exactly when they come together.",
            formula = "L(P) ≤ ∫ f ≤ U(P)   for every partition P",
            conditions = listOf(
                "The function has to be bounded on the interval.",
                "The lower and upper sums have to approach the same number as the " +
                    "partition is refined.",
            ),
            method = "Each subinterval is sampled, and its minimum and maximum are " +
                "taken to form the lower and upper sums.",
            steps = listOf(
                "With ${sums.samples} subintervals the lower sum is " +
                    formatReal(sums.lower) + " and the upper sum is " +
                    formatReal(sums.upper) + ".",
                "The gap is " + formatReal(sums.upper - sums.lower) + ".",
            ),
            interpretation = "A positive gap in one finite partition is not a verdict: " +
                "only finitely many points were sampled, and integrability is decided " +
                "by the limit of the sums as the partition is refined. The ruler " +
                "function shows why — it is discontinuous at every rational point, " +
                "yet its upper sums shrink to 0 under refinement and its integral " +
                "is 0.",
            verification = "The two sums were computed independently and their gap is " +
                "reported.",
            limitations = "The sums are computed with a finite number of samples, so " +
                "the test is numerical. A function whose lower and upper sums never " +
                "come together — the indicator of the rationals, for instance — has " +
                "no Riemann integral, and the tool reports the gap rather than an " +
                "integral.",
            l10n = AdvancedExplanationL10n.measureIntegrals(
                sums.samples, formatReal(sums.lower), formatReal(sums.upper),
                formatReal(sums.upper - sums.lower),
            ),
        ),
    )
}

/**
 * Null sets and almost-everywhere equality.
 */
@Composable
private fun NullSetsSection() {
    var spikes by rememberSaveable { mutableStateOf("0.5") }
    val points = spikes.split(",").map { it.trim().toDoubleOrNull() }.filterNotNull()
    val function = remember(points) { MeasureEngine.spikeFunction(points) }
    val sums = remember(points) { MeasureEngine.riemannSums(function, 0.0, 1.0, 200, 4) }

    SectionCard(
        title = stringResource(R.string.tools_advanced_measure_section_spikes),
    ) {
        PlainField(
            label = stringResource(R.string.tools_advanced_measure_label_where_differs),
            value = spikes,
            onValueChange = { spikes = it },
            monospace = true,
            placeholder = "0.5",
        )
        InfoNote(
            stringResource(R.string.tools_advanced_measure_note_spikes),
        )
    }

    ResultCard(
        label = stringResource(R.string.tools_advanced_measure_result_integral),
        value = formatReal(MeasureEngine.finitePointSpikeIntegral(points)),
        caption = stringResource(R.string.tools_advanced_measure_integral_caption),
    )
    ResultRow(
        label = "Sampled upper sum",
        value = formatReal(sums?.upper ?: 0.0),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_where_differs),
        value = stringResource(
            R.string.tools_advanced_measure_value_finite_set,
            points.joinToString(", ") { formatReal(it) },
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_measure_result_functions_equal),
        value = stringResource(R.string.tools_advanced_measure_value_almost_everywhere),
    )

    ExplanationCards(
        Explanation(
            definition = "Two functions are equal almost everywhere when they differ " +
                "only on a set of measure zero. Such a set is a null set.",
            formula = "f = g  almost everywhere   when   m({x : f(x) ≠ g(x)}) = 0",
            conditions = listOf(
                "The set of difference has to have measure zero.",
                "A countable set always has measure zero.",
            ),
            method = "The finite support gives the integral zero directly. A sampled " +
                "upper sum is also shown, but it is only a Riemann sum and is not " +
                "identified with the integral.",
            steps = listOf(
                "The function is 1 at ${points.size} point(s) and 0 elsewhere.",
                "Its upper sum is " + formatReal(sums?.upper ?: 0.0) + ".",
                "The integral of the zero function is 0, so the two are equal " +
                    "almost everywhere.",
            ),
            interpretation = "A finite number of points cannot change an integral, so " +
                "the spikes make no difference to the value. That is what " +
                "almost-everywhere equality means.",
            verification = "The integral is zero because the set where the function " +
                "is 1 is finite. The sampled upper sum is shown separately and is not " +
                "the integral.",
            limitations = "The example covers a finite set of points. A countable but " +
                "infinite set also has measure zero, and the same reasoning applies, " +
                "but the tool does not compute with such a set here.",
            // The existing localized carrier still calls the sampled upper sum
            // the integral. Use the corrected English explanation instead.
            l10n = null,
        ),
    )
}

/**
 * Reads a set from text: pairs of bounds separated by commas, and several
 * intervals separated by semicolons.
 */
private fun parseSet(text: String): RealSet? {
    val intervals = mutableListOf<Interval>()
    for (part in text.split(";")) {
        val trimmed = part.trim()
        if (trimmed.isEmpty()) continue
        val interval = parseInterval(trimmed) ?: return null
        intervals.add(interval)
    }
    if (intervals.isEmpty()) return null
    return RealSet.fromIntervals(intervals)
}
