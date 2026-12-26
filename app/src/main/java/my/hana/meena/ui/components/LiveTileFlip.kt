package my.hana.meena.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import my.hana.meena.data.system.LiveFace
import my.hana.meena.data.system.MediaPlayerRepository
import my.hana.meena.data.system.PrivacyVeil
import my.hana.meena.theme.MeenaTextWhite

/** Pause while a hub is covered, off screen or scrolling. */
val LocalLiveTilePaused = compositionLocalOf { false }

// Favourites and games share the same screen but use separate grids.
private val faceTransition = Mutex()
private const val FRONT_HOLD_MS = 7_000L
private const val BACK_HOLD_MS = 4_000L
private const val STAGGER_MS = 1_300L
private const val HALF_TURN_MS = 180
internal const val PEEK_MS = 350

/** Quick start, long settle: the next face slides up and comes to rest gently. */
internal val PeekEasing = CubicBezierEasing(0.05f, 0.9f, 0.15f, 1f)

/**
 * A Windows Phone style live tile. A one-cell tile turns over on its top edge to show each live
 * face, then turns back; a [wide] tile peeks instead: the next face slides up from the bottom and
 * pushes the current one off the top, as wide tiles did on Windows Phone, and a wide face uses
 * the extra room. It only moves while Meena is on screen and in the foreground, and stays on the
 * front when there is nothing to show, when motion is reduced, and while shake to hide is on.
 */
@Composable
fun LiveTileFlip(
    faces: List<LiveFace>,
    animate: Boolean,
    index: Int,
    color: androidx.compose.ui.graphics.Color,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    holdMillis: Long? = null,
    back: (@Composable BoxScope.(LiveFace) -> Unit)? = null,
    front: @Composable BoxScope.() -> Unit
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    // Hold still while a finger is on the tile, so a long press always reaches the tile menu.
    val isPressed by interactionSource.collectIsPressedAsState()
    // Shake to hide covers names and subjects everywhere, so tiles go back to their front.
    val veiled by PrivacyVeil.hidden.collectAsState()
    val canShow = animate && faces.isNotEmpty() && !veiled
    val paused = LocalLiveTilePaused.current
    val running = canShow && !paused && !isPressed && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    var shown by remember { mutableIntStateOf(-1) } // -1 = front
    val rotation = remember { Animatable(0f) }

    // Peek: the face leaving and how far the next one has come up (0 = just starting, 1 = in place).
    var leaving by remember { mutableIntStateOf(-1) }
    var peeking by remember { mutableStateOf(false) }
    val rise = remember { Animatable(1f) }

    LaunchedEffect(running, canShow, faces, wide, index, holdMillis) {
        // A pause or content change can interrupt either half of a transition.
        peeking = false
        rotation.snapTo(0f)
        rise.snapTo(1f)
        if (!canShow || shown >= faces.size) shown = -1
        if (!running) return@LaunchedEffect
        delay(holdMillis ?: (FRONT_HOLD_MS / 2 + index * STAGGER_MS))
        while (true) {
            faceTransition.withLock {
                val next = if (shown + 1 < faces.size) shown + 1 else -1
                if (wide) {
                    leaving = shown
                    shown = next
                    rise.snapTo(0f)
                    peeking = true
                    rise.animateTo(1f, tween(PEEK_MS, easing = PeekEasing))
                    peeking = false
                } else {
                    rotation.animateTo(90f, tween(HALF_TURN_MS, easing = FastOutLinearInEasing))
                    shown = next
                    rotation.snapTo(-90f)
                    rotation.animateTo(0f, tween(HALF_TURN_MS, easing = LinearOutSlowInEasing))
                }
            }
            delay(holdMillis ?: if (shown == -1) FRONT_HOLD_MS else BACK_HOLD_MS)
        }
    }

    // Outer Box carries the grid position, size, drag transforms.
    // Inner Box carries the flip/peek animation and accent fill.
    // They must be separate graphicsLayers so drag and flip don't interfere.
    Box(modifier = modifier.background(color)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationX = rotation.value
                    val scale = 1f - 0.07f * abs(rotationX) / 90f
                    scaleX = scale
                    scaleY = scale
                    cameraDistance = 12f * density
                }
                .clipToBounds()
        ) {
            if (!canShow) {
                front()
            } else if (peeking) {
                Box(modifier = Modifier.fillMaxSize().graphicsLayer { translationY = -rise.value * size.height }) {
                    FaceOrFront(faces.getOrNull(leaving), wide, back, front)
                }
                Box(
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer { translationY = (1f - rise.value) * size.height }) {
                    FaceOrFront(faces.getOrNull(shown), wide, back, front)
                }
            } else {
                FaceOrFront(faces.getOrNull(shown), wide, back, front)
            }
        }
    }
}

