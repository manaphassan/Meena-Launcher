package my.hana.meena

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.NoteRules
import my.hana.meena.data.system.NotesTools
import my.hana.meena.data.system.SecureFields
import my.hana.meena.data.system.SecureRead
import my.hana.meena.data.system.SharedPrefsStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotesRoundTripTest {
    @Test fun legacyEncryptedNotesSurviveArchiveUndoAndReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa-legacy-notes-${UUID.randomUUID()}"
        fun store() = SharedPrefsStore(context.getSharedPreferences(name, Context.MODE_PRIVATE))
        val cipher = KeystoreSecretsManager.fieldCipher
        fun reopen(): List<NotesTools.Note> {
            val saved = SecureFields.read(store(), cipher, "enc", "plain") as SecureRead.Value
            return requireNotNull(NotesTools.decode(requireNotNull(saved.text)))
        }
        val legacy = listOf("same", "same", "* task\nx done")
        try {
            assertTrue(SecureFields.write(store(), cipher, "enc", "plain", NoteRules.encode(legacy)))
            val encrypted = store().get("enc")
            val loaded = reopen()
            assertEquals(legacy, loaded.map { it.text })
            assertEquals(encrypted, store().get("enc"))
            val edit = NotesTools.Edit(loaded[1], loaded[1].copy(archived = true))
            val archived = requireNotNull(edit.applyTo(loaded))
            assertTrue(SecureFields.write(store(), cipher, "enc", "plain", NotesTools.encode(archived)))
            assertEquals(listOf(false, true, false), reopen().map { it.archived })
            val restored = requireNotNull(edit.undoIn(archived))
            assertTrue(SecureFields.write(store(), cipher, "enc", "plain", NotesTools.encode(restored)))
            assertEquals(loaded, reopen())
            assertNull(store().get("plain"))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }
    @Test fun encryptedNotesRetainFlagsAndChecklistAcrossExportAndMerge() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa-notes-${UUID.randomUUID()}"
        fun store() = SharedPrefsStore(context.getSharedPreferences(name, Context.MODE_PRIVATE))
        val cipher = KeystoreSecretsManager.fieldCipher
        val notes = listOf(
            NotesTools.Note("archive fixture", archived = true),
            NotesTools.Note("* test task\nx done", pinned = true)
        )
        try {
            assertTrue(SecureFields.write(store(), cipher, "enc", "plain", NotesTools.encode(notes)))
            assertNull(store().get("plain"))
            assertFalse(requireNotNull(store().get("enc")).contains("test task"))
            val read = SecureFields.read(store(), cipher, "enc", "plain") as SecureRead.Value
            val exported = requireNotNull(read.text).byteInputStream().use(NotesTools::read)
            val imported = requireNotNull(NotesTools.decode(exported))
            val merged = requireNotNull(NotesTools.merge(listOf(notes.first()), imported))
            assertEquals(notes, merged)
            assertEquals(listOf(notes.last()), NotesTools.visible(merged, "task"))
            assertEquals(listOf(notes.first()), NotesTools.visible(merged, archived = true))
            assertEquals(merged, NotesTools.merge(merged, imported))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }
}
