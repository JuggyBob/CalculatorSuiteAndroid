package com.calcsuite.ui.i18n

import com.calcsuite.engine.algebra.inequality.InequalityMode
import com.calcsuite.engine.algebra.inequality.InequalityResult
import com.calcsuite.engine.algebra.inequality.InequalitySolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure JVM checks for the additive inequality-localisation layer. No Android
 * runtime: the mapper is a plain English-to-key table, the registry is a map
 * of strings to ids, and the resolver rules are shared pure helpers.
 *
 * The important invariant is that every canonical English step still formats
 * back to itself byte for byte, so the engine and its substring assertions
 * are untouched by localisation.
 */
class InequalityExplanationL10nTest {

    private fun resourceFile(name: String): File {
        val local = File("src/main/res/values/$name")
        return if (local.exists()) local else File("../app/src/main/res/values/$name")
    }

    private val bodies: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        val text = resourceFile("strings_explain_inequality.xml").readText()
        for (match in Regex("<string name=\"([^\"]+)\"(?:[^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)) {
            map[match.groupValues[1]] = match.groupValues[2]
                .replace("\\'", "'")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }
        map
    }

    private fun assertRoundTrip(english: String, expectedKey: String? = null) {
        val text = InequalityExplanationL10n.text(english)
        assertNotNull("unmapped: $english", text)
        val key = text!!.key
        if (expectedKey != null) assertEquals(expectedKey, key)
        assertNotNull("unregistered: $key", InequalityExplanationRes.idFor(key))
        val template = bodies[key] ?: error("missing English resource: $key")
        assertEquals("$key argument count", text.args.size, ExplanationFormat.indices(template).size)
        assertEquals("$key round trip", english, ExplanationFormat.format(template, text.args))
    }

