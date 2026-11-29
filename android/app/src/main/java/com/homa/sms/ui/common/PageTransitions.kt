package com.homa.sms.ui.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

/*
 * The page transition a native Android messaging app runs: a pushed screen
 * slides in from the end edge over the screen it was opened from, and going
 * back slides it off towards the end edge again, uncovering the list in place.
 *
 * Both pages are **opaque** and travel the same distance with the same easing,
 * so they move as one sheet: the boundary between the two is the moving page's
 * leading edge, and the window is covered at every frame of the transition.
 * That is what keeps the animation smooth:
 *
 * - nothing fades, so there is no moment where the window shows the background
 *   while neither page is opaque (a hand-rolled Material "fade through" did
 *   exactly that: the closing page reached alpha 0 within a frame or two, the
 *   window was briefly empty, and the list then snapped in);
 * - the moving page starts and ends a full width off screen, so when the
 *   navigation framework drops it at the end of the transition there is
 *   nothing left on screen to cut away. Moving it only a little (an earlier
 *   version slid pages by 30dp) leaves almost the whole page visible at the
 *   instant it is removed, which reads as the page getting stuck half closed
 *   and then jumping to the list.
 *
 * Navigation draws the deeper destination above the one underneath it, so the
 * page that is moving is always the one on top: the conversation when it is
 * pushed and again when it is popped, with the conversation list resting
 * underneath. The end/start edges follow the layout direction, so the
 * transition stays correct in the app's Persian RTL mode.
 */

/** How long a page push or pop takes, in milliseconds. */
private const val PAGE_TRANSITION_DURATION_MS = 300

/**
 * The incoming page of a forward push, or of a backward pop when [forward] is
 * false. [rtl] is the direction the app is laid out in.
 */
fun <S> AnimatedContentTransitionScope<S>.pagePushEnter(
    forward: Boolean,
    rtl: Boolean,
): EnterTransition {
    val direction = if (rtl) -1 else 1
    val from = if (forward) direction else -direction
    return slideInHorizontally(
        animationSpec = tween(PAGE_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
        initialOffsetX = { fullWidth -> from * fullWidth },
    )
}

/**
 * The outgoing page of a forward push, or of a backward pop when [forward] is
 * false. It matches [pagePushEnter] exactly, in the opposite direction, so the
 * two pages keep a constant gap between them for the whole transition.
 */
fun <S> AnimatedContentTransitionScope<S>.pagePushExit(
    forward: Boolean,
    rtl: Boolean,
): ExitTransition {
    val direction = if (rtl) -1 else 1
    val to = if (forward) -direction else direction
    return slideOutHorizontally(
        animationSpec = tween(PAGE_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
        targetOffsetX = { fullWidth -> to * fullWidth },
    )
}
