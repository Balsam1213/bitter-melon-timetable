package com.balsam.timetable.ui.timetable

import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.model.WeekLogic

internal data class LessonRef(val cwl: CourseWithLessons, val lesson: Lesson, val active: Boolean)

internal class LessonGroup(val entries: List<LessonRef>) {
    val representative = entries.filter { it.active }.maxByOrNull { it.cwl.course.id } ?: entries.first()
    val hint = buildList {
        if (!representative.active) add("非本周")
        if (entries.size > 1) add("另有${entries.size - 1}门")
    }.joinToString(" · ").ifEmpty { null }
}

internal fun weekGroups(courses: List<CourseWithLessons>, week: Int): Map<Int, List<LessonGroup>> =
    courses.flatMap { course ->
        course.lessons.map { LessonRef(course, it, WeekLogic.lessonActive(week, it.weekSet)) }
    }.groupBy { it.lesson.dayOfWeek }.mapValues { (_, day) ->
        // 稳定排序保留同节次的弹窗顺序。记录整组最晚结束节次，避免漏掉链式重叠。
        val groups = mutableListOf<MutableList<LessonRef>>()
        var end = Int.MIN_VALUE
        for (ref in day.sortedBy { it.lesson.startSlot }) {
            if (groups.isEmpty() || ref.lesson.startSlot > end) groups.add(mutableListOf())
            groups.last().add(ref)
            end = maxOf(end, ref.lesson.endSlot)
        }
        groups.map(::LessonGroup)
    }
