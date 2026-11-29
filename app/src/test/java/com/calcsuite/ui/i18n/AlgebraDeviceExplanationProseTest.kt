package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.algebra.DecimalConfig
import com.calcsuite.engine.algebra.EquationEngine
import com.calcsuite.engine.algebra.IntegerGeneratorConfig
import com.calcsuite.engine.algebra.RandomEngine
import com.calcsuite.engine.algebra.RandomParity
import com.calcsuite.engine.algebra.RatioEngine
import com.calcsuite.engine.algebra.SystemMethod
import com.calcsuite.engine.algebra.SystemSolver
import com.calcsuite.ui.tools.algebra.AlgebraExplanationsNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger

/** Canonical-English round trips for the additive algebra engine carriers. */
class AlgebraDeviceExplanationProseTest {

    private fun resourceFile(name: String): File {
        val inModule = File("src/main/res/values/$name")
        return if (inModule.exists()) inModule else File("../app/src/main/res/values/$name")
    }

    private val bodies: Map<String, String> by lazy {
        val text = resourceFile("strings_explain_algebra.xml").readText()
        val map = mutableMapOf<String, String>()
        for (match in Regex("<string\\b[^>]*\\bname=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)) {
            map[match.groupValues[1]] = match.groupValues[2]
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replace("\\u0020", " ")
                .replace("\\\"", "\"")
                .replace("\\'", "'")
        }
        map
    }

    private fun assertRoundTrip(english: String, resolve: (String) -> LocalizedText?) {
        val text = resolve(english)
        assertNotNull("unmapped: $english", text)
        assertNotNull("unregistered: ${text!!.key}", AlgebraExplanationRes.resolveId(text.key))
        val template = bodies[text.key] ?: error("missing resource: ${text.key}")
        assertEquals(
            "English drift for ${text.key}",
            english,
            ExplanationFormat.format(template, text.args),
        )
    }

    private fun <T> ok(result: CalcResult<T>): T {
        assertTrue("expected Ok, got $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    @Test
    fun additiveRegistryKeysAllHaveEnglishTemplates() {
        assertTrue(AlgebraExplanationRes.keys.isNotEmpty())
        for (key in AlgebraExplanationRes.keys) {
            assertNotNull("missing id for $key", AlgebraExplanationRes.idFor(key))
            assertNotNull("missing English template for $key", bodies[key])
        }
        assertNull(AlgebraDeviceExplanationProse.equations("not an engine sentence"))
        assertNull(AlgebraDeviceExplanationProse.ratio("not an engine sentence"))
        assertNull(AlgebraDeviceExplanationProse.random("not an engine sentence"))
    }

    @Test
    fun equationWorkingChecksAndNotesRoundTrip() {
        val samples = mutableListOf<String>()
        for (equation in listOf("2x + 4 = 10", "2(x + 1) = 2x + 2", "x + 1 = x + 2")) {
            val solved = ok(EquationEngine.solveLinearEquation(equation))
            samples.addAll(solved.steps)
            samples.add(solved.verification)
        }
        samples.add("Substitution gives 10 vs 9.9999999999999999999999999; the root is rounded")

        for (equation in listOf(
            "x^2 - 3x + 2 = 0",
            "x^2 - 2x + 1 = 0",
            "x^2 + 1 = 0",
            "x^2 + 2 = 0",
            "x^2 = 2",
            "2x + 4 = 10",
            "2 = 2",
            "1 = 2",
        )) {
            val solved = ok(EquationEngine.solveQuadraticEquation(equation))
            samples.addAll(solved.steps)
            samples.addAll(solved.notes)
            samples.add(solved.verification)
        }
        samples.forEach { assertRoundTrip(it, AlgebraDeviceExplanationProse::equations) }
    }

    @Test
    fun systemWorkingAndMultiLineVerificationRoundTrip() {
        val samples = mutableListOf<String>()
        val cases = listOf(
            Triple("2x + 3y = 12", "x - y = 1", SystemMethod.Cramer),
            Triple("2x + 3y = 12", "x - y = 1", SystemMethod.Substitution),
            Triple("2x + 3y = 12", "x - y = 1", SystemMethod.Elimination),
            Triple("2x + 3y = 12", "x - y = 1", SystemMethod.Comparison),
            Triple("2x + 3y = 12", "4x + 6y = 24", SystemMethod.Cramer),
            Triple("2x + 3y = 12", "4x + 6y = 13", SystemMethod.Cramer),
            Triple("0 = 5", "0 = 0", SystemMethod.Cramer),
            Triple("x^2 + y = 9", "x + y = 5", SystemMethod.Substitution),
            Triple("x^2 = 4", "x + y = 5", SystemMethod.Substitution),
            Triple("x^2 = 4", "x = 2", SystemMethod.Substitution),
            Triple("x^2 + y = 9", "y^2 + x = 5", SystemMethod.Substitution),
            Triple("x^2 + y = 0", "x + y = 3", SystemMethod.Substitution),
            Triple("x^2 = 4", "x = 2", SystemMethod.Elimination),
            Triple("0 = 0", "2x + y = 3", SystemMethod.Elimination),
            Triple("x + y = 1", "x + y = 2", SystemMethod.Comparison),
            Triple("x = 2", "x + y = 1", SystemMethod.Comparison),
        )
        for ((first, second, method) in cases) {
            val answer = ok(SystemSolver.solve(first, second, method))
            samples.addAll(answer.steps)
            samples.addAll(answer.verification)
            samples.addAll(answer.notes)
        }
        samples.add(
            "Check x = 1, y = 2: the first equation reads 5 and the second 3, " +
                "so the values differ, so the root is rounded",
        )
        samples.add("It is a quadratic: the discriminant is 0, so 1 real root")
        samples.forEach { assertRoundTrip(it, AlgebraDeviceExplanationProse::equations) }
    }

    @Test
    fun everyRatioStepAndResultCaptionRoundTrips() {
        val samples = mutableListOf<String>()
        samples.addAll(ok(RatioEngine.simplify("12 : 18")).steps)
        samples.addAll(ok(RatioEngine.simplify("1.5 : 2")).steps)
        samples.addAll(ok(RatioEngine.scale(listOf(BigDecimal("2"), BigDecimal("3")), BigDecimal("10"))).steps)
        samples.addAll(ok(RatioEngine.splitTotal(BigDecimal("100"), listOf(BigDecimal("2"), BigDecimal("3")), 2)).steps)
        samples.addAll(ok(RatioEngine.splitTotal(BigDecimal("100"), listOf(BigDecimal("1"), BigDecimal("1"), BigDecimal("1")), 2)).steps)
        val unknown = ok(
            RatioEngine.unknownPart(
                listOf(BigDecimal("2"), BigDecimal("3")), 0, BigDecimal("40"), 1,
            ),
        )
        samples.addAll(unknown.steps)
        samples.add(unknown.verification)
        samples.addAll(ok(RatioEngine.combine(listOf(BigDecimal("1"), BigDecimal("2")), listOf(BigDecimal("2"), BigDecimal("3")))).steps)
        samples.addAll(ok(RatioEngine.combine(listOf(BigDecimal("2"), BigDecimal("4")), listOf(BigDecimal("6"), BigDecimal("3")))).steps)
        for ((first, second) in listOf(
            listOf(BigDecimal("2"), BigDecimal("3")) to listOf(BigDecimal("4"), BigDecimal("6")),
            listOf(BigDecimal("2"), BigDecimal("3")) to listOf(BigDecimal("3"), BigDecimal("5")),
            listOf(BigDecimal("2"), BigDecimal("3")) to listOf(BigDecimal("5"), BigDecimal("7")),
        )) {
            val compared = ok(RatioEngine.compare(first, second))
            samples.add(compared.detail)
            samples.addAll(compared.steps)
        }
        samples.forEach { assertRoundTrip(it, AlgebraDeviceExplanationProse::ratio) }
    }

    @Test
    fun randomNotesRoundTripAndExplanationAttachesCarriers() {
        val samples = mutableListOf(
            "The minimum was larger than the maximum, so the two bounds were swapped",
            "All 3 values are distinct",
            "Both endpoints are inclusive: 1 and 100 can appear",
            "Values carry exactly 2 decimal place(s) and both endpoints are inclusive",
            "Values come from java.security.SecureRandom (cryptographically strong); the seed is ignored",
            "Seeded with 42: the same rules reproduce this exact list (java.util.Random is not cryptographically secure)",
            "java.util.Random is not cryptographically secure; turn on the secure option for sensitive use",
        )
        for (parity in listOf(RandomParity.Any, RandomParity.Even, RandomParity.Odd)) {
            val generated = ok(
                RandomEngine.generateIntegers(
                    IntegerGeneratorConfig(
                        min = BigInteger.ONE,
                        max = BigInteger.TEN,
                        count = 3,
                        unique = true,
                        parity = parity,
                        seed = 7,
                    ),
                ),
            )
            samples.addAll(generated.notes)
        }
        samples.addAll(
            ok(
                RandomEngine.generateDecimals(
                    DecimalConfig(BigDecimal("1"), BigDecimal("2"), 2, 2, seed = 7),
                ),
            ).notes,
        )
        samples.forEach { assertRoundTrip(it, AlgebraDeviceExplanationProse::random) }

        val explanation = AlgebraExplanationsNumber.randomExplanation(
            mode = "Integer",
            generated = listOf("4", "7", "9"),
            notes = samples.take(2),
            summary = emptyList(),
            lastAction = "",
        )
        assertTrue(explanation.l10n!!.steps.take(2).all { it != null })
    }
}
