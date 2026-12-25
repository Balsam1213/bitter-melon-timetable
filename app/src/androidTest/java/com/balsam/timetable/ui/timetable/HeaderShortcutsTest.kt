package com.balsam.timetable.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performSemanticsAction
import com.balsam.timetable.data.db.Semester
import org.junit.Assert.assertTrue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.Graph
import com.balsam.timetable.data.db.AppDatabase
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.data.model.HomeViewMode
import com.balsam.timetable.data.model.WeekLogic
import com.balsam.timetable.ui.AppNavHost
import com.balsam.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class HeaderShortcutsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun dateAndWeekQuickActionsAndMenuEdges() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val now = LocalDate.now()
        val previous = runBlocking { Graph.settingsRepository.settings.first().homeViewMode }
        try {
            Graph.swapForTest(db)
            runBlocking {
                Graph.repository.createSemester("顶栏验证", WeekLogic.mondayOf(now).minusWeeks(1).toString(), totalWeeks = 40, setCurrent = true)
                Graph.settingsRepository.setHomeViewMode(HomeViewMode.TODAY)
            }
            compose.setContent { TimetableTheme(colorTheme = ColorTheme.PINK) { AppNavHost() } }
            fun waitText(value: String) = compose.waitUntil(7_000) {
                compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
            }
            fun dateText(day: LocalDate) = "${day.monthValue}/${day.dayOfMonth}"
            waitText(dateText(now))
            val dayPages = compose.onNodeWithTag("day-pager")
            // A short, slow drag that returns to its start must not advance the header's date.
            dayPages.performTouchInput {
                down(center)
                moveTo(Offset(centerX - width * .15f, centerY), delayMillis = 250)
                moveTo(center, delayMillis = 250)
                up()
            }
            waitText(dateText(now))
            dayPages.performTouchInput { swipeLeft() }
            waitText(dateText(now.plusDays(1)))
            compose.onNodeWithTag("day-page-" + now.plusDays(1)).assertExists()
            dayPages.performTouchInput { swipeRight() }
            waitText(dateText(now))
            compose.onNodeWithContentDescription("下一天").performClick()
            waitText(dateText(now.plusDays(1)))
            compose.onNodeWithContentDescription("上一天").performClick()
            waitText(dateText(now))
            compose.onNodeWithContentDescription("上一天").performClick()
            waitText(dateText(now.minusDays(1)))
            compose.onNodeWithContentDescription("回到今天").performClick()
            waitText(dateText(now))
            // Both segments are always exposed, even in compact mode.
            compose.onNodeWithText("本周").performClick()
            waitText("第2周")
            compose.onNodeWithContentDescription("下一周").performClick()
            waitText("第3周")
            compose.onNodeWithContentDescription("上一周").performClick()
            waitText("第2周")
            compose.onNodeWithContentDescription("上一周").performClick()
            waitText("第1周")
            compose.onNodeWithContentDescription("回到本周").performClick()
            waitText("第2周")
            compose.onNodeWithTag("week-selector").performClick()
            compose.onNodeWithTag("week-matrix").assertExists()
            compose.onNodeWithTag("week-option-40").performClick()
            waitText("第40周")
            compose.onNodeWithContentDescription("回到本周").performClick()
            waitText("第2周")
            compose.onNodeWithText("今日").performClick()
            waitText(dateText(now))
            compose.onNodeWithContentDescription("菜单").performClick()
            compose.onNodeWithTag("glass-menu").performTouchInput { click(Offset(width / 2f, 2f)) }
            waitText("预览与保存导入模板")
            compose.onNodeWithTag("tab-0").performClick()
            waitText(dateText(now))
            compose.onNodeWithContentDescription("菜单").performClick()
            compose.onNodeWithTag("glass-menu").performTouchInput { click(Offset(width / 2f, height - 2f)) }
            waitText("开启课前提醒")
        } finally {
            // Destroy all NavHost destination ViewModels before writing settings or closing Room.
            compose.activityRule.scenario.close()
            runBlocking { Graph.settingsRepository.setHomeViewMode(previous) }
            db.close()
        }
    }

    @Test
    fun compactToolbarKeepsBothSegmentsAndAllShortcutsInOneRow() {
        val day = LocalDate.of(2026, 12, 25)
        val week = 16
        val width = mutableStateOf(320.dp)
        val scale = mutableStateOf(1f)
        val mode = mutableStateOf(HomeViewMode.WEEK)
        val initial = TimetableViewModel.UiState.Ready(
            Semester(1, "学期", WeekLogic.mondayOf(day).minusWeeks(15).toString(), 40),
            emptyList(), emptyList(), week, week, false, day,
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                TimetableTheme(colorTheme = ColorTheme.PINK) {
                    Box(Modifier.width(width.value)) {
                        HomeHeader(
                            state = initial.copy(viewMode = mode.value),
                            week = week,
                            date = day,
                            chooseWeek = {},
                            chooseDate = {},
                            chooseMode = { mode.value = it },
                            onSemesters = {},
                            menu = { allocatedWidth -> Box(Modifier.size(allocatedWidth, 48.dp).testTag("compact-menu")) },
                        )
                    }
                }
            }
        }
        // Match compact and standard Android widths with and without larger accessibility text.
        for ((w, fontScale) in listOf(320 to 1f, 360 to 1f, 390 to 1f, 320 to 1.3f, 360 to 1.6f, 320 to 2f)) {
            compose.runOnIdle { width.value = w.dp; scale.value = fontScale; mode.value = HomeViewMode.WEEK }
            val today = compose.onNodeWithTag("mode-today")
            val thisWeek = compose.onNodeWithTag("mode-week")
            val shell = compose.onNodeWithTag("mode-switch").fetchSemanticsNode().boundsInRoot
            val header = compose.onNodeWithTag("home-header").fetchSemanticsNode().boundsInRoot
            val period = compose.onNodeWithTag("period-group").fetchSemanticsNode().boundsInRoot
            val menu = compose.onNodeWithTag("compact-menu").fetchSemanticsNode().boundsInRoot
            today.assertIsNotSelected()
            thisWeek.assertIsSelected()
            compose.onNodeWithText("今日").assertExists()
            compose.onNodeWithText("本周").assertExists()
            compose.onNodeWithText("第16周").assertExists()
            val rendered = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("第16周", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(rendered) }
            val weekLayout = rendered.single()
            // Compare actual glyph line extent and visible end; TextLayoutResult.hasVisualOverflow
            // also flags floating-point subpixel height/width differences even with every glyph drawn.
            assertTrue(
                "week clipped at ${w}dp / ${fontScale}x: ${weekLayout.size}, " +
                    "lineRight=${weekLayout.getLineRight(0)}, lineEnd=${weekLayout.getLineEnd(0, true)}, " +
                    "lineBottom=${weekLayout.getLineBottom(0)}",
                weekLayout.lineCount == 1 && !weekLayout.isLineEllipsized(0) &&
                    weekLayout.getLineEnd(0, true) == weekLayout.layoutInput.text.length &&
                    weekLayout.getLineRight(0) <= weekLayout.size.width + 1f &&
                    weekLayout.getLineBottom(0) <= weekLayout.size.height + 1f,
            )
            assertTrue("toolbar overlaps at ${w}dp / ${fontScale}x", period.right <= shell.left && shell.right <= menu.left)
            assertTrue("menu clipped at ${w}dp / ${fontScale}x", menu.right <= header.right + 1f)
            val weekPill = compose.onNodeWithTag("mode-indicator", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            today.performTouchInput { click(center) }
            today.assertIsSelected()
            thisWeek.assertIsNotSelected()
            compose.onNodeWithText("12/25").assertExists()
            val todayPill = compose.onNodeWithTag("mode-indicator", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("selected pill didn't slide left at ${w}dp / ${fontScale}x", todayPill.left < weekPill.left)
            thisWeek.performTouchInput { click(center) }
            thisWeek.assertIsSelected()
            compose.onNodeWithText("第16周").assertExists()
        }
    }
}
