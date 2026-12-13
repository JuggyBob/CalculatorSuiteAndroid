package com.calcsuite.ui.tools.calculus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Batch L calculus graphing Low findings (slice 17). */
class BatchLCalculusGraphTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    // 17-F7: shade and curve share one sampling density.
    @Test
    fun curveSampleSteps17_F7() {
        assertEquals(720, curveSampleSteps(1080f))
        assertEquals(120, curveSampleSteps(100f))
        assertEquals(900, curveSampleSteps(3000f))
        assertEquals(120, curveSampleSteps(0f))
    }

    // 17-F20: no state writes during composition; effect sync in all four views.
    @Test
    fun liveViewSyncsViaEffect17_F20() {
        for (file in listOf("CalculusGraph.kt", "OdeGraph.kt", "ComplexPlaneView.kt", "SurfaceView.kt")) {
            val text = File(sourceRoot(), "ui/tools/calculus/$file").readText()
            assertTrue("$file must sync via LaunchedEffect(view)", text.contains("LaunchedEffect(view)"))
            assertFalse("$file must not write state during composition", text.contains("if (view != liveView) liveView = view"))
        }
    }
}
