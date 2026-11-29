package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcError
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKey
import com.calcsuite.engine.geometry.BodyEngine
import com.calcsuite.engine.geometry.ShapeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * JVM guard for the geometry engine-error carrier migration.
 *
 * No Android runtime and no Compose are involved: the registry is a plain
 * string-to-id map and [EngineErrorFallback] applies the pure formatting rules.
 * Every migrated key must be resolvable through the composite facade, its
 * English resource must reproduce the canonical message byte-for-byte with the
 * carrier's positional args, and the reachable call sites must attach the
 * expected key/args without changing the English text.
 */
class GeometryEngineErrorMigrationTest {

    private fun bd(value: String): BigDecimal = BigDecimal(value)

    private fun geometryBodies(): Map<String, String> {
        val inModule = File("src/main/res/values")
        val dir = if (inModule.isDirectory) inModule else File("../app/src/main/res/values")
        val file = File(dir, "strings_errors_geometry.xml")
        assertTrue("missing geometry error resource: ${file.path}", file.isFile)
        val bodies = linkedMapOf<String, String>()
        Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .forEach { match ->
                val key = match.groupValues[1]
                assertTrue("duplicate geometry resource $key", bodies.put(key, match.groupValues[2]) == null)
            }
        return bodies
    }

    /** Key registered, template present, arg count matches, English is byte-identical. */
    private fun assertMigrated(
        bodies: Map<String, String>,
        key: String,
        english: String,
        args: List<Any>,
    ) {
        assertNotNull("unregistered geometry key $key", EngineErrorRes.idFor(key))
        val template = bodies[key]
        assertNotNull("no English resource for $key", template)
        assertEquals(
            "placeholder/arg count for $key",
            ExplanationFormat.indices(template!!).size,
            args.size,
        )
        assertEquals(
            "English formatting drifted for $key",
            english,
            EngineErrorFallback.resolve(template, args, english),
        )
    }

    private fun errorOf(result: CalcResult<*>): CalcError =
        (result as? CalcResult.Err)?.error
            ?: throw AssertionError("expected CalcResult.Err but was $result")

    @Test
    fun everyGeometryErrorKeyResolvesAndFormatsEnglishByteIdentically() {
        val bodies = geometryBodies()
        assertEquals("geometry registry/resource parity", EngineErrorResGeometry.keys, bodies.keys)

        // The two keys migrated ahead of this pass.
        assertMigrated(
            bodies,
            EngineErrorKey.GEOMETRY_SHAPE_INCLUDED_ANGLE_RANGE,
            "Included angle must be greater than 0° and less than 180°",
            emptyList(),
        )
        assertMigrated(
            bodies,
            EngineErrorKey.GEOMETRY_SHAPE_TRIANGLE_INEQUALITY,
            "Sides 1, 2 and 5 do not form a triangle: 1 + 2 = 3 is not greater than 5",
            listOf("1", "2", "5", "1", "2", "3", "5"),
        )

        // Static keys migrated in this pass.
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.TRIANGLE_INCLUDED_ANGLE_TOO_CLOSE,
            "The included angle is too close to 180° for these sides",
            emptyList(),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.RHOMBUS_ANGLE_THETA_RANGE,
            "Angle θ must be greater than 0° and less than 180°",
            emptyList(),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.POLYGON_UNDEFINED_COTANGENT,
            "The polygon angle produces an undefined cotangent",
            emptyList(),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.POLYGON_DEGENERATE,
            "The polygon geometry is degenerate",
            emptyList(),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.POLYGON_MIN_SIDES,
            "A regular polygon needs at least 3 sides",
            emptyList(),
        )

