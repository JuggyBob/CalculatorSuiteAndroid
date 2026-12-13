package com.calcsuite.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal

/**
 * Batch J slice 26 regressions: 26-F1 history lossy-decode quarantine,
 * 26-F2 DataStore IO failures on History/Currency paths, 26-F3 preset
 * write admission mirroring read rules. Each test names its finding;
 * before the fix a lossy decode reported healthy, writes and the cached
 * flow threw, and admission admitted rows a read would skip.
 */
class BatchJSlice26Test {

    private val historyKey = stringPreferencesKey("history_v1")
    private val historyBackupKey = stringPreferencesKey("history_v1_corrupt_backup")

    private fun entry(id: Long) = HistoryEntry(
        id = id,
        toolId = "t",
        toolTitle = "T",
        category = "c",
        input = "in",
        result = "res",
        timestamp = id,
    )

    /** One blank and one non-string value dropped, one non-object element dropped. */
    private fun lossyHistoryRaw(): String =
        "[{\"id\":1,\"toolId\":\"t\",\"toolTitle\":\"T\",\"category\":\"c\"," +
            "\"input\":\"in\",\"result\":\"res\",\"timestamp\":1," +
            "\"values\":{\"a\":\"1\",\"b\":\"\",\"c\":123}}," +
            "\"two\"," +
            "{\"id\":2,\"toolId\":\"t\",\"toolTitle\":\"T\",\"category\":\"c\"," +
            "\"input\":\"in2\",\"result\":\"res2\",\"timestamp\":2}]"

    // ------------------------------------------------------------ 26-F1

    @Test fun decodeCountsDroppedElementsAndValuesFinding26F1() {
        val decoded = HistoryRepository.decodeChecked(lossyHistoryRaw())
        assertTrue(decoded is HistoryDecode.Valid)
        val valid = decoded as HistoryDecode.Valid
        assertEquals(2, valid.entries.size)
        assertEquals(3, valid.skipped)
        assertEquals(mapOf("a" to "1"), valid.entries[0].values)
    }

    @Test fun decodeCountsEntriesBeyondCapFinding26F1() {
        val many = (1L..600L).map { entry(it) }
        val decoded = HistoryRepository.decodeChecked(HistoryRepository.encode(many))
        assertTrue(decoded is HistoryDecode.Valid)
        val valid = decoded as HistoryDecode.Valid
        assertEquals(HistoryLimits.MAX_ENTRIES, valid.entries.size)
        assertEquals(100, valid.skipped)
    }

    @Test fun decodeCountsValuesBeyondCapFinding26F1() {
        val stored = entry(1L).copy(
            values = (0 until HistoryLimits.MAX_VALUES_PER_ENTRY + 5).associate { "k$it" to "v" },
        )
        val decoded = HistoryRepository.decodeChecked(HistoryRepository.encode(listOf(stored)))
        assertTrue(decoded is HistoryDecode.Valid)
        val valid = decoded as HistoryDecode.Valid
        assertEquals(HistoryLimits.MAX_VALUES_PER_ENTRY, valid.entries.single().values.size)
        assertEquals(5, valid.skipped)
    }

    @Test fun lossyDecodeIsQuarantinedBeforeAddOverwritesFinding26F1() = runTest {
        val raw = lossyHistoryRaw()
        val store = FakePreferencesDataStore(
            preferencesOf(historyKey to raw, historyBackupKey to "earlier-backup"),
        )
        val repository = HistoryRepository(store)
        assertTrue("lossy decode surfaces as corrupt", repository.corruptHistory.first())

        repository.add(entry(99L))

        val prefs = store.current()
        assertEquals(raw, prefs[historyBackupKey])
        val kept = HistoryRepository.decode(prefs[historyKey] ?: "")
        assertEquals(listOf(99L, 1L, 2L), kept.map { it.id })
    }

    @Test fun lossyDecodeIsQuarantinedBeforeRemoveOverwritesFinding26F1() = runTest {
        val raw = lossyHistoryRaw()
        val store = FakePreferencesDataStore(preferencesOf(historyKey to raw))
        val repository = HistoryRepository(store)

        repository.remove(1L)

        assertEquals(raw, store.current()[historyBackupKey])
        val kept = HistoryRepository.decode(store.current()[historyKey] ?: "")
        assertEquals(listOf(2L), kept.map { it.id })
    }

