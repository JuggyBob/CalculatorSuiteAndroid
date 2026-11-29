package com.calcsuite.ui.tools.electrical

import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitCodec
import com.calcsuite.engine.electrical.CircuitExamples
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Disposal must never turn an un-restored empty editor into a repository clear. */
class CircuitDocumentFlushTest {

    /** Records the writes the repository would make, without needing Android. */
    private class FakeStore(initial: String? = null) : CircuitDocumentStore {
        var stored: String? = initial
            private set
        var saveCount = 0
            private set
        var clearCount = 0
            private set

        override suspend fun save(encoded: String) {
            saveCount++
            stored = encoded
        }

        override suspend fun clear() {
            clearCount++
            stored = null
        }
    }

    @Test fun disposeBeforeRestoreLeavesTheSavedCircuitUntouched() = runTest {
        val saved = CircuitCodec.encode(CircuitExamples.byId("mixed")!!.circuit)
        val store = FakeStore(saved)
        val controller = CircuitDocumentController(store)

        // The repository read has not completed: the editor still holds the
        // default empty document at revision 0 when the screen is disposed.
        val result = controller.flush(Circuit(), 0)

        assertEquals(CircuitSaveResult.Superseded, result)
        assertEquals("a dispose before restore must not erase the saved circuit", saved, store.stored)
        assertEquals(0, store.saveCount)
        assertEquals(0, store.clearCount)
    }

    @Test fun aRealClearAfterRestoreStillPersists() = runTest {
        val saved = CircuitCodec.encode(CircuitExamples.byId("mixed")!!.circuit)
        val store = FakeStore(saved)
        val controller = CircuitDocumentController(store)

        val restored = controller.restore(store.stored)
        assertTrue("the saved circuit is restored", restored!!.components.isNotEmpty())

        val cleared = Circuit()
        assertEquals(CircuitSaveResult.Cleared, controller.save(cleared, 1))
        assertNull("the clear is written to the repository", store.stored)

        // Disposal repeats the same revision; the cleared state stays cleared.
        controller.flush(cleared, 1)
        assertNull("the repository stays cleared after disposal", store.stored)
        assertTrue("a clear was actually written", store.clearCount >= 1)
    }

    @Test fun anEditedCircuitIsStillFlushedAfterRestore() = runTest {
        val saved = CircuitCodec.encode(CircuitExamples.byId("mixed")!!.circuit)
        val store = FakeStore(saved)
        val controller = CircuitDocumentController(store)
        controller.restore(saved)

        val edited = CircuitExamples.byId("series")!!.circuit
        assertEquals(CircuitSaveResult.Saved, controller.flush(edited, 1))
        assertEquals(CircuitCodec.encode(edited), store.stored)
        assertEquals(1, store.saveCount)
    }
}
