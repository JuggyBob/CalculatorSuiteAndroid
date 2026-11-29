package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.calculus.CalculusEngine
import com.calcsuite.engine.calculus.EquationEngine
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.ui.tools.calculus.CalculusStepL10n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Locks the eight raw `StepsCard(steps = …)` seams of [CalculusToolScreen] to
 * the localized helper and checks that the seam's per-item fallback preserves
 * real engine working byte for byte, including no-result / singularity prose.
 * The pure equivalent of the `@Composable localizedCalculusNotes` merge is
 * used because unit tests have no Android runtime.
 */
class CalculusStepSeamTest {

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private val bodies: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        val file = File(resRoot(), "values/strings_explain_calculus_engine.xml")
        assertTrue("missing calculus engine resource", file.isFile)
        val re = Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        for (match in re.findAll(file.readText())) {
            map[match.groupValues[1]] = match.groupValues[2]
                .replace("\\'", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
        }
        map
    }

    private fun carrier(english: String): LocalizedText {
        val text = CalculusStepL10n.step(english)
        assertNotNull("unmapped calculus step: $english", text)
        val key = text!!.key
        assertNotNull("unregistered calculus key $key", CalculusExplanationRes.idFor(key))
        val template = bodies[key] ?: error("missing English resource for $key")
        assertEquals("$key argument count", text.args.size, ExplanationFormat.indices(template).size)
        assertEquals("$key round trip", english, ExplanationFormat.format(template, text.args))
        return text
    }

    /** The pure part of `localizedCalculusNotes`: per-item English fallback. */
    private fun seam(steps: List<String>): List<String> {
        val resolved = steps.map { english ->
            val text = CalculusStepL10n.step(english) ?: return@map null
            val template = bodies[text.key] ?: error("missing English resource for ${text.key}")
            ExplanationFormat.format(template, text.args)
        }
        return ExplanationFallback.mergeResolved(steps, resolved)
    }

    private fun assertSeam(steps: List<String>) {
        assertTrue("no working steps produced", steps.isNotEmpty())
        steps.forEach(::carrier)
        assertEquals("the seam must keep English byte-identical and ordered", steps, seam(steps))
    }

    @Test
    fun allEightCalculusWorkingSeamsUseTheLocalizedHelper() {
        val source = File(sourceRoot(), "ui/tools/calculus/CalculusToolScreen.kt").readText()
        assertTrue("localizedCalculusNotes is not imported", source.contains("import com.calcsuite.ui.i18n.localizedCalculusNotes"))
        assertFalse("raw engine steps reached a StepsCard", source.contains("steps = it.steps"))
        val starts = Regex("StepsCard\\(").findAll(source).map { it.range.first }.toList()
        assertEquals("expected the eight integral/limit/series/Taylor/Σ/Π/roots/extrema seams", 8, starts.size)
        for (i in starts.indices) {
            val end = if (i + 1 < starts.size) starts[i + 1] else source.length
            val chunk = source.substring(starts[i], minOf(end, starts[i] + 320))
            assertTrue(
                "StepsCard #${i + 1} bypasses localizedCalculusNotes:\n$chunk",
                chunk.contains("steps = localizedCalculusNotes("),
            )
        }
    }

