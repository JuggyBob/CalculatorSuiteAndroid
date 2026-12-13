package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.algebra.AverageEngine
import com.calcsuite.engine.algebra.BivariatePolynomial
import com.calcsuite.engine.algebra.CombinatoricsEngine
import com.calcsuite.engine.algebra.EquationEngine
import com.calcsuite.engine.algebra.GcfLcmEngine
import com.calcsuite.engine.algebra.IntegerGeneratorConfig
import com.calcsuite.engine.algebra.PercentageEngine
import com.calcsuite.engine.algebra.PrimeEngine
import com.calcsuite.engine.algebra.ProportionEngine
import com.calcsuite.engine.algebra.ProportionSlot
import com.calcsuite.engine.algebra.RatioEngine
import com.calcsuite.engine.algebra.RandomEngine
import com.calcsuite.engine.algebra.SystemMethod
import com.calcsuite.engine.algebra.SystemSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger

/**
 * JVM guards for the algebra engine-error migration.
 *
 * The English message remains canonical; the carrier only adds a key and
 * positional args. These checks prove that every generated key resolves, that
 * the migrated call sites keep their exact English text, and that the English
 * resource template plus the carrier args reproduce that text byte for byte.
 */
class AlgebraEngineErrorMigrationTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    /** Key -> English template from every `strings_errors*.xml`, with aapt escaping undone. */
    private fun resourceBodies(): Map<String, String> {
        val bodies = mutableMapOf<String, String>()
        val files = valuesDir().listFiles { file ->
            file.isFile && file.name.startsWith("strings_errors") && file.name.endsWith(".xml")
        } ?: emptyArray()
        assertTrue("no error resources found", files.isNotEmpty())
        for (file in files) {
            // Parse the full opening tag: `formatted="false"` and other flags
            // must not hide a key from the resource map.
            for (match in Regex("<string\\b[^>]*\\bname=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
                .findAll(file.readText())) {
                val key = match.groupValues[1]
                assertTrue("duplicate resource $key", !bodies.containsKey(key))
                bodies[key] = match.groupValues[2]
                    .replace("\\\"", "\"").replace("\\'", "'").replace("%%", "%")
            }
        }
        return bodies
    }

    /** All const val keys declared by the algebra key owner. */
    private fun algebraKeys(): List<String> = EngineErrorKeysAlgebra::class.java.declaredFields
        .filter { it.type == String::class.java && !it.isSynthetic }
        .map { it.get(null) as String }

    @Test
    fun everyAlgebraKeyResolvesThroughTheCompositeRegistryAndHasAnEnglishResource() {
        val bodies = resourceBodies()
        val keys = algebraKeys()
        assertTrue("no algebra keys found", keys.isNotEmpty())
        for (key in keys) {
            assertNotNull("unregistered algebra key $key", EngineErrorRes.idFor(key))
            assertNotNull("missing registry entry for $key", EngineErrorResAlgebra.idFor(key))
            assertTrue("missing English resource for $key", key in bodies)
            assertTrue("key naming: $key", key.startsWith("error_algebra_"))
        }
    }

    private fun verifyCanonical(err: CalcResult.Err, expectedMessage: String) {
        assertEquals(expectedMessage, err.error.message)
        val carrier: EngineErrorMessage = err.error.l10n
            ?: throw AssertionError("missing carrier for: $expectedMessage")
        val template = resourceBodies()[carrier.key]
            ?: throw AssertionError("missing resource ${carrier.key}")
        assertEquals(
            "placeholder/argument parity for ${carrier.key}",
            ExplanationFormat.indices(template).size,
            carrier.args.size,
        )
        assertEquals(
            "English canonicality for ${carrier.key}",
            err.error.message,
            EngineErrorFallback.resolve(template, carrier.args, err.error.message),
        )
    }

    private fun verify(err: CalcResult<*>, expectedMessage: String) {
        assertTrue("expected Err, got $err", err is CalcResult.Err)
        verifyCanonical(err as CalcResult.Err, expectedMessage)
    }

    @Test
    fun staticAlgebraErrorsKeepTheirExactEnglishAndCarrier() {
        verify(AverageEngine.summarize(emptyList()), "Enter at least one number")
        verify(AverageEngine.parseDataset(""), "Enter at least one number")
        verify(
            AverageEngine.weightedMean(listOf(BigDecimal.ONE), listOf(BigDecimal.ONE, BigDecimal.ONE)),
            "Provide one weight per value: 1 values but 2 weights",
        )
        verify(RatioEngine.parse(""), "Enter a ratio, for example 12 : 18")
        verify(
            RatioEngine.parse("12"),
            "A ratio needs at least two terms separated by \":\"",
        )
        verify(
            GcfLcmEngine.gcf(BigInteger.ZERO, BigInteger.ZERO),
            "GCF of 0 and 0 is undefined",
        )
        verify(
            PercentageEngine.relativePercentDifference(BigDecimal.ZERO, BigDecimal.ZERO),
            "Both values are zero, so the relative difference is undefined",
        )
        verify(
            PercentageEngine.recoverOriginal(BigDecimal.ONE, BigDecimal("100"), false),
            "A decrease of exactly 100% leaves nothing, so the original value cannot be recovered",
        )
        verify(CombinatoricsEngine.factorial(BigInteger.valueOf(-1)), "n must not be negative")
        verify(
            PrimeEngine.factorize(BigInteger.valueOf(-1)),
            "Enter a positive integer to factor",
        )
        verify(
            RandomEngine.generateIntegers(
                IntegerGeneratorConfig(BigInteger.ONE, BigInteger.TEN, count = 0),
            ),
            "Count must be at least 1",
        )
        verify(
            EquationEngine.splitEquation("x"),
            "Include one \"=\" sign, for example 2x + 4 = 10",
        )
        verify(BivariatePolynomial().divide(BigDecimal.ZERO), "Division by zero")
        verify(
            SystemSolver.solve(
                "x^2 + y = 9", "x + y = 5", method = SystemMethod.Cramer,
            ),
            "Cramer's rule does not apply to this system. " +
                "The methods that do are: Automatic, Substitution, Elimination",
        )
    }

    @Test
    fun templatedAlgebraErrorsReproduceTheirEnglishFromPositionalArgs() {
        verify(AverageEngine.parseDataset("x"), "Could not read \"x\" as a number")
        verify(
            GcfLcmEngine.parseIntegers("x"),
            "Could not read \"x\" as a whole number",
        )
        verify(
            RatioEngine.parse("a:b"),
            "Could not read \"a\" as a number or fraction",
        )
        verify(
            ProportionEngine.solveDirect(
                a = BigDecimal.ONE, b = BigDecimal.ONE, unknown = ProportionSlot.D,
            ),
            "Three of the four values are needed; only 2 given",
        )
        // Batch I (from batch-F-slice03): a zero denominator in direct mode
        // carries its own key now, not the divisor-zero wording.
        verify(
            ProportionEngine.solveDirect(
                b = BigDecimal.ZERO, c = BigDecimal.ONE, d = BigDecimal.ONE,
                unknown = ProportionSlot.A,
            ),
            "b is zero, so the proportion is undefined",
        )
        verify(
            EquationEngine.parseExpression("x @ 1"),
            "Unexpected character '@'",
        )
        verify(
            SystemSolver.solve("", "x = 1"),
            "The first equation could not be read: Include one \"=\" sign",
        )
    }
}
