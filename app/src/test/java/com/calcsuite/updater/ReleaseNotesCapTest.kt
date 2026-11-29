package com.calcsuite.updater

import org.junit.Assert.assertTrue
import org.junit.Test

/** Remote release notes are bounded before they are parsed and composed. */
class ReleaseNotesCapTest {

    @Test fun aHugeDocumentIsBounded() {
        val notes = ("- a line of release notes\n").repeat(1_000)
        val blocks = ReleaseNotes.parse(notes)
        assertTrue("block count is capped", blocks.size <= ReleaseNotes.MAX_BLOCKS)
        assertTrue("blocks were read", blocks.isNotEmpty())
    }

    @Test fun anOversizedSingleLineIsTruncated() {
        val notes = "x".repeat(ReleaseNotes.MAX_NOTE_CHARS + 500)
        val blocks = ReleaseNotes.parse(notes)
        assertTrue(blocks.size == 1)
        val text = (blocks.first() as NoteBlock.Paragraph).spans.joinToString("") { it.text }
        assertTrue(text.length <= ReleaseNotes.MAX_NOTE_CHARS)
    }
}
