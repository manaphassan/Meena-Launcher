package my.hana.meena.data.system

import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.serialization.Serializable

import kotlinx.serialization.json.Json

internal object NotesTools {
    // Even 500 notes made entirely of six-byte JSON escapes fit in one transfer.
    const val MAX_COUNT = 500
    const val MAX_BYTES = 2 * 1024 * 1024

    @Serializable
    data class Note(val text: String, val pinned: Boolean = false, val archived: Boolean = false) {
        init {
            require(text.length <= NoteRules.MAX_LENGTH && text.isNotBlank())
            text.encodeToByteArray(throwOnInvalidSequence = true)
        }
    }

    data class Draft(
        val original: Note?,
        val text: String = original?.text.orEmpty(),
        val pinned: Boolean = original?.pinned ?: false
    ) {
        val dirty get() = text != original?.text.orEmpty() || pinned != (original?.pinned ?: false)
        val valid get() = text.isNotBlank() && text.length <= NoteRules.MAX_LENGTH

        fun note() = Note(text, pinned, archived = original?.archived ?: false)

        fun noteOrNull(): Note? = try {
            if (valid) note() else null
        } catch (_: java.nio.charset.CharacterCodingException) {
            null
        }

        fun asChecklist(): String? = if (!valid) null else checklist(text).takeIf {
            it.length <= NoteRules.MAX_LENGTH
        }
    }

    // Identity distinguishes duplicates. Undo creates a fresh revision, never reviving a stale editor.
    class Edit(private val before: Note, private val after: Note) {
        fun applyTo(notes: List<Note>) = replace(notes, before, after)
        fun undoIn(notes: List<Note>) = replace(notes, after, before.copy())

        private fun replace(notes: List<Note>, target: Note, replacement: Note): List<Note>? {
            val index = notes.indexOfFirst { it === target }
            if (index < 0) return null
            return notes.toMutableList().also { it[index] = replacement }
        }
    }

    @Serializable
    private data class Document(val version: Int, val notes: List<Note>)

    fun visible(notes: List<Note>, query: String = "", archived: Boolean = false): List<Note> {
        val term = query.trim()
        return notes.filter { it.archived == archived && it.text.contains(term, ignoreCase = true) }
            .sortedByDescending { it.pinned }
    }

    fun checklist(text: String): String = NoteRules.mapLines(text) { item ->
        if (item.startsWith(NoteRules.DONE) || item.startsWith(NoteRules.TASK)) item
        else NoteRules.TASK + item.removePrefix(NoteRules.BULLET)
    }

    fun encode(notes: List<Note>): String {
        require(notes.size <= MAX_COUNT)
        return Json.encodeToString(Document.serializer(), Document(1, notes))
    }

    /** Legacy encrypted arrays are read in place. Never rewrite on load or recover a partial list. */
    fun decode(raw: String): List<Note>? {
        if (raw.length > MAX_BYTES) return null
        return try {
            val notes = if (raw.firstOrNull { !it.isWhitespace() } == '[') {
                NoteRules.decode(raw)?.map { Note(it) } ?: return null
            } else {
                val document = Json.decodeFromString(Document.serializer(), raw)
                if (document.version != 1) return null
                document.notes
            }
            notes.takeIf { it.size <= MAX_COUNT }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: java.nio.charset.CharacterCodingException) {
            null
        }
    }

    fun read(input: InputStream): String {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(count > 0 && bytes.size() + count <= MAX_BYTES)
            bytes.write(buffer, 0, count)
        }
        return bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
    }

    /** Match each local copy at most once, including its flags. Reimporting the same file adds nothing. */
    fun merge(local: List<Note>, incoming: List<Note>): List<Note>? {
        val remaining = local.groupingBy { it }.eachCount().toMutableMap()
        val additions = incoming.filter { note ->
            val count = remaining[note] ?: 0
            if (count > 0) remaining[note] = count - 1
            count == 0
        }
        return if (local.size + additions.size <= MAX_COUNT) local + additions else null
    }
}
