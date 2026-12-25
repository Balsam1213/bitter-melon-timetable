package com.balsam.timetable.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

/** Glass indicators retain position across retargets. Page motion is short and subordinate. */
internal const val TAB_TRANSITION_MS = 240
internal const val MODE_TRANSITION_MS = 205
internal val GlassSelectionEasing = CubicBezierEasing(.33f, 0f, .22f, 1f)
private val enteringInk = Easing { p -> (1.38f * GlassSelectionEasing.transform(p)).coerceAtMost(1f) }
private val leavingInk = Easing { p -> (1.72f * GlassSelectionEasing.transform(p)).coerceAtMost(1f) }

internal fun pageEnter(direction: Int, travelPx: Int, durationMs: Int): EnterTransition =
    if (direction == 0) EnterTransition.None
    else slideInHorizontally(tween(durationMs, easing = GlassSelectionEasing)) { direction * travelPx } +
        fadeIn(tween(durationMs, easing = enteringInk))

internal fun pageExit(direction: Int, travelPx: Int, durationMs: Int): ExitTransition =
    if (direction == 0) ExitTransition.None
    else slideOutHorizontally(tween(durationMs, easing = GlassSelectionEasing)) { -direction * travelPx } +
        fadeOut(tween(durationMs, easing = leavingInk))