    @Test fun healthyDecodeDoesNotOverwriteEarlierBackupFinding26F1() = runTest {
        val store = FakePreferencesDataStore(
            preferencesOf(
                historyKey to HistoryRepository.encode(listOf(entry(1L))),
                historyBackupKey to "keep-me",
            ),
        )
        val repository = HistoryRepository(store)
        assertFalse(repository.corruptHistory.first())

        repository.add(entry(2L))

        assertEquals("keep-me", store.current()[historyBackupKey])
    }

    @Test fun quarantineDecisionsFinding26F1() {
        val raw = lossyHistoryRaw()
        val decoded = HistoryRepository.decodeChecked(raw)
        assertEquals(raw, HistoryRepository.quarantineFor(decoded, raw))

        val healthyRaw = HistoryRepository.encode(listOf(entry(1L)))
        val healthy = HistoryRepository.decodeChecked(healthyRaw)
        assertEquals(0, (healthy as HistoryDecode.Valid).skipped)
        assertEquals(null, HistoryRepository.quarantineFor(healthy, healthyRaw))
        assertEquals(null, HistoryRepository.quarantineFor(HistoryDecode.Empty, ""))

        val corruptRaw = "not json at all"
        assertEquals(corruptRaw, HistoryRepository.quarantineFor(HistoryDecode.Corrupt, corruptRaw))
        assertEquals(null, HistoryRepository.quarantineRaw("   "))
        assertEquals(
            null,
            HistoryRepository.quarantineRaw("x".repeat(HistoryLimits.MAX_BACKUP_RAW_LENGTH + 1)),
        )
    }

    // ------------------------------------------------------------ 26-F2

    @Test fun historyWritesDegradeOnStorageFailureFinding26F2() = runTest {
        val store = FakePreferencesDataStore(failure = IOException("disk full"))
        val repository = HistoryRepository(store)

        // None of these may throw: a failed write loses that write only.
        repository.add(entry(1L))
        repository.addCopy("answer")
        repository.remove(1L)
        repository.replaceAll(listOf(entry(2L)))
        repository.discardBackup()
        repository.clear()
    }

    @Test fun historyCancellationStillPropagatesFinding26F2() = runTest {
        val store = FakePreferencesDataStore(failure = CancellationException("cancelled"))
        val repository = HistoryRepository(store)
        var propagated = false
        try {
            repository.add(entry(1L))
        } catch (e: CancellationException) {
            propagated = true
        }
        assertTrue(propagated)
    }

    private val ratesSnapshot = RatesSnapshot(
        base = "USD",
        rates = mapOf("EUR" to BigDecimal("0.92")),
        fetchedAtMillis = 1_700_000_000_000L,
        providerUpdatedAtMillis = 1_699_833_600_000L,
        sourceLabel = RateParser.SOURCE_LABEL,
    )

    @Test fun cachedEmitsNullWhenStoreDataFailsFinding26F2() = runTest {
        val repository = CurrencyRepository(FakePreferencesDataStore(failData = true))
        assertNull(repository.cached.first())
    }

    @Test fun cachedEmitsTheStoredSnapshotFinding26F2() = runTest {
        val repository = CurrencyRepository(FakePreferencesDataStore())
        assertTrue(repository.storeSnapshot(ratesSnapshot) is CalcResult.Ok)

        val cached = repository.cached.first()
        assertEquals("USD", cached?.base)
        assertEquals(0, cached!!.rates["EUR"]!!.compareTo(BigDecimal("0.92")))
    }

    @Test fun storeSnapshotReportsStorageFailureAsErrorFinding26F2() = runTest {
        val repository = CurrencyRepository(
            FakePreferencesDataStore(failure = IOException("corrupt store")),
        )
        val result = repository.storeSnapshot(ratesSnapshot)
        assertTrue(result is CalcResult.Err)
        val error = (result as CalcResult.Err).error
        assertEquals(ErrorKind.Unavailable, error.kind)
        assertTrue(error.message.contains("could not be saved"))
    }

    @Test fun storeSnapshotCancellationStillPropagatesFinding26F2() = runTest {
        val repository = CurrencyRepository(
            FakePreferencesDataStore(failure = CancellationException("cancelled")),
        )
        var propagated = false
        try {
            repository.storeSnapshot(ratesSnapshot)
        } catch (e: CancellationException) {
            propagated = true
        }
        assertTrue(propagated)
    }

    // ------------------------------------------------------------ 26-F3

