package com.calcsuite.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/** Byte caps are applied while reading, before the whole body is held. */
class BoundedReadTest {

    @Test
    fun providerReplyWithinTheCapIsReadWhole() {
        val text = "{\"ok\":true}"
        assertEquals(text, AiClient.readBounded(ByteArrayInputStream(text.toByteArray()), 64))
    }

    @Test
    fun providerReplyOverTheCapIsRefused() {
        try {
            AiClient.readBounded(ByteArrayInputStream(ByteArray(5_000)), 32)
            org.junit.Assert.fail("Expected an oversized reply to be refused")
        } catch (e: AiTransportException) {
            assertEquals("The provider's answer was too large.", e.message)
        }
    }

    @Test
    fun pictureWithinTheCapIsReadWhole() {
        val bytes = ByteArray(8) { it.toByte() }
        when (val read = AiImageLoader.readCapped(ByteArrayInputStream(bytes), 8)) {
            is AiImageLoader.CappedRead.Bytes ->
                assertTrue(read.bytes.contentEquals(bytes))
            else -> org.junit.Assert.fail("Expected a bounded byte array, was $read")
        }
    }

    @Test
    fun pictureOverTheCapIsReportedAfterOneExtraByte() {
        val read = AiImageLoader.readCapped(ByteArrayInputStream(ByteArray(100)), 8)
        assertTrue(read is AiImageLoader.CappedRead.TooLarge)
        val huge = AiImageLoader.readCapped(
            ByteArrayInputStream(ByteArray(8_388_865)),
            8_388_864,
        )
        assertTrue(huge is AiImageLoader.CappedRead.TooLarge)
    }
}
