package com.balsam.timetable.ui.timetable

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.toPixelMap
import com.balsam.timetable.ui.theme.TimetableTheme
import com.balsam.timetable.data.model.ColorTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import com.balsam.timetable.data.model.HolidayCalendar
import com.balsam.timetable.data.model.WeekLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TodayHomeDateTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun choosingOtherDatesUpdatesTimelineAndDisablesLiveLabels() {
        val today = LocalDate.now()
        val future = today.plusDays(1)
        val past = today.minusDays(1)
        val selected = mutableStateOf(future)
        val semester = Semester(1, "学期", WeekLogic.mondayOf(past).toString(), 8)
        val currentWeek = WeekLogic.weekOf(today, semester.startDate, semester.totalWeeks)
        val state = TimetableViewModel.UiState.Ready(
            semester,
            listOf(TimeSlot(semesterId = 1, orderIndex = 1, startTime = "00:00", endTime = "00:45")),
            listOf(
                datedCourse(11, "未来课", future),
                datedCourse(12, "历史课", past),
            ),
            currentWeek ?: 1, currentWeek, false, today,
            holidays = HolidayCalendar(offDays = setOf(today.plusDays(2).toString())),
        )
        var opened = 0L
        compose.setContent {
            TodayHome(state, onOpenCourse = { opened = it }, date = selected.value)
        }
        compose.onNodeWithText("未来课").assertExists()
        compose.onNodeWithText("历史课").assertDoesNotExist()
        compose.onNodeWithText("上课中").assertDoesNotExist()
        compose.onNodeWithText("当天有 1 项课程安排").assertExists()
        compose.onNodeWithText("未来课").performClick()
        compose.runOnIdle {
            assertEquals(11L, opened)
            selected.value = past
        }
        compose.onNodeWithText("历史课").assertExists()
        compose.onNodeWithText("未来课").assertDoesNotExist()
        compose.onNodeWithText("当天有 1 项课程安排").assertExists()
        compose.onNodeWithText("上课中").assertDoesNotExist()
        compose.runOnIdle { selected.value = today.plusDays(2) }
        compose.onNodeWithText("当天放假").assertExists()
        compose.onNodeWithText("当天安排").assertDoesNotExist()
    }

    @Test
    fun leadingContentAndTopClearanceScrollTogether() {
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val semester = Semester(1, "学期", WeekLogic.mondayOf(today).toString(), 8)
        val week = WeekLogic.weekOf(today, semester.startDate, semester.totalWeeks)
        val state = TimetableViewModel.UiState.Ready(
            semester,
            (1..18).map { TimeSlot(semesterId = 1, orderIndex = it, startTime = "08:00", endTime = "08:45") },
            emptyList(), week ?: 1, week, false, today,
        )
        compose.setContent {
            TodayHome(
                state, onOpenCourse = {}, date = tomorrow,
                modifier = Modifier.testTag("today-scroll"),
                topPadding = 96.dp,
                leadingContent = { Text("滚动提示") },
            )
        }
        val banner = compose.onNodeWithText("滚动提示")
        val before = banner.fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("today-scroll").performSemanticsAction(SemanticsActions.ScrollBy) { action ->
            action(0f, 48f)
        }
        compose.waitForIdle()
        val after = banner.fetchSemanticsNode().boundsInRoot.top
        assertTrue("Header clearance and banner should move with content", after < before - 24f)
    }

    @Test fun darkDateCountAndSectionTitleHaveVisibleLightInkInAllFiveThemes() {
        val monday = LocalDate.of(2026, 12, 21)
        val day = monday.plusDays(1)
        val state = TimetableViewModel.UiState.Ready(
            Semester(1, "Test", monday.toString(), 8),
            listOf(TimeSlot(semesterId = 1, orderIndex = 1, startTime = "08:00", endTime = "08:45")),
            listOf(datedCourse(123, "Tue", day)), 1, 1, false, monday,
        )
        val theme = mutableStateOf(ColorTheme.PURPLE)
        compose.setContent {
            TimetableTheme(colorTheme = theme.value, darkTheme = true) {
                TodayHome(state, onOpenCourse = {}, date = day, topPadding = 40.dp,
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface))
            }
        }
        for (palette in ColorTheme.entries) {
            compose.runOnIdle { theme.value = palette }
            compose.waitForIdle()
            val px = compose.onRoot().captureToImage().toPixelMap()
            for (label in listOf("12月22日", "当天有 1 项课程安排", "当天安排", "正在查看")) {
                val box = compose.onNodeWithText(label, substring = true).fetchSemanticsNode().boundsInRoot
                assertTrue("$palette $label bounds=$box", box.width > 0 && box.height > 0)
                var brightInk = 0
                var backdrop = 0
                for (y in box.top.toInt().coerceAtLeast(0) until box.bottom.toInt().coerceAtMost(px.height))
                    for (x in box.left.toInt().coerceAtLeast(0) until box.right.toInt().coerceAtMost(px.width)) {
                    val c = px[x, y]
                    if (minOf(c.red, c.green, c.blue) > .82f) brightInk++
                    if (maxOf(c.red, c.green, c.blue) < .6f) backdrop++
                }
                assertTrue("$palette $label: light glyphs=$brightInk dark background=$backdrop",
                    brightInk > 10 && backdrop > brightInk)
            }
        }
    }

    private fun datedCourse(id: Long, name: String, date: LocalDate) =
        CourseWithLessons(Course(id, 1, name), listOf(Lesson(id, id, date.dayOfWeek.value, 1, 1, "1,2,3,4,5,6,7,8")))
}
