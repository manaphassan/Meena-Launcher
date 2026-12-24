package my.hana.meena.data.system

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Rules for the notes widget, kept free of Android so they can be unit-tested. */
object NoteRules {
    const val MAX_LENGTH = 500
    const val MAX_NOTES = 20

    /** Trimmed note text, or null when there is nothing to save. */
    fun clean(input: String): String? = input.trim().take(MAX_LENGTH).trim().ifEmpty { null }

    /** Legacy capped projection only. Never use this to persist notes. */
    fun add(notes: List<String>, note: String): List<String> = (listOf(note) + notes).take(MAX_NOTES)

    fun remove(notes: List<String>, index: Int): List<String> =
        if (index in notes.indices) notes.filterIndexed { i, _ -> i != index } else notes

    /** Swaps the note at [index] for [input]; null when the edit is empty or the note is gone. */
    fun replace(notes: List<String>, index: Int, input: String): List<String>? {
        if (index !in notes.indices) return null
        val note = clean(input) ?: return null
        return notes.toMutableList().also { it[index] = note }
    }

    /** Bullet-journal line types: a prefix decides how the line looks. */
    enum class LineType { Plain, Bullet, Task, Done }

    /** List lines are stored as plain text starting with this, so saved notes keep their format. */
    const val BULLET = "- "
    /** Task lines start with this; tap to mark done. */
    const val TASK = "* "
    /** Done lines start with this; tap to undo. */
    const val DONE = "x "

    /** True when every line of [note] has a marker (bullet, task or done). */
    fun isList(note: String): Boolean {
        val lines = note.lines().filter { it.isNotBlank() }
        return lines.isNotEmpty() && lines.all {
            val t = it.trimStart()
            t.startsWith(BULLET) || t.startsWith(TASK) || t.startsWith(DONE)
        }
    }

    /**
     * One list line per line of the note. A single line is split at commas and semicolons
     * first, so "milk, eggs, bread" becomes three lines.
     */
    fun toList(note: String): String {
        val lines = note.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val items =
            if (lines.size == 1) lines.single().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() } else lines
        return items.joinToString("\n") { BULLET + stripMarker(it) }
    }

    /** Plain lines again, one per list line. */
    fun toText(note: String): String =
        note.lines().joinToString("\n") { line -> stripMarker(line.trimStart()).ifEmpty { line } }

    /** Strips any leading marker and trims. Returns the bare text, or empty when there was nothing. */
    private fun stripMarker(line: String): String {
        val t = line.trimStart()
        return when {
            t.startsWith(BULLET) -> t.removePrefix(BULLET).trim()
            t.startsWith(TASK) -> t.removePrefix(TASK).trim()
            t.startsWith(DONE) -> t.removePrefix(DONE).trim()
            else -> t
        }
    }

    /** Lines to draw: the text and its bullet-journal type. */
    fun lines(note: String): List<Pair<String, LineType>> =
        note.lines().filter { it.isNotBlank() }.map { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith(DONE) -> trimmed.removePrefix(DONE).trim() to LineType.Done
                trimmed.startsWith(TASK) -> trimmed.removePrefix(TASK).trim() to LineType.Task
                trimmed.startsWith(BULLET) -> trimmed.removePrefix(BULLET).trim() to LineType.Bullet
                else -> line to LineType.Plain
            }
        }

    // Transform only line content: imported notes may have mixed line endings.
    private val lineContent = Regex("[^\r\n]+")

    internal fun mapLines(note: String, transform: (String) -> String): String =
        lineContent.replace(note) { match ->
            val line = match.value
            val item = line.trimStart()
            if (item.isEmpty()) line else line.take(line.length - item.length) + transform(item)
        }

    /** The index follows the nonblank lines rendered by NoteText. */
    fun toggleLine(note: String, lineIndex: Int): String {
        var index = 0
        return mapLines(note) { item ->
            when {
                index++ != lineIndex -> item
                item.startsWith(TASK) -> DONE + item.removePrefix(TASK)
                item.startsWith(DONE) -> TASK + item.removePrefix(DONE)
                else -> item
            }
        }
    }

    /** A short title for a calendar reminder: the first line, without the list mark. */
    fun title(note: String, max: Int = 60): String =
        lines(note).firstOrNull()?.first?.take(max)?.trim().orEmpty()

    // ── Inline markdown ──────────────────────────────────────────────────────

    /** Position and type of one inline formatting span in a note line. */
    data class InlineSpan(
        /** Index of the opening marker in the raw text. */
        val rawStart: Int,
        /** Index past the closing marker in the raw text. */
        val rawEnd: Int,
        /** Index of the first content character (after the opening marker). */
        val contentStart: Int,
        /** Index past the last content character (before the closing marker). */
        val contentEnd: Int,
        val type: InlineType
    )

    /** Inline formatting types. */
    enum class InlineType { Bold, Italic, Code }

    /**
     * Returns inline formatting spans found in [text], in order:
     *   **word**  → Bold   (double asterisk)
     *   _word_    → Italic (underscore; single asterisk is the BuJo task marker)
     *   `word`    → Code   (backtick)
     *
     * Unclosed markers produce no span. Spans do not nest.
     * [InlineSpan.rawStart]..[rawEnd) covers marker + content + marker.
     * [InlineSpan.contentStart]..[contentEnd) covers visible content only.
     */
    fun inlineSpans(text: String): List<InlineSpan> {
        val spans = mutableListOf<InlineSpan>()
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val close = text.indexOf("**", i + 2)
                    if (close != -1) {
                        spans.add(InlineSpan(i, close + 2, i + 2, close, InlineType.Bold))
                        i = close + 2
                    } else i++
                }
                text[i] == '_' && i + 1 < text.length && text[i + 1] != ' ' -> {
                    val close = text.indexOf('_', i + 1)
                    if (close > i + 1) {
                        spans.add(InlineSpan(i, close + 1, i + 1, close, InlineType.Italic))
                        i = close + 1
                    } else i++
                }
                text[i] == '`' && i + 1 < text.length -> {
                    val close = text.indexOf('`', i + 1)
                    if (close != -1) {
                        spans.add(InlineSpan(i, close + 1, i + 1, close, InlineType.Code))
                        i = close + 1
                    } else i++
                }
                else -> i++
            }
        }
        return spans
    }

    fun encode(notes: List<String>): String = Json.encodeToString(ListSerializer(String.serializer()), notes)

    /** Null when the saved text isn't a list of notes. */
    fun decode(saved: String): List<String>? =
        runCatching { Json.decodeFromString(ListSerializer(String.serializer()), saved) }.getOrNull()
}

