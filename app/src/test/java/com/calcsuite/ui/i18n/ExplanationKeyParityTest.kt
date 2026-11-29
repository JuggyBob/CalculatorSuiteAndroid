package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.ExplanationL10n
import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.engine.algebra.PrimeCheck
import com.calcsuite.engine.algebra.ProportionMode
import com.calcsuite.ui.tools.advanced.AdvancedExplanationL10n
import com.calcsuite.ui.tools.algebra.AlgebraExplanationL10n
import com.calcsuite.ui.tools.algebra.AlgebraExplanationsBasic
import com.calcsuite.ui.tools.algebra.AlgebraExplanationsNumber
import com.calcsuite.ui.tools.calculus.CalculusExplanationL10n
import com.calcsuite.ui.tools.calculus.derivativeExplanation
import com.calcsuite.ui.tools.calculus.extremaExplanation
import com.calcsuite.ui.tools.calculus.graphExplanation
import com.calcsuite.ui.tools.calculus.integralExplanation
import com.calcsuite.ui.tools.calculus.limitExplanation
import com.calcsuite.ui.tools.calculus.rootsExplanation
import com.calcsuite.ui.tools.calculus.seriesExplanation
import com.calcsuite.ui.tools.calculus.sumProductExplanation
import com.calcsuite.ui.tools.calculus.taylorExplanation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigInteger

/**
 * Pure JVM parity tests for the additive explanation-localisation layer.
 * No Android runtime, no Compose and no Robolectric: the registry is a map of
 * plain strings to R ids and the resolver's rules are pure helpers.
 */
class ExplanationKeyParityTest {

    private fun resourceFile(name: String): File {
        val inModule = File("src/main/res/values/$name")
        return if (inModule.exists()) inModule else File("../app/src/main/res/values/$name")
    }

    private val algebraResourceFile: File by lazy { resourceFile("strings_explain_algebra.xml") }

    private val explanationResourceFiles: List<File> by lazy {
        listOf(
            algebraResourceFile,
            resourceFile("strings_explain_calculus.xml"),
            resourceFile("strings_explain_advanced.xml"),
            resourceFile("strings_explain_electrical.xml"),
        )
    }

    private fun resourceNames(): Set<String> {
        val names = mutableSetOf<String>()
        for (file in explanationResourceFiles) {
            for (match in Regex("<(?:string|plurals) name=\"([^\"]+)\"").findAll(file.readText())) {
                names.add(match.groupValues[1])
            }
        }
        return names
    }

    private fun ExplanationL10n.allKeys(): List<String> = buildList {
        for (text in listOf(definition, formula, method, interpretation, verification, limitations)) {
            if (text != null) add(text.key)
        }
        for (list in listOf(symbols, conditions, steps)) {
            for (text in list) if (text != null) add(text.key)
        }
    }

    private fun ExplanationL10n.allLocalizedTexts(): List<LocalizedText> = buildList {
        for (text in listOf(definition, formula, method, interpretation, verification, limitations)) {
            if (text != null) add(text)
        }
        for (list in listOf(symbols, conditions, steps)) {
            for (text in list) if (text != null) add(text)
        }
    }

    private fun assertIndexedListsFit(english: Explanation, l10n: ExplanationL10n) {
        assertTrue("${l10n.key}: too many symbol keys", l10n.symbols.size <= english.symbols.size)
        assertTrue("${l10n.key}: too many condition keys", l10n.conditions.size <= english.conditions.size)
        assertTrue("${l10n.key}: too many step keys", l10n.steps.size <= english.steps.size)
    }

    /** All 29 Algebra explanation entries, gathered without any Android type. */
    private fun algebraExplanations(): List<Explanation> = buildList {
        for (mode in listOf(
            "PercentOf", "FindWhole", "WhatPercent", "Change", "Original",
            "Successive", "Points", "Relative", "Unknown",
        )) add(AlgebraExplanationsBasic.percentageExplanation(mode))
        for (mode in listOf("Mean", "Weighted", "Median", "Mode", "Geometric", "Unknown")) {
            add(AlgebraExplanationsBasic.averageExplanation(mode))
        }
        for (mode in listOf(ProportionMode.Direct, ProportionMode.Inverse)) {
            add(AlgebraExplanationsBasic.proportionExplanation(mode))
        }
        for (mode in listOf("Simplify", "Scale", "Split", "UnknownPart", "Combine", "Compare", "Unknown")) {
            add(AlgebraExplanationsBasic.ratioExplanation(mode))
        }
        add(AlgebraExplanationsNumber.gcfLcmExplanation(null))
        add(AlgebraExplanationsNumber.combinatoricsExplanation("Combination", null, null))
        add(AlgebraExplanationsNumber.primeExplanation(null, null))
        add(AlgebraExplanationsNumber.randomExplanation("Decimal", emptyList(), emptyList(), emptyList(), ""))
        add(
            Explanation(
                definition = "inline equations explanation",
                symbols = listOf("a₁, b₁, c₁" to "", "a₂, b₂, c₂" to "", "D" to ""),
                conditions = listOf("determinant must not be zero"),
                l10n = AlgebraExplanationL10n.equations("System", "Automatic"),
            ),
        )
    }

