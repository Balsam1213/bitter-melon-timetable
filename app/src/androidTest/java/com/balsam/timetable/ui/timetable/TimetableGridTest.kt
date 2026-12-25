package com.balsam.timetable.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import com.balsam.timetable.data.model.TextScale
import com.balsam.timetable.ui.LocalDockSpace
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
        compose.setContent {
            val pager = rememberPagerState { state.value.semester.totalWeeks }
            LaunchedEffect(state.value.week) { pager.scrollToPage(state.value.week - 1) }
            TimetableGrid(state.value, pager = pager, onOpenCourse = { opened = it }, onAddAt = {}) }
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
        compose.setContent {
            val pager = rememberPagerState { state.value.semester.totalWeeks }
            LaunchedEffect(state.value.week) { pager.scrollToPage(state.value.week - 1) }
            TimetableGrid(state.value, pager = pager, onOpenCourse = {}, onAddAt = { added = it }) }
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

    @Test
    fun neighborIsDrawnWhileFingerIsDownAndSettlesOnRelease() {
        compose.setContent {
            val pager = rememberPagerState { initial.semester.totalWeeks }
            TimetableGrid(initial, pager = pager, onOpenCourse = {}, onAddAt = {})
        }
        val viewport = compose.onNodeWithTag("week-pager")
        viewport.performTouchInput {
            down(Offset(width * .85f, height * .25f))
            moveTo(Offset(width * .64f, height * .25f), delayMillis = 80)
            moveTo(Offset(width * .40f, height * .25f), delayMillis = 100)
        }
        val left = compose.onNodeWithTag("week-page-1").fetchSemanticsNode().boundsInRoot
        val right = compose.onNodeWithTag("week-page-2").fetchSemanticsNode().boundsInRoot
        val visibleWidth = viewport.fetchSemanticsNode().boundsInRoot.width
        assertTrue(left.width > visibleWidth * .2f && right.width > visibleWidth * .2f)
        assertTrue(kotlin.math.abs(left.right - right.left) < 2f)
        viewport.performTouchInput {
            moveTo(Offset(width * .1f, height * .25f), delayMillis = 60)
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("week-page-2").assertExists()
        compose.onNodeWithTag("week-page-1").assertDoesNotExist()
        viewport.performTouchInput {
            down(Offset(width * .20f, height * .25f))
            moveTo(Offset(width * .28f, height * .25f), delayMillis = 160)
            advanceEventTime(320)
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("week-page-2").assertExists()
    }

    @Test
    fun narrowWideFontSelectionUsesSingleLineOutsideCustomMorningSlot() {
        var added: LessonPrefill? = null
        val extra = TimeSlot(semesterId = 1, orderIndex = 14, startTime = "11:00", endTime = "11:45")
        val afternoon = TimeSlot(semesterId = 1, orderIndex = 6, startTime = "14:00", endTime = "14:45")
        val current = initial.copy(slots = initial.slots + listOf(extra, afternoon), courses = emptyList())
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f), LocalDockSpace provides 60.dp) {
                Box(Modifier.width(320.dp).height(560.dp)) {
                    val pager = rememberPagerState { current.semester.totalWeeks }
                    TimetableGrid(current, pager = pager, onOpenCourse = {}, onAddAt = { added = it })
                }
            }
        }
        val viewport = compose.onNodeWithTag("grid-viewport").fetchSemanticsNode().boundsInRoot
        val x = compose.onNodeWithText("\u5468\u4e09").fetchSemanticsNode().boundsInRoot.center.x
        val y = compose.onNodeWithText("14").fetchSemanticsNode().boundsInRoot.center.y
        compose.onRoot().performTouchInput { click(Offset(x, y)) }
        val selection = compose.onNodeWithTag("grid-selection").fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag("grid-add-course")
        val action = button.fetchSemanticsNode().boundsInRoot
        assertTrue("action must not cover middle/morning selected row", action.top >= selection.bottom)
        assertTrue("action must not be limited by the narrow weekday column", action.width > selection.width)
        assertTrue("action must fit the viewport", action.left >= viewport.left && action.right <= viewport.right)
        assertSelectionLabelOneLine()
        button.performClick()
        compose.runOnIdle { assertEquals(LessonPrefill(3, 14, 14), added) }
        button.assertDoesNotExist()
    }

    @Test
    fun finalWeekendColumnAndRowKeepActionAboveDockWithExactPrefill() {
        var added: LessonPrefill? = null
        val current = initial.copy(courses = emptyList(), showWeekend = true)
        var dockPx = 0f
        compose.setContent {
            val density = LocalDensity.current
            dockPx = with(density) { 90.dp.toPx() }
            CompositionLocalProvider(LocalDockSpace provides 90.dp) {
                Box(Modifier.width(320.dp).height(360.dp)) {
                    val pager = rememberPagerState { current.semester.totalWeeks }
                    TimetableGrid(current, pager = pager, onOpenCourse = {}, onAddAt = { added = it })
                }
            }
        }
        val viewport = compose.onNodeWithTag("grid-viewport").fetchSemanticsNode().boundsInRoot
        val x = compose.onNodeWithText("\u5468\u65e5").fetchSemanticsNode().boundsInRoot.center.x
        compose.onRoot().performTouchInput {
            swipe(Offset(x, viewport.top + viewport.height * .60f), Offset(x, viewport.top + 10f), 500)
        }
        compose.waitForIdle()
        val slotFive = compose.onNodeWithText("5").fetchSemanticsNode().boundsInRoot.center.y
        compose.onRoot().performTouchInput { click(Offset(x, slotFive)) }
        val selection = compose.onNodeWithTag("grid-selection").fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag("grid-add-course")
        val action = button.fetchSemanticsNode().boundsInRoot
        assertTrue("last row must place action above without obscuring its selection", action.bottom <= selection.top)
        assertTrue("action must remain above reserved dock", action.bottom <= viewport.bottom - dockPx)
        assertTrue("last column action must be clamped inside viewport", action.right <= viewport.right)
        assertTrue(action.width > selection.width)
        assertSelectionLabelOneLine()
        button.performClick()
        compose.runOnIdle { assertEquals(LessonPrefill(7, 5, 5), added) }
    }

    private fun assertSelectionLabelOneLine() {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("＋ 添加课程", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertEquals(1, layout.lineCount)
        assertTrue(
            "selection action truncated: ${layout.size}, lineRight=${layout.getLineRight(0)}, " +
                "lineEnd=${layout.getLineEnd(0, true)}, lineBottom=${layout.getLineBottom(0)}",
            !layout.isLineEllipsized(0) && layout.getLineEnd(0, true) == layout.layoutInput.text.length &&
                layout.getLineRight(0) <= layout.size.width + 1f &&
                layout.getLineBottom(0) <= layout.size.height + 1f,
        )
    }
}