    /** All 81 keys, with the canonical English sentence each one reconstructs. */
    private val allEnglish: List<Pair<String, String>> = listOf(
        "The expression contains an absolute value, so it is split into the cases that an absolute value creates, and the answer is where they overlap." to
            "explain_inequality_step_absolute_opening",
        "No value satisfies every condition, so the solution set is empty." to
            "explain_inequality_step_empty_solution",
        "The solution set is (−∞, −2] ∪ [2, ∞)." to "explain_inequality_step_solution_set",
        "Take the union with the previous set: a value qualifies if either part is satisfied." to
            "explain_inequality_step_union",
        "Intersect with the previous set: a value qualifies only if every part is satisfied." to
            "explain_inequality_step_intersect",
        "This is a rational inequality in x." to "explain_inequality_step_kind_rational",
        "This is a constant inequality in x." to "explain_inequality_step_kind_constant",
        "This is a linear inequality in x." to "explain_inequality_step_kind_linear",
        "This is a quadratic inequality in x." to "explain_inequality_step_kind_quadratic",
        "This is a cubic inequality in x." to "explain_inequality_step_kind_cubic",
        "This is a quartic inequality in x." to "explain_inequality_step_kind_quartic",
        "This is a polynomial inequality of degree 5 in x." to "explain_inequality_step_kind_polynomial",
        "Move everything to one side: f(x) = x − 1 − (2x + 3) = −x − 4." to
            "explain_inequality_step_move_to_one_side",
        "The inequality is already of the form f(x) ≤ 0." to "explain_inequality_step_already_f_zero",
        "f(x) is the quadratic x^2 − 4, so a = 1, b = 0 and c = −4." to
            "explain_inequality_step_quadratic_coefficients",
        "Its discriminant is Δ = b² − 4ac = (0)² − 4·(1)·(−4) = 16." to
            "explain_inequality_step_discriminant",
        "Δ = 0, so the quadratic touches the axis at one point: it has one repeated root, x = −b ÷ 2a = 2 ÷ 1." to
            "explain_inequality_step_delta_zero",
        "The sign does not change at a repeated root: the quadratic keeps the sign of its leading coefficient on both sides of it." to
            "explain_inequality_step_repeated_root_sign",
        "Δ > 0, so the quadratic crosses the axis twice: it has two distinct real roots, x = (−b ± √Δ) ÷ 2a." to
            "explain_inequality_step_delta_positive",
        "The sign changes at each of them, and because the leading coefficient is 1, the quadratic is positive outside the two roots and negative between them." to
            "explain_inequality_step_sign_pattern_positive",
        "The sign changes at each of them, and because the leading coefficient is −1, the quadratic is negative outside the two roots and positive between them." to
            "explain_inequality_step_sign_pattern_negative",
        "Δ < 0, so the quadratic never crosses the axis: it has no real roots." to
            "explain_inequality_step_delta_negative",
        "The sign is the sign of the leading coefficient everywhere, so the quadratic is positive for every value of x." to
            "explain_inequality_step_everywhere_positive",
        "The sign is the sign of the leading coefficient everywhere, so the quadratic is negative for every value of x." to
            "explain_inequality_step_everywhere_negative",
        "f(x) has no zeros and no poles, so its sign is the same everywhere." to
            "explain_inequality_step_no_zeros_no_poles",
        "Testing x = 0 gives f = 0.5, which satisfies the inequality." to
            "explain_inequality_step_test_zero_satisfies",
        "Testing x = 0 gives f = 0.5, which does not satisfy the inequality." to
            "explain_inequality_step_test_zero_not_satisfies",
        "So every value of x is a solution." to "explain_inequality_step_every_value_solution",
        "So no value of x is a solution." to "explain_inequality_step_no_value_solution",
        "Find where f(x) = 0." to "explain_inequality_step_find_zeros",
        "There are no real zeros, so f never passes through zero." to "explain_inequality_step_no_real_zeros",
        "The zeros are −2, 2." to "explain_inequality_step_zeros_are",
        "The zeros are −1.41, 1.41 (2 of them found numerically)." to
            "explain_inequality_step_zeros_are_numeric",
        "The denominator vanishes at 2, so those points are not in the domain and are always excluded." to
            "explain_inequality_step_denominator_vanishes",
        "The sign of f(x) on each interval decides the answer." to "explain_inequality_step_sign_each_interval",
        "On (−∞, 2), f = 0 → positive — satisfies the inequality." to
            "explain_inequality_step_interval_satisfies_positive",
        "On (−∞, 2), f = 0 → negative — satisfies the inequality." to
            "explain_inequality_step_interval_satisfies_negative",
        "On (−∞, 2), f = 0 → zero — satisfies the inequality." to
            "explain_inequality_step_interval_satisfies_zero",
        "On (−∞, 2), f = 0 → positive — does not satisfy the inequality." to
            "explain_inequality_step_interval_not_satisfies_positive",
        "On (−∞, 2), f = 0 → negative — does not satisfy the inequality." to
            "explain_inequality_step_interval_not_satisfies_negative",
        "On (−∞, 2), f = 0 → zero — does not satisfy the inequality." to
            "explain_inequality_step_interval_not_satisfies_zero",
        "At x = 2 the expression is undefined, so it is excluded." to
            "explain_inequality_step_at_root_undefined",
        "At x = 2, f = 0, so the point is included." to "explain_inequality_step_at_root_included",
        "At x = 2, f = 0, so the point is excluded by the strict comparison." to
            "explain_inequality_step_at_root_excluded_strict",
        "This inequality uses a function that cannot be rearranged into a polynomial, so it is solved by scanning the number line." to
            "explain_inequality_step_non_polynomial_intro",
        "Scanning for where f changes sign found no zeros." to "explain_inequality_step_scan_found_no_zeros",
        "Scanning for where f changes sign found 2 zero(s)." to "explain_inequality_step_scan_found_zeros",
        "Scanning for where f changes sign found no zeros and 1 point(s) where f is undefined." to
            "explain_inequality_step_scan_found_no_zeros_with_poles",
        "Scanning for where f changes sign found 2 zero(s) and 1 point(s) where f is undefined." to
            "explain_inequality_step_scan_found_zeros_with_poles",
        "A scan can miss zeros that fall between two sample points, so the critical points below are approximate." to
            "explain_inequality_step_scan_approximate",
        "These results come from a numerical scan, so the critical points are approximate." to
            "explain_inequality_step_scan_results_approximate",
        "The domain excludes 2, where the denominator is zero." to "explain_inequality_domain_excludes",
        "The domain was found by scanning, so it is approximate." to "explain_inequality_domain_scan_approximate",
        "the denominator is zero here, so this point is excluded" to
            "explain_inequality_chart_note_denominator_zero",
        "the expression is undefined here, so this point is excluded" to
            "explain_inequality_chart_note_undefined",
        "A rational expression changes sign only where its numerator is zero or its denominator is zero. Those points split the number line into intervals, and on each interval the sign is fixed. Testing one point per interval therefore settles the whole inequality." to
            "explain_inequality_principle_rational",
        "A linear expression changes sign exactly once, at its single zero. That zero splits the number line into two intervals with opposite signs, so testing one point on each side settles it." to
            "explain_inequality_principle_linear",
        "A polynomial changes sign only at its real zeros. Those zeros split the number line into intervals, and because the sign is continuous it cannot change inside an interval — so testing one point per interval settles the whole inequality. A zero is included only when the comparison allows equality." to
            "explain_inequality_principle_polynomial",
        "The expression does not depend on the variable, so either every value satisfies the inequality or none does." to
            "explain_inequality_principle_constant",
        "The expression is not a polynomial, so it is solved by scanning the number line for the points where it is zero or undefined and testing the sign between them. The result is approximate." to
            "explain_inequality_principle_non_polynomial",
        "Each linear inequality is one side of a line, and the solution of the system is where all those sides overlap. Testing one point on each side of a line tells you which side to shade, and the overlapping region is the set of points that satisfy every inequality at once." to
            "explain_inequality_principle_plane",
        "This is a system of 1 linear inequality in x and y." to "explain_inequality_plane_step_system_one",
        "This is a system of 2 linear inequalitys in x and y." to "explain_inequality_plane_step_system_many",
        "Rewrite “x > 1” as x > 1." to "explain_inequality_plane_step_rewrite",
        "Its boundary is the line x = 1." to "explain_inequality_plane_step_boundary",
        "Test the point (0, 0): the left side is 1, which is on the required side, so that side is shaded." to
            "explain_inequality_plane_step_test_point_on_side",
        "Test the point (0, 0): the left side is −1, which is not on the required side." to
            "explain_inequality_plane_step_test_point_off_side",
        "Shade the required side of every boundary and keep the region where all of them overlap." to
            "explain_inequality_plane_step_shade",
        "The shaded sides do not overlap anywhere, so the system has no solution." to
            "explain_inequality_plane_step_no_overlap",
        "The feasible region has the corner points (0, 0), (1, 0)." to
            "explain_inequality_plane_step_vertices",
        "positive" to "explain_inequality_sign_positive",
        "negative" to "explain_inequality_sign_negative",
        "zero" to "explain_inequality_sign_zero",
        "Single" to "explain_inequality_mode_single_label",
        "One inequality in one variable, for example 2x + 3 < 11" to "explain_inequality_mode_single_hint",
        "Compound" to "explain_inequality_mode_compound_label",
        "One chain, for example -2 < 3x + 1 <= 10" to "explain_inequality_mode_compound_hint",
        "System" to "explain_inequality_mode_system_label",
        "Several inequalities, one in each field, all of which must hold" to "explain_inequality_mode_system_hint",
        "Two vars" to "explain_inequality_mode_two_vars_label",
        "Linear inequalities in x and y, for example y > 2x - 1" to "explain_inequality_mode_two_vars_hint",
    )