        // Templated keys migrated in this pass. The two polygon/angle guards
        // above are defensive (unreachable through the public API at 34-digit
        // precision), so their carrier shape is checked here with the exact
        // English text they would emit.
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.PARALLELOGRAM_SLANTED_SHORTER_THAN_HEIGHT,
            "The slanted side (2) cannot be shorter than the height (3)",
            listOf("2", "3"),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.TRAPEZOID_LEG_ONE_SHORTER_THAN_HEIGHT,
            "Leg 1 (2) cannot be shorter than the height (3)",
            listOf("2", "3"),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.TRAPEZOID_LEG_TWO_SHORTER_THAN_HEIGHT,
            "Leg 2 (2.9) cannot be shorter than the height (3)",
            listOf("2.9", "3"),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.SHAPE_MUST_BE_POSITIVE,
            "Side must be greater than zero",
            listOf("Side"),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.BODY_TRIANGLE_INEQUALITY,
            "Base sides 1, 2 and 5 do not form a triangle: 1 + 2 = 3 is not greater than 5",
            listOf("1", "2", "5", "1", "2", "3", "5"),
        )
        assertMigrated(
            bodies,
            EngineErrorKeysGeometry.BODY_MUST_BE_POSITIVE,
            "Edge must be greater than zero",
            listOf("Edge"),
        )
    }

    @Test
    fun reachableShapeCallSitesAttachTheExpectedCarrier() {
        val bodies = geometryBodies()

        val parallelogram = errorOf(ShapeEngine.parallelogram(bd("5"), bd("3"), bd("2")))
        assertEquals(
            "The slanted side (2) cannot be shorter than the height (3)",
            parallelogram.message,
        )
        assertCarrier(bodies, parallelogram, EngineErrorKeysGeometry.PARALLELOGRAM_SLANTED_SHORTER_THAN_HEIGHT)

        val theta = errorOf(ShapeEngine.rhombusFromSideAngle(bd("5"), bd("180")))
        assertEquals("Angle θ must be greater than 0° and less than 180°", theta.message)
        assertCarrier(bodies, theta, EngineErrorKeysGeometry.RHOMBUS_ANGLE_THETA_RANGE)

        val legOne = errorOf(ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), bd("2")))
        assertEquals("Leg 1 (2) cannot be shorter than the height (3)", legOne.message)
        assertCarrier(bodies, legOne, EngineErrorKeysGeometry.TRAPEZOID_LEG_ONE_SHORTER_THAN_HEIGHT)

        val legTwo = errorOf(ShapeEngine.trapezoid(bd("4"), bd("6"), bd("3"), null, bd("2.9")))
        assertEquals("Leg 2 (2.9) cannot be shorter than the height (3)", legTwo.message)
        assertCarrier(bodies, legTwo, EngineErrorKeysGeometry.TRAPEZOID_LEG_TWO_SHORTER_THAN_HEIGHT)

        val minSides = errorOf(ShapeEngine.regularPolygonFromSide(2, bd("1")))
        assertEquals("A regular polygon needs at least 3 sides", minSides.message)
        assertCarrier(bodies, minSides, EngineErrorKeysGeometry.POLYGON_MIN_SIDES)

        val positive = errorOf(ShapeEngine.square(bd("0")))
        assertEquals("Side must be greater than zero", positive.message)
        assertCarrier(bodies, positive, EngineErrorKeysGeometry.SHAPE_MUST_BE_POSITIVE)
    }

    @Test
    fun reachableBodyCallSitesAttachTheExpectedCarrier() {
        val bodies = geometryBodies()

        val triangle = errorOf(BodyEngine.triangularPyramid(bd("1"), bd("2"), bd("5"), bd("3")))
        assertEquals(
            "Base sides 1, 2 and 5 do not form a triangle: 1 + 2 = 3 is not greater than 5",
            triangle.message,
        )
        assertCarrier(bodies, triangle, EngineErrorKeysGeometry.BODY_TRIANGLE_INEQUALITY)
        assertEquals(7, triangle.l10n!!.args.size)

        val positive = errorOf(BodyEngine.cube(bd("0")))
        assertEquals("Edge must be greater than zero", positive.message)
        assertCarrier(bodies, positive, EngineErrorKeysGeometry.BODY_MUST_BE_POSITIVE)
    }

    private fun assertCarrier(
        bodies: Map<String, String>,
        error: CalcError,
        expectedKey: String,
    ) {
        val carrier = error.l10n
        assertNotNull("no localization carrier on ${error.message}", carrier)
        assertEquals("key for ${error.message}", expectedKey, carrier!!.key)
        assertMigrated(bodies, carrier.key, error.message, carrier.args)
        assertEquals(
            "carrier must reproduce the canonical message",
            error.message,
            EngineErrorFallback.resolve(carrier, bodies[carrier.key], error.message),
        )
    }
}
