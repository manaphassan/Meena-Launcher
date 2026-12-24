package my.hana.meena.ui.hubs

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.system.PrivacyVeil
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroMessage
import my.hana.meena.ui.components.metroClickable
import java.math.BigInteger

private const val PAGE_SIZE = 10

internal data class ReviewFile(val name: String?, val bytes: Long?)

internal class FileReview(private val files: List<ReviewFile>, val unavailable: Int) {
    val knownBytes = files.mapNotNull { it.bytes?.toBigInteger() }.reduceOrNull(BigInteger::add)
    val pageCount = (files.size + PAGE_SIZE - 1) / PAGE_SIZE

    fun page(index: Int): List<ReviewFile> =
        files.subList(index * PAGE_SIZE, minOf((index + 1) * PAGE_SIZE, files.size))
}

internal suspend fun <T> reviewFiles(selection: List<T>, metadata: (T) -> ReviewFile?): FileReview {
    val unique = selection.distinct()
    val files = unique.mapNotNull { item ->
        currentCoroutineContext().ensureActive()
        val file = try {
            metadata(item)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        file?.copy(bytes = file.bytes?.takeIf { it >= 0 })
    }
    return FileReview(files.sortedByDescending { it.bytes }, unique.size - files.size)
}

private fun ContentResolver.fileMetadata(uri: Uri): ReviewFile? {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
    val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
    return query(uri, columns, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        fun value(column: String) = cursor.getColumnIndex(column)
            .takeIf { it >= 0 && !cursor.isNull(it) }?.let { cursor.getString(it) }
        ReviewFile(value(OpenableColumns.DISPLAY_NAME)?.takeIf { it.isNotBlank() },
            value(OpenableColumns.SIZE)?.toLongOrNull())
    }
}

@Composable
internal fun LargeFileReview() {
    val context = LocalContext.current
    val failed = stringResource(R.string.large_files_failed)
    val scope = rememberCoroutineScope()
    val hidden by PrivacyVeil.hidden.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<FileReview?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty() && !loading) {
            loading = true
            scope.launch {
                try {
                    review = withContext(Dispatchers.IO) {
                        reviewFiles(uris, context.contentResolver::fileMetadata)
                    }
                } finally {
                    loading = false
                }
            }
        }
    }

    when {
        hidden -> FileCaption(stringResource(R.string.shake_hidden_message))
        loading -> FileCaption(stringResource(R.string.large_files_loading))
        else -> {
            FileLink(R.string.large_files_pick) {
                try {
                    picker.launch(arrayOf("*/*"))
                } catch (_: RuntimeException) {
                    MetroMessage.show(failed)
                }
            }
            val result = review
            if (result == null) FileCaption(stringResource(R.string.large_files_hint))
            else FileResults(result)
        }
    }
}

@Composable
private fun FileResults(review: FileReview) {
    val context = LocalContext.current
    var page by remember(review) { mutableIntStateOf(0) }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes).lowercase()
    Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
        review.knownBytes?.let { bytes ->
            val total = if (bytes.bitLength() <= 63) size(bytes.toLong())
                else stringResource(R.string.large_files_bytes, bytes.toString())
            Text(stringResource(R.string.large_files_total, total), color = MeenaTextWhite,
                style = MaterialTheme.typography.titleLarge)
        }
        if (review.unavailable > 0) {
            FileCaption(stringResource(R.string.large_files_unavailable, review.unavailable))
        }
        if (review.pageCount > 1) {
            FileCaption(stringResource(R.string.large_files_page, page + 1, review.pageCount))
            Row(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                if (page > 0) FileLink(R.string.large_files_previous) { if (page > 0) page-- }
                if (page + 1 < review.pageCount) FileLink(R.string.large_files_next) {
                    if (page + 1 < review.pageCount) page++
                }
            }
        }
        if (review.pageCount > 0) review.page(page).forEach { file ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(file.name?.lowercase() ?: stringResource(R.string.large_files_unnamed),
                    color = MeenaTextWhite, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                FileCaption(file.bytes?.let { size(it) } ?: stringResource(R.string.large_files_unknown))
            }
        }
    }
}

@Composable
private fun FileCaption(text: String) {
    Text(text, color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun FileLink(label: Int, onClick: () -> Unit) {
    Row(Modifier.metroClickable(onClick = onClick).sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
    }
}
