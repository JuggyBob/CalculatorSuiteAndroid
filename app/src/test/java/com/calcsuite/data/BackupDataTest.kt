package com.calcsuite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Batch D backup/export: zip round-trip, schema guards, merge logic. */
class BackupDataTest {

    private fun sample() = BackupSnapshot(
        appVersion = "4.0.1",
        exportedAt = 1_700_000_000_000L,
        settings = mapOf("theme_mode" to "Dark", "precision" to "12"),
        favourites = listOf("finance.tip"),
        recents = listOf("finance.tip", "health.bmi"),
        history = listOf(
            HistoryEntry(
                id = 42L, toolId = "finance.tip", toolTitle = "Tip", category = "Finance",
                input = "100", result = "15", timestamp = 1_700_000_000L,
                values = mapOf("amount" to "100"),
            ),
        ),
        presets = listOf(
            CircuitPreset(
                id = "p1", toolId = BackupSnapshot.CIRCUIT_TOOL_ID, name = "Lab",
                encoded = "v2:...", createdAt = 1L, updatedAt = 2L,
            ),
        ),
        currentCircuit = "v2:current",
    )

    @Test fun zipRoundTripPreservesEverySection() {
        val snapshot = sample()
        val bytes = ByteArrayOutputStream().also { BackupIO.writeZip(it, snapshot) }.toByteArray()
        val restored = BackupIO.readZip(ByteArrayInputStream(bytes))
        assertEquals(snapshot.appVersion, restored.appVersion)
        assertEquals(snapshot.exportedAt, restored.exportedAt)
        assertEquals(snapshot.settings, restored.settings)
        assertEquals(snapshot.favourites, restored.favourites)
        assertEquals(snapshot.recents, restored.recents)
        assertEquals(snapshot.history, restored.history)
        assertEquals(snapshot.presets, restored.presets)
        assertEquals(snapshot.currentCircuit, restored.currentCircuit)
    }

    @Test fun futureSchemaVersionIsRefused() {
        val future = sample().copy(schemaVersion = BackupSnapshot.CURRENT_SCHEMA_VERSION + 1)
        val bytes = ByteArrayOutputStream().also { BackupIO.writeZip(it, future) }.toByteArray()
        try {
            BackupIO.readZip(ByteArrayInputStream(bytes))
            fail("a newer schema must be refused, not half-imported")
        } catch (expected: BackupException) {
            assertTrue(expected.message!!.contains("newer"))
        }
    }

    @Test fun nonBackupFileIsRefused() {
        val bytes = "not a zip".toByteArray()
        try {
            BackupIO.readZip(ByteArrayInputStream(bytes))
            fail("a non-backup file must be refused")
        } catch (expected: BackupException) {
            assertTrue(expected.message!!.contains("not a CalcSuite backup"))
        }
    }

    @Test fun mergeHistoryUnionsByIdNewestFirst() {
        val current = listOf(
            HistoryEntry(1L, "a", "A", "C", "i1", "r1", 100L, emptyMap()),
        )
        val imported = listOf(
            HistoryEntry(1L, "a", "A", "C", "changed", "changed", 200L, emptyMap()),
            HistoryEntry(2L, "b", "B", "C", "i2", "r2", 300L, emptyMap()),
        )
        val merged = BackupMerge.mergeHistory(current, imported)
        assertEquals(listOf(2L, 1L), merged.map { it.id })
        assertEquals("r1", merged.first { it.id == 1L }.result)
    }

    @Test fun mergeIdsKeepsCurrentOrderThenExtras() {
        assertEquals(
            listOf("a", "b", "c"),
            BackupMerge.mergeIds(listOf("a", "b"), listOf("b", "c", "a")),
        )
    }

    @Test fun missingSectionsDefaultToEmpty() {
        assertEquals(emptyMap<String, String>(), BackupJson.parseSettings(null))
        assertEquals(emptyList<HistoryEntry>(), BackupJson.parseHistory(null))
        assertEquals(
            emptyList<CircuitPreset>() to null,
            BackupJson.parseCircuits(null),
        )
    }
}
