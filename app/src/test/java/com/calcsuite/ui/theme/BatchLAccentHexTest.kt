package com.calcsuite.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** Batch L: 22-17 hex rounding (alpha preserved by the encoding). */
class BatchLAccentHexTest {

    @Test
    fun channelsRoundToNearest22_17() {
        // 0.5 * 255 = 127.5 -> 128 (0x80); truncation gave 127 (0x7F).
        assertEquals("#800000", colourToHex(Color(red = 0.5f, green = 0f, blue = 0f)))
        assertEquals("#1B6B4B", colourToHex(Color(0xFF1B6B4B)))
    }

    @Test
    fun alphaSurvivesHexRoundTrip22_17() {
        val parsed = parseColour("#801B6B4B")!!
        assertEquals("#801B6B4B", colourToHex(parsed))
    }
}
