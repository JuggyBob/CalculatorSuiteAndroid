package com.calcsuite.ui.i18n

import com.calcsuite.engine.convert.FuelEngine
import com.calcsuite.engine.finance.CurrencyEngine
import com.calcsuite.engine.finance.LoanEngine
import com.calcsuite.engine.geometry.ShapeEngine
import com.calcsuite.engine.health.BmiEngine
import com.calcsuite.engine.health.BodyFatEngine
import com.calcsuite.engine.health.BodyFatInput
import com.calcsuite.engine.health.CalorieEngine
import com.calcsuite.engine.health.FormulaVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * The key-mapping rules are pure, so real engine output can be checked on the
 * JVM: every visible field must resolve to a registered key whose resource
 * placeholders accept the arguments extracted from the English sentence.
 */
class EngineExplanationRuntimeMappingTest {

    private fun bodies(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (category in listOf("finance", "geometry", "health", "datetime", "other", "convert")) {
            val local = File("src/main/res/values/strings_explain_$category.xml")
            val file = if (local.exists()) local else File("../app/src/main/res/values/strings_explain_$category.xml")
            for (m in Regex("<string name=\"([^\"]+)\"(?:[^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
                .findAll(file.readText())) {
                map[m.groupValues[1]] = m.groupValues[2]
            }
        }
        return map
    }

    private fun assertMapped(resources: Map<String, String>, english: String, resolve: (String) -> Any?) {
        val text = resolve(english)
        assertNotNull("unmapped engine field: $english", text)
        @Suppress("UNCHECKED_CAST")
        val mapped = text as com.calcsuite.engine.advanced.LocalizedText
        val template = (resources[mapped.key] ?: error("missing resource ${mapped.key}"))
            .replace("\\'", "'").replace("&amp;", "&")
        assertEquals("${mapped.key} arg count", mapped.args.size, ExplanationFormat.indices(template).size)
        assertEquals(english, ExplanationFormat.format(template, mapped.args))
    }

    @Test fun realEngineNotesResolveWithExtractedArguments() {
        val resources = bodies()

        val bmi = BmiEngine.compute(BigDecimal("70"), BigDecimal("1.75"))
        bmi.valueOrNull()!!.notes.forEach { assertMapped(resources, it, HealthExplanationProse::text) }

        val clamped = BodyFatEngine.estimate(
            BodyFatInput(FormulaVariant.MALE, BigDecimal("180"), BigDecimal("38"), BigDecimal("70")),
        ).valueOrNull()!!
        HealthExplanationProse.text(clamped.methodName).let { assertNotNull(it) }
        clamped.limitations.forEach { assertMapped(resources, it, HealthExplanationProse::text) }
        clamped.notes.forEach { assertMapped(resources, it, HealthExplanationProse::text) }

        val calorie = CalorieEngine.compute(BigDecimal("70"), BigDecimal("30"), BigDecimal("0.9")).valueOrNull()!!
        calorie.notes.forEach { assertMapped(resources, it, HealthExplanationProse::text) }

        val loan = LoanEngine.compute(
            LoanEngine.LoanInput(BigDecimal("10000"), BigDecimal("5"), numberOfPayments = 47),
        ).valueOrNull()!!
        assertMapped(resources, LoanEngine.payoffLabel(loan.payoffPeriods, 12), FinanceExplanationProse::text)
        assertMapped(resources, LoanEngine.payoffLabel(1, 12), FinanceExplanationProse::text)
        assertMapped(resources, CurrencyEngine.describeAge(5L * 60_000L), FinanceExplanationProse::text)
        assertMapped(resources, CurrencyEngine.describeAge(60L * 60_000L), FinanceExplanationProse::text)

        val square = ShapeEngine.square(BigDecimal("3")).valueOrNull()!!
        square.validation.forEach { assertMapped(resources, it, GeometryExplanationProse::text) }
        val parallelogram = ShapeEngine.parallelogram(BigDecimal("5"), BigDecimal("3"), BigDecimal("4"))
            .valueOrNull()!!
        parallelogram.validation.forEach { assertMapped(resources, it, GeometryExplanationProse::text) }

        val trip = FuelEngine.tripFuel(
            BigDecimal("100"), BigDecimal("30"), "mpg_us", BigDecimal("2"),
        ).valueOrNull()!!
        assertMapped(resources, trip.note!!, ConvertExplanationProse::text)
    }
}