@Composable
private fun BoxScope.FaceOrFront(face: LiveFace?, wide: Boolean, back: (@Composable BoxScope.(LiveFace) -> Unit)?, front: @Composable BoxScope.() -> Unit) {
    when {
        face == null -> front()
        back != null -> back(face)
        face.cover -> CoverFace(face, wide)
        else -> LiveFaceContent(face, wide)
    }
}

/** The playing track: on a wide tile the cover fills the left square beside the words; one cell or large tile is the cover alone with text overlaid. */
@Composable
private fun BoxScope.CoverFace(face: LiveFace, wide: Boolean) {
    val playing by MediaPlayerRepository.nowPlaying.collectAsState()
    val art = playing?.art
    if (art == null) {
        LiveFaceContent(face, wide)
        return
    }
    if (!wide) {
        // 1x1 tile: cover fills everything
        Image(
            bitmap = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    // Check if the tile is roughly square (large 2x2) by measuring aspect ratio.
    // Wide tiles (2x1) show cover + text side by side; square tiles overlay text on the cover.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSquarish = maxHeight > maxWidth * 0.8f
        if (isSquarish) {
            // Large (2x2) tile: cover fills the whole tile, text overlaid at bottom
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(my.hana.meena.theme.MeenaSpacing.s),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom
            ) {
                Text(
                    text = face.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = MeenaTextWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (face.secondary.isNotBlank()) {
                    Text(
                        text = face.secondary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            // Wide (2x1) tile: cover on the left, text on the right
            Row(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(my.hana.meena.theme.MeenaSpacing.s),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom
                ) {
                    Text(
                        text = face.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = MeenaTextWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (face.secondary.isNotBlank()) {
                        Text(
                            text = face.secondary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MeenaTextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.LiveFaceContent(face: LiveFace, wide: Boolean) {
    val isCount = face.primary.all { it.isDigit() }
    // A time like "03:30" or a count is one big line, which leaves two lines for the words under it.
    val isShort = isCount || face.primary.length <= 8
    if (wide) {
        // Wide: the big line on top, then up to two lines under it, all on the left.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(my.hana.meena.theme.MeenaSpacing.s)
        ) {
            Text(
                text = face.primary,
                style = if (isShort) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyMedium,
                fontWeight = if (isShort) FontWeight.Light else FontWeight.Normal,
                fontSize = if (isShort) 28.sp else 15.sp,
                lineHeight = if (isShort) 30.sp else 19.sp,
                color = MeenaTextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.weight(1f))
            listOf(face.secondary, face.third).filter { it.isNotBlank() }.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(my.hana.meena.theme.MeenaSpacing.s)
    ) {
        Text(
            text = face.primary,
            style = if (isShort) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (isShort) FontWeight.Light else FontWeight.Normal,
            fontSize = when {
                isCount -> 28.sp
                isShort -> 22.sp
                else -> 13.sp
            },
            lineHeight = if (isShort) 30.sp else 16.sp,
            color = MeenaTextWhite,
            maxLines = if (isShort) 1 else 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    Text(
        text = face.secondary,
        style = MaterialTheme.typography.labelSmall,
        color = MeenaTextWhite,
        // A short first line leaves room for two lines here; an event title takes two lines itself.
        maxLines = if (isShort) 2 else 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(my.hana.meena.theme.MeenaSpacing.s)
    )
}
