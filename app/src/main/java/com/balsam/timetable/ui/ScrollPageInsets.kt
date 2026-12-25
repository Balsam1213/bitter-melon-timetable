package com.balsam.timetable.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection

/**
 * Keep physical side/bottom safe insets outside a scroll viewport. Top bar height is instead
 * supplied to the scroll contents (PaddingValues for lazy lists, or padding after verticalScroll).
 * Thus the first item begins below the title, but can scroll behind it and the status area.
 */
@Composable
internal fun Modifier.scrollPageSafeArea(padding: PaddingValues): Modifier {
    val direction = LocalLayoutDirection.current
    return padding(
        start = padding.calculateStartPadding(direction),
        end = padding.calculateEndPadding(direction),
        bottom = padding.calculateBottomPadding(),
    ).consumeWindowInsets(padding)
}
