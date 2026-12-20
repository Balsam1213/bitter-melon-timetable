package com.balsam.timetable.ui.timetable

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import com.balsam.timetable.data.model.TextScale
import com.balsam.timetable.ui.course.CourseEditViewModel.LessonPrefill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TimetableGridTest {
    @get:Rule val compose = createComposeRule()

    private val monday = LocalDate.parse("2026-09-07")
    private val first = CourseWithLessons(Course(1, 1, "甲"), listOf(Lesson(1, 1, 1, 1, 2, "1")))
    private val second = CourseWithLessons(Course(2, 1, "乙"), listOf(Lesson(2, 2, 1, 1, 2, "2")))
    private val initial = TimetableViewModel.UiState.Ready(
        Semester(1, "秋", monday.toString(), 20),
        (1..5).map { TimeSlot(semesterId = 1, orderIndex = it, startTime = "08:00", endTime = "08:45") },
        listOf(first, second), 1, 1, false, monday,
    )

    @Test
    fun overlapSwitchWeekAndEdit() {
        val state = mutableStateOf(initial)
        var opened = 0L
        compose.setContent { TimetableGrid(state.value, onPrevWeek = {}, onNextWeek = {}, onOpenCourse = { opened = it }, onAddAt = {}) }
        compose.onNodeWithText("甲").performClick()
        compose.onNodeWithText("时间重叠的课程").assertExists()
        compose.onNodeWithText("乙").performClick()
        compose.runOnIdle {
            assertEquals(2L, opened)
            state.value = initial.copy(week = 2)
        }
        compose.waitForIdle()
        compose.onNodeWithText("乙").assertExists()
        compose.onNodeWithText("甲").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(courses = listOf(first)) }
        compose.onNodeWithText("非本周").assertExists()
    }

    @Test
    fun draggingUsesNewMetricsWithoutReadingCoursesAgain() {
        var reads = 0
        val counted = object : AbstractList<CourseWithLessons>() {
            override val size = initial.courses.size
            override fun get(index: Int): CourseWithLessons {
                reads++
                return initial.courses[index]
            }
        }
        val state = mutableStateOf(initial.copy(courses = counted))
        var added: LessonPrefill? = null
        compose.setContent { TimetableGrid(state.value, onPrevWeek = {}, onNextWeek = {}, onOpenCourse = {}, onAddAt = { added = it }) }
        compose.runOnIdle {
            assertTrue(reads > 0)
            state.value = state.value.copy(textScale = TextScale.SMALL, compactGrid = true)
        }
        compose.waitForIdle()
        val before = reads
        fun cell(slot: Int): Offset {
            val x = compose.onNodeWithText("周三").fetchSemanticsNode().boundsInRoot.center.x
            val y = compose.onNodeWithText(slot.toString()).fetchSemanticsNode().boundsInRoot.center.y
            return Offset(x, y)
        }
        val from = cell(3)
        val to = cell(5)
        compose.onRoot().performTouchInput { click(from) }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipe(from, to, 400) }
        compose.onNodeWithText("＋ 添加课程").performClick()
        compose.runOnIdle {
            assertEquals(LessonPrefill(3, 3, 5), added)
            assertEquals(before, reads)
        }
    }
}
