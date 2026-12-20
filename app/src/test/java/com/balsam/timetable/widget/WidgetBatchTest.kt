package com.balsam.timetable.widget

import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import com.balsam.timetable.data.model.AppSettings
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.data.model.HolidayCalendar
import com.balsam.timetable.data.repo.CurrentTimetable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WidgetBatchTest {
    private val now = LocalDateTime.parse("2026-09-07T08:15")
    private val date = now.toLocalDate().toString()
    private val table = CurrentTimetable(
        Semester(1, "秋", date, 20),
        listOf(TimeSlot(1, 1, 1, "08:00", "08:45")),
        listOf(CourseWithLessons(Course(1, 1, "高数"), listOf(Lesson(1, 1, 2, 1, 1, "1")))),
    )
    private val snapshot = WidgetSnapshot(
        now, table, AppSettings(showWeekend = false, colorTheme = ColorTheme.GREEN),
        HolidayCalendar(makeupDays = setOf(date), makeupDow = mapOf(date to 2)),
    )
    private val all = WidgetKind.entries.toSet()

    @Test
    fun oneReadForAllKindsAndConsistentMakeupDay() {
        var reads = 0
        val views = widgetBatch(all) { reads++; snapshot }
        assertEquals(1, reads)
        assertEquals(ColorTheme.GREEN, views.theme)
        assertTrue(views.today!!.rows.single().running)
        assertEquals(5, views.week!!.days.size)
        assertEquals("高数", views.week.days.first().entries.single().name)
        assertEquals(NextClassState.RUNNING, views.next!!.state)
        assertEquals(now.plusMinutes(30), views.next.flipAt)
    }

    @Test
    fun noWidgetsSkipsReadAndWeekOnlyDoesNotPlanFlip() {
        val empty = widgetBatch(emptySet()) { error("不应读库") }
        assertNull(empty.next)
        val week = widgetBatch(setOf(WidgetKind.WEEK)) { snapshot.copy(settings = AppSettings()) }
        assertEquals(7, week.week!!.days.size)
        assertNull(week.today)
        assertNull(week.next)
    }

    @Test
    fun holidayAndMissingSemesterClearPreviousFlip() {
        val holiday = widgetBatch(all) { snapshot.copy(holidays = HolidayCalendar(offDays = setOf(date))) }
        assertTrue(holiday.today!!.rows.isEmpty())
        assertTrue(holiday.week!!.days.first().offDay)
        assertNull(holiday.next!!.flipAt)
        val missing = widgetBatch(all) { snapshot.copy(table = CurrentTimetable(null, emptyList(), emptyList())) }
        assertEquals(NextClassState.NO_SEMESTER, missing.next!!.state)
        assertEquals("未设置学期", missing.week!!.weekLabel)
        assertEquals("未设置学期", missing.today!!.dateLabel)
    }
}
