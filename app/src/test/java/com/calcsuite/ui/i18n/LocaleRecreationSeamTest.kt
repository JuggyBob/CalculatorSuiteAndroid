package com.calcsuite.ui.i18n

import com.calcsuite.data.AppLanguage
import com.calcsuite.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JVM-testable parts of the language/font preference switch. The actual
 * `Activity.recreate()` needs a device, but the persisted tag and the decision
 * to recompose can be pinned at the source seam: language changes persist the
 * normalized tag before recreating, font changes only recompose.
 */
class LocaleRecreationSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun handler(name: String): String {
        val source = File(sourceRoot(), "ui/CalcSuiteApp.kt").readText()
        val start = source.indexOf(name)
        assertTrue("handler not found: $name", start >= 0)
        // Stop at the next callback so the font handler is not accidentally
        // compared against the language handler's recreate() call.
        val next = source.indexOf("onSet", start + name.length)
        val end = if (next >= 0) next else minOf(source.length, start + 400)
        return source.substring(start, end)
    }

    @Test
    fun languageSwitchPersistsTheTagBeforeRecreatingTheActivity() {
        val chunk = handler("onSetLanguage = { tag ->")
        assertTrue("language tag must be persisted", chunk.contains("container.settings.setLanguage(tag)"))
        assertTrue("a language change must recreate the Activity", chunk.contains("recreate()"))
        assertTrue(
            "the new tag must be stored before the Activity is recreated",
            chunk.indexOf("setLanguage(tag)") < chunk.indexOf("recreate()"),
        )
    }

    @Test
    fun fontSwitchRecomposesWithoutRecreatingTheActivity() {
        val chunk = handler("onSetFont = { id ->")
        assertTrue("font id must be persisted", chunk.contains("container.settings.setFont(id)"))
        assertFalse("a font change must not recreate the Activity", chunk.contains("recreate()"))
    }

    @Test
    fun allSevenLanguageTagsSurviveTheNormalizationRoundTrip() {
        for (language in AppLanguage.SUPPORTED) {
            assertEquals(language.tag, AppLanguage.normalize(language.tag))
            assertEquals(language, AppLanguage.fromTag(language.tag))
            assertEquals(language.tag, AppLanguage.fromTag(language.tag).tag)
        }
        assertEquals("en", Settings.DEFAULT.languageTag)
        assertEquals(AppLanguage.ENGLISH, AppLanguage.DEFAULT)
        for (tag in listOf("zh-Hans", "zh-CN", "it-IT", "en-US", " fr ")) {
            val normalized = AppLanguage.normalize(tag)
            assertTrue("$tag should normalize to a supported tag", normalized in AppLanguage.SUPPORTED_TAGS)
            assertEquals(normalized, AppLanguage.normalize(normalized))
        }
    }
}
