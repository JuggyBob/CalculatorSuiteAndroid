package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Corrupt stored history must be distinguishable from an empty history. */
class HistoryCorruptionTest {

    @Test fun blankIsEmptyNotCorrupt() {
        assertTrue(HistoryRepository.decodeChecked("") is HistoryDecode.Empty)
        assertTrue(HistoryRepository.decodeChecked("   ") is HistoryDecode.Empty)
    }

    @Test fun malformedAndOversizedDocumentsAreCorrupt() {
        for (bad in listOf(
            "not json at all",
            "[{\"id\":5}",
            "{\"a\":1}",
            "x".repeat(HistoryLimits.MAX_STORED_JSON_LENGTH + 1),
            "[".repeat(20_000) + "0" + "]".repeat(20_000),
        )) {
            assertTrue("damaged document must be reported", HistoryRepository.decodeChecked(bad) is HistoryDecode.Corrupt)
        }
    }

    @Test fun aValidDocumentStillDecodes() {
        val entries = listOf(
            HistoryEntry(1L, "t", "T", "c", "in", "res", 1L),
        )
        val decoded = HistoryRepository.decodeChecked(HistoryRepository.encode(entries))
        assertTrue(decoded is HistoryDecode.Valid)
        assertEquals(entries, (decoded as HistoryDecode.Valid).entries)
        // The compatibility helper keeps the old contract for existing callers.
        assertEquals(entries, HistoryRepository.decode(HistoryRepository.encode(entries)))
    }
}
