package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure JVM parity audit over the real Android resource XML of all seven
 * directories (`values` plus de/fr/it/ja/ru/zh), with no Android runtime and
 * no Gradle. This is the automated twin of
 * `.artifacts/orchestrator/scripts/audit_parity.py`: it covers the whole
 * 5,022-key corpus rather than the English-only subsets checked by
 * [ExplanationKeyParityTest] and [EngineErrorKeyParityTest].
 *
 * Every check is deliberately a hard assertion: a missing key, an extra key,
 * a changed placeholder, an illegal plural quantity, a bare `%` with no
 * `formatted="false"`/`%%`, or a vacuously empty corpus fails the test.
 */
class LocaleParityTest {

    private data class Entry(
        val name: String,
        val kind: String,
        val where: String,
        val translatable: Boolean,
        val formatted: Boolean,
        /** (quantity, text) — quantity is "" for strings and string arrays. */
        val items: List<Pair<String, String>>,
    )

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun valuesDir(locale: String?): File =
        File(resRoot(), if (locale == null) "values" else "values-$locale")

    private val element = Regex(
        "<(string|plurals|string-array)\\b([^>]*)>(.*?)</\\1>",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val itemElement = Regex("<item\\b([^>]*)>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
    private val nameAttribute = Regex("\\bname=\"([^\"]+)\"")
    private val quantityAttribute = Regex("\\bquantity=\"([^\"]+)\"")
    private val comment = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val xmlTag = Regex("<[^>]+>")
    private val placeholder = Regex("%(?:(\\d+)\\$)?([sd])")
    private val indexed = Regex("%\\d+\\$")

    /** Mirror the small subset of aapt escaping that matters for parity. */
    private fun decode(body: String): String = body
        .replace("\\'", "'")
        .replace("\\\"", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun textOf(raw: String): String = decode(xmlTag.replace(comment.replace(raw, ""), ""))

    private fun parse(locale: String?): Map<String, Entry> {
        val dir = valuesDir(locale)
        assertTrue("missing resource directory ${dir.path}", dir.isDirectory)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }?.sortedBy { it.name }
        assertTrue("no XML resources in ${dir.path}", !files.isNullOrEmpty())
        val result = linkedMapOf<String, Entry>()
        for (file in files!!) {
            for (match in element.findAll(file.readText())) {
                val kind = match.groupValues[1]
                val attrs = match.groupValues[2]
                val name = nameAttribute.find(attrs)?.groupValues?.get(1)
                    ?: error("resource without a name in ${file.name}")
                assertTrue("duplicate resource $name in ${file.name}", !result.containsKey(name))
                val trans = !attrs.contains("translatable=\"false\"")
                val formatted = attrs.contains("formatted=\"false\"")
                val where = "values${locale?.let { "-$it" } ?: ""}/${file.name}"
                val body = match.groupValues[3]
                val items = if (kind == "string") {
                    listOf("" to textOf(body))
                } else {
                    itemElement.findAll(body).map { item ->
                        val quantity = quantityAttribute.find(item.groupValues[1])?.groupValues?.get(1) ?: ""
                        quantity to textOf(item.groupValues[2])
                    }.toList()
                }
                result[name] = Entry(name, kind, where, trans, formatted, items)
            }
        }
        return result
    }

    /** Ordered multiset of (index-or-bare, conversion) pairs. */
    private fun signature(body: String): List<Pair<String, String>> =
        placeholder.findAll(body)
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()
            .sortedWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })

    private fun signatureSet(entry: Entry): Set<List<Pair<String, String>>> =
        entry.items.map { signature(it.second) }.toSet()

    private fun english(): Map<String, Entry> = parse(null)

    private fun transNames(entries: Map<String, Entry>): Set<String> =
        entries.values.filter { it.translatable }.map { it.name }.toSet()

    @Test
    fun englishCorpusIsNotEmptyAndAboveTheVacuousPassFloor() {
        val eng = english()
        // The audited baseline is 5,022 keys; the floor guards against a
        // broken resource path that parses zero keys and "passes" everything.
        assertTrue(
            "translatable keys below the 5,000 floor: ${transNames(eng).size}",
            transNames(eng).size >= MIN_TRANSLATABLE,
        )
        assertTrue(
            "expected at least the 61 non-translatable keys",
            eng.values.count { !it.translatable } >= 61,
        )
        assertTrue("expected the 46 quantity-label plurals", eng.values.count { it.kind == "plurals" } >= 46)
    }

    @Test
    fun everyLocaleDirectoryHasTheExpectedResourceFiles() {
        val englishFiles = valuesDir(null).listFiles { f -> f.isFile && f.name.endsWith(".xml") }
            ?.map { it.name }?.toSet().orEmpty()
        assertTrue("English resource files missing", englishFiles.size >= 40)
        // These three are default-only: app_name plus the base error mesh and theme.
        val defaultOnly = setOf("strings.xml", "strings_errors.xml", "themes.xml")
        for (locale in LOCALES) {
            val files = valuesDir(locale).listFiles { f -> f.isFile && f.name.endsWith(".xml") }
                ?.map { it.name }?.toSet().orEmpty()
            assertEquals("values-$locale file set", englishFiles - defaultOnly, files)
        }
    }

