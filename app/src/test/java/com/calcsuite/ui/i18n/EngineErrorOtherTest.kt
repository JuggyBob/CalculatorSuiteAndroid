package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.other.DistanceUnit
import com.calcsuite.engine.other.EngineErrorKeysOther
import com.calcsuite.engine.other.FuelUnit
import com.calcsuite.engine.other.MileageEngine
import com.calcsuite.engine.other.OhmsLawEngine
import com.calcsuite.engine.other.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * JVM guards for the `other` / mileage engine-error migration.
 *
 * No Android runtime or Compose is involved: key resolution is checked against
 * the composite [EngineErrorRes], and the canonical English is checked both as
 * the engine's byte-exact `CalcError.message` and as the result of formatting
 * the English resource template with the carrier's positional args.
 */
class EngineErrorOtherTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    private fun otherTemplates(): Map<String, String> {
        val file = File(valuesDir(), "strings_errors_other.xml")
        assertTrue("missing strings_errors_other.xml", file.isFile)
        return Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .associate { it.groupValues[1] to it.groupValues[2].replace("\\\"", "\"") }
    }

    /** Key -> canonical English template, mirroring the resource file exactly. */
    private fun canonicalEnglish(): Map<String, String> = linkedMapOf(
        EngineErrorKeysOther.MILEAGE_TRIP_DISTANCE_NOT_POSITIVE to
            "Trip distance must be greater than zero",
        EngineErrorKeysOther.MILEAGE_FUEL_USED_NOT_POSITIVE to
            "Fuel used must be greater than zero",
        EngineErrorKeysOther.MILEAGE_PRICE_NEGATIVE to
            "Price must not be negative",
        EngineErrorKeysOther.MILEAGE_ODOMETER_NEGATIVE to
            "Odometer readings must not be negative",
        EngineErrorKeysOther.MILEAGE_END_ODOMETER_LESS_THAN_START to
            "End odometer must not be less than the start odometer",

        EngineErrorKeysOther.OHMS_QUANTITY_NEGATIVE to "%1\$s cannot be negative",
        EngineErrorKeysOther.OHMS_PROVIDE_TWO_QUANTITIES to
            "Provide exactly two of voltage, current, resistance or power",
        EngineErrorKeysOther.OHMS_VALUES_NOT_COMBINABLE to
            "The supplied values cannot be combined",
        EngineErrorKeysOther.OHMS_PROVIDED_VALUE_MISMATCH to
            "Provided %1\$s (%2\$s %3\$s) does not match the value implied by " +
                "%4\$s and %5\$s (%6\$s %7\$s)",
        EngineErrorKeysOther.OHMS_ZERO_VOLTAGE_ZERO_CURRENT_UNDETERMINED to
            "Zero voltage with zero current leaves resistance and power undetermined",
        EngineErrorKeysOther.OHMS_ZERO_CURRENT_NONZERO_VOLTAGE_INFINITE_RESISTANCE to
            "Zero current with a non-zero voltage implies infinite resistance, " +
                "which is outside this ideal model",
        EngineErrorKeysOther.OHMS_ZERO_VOLTAGE_ZERO_RESISTANCE_UNDETERMINED to
            "Zero voltage with zero resistance leaves current and power undetermined",
        EngineErrorKeysOther.OHMS_ZERO_RESISTANCE_NONZERO_VOLTAGE_NOT_PHYSICAL to
            "Zero resistance with a non-zero voltage is not a physical ideal-circuit solution",
        EngineErrorKeysOther.OHMS_ZERO_VOLTAGE_ZERO_POWER_UNDETERMINED to
            "Zero voltage with zero power leaves current and resistance undetermined",
        EngineErrorKeysOther.OHMS_NONZERO_POWER_ZERO_VOLTAGE_NOT_PHYSICAL to
            "Non-zero power with zero voltage is not a physical ideal-circuit solution",
        EngineErrorKeysOther.OHMS_ZERO_POWER_NONZERO_VOLTAGE_INFINITE_RESISTANCE to
            "Zero power with a non-zero voltage implies infinite resistance, " +
                "which is outside this ideal model",
        EngineErrorKeysOther.OHMS_ZERO_CURRENT_ZERO_POWER_UNDETERMINED to
            "Zero current with zero power leaves voltage and resistance undetermined",
        EngineErrorKeysOther.OHMS_NONZERO_POWER_ZERO_CURRENT_NOT_PHYSICAL to
            "Non-zero power with zero current is not a physical ideal-circuit solution",
        EngineErrorKeysOther.OHMS_ZERO_POWER_ZERO_RESISTANCE_UNDETERMINED to
            "Zero power with zero resistance leaves voltage and current undetermined",
        EngineErrorKeysOther.OHMS_NONZERO_POWER_ZERO_RESISTANCE_NOT_PHYSICAL to
            "Non-zero power with zero resistance is not a physical ideal-circuit solution",
    )

    @Test
    fun everyOtherKeyResolvesAndHasTheExactCanonicalTemplate() {
        val templates = otherTemplates()
        val canonical = canonicalEnglish()
        assertEquals("other key/resource parity", canonical.keys, templates.keys)
        for ((key, english) in canonical) {
            assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
            assertEquals("canonical English template for $key", english, templates[key])
        }
    }

    private fun assertCarrier(err: CalcResult.Err, key: String, expectedArgs: Int) {
        val carrier = checkNotNull(err.error.l10n) {
            "missing localization carrier: ${err.error.message}"
        }
        assertEquals(key, carrier.key)
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(carrier.key))
        val template = otherTemplates()[carrier.key]
            ?: throw AssertionError("missing English template for $key")
        assertEquals("arg count for $key", expectedArgs, carrier.args.size)
        assertEquals(
            "placeholder/arg parity for $key",
            ExplanationFormat.indices(template).size,
            carrier.args.size,
        )
        assertEquals(
            "English must be reproduced by the template for $key",
            err.error.message,
            EngineErrorFallback.resolve(template, carrier.args, err.error.message),
        )
    }

    @Test
    fun mileageErrorsKeepExactEnglishAndCarrierParity() {
        val zero = BigDecimal.ZERO
        val one = BigDecimal.ONE

        val distance = MileageEngine.compute(zero, DistanceUnit.KILOMETRES, one, FuelUnit.LITRES)
            as CalcResult.Err
        assertEquals("Trip distance must be greater than zero", distance.error.message)
        assertCarrier(distance, EngineErrorKeysOther.MILEAGE_TRIP_DISTANCE_NOT_POSITIVE, 0)

        val fuel = MileageEngine.compute(one, DistanceUnit.KILOMETRES, zero, FuelUnit.LITRES)
            as CalcResult.Err
        assertEquals("Fuel used must be greater than zero", fuel.error.message)
        assertCarrier(fuel, EngineErrorKeysOther.MILEAGE_FUEL_USED_NOT_POSITIVE, 0)

        val price = MileageEngine.compute(
            one, DistanceUnit.KILOMETRES, one, FuelUnit.LITRES, BigDecimal("-1"),
        ) as CalcResult.Err
        assertEquals("Price must not be negative", price.error.message)
        assertCarrier(price, EngineErrorKeysOther.MILEAGE_PRICE_NEGATIVE, 0)

        val odometer = MileageEngine.fromOdometer(
            BigDecimal("-1"), one, DistanceUnit.KILOMETRES, one, FuelUnit.LITRES,
        ) as CalcResult.Err
        assertEquals("Odometer readings must not be negative", odometer.error.message)
        assertCarrier(odometer, EngineErrorKeysOther.MILEAGE_ODOMETER_NEGATIVE, 0)

        val reversed = MileageEngine.fromOdometer(
            one, zero, DistanceUnit.KILOMETRES, one, FuelUnit.LITRES,
        ) as CalcResult.Err
        assertEquals("End odometer must not be less than the start odometer", reversed.error.message)
        assertCarrier(reversed, EngineErrorKeysOther.MILEAGE_END_ODOMETER_LESS_THAN_START, 0)

        // Same condition reached from the odometer path reuses the same key.
        val noTrip = MileageEngine.fromOdometer(
            one, one, DistanceUnit.KILOMETRES, one, FuelUnit.LITRES,
        ) as CalcResult.Err
        assertEquals("Trip distance must be greater than zero", noTrip.error.message)
        assertCarrier(noTrip, EngineErrorKeysOther.MILEAGE_TRIP_DISTANCE_NOT_POSITIVE, 0)
    }

    @Test
    fun ohmsErrorsKeepExactEnglishAndCarrierParity() {
        val zero = BigDecimal.ZERO
        val one = BigDecimal.ONE

        val negative = OhmsLawEngine.solve(
            linkedMapOf(Quantity.VOLTAGE to BigDecimal("-1"), Quantity.CURRENT to one),
        ) as CalcResult.Err
        assertEquals("Voltage cannot be negative", negative.error.message)
        assertEquals(listOf<Any>("Voltage"), negative.error.l10n!!.args)
        assertCarrier(negative, EngineErrorKeysOther.OHMS_QUANTITY_NEGATIVE, 1)

        val insufficient = OhmsLawEngine.solve(mapOf(Quantity.VOLTAGE to one)) as CalcResult.Err
        assertEquals(
            "Provide exactly two of voltage, current, resistance or power",
            insufficient.error.message,
        )
        assertCarrier(insufficient, EngineErrorKeysOther.OHMS_PROVIDE_TWO_QUANTITIES, 0)

        fun assertStatic(
            result: CalcResult<*>,
            message: String,
            key: String,
        ) {
            val err = result as CalcResult.Err
            assertEquals(message, err.error.message)
            assertCarrier(err, key, 0)
        }

        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to zero, Quantity.CURRENT to zero),
            ),
            "Zero voltage with zero current leaves resistance and power undetermined",
            EngineErrorKeysOther.OHMS_ZERO_VOLTAGE_ZERO_CURRENT_UNDETERMINED,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to one, Quantity.CURRENT to zero),
            ),
            "Zero current with a non-zero voltage implies infinite resistance, " +
                "which is outside this ideal model",
            EngineErrorKeysOther.OHMS_ZERO_CURRENT_NONZERO_VOLTAGE_INFINITE_RESISTANCE,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to zero, Quantity.RESISTANCE to zero),
            ),
            "Zero voltage with zero resistance leaves current and power undetermined",
            EngineErrorKeysOther.OHMS_ZERO_VOLTAGE_ZERO_RESISTANCE_UNDETERMINED,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to one, Quantity.RESISTANCE to zero),
            ),
            "Zero resistance with a non-zero voltage is not a physical ideal-circuit solution",
            EngineErrorKeysOther.OHMS_ZERO_RESISTANCE_NONZERO_VOLTAGE_NOT_PHYSICAL,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to zero, Quantity.POWER to zero),
            ),
            "Zero voltage with zero power leaves current and resistance undetermined",
            EngineErrorKeysOther.OHMS_ZERO_VOLTAGE_ZERO_POWER_UNDETERMINED,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to zero, Quantity.POWER to one),
            ),
            "Non-zero power with zero voltage is not a physical ideal-circuit solution",
            EngineErrorKeysOther.OHMS_NONZERO_POWER_ZERO_VOLTAGE_NOT_PHYSICAL,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.VOLTAGE to one, Quantity.POWER to zero),
            ),
            "Zero power with a non-zero voltage implies infinite resistance, " +
                "which is outside this ideal model",
            EngineErrorKeysOther.OHMS_ZERO_POWER_NONZERO_VOLTAGE_INFINITE_RESISTANCE,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.CURRENT to zero, Quantity.POWER to zero),
            ),
            "Zero current with zero power leaves voltage and resistance undetermined",
            EngineErrorKeysOther.OHMS_ZERO_CURRENT_ZERO_POWER_UNDETERMINED,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.CURRENT to zero, Quantity.POWER to one),
            ),
            "Non-zero power with zero current is not a physical ideal-circuit solution",
            EngineErrorKeysOther.OHMS_NONZERO_POWER_ZERO_CURRENT_NOT_PHYSICAL,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.RESISTANCE to zero, Quantity.POWER to zero),
            ),
            "Zero power with zero resistance leaves voltage and current undetermined",
            EngineErrorKeysOther.OHMS_ZERO_POWER_ZERO_RESISTANCE_UNDETERMINED,
        )
        assertStatic(
            OhmsLawEngine.solve(
                linkedMapOf(Quantity.RESISTANCE to zero, Quantity.POWER to one),
            ),
            "Non-zero power with zero resistance is not a physical ideal-circuit solution",
            EngineErrorKeysOther.OHMS_NONZERO_POWER_ZERO_RESISTANCE_NOT_PHYSICAL,
        )

        // Templated: numbers and unit symbols stay positional notation args.
        val mismatch = OhmsLawEngine.solve(
            linkedMapOf(
                Quantity.VOLTAGE to BigDecimal("10"),
                Quantity.CURRENT to BigDecimal("2"),
                Quantity.RESISTANCE to BigDecimal("99"),
            ),
        ) as CalcResult.Err
        assertEquals(
            "Provided resistance (99 R) does not match the value implied by " +
                "voltage and current (5 R)",
            mismatch.error.message,
        )
        assertEquals(
            listOf<Any>("resistance", "99", "R", "voltage", "current", "5", "R"),
            mismatch.error.l10n!!.args,
        )
        assertCarrier(mismatch, EngineErrorKeysOther.OHMS_PROVIDED_VALUE_MISMATCH, 7)
    }
}
