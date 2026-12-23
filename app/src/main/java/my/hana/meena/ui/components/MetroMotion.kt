package my.hana.meena.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp


/**
 * Windows Phone Metro UI authentic motion system (Charter §2, §7 Phase 4.5):
 * 1. Turnstile: pages turn around their left edge like a door.
 *    - The exit direction mirrors when going back.
 * 2. Staggered Feather-In: List items cascade in with progressive delays and subtle perspective rise.
 * 3. Reduced Motion: Strict override when settings.reducedMotion == true, snapping with zero lag.
 */

private const val TURNSTILE_ENTER_MS = 220
private const val TURNSTILE_EXIT_MS = 180
private const val TURNSTILE_ENTER_DEGREES = 20f
private const val TURNSTILE_EXIT_DEGREES = 28f

/** Fade timing for the turnstile; the turn itself comes from [turnstile]. */
fun metroTurnstileTransition(
    forward: Boolean = true,
    reducedMotion: Boolean = false
): ContentTransform {
    if (reducedMotion) {
        return fadeIn(animationSpec = snap()) togetherWith fadeOut(animationSpec = snap())
    }
    return metroTurnstileEnter(reducedMotion) togetherWith metroTurnstileExit(reducedMotion)
}

/** Enter half of the turnstile, for AnimatedVisibility; pair it with [turnstile] on the content. */
fun metroTurnstileEnter(reducedMotion: Boolean = false): EnterTransition =
    if (reducedMotion) fadeIn(animationSpec = snap())
    else fadeIn(animationSpec = tween(TURNSTILE_ENTER_MS, easing = FastOutSlowInEasing))

/** Exit half of the turnstile; it also keeps the page on screen while it turns away. */
fun metroTurnstileExit(reducedMotion: Boolean = false): ExitTransition =
    if (reducedMotion) fadeOut(animationSpec = snap())
    else fadeOut(animationSpec = tween(TURNSTILE_EXIT_MS, easing = FastOutLinearInEasing))

/**
 * Turns this page around its left edge as it comes and goes, driven by [scope]'s enter and exit.
 * [forward] is the direction of travel: forward pages turn in from the right and leave to the
 * left; going back mirrors both.
 */
fun Modifier.turnstile(
    scope: AnimatedVisibilityScope,
    forward: Boolean = true,
    reducedMotion: Boolean = false
): Modifier = composed {
    if (reducedMotion) return@composed this
    val sign = if (forward) 1f else -1f
    val rotation by scope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.PostExit) tween(TURNSTILE_EXIT_MS, easing = FastOutLinearInEasing)
            else tween(TURNSTILE_ENTER_MS, easing = LinearOutSlowInEasing)
        },
        label = "turnstile"
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> sign * TURNSTILE_ENTER_DEGREES
            EnterExitState.Visible -> 0f
            EnterExitState.PostExit -> -sign * TURNSTILE_EXIT_DEGREES
        }
    }
    this.graphicsLayer {
        transformOrigin = TransformOrigin(0f, 0.5f)
        cameraDistance = 24f * density
        rotationY = rotation
    }
}

/** Sub-page switcher with the turnstile: the old page turns away as the new one turns in. */
@Composable
fun <T> MetroTurnstileContainer(
    targetState: T,
    modifier: Modifier = Modifier,
    isForward: Boolean = true,
    reducedMotion: Boolean = false,
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            metroTurnstileTransition(
                forward = isForward,
                reducedMotion = reducedMotion
            )
        },
        label = "metroTurnstileContainer"
    ) { state ->
        androidx.compose.runtime.CompositionLocalProvider(LocalContinuumPage provides this) {
            Box(modifier = Modifier.turnstile(this@AnimatedContent, forward = isForward, reducedMotion = reducedMotion)) {
                content(state)
            }
        }
    }
}

internal val LocalHubEnteredAt = compositionLocalOf<Long?> { null }

internal fun featherDelay(index: Int, elapsedMs: Long): Int? {
    if (index !in 0..5 || elapsedMs !in 0L until 120L) return null
    return (index * 24 - elapsedMs.toInt()).coerceAtLeast(0)
}

fun Modifier.metroFeatherIn(index: Int, reducedMotion: Boolean = false): Modifier = composed {
    if (reducedMotion) return@composed this
    val entered = LocalHubEnteredAt.current ?: return@composed this
    val delay = remember(entered) {
        featherDelay(index, (System.nanoTime() - entered) / 1_000_000)
    } ?: return@composed this
    val animatable = remember(entered) { Animatable(0f) }
    LaunchedEffect(entered) {
        animatable.animateTo(1f, tween(120, delayMillis = delay, easing = FastOutSlowInEasing))
    }

    this.graphicsLayer {
        val progress = animatable.value
        alpha = progress
        translationY = (1f - progress) * 12.dp.toPx()
    }
}
