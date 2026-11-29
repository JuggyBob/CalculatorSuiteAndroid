package com.calcsuite.engine.electrical

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.ui.i18n.EngineErrorFallback
import com.calcsuite.ui.i18n.EngineErrorRes
import com.calcsuite.ui.i18n.ExplanationFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.util.Locale

/**
 * Pure JVM guards for the migrated electrical engine errors.
 *
 * Every English message stays byte-identical; the carrier is additive. This
 * test checks key registration, the English resource template, exact English,
 * and placeholder/argument parity for every migrated call site.
 */
class ElectricalEngineErrorL10nTest {

    private fun dec(value: String) = BigDecimal(value)

    private fun component(
        id: String,
        kind: ComponentKind,
        resistance: String? = null,
        voltage: String? = null,
        current: String? = null,
    ) = CircuitComponent(
        id = id,
        kind = kind,
        label = id,
        resistance = resistance?.let(::dec),
        voltage = voltage?.let(::dec),
        current = current?.let(::dec),
    )

    private fun wire(id: String, from: String, fromIndex: Int, to: String, toIndex: Int) =
        CircuitWire(id, TerminalRef(from, fromIndex), TerminalRef(to, toIndex))

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    private fun resourceBodies(file: File = File(valuesDir(), "strings_errors_electrical.xml")): Map<String, String> {
        assertTrue("missing electrical error resources", file.isFile)
        val bodies = mutableMapOf<String, String>()
        for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())) {
            val key = match.groupValues[1]
            assertTrue("duplicate resource $key", !bodies.containsKey(key))
            bodies[key] = match.groupValues[2].replace("\\\"", "\"")
        }
        return bodies
    }

    private fun assertCarrierParts(
        message: String?,
        carrier: EngineErrorMessage?,
        english: String,
        key: String,
        args: List<Any>,
    ) {
        assertEquals("English must stay byte-identical", english, message)
        val actual = carrier ?: throw AssertionError("missing carrier for $key")
        assertEquals(key, actual.key)
        assertEquals(args, actual.args)
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
        val template = resourceBodies()[key] ?: throw AssertionError("no English template for $key")
        assertEquals(
            "placeholder/argument parity for $key",
            ExplanationFormat.indices(template).size,
            actual.args.size,
        )
        assertEquals(
            "English fallback for $key",
            english,
            EngineErrorFallback.resolve(template, actual.args, message),
        )
    }

    private fun assertCarrier(
        result: CalcResult<*>,
        english: String,
        key: String,
        args: List<Any> = emptyList(),
    ) {
        val error = (result as CalcResult.Err).error
        assertCarrierParts(error.message, error.l10n, english, key, args)
    }

    private fun assertAssessment(
        assessment: CircuitAssessment,
        english: String,
        key: String,
        args: List<Any> = emptyList(),
    ) = assertCarrierParts(assessment.message, assessment.messageL10n, english, key, args)

    private val allKeys = listOf(
        EngineErrorKeysElectrical.EXTRAS_VALUE_NEGATIVE,
        EngineErrorKeysElectrical.EXTRAS_BANDS_MIN_THREE,
        EngineErrorKeysElectrical.EXTRAS_BANDS_FIRST_TWO_DIGITS,
        EngineErrorKeysElectrical.EXTRAS_BANDS_THIRD_MULTIPLIER,
        EngineErrorKeysElectrical.EXTRAS_RESISTANCE_POSITIVE,
        EngineErrorKeysElectrical.EXTRAS_BANDS_MULTIPLIER_UNAVAILABLE,
        EngineErrorKeysElectrical.EXTRAS_CAPACITANCE_POSITIVE,
        EngineErrorKeysElectrical.EXTRAS_VOLTAGE_NEGATIVE,
        EngineErrorKeysElectrical.EXTRAS_BOTH_VALUES_POSITIVE,
        EngineErrorKeysElectrical.EXTRAS_TIMECONSTANT_KIND,
        EngineErrorKeysElectrical.EXTRAS_AC_FREQUENCY_POSITIVE,
        EngineErrorKeysElectrical.EXTRAS_AC_INDUCTANCE_NEGATIVE,
        EngineErrorKeysElectrical.CALCULATORS_ADD_RESISTOR,
        EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE,
        EngineErrorKeysElectrical.CALCULATORS_SERIES_RESISTANCE_POSITIVE,
        EngineErrorKeysElectrical.CALCULATORS_ADD_PARALLEL_RESISTOR,
        EngineErrorKeysElectrical.CALCULATORS_BOTH_RESISTANCES_POSITIVE,
        EngineErrorKeysElectrical.CALCULATORS_FINITE_NUMBERS,
        EngineErrorKeysElectrical.CALCULATORS_NETWORK_RESISTANCE_POSITIVE,
        EngineErrorKeysElectrical.CIRCUIT_PARTS_LIMIT,
        EngineErrorKeysElectrical.CIRCUIT_WIRES_LIMIT,
        EngineErrorKeysElectrical.CIRCUIT_NEEDS_GROUND,
        EngineErrorKeysElectrical.CIRCUIT_RESISTANCE_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_VOLTAGE_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_CURRENT_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_SHORT_CIRCUITED,
        EngineErrorKeysElectrical.CIRCUIT_NOTHING_TO_SOLVE,
        EngineErrorKeysElectrical.CIRCUIT_UNSOLVABLE,
        EngineErrorKeysElectrical.CIRCUIT_CAPACITANCE_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_INDUCTANCE_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_IDEAL_SHORT_INCONSISTENT,
        EngineErrorKeysElectrical.CIRCUIT_NUMERIC_OVERFLOW,
        EngineErrorKeysElectrical.CIRCUIT_INTEGRITY_INVALID,
        EngineErrorKeysElectrical.COMPONENT_CAPACITANCE_POSITIVE,
        EngineErrorKeysElectrical.COMPONENT_INDUCTANCE_POSITIVE,
        EngineErrorKeysElectrical.COMPONENT_POWER_RATING_FINITE,
        EngineErrorKeysElectrical.COMPONENT_POWER_RATING_NONNEGATIVE,
        EngineErrorKeysElectrical.CIRCUIT_COMPONENT_ID_REQUIRED,
        EngineErrorKeysElectrical.CIRCUIT_WIRE_ID_REQUIRED,
        EngineErrorKeysElectrical.CIRCUIT_DUPLICATE_ID,
        EngineErrorKeysElectrical.CIRCUIT_NON_FINITE_POSITION,
        EngineErrorKeysElectrical.CIRCUIT_NON_FINITE_ROTATION,
        EngineErrorKeysElectrical.CIRCUIT_ROTATION_OUT_OF_RANGE,
        EngineErrorKeysElectrical.CIRCUIT_SAME_ENDPOINT,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_POINT_LIMIT,
        EngineErrorKeysElectrical.CIRCUIT_TOTAL_ROUTE_POINT_LIMIT,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_TOO_SHORT,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_NON_FINITE,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_DUPLICATE_POINT,
        EngineErrorKeysElectrical.CIRCUIT_MANUAL_ROUTE_NOT_ORTHOGONAL,
        EngineErrorKeysElectrical.VALIDATOR_CIRCUIT_EMPTY,
        EngineErrorKeysElectrical.VALIDATOR_WIRE_BROKEN,
        EngineErrorKeysElectrical.VALIDATOR_DANGLING,
        EngineErrorKeysElectrical.VALIDATOR_NO_GROUND,
        EngineErrorKeysElectrical.VALIDATOR_NO_RESISTANCE,
        EngineErrorKeysElectrical.VALIDATOR_NO_VOLTAGE,
        EngineErrorKeysElectrical.VALIDATOR_NO_CURRENT,
        EngineErrorKeysElectrical.VALIDATOR_NO_CAPACITANCE,
        EngineErrorKeysElectrical.VALIDATOR_NO_INDUCTANCE,
        EngineErrorKeysElectrical.VALIDATOR_AMMETER_SERIES,
        EngineErrorKeysElectrical.VALIDATOR_VOLTMETER_PARALLEL,
    )

    private val phaseThreeKeys = listOf(
        EngineErrorKeysElectrical.CIRCUIT_CAPACITANCE_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_INDUCTANCE_NUMBER,
        EngineErrorKeysElectrical.CIRCUIT_IDEAL_SHORT_INCONSISTENT,
        EngineErrorKeysElectrical.CIRCUIT_NUMERIC_OVERFLOW,
        EngineErrorKeysElectrical.CIRCUIT_INTEGRITY_INVALID,
        EngineErrorKeysElectrical.COMPONENT_CAPACITANCE_POSITIVE,
        EngineErrorKeysElectrical.COMPONENT_INDUCTANCE_POSITIVE,
        EngineErrorKeysElectrical.COMPONENT_POWER_RATING_FINITE,
        EngineErrorKeysElectrical.COMPONENT_POWER_RATING_NONNEGATIVE,
        EngineErrorKeysElectrical.CIRCUIT_COMPONENT_ID_REQUIRED,
        EngineErrorKeysElectrical.CIRCUIT_WIRE_ID_REQUIRED,
        EngineErrorKeysElectrical.CIRCUIT_DUPLICATE_ID,
        EngineErrorKeysElectrical.CIRCUIT_NON_FINITE_POSITION,
        EngineErrorKeysElectrical.CIRCUIT_NON_FINITE_ROTATION,
        EngineErrorKeysElectrical.CIRCUIT_ROTATION_OUT_OF_RANGE,
        EngineErrorKeysElectrical.CIRCUIT_SAME_ENDPOINT,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_POINT_LIMIT,
        EngineErrorKeysElectrical.CIRCUIT_TOTAL_ROUTE_POINT_LIMIT,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_TOO_SHORT,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_NON_FINITE,
        EngineErrorKeysElectrical.CIRCUIT_ROUTE_DUPLICATE_POINT,
        EngineErrorKeysElectrical.CIRCUIT_MANUAL_ROUTE_NOT_ORTHOGONAL,
        EngineErrorKeysElectrical.VALIDATOR_NO_CAPACITANCE,
        EngineErrorKeysElectrical.VALIDATOR_NO_INDUCTANCE,
        EngineErrorKeysElectrical.VALIDATOR_AMMETER_SERIES,
        EngineErrorKeysElectrical.VALIDATOR_VOLTMETER_PARALLEL,
    )

    /**
     * The phase-3 electrical error keys are fully localized, so their value no
     * longer has to be the English text. Every locale must still carry each
     * key with a real, non-empty value and the same positional placeholders as
     * the canonical English template, and that value must actually format.
     */
    @Test
    fun phaseThreeKeysAreTranslatedWithCorrectPlaceholdersInEveryLocale() {
        val english = resourceBodies()
        for (locale in listOf("de", "fr", "it", "ja", "ru", "zh")) {
            val file = File(valuesDir().parentFile, "values-$locale/strings_errors_electrical.xml")
            assertTrue("missing $locale error resources", file.isFile)
            val localized = resourceBodies(file)
            for (key in phaseThreeKeys) {
                val canonical = english[key] ?: throw AssertionError("no English template for $key")
                val value = localized[key] ?: throw AssertionError("$locale is missing $key")
                assertTrue("$locale value for $key must not be blank", value.isNotBlank())

                val expected = ExplanationFormat.indices(canonical)
                assertEquals(
                    "English placeholders must be contiguous in $key",
                    (1..expected.size).toSet(),
                    expected,
                )
                assertEquals(
                    "$locale placeholder parity for $key",
                    expected,
                    ExplanationFormat.indices(value),
                )
                val args = (1..expected.size).map { "v$it" }
                assertNotNull(
                    "$locale template $key must format",
                    ExplanationFormat.format(value, args, Locale.ROOT),
                )
            }
        }
    }

    @Test
    fun everyElectricalKeyResolvesAndFormatsItsEnglishTemplate() {
        val bodies = resourceBodies()
        assertEquals("all electrical keys are in the category resource file", allKeys.toSet(), bodies.keys)
        for (key in allKeys) {
            assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
            assertTrue("malformed key $key", key.startsWith("error_electrical_"))
            val template = bodies[key]!!
            val indexes = ExplanationFormat.indices(template)
            assertEquals("placeholders must be contiguous in $key", (1..indexes.size).toSet(), indexes)
            if (indexes.isEmpty()) {
                assertEquals("static $key", template, ExplanationFormat.format(template, emptyList()))
            } else {
                val args = (1..indexes.size).map { "v$it" }
                assertNotNull("template $key must format", ExplanationFormat.format(template, args))
            }
        }
    }

    @Test
    fun extrasErrorsKeepExactEnglishAndCarriers() {
        assertCarrier(
            ElectricalExtras.convert(
                dec("-1"), ElectricalUnits.Unit.VOLTAGE, "none",
                ElectricalUnits.Unit.VOLTAGE, "none",
            ),
            "The value cannot be negative.",
            EngineErrorKeysElectrical.EXTRAS_VALUE_NEGATIVE,
        )
        assertCarrier(
            ElectricalExtras.fromBands(emptyList()),
            "A resistor needs at least three bands.",
            EngineErrorKeysElectrical.EXTRAS_BANDS_MIN_THREE,
        )
        assertCarrier(
            ElectricalExtras.fromBands(
                listOf(
                    ElectricalExtras.multiplierBands[0],
                    ElectricalExtras.multiplierBands[1],
                    ElectricalExtras.multiplierBands[2],
                ),
            ),
            "The first two bands must be the digits.",
            EngineErrorKeysElectrical.EXTRAS_BANDS_FIRST_TWO_DIGITS,
        )
        assertCarrier(
            ElectricalExtras.fromBands(
                listOf(
                    ElectricalExtras.digitBands[0],
                    ElectricalExtras.digitBands[1],
                    ElectricalExtras.digitBands[2],
                ),
            ),
            "The third band is the multiplier.",
            EngineErrorKeysElectrical.EXTRAS_BANDS_THIRD_MULTIPLIER,
        )
        assertCarrier(
            ElectricalExtras.toBands(dec("0")),
            "The resistance must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_RESISTANCE_POSITIVE,
        )
        assertCarrier(
            ElectricalExtras.toBands(dec("1E30")),
            "That value needs a multiplier the standard bands do not have.",
            EngineErrorKeysElectrical.EXTRAS_BANDS_MULTIPLIER_UNAVAILABLE,
        )
        assertCarrier(
            ElectricalExtras.capacitor(dec("0"), dec("12"), null),
            "The capacitance must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_CAPACITANCE_POSITIVE,
        )
        assertCarrier(
            ElectricalExtras.capacitor(dec("1"), dec("-1"), null),
            "The voltage cannot be negative.",
            EngineErrorKeysElectrical.EXTRAS_VOLTAGE_NEGATIVE,
        )
        assertCarrier(
            ElectricalExtras.capacitor(dec("1"), dec("12"), dec("0")),
            "The resistance must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_RESISTANCE_POSITIVE,
        )
        assertCarrier(
            ElectricalExtras.timeConstant("capacitor", dec("0"), dec("1")),
            "Both values must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_BOTH_VALUES_POSITIVE,
        )
        assertCarrier(
            ElectricalExtras.timeConstant("resistor", dec("1000"), dec("1")),
            "The kind of circuit must be RC or RL.",
            EngineErrorKeysElectrical.EXTRAS_TIMECONSTANT_KIND,
        )
        assertCarrier(
            ElectricalExtras.ac(dec("0"), dec("230"), dec("100"), null, null),
            "The frequency must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_AC_FREQUENCY_POSITIVE,
        )
        assertCarrier(
            ElectricalExtras.ac(dec("50"), dec("-1"), dec("100"), null, null),
            "The voltage cannot be negative.",
            EngineErrorKeysElectrical.EXTRAS_VOLTAGE_NEGATIVE,
        )
        assertCarrier(
            ElectricalExtras.ac(dec("50"), dec("230"), dec("0"), null, null),
            "The resistance must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_RESISTANCE_POSITIVE,
        )
        assertCarrier(
            ElectricalExtras.ac(dec("50"), dec("230"), dec("100"), dec("-1"), null),
            "The inductance cannot be negative.",
            EngineErrorKeysElectrical.EXTRAS_AC_INDUCTANCE_NEGATIVE,
        )
        assertCarrier(
            ElectricalExtras.ac(dec("50"), dec("230"), dec("100"), null, dec("0")),
            "The capacitance must be greater than zero.",
            EngineErrorKeysElectrical.EXTRAS_CAPACITANCE_POSITIVE,
        )
    }

    @Test
    fun calculatorErrorsKeepExactEnglishAndCarriers() {
        assertCarrier(
            ElectricalCalculators.series(emptyList(), dec("12")),
            "Add at least one resistor.",
            EngineErrorKeysElectrical.CALCULATORS_ADD_RESISTOR,
        )
        assertCarrier(
            ElectricalCalculators.series(listOf("R1" to dec("0")), dec("12")),
            "The resistance of R1 must be greater than zero.",
            EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE,
            listOf("R1"),
        )
        assertCarrier(
            ElectricalCalculators.parallel(emptyList(), dec("12")),
            "Add at least one resistor.",
            EngineErrorKeysElectrical.CALCULATORS_ADD_RESISTOR,
        )
        assertCarrier(
            ElectricalCalculators.parallel(listOf("R2" to dec("0")), dec("12")),
            "The resistance of R2 must be greater than zero.",
            EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE,
            listOf("R2"),
        )
        assertCarrier(
            ElectricalCalculators.mixed("R1", dec("0"), listOf("R2" to dec("100")), dec("12")),
            "The series resistance must be greater than zero.",
            EngineErrorKeysElectrical.CALCULATORS_SERIES_RESISTANCE_POSITIVE,
        )
        assertCarrier(
            ElectricalCalculators.mixed("R1", dec("100"), emptyList(), dec("12")),
            "Add at least one resistor to the parallel part.",
            EngineErrorKeysElectrical.CALCULATORS_ADD_PARALLEL_RESISTOR,
        )
        assertCarrier(
            ElectricalCalculators.mixed("R1", dec("100"), listOf("R3" to dec("0")), dec("12")),
            "The resistance of R3 must be greater than zero.",
            EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE,
            listOf("R3"),
        )
        assertCarrier(
            ElectricalCalculators.voltageDivider(dec("0"), dec("100"), dec("12")),
            "Both resistances must be greater than zero.",
            EngineErrorKeysElectrical.CALCULATORS_BOTH_RESISTANCES_POSITIVE,
        )
        assertCarrier(
            ElectricalCalculators.currentDivider(dec("0"), dec("100"), dec("1")),
            "Both resistances must be greater than zero.",
            EngineErrorKeysElectrical.CALCULATORS_BOTH_RESISTANCES_POSITIVE,
        )
        assertCarrier(
            ElectricalCalculators.currentDivider(dec("1E400"), dec("100"), dec("1")),
            "The values must be finite numbers.",
            EngineErrorKeysElectrical.CALCULATORS_FINITE_NUMBERS,
        )
        assertCarrier(
            ElectricalCalculators.currentDivider(dec("1E-400"), dec("100"), dec("1")),
            "The values must be finite numbers.",
            EngineErrorKeysElectrical.CALCULATORS_FINITE_NUMBERS,
        )
        assertCarrier(
            ElectricalCalculators.network(ResistorNetwork.Resistor("R1", dec("0")), dec("12")),
            "Every part needs a resistance greater than zero.",
            EngineErrorKeysElectrical.CALCULATORS_NETWORK_RESISTANCE_POSITIVE,
        )
    }

    @Test
    fun solverErrorsKeepExactEnglishAndCarriers() {
        assertCarrier(
            DcSolver.solve(Circuit(components = (0..DcSolver.MAX_COMPONENTS).map {
                component("R$it", ComponentKind.RESISTOR)
            })),
            "This circuit has more than 200 parts. Break it into smaller circuits.",
            EngineErrorKeysElectrical.CIRCUIT_PARTS_LIMIT,
            listOf("200"),
        )
        assertCarrier(
            DcSolver.solve(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                        component("R1", ComponentKind.RESISTOR, resistance = "100"),
                    ),
                    wires = listOf(
                        wire("w1", "V1", 0, "R1", 0),
                        wire("w2", "R1", 1, "V1", 1),
                    ),
                ),
            ),
            "The circuit needs a ground. Add one so that the voltages have a reference.",
            EngineErrorKeysElectrical.CIRCUIT_NEEDS_GROUND,
        )
        assertCarrier(
            DcSolver.solve(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                        component("R1", ComponentKind.RESISTOR, resistance = "0"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "V1", 0, "R1", 0),
                        wire("w2", "R1", 1, "V1", 1),
                        wire("w3", "V1", 1, "GND", 0),
                    ),
                ),
            ),
            "The resistance of R1 must be a positive number.",
            EngineErrorKeysElectrical.CIRCUIT_RESISTANCE_NUMBER,
            listOf("R1"),
        )
        assertCarrier(
            DcSolver.solve(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE),
                        component("R1", ComponentKind.RESISTOR, resistance = "100"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "V1", 0, "R1", 0),
                        wire("w2", "R1", 1, "V1", 1),
                        wire("w3", "V1", 1, "GND", 0),
                    ),
                ),
            ),
            "The voltage of V1 must be a number.",
            EngineErrorKeysElectrical.CIRCUIT_VOLTAGE_NUMBER,
            listOf("V1"),
        )
        assertCarrier(
            DcSolver.solve(
                Circuit(
                    components = listOf(
                        component("I1", ComponentKind.CURRENT_SOURCE),
                        component("R1", ComponentKind.RESISTOR, resistance = "100"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "I1", 0, "R1", 0),
                        wire("w2", "R1", 1, "I1", 1),
                        wire("w3", "I1", 1, "GND", 0),
                    ),
                ),
            ),
            "The current of I1 must be a number.",
            EngineErrorKeysElectrical.CIRCUIT_CURRENT_NUMBER,
            listOf("I1"),
        )
        assertCarrier(
            DcSolver.solve(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "V1", 0, "V1", 1),
                        wire("w2", "V1", 1, "GND", 0),
                    ),
                ),
            ),
            "V1 is short-circuited: its two ends are joined by a wire, so it cannot hold 12 V.",
            EngineErrorKeysElectrical.CIRCUIT_SHORT_CIRCUITED,
            listOf("V1", "12"),
        )
        assertCarrier(
            DcSolver.solve(Circuit(components = listOf(component("GND", ComponentKind.GROUND)))),
            "The circuit has nothing to solve. Add a source and a part to work out.",
            EngineErrorKeysElectrical.CIRCUIT_NOTHING_TO_SOLVE,
        )
        assertCarrier(
            DcSolver.solve(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                        component("R1", ComponentKind.RESISTOR, resistance = "100"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(wire("w1", "V1", 0, "R1", 0)),
                ),
            ),
            "The circuit cannot be solved as it stands. The most usual reasons are " +
                "that part of it is not joined to the ground, or that two sources " +
                "fight each other.",
            EngineErrorKeysElectrical.CIRCUIT_UNSOLVABLE,
        )
    }

    @Test
    fun validatorMessagesKeepExactEnglishAndCarriers() {
        assertAssessment(
            CircuitValidator.assess(Circuit()),
            "The circuit is empty.",
            EngineErrorKeysElectrical.VALIDATOR_CIRCUIT_EMPTY,
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(component("R1", ComponentKind.RESISTOR, resistance = "100")),
                    wires = listOf(wire("w1", "R1", 0, "R9", 0)),
                ),
            ),
            "A wire does not end on a terminal.",
            EngineErrorKeysElectrical.VALIDATOR_WIRE_BROKEN,
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(components = listOf(component("R7", ComponentKind.RESISTOR, resistance = "100"))),
            ),
            "R7 is not joined to anything on one side.",
            EngineErrorKeysElectrical.VALIDATOR_DANGLING,
            listOf("R7"),
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12")),
                    wires = listOf(wire("w1", "V1", 0, "V1", 1)),
                ),
            ),
            "The circuit has no ground.",
            EngineErrorKeysElectrical.VALIDATOR_NO_GROUND,
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(
                        component("R1", ComponentKind.RESISTOR),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "R1", 0, "R1", 1),
                        wire("w2", "R1", 0, "GND", 0),
                    ),
                ),
            ),
            "R1 has no resistance yet.",
            EngineErrorKeysElectrical.VALIDATOR_NO_RESISTANCE,
            listOf("R1"),
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(
                        component("R1", ComponentKind.RESISTOR, resistance = "0"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "R1", 0, "R1", 1),
                        wire("w2", "R1", 0, "GND", 0),
                    ),
                ),
            ),
            "The resistance of R1 must be greater than zero.",
            EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE,
            listOf("R1"),
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "V1", 0, "V1", 1),
                        wire("w2", "V1", 0, "GND", 0),
                    ),
                ),
            ),
            "V1 has no voltage yet.",
            EngineErrorKeysElectrical.VALIDATOR_NO_VOLTAGE,
            listOf("V1"),
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(
                        component("I1", ComponentKind.CURRENT_SOURCE),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "I1", 0, "I1", 1),
                        wire("w2", "I1", 0, "GND", 0),
                    ),
                ),
            ),
            "I1 has no current yet.",
            EngineErrorKeysElectrical.VALIDATOR_NO_CURRENT,
            listOf("I1"),
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(components = (0..DcSolver.MAX_COMPONENTS).map {
                    component("R$it", ComponentKind.RESISTOR)
                }),
            ),
            "This circuit has more than 200 parts. Break it into smaller circuits.",
            EngineErrorKeysElectrical.CIRCUIT_PARTS_LIMIT,
            listOf("200"),
        )
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(component("R1", ComponentKind.RESISTOR, resistance = "100")),
                    wires = (0..CircuitCodec.MAX_WIRES).map { wire("w$it", "R1", 0, "R1", 1) },
                ),
            ),
            "This circuit has more than 800 wires. Break it into smaller circuits.",
            EngineErrorKeysElectrical.CIRCUIT_WIRES_LIMIT,
            listOf("800"),
        )
        // The solver's carrier travels with its English message into the assessment.
        assertAssessment(
            CircuitValidator.assess(
                Circuit(
                    components = listOf(
                        component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                        component("V2", ComponentKind.VOLTAGE_SOURCE, voltage = "5"),
                        component("GND", ComponentKind.GROUND),
                    ),
                    wires = listOf(
                        wire("w1", "V1", 0, "V2", 0),
                        wire("w2", "V1", 1, "V2", 1),
                        wire("w3", "V1", 1, "GND", 0),
                    ),
                ),
            ),
            "The circuit cannot be solved as it stands. The most usual reasons are " +
                "that part of it is not joined to the ground, or that two sources " +
                "fight each other.",
            EngineErrorKeysElectrical.CIRCUIT_UNSOLVABLE,
        )
    }

    @Test
    fun phaseThreeErrorsKeepExactEnglishAndCarriers() {
        val capacitor = CircuitExamples.byId("capacitor-dc")!!.circuit
        val missingCapacitor = capacitor.copy(
            components = capacitor.components.map {
                if (it.id == "C1") it.copy(capacitance = null) else it
            },
        )
        assertCarrier(
            DcSolver.solve(missingCapacitor),
            "The capacitance of C1 must be a positive number.",
            EngineErrorKeysElectrical.CIRCUIT_CAPACITANCE_NUMBER,
            listOf("C1"),
        )
        assertAssessment(
            CircuitValidator.assess(missingCapacitor),
            "C1 has no capacitance yet.",
            EngineErrorKeysElectrical.VALIDATOR_NO_CAPACITANCE,
            listOf("C1"),
        )

        val inductor = CircuitExamples.byId("inductor-dc")!!.circuit
        val zeroInductor = inductor.copy(
            components = inductor.components.map {
                if (it.id == "L1") it.copy(inductance = BigDecimal.ZERO) else it
            },
        )
        assertAssessment(
            CircuitValidator.assess(zeroInductor),
            "The inductance of L1 must be greater than zero.",
            EngineErrorKeysElectrical.COMPONENT_INDUCTANCE_POSITIVE,
            listOf("L1"),
        )

        val shorted = Circuit(
            components = listOf(
                component("V1", ComponentKind.VOLTAGE_SOURCE, voltage = "12"),
                CircuitComponent("A1", ComponentKind.AMMETER, "A1"),
                component("GND", ComponentKind.GROUND),
            ),
            wires = listOf(
                wire("w1", "V1", 0, "A1", 0),
                wire("w2", "V1", 0, "A1", 1),
                wire("w3", "V1", 1, "GND", 0),
            ),
        )
        assertCarrier(
            DcSolver.solve(shorted),
            "A1 has both terminals in the same node, so its ideal-short branch current is undefined.",
            EngineErrorKeysElectrical.CIRCUIT_IDEAL_SHORT_INCONSISTENT,
            listOf("A1"),
        )

        val duplicate = Circuit(
            components = listOf(
                component("R1", ComponentKind.RESISTOR, resistance = "100"),
                component("R1", ComponentKind.RESISTOR, resistance = "200"),
            ),
        )
        assertAssessment(
            CircuitValidator.assess(duplicate),
            "The id R1 is used more than once.",
            EngineErrorKeysElectrical.CIRCUIT_DUPLICATE_ID,
            listOf("R1"),
        )

        val badRoute = CircuitExamples.byId("battery")!!.circuit.let { original ->
            original.copy(
                wires = original.wires.map { wire ->
                    if (wire.id == "w1") {
                        wire.copy(
                            route = WireRoute(
                                WireRouteMode.AUTO,
                                listOf(CircuitPoint(Double.NaN, 0.0), CircuitPoint(1.0, 0.0)),
                            ),
                        )
                    } else {
                        wire
                    }
                },
            )
        }
        assertAssessment(
            CircuitValidator.assess(badRoute),
            "Route point 0 is not finite.",
            EngineErrorKeysElectrical.CIRCUIT_ROUTE_NON_FINITE,
            listOf("0"),
        )

        val meters = CircuitExamples.byId("meters-lamp")!!.circuit
        val badRating = meters.copy(
            components = meters.components.map {
                if (it.id == "LMP1") it.copy(powerRating = dec("-1")) else it
            },
        )
        assertAssessment(
            CircuitValidator.assess(badRating),
            "The power rating of LMP1 cannot be negative.",
            EngineErrorKeysElectrical.COMPONENT_POWER_RATING_NONNEGATIVE,
            listOf("LMP1"),
        )

        val shuntedMeter = meters.copy(
            components = meters.components + component("R2", ComponentKind.RESISTOR, resistance = "240"),
            wires = meters.wires + listOf(
                wire("w7", "LMP1", 1, "R2", 0),
                wire("w8", "R2", 1, "V1", 1),
            ),
        )
        assertAssessment(
            CircuitValidator.assess(shuntedMeter),
            "A1 is wired in parallel. An ammeter must be connected in series.",
            EngineErrorKeysElectrical.VALIDATOR_AMMETER_SERIES,
            listOf("A1"),
        )
    }

    @Test
    fun electricalCarrierFallsBackToEnglishWhenKeyOrArgsAreWrong() {
        val template = resourceBodies()[EngineErrorKeysElectrical.COMPONENT_RESISTANCE_POSITIVE]!!
        val english = "The resistance of R1 must be greater than zero."
        assertEquals(english, EngineErrorFallback.resolve(template, emptyList(), english))
        assertNull(EngineErrorRes.idFor("error_electrical_does_not_exist"))
        assertEquals(
            english,
            EngineErrorFallback.resolve(null as EngineErrorMessage?, template, english),
        )
    }
}
