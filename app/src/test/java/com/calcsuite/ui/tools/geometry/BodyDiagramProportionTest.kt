package com.calcsuite.ui.tools.geometry

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/** 29-6: entered body proportions must drive the drawing, not frame constants. */
class BodyDiagramProportionTest {

    private fun dist(a: Offset, b: Offset): Double = hypot(
        (a.x - b.x).toDouble(), (a.y - b.y).toDouble(),
    )

    @Test fun cylinderAndConeDiameterHeightRatioIsEntered() {
        // Flat drum: diameter 200, height 1 stays 200:1 after fitting.
        val flat = fittedBodySize(200.0, 1.0, 720f, 400f)
        assertEquals(200.0, flat.first.toDouble() / flat.second.toDouble(), 1e-3)
        // Tall thin drum: the inverse.
        val tall = fittedBodySize(2.0, 100.0, 720f, 400f)
        assertEquals(50.0, tall.second.toDouble() / tall.first.toDouble(), 1e-3)
        // Same world through the frame fit used by the pyramids.
        val frame = DiagramFrame.of(Size(1080f, 588f))
        val pts = fitWorldPoints(frame, listOf(0.0 to 0.0, 200.0 to 0.0, 200.0 to 1.0))
        assertEquals(200.0, dist(pts[0], pts[1]) / abs(pts[2].y - pts[0].y), 2.0)
    }

    @Test fun boxDepthGrowsInProportionToEnteredC() {
        val small = bodyBoxLayout(2.0, 2.0, 1.0, 10000f, 10000f)
        val large = bodyBoxLayout(2.0, 2.0, 4.0, 10000f, 10000f)
        fun depthRatio(l: BodyBoxLayout): Double =
            hypot(l.depthX.toDouble(), l.depthY.toDouble()) / l.frontWidth.toDouble()
        // Depth edge / front width == 0.55 * c / a, independent of fit scale.
        assertEquals(0.55 * 1.0 / 2.0, depthRatio(small), 1e-5)
        assertEquals(4.0 * depthRatio(small), depthRatio(large), 1e-5)
        // Front face follows entered a:b exactly.
        val wide = bodyBoxLayout(6.0, 3.0, 2.0, 10000f, 10000f)
        assertEquals(2.0, wide.frontWidth.toDouble() / wide.frontHeight.toDouble(), 1e-5)
        // Cube: b = c = a gives a square front.
        val cube = bodyBoxLayout(3.0, 3.0, 3.0, 10000f, 10000f)
        assertEquals(cube.frontWidth.toDouble(), cube.frontHeight.toDouble(), 1e-3)
    }

    @Test fun squarePyramidApexHeightFollowsEnteredH() {
        val world = squarePyramidWorld(2.0, 6.0)
        val centreY = world[3].second / 2.0
        assertEquals(6.0, world[4].second - centreY, 1e-9)
        assertEquals(2.0, world[1].first - world[0].first, 1e-9)
        // After the uniform frame fit the ratio is still h:a = 3.
        val frame = DiagramFrame.of(Size(1080f, 588f))
        val pts = fitWorldPoints(frame, world)
        val apexAboveCentre = (pts[0].y + pts[3].y) / 2f - pts[4].y
        assertEquals(3.0, apexAboveCentre.toDouble() / dist(pts[0], pts[1]), 0.02)
    }

    @Test fun triangularPrismExtrusionFollowsEnteredH() {
        val frame = DiagramFrame.of(Size(1080f, 588f))
        fun extrusionRatio(a: Double, h: Double): Double {
            val pts = fitWorldPoints(frame, triangularPrismWorld(a, h))
            return dist(pts[0], pts[3]) / dist(pts[0], pts[1])
        }
        // Extrusion vector is (0.38 h, 0.28 h): length / base a.
        assertEquals(hypot(0.38 * 4.0, 0.28 * 4.0) / 2.0, extrusionRatio(2.0, 4.0), 0.01)
        assertEquals(3.0 * extrusionRatio(2.0, 2.0), extrusionRatio(2.0, 6.0), 0.01)
        // Front triangle is equilateral (entered base edge a).
        val pts = triangularPrismWorld(5.0, 1.0)
        assertEquals(sqrt(3.0) / 2.0 * 5.0, pts[2].second, 1e-9)
    }

    @Test fun triangularPyramidSidesAndHeightAreEntered() {
        // General mode: front edge a, apex h above the base centroid.
        val world = triangularPyramidWorld(5.0, 4.0, 3.0, 7.0)
        assertEquals(5.0, world[1].first - world[0].first, 1e-9)
        val centroidY = (world[0].second + world[1].second + world[2].second) / 3.0
        assertEquals(7.0, world[3].second - centroidY, 1e-9)
        // Unequal b/c move the back vertex (they were fixed before).
        val swapped = triangularPyramidWorld(5.0, 3.0, 4.0, 7.0)
        assertTrue(world[2] != swapped[2])
        // Regular tetrahedron: apex height a*sqrt(2/3) over the centroid.
        val edge = 3.0
        val tetra = triangularPyramidWorld(edge, edge, edge, edge * sqrt(2.0 / 3.0))
        val tetraCentroidY = (tetra[0].second + tetra[1].second + tetra[2].second) / 3.0
        assertEquals(edge * sqrt(2.0 / 3.0), tetra[3].second - tetraCentroidY, 1e-9)
    }
}
