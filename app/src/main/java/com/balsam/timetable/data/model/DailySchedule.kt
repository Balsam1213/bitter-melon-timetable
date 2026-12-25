package com.balsam.timetable.data.model

import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** A day being browsed uses its own semester week and holiday rule. A historical/future
 * day never participates in the live running/next-lesson countdown. */
internal data class DailySchedule(
    val date: LocalDate,
    val week: Int?,
    val dayStatus: DayStatus,
    val relation: DayRelation,
    val beforeTerm: Boolean,
    val lessons: List<TodayLesson>,
) {
    val isToday: Boolean get() = relation == DayRelation.TODAY
    val isOff: Boolean get() = dayStatus == DayStatus.Off
}

internal enum class DayRelation { PAST, TODAY, FUTURE }

internal fun scheduleForDate(
    date: LocalDate,
    now: LocalDateTime,
    semester: Semester,
    slots: List<TimeSlot>,
    courses: List<CourseWithLessons>,
    holidays: HolidayCalendar,
): DailySchedule {
    val week = WeekLogic.weekOf(date, semester.startDate, semester.totalWeeks)
    val relation = when {
        date < now.toLocalDate() -> DayRelation.PAST
        date > now.toLocalDate() -> DayRelation.FUTURE
        else -> DayRelation.TODAY
    }
    val dayStatus = holidays.statusOf(date)
    val time = when (relation) {
        DayRelation.PAST -> LocalTime.MAX
        DayRelation.FUTURE -> LocalTime.MIN
        DayRelation.TODAY -> now.toLocalTime()
    }
    val lessons = if (week == null || dayStatus == DayStatus.Off) emptyList() else {
        TodayLogic.todayLessons(time, holidays.effectiveDayOfWeek(date), week, slots, courses)
            .let { entries ->
                // Even a lesson scheduled at midnight or with missing time data must not
                // look like it is in progress on a non-current date.
                when (relation) {
                    DayRelation.PAST -> entries.map { it.copy(status = LessonStatus.DONE) }
                    DayRelation.FUTURE -> entries.map { it.copy(status = LessonStatus.UPCOMING) }
                    DayRelation.TODAY -> entries
                }
            }
    }
    return DailySchedule(
        date, week, dayStatus, relation,
        date < WeekLogic.weekMonday(semester.startDate, 1), lessons,
    )
}