/** Encrypted on device. Only an explicit backup or export should request plaintext. */
object NotesRepository {
    private const val PREFS_NAME = "meena_notes"
    private const val KEY_ENC = "notes_enc"
    private const val KEY_PLAIN = "notes_plain" // never written; SecureFields wants a legacy key

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)


    /** True when saved notes exist but this phone can't decrypt them; writes are refused so they aren't lost. */
    private val _unreadable = MutableStateFlow(false)
    val unreadable: StateFlow<Boolean> = _unreadable.asStateFlow()

    private val _entries = MutableStateFlow<List<NotesTools.Note>>(emptyList())
    internal val entries = _entries.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    internal val loaded = _loaded.asStateFlow()

    private val _recentEdit = MutableStateFlow<NotesTools.Edit?>(null)
    internal val recentEdit = _recentEdit.asStateFlow()

    private fun store(context: Context) =
        SharedPrefsStore(context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun load(context: Context) {
        if (!_loaded.value) scope.launch { ensureLoaded(context) }
    }

    @Synchronized
    private fun ensureLoaded(context: Context): Boolean {
        if (!_loaded.value) {
            val list = try {
                when (val read = SecureFields.read(store(context), KeystoreSecretsManager.fieldCipher, KEY_ENC, KEY_PLAIN)) {
                    SecureRead.Unreadable -> null
                    is SecureRead.Value -> if (read.text == null) emptyList() else NotesTools.decode(read.text)
                }
            } catch (_: Exception) {
                null
            }
            _unreadable.value = list == null
            if (list != null) _entries.value = list
            _loaded.value = true
        }
        return !_unreadable.value
    }

    fun add(context: Context, input: String): Boolean {
        val note = NotesTools.Draft(null, input.trim()).noteOrNull() ?: return false
        return insert(context, note)
    }

    @Synchronized
    internal fun insert(context: Context, note: NotesTools.Note): Boolean {
        if (!_loaded.value || _entries.value.size >= NotesTools.MAX_COUNT) return false
        return save(context, listOf(note) + _entries.value)
    }

    internal fun update(context: Context, original: NotesTools.Note, input: String): NotesTools.Note? {
        val changed = NotesTools.Draft(original, input).noteOrNull() ?: return null
        if (!replace(context, original, changed)) return null
        return if (changed == original) original else changed
    }

    /** Match the exact displayed snapshot, so a stale edit cannot overwrite a newer one or a duplicate. */
    @Synchronized
    internal fun replace(context: Context, original: NotesTools.Note, changed: NotesTools.Note): Boolean {
        val edit = NotesTools.Edit(original, changed)
        val updated = edit.applyTo(_entries.value) ?: return false
        return save(context, updated, edit)
    }

    @Synchronized
    internal fun undo(context: Context, edit: NotesTools.Edit): Boolean {
        if (_recentEdit.value !== edit) return false
        return save(context, edit.undoIn(_entries.value) ?: return false)
    }

    /** Contains active and archived notes. Null means unreadable, never an empty backup. */
    internal suspend fun exportForBackup(context: Context): String? = withContext(Dispatchers.IO) {
        if (ensureLoaded(context)) NotesTools.encode(_entries.value) else null
    }

    /** Validate before applying. Returns added count (including zero), or null on refusal/failure. */
    internal suspend fun importForBackup(context: Context, raw: String): Int? = withContext(Dispatchers.IO) {
        val incoming = NotesTools.decode(raw) ?: return@withContext null
        synchronized(this@NotesRepository) {
            if (!ensureLoaded(context)) return@synchronized null
            val local = _entries.value
            val merged = NotesTools.merge(local, incoming) ?: return@synchronized null
            if (save(context, merged)) merged.size - local.size else null
        }
    }

    // Call only under the repository lock. Publish after commit, never from competing queued writes.
    private fun save(context: Context, updated: List<NotesTools.Note>, edit: NotesTools.Edit? = null): Boolean {
        if (!_loaded.value || _unreadable.value) return false
        if (updated == _entries.value) return true
        val saved = try {
            SecureFields.write(store(context), KeystoreSecretsManager.fieldCipher, KEY_ENC, KEY_PLAIN,
                NotesTools.encode(updated))
        } catch (_: Exception) {
            false
        }
        if (saved) {
            _entries.value = updated
            _recentEdit.value = edit
        }
        return saved
    }
}
