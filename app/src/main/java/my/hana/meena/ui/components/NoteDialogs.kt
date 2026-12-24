package my.hana.meena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import my.hana.meena.R
import my.hana.meena.data.system.NoteRules
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite

/**
 * Renders inline markdown spans from [NoteRules.inlineSpans] as a formatted [AnnotatedString].
 * Nesting is not supported; unclosed markers pass through as plain text.
 */
private fun parseInlineMarkdown(text: String): AnnotatedString {
    val spans = NoteRules.inlineSpans(text)
    if (spans.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var pos = 0
        for (span in spans) {
            if (span.rawStart > pos) append(text.substring(pos, span.rawStart))
            val style = when (span.type) {
                NoteRules.InlineType.Bold   -> SpanStyle(fontWeight = FontWeight.Medium)
                NoteRules.InlineType.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
                NoteRules.InlineType.Code   -> SpanStyle(fontFamily = FontFamily.Monospace)
            }
            withStyle(style) { append(text.substring(span.contentStart, span.contentEnd)) }
            pos = span.rawEnd
        }
        if (pos < text.length) append(text.substring(pos))
    }
}

/**
 * A note as written with bullet-journal style indicators:
 * - bullet lines (`- `) get a filled square
 * - task lines (`* `) get an open square outline
 * - done lines (`x `) get a muted filled square and strikethrough text
 * - plain lines have no marker
 *
 * [maxLines] limits how many lines show; the rest are counted, not shown.
 * When [onToggleLine] is provided, task and done lines are tappable to flip between the two.
 */
@Composable
fun NoteText(
    note: String,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onToggleLine: ((Int) -> Unit)? = null
) {
    val lines = remember(note) { NoteRules.lines(note) }
    val shown = lines.take(maxLines)
    val markColor = MaterialTheme.colorScheme.primary
    val doneColor = MeenaTextMuted
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        shown.forEachIndexed { index, (text, type) ->
            val toggle = onToggleLine?.takeIf {
                type == NoteRules.LineType.Task || type == NoteRules.LineType.Done
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (toggle != null) {
                    Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable { toggle(index) }
                } else Modifier
            ) {
                when (type) {
                    NoteRules.LineType.Bullet -> {
                        Box(
                            modifier = Modifier
                                .padding(end = MeenaSpacing.m)
                                .size(6.dp)
                                .background(markColor)
                        )
                    }
                    NoteRules.LineType.Task -> {
                        Box(
                            modifier = Modifier
                                .padding(end = MeenaSpacing.m)
                                .size(6.dp)
                                .drawBehind {
                                    drawRect(color = markColor, style = Stroke(width = 1.dp.toPx()))
                                }
                        )
                    }
                    NoteRules.LineType.Done -> {
                        Box(
                            modifier = Modifier
                                .padding(end = MeenaSpacing.m)
                                .size(6.dp)
                                .background(doneColor)
                        )
                    }
                    NoteRules.LineType.Plain -> { /* no marker */ }
                }
                Text(
                    text = parseInlineMarkdown(text),
                    style = if (type == NoteRules.LineType.Done) {
                        MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (type == NoteRules.LineType.Done) doneColor else color,
                    maxLines = if (maxLines == Int.MAX_VALUE) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val hidden = lines.size - shown.size
        if (hidden > 0) {
            Text(
                text = stringResource(R.string.notes_more_lines, hidden),
                style = MaterialTheme.typography.labelSmall,
                color = MeenaTextMuted
            )
        }
    }
}

/** What can be done with one note. Each action closes the popup; remove asks first (in the caller). */
@Composable
fun NoteActionsDialog(
    note: String,
    onEdit: () -> Unit,
    onToggleList: () -> Unit,
    onRemind: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    onToggleLine: ((Int) -> Unit)? = null
) {
    val isList = remember(note) { NoteRules.isList(note) }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MeenaBlack)
                .padding(MeenaSpacing.l)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                Text(
                    text = stringResource(R.string.notes_note_title),
                    style = MaterialTheme.typography.displayMedium,
                    fontSize = 24.sp,
                    color = MeenaTextWhite
                )
                NoteText(
                    note = note,
                    color = MeenaTextWhite,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    onToggleLine = onToggleLine
                )
                Column(modifier = Modifier.padding(top = MeenaSpacing.s)) {
                    NoteAction(stringResource(R.string.notes_edit), null, MeenaTextWhite, onEdit)
                    NoteAction(
                        text = stringResource(if (isList) R.string.notes_make_text else R.string.notes_make_list),
                        hint = stringResource(if (isList) R.string.notes_make_text_hint else R.string.notes_make_list_hint),
                        color = MeenaTextWhite,
                        onClick = onToggleList
                    )
                    NoteAction(
                        text = stringResource(R.string.notes_remind),
                        hint = stringResource(R.string.notes_remind_hint),
                        color = MeenaTextWhite,
                        onClick = onRemind
                    )
                    NoteAction(stringResource(R.string.notes_tools_archive), null, MeenaTextWhite, onRemove)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = stringResource(R.string.action_close),
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextMuted,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable(onClick = onDismiss)
                            .padding(vertical = MeenaSpacing.m, horizontal = MeenaSpacing.s)
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteAction(text: String, hint: String?, color: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .metroClickable(onClick = onClick)
            .padding(vertical = MeenaSpacing.s),
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = color)
        if (hint != null) {
            Text(text = hint, style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
        }
    }
}

/**
 * Edits one note. Several lines are fine; list lines keep their "- " start so the list stays a list.
 * A failed save keeps the draft open, including when the original changed.
 */
@Composable
fun NoteEditDialog(initial: String, conflict: Boolean, onSave: (String) -> Boolean, onDismiss: () -> Unit) {
    var failed by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    val accent = MaterialTheme.colorScheme.primary
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MeenaBlack)
                .padding(MeenaSpacing.l)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                Text(
                    text = stringResource(R.string.notes_edit_title),
                    style = MaterialTheme.typography.displayMedium,
                    fontSize = 24.sp,
                    color = MeenaTextWhite
                )
                BasicTextField(
                    value = value,
                    onValueChange = { value = it; failed = false },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MeenaTextWhite),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp, max = 240.dp)
                        .focusRequester(focusRequester)
                        .drawBehind {
                            val y = size.height - 1.dp.toPx()
                            drawLine(accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        .padding(vertical = MeenaSpacing.m)
                )
                if (failed) Text(stringResource(R.string.error_generic), color = MeenaTextMuted)
                val tooLong = value.text.length > NoteRules.MAX_LENGTH
                Text(
                    text = when {
                        tooLong -> stringResource(R.string.notes_tools_length, NoteRules.MAX_LENGTH)
                        conflict -> stringResource(R.string.notes_tools_conflict)
                        else -> stringResource(R.string.notes_edit_hint)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MeenaSpacing.m),
                    horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)
                ) {
                    val canSave = !tooLong && value.text.isNotBlank()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .background(if (canSave) my.hana.meena.theme.MeenaAccentFill else my.hana.meena.theme.MeenaTextDisabled)
                            .metroClickable(enabled = canSave) {
                                if (onSave(value.text)) onDismiss() else failed = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(if (conflict) R.string.notes_tools_save_copy else R.string.action_save),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (canSave) my.hana.meena.theme.MeenaOnAccent else MeenaTextWhite
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .background(my.hana.meena.theme.MeenaTextDisabled)
                            .metroClickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MeenaTextWhite
                        )
                    }
                }
            }
        }
    }
}
