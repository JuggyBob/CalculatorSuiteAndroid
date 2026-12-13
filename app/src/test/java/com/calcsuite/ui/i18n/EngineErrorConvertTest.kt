package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.convert.CookingEngine
import com.calcsuite.engine.convert.FuelEngine
import com.calcsuite.engine.convert.NumericBaseEngine
import com.calcsuite.engine.convert.RingSizeEngine
import com.calcsuite.engine.convert.RomanEngine
import com.calcsuite.engine.convert.ShoeSizeEngine
import com.calcsuite.engine.convert.TransferEngine
import com.calcsuite.engine.convert.families.FlowTimeEngine
import com.calcsuite.engine.convert.families.TemperatureFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger

/**
 * JVM guards for the convert-category error migration.
 *
 * No Android runtime and no Compose: the registry is a plain key -> id map and
 * the fallback rules are pure helpers. These tests prove three things for every
 * migrated call site: the key resolves through the composite registry, the
 * canonical English message is byte-identical to the pre-migration string, and
 * the English template reproduces that message from exactly the carrier's
 * positional arguments.
 */
class EngineErrorConvertTest {

    private fun resourceBodies(): Map<String, String> {
        val inModule = File("src/main/res/values")
        val dir = if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
        val file = File(dir, "strings_errors_convert.xml")
        assertTrue("missing convert error resources", file.isFile)
        val bodies = mutableMapOf<String, String>()
        for (match in Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())) {
            val key = match.groupValues[1]
            assertTrue("duplicate convert resource $key", !bodies.containsKey(key))
            // Mirror what aapt does to the English template before JVM formatting.
            bodies[key] = match.groupValues[2]
                .replace("\\'", "'")
                .replace("\\\"", "\"")
        }
        return bodies
    }

    /** Every constant in [EngineErrorKeysConvert], found without maintaining a second list. */
    private fun allKeys(): Set<String> =
        EngineErrorKeysConvert::class.java.fields
            .filter { it.type == String::class.java }
            .map { it.get(null) as String }
            .toSet()

    @Test
    fun everyConvertKeyResolvesAndHasAnEnglishResource() {
        val bodies = resourceBodies()
        val keys = allKeys()
        assertTrue("no convert keys found", keys.isNotEmpty())
        for (key in keys) {
            assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
            assertNotNull("no English resource for $key", bodies[key])
            assertNotNull("not owned by convert registry", EngineErrorResConvert.idFor(key))
        }
        assertEquals("registry/resource parity", keys, bodies.keys.toSet())
    }

    /** Assert key resolution, exact English, template/arg parity and round-trip. */
    private fun assertMigrated(
        result: CalcResult<*>,
        key: String,
        expectedEnglish: String,
    ) {
        val error = (result as? CalcResult.Err)?.error
        assertNotNull("expected an Err for $key", error)
        error!!
        assertEquals("canonical English for $key", expectedEnglish, error.message)
        val carrier = error.l10n
        assertNotNull("no carrier for $key", carrier)
        carrier!!
        assertEquals("carrier key", key, carrier.key)
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))

        val template = resourceBodies()[key]
        assertNotNull("no English template for $key", template)
        assertEquals("placeholder/arg parity for $key", ExplanationFormat.indices(template!!).size, carrier.args.size)
        assertEquals(
            "English template must reproduce the canonical message for $key",
            error.message,
            EngineErrorFallback.resolve(template, carrier.args, error.message),
        )
    }

    private fun ns(text: String): BigInteger = BigInteger(text)

    @Test
    fun cookingAndSharedUnitErrorsKeepExactEnglish() {
        assertMigrated(
            CookingEngine.convert(BigDecimal.ONE, "missing", "mL"),
            EngineErrorKeysConvert.CONVERT_UNIT_UNKNOWN_SOURCE,
            "Unknown source unit",
        )
        assertMigrated(
            CookingEngine.convert(BigDecimal.ONE, "mL", "missing"),
            EngineErrorKeysConvert.CONVERT_UNIT_UNKNOWN_TARGET,
            "Unknown target unit",
        )
        assertMigrated(
            CookingEngine.convert(BigDecimal.ONE, "mL", "g"),
            EngineErrorKeysConvert.CONVERT_COOKING_CROSS_DIMENSION,
            "Converting between volume and mass requires an ingredient density",
        )
        assertMigrated(
            CookingEngine.convertWithDensity(BigDecimal.ONE, "mL", "g", BigDecimal.ZERO),
            EngineErrorKeysConvert.CONVERT_COOKING_DENSITY_NOT_POSITIVE,
            "Density must be greater than zero",
        )
        // Batch I (from batch-F-slice12): the negative-amount refusal now
        // carries its own key on both the plain and density paths.
        assertMigrated(
            CookingEngine.convert(BigDecimal("-1"), "mL", "L"),
            EngineErrorKeysConvert.CONVERT_COOKING_AMOUNT_NEGATIVE,
            "Amount must not be negative",
        )
        assertMigrated(
            CookingEngine.convertWithDensity(BigDecimal("-1"), "cup_us", "g", BigDecimal.ONE),
            EngineErrorKeysConvert.CONVERT_COOKING_AMOUNT_NEGATIVE,
            "Amount must not be negative",
        )
    }

    @Test
    fun fuelErrorsKeepExactEnglish() {
        assertMigrated(
            FuelEngine.convert(BigDecimal.ZERO, "l_100km", "mpg_us"),
            EngineErrorKeysConvert.CONVERT_FUEL_ZERO_L_PER_100KM,
            "Zero consumption cannot be converted; 0 L/100 km would mean no fuel is ever needed",
        )
        assertMigrated(
            FuelEngine.convert(BigDecimal.ZERO, "km_l", "mpg_us"),
            EngineErrorKeysConvert.CONVERT_FUEL_ZERO_INFINITE_DISTANCE,
            "Zero consumption cannot be converted; it implies infinite distance per unit fuel",
        )
        assertMigrated(
            FuelEngine.convert(BigDecimal("-1"), "km_l", "mpg_us"),
            EngineErrorKeysConvert.CONVERT_FUEL_CONSUMPTION_NOT_POSITIVE,
            "Consumption must be greater than zero",
        )
        assertMigrated(
            FuelEngine.tripFuel(BigDecimal.ONE, BigDecimal.ONE, "missing", BigDecimal.ONE),
            EngineErrorKeysConvert.CONVERT_FUEL_UNKNOWN_CONSUMPTION_UNIT,
            "Unknown consumption unit",
        )
        assertMigrated(
            FuelEngine.tripFuel(BigDecimal.ZERO, BigDecimal.ONE, "km_l", BigDecimal.ONE),
            EngineErrorKeysConvert.CONVERT_FUEL_DISTANCE_NOT_POSITIVE,
            "Distance must be greater than zero",
        )
        assertMigrated(
            FuelEngine.tripFuel(BigDecimal.ONE, BigDecimal.ONE, "km_l", BigDecimal("-1")),
            EngineErrorKeysConvert.CONVERT_FUEL_PRICE_NEGATIVE,
            "Price must not be negative",
        )
    }

    @Test
    fun numericBaseErrorsKeepExactEnglishAndArgParity() {
        assertMigrated(
            NumericBaseEngine.parse("10", 1),
            EngineErrorKeysConvert.CONVERT_BASE_OUT_OF_RANGE,
            "Base must be between 2 and 36",
        )
        assertMigrated(
            NumericBaseEngine.parse("1".repeat(NumericBaseEngine.MAX_INPUT_LENGTH + 1), 2),
            EngineErrorKeysConvert.CONVERT_BASE_INPUT_TOO_LONG,
            "Input is too long (at most 4096 characters)",
        )
        assertMigrated(
            NumericBaseEngine.parse("   ", 10),
            EngineErrorKeysConvert.CONVERT_BASE_EMPTY,
            "Enter a value in base 10",
        )
        assertMigrated(
            NumericBaseEngine.parse("g", 16),
            EngineErrorKeysConvert.CONVERT_BASE_INVALID_DIGIT,
            "Character 'g' is not a valid digit in base 16 (valid digits: 0–9 and a–f)",
        )
        assertMigrated(
            NumericBaseEngine.toFixedWidth(ns("1"), 12),
            EngineErrorKeysConvert.CONVERT_BASE_FIXED_WIDTH,
            "Fixed width must be 8, 16, 32 or 64 bits",
        )
        assertMigrated(
            NumericBaseEngine.toFixedWidth(ns("200"), 8, signed = true),
            EngineErrorKeysConvert.CONVERT_BASE_SIGNED_OVERFLOW,
            "200 does not fit in a signed 8-bit value (range -128 to 127)",
        )
        assertMigrated(
            NumericBaseEngine.toFixedWidth(ns("-1"), 8, signed = false),
            EngineErrorKeysConvert.CONVERT_BASE_UNSIGNED_NEGATIVE,
            "-1 is negative and cannot be an unsigned 8-bit value (range 0 to 255)",
        )
        assertMigrated(
            NumericBaseEngine.toFixedWidth(ns("256"), 8, signed = false),
            EngineErrorKeysConvert.CONVERT_BASE_UNSIGNED_OVERFLOW,
            "256 does not fit in an unsigned 8-bit value (range 0 to 255)",
        )
        assertMigrated(
            NumericBaseEngine.fromTwosComplement("-1", 2, 8),
            EngineErrorKeysConvert.CONVERT_BASE_TWOS_NEGATIVE,
            "Two's complement input is a bit pattern; remove the minus sign",
        )
        // The propagated parse Err must keep its carrier, not just its English text.
        assertMigrated(
            NumericBaseEngine.fromTwosComplement("2", 2, 8),
            EngineErrorKeysConvert.CONVERT_BASE_INVALID_DIGIT,
            "Character '2' is not a valid digit in base 2 (valid digits: 0–1)",
        )
        assertMigrated(
            NumericBaseEngine.fromTwosComplement("111111111", 2, 8),
            EngineErrorKeysConvert.CONVERT_BASE_TWOS_OVERFLOW,
            "511 does not fit in 8 bits (maximum 255)",
        )
    }

    @Test
    fun romanErrorsKeepExactEnglishAndArgParity() {
        assertMigrated(
            RomanEngine.toRoman(-1),
            EngineErrorKeysConvert.CONVERT_ROMAN_NEGATIVE,
            "Roman numerals cannot represent negative numbers",
        )
        assertMigrated(
            RomanEngine.toRoman(0),
            EngineErrorKeysConvert.CONVERT_ROMAN_ZERO,
            "Roman numerals have no symbol for zero",
        )
        assertMigrated(
            RomanEngine.toRoman(4000),
            EngineErrorKeysConvert.CONVERT_ROMAN_TOO_LARGE,
            "Roman numerals are limited to 3999 (MMMCMXCIX)",
        )
        assertMigrated(
            RomanEngine.parse("   "),
            EngineErrorKeysConvert.CONVERT_ROMAN_EMPTY,
            "Enter a Roman numeral",
        )
        assertMigrated(
            RomanEngine.parse("M".repeat(RomanEngine.MAX_INPUT_LENGTH + 1)),
            EngineErrorKeysConvert.CONVERT_ROMAN_INPUT_TOO_LONG,
            "A Roman numeral is at most 64 characters",
        )
        assertMigrated(
            RomanEngine.parse("A"),
            EngineErrorKeysConvert.CONVERT_ROMAN_INVALID_SYMBOL,
            "'A' is not a Roman numeral symbol (I, V, X, L, C, D, M)",
        )
        assertMigrated(
            RomanEngine.parse("MMMM"),
            EngineErrorKeysConvert.CONVERT_ROMAN_NONSTANDARD_ABOVE_MAX,
            "MMMM is not standard Roman notation and 4000 is above the maximum 3999 " +
                "(largest standard numeral: MMMCMXCIX)",
        )
        assertMigrated(
            RomanEngine.parse("IIII"),
            EngineErrorKeysConvert.CONVERT_ROMAN_NONSTANDARD_CANONICAL,
            "IIII is not standard Roman notation; 4 is written IV",
        )
    }

    @Test
    fun ringAndShoeErrorsKeepExactEnglishAndArgParity() {
        assertMigrated(
            RingSizeEngine.convert(RingSizeEngine.SYSTEM_CIRCUMFERENCE, "abc"),
            EngineErrorKeysConvert.CONVERT_RING_MEASUREMENT_REQUIRED,
            "Enter a measurement in millimetres",
        )
        assertMigrated(
            RingSizeEngine.convert(RingSizeEngine.SYSTEM_CIRCUMFERENCE, "0"),
            EngineErrorKeysConvert.CONVERT_RING_MEASUREMENT_NOT_POSITIVE,
            "Measurement must be greater than zero",
        )
        assertMigrated(
            RingSizeEngine.convert(RingSizeEngine.SYSTEM_US, "abc"),
            EngineErrorKeysConvert.CONVERT_RING_SIZE_REQUIRED,
            "Enter a US size",
        )
        assertMigrated(
            RingSizeEngine.convert(RingSizeEngine.SYSTEM_US, "0"),
            EngineErrorKeysConvert.CONVERT_RING_SIZE_NOT_POSITIVE,
            "Size must be greater than zero",
        )
        assertMigrated(
            RingSizeEngine.convert(RingSizeEngine.SYSTEM_UK, "Q"),
            EngineErrorKeysConvert.CONVERT_RING_UK_NOT_LISTED,
            "'Q' is not a UK ring size in this chart (F to Z+1)",
        )
        assertMigrated(
            RingSizeEngine.convert("banana", "7"),
            EngineErrorKeysConvert.CONVERT_RING_UNKNOWN_SYSTEM,
            "Unknown ring size system",
        )

        assertMigrated(
            ShoeSizeEngine.convert(ShoeSizeEngine.Audience.MEN, "moon", "42"),
            EngineErrorKeysConvert.CONVERT_SHOE_UNKNOWN_SYSTEM,
            "Unknown shoe size system",
        )
        assertMigrated(
            ShoeSizeEngine.convert(ShoeSizeEngine.Audience.MEN, "eu", "big"),
            EngineErrorKeysConvert.CONVERT_SHOE_SIZE_REQUIRED,
            "Enter a men shoe size",
        )
        assertMigrated(
            ShoeSizeEngine.convert(ShoeSizeEngine.Audience.MEN, "eu", "-5"),
            EngineErrorKeysConvert.CONVERT_SHOE_SIZE_NEGATIVE,
            "Size must not be negative",
        )
        assertMigrated(
            ShoeSizeEngine.convert(ShoeSizeEngine.Audience.MEN, "eu", "99"),
            EngineErrorKeysConvert.CONVERT_SHOE_SIZE_NOT_LISTED,
            "EU 99 is not a listed men size; nearest sizes: EU 48 (310 mm) and EU 47 (305 mm)",
        )
        assertMigrated(
            ShoeSizeEngine.byFootLength(ShoeSizeEngine.Audience.MEN, BigDecimal.ZERO),
            EngineErrorKeysConvert.CONVERT_SHOE_FOOT_LENGTH_NOT_POSITIVE,
            "Foot length must be greater than zero",
        )
        assertMigrated(
            ShoeSizeEngine.byFootLength(ShoeSizeEngine.Audience.MEN, BigDecimal("1000")),
            EngineErrorKeysConvert.CONVERT_SHOE_FOOT_LENGTH_OUTSIDE_RANGE,
            "1000 mm is far outside the men range (240–310 mm); check the audience or the measurement",
        )
    }

    @Test
    fun transferErrorsKeepExactEnglish() {
        assertMigrated(
            TransferEngine.convert(BigDecimal("-1"), "MB_s", "Mbit_s"),
            EngineErrorKeysConvert.CONVERT_TRANSFER_RATE_NEGATIVE,
            "Transfer rate must not be negative",
        )
        assertMigrated(
            TransferEngine.sizeInBytes(BigDecimal("-1"), "MB"),
            EngineErrorKeysConvert.CONVERT_TRANSFER_FILE_SIZE_NEGATIVE,
            "File size must not be negative",
        )
        assertMigrated(
            TransferEngine.sizeInBytes(BigDecimal.ONE, "wobble"),
            EngineErrorKeysConvert.CONVERT_TRANSFER_UNKNOWN_FILE_SIZE_UNIT,
            "Unknown file size unit",
        )
        assertMigrated(
            TransferEngine.transferTime(BigDecimal.ONE, BigDecimal.ZERO),
            EngineErrorKeysConvert.CONVERT_TRANSFER_RATE_NOT_POSITIVE,
            "Transfer rate must be greater than zero",
        )
        assertMigrated(
            TransferEngine.transferTime(BigDecimal.ONE, "MB", BigDecimal.ONE, "wobble"),
            EngineErrorKeysConvert.CONVERT_TRANSFER_UNKNOWN_RATE_UNIT,
            "Unknown rate unit",
        )
        assertMigrated(
            TransferEngine.requiredRate(BigDecimal.ONE, BigDecimal.ZERO),
            EngineErrorKeysConvert.CONVERT_TRANSFER_DURATION_NOT_POSITIVE,
            "Duration must be greater than zero",
        )
        assertMigrated(
            TransferEngine.sizeFor(BigDecimal.ONE, BigDecimal("-1")),
            EngineErrorKeysConvert.CONVERT_TRANSFER_DURATION_NEGATIVE,
            "Duration must not be negative",
        )
        // The two-arg transferTime forwards the sizeInBytes Err, including its carrier.
        assertMigrated(
            TransferEngine.transferTime(BigDecimal("-1"), "MB", BigDecimal.ONE, "Mbit_s"),
            EngineErrorKeysConvert.CONVERT_TRANSFER_FILE_SIZE_NEGATIVE,
            "File size must not be negative",
        )
    }

    @Test
    fun linearFamilyFlowAndTemperatureErrorsKeepExactEnglish() {
        assertMigrated(
            FlowTimeEngine.volumeFrom(BigDecimal.ONE, "missing", BigDecimal.ONE),
            EngineErrorKeysConvert.CONVERT_FLOW_UNKNOWN_FLOW_UNIT,
            "Unknown flow unit",
        )
        assertMigrated(
            FlowTimeEngine.volumeFrom(BigDecimal.ONE, "L_s", BigDecimal("-1")),
            EngineErrorKeysConvert.CONVERT_FLOW_TIME_NEGATIVE,
            "Time must not be negative",
        )
        assertMigrated(
            FlowTimeEngine.volumeFrom(BigDecimal("-1"), "L_s", BigDecimal.ONE),
            EngineErrorKeysConvert.CONVERT_FLOW_RATE_NEGATIVE,
            "Flow rate must not be negative",
        )
        assertMigrated(
            FlowTimeEngine.timeFor(BigDecimal.ONE, "missing", BigDecimal.ONE, "L_s"),
            EngineErrorKeysConvert.CONVERT_FLOW_UNKNOWN_VOLUME_UNIT,
            "Unknown volume unit",
        )
        assertMigrated(
            FlowTimeEngine.timeFor(BigDecimal("-1"), "L", BigDecimal.ONE, "L_s"),
            EngineErrorKeysConvert.CONVERT_FLOW_VOLUME_NEGATIVE,
            "Volume must not be negative",
        )
        assertMigrated(
            FlowTimeEngine.timeFor(BigDecimal.ONE, "L", BigDecimal.ZERO, "L_s"),
            EngineErrorKeysConvert.CONVERT_FLOW_RATE_NOT_POSITIVE,
            "Flow rate must be greater than zero",
        )
        val belowAbsoluteZero = TemperatureFamily.convert(
            BigDecimal("-300"),
            TemperatureFamily.requireUnit("C"),
            TemperatureFamily.requireUnit("C"),
        )
        assertMigrated(
            belowAbsoluteZero,
            EngineErrorKeysConvert.CONVERT_TEMPERATURE_BELOW_ABSOLUTE_ZERO,
            "Temperature cannot be below absolute zero (-273.15 °C / 0 K)",
        )
    }
}
