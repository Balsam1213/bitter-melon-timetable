package com.balsam.timetable.data.model

import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DailyScheduleTest {
    private val semester = Semester(1, "秋季学期", "2026-11-09", 3)
    private val now = LocalDateTime.of(2026, 11, 16, 10, 15)
    private val slots = listOf(
        TimeSlot(semesterId = 1, orderIndex = 1, startTime = "10:00", endTime = "10:45"),
        TimeSlot(semesterId = 1, orderIndex = 2, startTime = "14:00", endTime = "14:45"),
    )
    private fun course(id: Long, name: String, weekday: Int, weeks: String, slot: Int = 1) =
        CourseWithLessons(
            Course(id, 1, name),
            listOf(Lesson(id, id, weekday, slot, slot, weeks, "A101")),
        )
    private val courses = listOf(
        course(1, "第一周周日", 7, "1"),
        course(2, "第二周周一", 1, "2"),
        course(3, "第二周周二", 2, "2"),
        course(4, "第三周周一", 1, "3"),
        course(5, "第二周下午", 1, "2", 2),
    )

    private fun schedule(date: String, holidays: HolidayCalendar = HolidayCalendar()) =
        scheduleForDate(LocalDate.parse(date), now, semester, slots, courses, holidays)

    @Test
    fun actualTodayRetainsLiveStatusAndCountdownTarget() {
        val day = schedule("2026-11-16")
        assertTrue(day.isToday)
        assertEquals(2, day.week)
        assertEquals(listOf(LessonStatus.RUNNING, LessonStatus.UPCOMING), day.lessons.map { it.status })
        assertEquals("第二周周一", TodayLogic.currentOrNext(day.lessons)?.cwl?.course?.name)
    }

    @Test
    fun pastAndFutureAreNotLiveAndUseSelectedDayAndWeek() {
        val past = schedule("2026-11-15")
        assertEquals(DayRelation.PAST, past.relation)
        assertFalse(past.isToday)
        assertEquals(1, past.week)
        assertEquals("第一周周日", past.lessons.single().cwl.course.name)
        assertEquals(LessonStatus.DONE, past.lessons.single().status)

        val tomorrow = schedule("2026-11-17")
        assertEquals(DayRelation.FUTURE, tomorrow.relation)
        assertFalse(tomorrow.isToday)
        assertEquals("第二周周二", tomorrow.lessons.single().cwl.course.name)
        assertEquals(LessonStatus.UPCOMING, tomorrow.lessons.single().status)

        val nextMonday = schedule("2026-11-23")
        assertEquals(3, nextMonday.week)
        assertEquals("第三周周一", nextMonday.lessons.single().cwl.course.name)
    }

    @Test
    fun semesterBoundsAndOffDaysNeverLeakScheduledClasses() {
        val before = schedule("2026-11-08")
        assertNull(before.week)
        assertTrue(before.beforeTerm)
        assertTrue(before.lessons.isEmpty())
        val after = schedule("2026-11-30")
        assertNull(after.week)
        assertFalse(after.beforeTerm)
        assertTrue(after.lessons.isEmpty())
        val holiday = schedule("2026-11-16", HolidayCalendar(offDays = setOf("2026-11-16")))
        assertTrue(holiday.isOff)
        assertTrue(holiday.lessons.isEmpty())
    }

    @Test
    fun makeupUsesSelectedDateWeekAndMappedWeekday() {
        val makeup = schedule(
            "2026-11-21",
            HolidayCalendar(makeupDays = setOf("2026-11-21"), makeupDow = mapOf("2026-11-21" to 2)),
        )
        assertEquals(DayStatus.Makeup(2), makeup.dayStatus)
        assertEquals(2, makeup.week)
        assertEquals("第二周周二", makeup.lessons.single().cwl.course.name)
    }

    @Test
    fun futureMidnightLessonCannotBeRunningAndPastUnknownTimeCannotBeUpcoming() {
        val midnight = listOf(TimeSlot(semesterId = 1, orderIndex = 1, startTime = "00:00", endTime = "00:45"))
        val future = scheduleForDate(
            now.toLocalDate().plusDays(1), now, semester, midnight, courses, HolidayCalendar(),
        )
        assertEquals(LessonStatus.UPCOMING, future.lessons.single().status)
        val past = scheduleForDate(
            now.toLocalDate().minusDays(1), now, semester, emptyList(), courses, HolidayCalendar(),
        )
        assertEquals(LessonStatus.DONE, past.lessons.single().status)
    }
}
