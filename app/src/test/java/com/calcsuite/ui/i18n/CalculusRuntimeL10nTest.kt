package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.ComplexAnalysis
import com.calcsuite.engine.advanced.PdeClassification
import com.calcsuite.engine.advanced.PdeEngine
import com.calcsuite.engine.advanced.PdeKind
import com.calcsuite.engine.calculus.CalculusEngine
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.EquationEngine
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.ui.tools.calculus.CalculusMethodL10n
import com.calcsuite.ui.tools.calculus.CalculusStepL10n
import com.calcsuite.ui.tools.calculus.ComplexSingularityL10n
import com.calcsuite.ui.tools.calculus.PdeL10n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pure JVM checks for the category-local Calculus runtime carriers. */
class CalculusRuntimeL10nTest {
    private fun resourceFile(name: String): File {
        val local = File("src/main/res/values/$name")
        return if (local.exists()) local else File("../app/src/main/res/values/$name")
    }

    private val bodies: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        val text = resourceFile("strings_explain_calculus_engine.xml").readText()
        for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)) {
            map[match.groupValues[1]] = match.groupValues[2]
                .replace("\\'", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
        }
        map
    }

    private fun assertCarrier(text: LocalizedText?, english: String) {
        assertNotNull("unmapped: $english", text)
        val key = text!!.key
        assertNotNull("unregistered: $key", CalculusExplanationRes.idFor(key))
        val template = bodies[key] ?: error("missing English resource: $key")
        assertEquals("$key argument count", text.args.size, ExplanationFormat.indices(template).size)
        assertEquals("$key round trip", english, ExplanationFormat.format(template, text.args))
    }

    private fun assertSteps(english: List<String>, resolve: (String) -> LocalizedText?) {
        val carriers = english.map(resolve)
        assertTrue(
            "unmapped steps: ${english.zip(carriers).filter { it.second == null }.map { it.first }}",
            carriers.all { it != null },
        )
        english.zip(carriers).forEach { (step, carrier) -> assertCarrier(carrier, step) }
    }

    private fun <T> successful(result: CalcResult<T>): T {
        assertTrue("calculation should succeed", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun parsed(input: String) = successful(CalculusParser.parse(input))

    @Test
    fun registryMatchesTheEnglishResourceAndPlaceholdersAreContiguous() {
        assertEquals(bodies.keys, CalculusExplanationRes.keys)
        for ((key, body) in bodies) {
            val indexes = ExplanationFormat.indices(body)
            if (indexes.isNotEmpty()) {
                assertEquals("bad placeholders in $key", (1..indexes.size).toSet(), indexes)
            }
        }
        assertNull(CalculusExplanationRes.idFor("explain_calculus_does_not_exist"))
    }

    @Test
    fun methodCaptionsAndLimitVerdictRoundTrip() {
        for (method in listOf(
            "Definite",
            "Definite (adaptive Simpson)",
            "Definite (adaptive Simpson — not fully converged)",
            "Indefinite (not elementary)",
            "Direct substitution",
            "Numerical (both sides)",
            "Numerical (from the right)",
            "Numerical (from the left)",
            "Numerical (large x)",
        )) assertCarrier(CalculusMethodL10n.method(method), method)
        assertCarrier(CalculusMethodL10n.limitValue("does not exist"), "does not exist")
        assertNull(CalculusMethodL10n.method("A new method"))
        assertNull(CalculusMethodL10n.limitValue("3"))
    }

    @Test
    fun realCalculusWorkingRoundTrips() {
        val definite = successful(IntegrationEngine.definite("x^2", "x", "0", "1"))
        val equal = successful(IntegrationEngine.definite("x^2", "x", "1", "1"))
        val unconverged = successful(IntegrationEngine.definite("x^2", "x", "0", "1", 0))
        val indefinite = successful(IntegrationEngine.indefinite("sin(x)", "x"))
        assertSteps(definite.steps, CalculusStepL10n::step)
        assertSteps(equal.steps, CalculusStepL10n::step)
        assertSteps(unconverged.steps, CalculusStepL10n::step)
        assertSteps(indefinite.steps, CalculusStepL10n::step)

        val limits = listOf(
            successful(CalculusEngine.limit("x^2", "x", "1", true, true)),
            successful(CalculusEngine.limit("sin(x)/x", "x", "0", true, true)),
            successful(CalculusEngine.limit("1/x", "x", "Infinity", true, true)),
        )
        limits.forEach { assertSteps(it.steps, CalculusStepL10n::step) }

        val series = listOf(
            successful(CalculusEngine.series("0.5^k", "k", 0L, 10L)),
            successful(CalculusEngine.series("2^k", "k", 0L, 10L)),
            successful(CalculusEngine.series("k^-2", "k", 1L, 10L)),
            successful(CalculusEngine.series("k", "k", 1L, 10L)),
            successful(CalculusEngine.series("1/(k-1)", "k", 1L, 3L)),
        )
        series.forEach { assertSteps(it.steps, CalculusStepL10n::step) }

        val taylor = successful(CalculusEngine.taylor("e^x", "x", "0", "4"))
        val sum = successful(CalculusEngine.summation("k", "k", "1", "4"))
        val exactSum = successful(CalculusEngine.summation("2", "k", "1", "4"))
        val product = successful(CalculusEngine.product("k", "k", "1", "4"))
        val roots = successful(EquationEngine.solveRoots("x^2 - 4", "-5", "5"))
        val noRoots = successful(EquationEngine.solveRoots("x^2 + 1", "-5", "5"))
        val extrema = successful(EquationEngine.extrema("x^2 - 4x", "-5", "5"))
        val noExtrema = successful(EquationEngine.extrema("e^x", "-5", "5"))
        listOf(taylor, sum, exactSum, product).forEach { assertSteps(it.steps, CalculusStepL10n::step) }
        listOf(roots, noRoots).forEach { assertSteps(it.steps, CalculusStepL10n::step) }
        listOf(extrema, noExtrema).forEach { assertSteps(it.steps, CalculusStepL10n::step) }
    }

    @Test
    fun singularityLabelsRoundTrip() {
        for (singularity in ComplexAnalysis.Singularity.entries) {
            assertCarrier(ComplexSingularityL10n.label(singularity), singularity.label)
        }
    }

    @Test
    fun pdeLabelsMethodsAndRealWorkingRoundTrip() {
        for (kind in PdeKind.entries) {
            assertCarrier(PdeL10n.shortLabel(kind), kind.shortLabel)
            assertCarrier(PdeL10n.description(kind), kind.description)
        }
        for (kind in PdeClassification.Kind.entries) {
            assertCarrier(PdeL10n.classificationLabel(kind), kind.label)
            assertCarrier(PdeL10n.classificationMeaning(kind), kind.meaning)
        }

        val initial = parsed("sin(pi*x)")
        val zero = parsed("0")
        val heat = PdeEngine.solve1D(
            PdeKind.HEAT, initial, "x", 1.0, 4, 2, 0.01, 0.0, 0.0, 0.1, 1.0,
        )!!
        val unstable = PdeEngine.solve1D(
            PdeKind.HEAT, initial, "x", 1.0, 4, 2, 0.01, 0.0, 0.0, 10.0, 1.0,
        )!!
        val waveAtRest = PdeEngine.solve1D(
            PdeKind.WAVE, initial, "x", 1.0, 4, 2, 0.01, 0.0, 0.0, 0.0, 0.1,
        )!!
        val waveMoving = PdeEngine.solve1D(
            PdeKind.WAVE, initial, "x", 1.0, 4, 2, 0.01, 0.0, 0.0, 0.0, 0.1, zero,
        )!!
        for (solution in listOf(heat, unstable, waveAtRest, waveMoving)) {
            assertCarrier(PdeL10n.method(solution.method), solution.method)
            assertSteps(solution.steps, PdeL10n::step)
        }

        val boundary = parsed("sin(pi*x)")
        val source = parsed("1")
        // Use enough sweeps to reach the localized convergence path. The
        // iteration-limit wording is covered separately and intentionally
        // falls back to English because no new locale resource is added.
        val laplace = PdeEngine.solve2D(
            PdeKind.LAPLACE, boundary, null, "x", "y", 1.0, 4, 500,
        )!!
        assertTrue("the localization fixture must reach convergence", laplace.converged)
        val poisson = PdeEngine.solve2D(
            PdeKind.POISSON, boundary, source, "x", "y", 1.0, 4, 500,
        )!!
        assertTrue("the localization fixture must reach convergence", poisson.converged)
        for (solution in listOf(laplace, poisson)) {
            assertCarrier(PdeL10n.method(solution.method), solution.method)
            assertSteps(solution.steps, PdeL10n::step)
        }
    }

    @Test
    fun unknownRuntimeProseFallsBack() {
        assertNull(CalculusStepL10n.step("A brand new calculus step"))
        assertNull(PdeL10n.step("A brand new PDE step"))
        assertNull(PdeL10n.method("A brand new PDE method"))
    }
}
