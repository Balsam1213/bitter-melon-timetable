package com.balsam.timetable.ui.semester

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.Graph
import com.balsam.timetable.data.db.AppDatabase
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SemesterSortUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun customSortingRequiresConfirmationAndHidesHandlesAfterSave() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val previous = runBlocking { Graph.settingsRepository.semesterOrder.first() }
        try {
            Graph.swapForTest(db)
            val (first, second) = runBlocking {
                Graph.settingsRepository.saveSemesterOrder("最近创建", emptyList())
                val old = Graph.repository.createSemester("一年级", "2026-02-02", 16, setCurrent = true)
                val recent = Graph.repository.createSemester("二年级", "2026-09-07", 16, setCurrent = true)
                old to recent
            }
            var backCount = 0
            compose.setContent {
                TimetableTheme(colorTheme = ColorTheme.PINK) {
                    SemesterScreen(onBack = { backCount++ })
                }
            }

            fun isPresent(tag: String): Boolean =
                compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

            fun startEditing() {
                compose.onNodeWithTag("semester-sort-menu").performClick()
                compose.waitUntil(5_000) { isPresent("semester-sort-mode-自定义") }
                compose.onNodeWithTag("semester-sort-mode-自定义").performClick()
                compose.waitUntil(5_000) { isPresent("semester-sort-handle-$second") }
            }

            fun assertReadingOrder(top: String, bottom: String) {
                compose.waitForIdle()
                val y1 = compose.onNodeWithText(top, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
                val y2 = compose.onNodeWithText(bottom, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
                assertTrue("$top should precede $bottom", y1 < y2)
            }

            fun moveRecentDown() {
                val action = compose.onNodeWithTag("semester-sort-handle-$second", useUnmergedTree = true)
                    .fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "下移" }
                compose.runOnIdle { assertTrue(action.action()) }
                assertReadingOrder("一年级", "二年级")
            }

            compose.waitUntil(5_000) { isPresent("semester-sort-menu") &&
                compose.onAllNodesWithText("二年级", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            assertReadingOrder("二年级", "一年级")

            startEditing()
            moveRecentDown()
            assertEquals("最近创建" to emptyList<Long>(), runBlocking { Graph.settingsRepository.semesterOrder.first() })
            compose.onNodeWithTag("semester-sort-cancel").performClick()
            compose.onNodeWithTag("semester-sort-handle-$second", useUnmergedTree = true).assertDoesNotExist()
            assertReadingOrder("二年级", "一年级")

            startEditing()
            moveRecentDown()
            compose.onNodeWithContentDescription("返回").performClick()
            assertEquals(0, backCount)
            assertReadingOrder("二年级", "一年级")

            startEditing()
            moveRecentDown()
            compose.onNodeWithTag("semester-sort-confirm").performClick()
            compose.waitUntil(5_000) { !isPresent("semester-sort-handle-$second") }
            assertEquals("自定义" to listOf(first, second), runBlocking { Graph.settingsRepository.semesterOrder.first() })
            assertReadingOrder("一年级", "二年级")
            // Re-enter the saved custom order directly; the sort-mode menu stays closed.
            compose.onNodeWithTag("semester-sort-edit").performClick()
            compose.onNodeWithTag("semester-sort-mode-自定义").assertDoesNotExist()
            compose.onNodeWithTag("semester-sort-confirm").assertExists()
            assertReadingOrder("一年级", "二年级")
            compose.onNodeWithTag("semester-sort-cancel").performClick()
            compose.onNodeWithTag("semester-sort-handle-$first", useUnmergedTree = true).assertDoesNotExist()
        } finally {
            runBlocking { Graph.settingsRepository.saveSemesterOrder(previous.first, previous.second) }
            db.close()
        }
    }
}
