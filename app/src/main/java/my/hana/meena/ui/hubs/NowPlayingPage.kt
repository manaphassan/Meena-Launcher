package my.hana.meena.ui.hubs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import my.hana.meena.R
import my.hana.meena.data.system.MediaPlayerRepository
import my.hana.meena.data.system.NowPlaying
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.LocalContinuumPage
import my.hana.meena.ui.components.continuum
import my.hana.meena.ui.components.metroClickable

/** "3:07", or "1:02:45" for long tracks. */
internal fun trackTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Joins the inbox music title to the now playing title, so one flies into the other. */
internal const val NOW_PLAYING_TITLE_KEY = "now-playing-title"

/**
 * Full-page now playing, in the Zune style: the album art fills the screen behind a dim layer,
 * the title is huge and runs off the edge (and drifts across when it doesn't fit), with artist,
 * album, a line to seek along and big controls underneath.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingPage(reducedMotion: Boolean, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val nowPlaying by MediaPlayerRepository.nowPlaying.collectAsState()
    val track = nowPlaying
    val background = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .clipToBounds()
    ) {
        val artSize = minOf(maxHeight * 0.35f, 360.dp)
        val art = track?.art
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Same idea as the wallpaper dim: the art sets the mood, the text stays readable.
            Box(modifier = Modifier.fillMaxSize().background(background.copy(alpha = 0.8f)))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(MeenaSpacing.l)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .metroClickable(onClick = onNavigateBack)
                    .semantics { role = Role.Button }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_thin_back),
                    contentDescription = null,
                    tint = MeenaTextMuted,
                    modifier = Modifier.size(MeenaSpacing.l)
                )
                Text(
                    text = stringResource(R.string.hub_inbox),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(start = MeenaSpacing.s)
                )
            }
            Text(
                text = stringResource(R.string.widget_name_music),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                modifier = Modifier.padding(top = MeenaSpacing.m)
            )

            Spacer(modifier = Modifier.height(MeenaSpacing.l))

            if (track == null) {
                Text(
                    text = stringResource(R.string.music_nothing),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MeenaTextMuted
                )
                return@Column
            }

            if (art != null) {
                Image(
                    bitmap = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.widthIn(max = artSize).fillMaxWidth().aspectRatio(1f)
                )
                Spacer(modifier = Modifier.height(MeenaSpacing.m))
            }

            // A title that has drifted along must start from its first letter when it flies back.
            val leaving = LocalContinuumPage.current?.transition?.targetState ==
                androidx.compose.animation.EnterExitState.PostExit
            Text(
                text = track.title.lowercase(),
                style = MaterialTheme.typography.displayMedium,
                color = MeenaTextWhite,
                maxLines = if (reducedMotion) 2 else 1,
                softWrap = reducedMotion,
                overflow = if (reducedMotion) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = Modifier
                    .continuum(NOW_PLAYING_TITLE_KEY)
                    .then(if (reducedMotion || leaving) Modifier else Modifier.basicMarquee(initialDelayMillis = 1500))
            )
            if (track.artist.isNotBlank()) {
                Text(
                    text = track.artist.lowercase(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MeenaTextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (track.album.isNotBlank()) {
                Text(
                    text = track.album.lowercase(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MeenaTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = MeenaSpacing.s)
                )
            }

            Spacer(modifier = Modifier.height(MeenaSpacing.l))
            if (track.durationMs > 0) TrackProgress(track, accent)

            Row(
                modifier = Modifier
                    .widthIn(max = 264.dp)
                    .fillMaxWidth()
                    .padding(top = MeenaSpacing.l),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControlButton(R.drawable.ic_thin_skip_prev, stringResource(R.string.now_playing_previous), nudge = if (reducedMotion) 0f else -1f) {
                    MediaPlayerRepository.previous()
                }
                PlayPauseButton(
                    isPlaying = track.isPlaying,
                    description = stringResource(if (track.isPlaying) R.string.now_playing_pause else R.string.now_playing_play),
                    animate = !reducedMotion
                ) { MediaPlayerRepository.playPause() }
                ControlButton(R.drawable.ic_thin_skip_next, stringResource(R.string.now_playing_next), nudge = if (reducedMotion) 0f else 1f) {
                    MediaPlayerRepository.next()
                }
            }

            val appLabel = remember(track.packageName) {
                runCatching {
                    val pm = context.packageManager
                    pm.getApplicationLabel(pm.getApplicationInfo(track.packageName, 0)).toString()
                }.getOrNull()
            }
            if (appLabel != null) {
                Text(
                    text = stringResource(R.string.now_playing_open, appLabel.lowercase()),
                    style = MaterialTheme.typography.bodyLarge,
                    color = accent,
                    modifier = Modifier
                        .padding(top = MeenaSpacing.m)
                        .heightIn(min = 48.dp)
                        .metroClickable { MediaPlayerRepository.openPlayer(context) }
                        .semantics { role = Role.Button }
                        .padding(vertical = MeenaSpacing.m)
                )
            }
        }
    }
}

/** Skip buttons lean the way they skip while pressed. */
@Composable
private fun RowScope.ControlButton(icon: Int, description: String, nudge: Float, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shift by androidx.compose.animation.core.animateFloatAsState(if (pressed) nudge else 0f, label = "skipNudge")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f, fill = false)
            .size(72.dp)
            .metroClickable(interactionSource = source, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MeenaTextWhite,
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer { translationX = shift * 6.dp.toPx() }
        )
    }
}

