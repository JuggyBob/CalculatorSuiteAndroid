package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKey
import com.calcsuite.core.EngineErrorMessage
import com.calcsuite.engine.algebra.AverageEngine
import com.calcsuite.engine.geometry.ShapeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * Pure JVM parity tests for the additive engine-error localization layer.
 * No Android runtime, no Compose: the registry is a map of plain strings to R
 * ids, and the fallback rules are pure helpers.
 */
class EngineErrorKeyParityTest {

    private fun valuesDir(): File {
        val inModule = File("src/main/res/values")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
    }

    /**
     * Every English error file, including all category-owned
     * `strings_errors_<category>.xml` files. Category agents append to their
     * own file, so this scan must not be tied to the shared `strings_errors.xml`.
     */
    private fun errorResourceFiles(): List<File> =
        (valuesDir().listFiles { file ->
            file.isFile && file.name.startsWith("strings_errors") && file.name.endsWith(".xml")
        } ?: emptyArray()).sortedBy { it.name }

    private val stringElement = Regex("<string\\b([^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
    private val nameAttribute = Regex("\\bname=\"([^\"]+)\"")

    private fun resourceBodies(): Map<String, String> {
        val bodies = mutableMapOf<String, String>()
        val files = errorResourceFiles()
        assertTrue("no strings_errors*.xml files found", files.isNotEmpty())
        for (file in files) {
            for (match in stringElement.findAll(file.readText())) {
                // Parse the opening tag as attributes: `formatted="false"` and other
                // flags must not hide a key from the parity check.
                val key = nameAttribute.find(match.groupValues[1])?.groupValues?.get(1)
                    ?: error("string without a name attribute in ${file.name}")
                assertTrue("duplicate resource $key in ${file.name}", !bodies.containsKey(key))
                // Android resource escaping is resolved by aapt; mirror it for the JVM.
                bodies[key] = match.groupValues[2].replace("\\\"", "\"")
            }
        }
        return bodies
    }

    /** All registry sources: the facade plus every per-category object. */
    private fun registrySources(): String {
        val inModule = File("src/main/java/com/calcsuite/ui/i18n")
        val dir = if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite/ui/i18n")
        val files = dir.listFiles { file ->
            file.isFile && file.name.startsWith("EngineErrorRes") && file.name.endsWith(".kt")
        }
        assertTrue("no engine error registry files found", files != null && files.isNotEmpty())
        return files!!.joinToString("\n") { it.readText() }
    }

    @Test
    fun everyRegistryKeyExistsInTheEnglishResourceAndViceVersa() {
        val bodies = resourceBodies()
        assertTrue("no error resources found", bodies.isNotEmpty())
        assertEquals(bodies.keys, EngineErrorRes.keys)
        for (key in listOf(
            EngineErrorKey.GEOMETRY_SHAPE_INCLUDED_ANGLE_RANGE,
            EngineErrorKey.GEOMETRY_SHAPE_TRIANGLE_INEQUALITY,
            EngineErrorKey.ALGEBRA_AVERAGE_ENTER_AT_LEAST_ONE_NUMBER,
            EngineErrorKey.ALGEBRA_AVERAGE_COULD_NOT_READ_NUMBER,
        )) {
            assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))
        }
        assertTrue("no getIdentifier lookup allowed", !registrySources().contains("getIdentifier("))
    }

    @Test
    fun everyTemplateUsesOneContiguousSetOfPositionalPlaceholders() {
        val bodies = resourceBodies()
        for ((key, template) in bodies) {
            val indexes = ExplanationFormat.indices(template)
            if (indexes.isEmpty()) {
                assertEquals("static key $key should accept no args", template, ExplanationFormat.format(template, emptyList()))
                assertNull("static key $key should reject args", ExplanationFormat.format(template, listOf("x")))
            } else {
                assertEquals("bad placeholders in $key", (1..indexes.size).toSet(), indexes)
                val args = (1..indexes.size).map { "v$it" }
                assertNotNull("template $key should format", ExplanationFormat.format(template, args))
            }
        }
    }

    @Test
    fun staticAndTemplatedMessagesFormatWithPositionalArgs() {
        assertEquals("no args", ExplanationFormat.format("no args", emptyList()))
        assertEquals("x and 7", ExplanationFormat.format("%1\$s and %2\$d", listOf("x", 7)))
        assertEquals("7 then x", ExplanationFormat.format("%2\$d then %1\$s", listOf("x", 7)))
        assertNull(ExplanationFormat.format("%1\$s", emptyList()))
        assertNull(ExplanationFormat.format("%1\$s", listOf("a", "b")))
        assertNull(ExplanationFormat.format("%1\$s %2\$s", listOf("a")))
        assertNull(ExplanationFormat.format("%1\$q", listOf("a")))
        assertEquals(
            "Could not read \"x\" as a number",
            ExplanationFormat.format(
                resourceBodies()[EngineErrorKey.ALGEBRA_AVERAGE_COULD_NOT_READ_NUMBER]!!,
                listOf("x"),
            ),
        )
    }

    @Test
    fun migratedGeometryErrorsKeepEnglishCanonicalAndResolveFromTheirCarrier() {
        val bodies = resourceBodies()

        val angle = ShapeEngine.triangleTwoSidesAngle(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO)
            as CalcResult.Err
        assertEquals("Included angle must be greater than 0° and less than 180°", angle.error.message)
        val angleCarrier = angle.error.l10n!!
        assertEquals(EngineErrorKey.GEOMETRY_SHAPE_INCLUDED_ANGLE_RANGE, angleCarrier.key)
        assertTrue(angleCarrier.args.isEmpty())
        assertNotNull(EngineErrorRes.idFor(angleCarrier.key))
        assertEquals(
            angle.error.message,
            EngineErrorFallback.resolve(bodies[angleCarrier.key], angleCarrier.args, angle.error.message),
        )

        val triangle = ShapeEngine.triangleThreeSides(
            BigDecimal.ONE, BigDecimal("2"), BigDecimal("5"),
        ) as CalcResult.Err
        assertEquals(
            "Sides 1, 2 and 5 do not form a triangle: 1 + 2 = 3 is not greater than 5",
            triangle.error.message,
        )
        val triangleCarrier = triangle.error.l10n!!
        assertEquals(EngineErrorKey.GEOMETRY_SHAPE_TRIANGLE_INEQUALITY, triangleCarrier.key)
        assertEquals(7, triangleCarrier.args.size)
        assertEquals(
            ExplanationFormat.indices(bodies[triangleCarrier.key]!!).size,
            triangleCarrier.args.size,
        )
        assertEquals(
            triangle.error.message,
            EngineErrorFallback.resolve(bodies[triangleCarrier.key], triangleCarrier.args, triangle.error.message),
        )
    }

    @Test
    fun missingCarrierKeyOrArgumentFallsBackToEnglish() {
        assertNull(EngineErrorRes.idFor("error_geometry_does_not_exist"))
        assertEquals("English", EngineErrorFallback.resolve(null, listOf("x"), "English"))
        assertEquals(
            "English",
            EngineErrorFallback.resolve(null as EngineErrorMessage?, "template %1\$s", "English"),
        )
        val wrongArgs = EngineErrorMessage(EngineErrorKey.GEOMETRY_SHAPE_TRIANGLE_INEQUALITY, listOf("1"))
        assertEquals(
            "English",
            EngineErrorFallback.resolve(
                wrongArgs,
                resourceBodies()[wrongArgs.key],
                "English",
            ),
        )

        // A migrated engine keeps the exact English message and attaches its carrier.
        val migrated = AverageEngine.parseDataset("") as CalcResult.Err
        assertEquals("Enter at least one number", migrated.error.message)
        assertEquals(
            EngineErrorKeysAlgebra.AVERAGE_ENTER_AT_LEAST_ONE_NUMBER,
            migrated.error.l10n?.key,
        )
        assertTrue(migrated.error.l10n?.args.isNullOrEmpty())
        assertNull(CalcResult.Err(com.calcsuite.core.CalcError(com.calcsuite.core.ErrorKind.Domain, "Plain")).error.l10n)
    }
}
