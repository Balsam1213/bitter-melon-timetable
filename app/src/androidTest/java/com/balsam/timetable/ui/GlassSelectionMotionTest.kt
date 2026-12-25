package com.balsam.timetable.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import com.balsam.timetable.ui.theme.TimetableTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class GlassSelectionMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dockContinuouslyRetargetsTheSameIndicatorWithoutMovingIconsOrSelectingIntermediatePages() {
        val selection = mutableIntStateOf(0)
        val visits = mutableListOf<Int>()
        compose.setContent {
            TimetableTheme {
                GlassRoot(selection.intValue, { visits += it; selection.intValue = it }) {}
            }
        }
        fun bounds(tag: String): Rect =
            compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val before = bounds("dock-indicator")
        val icons = (0..3).map { bounds("dock-icon-$it") }
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("tab-3").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(96)
            val outward = bounds("dock-indicator")
            assertTrue(outward.left > before.left + 2 && outward.center.x < icons[3].center.x - 2)
            compose.onNodeWithTag("tab-0").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            val reversal = bounds("dock-indicator")
            assertTrue("retarget continuity: before=$before outward=$outward reversal=$reversal", abs(reversal.left - outward.left) < before.width * .75f)
            compose.mainClock.advanceTimeBy(96)
            val inward = bounds("dock-indicator")
            assertTrue("reversing toward start: before=$before reversal=$reversal inward=$inward", inward.left < reversal.left && inward.left > before.left)
            compose.mainClock.advanceTimeBy(300)
            compose.onNodeWithTag("tab-0").assertIsSelected()
            assertEquals(before.left, bounds("dock-indicator").left, 1f)
            assertEquals(listOf(3, 0), visits)
            (0..3).forEach { assertEquals(icons[it], bounds("dock-icon-$it")) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}
