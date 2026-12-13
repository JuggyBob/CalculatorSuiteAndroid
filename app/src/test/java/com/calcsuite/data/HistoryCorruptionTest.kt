package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // 26-F5 (Low): a damaged document too large to quarantine blocks
    // replacement, so add/remove leave the main key untouched instead of
    // overwriting it with no copy anywhere.
    @Test fun oversizedCorruptDocumentBlocksReplacement() {
        val oversized = "x".repeat(HistoryLimits.MAX_BACKUP_RAW_LENGTH + 1)
        val decoded = HistoryRepository.decodeChecked(oversized)
        assertTrue(decoded is HistoryDecode.Corrupt)
        assertTrue(HistoryRepository.blocksReplacement(decoded, oversized))
        assertEquals(null, HistoryRepository.quarantineFor(decoded, oversized))
    }

    @Test fun quarantineableDamageDoesNotBlockReplacement() {
        val raw = "not json at all"
        val decoded = HistoryRepository.decodeChecked(raw)
        assertFalse(HistoryRepository.blocksReplacement(decoded, raw))
        val healthy = HistoryRepository.encode(listOf(HistoryEntry(1L, "t", "T", "c", "in", "res", 1L)))
        assertFalse(HistoryRepository.blocksReplacement(HistoryRepository.decodeChecked(healthy), healthy))
        assertFalse(HistoryRepository.blocksReplacement(HistoryDecode.Empty, ""))
    }
}