    @Test
    fun everyKeyIsRegisteredAndRoundTripsToByteIdenticalEnglish() {
        assertEquals("key count", 81, allEnglish.size)
        assertEquals("registry matches English resource", bodies.keys, InequalityExplanationRes.keys)
        assertEquals("keys are unique", allEnglish.map { it.second }.toSet().size, allEnglish.size)
        for ((english, key) in allEnglish) assertRoundTrip(english, key)
    }

    @Test
    fun everyResourceHasContiguousPositionalPlaceholders() {
        for ((key, body) in bodies) {
            val indexes = ExplanationFormat.indices(body)
            if (indexes.isEmpty()) continue
            assertEquals("bad placeholders in $key", (1..indexes.size).toSet(), indexes)
        }
    }

    @Test
    fun realEngineProseKeepsItsOrderAndEnglishText() {
        val inputs = listOf(
            "2x + 3 < 11" to InequalityMode.SINGLE,
            "x^2 - 4 >= 0" to InequalityMode.SINGLE,
            "x^2 - 2x + 1 >= 0" to InequalityMode.SINGLE,
            "x^2 + 1 > 0" to InequalityMode.SINGLE,
            "abs(x) <= 3" to InequalityMode.SINGLE,
            "1 / (x - 2) > 0" to InequalityMode.SINGLE,
            "sqrt(x) > 1" to InequalityMode.SINGLE,
            "-2 < 3x + 1 <= 10" to InequalityMode.COMPOUND,
            "y > 2x - 1\ny <= -x + 5" to InequalityMode.TWO_VARIABLE,
        )
        for ((input, mode) in inputs) {
            val result = InequalitySolver.solve(input, mode)
            assertTrue("should solve: $input", result is InequalityResult.Solved || result is InequalityResult.Plane)
            when (result) {
                is InequalityResult.Solved -> {
                    assertResolvedList(result.steps, input)
                    assertRoundTrip(result.principle)
                    result.domainNote?.let { assertRoundTrip(it) }
                    result.signChart.forEach { row ->
                        row.note?.let { assertRoundTrip(it) }
                        assertRoundTrip(row.sign)
                    }
                }
                is InequalityResult.Plane -> {
                    assertResolvedList(result.system.steps, input)
                    assertRoundTrip(result.system.principle)
                }
                else -> Unit
            }
        }
    }

