package com.calcsuite.expr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pure-JVM checks that names, arity, help keys and keypad labels agree. */
class FunctionCatalogTest {

    @Test
    fun canonicalNamesAndAliasesAreUnique() {
        val canonical = FunctionCatalog.ALL.map { it.canonical }
        assertEquals(canonical.size, canonical.toSet().size)
        val duplicates = FunctionCatalog.ALL
            .flatMap { entry -> entry.aliases.map { it.lowercase() } }
            .groupingBy { it }.eachCount().filter { it.value > 1 }
        assertTrue("Duplicate aliases: $duplicates", duplicates.isEmpty())
        FunctionCatalog.ALL.forEach { entry ->
            entry.aliases.forEach { alias ->
                assertFalse(
                    "Alias '$alias' collides with a canonical name",
                    alias.lowercase() in canonical,
                )
            }
        }
    }

    @Test
    fun aliasesResolveToTheCanonicalEntry() {
        assertEquals("sqr", FunctionCatalog.resolve("SQUARE")!!.canonical)
        assertEquals("sqr", FunctionCatalog.resolve("sqr")!!.canonical)
        assertEquals("cube", FunctionCatalog.resolve("cube")!!.canonical)
        assertEquals("pow", FunctionCatalog.resolve("pow")!!.canonical)
        assertEquals("root", FunctionCatalog.resolve("nroot")!!.canonical)
        assertEquals("root", FunctionCatalog.resolve("ROOT")!!.canonical)
        assertEquals("log10", FunctionCatalog.resolve("log10")!!.canonical)
        assertEquals("fact", FunctionCatalog.resolve("factorial")!!.canonical)
        assertEquals("sqrt", FunctionCatalog.resolve("√")!!.canonical)
        assertEquals("cbrt", FunctionCatalog.resolve("∛")!!.canonical)
        assertEquals("asin", FunctionCatalog.resolve("arcsin")!!.canonical)
        assertNull(FunctionCatalog.resolve("nope"))
    }

    @Test
    fun arityIsDeclaredForEveryEntry() {
        FunctionCatalog.ALL.forEach { entry ->
            assertTrue("${entry.canonical}: minArgs", entry.minArgs >= 1)
            assertTrue("${entry.canonical}: maxArgs", entry.maxArgs >= entry.minArgs)
            assertTrue("${entry.canonical}: capabilities", entry.capabilities.contains(FunctionCapability.EXPR_DECIMAL))
            assertTrue("${entry.canonical}: snippet", entry.snippet.startsWith(entry.canonical))
        }
        fun arity(name: String): Pair<Int, Int> =
            FunctionCatalog.resolve(name)!!.let { it.minArgs to it.maxArgs }
        assertEquals(1 to 1, arity("sqr"))
        assertEquals(1 to 1, arity("square"))
        assertEquals(1 to 1, arity("cube"))
        assertEquals(2 to 2, arity("pow"))
        assertEquals(2 to 2, arity("root"))
        assertEquals(2 to 2, arity("nroot"))
        assertEquals(1 to 1, arity("log10"))
        assertEquals(1 to 2, arity("log"))
    }

    @Test
    fun everyHelpKeyExistsInTheBaseResources() {
        val res = if (File("src/main/res").isDirectory) File("src/main/res") else File("../app/src/main/res")
        val xml = File(res, "values/strings_calculator.xml").readText()
        FunctionCatalog.ALL.forEach { entry ->
            assertTrue("Missing resource ${entry.helpKey}", xml.contains("name=\"${entry.helpKey}\""))
        }
    }

    @Test
    fun keypadHelpMatchesRealKeys() {
        val root = FunctionCatalog.ALL.first { it.canonical == "root" }
        assertEquals("ⁿ√", root.keypadLabel)
        assertEquals("ⁿ√", Functions.KEYPAD["root"])
        // The old KEYPAD entry claimed a log10 key existed; it never did.
        assertFalse(Functions.KEYPAD.containsKey("log10"))
        FunctionCatalog.ALL.filter { it.keypadLabel != null }.forEach { entry ->
            assertNotNull("KEYPAD missing ${entry.canonical}", Functions.KEYPAD[entry.canonical])
        }
        assertTrue(Functions.TYPED_ONLY.contains("sqr"))
        assertTrue(Functions.TYPED_ONLY.contains("cube"))
        assertTrue(Functions.TYPED_ONLY.contains("pow"))
        assertTrue(Functions.TYPED_ONLY.contains("log10"))
        assertFalse(Functions.TYPED_ONLY.contains("root"))
    }

    @Test
    fun pIsAPiAlias() {
        assertEquals("pi", FunctionCatalog.resolveConstant("p"))
        assertEquals("pi", FunctionCatalog.resolveConstant("π"))
        assertNull(FunctionCatalog.resolveConstant("x"))
        val pi = Consts.find("p")
        assertNotNull(pi)
        assertEquals("pi", pi!!.name)
        assertEquals(Consts.PI, pi.value)
    }

    @Test
    fun legacyDefinitionsAreProjectedFromTheCatalog() {
        assertEquals(FunctionCatalog.ALL.size, Functions.ALL.size)
        FunctionCatalog.ALL.forEach { entry ->
            val def = Functions.find(entry.canonical)
            assertNotNull(entry.canonical, def)
            assertEquals(entry.minArgs, def!!.minArgs)
            assertEquals(entry.maxArgs, def.maxArgs)
            assertEquals(entry.signature, def.signature)
        }
    }
}
