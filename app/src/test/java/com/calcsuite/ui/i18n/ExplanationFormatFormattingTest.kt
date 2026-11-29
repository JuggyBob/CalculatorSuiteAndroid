package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/**
 * Numeric formatting of explanation templates. Engine notation must keep ASCII
 * digits regardless of the device locale: the locale-injected [ExplanationFormat.format]
 * overload makes that guarantee directly testable while the Compose-facing
 * overload still delegates to the device locale.
 */
class ExplanationFormatFormattingTest {

    @Test
    fun numericArgsFormatWithAsciiDigitsUnderRootAndUs() {
        for (locale in listOf(Locale.ROOT, Locale.US)) {
            assertEquals("200", ExplanationFormat.format("%1\$d", listOf(200), locale))
            assertEquals(
                "2.5 and 200",
                ExplanationFormat.format("%1\$s and %2\$d", listOf("2.5", 200), locale),
            )
            assertEquals(
                "200 then 2.5",
                ExplanationFormat.format("%2\$d then %1\$s", listOf("2.5", 200), locale),
            )
        }
    }

    @Test
    fun numericArgsStayAsciiEvenWhenTheDeviceLocaleUsesOtherNumerals() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            assertEquals("200", ExplanationFormat.format("%1\$d", listOf(200), Locale.ROOT))
            assertEquals(
                "200 payments",
                ExplanationFormat.format("%1\$d payments", listOf(200), Locale.ROOT),
            )
            // Callers that must use the device-locale overload can still pin
            // ASCII by passing an already-stringified engine value.
            assertEquals(
                "200 payments",
                EngineErrorFallback.resolve("%1\$s payments", listOf("200"), "English"),
            )
        } finally {
            Locale.setDefault(previous)
        }
        assertEquals("en default restored", previous, Locale.getDefault())
    }

    @Test
    fun argumentValidationIsIndependentOfLocale() {
        for (locale in listOf(Locale.ROOT, Locale("ar", "EG"))) {
            assertEquals("no args", ExplanationFormat.format("no args", emptyList(), locale))
            assertNull(ExplanationFormat.format("no args", listOf("x"), locale))
            assertNull(ExplanationFormat.format("%1\$s", emptyList(), locale))
            assertNull(ExplanationFormat.format("%1\$s", listOf("a", "b"), locale))
            assertNull(ExplanationFormat.format("%1\$s %2\$s", listOf("a"), locale))
            assertNull(ExplanationFormat.format("%1\$q", listOf("a"), locale))
        }
    }

    @Test
    fun theDefaultOverloadAgreesWithTheExplicitLocaleOverload() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals(
                ExplanationFormat.format("%1\$d items", listOf(3), Locale.getDefault()),
                ExplanationFormat.format("%1\$d items", listOf(3)),
            )
        } finally {
            Locale.setDefault(previous)
        }
    }
}