    @Test
    fun realEngineWorkingFromEveryPanelSurvivesTheSeam() {
        fun <T> ok(result: com.calcsuite.core.CalcResult<T>): T {
            assertTrue("engine should succeed but returned $result", result is com.calcsuite.core.CalcResult.Ok)
            return (result as com.calcsuite.core.CalcResult.Ok<T>).value
        }

        val outputs = listOf(
            ok(IntegrationEngine.definite("x^2", "x", "0", "1")).steps,
            ok(IntegrationEngine.definite("x^2", "x", "1", "1")).steps,
            ok(IntegrationEngine.definite("x^2", "x", "0", "1", 0)).steps,
            ok(IntegrationEngine.indefinite("sin(x)", "x")).steps,
            ok(CalculusEngine.limit("x^2", "x", "1", true, true)).steps,
            ok(CalculusEngine.limit("sin(x)/x", "x", "0", true, true)).steps,
            ok(CalculusEngine.limit("1/x", "x", "Infinity", true, true)).steps,
            ok(CalculusEngine.series("0.5^k", "k", 0L, 10L)).steps,
            ok(CalculusEngine.series("2^k", "k", 0L, 10L)).steps,
            ok(CalculusEngine.series("k^-2", "k", 1L, 10L)).steps,
            ok(CalculusEngine.series("k", "k", 1L, 10L)).steps,
            ok(CalculusEngine.series("1/(k-1)", "k", 1L, 3L)).steps,
            ok(CalculusEngine.taylor("e^x", "x", "0", "4")).steps,
            ok(CalculusEngine.summation("k", "k", "1", "4")).steps,
            ok(CalculusEngine.summation("2", "k", "1", "4")).steps,
            ok(CalculusEngine.product("k", "k", "1", "4")).steps,
            ok(EquationEngine.solveRoots("x^2 - 4", "-5", "5")).steps,
            ok(EquationEngine.solveRoots("x^2 + 1", "-5", "5")).steps,
            ok(EquationEngine.extrema("x^2 - 4x", "-5", "5")).steps,
            ok(EquationEngine.extrema("e^x", "-5", "5")).steps,
        )
        outputs.forEach(::assertSeam)
    }

    @Test
    fun noResultAndSingularityProseRoundTripsThroughTheSeam() {
        // Canonical engine sentences for the empty/degenerate branches of the
        // eight panels, copied from the engine producers and recognised by
        // CalculusStepL10n. These are the cases where per-item fallback is
        // easiest to hide an untranslated step.
        assertSeam(
            listOf(
                "The terms could not be evaluated",
                "No root was found in this interval — try a wider range.",
                "No stationary point was found in this interval.",
                "The limits are equal, so the area under the curve is zero.",
                "The interval is integrated numerically with adaptive Simpson refinement.",
                "The refinement depth limit was reached before the error target was met; " +
                    "this value is an estimate only.",
                "The refinement met the error target.",
                "Differentiate the result to check it.",
                "Use Definite integral for a numerical value over an interval.",
                "The result is exact (constant term).",
                "The result is a numerical accumulation.",
                "A p-series converges exactly when its exponent is less than −1.",
                "A necessary condition for convergence is that the terms approach 0.",
                "The ratio test shows the terms do not shrink, so the sum has no finite value.",
                "The 1-th derivative is undefined at the centre.",
            ),
        )
    }

    @Test
    fun notationBearingStepShapesRoundTrip() {
        assertSeam(
            listOf(
                "∫ from 0 to 1 of x^2 dx",
                "An antiderivative F satisfies F'(x) = x^2.",
                "∫ x^2 dx = x^3/3 + C",
                "sin(x) has no elementary antiderivative.",
                "Result ≈ 0.333333",
                "lim(x → 1) = 1",
                "lim(x → 1) = does not exist",
                "∑ from 0 to 9 of 0.5^k",
                "∑ from 0 to 9 of r^k with r = 0.5",
                "Geometric series converges when |r| < 1; here |r| = 0.5.",
                "Terms: 1, 0.5, … , 0.25",
                "Partial sum = 1.75",
                "Exact sum = (r^10 − r^0) ÷ (1 − r) = 1.999",
                "Maclaurin/Taylor expansion of e^x about 0 = 4",
                "f(a) = 1",
                "(f^1 / 1!) = 1  →  1",
                "Evaluated 4 terms → 10",
                "∏ from 1 to 4 of k",
                "Evaluated 4 factors → 24",
                "Scanned [-5, 5] for sign changes of x^2 - 4 = 0.",
                "Found 2 root(s).",
                "Differentiate: f'(x) = 2*x - 4.",
                "Stationary points satisfy f'(x) = 0 inside [-5, 5].",
                "Found 1 stationary point(s).",
            ),
        )
    }
}
