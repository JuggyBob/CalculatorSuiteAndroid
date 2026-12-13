package com.calcsuite.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Tests for the ResultRow side-by-side stacking decision (finding 22-11).
 *
 * The old estimate divided the row width by a fixed 7.2dp per character,
 * ignoring the system font scale and the chosen font, so at fontScale 1.5
 * it still chose side-by-side and the label clipped at two lines. The
 * decision now uses widths measured with the effective styles at the
 * actual font scale (plus a font-scale-aware estimate as a backstop).
 */
class ResultRowStackTest {

    @Test fun estimatedWidthScalesWithFontScaleAndFontSize() {
        // 10 chars * 14sp * 0.55 = 77dp at scale 1.0; 115.5dp at scale 1.5.
        assertEquals(77.0, estimatedResultTextWidthDp(10, 14f, 1f).toDouble(), 0.001)
        assertEquals(115.5, estimatedResultTextWidthDp(10, 14f, 1.5f).toDouble(), 0.001)
        // A larger effective size (emphasis uses bodyLarge) widens the estimate.
        assertEquals(88.0, estimatedResultTextWidthDp(10, 16f, 1f).toDouble(), 0.001)
    }

    @Test fun estimatedWidthIsZeroForEmptyOrInvalidInput() {
        assertEquals(0.0, estimatedResultTextWidthDp(0, 14f, 1f).toDouble(), 0.001)
        assertEquals(0.0, estimatedResultTextWidthDp(-3, 14f, 1f).toDouble(), 0.001)
        assertEquals(0.0, estimatedResultTextWidthDp(10, 0f, 1f).toDouble(), 0.001)
        assertEquals(0.0, estimatedResultTextWidthDp(10, 14f, 0f).toDouble(), 0.001)
    }

    @Test fun sameTextsFitSideBySideAtNormalScaleButStackAtLargeScale() {
        // Regression case from finding 22-11: a 14-char label and a 6-char
        // value in a 360dp row. The old 7.2dp/char estimate (50 chars/line)
        // kept them side-by-side at every font scale and the label clipped
        // after two lines. At scale 1.0 the label column (~147dp of the
        // 324dp left after the 36dp copy button) fits the ~108dp label;
        // at scale 1.5 the ~162dp label no longer fits and the row stacks.
        fun stacksAt(scale: Float) = resultRowShouldStack(
            maxWidthDp = 360f,
            labelWidthDp = estimatedResultTextWidthDp(14, 14f, scale),
            valueWidthDp = estimatedResultTextWidthDp(6, 14f, scale),
            trailingWidthDp = 36f,
        )
        assertFalse("scale 1.0 must stay side-by-side", stacksAt(1f))
        assertTrue("scale 1.5 must stack instead of clipping", stacksAt(1.5f))
    }

    @Test fun longValueStacksEvenWhenLabelIsShort() {
        assertTrue(
            resultRowShouldStack(
                maxWidthDp = 360f,
                labelWidthDp = 30f,
                valueWidthDp = 400f,
                trailingWidthDp = 36f,
            ),
        )
    }

    @Test fun longLabelStacksEvenWhenTotalTextWouldFit() {
        // Total 330dp < 360dp row, but the label's 1/2.2 share is only
        // ~147dp, so the label column is the binding constraint.
        assertTrue(
            resultRowShouldStack(
                maxWidthDp = 360f,
                labelWidthDp = 200f,
                valueWidthDp = 130f,
                trailingWidthDp = 36f,
            ),
        )
    }

    @Test fun narrowRowsAlwaysStack() {
        assertTrue(
            resultRowShouldStack(
                maxWidthDp = 320f,
                labelWidthDp = 10f,
                valueWidthDp = 10f,
                trailingWidthDp = 36f,
            ),
        )
        assertTrue(
            resultRowShouldStack(
                maxWidthDp = 339f,
                labelWidthDp = 10f,
                valueWidthDp = 10f,
                trailingWidthDp = 36f,
            ),
        )
        assertFalse(
            resultRowShouldStack(
                maxWidthDp = 340f,
                labelWidthDp = 10f,
                valueWidthDp = 10f,
                trailingWidthDp = 36f,
            ),
        )
    }

    @Test fun trailingUnitAndCopyWidthShrinksBothColumns() {
        fun stacks(trailing: Float) = resultRowShouldStack(
            maxWidthDp = 360f,
            labelWidthDp = 130f,
            valueWidthDp = 130f,
            trailingWidthDp = trailing,
        )
        assertFalse("copy button only must fit", stacks(36f))
        assertTrue("a wide unit plus copy button must stack", stacks(120f))
    }

    @Test fun textsInsideTheirColumnsStaySideBySide() {
        // 340dp row minus 120dp trailing leaves 220dp: label column ~100dp,
        // value column ~120dp. Widths just inside both columns fit.
        assertFalse(
            resultRowShouldStack(
                maxWidthDp = 340f,
                labelWidthDp = 99f,
                valueWidthDp = 119f,
                trailingWidthDp = 120f,
            ),
        )
        assertTrue(
            resultRowShouldStack(
                maxWidthDp = 340f,
                labelWidthDp = 101f,
                valueWidthDp = 119f,
                trailingWidthDp = 120f,
            ),
        )
    }

    @Test fun resultRowMeasuresWithActualDensityAndStylesAndNeverHardClips() {
        val source = File(sourceRoot(), "ui/components/Results.kt").readText()
        val start = source.indexOf("fun ResultRow(")
        val end = source.indexOf("Step-by-step explanation list")
        assertTrue("ResultRow not found", start >= 0)
        assertTrue("ResultRow end not found", end > start)
        val body = source.substring(start, end)
        assertTrue("density must come from LocalDensity", body.contains("LocalDensity.current"))
        assertTrue("font scale must feed the estimate", body.contains("fontScale"))
        assertTrue("texts must be measured", body.contains("rememberTextMeasurer()"))
        assertTrue("measurement must use the effective styles", body.contains("measuredWidthDp(label, labelStyle)"))
        assertTrue("decision must use the pure helper", body.contains("resultRowShouldStack("))
        assertTrue("estimate must back the measurement", body.contains("estimatedResultTextWidthDp("))
        assertFalse("labels must not hard-clip at two lines", body.contains("maxLines = 2"))
        assertFalse("fixed dp/char guess must be gone", body.contains("charsPerLine"))
        assertFalse("fixed 7.2dp/char guess must be gone", body.contains("7.2f"))
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }
}
