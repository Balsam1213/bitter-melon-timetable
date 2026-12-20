package com.balsam.timetable.ui.timetable

import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekGroupsTest {
    private fun entry(id: Long, start: Int, end: Int, weeks: String = "1", day: Int = 1) =
        CourseWithLessons(Course(id, 1, "课$id"), listOf(Lesson(0, id, day, start, end, weeks)))

    @Test
    fun chainedOverlapsKeepStableOrderAndNewestActiveCourse() {
        val courses = listOf(entry(8, 2, 3), entry(9, 1, 2, "2"), entry(4, 2, 2), entry(3, 3, 5), entry(5, 6, 7))
        val groups = weekGroups(courses, 1).getValue(1)
        assertEquals(2, groups.size)
        assertEquals(listOf(9L, 8L, 4L, 3L), groups.first().entries.map { it.cwl.course.id })
        assertEquals(8L, groups.first().representative.cwl.course.id)
        assertEquals("另有3门", groups.first().hint)
        assertEquals(9L, weekGroups(courses, 2).getValue(1).first().representative.cwl.course.id)
    }

    @Test
    fun inactiveFallsBackToFirstAndDaysStayIndependent() {
        val data = weekGroups(listOf(entry(2, 1, 2), entry(3, 2, 3), entry(4, 1, 2, "3", 7)), 3)
        assertEquals(2L, data.getValue(1).single().representative.cwl.course.id)
        assertEquals("非本周 · 另有1门", data.getValue(1).single().hint)
        assertTrue(data.getValue(7).single().representative.active)
        assertTrue(weekGroups(emptyList(), 1).isEmpty())
    }
}