    @Test
    fun everyLocaleHasExactlyTheEnglishTranslatableKeys() {
        val eng = english()
        val expected = transNames(eng)
        for (locale in LOCALES) {
            val loc = parse(locale)
            val actual = transNames(loc)
            val missing = (expected - actual).sorted()
            val extra = (actual - expected).sorted()
            assertTrue(
                "values-$locale missing ${missing.size} keys: ${missing.take(12)}",
                missing.isEmpty(),
            )
            assertTrue(
                "values-$locale has ${extra.size} extra keys: ${extra.take(12)}",
                extra.isEmpty(),
            )
            val unknown = (loc.keys - eng.keys).sorted()
            assertTrue("values-$locale unknown keys: ${unknown.take(12)}", unknown.isEmpty())
            val nonTranslatable = loc.values.filter { !it.translatable }.map { it.name }.sorted()
            assertTrue(
                "values-$locale non-translatable keys: ${nonTranslatable.take(12)}",
                nonTranslatable.isEmpty(),
            )
        }
    }

    @Test
    fun formattedAndTranslatableFlagsMatchTheEnglishCorpus() {
        val eng = english()
        val englishFormatted = eng.values.filter { it.formatted }.map { it.name }.toSet()
        assertTrue("expected the six literal-% fixes to be locked", englishFormatted.isNotEmpty())
        for (locale in LOCALES) {
            val loc = parse(locale)
            assertEquals(
                "values-$locale formatted=false set",
                englishFormatted,
                loc.values.filter { it.formatted }.map { it.name }.toSet(),
            )
        }
    }

    @Test
    fun placeholdersHaveIdenticalIndexAndTypeSignaturesInEveryLocale() {
        val eng = english()
        val problems = mutableListOf<String>()
        for (locale in LOCALES) {
            val loc = parse(locale)
            val shared = transNames(eng).intersect(transNames(loc)).sorted()
            for (name in shared) {
                val a = eng.getValue(name)
                val b = loc.getValue(name)
                if (a.kind != b.kind) {
                    problems += "$locale/$name kind ${a.kind} vs ${b.kind}"
                    continue
                }
                if (a.kind == "plurals") {
                    if (signatureSet(a) != signatureSet(b)) {
                        problems += "$locale/$name signatures ${signatureSet(a)} vs ${signatureSet(b)}"
                    }
                    val sharedQuantities = a.items.map { it.first }.toSet()
                        .intersect(b.items.map { it.first }.toSet())
                    for (q in sharedQuantities) {
                        val pa = a.items.filter { it.first == q }.map { signature(it.second) }
                        val pb = b.items.filter { it.first == q }.map { signature(it.second) }
                        if (pa != pb) problems += "$locale/$name[$q] $pa vs $pb"
                    }
                } else if (signature(a.items.first().second) != signature(b.items.first().second)) {
                    problems += "$locale/$name ${signature(a.items.first().second)} vs " +
                        "${signature(b.items.first().second)} [${a.where} / ${b.where}]"
                }
            }
        }
        assertTrue(
            "placeholder drift (${problems.size}): ${problems.take(8)}",
            problems.isEmpty(),
        )
    }

    @Test
    fun pluralQuantitiesAreLegalCompleteAndUnique() {
        for (locale in listOf<String?>(null) + LOCALES) {
            val label = locale ?: "values"
            for (entry in parse(locale).values.filter { it.kind == "plurals" }) {
                val quantities = entry.items.map { it.first }
                assertTrue("$label/${entry.name}: no <item> elements", quantities.isNotEmpty())
                assertTrue(
                    "$label/${entry.name}: missing 'other' [${entry.where}]",
                    "other" in quantities,
                )
                assertEquals(
                    "$label/${entry.name}: duplicate quantities [${entry.where}]",
                    quantities.size,
                    quantities.toSet().size,
                )
                val illegal = quantities.filter { it !in VALID_QUANTITIES }
                assertTrue("$label/${entry.name}: illegal quantities $illegal", illegal.isEmpty())
                val blank = quantities.count { it.isEmpty() }
                assertEquals("$label/${entry.name}: item without quantity", 0, blank)
            }
        }
    }

    @Test
    fun barePercentStringsAreEitherFormattedFalseOrUsePercentPercent() {
        val problems = mutableListOf<String>()
        for (locale in listOf<String?>(null) + LOCALES) {
            val label = locale ?: "values"
            for (entry in parse(locale).values.filter { it.kind == "string" }) {
                for ((_, body) in entry.items) {
                    if (indexed.containsMatchIn(body)) continue
                    if (!body.contains('%')) continue
                    if (entry.formatted || body.contains("%%")) continue
                    problems += "$label/${entry.name} [${entry.where}]: $body"
                }
            }
        }
        assertTrue(
            "bare % with no formatted=false and no %% (${problems.size}): ${problems.take(8)}",
            problems.isEmpty(),
        )
    }

    @Test
    fun explanationRegistriesNeverUseGetIdentifier() {
        val dir = File(resRoot().parentFile, "java/com/calcsuite/ui/i18n")
        val sources = dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }.orEmpty()
        assertTrue("no i18n sources found", sources.isNotEmpty())
        for (file in sources) {
            assertFalse(
                "${file.name} uses getIdentifier, which parity cannot see",
                file.readText().contains("getIdentifier("),
            )
        }
    }

    private companion object {
        val LOCALES = listOf("de", "fr", "it", "ja", "ru", "zh")
        val VALID_QUANTITIES = setOf("zero", "one", "two", "few", "many", "other")
        const val MIN_TRANSLATABLE = 5000
    }
}