    private fun preset(
        id: String = "1",
        toolId: String = "other.electrical_circuits",
        name: String = "Lab",
        encoded: String = "v2",
        createdAt: Long = 1_000L,
        updatedAt: Long = 2_000L,
    ) = CircuitPreset(id, toolId, name, encoded, createdAt, updatedAt)

    @Test fun admissionRefusesTheBugScenarioPresetFinding26F3() {
        // saveAs("BAD ID!", 61-char name, "", now) used to return Saved for a
        // row the next decode skipped.
        val candidate = preset(
            toolId = "BAD ID!",
            name = "x".repeat(PresetLimits.MAX_NAME_LENGTH + 1),
            encoded = "",
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L,
        )
        assertEquals(PresetError.DECODE, PresetWriteAdmission.errorFor(listOf(candidate)))

        val decoded = PresetDocument.decodeChecked(PresetDocument.encode(listOf(candidate)))
        assertTrue(decoded is PresetDecode.Valid)
        val valid = decoded as PresetDecode.Valid
        assertEquals(1, valid.skipped)
        assertTrue(valid.presets.isEmpty())
    }

    @Test fun admissionRejectsInvalidToolIdsFinding26F3() {
        for (toolId in listOf("BAD ID!", "Bad/Id", "", "UPPER")) {
            assertEquals(
                "toolId <$toolId> must be refused",
                PresetError.DECODE,
                PresetWriteAdmission.errorFor(listOf(preset(toolId = toolId))),
            )
        }
    }

    @Test fun admissionRejectsBadNamesFinding26F3() {
        val badNames = listOf(
            "",
            "   ",
            "x".repeat(PresetLimits.MAX_NAME_LENGTH + 1),
            "bad\u0001name",
        )
        for (name in badNames) {
            assertEquals(
                PresetError.DECODE,
                PresetWriteAdmission.errorFor(listOf(preset(name = name))),
            )
        }
    }

    @Test fun admissionRejectsBlankEncodedFinding26F3() {
        for (encoded in listOf("", "   ")) {
            assertEquals(
                PresetError.DECODE,
                PresetWriteAdmission.errorFor(listOf(preset(encoded = encoded))),
            )
        }
    }

    @Test fun admissionRejectsImplausibleTimestampsFinding26F3() {
        val beyondPlausible = 100_000_000_000_001L
        val candidates = listOf(
            preset(createdAt = 0L),
            preset(updatedAt = 0L),
            preset(createdAt = -1L),
            preset(updatedAt = beyondPlausible),
        )
        for (candidate in candidates) {
            assertEquals(
                PresetError.DECODE,
                PresetWriteAdmission.errorFor(listOf(candidate)),
            )
        }
    }

    @Test fun admissionRejectsBadAndDuplicateIdsFinding26F3() {
        assertEquals(
            PresetError.DECODE,
            PresetWriteAdmission.errorFor(listOf(preset(id = ""))),
        )
        assertEquals(
            PresetError.DECODE,
            PresetWriteAdmission.errorFor(listOf(preset(id = "x".repeat(129)))),
        )
        assertEquals(
            PresetError.DECODE,
            PresetWriteAdmission.errorFor(
                listOf(preset(id = "dup"), preset(id = "dup", name = "Other")),
            ),
        )
    }

    @Test fun admissionStillAdmitsBoundaryValuesFinding26F3() {
        assertNull(PresetWriteAdmission.errorFor(listOf(preset())))
        assertNull(
            PresetWriteAdmission.errorFor(
                listOf(
                    preset(
                        id = "x".repeat(128),
                        name = "x".repeat(PresetLimits.MAX_NAME_LENGTH),
                        createdAt = 1L,
                        updatedAt = 100_000_000_000_000L,
                    ),
                ),
            ),
        )
    }
}

/** In-memory [DataStore] whose edits/data can be made to fail, for IO-path tests. */
private class FakePreferencesDataStore(
    initial: Preferences = preferencesOf(),
    private val failure: Throwable? = null,
    private val failData: Boolean = false,
) : DataStore<Preferences> {

    private val state = MutableStateFlow(initial)

    override val data: Flow<Preferences> = if (failData) {
        flow<Preferences> { throw IOException("corrupt store") }
    } else {
        state
    }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        failure?.let { throw it }
        val updated = transform(state.value)
        state.value = updated
        return updated
    }

    fun current(): Preferences = state.value
}
