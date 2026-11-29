package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.datetime.AgeEngine
import com.calcsuite.engine.datetime.DateMathEngine
import com.calcsuite.engine.datetime.EngineErrorKeysDatetime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale

/**
 * JVM guards for the migrated datetime engine errors.
 *
 * Pure Kotlin: the English resource body is read as text, then [EngineErrorFallback]
 * proves that the template plus the carrier's positional args reproduce the
 * canonical English message byte for byte. No Gradle/device/Compose required.
 */
class EngineErrorDatetimeTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    private fun template(key: String): String {
        val file = File(valuesDir(), "strings_errors_datetime.xml")
        assertTrue("missing strings_errors_datetime.xml", file.isFile)
        return Regex("<string name=\"$key\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .find(file.readText())
            ?.groupValues?.get(1)
            ?.replace("\\\"", "\"")
            ?: error("no English resource for $key")
    }

    private fun check(
        key: String,
        result: CalcResult<*>,
        expectedEnglish: String,
    ): EngineErrorMessage {
        val err = result as CalcResult.Err
        assertEquals("canonical English message", expectedEnglish, err.error.message)
        val carrier = err.error.l10n ?: error("no localization carrier for $key")
        assertEquals(key, carrier.key)
        assertNotNull("key missing from datetime registry", EngineErrorResDatetime.idFor(key))
        assertNotNull("key missing from composite registry", EngineErrorRes.idFor(key))
        val body = template(key)
        assertEquals(
            "placeholder/arg parity for $key",
            ExplanationFormat.indices(body).size,
            carrier.args.size,
        )
        assertEquals(
            "English fallback must reproduce the canonical message for $key",
            err.error.message,
            EngineErrorFallback.resolve(body, carrier.args, err.error.message),
        )
        return carrier
    }

    @Test
    fun datetimeKeysResolveThroughBothRegistriesAndTheEnglishResource() {
        val keys = listOf(
            EngineErrorKeysDatetime.AGE_BIRTH_AFTER_REFERENCE,
            EngineErrorKeysDatetime.AGE_INVALID_CALENDAR_DATE,
            EngineErrorKeysDatetime.AGE_INVALID_TIME_OF_DAY,
            EngineErrorKeysDatetime.DATEMATH_TIME_UNITS_NEED_START,
            EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE,
        )
        for (key in keys) {
            assertTrue("datetime registry missing $key", key in EngineErrorResDatetime.keys)
            assertNotNull("composite registry missing $key", EngineErrorRes.idFor(key))
            assertTrue("bad key name $key", key.startsWith("error_datetime_"))
            assertTrue("empty English resource for $key", template(key).isNotBlank())
        }
        // Static conditions carry no args; the two date/time conditions carry three.
        for (key in listOf(
            EngineErrorKeysDatetime.AGE_BIRTH_AFTER_REFERENCE,
            EngineErrorKeysDatetime.DATEMATH_TIME_UNITS_NEED_START,
            EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE,
        )) {
            assertTrue("$key must be static", ExplanationFormat.indices(template(key)).isEmpty())
        }
        for (key in listOf(
            EngineErrorKeysDatetime.AGE_INVALID_CALENDAR_DATE,
            EngineErrorKeysDatetime.AGE_INVALID_TIME_OF_DAY,
        )) {
            assertEquals(setOf(1, 2, 3), ExplanationFormat.indices(template(key)))
        }
    }

    @Test
    fun ageErrorsKeepExactEnglishAndPositionalArgs() {
        val birthAfter = check(
            EngineErrorKeysDatetime.AGE_BIRTH_AFTER_REFERENCE,
            AgeEngine.compute(LocalDate.of(2024, 5, 15), LocalDate.of(2024, 5, 14)),
            "Birth date must be on or before the reference date",
        )
        assertTrue(birthAfter.args.isEmpty())

        val badDate = check(
            EngineErrorKeysDatetime.AGE_INVALID_CALENDAR_DATE,
            AgeEngine.dateOf(2023, 2, 30),
            "2023-02-30 is not a valid calendar date",
        )
        assertEquals(listOf("2023", "02", "30"), badDate.args)

        val badTime = check(
            EngineErrorKeysDatetime.AGE_INVALID_TIME_OF_DAY,
            AgeEngine.timeOf(24, 5, 7),
            "24:05:07 is not a valid time of day",
        )
        assertEquals(listOf("24", "05", "07"), badTime.args)
    }

    @Test
    fun dateMathErrorsKeepExactEnglishAndPositionalArgs() {
        val timeUnits = check(
            EngineErrorKeysDatetime.DATEMATH_TIME_UNITS_NEED_START,
            DateMathEngine.apply(LocalDate.of(2024, 1, 1), DateMathEngine.Shift(hours = 1)),
            "Hour, minute and second units need a start time",
        )
        assertTrue(timeUnits.args.isEmpty())

        // Both catch sites share one key and the same canonical message.
        val outOfRange = check(
            EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE,
            DateMathEngine.apply(LocalDate.of(2024, 1, 1), DateMathEngine.Shift(years = 1_000_000_000)),
            "The requested shift is out of range",
        )
        assertTrue(outOfRange.args.isEmpty())
        val overflow = check(
            EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE,
            DateMathEngine.apply(LocalDate.of(2024, 1, 1), DateMathEngine.Shift(days = Long.MAX_VALUE)),
            "The requested shift is out of range",
        )
        assertTrue(overflow.args.isEmpty())
    }

    @Test
    fun templatedArgsKeepAsciiDigitsUnderAnyLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            val badDate = check(
                EngineErrorKeysDatetime.AGE_INVALID_CALENDAR_DATE,
                AgeEngine.dateOf(2023, 2, 30),
                "2023-02-30 is not a valid calendar date",
            )
            assertEquals(listOf("2023", "02", "30"), badDate.args)
            val badTime = check(
                EngineErrorKeysDatetime.AGE_INVALID_TIME_OF_DAY,
                AgeEngine.timeOf(24, 0, 0),
                "24:00:00 is not a valid time of day",
            )
            assertEquals(listOf("24", "00", "00"), badTime.args)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
