package com.homa.sms.ui.thread

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Grows a freshly sent bubble into place instead of letting it pop in.
 *
 * The row is already inserted while the radio is still dispatching, so the
 * bubble fades in, rises from the composer and settles with a small spring.
 * Only the bubble moves; the day header and unread divider above it stay put.
 *
 * [onFinished] fires once the animation has settled, so the caller can stop
 * treating the message as new (a recycled list item must not animate again).
 */
@Composable
fun SentBubbleEntrance(
    animate: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scale = remember { Animatable(if (animate) 0.86f else 1f) }
    val fade = remember { Animatable(if (animate) 0f else 1f) }
    val rise = remember { Animatable(if (animate) RISE_DP else 0f) }
    // Only a bubble that enters the list as the sent one may animate. If the
    // id arrives a frame later the bubble is already visible, and replaying
    // the entrance would make it flash.
    val isNew = remember { animate }
    val finished = rememberUpdatedState(onFinished)

    LaunchedEffect(animate) {
        if (!animate) {
            // Another send took over (or the item was never new): settle
            // immediately so an interrupted bubble is not left half faded.
            scale.snapTo(1f)
            fade.snapTo(1f)
            rise.snapTo(0f)
            return@LaunchedEffect
        }
        if (!isNew) {
            // Already on screen; just stop treating the message as new.
            finished.value()
            return@LaunchedEffect
        }
        launch { fade.animateTo(1f, tween(durationMillis = FADE_MS)) }
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        rise.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
        finished.value()
    }

    Box(
        modifier = modifier.graphicsLayer {
            // Sent bubbles sit on the visual right, so they grow out of their
            // bottom-right corner, next to the composer.
            transformOrigin = TransformOrigin(1f, 1f)
            scaleX = scale.value
            scaleY = scale.value
            alpha = fade.value
            translationY = rise.value.dp.toPx()
        },
    ) {
        content()
    }
}

private const val FADE_MS = 140
private const val RISE_DP = 24f