@Composable
private fun RowScope.PlayPauseButton(isPlaying: Boolean, description: String, animate: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f, fill = false)
            .size(72.dp)
            .metroClickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
    ) {
        my.hana.meena.ui.components.AnimatedPlayPause(isPlaying = isPlaying, color = MeenaTextWhite, size = 36.dp, animate = animate)
    }
}

/** Where the track is now, read again every [tickMs] while it plays. */
@Composable
private fun rememberTrackPosition(track: NowPlaying, tickMs: Long): Long {
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(track.isPlaying, track.positionAtElapsed) {
        now = android.os.SystemClock.elapsedRealtime()
        while (track.isPlaying) {
            delay(tickMs)
            now = android.os.SystemClock.elapsedRealtime()
        }
    }
    return track.positionNow(now)
}

/**
 * Just the line, for the inbox: how far along the track is, with no times and no seeking
 * (nothing in a pivot drags). Says the position aloud for screen readers.
 */
@Composable
internal fun TrackLine(track: NowPlaying, accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val position = rememberTrackPosition(track, tickMs = 1_000L)
    val fraction = (position.toFloat() / track.durationMs).coerceIn(0f, 1f)
    val muted = MeenaTextMuted
    val description = stringResource(R.string.now_playing_position, trackTime(position), trackTime(track.durationMs))
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MeenaSpacing.m)
            .semantics { contentDescription = description }
            .drawBehind {
                val line = 2.dp.toPx()
                val y = size.height / 2f - line / 2f
                drawRect(muted.copy(alpha = 0.4f), Offset(0f, y), Size(size.width, line))
                drawRect(accent, Offset(0f, y), Size(size.width * fraction, line))
            }
    )
}

/** A thin line that fills as the track plays; tap anywhere on it to jump there. */
@Composable
private fun TrackProgress(track: NowPlaying, accent: androidx.compose.ui.graphics.Color) {
    val position = rememberTrackPosition(track, tickMs = 500L)
    val fraction = (position.toFloat() / track.durationMs).coerceIn(0f, 1f)
    val muted = MeenaTextMuted
    val positionText = trackTime(position)
    val durationText = trackTime(track.durationMs)
    val description = stringResource(R.string.now_playing_position, positionText, durationText)

    fun seekToFraction(value: Float): Boolean {
        if (!track.canSeek || !value.isFinite()) return false
        MediaPlayerRepository.seekTo((value.coerceIn(0f, 1f) * track.durationMs.toDouble()).toLong())
        return true
    }

    Column(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {
        stateDescription = description
        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
        if (track.canSeek) setProgress { seekToFraction(it) }
    }) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(
                    if (track.canSeek) Modifier.pointerInput(track.durationMs) {
                        detectTapGestures { offset ->
                            seekToFraction(offset.x / size.width)
                        }
                    } else Modifier
                )
                .drawBehind {
                    val line = 2.dp.toPx()
                    val y = size.height / 2f - line / 2f
                    drawRect(muted.copy(alpha = 0.4f), Offset(0f, y), Size(size.width, line))
                    drawRect(accent, Offset(0f, y), Size(size.width * fraction, line))
                    // A small square marks where the track is.
                    val mark = minOf(6.dp.toPx(), size.width)
                    drawRect(accent, Offset((size.width * fraction - mark / 2f).coerceIn(0f, size.width - mark), size.height / 2f - mark / 2f), Size(mark, mark))
                }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = positionText, style = MaterialTheme.typography.labelSmall, color = muted)
            Text(text = durationText, style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}
