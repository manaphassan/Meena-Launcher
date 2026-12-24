package my.hana.meena.ui.hubs

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.system.NoteRules
import my.hana.meena.data.system.NotesRepository
import my.hana.meena.data.system.NotesTools
import my.hana.meena.data.system.NotesTools.Note
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroDialog
import my.hana.meena.ui.components.NoteText
import my.hana.meena.ui.components.metroClickable

private sealed interface NotesPrompt {
    object Import : NotesPrompt
    object Export : NotesPrompt
    object Discard : NotesPrompt
    class Undo(val edit: NotesTools.Edit) : NotesPrompt
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val hidden by my.hana.meena.data.system.PrivacyVeil.hidden.collectAsState()
    val scope = rememberCoroutineScope()
    val entries by NotesRepository.entries.collectAsState()
    val loaded by NotesRepository.loaded.collectAsState()
    val unreadable by NotesRepository.unreadable.collectAsState()
    LaunchedEffect(context) { NotesRepository.load(context) }

    var archived by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val recentEdit by NotesRepository.recentEdit.collectAsState()
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf<NotesTools.Draft?>(null) }
    var prompt by remember { mutableStateOf<NotesPrompt?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val visible = remember(entries, query, archived) { NotesTools.visible(entries, query, archived) }

    fun closeEditor() {
        draft = null
        message = null
    }
    fun back() {
        if (busy) return
        when {
            draft?.dirty == true -> prompt = NotesPrompt.Discard
            draft != null -> closeEditor()
            query.isNotEmpty() -> query = ""
            archived -> archived = false
            else -> onBack()
        }
    }
    BackHandler { back() }

    fun perform(failure: Int, saving: NotesTools.Draft? = null, work: suspend () -> String?) {
        if (busy || hidden || draft !== saving) return
        busy = true
        message = null
        scope.launch {
            try {
                message = withContext(Dispatchers.IO) { work() }
                if (saving != null && draft === saving) {
                    closeEditor()
                    if (saving.original == null || !saving.text.contains(query.trim(), ignoreCase = true)) query = ""
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = if (failure == R.string.notes_tools_export_failed) resources.getString(failure)
                    else resources.getString(failure, NotesTools.MAX_COUNT)
            } finally {
                busy = false
            }
        }
    }

    fun change(note: Note, changed: Note) = perform(R.string.notes_tools_save_failed) {
        check(NotesRepository.replace(context, note, changed))
        null
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perform(R.string.notes_tools_import_failed) {
            require(uri.scheme == "content")
            val raw = checkNotNull(context.contentResolver.openInputStream(uri)).use(NotesTools::read)
            val count = checkNotNull(NotesRepository.importForBackup(context, raw))
            resources.getString(R.string.notes_tools_imported, count)
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) perform(R.string.notes_tools_export_failed) {
            require(uri.scheme == "content")
            val raw = checkNotNull(NotesRepository.exportForBackup(context))
            checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(raw.encodeToByteArray()) }
            resources.getString(R.string.notes_tools_exported)
        }
    }
    prompt?.takeIf { !hidden || it == NotesPrompt.Discard }?.let { action ->
        MetroDialog(
            title = stringResource(when (action) {
                NotesPrompt.Import -> R.string.notes_tools_import
                NotesPrompt.Export -> R.string.notes_tools_export
                NotesPrompt.Discard -> R.string.notes_tools_unsaved
                is NotesPrompt.Undo -> R.string.notes_tools_undo
            }),
            message = stringResource(when (action) {
                NotesPrompt.Import -> R.string.notes_tools_import_warning
                NotesPrompt.Export -> R.string.notes_tools_export_warning
                NotesPrompt.Discard -> R.string.notes_tools_discard
                is NotesPrompt.Undo -> R.string.notes_tools_undo_question
            }),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                prompt = null
                message = null
                try {
                    when (action) {
                        NotesPrompt.Import -> open.launch(arrayOf("application/json", "text/plain"))
                        NotesPrompt.Export -> create.launch(resources.getString(R.string.notes_tools_filename))
                        NotesPrompt.Discard -> closeEditor()
                        is NotesPrompt.Undo -> perform(R.string.notes_tools_undo_failed) {
                            check(NotesRepository.undo(context, action.edit))
                            resources.getString(R.string.notes_tools_undone)
                        }
                    }
                } catch (_: RuntimeException) {
                    message = resources.getString(R.string.notes_tools_picker_failed)
                }
            },
            onDismiss = { prompt = null }
        )
    }

    val editing = draft
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = MeenaSpacing.l)) {
        val target = editing?.original
        val conflict = target != null && entries.none { it === target }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.l)) {
            NotesAction(R.string.action_back, !busy) { back() }
            if (!hidden && loaded && !unreadable) {
                if (editing != null) {
                    NotesAction(if (conflict) R.string.notes_tools_save_copy else R.string.action_save,
                        !busy && editing.valid && editing.dirty) {
                        perform(R.string.notes_tools_save_failed, editing) {
                            val note = editing.note()
                            check(if (target == null || conflict) NotesRepository.insert(context, note)
                                else NotesRepository.replace(context, target, note))
                            null
                        }
                    }
                } else {
                    recentEdit?.let { edit ->
                        NotesAction(R.string.notes_tools_undo, !busy) { prompt = NotesPrompt.Undo(edit) }
                    }
                }
            }
        }
        if (hidden) {
            Text(stringResource(R.string.shake_hidden_message), color = MeenaTextMuted)
            return@Column
        }
        val status = when {
            unreadable -> stringResource(R.string.notes_unreadable)
            !loaded -> stringResource(R.string.notes_tools_loading)
            busy -> stringResource(R.string.notes_tools_busy)
            else -> message
        }
        if (status != null) Text(status, color = MeenaTextMuted)
        if (!loaded || unreadable) return@Column
        // A fresh editor always starts at the top; back returns to the same list position.
        val scroll = if (editing == null) listState else rememberLazyListState()
        LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = MeenaSpacing.l),
            verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            if (editing != null) {
                item("editor") {
                    if (conflict) Text(stringResource(R.string.notes_tools_conflict), color = MeenaTextMuted)
                    else if (editing.dirty) Text(stringResource(R.string.notes_tools_unsaved), color = MeenaTextMuted)
                    NotesField(editing.text, if (target == null) R.string.notes_write_hint else R.string.notes_edit_title,
                        enabled = !busy, singleLine = false) { if (!busy) draft = editing.copy(text = it) }
                    val checklist = editing.asChecklist()
                    if (!editing.valid) Text(stringResource(R.string.notes_tools_length, NoteRules.MAX_LENGTH), color = MeenaTextMuted)
                    else if (checklist == null) Text(stringResource(R.string.notes_tools_checklist_full), color = MeenaTextMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                        NotesAction(if (editing.pinned) R.string.notes_tools_unpin else R.string.notes_tools_pin, !busy) {
                            draft = editing.copy(pinned = !editing.pinned)
                        }
                        NotesAction(R.string.notes_tools_checklist, !busy && checklist != null && checklist != editing.text) {
                            if (checklist != null) draft = editing.copy(text = checklist)
                        }
                    }
                    Text(stringResource(R.string.notes_tools_checklist_hint), color = MeenaTextMuted)
                }
            } else {
                item("header") {
                    Text(stringResource(if (archived) R.string.notes_tools_archive_title else R.string.widget_name_notes),
                        style = MaterialTheme.typography.displayMedium, color = MeenaTextWhite)
                    NotesField(query, R.string.notes_tools_search, !busy, true) { query = it }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.l)) {
                        if (!archived) NotesAction(R.string.notes_add, !busy) { message = null; draft = NotesTools.Draft(null) }
                        if (query.isNotEmpty()) NotesAction(R.string.notes_tools_clear_search, !busy) { query = "" }
                        NotesAction(if (archived) R.string.notes_tools_active else R.string.notes_tools_archive_title, !busy) {
                            message = null
                            archived = !archived
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.l)) {
                        NotesAction(R.string.notes_tools_import, !busy) { prompt = NotesPrompt.Import }
                        NotesAction(R.string.notes_tools_export, !busy && entries.isNotEmpty()) { prompt = NotesPrompt.Export }
                    }
                    if (visible.isEmpty()) Text(stringResource(if (query.isBlank()) R.string.notes_tools_empty
                        else R.string.notes_tools_no_matches), color = MeenaTextMuted)
                }
                items(visible) { note ->
                    Column {
                        if (note.pinned) Text(stringResource(R.string.notes_tools_pinned), color = MaterialTheme.colorScheme.primary)
                        NoteText(note.text, MeenaTextWhite, Modifier.fillMaxWidth(), onToggleLine = { index ->
                            change(note, note.copy(text = NoteRules.toggleLine(note.text, index)))
                        })
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                            NotesAction(R.string.notes_edit, !busy) {
                                message = null
                                draft = NotesTools.Draft(note)
                            }
                            NotesAction(if (note.pinned) R.string.notes_tools_unpin else R.string.notes_tools_pin, !busy) {
                                change(note, note.copy(pinned = !note.pinned))
                            }
                            NotesAction(if (note.archived) R.string.notes_tools_restore else R.string.notes_tools_archive, !busy) {
                                change(note, note.copy(archived = !note.archived))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesAction(label: Int, enabled: Boolean, onClick: () -> Unit) {
    Text(stringResource(label), color = if (enabled) MaterialTheme.colorScheme.primary else MeenaTextMuted,
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .metroClickable(enabled = enabled, onClick = onClick).padding(vertical = MeenaSpacing.m))
}

@Composable
private fun NotesField(value: String, label: Int, enabled: Boolean, singleLine: Boolean, onChange: (String) -> Unit) {
    val title = stringResource(label)
    Text(title, color = MeenaTextMuted)
    BasicTextField(value, onChange, enabled = enabled, singleLine = singleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MeenaTextWhite),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 240.dp)
            .semantics { contentDescription = title }.padding(vertical = MeenaSpacing.m))
}