    private fun assertResolvedList(english: List<String>, input: String) {
        val mapped = InequalityExplanationL10n.texts(english)
        assertEquals("one carrier per step: $input", english.size, mapped.size)
        assertTrue(
            "every engine step should be mapped: $input — ${mapped.zip(english).filter { it.first == null }.map { it.second }}",
            mapped.all { it != null },
        )
        val resolved = mapped.map { carrier ->
            if (carrier == null) {
                null
            } else {
                val template = bodies[carrier.key] ?: error("missing resource: ${carrier.key}")
                ExplanationFormat.format(template, carrier.args)
            }
        }
        // Per-item fallback, in order: an unmapped English step survives unchanged.
        assertEquals("steps must stay byte-identical and ordered: $input", english, ExplanationFallback.mergeResolved(english, resolved))
    }

    @Test
    fun argumentsAreExtractedAsNotation() {
        assertEquals(
            listOf<Any>("(−∞, −2] ∪ [2, ∞)"),
            InequalityExplanationL10n.text("The solution set is (−∞, −2] ∪ [2, ∞).")!!.args,
        )
        assertTrue(InequalityExplanationL10n.text("Single")!!.args.isEmpty())
        assertEquals(
            listOf<Any>(5, "x"),
            InequalityExplanationL10n.text("This is a polynomial inequality of degree 5 in x.")!!.args,
        )
        assertEquals(
            listOf<Any>("x", "0.5"),
            InequalityExplanationL10n.text("Testing x = 0 gives f = 0.5, which satisfies the inequality.")!!.args,
        )
    }

    @Test
    fun unmappedValuesFallBackToEnglish() {
        assertNull(InequalityExplanationL10n.text("A brand new explanation step"))
        assertEquals(
            listOf("a", "b"),
            ExplanationFallback.mergeResolved(listOf("a", "b"), listOf(null, null)),
        )
        assertNull(InequalityExplanationRes.idFor("explain_inequality_does_not_exist"))
    }
}
