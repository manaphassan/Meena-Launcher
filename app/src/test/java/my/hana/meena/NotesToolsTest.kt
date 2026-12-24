package my.hana.meena

import my.hana.meena.data.system.NoteRules
import my.hana.meena.data.system.NotesTools
import my.hana.meena.data.system.NotesTools.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class NotesToolsTest {
    @Test fun legacyAndEnhancedRoundTripWithoutDroppingDuplicates() {
        val legacy = List(20) { "same" }
        val notes = NotesTools.decode(NoteRules.encode(legacy))!!
        assertEquals(legacy, notes.map { it.text })
        val all = listOf(Note("* one\nx two", pinned = true, archived = true)) + notes
        assertEquals(all, NotesTools.decode(NotesTools.encode(all)))
    }

    @Test fun searchAndTodayUseTheSamePinnedOrder() {
        val notes = listOf(Note("Alpha"), Note("beta", true), Note("alphabet", archived = true), Note("ALPHA", true))
        assertEquals(listOf(notes[1], notes[3], notes[0]), NotesTools.visible(notes))
        assertEquals(listOf(notes[3], notes[0]), NotesTools.visible(notes, " alpha "))
        assertEquals(listOf(notes[2]), NotesTools.visible(notes, "alpha", true))
    }

    @Test fun mergePreservesBothVersionsAndIsRepeatable() {
        val local = listOf(Note("same"), Note("private", archived = true))
        val incoming = listOf(Note("same"), Note("same"), Note("private"))
        val merged = NotesTools.merge(local, incoming)!!
        assertSame(local.first(), merged.first())
        assertEquals(local + incoming.drop(1), merged)
        assertEquals(merged, NotesTools.merge(merged, incoming))
        assertNull(NotesTools.merge(List(NotesTools.MAX_COUNT) { Note("keep") }, incoming))
    }

    @Test fun rejectsWholeInvalidFileRatherThanTrimmingOrPartiallyImporting() {
        listOf("[\"ok\", 2]", "[\"ok\", \"  \"]", "[] junk", "{\"version\":2,\"notes\":[]}",
            NoteRules.encode(listOf("ok", "a".repeat(501))), NoteRules.encode(listOf("\uD800")),
            NoteRules.encode(List(NotesTools.MAX_COUNT + 1) { "a" })
        ).forEach { assertNull(NotesTools.decode(it)) }
        assertThrows(IllegalArgumentException::class.java) {
            NotesTools.read(ByteArray(NotesTools.MAX_BYTES + 1).inputStream())
        }
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            NotesTools.read(byteArrayOf(-1).inputStream())
        }
    }

    @Test fun todayEditFollowsTheSelectedDuplicateAcrossReorderingAndRejectsStaleCopies() {
        val first = Note("same")
        val selected = first.copy()
        val reordered = listOf(Note("new", pinned = true), first, selected)
        val draft = NotesTools.Draft(selected, "edited")
        val edit = NotesTools.Edit(selected, requireNotNull(draft.noteOrNull()))
        val saved = requireNotNull(edit.applyTo(reordered))
        assertSame(first, saved[1])
        assertEquals("edited", saved[2].text)
        assertNull(edit.applyTo(saved))
        assertNull(edit.applyTo(listOf(first, selected.copy())))
    }

    @Test fun todayRejectsOverflowWithoutLosingTheTailOrChangingFlags() {
        val original = Note("a".repeat(NoteRules.MAX_LENGTH - 1) + "z", pinned = true)
        val draft = NotesTools.Draft(original, "b" + original.text)
        assertNull(draft.noteOrNull())
        assertEquals(original, draft.copy(text = draft.text.drop(1)).noteOrNull())
        assertNull(draft.copy(text = "\uD800").noteOrNull())
    }

    @Test fun pinOnlyEditsAreUnsavedAndKeepArchivedState() {
        val original = Note("  keep\n", archived = true)
        val draft = NotesTools.Draft(original)
        assertEquals(false, draft.dirty)
        assertEquals(true, draft.copy(text = "").dirty)
        val pinned = draft.copy(pinned = true)
        assertEquals(true, pinned.dirty)
        assertEquals(original.copy(pinned = true), pinned.note())
        assertEquals(Note("new", true), NotesTools.Draft(null, "new", true).note())
    }

    @Test fun checklistDoesNotOverflowOrTruncateTheDraft() {
        val full = "a".repeat(NoteRules.MAX_LENGTH)
        assertNull(NotesTools.Draft(null, full).asChecklist())
        assertEquals("* one\nx two", NotesTools.Draft(null, "one\nx two").asChecklist())
    }

    @Test fun archiveAndUndoTargetOnlyTheSelectedDuplicate() {
        val first = Note("same", true)
        val second = first.copy()
        val archive = NotesTools.Edit(second, second.copy(archived = true))
        val saved = archive.applyTo(listOf(first, second))!!
        assertSame(first, NotesTools.visible(saved).single())
        assertEquals(second.copy(archived = true), NotesTools.visible(saved, archived = true).single())
        val restored = archive.undoIn(saved)!!
        assertEquals(listOf(first, second), restored)
        assertSame(first, restored.first())
        assertNull(archive.applyTo(restored))
    }

    @Test fun undoPreservesOtherNotesAndRefusesStaleOrMissingTargets() {
        val original = Note("* task")
        val changed = Note("x task", pinned = true)
        val edit = NotesTools.Edit(original, changed)
        val other = Note("other")
        assertEquals(listOf(other, original), edit.undoIn(listOf(other, changed)))
        assertNull(edit.undoIn(listOf(changed.copy())))
        assertNull(edit.undoIn(listOf(changed.copy(text = "newer"))))
        assertNull(edit.undoIn(emptyList()))
        assertNull(edit.applyTo(listOf(original.copy())))
    }

    @Test fun taskChangesPreserveSpacingAndLineEndings() {
        val note = "first\r\n \r\n  * item\r\n"
        assertEquals("first\r\n \r\n  x item\r\n", NoteRules.toggleLine(note, 1))
        assertEquals("* first\r\n \r\n  * item\r\n", NotesTools.checklist(note))
    }

    @Test fun checklistKeepsDoneItemsAndBlankLines() {
        val text = NotesTools.checklist("one, two\n\nx three\n- four")
        assertEquals("* one, two\n\nx three\n* four", text)
        assertEquals("* one, two\n\n* three\n* four", NoteRules.toggleLine(text, 1))
        assertEquals(text, NotesTools.checklist(text))
    }
}
