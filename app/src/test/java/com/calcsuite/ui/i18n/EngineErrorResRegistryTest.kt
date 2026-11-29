package com.calcsuite.ui.i18n

import com.calcsuite.R
import com.calcsuite.core.EngineErrorKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structural guards for the split engine-error registry.
 *
 * The registry and the English resources are owned per category so agents can
 * work in parallel. These tests keep the shared facade honest: one owner per
 * key, every category key resolvable through the composite, and a one-to-one
 * match with `values/strings_errors*.xml`.
 */
class EngineErrorResRegistryTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    private fun errorResourceFiles(): List<File> =
        (valuesDir().listFiles { file ->
            file.isFile && file.name.startsWith("strings_errors") && file.name.endsWith(".xml")
        } ?: emptyArray()).sortedBy { it.name }

    private fun resourceKeys(): Set<String> {
        val keys = mutableSetOf<String>()
        for (file in errorResourceFiles()) {
            // Parse attributes, not just a bare name: a `formatted="false"`
            // string still declares a key that must be in the parity check.
            for (match in Regex("<string\\b[^>]*\\bname=\"([^\"]+)\"").findAll(file.readText())) {
                val key = match.groupValues[1]
                assertTrue("duplicate resource $key across strings_errors*.xml", keys.add(key))
            }
        }
        return keys
    }

    @Test
    fun everyCategoryExposesConsistentIdsKeysAndIdFor() {
        assertTrue("all nine categories must be registered", EngineErrorRes.categories.size == 9)
        for (category in EngineErrorRes.categories) {
            val registry = category.registry
            assertEquals("${category.name} keys", registry.IDS.keys, registry.keys)
            for (key in registry.keys) {
                assertEquals("${category.name} idFor($key)", registry.IDS[key], registry.idFor(key))
            }
        }
    }

    @Test
    fun noKeyIsClaimedByTwoCategories() {
        val owner = mutableMapOf<String, String>()
        for (category in EngineErrorRes.categories) {
            for (key in category.registry.keys) {
                val previous = owner.put(key, category.name)
                assertTrue(
                    "duplicate key $key in ${category.name} and $previous",
                    previous == null,
                )
            }
        }
        assertEquals(
            "merge must not silently overwrite a key",
            EngineErrorRes.IDS.size,
            EngineErrorRes.categories.sumOf { it.registry.IDS.size },
        )
    }

    @Test
    fun compositeLookupResolvesEveryCategoryKey() {
        for (category in EngineErrorRes.categories) {
            for ((key, id) in category.registry.IDS) {
                assertEquals("composite idFor($key)", id, EngineErrorRes.idFor(key))
                assertTrue("composite keys missing $key", key in EngineErrorRes.keys)
            }
        }
        // The original public entry points keep their exact ids and behaviour.
        assertNotNull(EngineErrorRes.idFor(EngineErrorKey.GEOMETRY_SHAPE_INCLUDED_ANGLE_RANGE))
        assertEquals(
            R.string.error_geometry_shape_triangle_inequality,
            EngineErrorRes.idFor(EngineErrorKey.GEOMETRY_SHAPE_TRIANGLE_INEQUALITY),
        )
        assertEquals(
            R.string.error_algebra_average_could_not_read_number,
            EngineErrorRes.idFor(EngineErrorKey.ALGEBRA_AVERAGE_COULD_NOT_READ_NUMBER),
        )
    }

    @Test
    fun everyRegistryKeyHasAnEnglishResourceAndViceVersa() {
        val resourceKeys = resourceKeys()
        assertTrue("no strings_errors*.xml resources found", resourceKeys.isNotEmpty())
        for (key in EngineErrorRes.keys) {
            assertTrue("no English resource for $key", key in resourceKeys)
        }
        assertEquals("registry/resource parity", resourceKeys, EngineErrorRes.keys)
    }

    @Test
    fun everyCategoryHasItsOwnEnglishResourceFile() {
        assertTrue("shared error resource file missing", File(valuesDir(), "strings_errors.xml").isFile)
        for (category in EngineErrorRes.categories) {
            val file = File(valuesDir(), "strings_errors_${category.name}.xml")
            assertTrue("missing ${file.name}", file.isFile)
        }
        assertEquals("one shared file plus one per category", 10, errorResourceFiles().size)
    }
}
