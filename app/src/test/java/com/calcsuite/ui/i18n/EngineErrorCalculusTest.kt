package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.advanced.PdeEngine
import com.calcsuite.engine.advanced.PdeKind
import com.calcsuite.engine.calculus.CalculusEngine
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.DifferentiationEngine
import com.calcsuite.engine.calculus.EquationEngine
import com.calcsuite.engine.calculus.IntegrationEngine
import com.calcsuite.engine.calculus.multivariable.MultivariableEngine
import com.calcsuite.engine.calculus.ode.NumericalSettings
import com.calcsuite.engine.calculus.ode.OdeParser
import com.calcsuite.engine.calculus.ode.OdeRequest
import com.calcsuite.engine.calculus.ode.OdeResult
import com.calcsuite.engine.calculus.ode.OdeSolver
import com.calcsuite.engine.calculus.ode.SolveMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JVM guards for the calculus engine-error migration. No Android runtime and no
 * Compose: the registry is a plain string map and the fallback rules are pure.
 *
 * Every migrated call site keeps its English message byte-for-byte; the carrier
 * only adds a key and positional arguments. These tests read the same English
 * resource files the app reads, so they fail if a key, a template or an argument
 * count drifts away from the engine call site.
 */
class EngineErrorCalculusTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    /** All English error resources, with aapt escaping resolved for the JVM. */
    private fun bodies(): Map<String, String> {
        val files = (valuesDir().listFiles { file ->
            file.isFile && file.name.startsWith("strings_errors") && file.name.endsWith(".xml")
        } ?: emptyArray()).sortedBy { it.name }
        assertTrue("no strings_errors*.xml files found", files.isNotEmpty())
        val out = mutableMapOf<String, String>()
        for (file in files) {
            for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
                .findAll(file.readText())) {
                val key = match.groupValues[1]
                assertTrue("duplicate resource $key", !out.containsKey(key))
                out[key] = match.groupValues[2]
                    .replace("\\\"", "\"")
                    .replace("\\'", "'")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
            }
        }
        return out
    }

    private fun node(expr: String) = (CalculusParser.parse(expr) as CalcResult.Ok).value

    /** Key resolves, English is exact, and the carrier reproduces that English. */
    private fun assertMigrated(key: String, expected: String, result: CalcResult<*>) {
        val err = result as CalcResult.Err
        assertEquals("English message for $key", expected, err.error.message)
        val carrier = err.error.l10n ?: error("no localization carrier for $key")
        assertEquals("carrier key", key, carrier.key)
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
        val template = bodies()[key] ?: error("no English resource for $key")
        assertEquals(
            "placeholder/argument parity for $key",
            ExplanationFormat.indices(template).size,
            carrier.args.size,
        )
        assertEquals(
            "English fallback for $key",
            expected,
            EngineErrorFallback.resolve(template, carrier.args, expected),
        )
    }

    /** Every calculus key constant resolves through the composite registry. */
    @Test
    fun everyCalculusKeyResolvesAndHasAnEnglishTemplate() {
        val all = EngineErrorKeysCalculus::class.java.declaredFields
            .filter { it.type == String::class.java }
            .map { it.get(EngineErrorKeysCalculus) as String }
        assertTrue("no calculus key constants found", all.isNotEmpty())
        val templates = bodies()
        for (key in all) {
            assertTrue("key is not calculus-owned: $key", key.startsWith("error_calculus_"))
            assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
            val template = templates[key] ?: error("no English resource for $key")
            assertEquals("bad placeholders in $key",
                (1..ExplanationFormat.indices(template).size).toSet(),
                ExplanationFormat.indices(template))
        }
    }

    @Test
    fun limitSeriesAndTaylorErrorsKeepEnglishAndArgs() {
        val k = EngineErrorKeysCalculus
        assertMigrated(k.LIMIT_POINT_NOT_NUMBER, "The limit point must be a number",
            CalculusEngine.limit("x", "x", "oops", false, false))
        assertMigrated(k.LIMIT_UNDETERMINED,
            "The limit could not be determined (discontinuous or undefined near the point)",
            CalculusEngine.limit("ln(x)", "x", "0", true, true))
        assertMigrated(k.SERIES_LAST_INDEX_BELOW_FIRST,
            "The last index must not be below the first index",
            CalculusEngine.series("k", "k", 5, 1))
        assertMigrated(k.TAYLOR_CENTRE_NOT_NUMBER, "The centre must be a number",
            CalculusEngine.taylor("x", "x", "oops", "2"))
        assertMigrated(k.TAYLOR_ORDER_NOT_WHOLE, "The order must be a whole number",
            CalculusEngine.taylor("x", "x", "0", "oops"))
        assertMigrated(k.TAYLOR_ORDER_OUT_OF_RANGE, "Choose an order between 0 and 12",
            CalculusEngine.taylor("x", "x", "0", "13"))
        assertMigrated(k.TAYLOR_NOT_DEFINED_AT, "The function is not defined at x = 0",
            CalculusEngine.taylor("ln(x)", "x", "0", "2"))
    }

    @Test
    fun summationAndProductErrorsKeepEnglishAndArgs() {
        val k = EngineErrorKeysCalculus
        assertMigrated(k.SERIES_LOWER_LIMIT_NOT_WHOLE, "The lower limit must be a whole number",
            CalculusEngine.summation("k", "k", "oops", "3"))
        assertMigrated(k.SERIES_UPPER_LIMIT_NOT_WHOLE, "The upper limit must be a whole number",
            CalculusEngine.summation("k", "k", "0", "oops"))
        assertMigrated(k.SERIES_UPPER_BELOW_LOWER, "The upper limit must not be below the lower limit",
            CalculusEngine.summation("k", "k", "3", "0"))
        assertMigrated(k.SUMMATION_RANGE_TOO_LARGE, "The range is too large (max 100000 terms)",
            CalculusEngine.summation("k", "k", "0", "100001"))
        assertMigrated(k.SUMMATION_LIMITS_TOO_LARGE, "The summation limits are too large",
            CalculusEngine.summation("k", "k", "1000000001", "1000000002"))
        assertMigrated(k.SUMMATION_TERM_UNDEFINED, "The term at k = 1 is undefined",
            CalculusEngine.summation("1/(k-1)", "k", "1", "1"))
    }

    @Test
    fun derivativeAndIntegralErrorsKeepEnglishAndArgs() {
        val k = EngineErrorKeysCalculus
        // Bare "sin" parses to a function node with no argument: the symbolic
        // derivative refuses it, and the pass-through keeps the same carrier.
        assertMigrated(k.DERIVATIVE_NEEDS_ARGUMENT, "sin needs an argument",
            DifferentiationEngine.derivative("sin", "x"))
        assertMigrated(k.DERIVATIVE_NO_SYMBOLIC, "No symbolic derivative is available for floor",
            DifferentiationEngine.derivative("floor(x)", "x"))
        assertMigrated(k.DERIVATIVE_NOT_DEFINED_NEAR,
            "The function is not defined near x = -1",
            DifferentiationEngine.numericalDerivative(node("ln(x)"), "x", -1.0))
        assertMigrated(k.INTEGRAL_LOWER_NOT_NUMBER, "Lower limit must be a number",
            IntegrationEngine.definite("x", "x", "oops", "1"))
        assertMigrated(k.INTEGRAL_UPPER_NOT_NUMBER, "Upper limit must be a number",
            IntegrationEngine.definite("x", "x", "0", "oops"))
        assertMigrated(k.INTEGRAL_SINGULARITY,
            "The integrand has a singularity inside the interval, or is not defined there",
            IntegrationEngine.definite("1/x", "x", "-1", "1"))
    }

    @Test
    fun equationAndOdeErrorsKeepEnglishAndArgs() {
        val k = EngineErrorKeysCalculus
        assertMigrated(k.EQUATION_INTERVAL_START_NOT_NUMBER, "The interval start must be a number",
            EquationEngine.solveRoots("x", "oops", "1"))
        assertMigrated(k.EQUATION_INTERVAL_END_NOT_NUMBER, "The interval end must be a number",
            EquationEngine.solveRoots("x", "0", "oops"))
        assertMigrated(k.EQUATION_INTERVAL_NOT_INCREASING, "The interval must be increasing",
            EquationEngine.solveRoots("x", "1", "0"))
        assertMigrated(k.ODE_INITIAL_X_NOT_NUMBER, "The initial x must be a number",
            EquationEngine.solveODE("x", "x", "oops", "0", "10", "0.1"))
        assertMigrated(k.ODE_STEPS_OUT_OF_RANGE, "Choose between 1 and 10000 steps",
            EquationEngine.solveODE("x", "x", "0", "0", "0", "0.1"))
        assertMigrated(k.ODE_STEP_NOT_POSITIVE, "The step size must be greater than zero",
            EquationEngine.solveODE("x", "x", "0", "0", "10", "0"))
        assertMigrated(k.ODE_RHS_UNDEFINED, "y' is undefined at x = 0, y = 0",
            EquationEngine.solveODE("ln(x)", "x", "0", "0", "10", "0.1"))
        assertMigrated(k.ODE_ENTER_EQUATION, "Enter a differential equation.", OdeParser.parse(""))
        assertMigrated(k.ODE_EQUATION_TOO_LONG, "The equation is too long",
            OdeParser.parse("x".repeat(OdeParser.MAX_EQUATION_LENGTH + 1)))
    }

    @Test
    fun multivariableErrorsKeepEnglishAndArgs() {
        val k = EngineErrorKeysCalculus
        assertMigrated(k.MULTI_FIELD_COMPONENT_MISMATCH,
            "A vector field in 2 dimensions needs 2 components, but 1 were given.",
            MultivariableEngine.divergence(listOf(node("x")), listOf("x", "y")))
        assertMigrated(k.MULTI_CURL_NEEDS_THREE_DIMS,
            "The curl is defined for a vector field in three dimensions.",
            MultivariableEngine.curl(listOf(node("x")), listOf("x")))
        assertMigrated(k.MULTI_DIRECTION_ZERO,
            "The direction vector has no direction, because it is the zero vector.",
            MultivariableEngine.directionalDerivative(
                listOf(node("x")), listOf("x"), doubleArrayOf(1.0), doubleArrayOf(0.0), true))
        assertMigrated(k.MULTI_DOUBLE_INTEGRAL_BOUNDS,
            "A double integral needs two variables and two pairs of bounds.",
            MultivariableEngine.doubleIntegral(node("x"), listOf("x"), emptyList()))
        assertMigrated(k.MULTI_TRIPLE_INTEGRAL_BOUNDS,
            "A triple integral needs three variables and three pairs of bounds.",
            MultivariableEngine.tripleIntegral(node("x"), listOf("x"), emptyList()))
        assertMigrated(k.MULTI_LINE_INTEGRAL_CURVE,
            "A line integral needs two variables and a curve given by two functions.",
            MultivariableEngine.lineIntegral(node("x"), listOf("x"), emptyList(), 0.0, 1.0))
    }

    @Test
    fun numericalOdeInvalidResultsKeepEnglishAndArgs() {
        val invalid = OdeSolver.solve(
            OdeRequest(equation = "y'=x", mode = SolveMode.NUMERICAL,
                numerical = NumericalSettings(step = 0.0)),
        ) as OdeResult.Invalid
        val key = EngineErrorKeysCalculus.ODE_NUMERICAL_STEP_NOT_POSITIVE
        val expected = "The step size must be greater than zero."
        assertEquals(expected, invalid.message)
        val carrier = invalid.l10n ?: error("no carrier for $key")
        assertEquals(key, carrier.key)
        val template = bodies()[key]!!
        assertTrue(carrier.args.isEmpty())
        assertEquals(expected, EngineErrorFallback.resolve(template, carrier.args, expected))
    }

    // Batch I (from batch-F-slice08, 08-13): the unstable-scheme refusal
    // carries PDE_UNSTABLE_SCHEME with (courant, limit, explanation) while
    // keeping its exact English. r = 10 > 1/2 is the PdeEngineTest fixture.
    @Test
    fun pdeUnstableSchemeKeepsEnglishAndArgs() {
        assertMigrated(
            EngineErrorKeysCalculus.PDE_UNSTABLE_SCHEME,
            "The explicit scheme is unstable for these steps: 10 is above the " +
                "stability limit 0.5. The explicit scheme is stable only when " +
                "r ≤ ½, so the step in time has to be small enough compared " +
                "with the square of the step in space. Reduce the time step " +
                "by using more time steps for the same final time, and try again.",
            PdeEngine.solve1DResult(
                kind = PdeKind.HEAT,
                initial = node("sin(pi*x)"),
                variable = "x",
                length = 1.0,
                spaceSteps = 10,
                timeSteps = 10,
                timeEnd = 1.0,
                left = 0.0,
                right = 0.0,
                alpha = 1.0,
                speed = 1.0,
            ),
        )
    }

    // Batch I (from batch-A-slice08): the key is registered for the
    // unknown-second-variable error. Its call site in
    // MultivariableOperations is owned by another agent this batch, so here
    // only the template is pinned: two args reproducing the canonical wording.
    @Test
    fun multiSecondVariableTemplateMatchesCanonicalWording() {
        val key = EngineErrorKeysCalculus.MULTI_SECOND_VARIABLE_UNKNOWN
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
        val template = bodies()[key] ?: error("no English resource for $key")
        assertEquals(setOf(1, 2), ExplanationFormat.indices(template))
        assertEquals(
            "The second variable \"z\" is not one of the variables (x, y).",
            EngineErrorFallback.resolve(template, listOf("z", "x, y"), "fallback"),
        )
    }

    @Test
    fun missingCarrierOrWrongArgsKeepEnglish() {
        val key = EngineErrorKeysCalculus.SUMMATION_TERM_UNDEFINED
        val template = bodies()[key]!!
        assertEquals("English", EngineErrorFallback.resolve(null, listOf("k"), "English"))
        assertEquals("English", EngineErrorFallback.resolve(
            EngineErrorMessage(key, listOf("k")), template, "English"))
        assertNullKey()
    }

    private fun assertNullKey() {
        assertTrue(EngineErrorRes.idFor("error_calculus_does_not_exist") == null)
    }
}
