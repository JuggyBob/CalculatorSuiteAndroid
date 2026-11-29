package com.calcsuite.ui.tools.electrical

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.electrical.CircuitExamples
import com.calcsuite.engine.electrical.CircuitValidator
import com.calcsuite.engine.electrical.ElectricalCalculators
import com.calcsuite.engine.electrical.ElectricalExtras
import com.calcsuite.ui.i18n.ExplanationFallback
import com.calcsuite.ui.i18n.ExplanationFormat
import com.calcsuite.ui.i18n.ExplanationRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * Pure JVM checks for the additive electrical explanation layer. No Android
 * runtime and no Compose: the carriers, the fallback rules and the positional
 * argument contract are all plain Kotlin.
 */
class ElectricalExplanationL10nTest {

    private fun resourceFile(): File {
        val inModule = File("src/main/res/values/strings_explain_electrical.xml")
        return if (inModule.exists()) inModule else File("../app/src/main/res/values/strings_explain_electrical.xml")
    }

    @Suppress("UNCHECKED_CAST")
    private fun ok(value: CalcResult<com.calcsuite.engine.electrical.CalculatorResult>) =
        (value as CalcResult.Ok<com.calcsuite.engine.electrical.CalculatorResult>).value

    private val rs = listOf("R1" to BigDecimal("100"), "R2" to BigDecimal("200"))

    private fun samples(): List<Pair<String, com.calcsuite.engine.electrical.CalculatorResult>> {
        val fromBands = listOf(
            ElectricalExtras.Band("Brown", digit = 1),
            ElectricalExtras.Band("Black", digit = 0),
            ElectricalExtras.Band("Red", multiplier = 2),
            ElectricalExtras.Band("Gold", tolerance = BigDecimal("5")),
        )
        return listOf(
            "series" to ok(ElectricalCalculators.series(rs, BigDecimal("12"))),
            "parallel" to ok(ElectricalCalculators.parallel(rs, BigDecimal("12"))),
            "mixed" to ok(ElectricalCalculators.mixed("R1", BigDecimal("100"),
                listOf("R2" to BigDecimal("200")), BigDecimal("12"))),
            "divider" to ok(ElectricalCalculators.voltageDivider(
                BigDecimal("10000"), BigDecimal("20000"), BigDecimal("12"))),
            "current" to ok(ElectricalCalculators.currentDivider(
                BigDecimal("100"), BigDecimal("200"), BigDecimal("0.18"))),
            "network" to ok(ElectricalCalculators.network(
                com.calcsuite.engine.electrical.ResistorNetwork.Series(
                    rs.map { com.calcsuite.engine.electrical.ResistorNetwork.Resistor(it.first, it.second) },
                ),
                BigDecimal("12"),
            )),
            "convert" to ok(ElectricalExtras.convert(BigDecimal("0.12"),
                com.calcsuite.engine.electrical.ElectricalUnits.Unit.CURRENT,
                "none", com.calcsuite.engine.electrical.ElectricalUnits.Unit.CURRENT, "milli")),
            "colour" to ok(ElectricalExtras.fromBands(fromBands)),
            "colour_write" to ok(ElectricalExtras.toBands(BigDecimal("4700"))),
            "capacitor" to ok(ElectricalExtras.capacitor(
                BigDecimal("100"), BigDecimal("12"), BigDecimal("1000"))),
            "capacitor_no_r" to ok(ElectricalExtras.capacitor(
                BigDecimal("100"), BigDecimal("12"), null)),
            "timeconstant_rc" to ok(ElectricalExtras.timeConstant(
                "capacitor", BigDecimal("1000"), BigDecimal("100"))),
            "timeconstant_rl" to ok(ElectricalExtras.timeConstant(
                "inductor", BigDecimal("1000"), BigDecimal("0.1"))),
            "ac" to ok(ElectricalExtras.ac(BigDecimal("50"), BigDecimal("230"),
                BigDecimal("100"), BigDecimal("0.1"), BigDecimal("0.000047"))),
        )
    }

    private fun ElectricalSectionsL10n.allTexts(): List<LocalizedText> = buildList {
        if (title != null) add(title)
        if (meaning != null) add(meaning)
        if (why != null) add(why)
        if (checkTitle != null) add(checkTitle)
        for (text in variables) if (text != null) add(text)
        for (text in rows) if (text != null) add(text)
        for (slot in steps) if (slot != null) {
            if (slot.title != null) add(slot.title)
            if (slot.result != null) add(slot.result)
            if (slot.note != null) add(slot.note)
            if (slot.formula != null) add(slot.formula)
            if (slot.substitution != null) add(slot.substitution)
        }
        for (slot in checks) if (slot != null) {
            if (slot.title != null) add(slot.title)
            if (slot.result != null) add(slot.result)
            if (slot.note != null) add(slot.note)
            if (slot.formula != null) add(slot.formula)
            if (slot.substitution != null) add(slot.substitution)
        }
    }

    private fun carriers(): List<ElectricalSectionsL10n> = buildList {
        for ((_, result) in samples()) add(ElectricalExplanationL10n.forCalculator(result))
        for (example in CircuitExamples.all) {
            val assessment = CircuitValidator.assess(example.circuit)
            val explanation = checkNotNull(assessment.explanation) { example.id }
            add(ElectricalExplanationL10n.forCircuit(explanation))
        }
    }

