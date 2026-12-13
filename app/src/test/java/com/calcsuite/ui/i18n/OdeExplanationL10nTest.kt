package com.calcsuite.ui.i18n

import com.calcsuite.engine.calculus.ode.NumericalMethod
import com.calcsuite.engine.calculus.ode.NumericalSettings
import com.calcsuite.engine.calculus.ode.OdeCondition
import com.calcsuite.engine.calculus.ode.OdeMethod
import com.calcsuite.engine.calculus.ode.OdeRequest
import com.calcsuite.engine.calculus.ode.OdeResult
import com.calcsuite.engine.calculus.ode.OdeSolution
import com.calcsuite.engine.calculus.ode.OdeSolver
import com.calcsuite.engine.calculus.ode.SolveMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Feeds real ODE solver output through the ~85-pattern [DeviceExplanationProse.ode]
 * carrier, rather than the five hand-written samples of
 * [DeviceExplanationProseTest]. Every canonical English field must resolve to
 * a registered key whose English template reproduces it byte for byte; the
 * `%%`-free notation arguments stay opaque.
 */
class OdeExplanationL10nTest {

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private val stringElement = Regex(
        "<string\\b([^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL,
    )
    private val nameAttribute = Regex("\\bname=\"([^\"]+)\"")

    private fun bodies(dir: File): Map<String, String> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }.orEmpty()
        assertTrue("no resources in ${dir.path}", files.isNotEmpty())
        val map = mutableMapOf<String, String>()
        for (file in files) {
            for (match in stringElement.findAll(file.readText())) {
                val key = nameAttribute.find(match.groupValues[1])?.groupValues?.get(1)
                    ?: error("string without name in ${file.name}")
                // aapt2 strips wrapping double quotes (used to preserve
                // leading/trailing spaces); mirror that here.
                var body = match.groupValues[2]
                if (body.length >= 2 && body.startsWith("\"") && body.endsWith("\"")) {
                    body = body.substring(1, body.length - 1)
                }
                map[key] = body
                    .replace("\\'", "'")
                    .replace("\\\"", "\"")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&amp;", "&")
            }
        }
        return map
    }

    private val englishBodies by lazy { bodies(File(resRoot(), "values")) }

    private fun assertCarrier(english: String) {
        val text = DeviceExplanationProse.ode(english)
        assertNotNull("unmapped ODE prose: $english", text)
        val key = text!!.key
        assertNotNull("unregistered ODE key $key", ExplanationRes.idFor(key))
        val template = englishBodies[key] ?: error("missing English resource for $key")
        assertEquals(
            "$key argument count for $english",
            text.args.size,
            ExplanationFormat.indices(template).size,
        )
        assertEquals("English drift for $key", english, ExplanationFormat.format(template, text.args))
    }

    /** Every engine-produced field of a solved equation, in screen order. */
    private fun allProse(solution: OdeSolution): List<String> = buildList {
        addAll(solution.steps)
        addAll(solution.assumptions)
        add(solution.interpretation)
        solution.limitation?.let { add(it) }
        solution.verification?.let { verification ->
            add(verification.what)
            verification.detail?.let { add(it) }
        }
        solution.numerical?.let { numerical ->
            addAll(numerical.steps)
            numerical.errorIndicator?.let { add(it) }
            // The comparison is only present when a known solution was supplied.
            numerical.comparison?.let { add(it) }
            numerical.failure?.let { add(it) }
        }
    }

    private fun condition(order: Int, at: Double, value: Double) =
        OdeCondition(order, at, value, "y($at) = $value")

    private fun solve(request: OdeRequest, expected: OdeMethod): OdeSolution {
        val result = OdeSolver.solve(request)
        assertTrue("expected a solution for ${request.equation} but got $result", result is OdeResult.Solved)
        val solution = (result as OdeResult.Solved).solution
        assertEquals("${request.equation} chose the wrong method", expected, solution.method)
        val prose = allProse(solution)
        assertTrue("${request.equation} produced no prose", prose.isNotEmpty())
        prose.forEach(::assertCarrier)
        return solution
    }

    @Test
    fun separableBranchesRoundTrip() {
        val general = solve(OdeRequest("y' = 2y"), OdeMethod.SEPARABLE)
        assertTrue(general.interpretation.contains("y"))
        solve(
            OdeRequest(
                "y' = 2y",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 3.0)),
            ),
            OdeMethod.SEPARABLE,
        )
        val withConstantSolutions = solve(OdeRequest("y' = y*(1 - y)"), OdeMethod.SEPARABLE)
        assertTrue(
            "the constant-solution note should be present",
            withConstantSolutions.steps.any { it.startsWith("Dividing by") },
        )
    }

    @Test
    fun linearAndConstantCoefficientBranchesRoundTrip() {
        solve(OdeRequest("y' + y = x"), OdeMethod.FIRST_ORDER_LINEAR)
        solve(
            OdeRequest(
                "y' + y = x",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 3.0)),
            ),
            OdeMethod.FIRST_ORDER_LINEAR,
        )
        solve(OdeRequest("y'' - 3y' + 2y = 0"), OdeMethod.CONSTANT_COEFFICIENT)
        solve(
            OdeRequest(
                "y'' - 3y' + 2y = 1",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 1.0), condition(1, 0.0, 0.0)),
            ),
            OdeMethod.CONSTANT_COEFFICIENT,
        )
    }

    @Test
    fun exactAndHomogeneousBranchesRoundTrip() {
        // x·y′ + 2y = y + x gives M = a0·y − F = 2y − (y + x) = y − x and
        // N = x, so ∂M/∂y = ∂N/∂x = 1. The y on the right keeps this off the
        // first-order-linear path so the EXACT branch is really exercised.
        val exact = solve(OdeRequest("x*y' + 2y = y + x"), OdeMethod.EXACT)
        assertTrue(exact.steps.any { it.startsWith("The standard form is") })
        assertTrue(exact.limitation != null)

        // y′ = 2(y/x) + 3: homogeneous, but the additive constant keeps it out
        // of the separable branch, and a ≠ 1 keeps the y = v·x substitution.
        val homogeneous = solve(OdeRequest("y' + 0*y = 2*(y/x) + 3"), OdeMethod.HOMOGENEOUS)
        assertTrue(homogeneous.steps.any { it.startsWith("Substitute y = v·x") })
    }

    @Test
    fun numericalBranchesRoundTripForEveryMethod() {
        for (method in NumericalMethod.entries) {
            val solution = solve(
                OdeRequest(
                    "y' = 2y",
                    mode = SolveMode.NUMERICAL,
                    conditions = listOf(condition(0, 0.0, 1.0)),
                    numerical = NumericalSettings(
                        from = 0.0, to = 1.0, step = 0.25, method = method,
                        knownSolution = "e^(2*x)",
                    ),
                ),
                OdeMethod.NUMERICAL,
            )
            assertEquals(method, solution.numerical!!.method)
        }
    }

    @Test
    fun unsupportedEquationFailureAndSuggestionRoundTrip() {
        val result = OdeSolver.solve(OdeRequest("y' = x + y^2"))
        assertTrue("expected an unsupported equation but got $result", result is OdeResult.Unsupported)
        val failure = (result as OdeResult.Unsupported).failure
        assertCarrier(failure.message)
        assertNotNull(failure.suggestion)
        assertCarrier(failure.suggestion!!)
        failure.suggestedMethod?.let { assertCarrier(it.assumption) }
    }

    @Test
    fun everyMethodAssumptionIsMappedEvenWhenTheSolverDoesNotReachIt() {
        for (method in OdeMethod.entries) assertCarrier(method.assumption)
        for (method in NumericalMethod.entries) assertCarrier(method.description)
    }

    @Test
    fun methodCaptionResolversMapEveryEnumValueToAResourceInEveryLocale() {
        val source = File(sourceRoot(), "ui/i18n/OdeLabelText.kt").readText()
        val methodBody = functionBody(source, "fun odeMethodLabel(")
        val numericalBody = functionBody(source, "fun odeNumericalMethodLabel(")
        val branch = Regex("(\\w+)\\.(\\w+)\\s*->\\s*stringResource\\(R\\.string\\.(\\w+)\\)")

        val expected = mapOf(
            "SEPARABLE" to "tools_calculus_ode_method_separable",
            "FIRST_ORDER_LINEAR" to "tools_calculus_ode_method_first_order_linear",
            "CONSTANT_COEFFICIENT" to "tools_calculus_ode_method_constant_coefficient",
            "EXACT" to "tools_calculus_ode_method_exact",
            "HOMOGENEOUS" to "tools_calculus_ode_method_homogeneous",
            "NUMERICAL" to "tools_calculus_ode_method_numerical",
        )
        val captions = branch.findAll(methodBody).associate { match ->
            assertEquals("unexpected receiver in odeMethodLabel", "OdeMethod", match.groupValues[1])
            match.groupValues[2] to match.groupValues[3]
        }
        assertEquals("odeMethodLabel must cover every OdeMethod", expected, captions)

        val expectedNumerical = mapOf(
            "EULER" to "tools_calculus_ode_numerical_method_euler",
            "HEUN" to "tools_calculus_ode_numerical_method_heun",
            "RK4" to "tools_calculus_ode_numerical_method_rk4",
        )
        val numericalCaptions = branch.findAll(numericalBody).associate { match ->
            assertEquals("unexpected receiver in odeNumericalMethodLabel", "NumericalMethod", match.groupValues[1])
            match.groupValues[2] to match.groupValues[3]
        }
        assertEquals(
            "odeNumericalMethodLabel must cover every NumericalMethod",
            expectedNumerical,
            numericalCaptions,
        )

        val localeDirs = listOf("values", "values-de", "values-fr", "values-it", "values-ja", "values-ru", "values-zh")
        for (locale in localeDirs) {
            val keys = bodies(File(resRoot(), locale)).keys
            for (key in expected.values + expectedNumerical.values) {
                assertTrue("values/$locale missing method caption $key", key in keys)
            }
        }
    }

    private fun functionBody(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue("function not found: $signature", start >= 0)
        val end = source.indexOf("\n}", start)
        assertTrue("function end not found: $signature", end > start)
        return source.substring(start, end)
    }
}
