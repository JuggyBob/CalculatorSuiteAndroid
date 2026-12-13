package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.FourierOperations
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.calculus.Node
import com.calcsuite.engine.calculus.multivariable.MultiExtras
import com.calcsuite.engine.calculus.multivariable.MultiOperation
import com.calcsuite.engine.calculus.multivariable.MultivariableEngine
import com.calcsuite.engine.calculus.multivariable.MultivariableOperations
import com.calcsuite.engine.calculus.multivariable.PointClass
import com.calcsuite.ui.tools.calculus.CalculusExplanationL10n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Batch I (translations) regressions for the specced 08-2 mixed-partial
 * localisation, the critical-point label carriers, the 09-13 DFT amplitude
 * wording and the 29-3 surface z-range label.
 */
class BatchIMixedL10nTest {

    private fun resFile(localeDir: String, name: String): File {
        val inModule = File("src/main/res/$localeDir/$name")
        return if (inModule.exists()) inModule else File("../app/src/main/res/$localeDir/$name")
    }

    private val explainBodies: Map<String, String> by lazy {
        parseStrings(resFile("values", "strings_explain_calculus.xml"))
    }

    private fun parseStrings(file: File): Map<String, String> {
        assertTrue("missing resource ${file.path}", file.isFile)
        val map = mutableMapOf<String, String>()
        val re = Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        for (match in re.findAll(file.readText())) {
            map[match.groupValues[1]] = match.groupValues[2]
                .replace("\\'", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
        }
        return map
    }

    /** Formats [text] against the English template and compares with [english]. */
    private fun assertCarrier(text: LocalizedText?, english: String) {
        assertNotNull("unmapped carrier for: $english", text)
        val key = text!!.key
        assertNotNull("unregistered key $key", ExplanationRes.idFor(key))
        val template = explainBodies[key] ?: error("missing English resource: $key")
        assertEquals("$key argument count", text.args.size, ExplanationFormat.indices(template).size)
        assertEquals("$key round trip", english, ExplanationFormat.format(template, text.args))
    }

    private fun <T> ok(result: CalcResult<T>): T {
        assertTrue("expected Ok but got $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun parse(text: String): Node =
        ok(MultivariableEngine.parse(text, listOf("x", "y")))

    @Test
    fun mixedPartialExplanationRoundTripsInEnglish() {
        // 08-2 specced variant: the mixed branch used to carry l10n = null.
        val result = ok(
            MultivariableOperations.run(
                MultiOperation.PARTIAL, parse("x^2*y"), listOf("x", "y"),
                doubleArrayOf(2.0, 3.0), MultiExtras(order = 1, secondVariable = "y"),
            ),
        )
        val l10n = result.explanation.l10n
        assertNotNull("mixed partial must carry an l10n variant", l10n)
        assertEquals("calc.multi.partial_mixed", l10n!!.key)
        assertCarrier(l10n.definition, result.explanation.definition!!)
        assertCarrier(l10n.method, result.explanation.method!!)
        assertCarrier(l10n.interpretation, result.explanation.interpretation!!)
        assertCarrier(l10n.verification, result.explanation.verification!!)
        assertCarrier(l10n.limitations, result.explanation.limitations!!)
        assertEquals(4, result.explanation.symbols.size)
        assertEquals(result.explanation.symbols.size, l10n.symbols.size)
        result.explanation.symbols.forEachIndexed { i, (_, meaning) ->
            assertCarrier(l10n.symbols[i], meaning)
        }
        assertEquals(result.explanation.conditions.size, l10n.conditions.size)
        result.explanation.conditions.forEachIndexed { i, condition ->
            assertCarrier(l10n.conditions[i], condition)
        }
        // Steps stay positional: prose, notation line (null), value line.
        assertEquals(result.explanation.steps.size, l10n.steps.size)
        assertCarrier(l10n.steps[0], result.explanation.steps[0])
        assertEquals(
            "explain_calculus_multi_partial_mixed_step_mixed_hold", l10n.steps[0]!!.key,
        )
        assertEquals(listOf("x", "y"), l10n.steps[0]!!.args)
        assertNull("the derivative line is notation and stays English", l10n.steps[1])
        assertCarrier(l10n.steps[2], result.explanation.steps[2])
    }

    @Test
    fun mixedPartialWithOrderUsesTheRepeatedStepTemplate() {
        val result = ok(
            MultivariableOperations.run(
                MultiOperation.PARTIAL, parse("x^3*y"), listOf("x", "y"),
                doubleArrayOf(2.0, 3.0), MultiExtras(order = 2, secondVariable = "y"),
            ),
        )
        val step = result.explanation.l10n!!.steps[0]
        assertEquals(
            "explain_calculus_multi_partial_mixed_step_mixed_hold_repeated", step!!.key,
        )
        assertEquals(listOf<Any>("x", 2, "y"), step.args)
        assertCarrier(step, result.explanation.steps[0])
    }

    @Test
    fun unknownSecondVariableErrorCarriesItsLocalizedKey() {
        // 08-2 error spec: MULTI_SECOND_VARIABLE_UNKNOWN with (name, variables).
        val result = MultivariableOperations.run(
            MultiOperation.PARTIAL, parse("x^2*y"), listOf("x", "y"),
            doubleArrayOf(2.0, 3.0), MultiExtras(order = 1, secondVariable = "z"),
        )
        assertTrue("expected Err but got $result", result is CalcResult.Err)
        val error = (result as CalcResult.Err).error
        assertEquals(
            "The second variable \"z\" is not one of the variables (x, y).", error.message,
        )
        assertEquals(
            EngineErrorKeysCalculus.MULTI_SECOND_VARIABLE_UNKNOWN, error.l10n?.key,
        )
        assertEquals(listOf("z", "x, y"), error.l10n!!.args)
    }

    @Test
    fun criticalPointStepsCarryLocalizedPointAndReason() {
        val box = listOf(doubleArrayOf(-1.0, 1.0), doubleArrayOf(-1.0, 1.0))
        val result = ok(
            MultivariableOperations.run(
                MultiOperation.CRITICAL, parse("x^2 + y^2"), listOf("x", "y"),
                doubleArrayOf(0.0, 0.0), MultiExtras(box = box),
            ),
        )
        assertEquals(1, result.classifications.size)
        assertEquals(PointClass.MINIMUM, result.classifications.single().classification)
        val l10n = result.explanation.l10n!!
        assertEquals("calc.multi.critical", l10n.key)
        // intro, region, point line, reason line.
        assertEquals(4, result.explanation.steps.size)
        assertEquals(result.explanation.steps.size, l10n.steps.size)
        assertCarrier(l10n.steps[0], result.explanation.steps[0])
        assertCarrier(l10n.steps[1], result.explanation.steps[1])
        assertCarrier(l10n.steps[2], result.explanation.steps[2])
        assertEquals(
            "explain_calculus_multi_critical_step_point_minimum", l10n.steps[2]!!.key,
        )
        assertCarrier(l10n.steps[3], result.explanation.steps[3])
        assertEquals(
            "explain_calculus_multi_critical_step_reason_minimum", l10n.steps[3]!!.key,
        )
        // The result-row carrier reproduces the engine's values row exactly.
        val row = CalculusExplanationL10n.criticalPointRow("0, 0", "0", PointClass.MINIMUM)
        assertEquals("explain_calculus_multi_critical_row_minimum", row.key)
        assertCarrier(row, result.values.single())
        assertEquals("(0, 0), f = 0 — Local minimum", result.values.single())
    }

    @Test
    fun criticalPointEmptyResultRowCarrier() {
        val box = listOf(doubleArrayOf(-1.0, 1.0), doubleArrayOf(-1.0, 1.0))
        val result = ok(
            MultivariableOperations.run(
                MultiOperation.CRITICAL, parse("x"), listOf("x", "y"),
                doubleArrayOf(0.0, 0.0), MultiExtras(box = box),
            ),
        )
        assertTrue(result.classifications.isEmpty())
        assertEquals(listOf("No critical point found"), result.values)
        val row = CalculusExplanationL10n.multiCriticalEmptyRow()
        assertEquals("explain_calculus_multi_critical_row_empty", row.key)
        assertCarrier(row, result.values.single())
        val step = result.explanation.l10n!!.steps[2]
        assertEquals("explain_calculus_multi_critical_step_empty", step!!.key)
        assertCarrier(step, result.explanation.steps[2])
    }

    @Test
    fun fourierTransformProseSaysAmplitudeNotMagnitude() {
        // 09-13: the value is the single-sided amplitude, so the localized
        // prose (and its English template) must not call it a magnitude.
        val largest = explainBodies.getValue("explain_calculus_fourier_transform_step_largest")
        assertTrue(largest.contains("amplitude"))
        assertTrue(!largest.contains("magnitude"))
        val formula = explainBodies.getValue("explain_calculus_fourier_transform_step_formula")
        assertTrue(formula.contains("single-sided"))
        assertTrue(formula.contains("|X_k|/n at DC and at Nyquist"))
        assertTrue(formula.contains("2|X_k|/n elsewhere"))

        val result = FourierOperations.transformOrNull(doubleArrayOf(0.0, 1.0, 0.0, -1.0))!!
        assertTrue(result.explanation.steps[1].contains("single-sided"))
        val l10n = result.explanation.l10n!!
        // samples, formula, largest, spacing.
        assertEquals(4, l10n.steps.size)
        l10n.steps.forEachIndexed { i, carrier ->
            assertCarrier(carrier, result.explanation.steps[i])
        }
    }

    @Test
    fun surfaceZLabelExistsInEveryLocale() {
        // 29-3 / Batch I: the canvas label is a string resource in all locales.
        val key = "tools_calculus_surface_z_label"
        for (dir in listOf("values", "values-de", "values-it", "values-fr", "values-zh", "values-ja", "values-ru")) {
            val bodies = parseStrings(resFile(dir, "strings_tools_calculus.xml"))
            val template = bodies[key] ?: error("$dir is missing $key")
            assertEquals("$dir placeholders", setOf(1, 2), ExplanationFormat.indices(template))
        }
        assertEquals(
            "z: %1\$s .. %2\$s (height auto-scaled)",
            parseStrings(resFile("values", "strings_tools_calculus.xml")).getValue(key),
        )
    }
}