    private fun algebraL10n(): List<ExplanationL10n> = algebraExplanations().map { it.l10n!! }

    @Test
    fun everyRegistryKeyExistsInTheEnglishResourceFile() {
        val xmlNames = resourceNames()
        assertTrue("resource files missing", xmlNames.isNotEmpty())
        assertEquals(xmlNames, ExplanationRes.keys + AlgebraExplanationRes.keys)
        assertTrue("no getIdentifier lookup allowed", !registrySource().contains("getIdentifier("))
    }

    @Test
    fun everyResourceHasOneContiguousSetOfPositionalPlaceholders() {
        for (file in explanationResourceFiles) {
            for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
                .findAll(file.readText())) {
                val key = match.groupValues[1]
                val body = match.groupValues[2]
                val indexes = ExplanationFormat.indices(body)
                if (indexes.isEmpty()) continue
                assertEquals("bad placeholders in $key", (1..indexes.size).toSet(), indexes)
            }
        }
    }

    @Test
    fun allAlgebraEntriesCarryValidRegisteredKeys() {
        val explanations = algebraExplanations()
        val entries = explanations.map { it.l10n!! }
        assertEquals("expected 29 Algebra entries", 29, entries.size)
        for ((english, l10n) in explanations.zip(entries)) {
            assertIndexedListsFit(english, l10n)
        }
        for (l10n in entries) {
            assertTrue("unstable entry key: ${l10n.key}", Regex("^(alg|calc|adv)\\.[a-z0-9_]+(\\.[a-z0-9_]+)*$").matches(l10n.key))
            val keys = l10n.allKeys()
            assertTrue("${l10n.key} has no fields", keys.isNotEmpty())
            for (key in keys) {
                assertNotNull("unregistered key $key in ${l10n.key}", AlgebraExplanationRes.resolveId(key))
                assertTrue(
                    "unknown key $key",
                    key in ExplanationRes.keys || key in AlgebraExplanationRes.keys,
                )
            }
        }
    }

    @Test
    fun nullL10nKeepsTheEnglishModelUntouched() {
        val english = Explanation(definition = "English prose", method = "English method")
        assertNull(english.l10n)
        assertEquals("English prose", english.copy().definition)
        assertEquals("English method", english.copy().method)
        assertNull(ExplanationRes.idFor("explain_algebra_does_not_exist"))
    }

    @Test
    fun positionalArgumentsAreFormattedAndCanBeReordered() {
        assertEquals("x and 7", ExplanationFormat.format("%1\$s and %2\$d", listOf("x", 7)))
        assertEquals("7 then x", ExplanationFormat.format("%2\$d then %1\$s", listOf("x", 7)))
        assertNull(ExplanationFormat.format("%1\$s", listOf("a", "b")))
        assertNull(ExplanationFormat.format("%1\$s %2\$s", listOf("a")))
        assertNull(ExplanationFormat.format("%1\$q", listOf("a")))
        assertEquals("no args", ExplanationFormat.format("no args", emptyList()))
    }

    @Test
    fun proportionSolvedForUsesTheWholeSentenceVariant() {
        val direct = AlgebraExplanationsBasic.proportionExplanation(
            ProportionMode.Direct,
            unknown = com.calcsuite.engine.algebra.ProportionSlot.A,
        )
        val l10n = direct.l10n!!
        assertEquals("explain_algebra_proportion_direct_definition_target", l10n.definition!!.key)
        assertEquals("explain_algebra_proportion_direct_interpretation_target", l10n.interpretation!!.key)
        assertEquals(listOf("a"), l10n.definition!!.args)
    }

    @Test
    fun systemFormulaVariantsAreRegisteredButPureNotationIsNotKeyed() {
        for (method in listOf("Automatic", "Substitution", "Elimination", "Comparison")) {
            val formula = AlgebraExplanationL10n.equations("System", method).formula
            assertNotNull(formula)
            assertTrue(formula!!.key in ExplanationRes.keys)
        }
        assertNull(AlgebraExplanationL10n.equations("System", "Cramer").formula)
        assertNull(AlgebraExplanationL10n.equations("Linear", null).formula)
    }

    @Test
    fun listResolutionKeepsOrderAndFallsBackPerItem() {
        assertEquals(
            listOf("A", "b", "c"),
            ExplanationFallback.mergeResolved(listOf("a", "b", "c"), listOf("A", null)),
        )
        assertEquals(
            listOf("A"),
            ExplanationFallback.mergeResolved(listOf("a"), listOf("A", "B")),
        )
        val successive = AlgebraExplanationsBasic.percentageExplanation("Successive")
        val l10n = successive.l10n!!
        assertEquals(3, l10n.conditions.size)
        assertEquals(
            listOf(
                "explain_algebra_percentage_successive_condition_0",
                "explain_algebra_percentage_successive_condition_1",
                "explain_algebra_percentage_successive_condition_2",
            ),
            l10n.conditions.map { it!!.key },
        )
        val prime = AlgebraExplanationsNumber.primeExplanation(
            PrimeCheck(BigInteger.valueOf(97), true, true, "97 is prime"), null,
        )
        assertEquals(3, prime.steps.size)
        assertEquals("explain_algebra_prime_step_number", prime.l10n!!.steps[0]!!.key)
        assertFalse(prime.l10n!!.conditions.any { it == null })
    }

    /** All 29 Calculus entries (9 panels + 4 complex + 2 PDE + 2 Fourier + 12 multivariable). */
    private fun calculusExplanations(): List<Explanation> = listOf(
        derivativeExplanation("", null),
        integralExplanation("", null),
        limitExplanation("", null),
        seriesExplanation("", null),
        taylorExplanation("", null),
        sumProductExplanation("", null, null),
        rootsExplanation("", null),
        extremaExplanation("", null),
        graphExplanation("", null, null),
    )

    private fun calculusL10n(): List<ExplanationL10n> =
        calculusExplanations().map { it.l10n!! } + listOf(
            CalculusExplanationL10n.complexArithmetic("1", "2", "3"),
            CalculusExplanationL10n.complexHolomorphic("1e-5", "0"),
            CalculusExplanationL10n.complexContour("x", "y", "4"),
            CalculusExplanationL10n.complexResidue(),
            CalculusExplanationL10n.pdeOneDimensional(),
            CalculusExplanationL10n.pdeTwoDimensional(),
            CalculusExplanationL10n.fourierSeries(
                "1", "2", listOf("3"), listOf("4"), "f", "5",
            ),
            CalculusExplanationL10n.fourierTransform(8, "1", 0, "2", "3", "4"),
            CalculusExplanationL10n.multiPartial("x", true, null, null),
            CalculusExplanationL10n.multiGradient("(1)", 2, null, null),
            CalculusExplanationL10n.multiDirectional(true, "x = 1"),
            CalculusExplanationL10n.multiJacobian(),
            CalculusExplanationL10n.multiHessian(null, null, 4),
            CalculusExplanationL10n.multiDivergence("x", 1, null),
            CalculusExplanationL10n.multiCurl(null, null, 3),
            CalculusExplanationL10n.multiLaplacian("x", 2, null),
            CalculusExplanationL10n.multiCritical("[0, 1] × [0, 1]", false),
            CalculusExplanationL10n.multiDoubleIntegral("0", "1", "0", "1", "y", "x", "2"),
            CalculusExplanationL10n.multiTripleIntegral("[0, 1]", "z", "y", "x", "2"),
            CalculusExplanationL10n.multiLineIntegral("t", "t", "0", "1", "2"),
        )

    private fun advancedL10n(): List<ExplanationL10n> = listOf(
        AdvancedExplanationL10n.functionalNorms("1", "2", "3", "4", "5"),
        AdvancedExplanationL10n.functionalProjection("6", "7"),
        AdvancedExplanationL10n.functionalOperator("8"),
        AdvancedExplanationL10n.functionalConcepts(),
        AdvancedExplanationL10n.measureSets("A", "1", "B", "2", "3", "4"),
        AdvancedExplanationL10n.measureAdditivity("5", "6", "7"),
        AdvancedExplanationL10n.measureIntegrals(10, "1", "2", "3"),
        AdvancedExplanationL10n.measureNullSets(2, "4"),
        AdvancedExplanationL10n.topologyOpenSets("A", "B", "C", "D"),
        AdvancedExplanationL10n.topologyFinite(3, 5),
        AdvancedExplanationL10n.topologyPlane("D", "6"),
        AdvancedExplanationL10n.topologyShapes(),
    )

    @Test
    fun allCalculusEntriesCarryValidRegisteredKeys() {
        val entries = calculusL10n()
        assertEquals("expected 29 Calculus entries", 29, entries.size)
        for ((english, l10n) in calculusExplanations().zip(entries.take(9))) {
            assertIndexedListsFit(english, l10n)
        }
        for (l10n in entries) {
            assertTrue("unstable entry key: ${l10n.key}", Regex("^calc\\.[a-z0-9_]+(\\.[a-z0-9_]+)*$").matches(l10n.key))
            val keys = l10n.allKeys()
            assertTrue("${l10n.key} has no fields", keys.isNotEmpty())
            for (key in keys) {
                assertNotNull("unregistered key $key in ${l10n.key}", ExplanationRes.idFor(key))
                assertTrue("unknown key $key", key in ExplanationRes.keys)
            }
        }
    }

    @Test
    fun allAdvancedEntriesAndFormulaBodiesCarryValidRegisteredKeys() {
        val entries = advancedL10n()
        assertEquals("expected 12 Advanced entries", 12, entries.size)
        for (l10n in entries) {
            assertTrue("unstable entry key: ${l10n.key}", Regex("^adv\\.[a-z0-9_]+(\\.[a-z0-9_]+)*$").matches(l10n.key))
            val keys = l10n.allKeys()
            assertTrue("${l10n.key} has no fields", keys.isNotEmpty())
            for (key in keys) {
                assertNotNull("unregistered key $key in ${l10n.key}", ExplanationRes.idFor(key))
                assertTrue("unknown key $key", key in ExplanationRes.keys)
            }
        }
        for (body in listOf(
            "explain_advanced_functional_formula_body",
            "explain_advanced_measure_formula_body",
            "explain_advanced_topology_formula_body",
        )) assertNotNull("unregistered FormulaCard body $body", ExplanationRes.idFor(body))
    }

    @Test
    fun calculusDynamicValuesArePositionalArguments() {
        val derivative = calculusExplanations()[0].l10n!!
        assertEquals(listOf("the expression", "x"), derivative.interpretation!!.args)
        assertEquals(listOf("x"), derivative.verification!!.args)
        val sumProduct = calculusExplanations()[5].l10n!!
        assertEquals(listOf("k"), sumProduct.symbols[2]!!.args)
        val integral = CalculusExplanationL10n.integral("x^2", "a", "b", false, true)
        assertEquals("explain_calculus_integral_verification_zero_width", integral.verification!!.key)
        val simpson = CalculusExplanationL10n.integral("x^2", "a", "b", false, false)
        assertEquals("explain_calculus_integral_verification_simpson", simpson.verification!!.key)
    }

    @Test
    fun localizedArgumentsMatchTheResourcePlaceholders() {
        val bodies = mutableMapOf<String, String>()
        for (file in explanationResourceFiles) {
            for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
                .findAll(file.readText())) {
                bodies[match.groupValues[1]] = match.groupValues[2]
            }
        }
        for (l10n in algebraL10n() + calculusL10n() + advancedL10n()) {
            for (text in l10n.allLocalizedTexts()) {
                val template = bodies[text.key] ?: continue
                assertEquals(
                    "${l10n.key}: ${text.key} argument count",
                    ExplanationFormat.indices(template).size,
                    text.args.size,
                )
            }
        }
    }

    @Test
    fun engineProducedStepsAndNotationStayOpaque() {
        val gradient = CalculusExplanationL10n.multiGradient("(1)", 2, null, null)
        assertEquals(5, gradient.steps.size)
        assertEquals(null, gradient.steps[1])
        assertEquals(null, gradient.steps[2])
        assertNotNull(gradient.steps[3])
        val jacobian = CalculusExplanationL10n.multiJacobian()
        assertEquals(1, jacobian.steps.size)
        assertNull(jacobian.verification)
        assertNull(AdvancedExplanationL10n.functionalNorms("1", "2", "3", "4", "5").verification)
    }

    private fun registrySource(): String {
        val file = File("src/main/java/com/calcsuite/ui/i18n/ExplanationRes.kt")
        return if (file.exists()) file.readText() else File("../app/src/main/java/com/calcsuite/ui/i18n/ExplanationRes.kt").readText()
    }
}