    @Test
    fun everyCalculatorMapsToAStableToolEntry() {
        val expected = mapOf(
            "Resistors in series" to "series",
            "Resistors in parallel" to "parallel",
            "A series part and a parallel part" to "mixed",
            "Voltage divider" to "divider",
            "Current divider" to "current",
            "A series and parallel network" to "network",
            "Unit conversion" to "convert",
            "Resistor colour code" to "colour",
            "A capacitor" to "capacitor",
            "An RC circuit" to "timeconstant_rc",
            "An RL circuit" to "timeconstant_rl",
            "An alternating circuit" to "ac",
        )
        for ((name, tool) in expected) {
            val result = samples().first { it.second.title == name }.second
            assertEquals(name, tool, ElectricalExplanationL10n.toolFor(result))
        }
        assertEquals(14, samples().size)
    }

    @Test
    fun everyCarrierKeyIsRegisteredAndStable() {
        for (carrier in carriers()) {
            assertTrue("unstable entry key ${carrier.key}",
                Regex("^elec\\.[a-z0-9_]+(\\.[a-z0-9_]+)*$").matches(carrier.key))
            val texts = carrier.allTexts()
            assertTrue("${carrier.key} has no fields", texts.isNotEmpty())
            for (text in texts) {
                assertTrue("unregistered ${text.key}", text.key in ExplanationRes.keys)
                assertNotNull("no id for ${text.key}", ExplanationRes.idFor(text.key))
                assertTrue("wrong prefix ${text.key}", text.key.startsWith("explain_electrical_"))
            }
        }
    }

    @Test
    fun positionalArgumentsMatchTheEnglishResource() {
        val bodies = mutableMapOf<String, String>()
        for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(resourceFile().readText(Charsets.UTF_8))) {
            bodies[match.groupValues[1]] = match.groupValues[2]
        }
        for (carrier in carriers()) {
            for (text in carrier.allTexts()) {
                val template = bodies[text.key] ?: continue
                assertEquals(
                    "${carrier.key}: ${text.key} argument count",
                    ExplanationFormat.indices(template).size,
                    text.args.size,
                )
            }
        }
        for (message in listOf(
            "This circuit has more than 200 parts. Break it into smaller circuits.",
            "R1 is not joined to anything on one side.",
            "The resistance of R2 must be greater than zero.",
            "V1 is short-circuited: its two ends are joined by a wire, so it cannot hold 12 V.",
        )) {
            val text = checkNotNull(ElectricalExplanationL10n.assessmentMessage(message))
            val template = bodies[text.key] ?: continue
            assertEquals("${text.key} argument count",
                ExplanationFormat.indices(template).size, text.args.size)
        }
        val note = ElectricalExplanationL10n.ohmsNote(
            "The supplied power matched the value implied by voltage and resistance " +
                "within the relative tolerance of 1e-6.",
        )
        assertNotNull(note)
        assertEquals(listOf("power", "voltage", "resistance"), note!!.args)
        assertEquals(3, ExplanationFormat.indices(bodies[note.key]!!).size)
    }

    @Test
    fun orderedListsFallBackPerItemAndDropExtras() {
        assertEquals(
            listOf("A", "b", "c"),
            ExplanationFallback.mergeResolved(listOf("a", "b", "c"), listOf("A", null)),
        )
        assertEquals(
            listOf("A"),
            ExplanationFallback.mergeResolved(listOf("a"), listOf("A", "B")),
        )
        assertEquals(
            listOf("a", "b"),
            ExplanationFallback.mergeResolved(listOf("a", "b"), emptyList()),
        )
    }

    @Test
    fun validatorMessagesUsePositionalArgumentsAndUnknownOnesStayEnglish() {
        val parts = ElectricalExplanationL10n.assessmentMessage(
            "This circuit has more than 200 parts. Break it into smaller circuits.",
        )!!
        assertEquals("explain_electrical_validator_parts_limit", parts.key)
        assertEquals(listOf(200), parts.args)
        val dangling = ElectricalExplanationL10n.assessmentMessage(
            "R1 is not joined to anything on one side.",
        )!!
        assertEquals(listOf("R1"), dangling.args)
        val shorted = ElectricalExplanationL10n.assessmentMessage(
            "V1 is short-circuited: its two ends are joined by a wire, so it cannot hold 12 V.",
        )!!
        assertEquals(listOf("V1", "12"), shorted.args)
        assertNull(ElectricalExplanationL10n.assessmentMessage("Some future engine message."))
    }

    @Test
    fun engineProsePositionsAreLocalizedNotTheNotation() {
        val series = ElectricalExplanationL10n.forCalculator(samples().first { it.first == "series" }.second)
        assertEquals("explain_electrical_series_why", series.why!!.key)
        assertEquals("explain_electrical_common_check_title", series.checkTitle!!.key)
        // The drop step title carries the component id as a positional argument.
        val drop = series.steps.first { it?.title?.key == "explain_electrical_common_step_current_branch" }!!
        assertEquals(listOf("R1"), drop.title!!.args)
        val circuit = ElectricalExplanationL10n.forCircuit(
            CircuitValidator.assess(CircuitExamples.all.first().circuit).explanation!!,
        )
        assertTrue(circuit.meaning!!.key.startsWith("explain_electrical_circuit_meaning"))
        assertTrue(circuit.meaning!!.args.size in 2..3)
    }

    @Test
    fun formatRejectsMismatchedArguments() {
        assertEquals("a and 7", ExplanationFormat.format("%1\$s and %2\$d", listOf("a", 7)))
        assertNull(ExplanationFormat.format("%1\$s", listOf("a", "b")))
        assertNull(ExplanationFormat.format("%1\$s %2\$s", listOf("a")))
        assertEquals("plain", ExplanationFormat.format("plain", emptyList()))
    }
}
