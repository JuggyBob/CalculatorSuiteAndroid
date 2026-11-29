package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-Kotlin contract of the language registry used by the locale override. */
class AppLanguageTest {

    @Test fun thereAreExactlySevenSupportedLanguages() {
        assertEquals(7, AppLanguage.SUPPORTED.size)
        assertEquals(
            listOf("en", "it", "fr", "de", "zh", "ja", "ru"),
            AppLanguage.SUPPORTED.map { it.tag },
        )
        assertEquals(AppLanguage.SUPPORTED.map { it.tag }, AppLanguage.SUPPORTED_TAGS)
        assertEquals(AppLanguage.entries.toList(), AppLanguage.SUPPORTED)
    }

    @Test fun everyLanguageHasItsTagNativeNameAndFlag() {
        val expected = listOf(
            Triple("en", "English", "🇬🇧"),
            Triple("it", "Italiano", "🇮🇹"),
            Triple("fr", "Français", "🇫🇷"),
            Triple("de", "Deutsch", "🇩🇪"),
            Triple("zh", "中文", "🇨🇳"),
            Triple("ja", "日本語", "🇯🇵"),
            Triple("ru", "Русский", "🇷🇺"),
        )
        assertEquals(expected.size, AppLanguage.SUPPORTED.size)
        AppLanguage.SUPPORTED.forEachIndexed { index, language ->
            val (tag, name, flag) = expected[index]
            assertEquals(tag, language.tag)
            assertEquals(name, language.displayName)
            assertEquals(flag, language.flag)
        }
    }

    @Test fun theDefaultLanguageIsEnglish() {
        assertEquals("en", AppLanguage.DEFAULT.tag)
        assertEquals(AppLanguage.ENGLISH, AppLanguage.DEFAULT)
        assertEquals("en", Settings.DEFAULT.languageTag)
    }

    @Test fun unknownAndBlankTagsFallBackToEnglish() {
        for (tag in listOf(null, "", "  ", "xx", "not-a-language", "ENGLISH")) {
            assertEquals("$tag should fall back", AppLanguage.DEFAULT, AppLanguage.fromTag(tag))
            assertEquals("$tag should normalize to en", "en", AppLanguage.normalize(tag))
        }
    }

    @Test fun regionalAndScriptTagsNormalizeToTheirSupportedLanguage() {
        assertEquals("zh", AppLanguage.normalize("zh-Hans"))
        assertEquals("zh", AppLanguage.normalize("zh-CN"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-Hans"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-CN"))
        assertEquals("it", AppLanguage.normalize("it-IT"))
        assertEquals(AppLanguage.ITALIAN, AppLanguage.fromTag("it-IT"))
        assertEquals("en", AppLanguage.normalize(" en-US "))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-US"))
    }

    @Test fun normalizeIsIdempotent() {
        for (tag in AppLanguage.SUPPORTED_TAGS + listOf("zh-Hans", "zh-CN", "it-IT", "", "xx")) {
            val once = AppLanguage.normalize(tag)
            assertEquals("normalize($tag) twice", once, AppLanguage.normalize(once))
            assertTrue("normalize($tag) must be supported", once in AppLanguage.SUPPORTED_TAGS)
            assertEquals(once, AppLanguage.fromTag(tag).tag)
        }
    }
}
