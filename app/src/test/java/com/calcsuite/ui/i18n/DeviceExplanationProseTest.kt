package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

/**
 * The device-scoped additions must be additive only: every canonical English
 * engine sentence is reproduced byte-for-byte when its new resource template
 * is formatted with the mapped arguments. This test keeps that guarantee on
 * the JVM, without Android or Compose.
 */
class DeviceExplanationProseTest {

    private fun resourceFile(name: String): File {
        val inModule = File("src/main/res/values/$name")
        return if (inModule.exists()) inModule else File("../app/src/main/res/values/$name")
    }

    private val bodies: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for (category in listOf("algebra", "calculus", "finance", "electrical")) {
            val text = resourceFile("strings_explain_$category.xml").readText()
            for (m in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
                .findAll(text)) {
                map[m.groupValues[1]] = m.groupValues[2]
            }
        }
        map
    }

    private fun assertRoundTrip(english: String, resolve: (String) -> LocalizedText?) {
        val text = resolve(english)
        assertNotNull("unmapped: $english", text)
        val template = bodies[text!!.key] ?: error("missing resource: ${text.key}")
        assertEquals(
            "English drift for ${text.key}",
            english,
            ExplanationFormat.format(template, text.args),
        )
    }

    @Test
    fun equationStepsAndCheckRoundTrip() {
        val samples = listOf(
            "Move every term to the left side: 2x - 6 = 0",
            "Isolate the x term: 2x = 6",
            "Divide both sides by 2: x = 3",
            "Substitute back: left side 10, right side 10 — the root satisfies the equation",
        )
        samples.forEach { assertRoundTrip(it, DeviceExplanationProse::equations) }
    }

    @Test
    fun ratioStepsRoundTrip() {
        val samples = listOf(
            "The terms are already integers: 12 : 18",
            "Greatest common divisor of 12, 18 is 6",
            "Divide every term by 6: 2 : 3",
        )
        samples.forEach { assertRoundTrip(it, DeviceExplanationProse::ratio) }
    }

    @Test
    fun odeStepsAndAssumptionsRoundTrip() {
        val samples = listOf(
            "The right-hand side separates: y′ = 2·y.",
            "Dividing by y and multiplying by dx gives the separated equation dy ÷ y = 2·dx.",
            "Integrating both sides: ∫ dy ÷ y = ∫ 2·dx, so ln(y) = 2x + C.",
            "Dividing by y loses the constant solutions where it is zero. Those are y = 0, " +
                "and they are solutions of the original equation as well.",
            "The right-hand side is a product of a factor of x alone and a factor of y alone.",
        )
        samples.forEach { assertRoundTrip(it, DeviceExplanationProse::ode) }
    }

    @Test
    fun taxStepsAndRcRowsRoundTrip() {
        assertRoundTrip("tax = 100 × 10% = 10", DeviceExplanationProse::taxStep)
        assertRoundTrip("gross = 100 + 10 = 110", DeviceExplanationProse::taxStep)
        assertRoundTrip("63 % of 12 V", DeviceExplanationProse::rcRowValue)
        assertRoundTrip("99 % of 12 V", DeviceExplanationProse::rcRowValue)
    }

    @Test
    fun electricalCheckFormulasAreMapped() {
        for (english in listOf(
            "Σ V drops = V of the source",
            "Σ P = P of the source",
            "R = (first digit × 10 + second digit) × 10ⁿ",
        )) {
            val text = DeviceExplanationProse.electricalFormula(english)
            assertNotNull("unmapped: $english", text)
            assertEquals(english, bodies[text!!.key])
        }
    }
}
