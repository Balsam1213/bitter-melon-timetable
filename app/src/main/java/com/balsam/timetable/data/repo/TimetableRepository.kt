@file:Suppress("TooManyFunctions")

package com.balsam.timetable.data.repo

import androidx.room.withTransaction
import com.balsam.timetable.data.db.AppDatabase
import com.balsam.timetable.data.db.Course
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.db.TimeSlot
import com.balsam.timetable.data.importer.ExportDoc
import com.balsam.timetable.data.importer.ImportPlanner
import com.balsam.timetable.data.importer.ImportResult
import com.balsam.timetable.data.importer.ParsedEntry
import com.balsam.timetable.data.model.CourseColors
import com.balsam.timetable.data.model.LessonLike
import com.balsam.timetable.data.model.WeekLogic
import com.balsam.timetable.data.model.WeeksCodec
import kotlinx.coroutines.flow.Flow

internal data class CurrentTimetable(
    val semester: Semester?,
    val slots: List<TimeSlot>,
    val courses: List<CourseWithLessons>,
)

class TimetableRepository(private val db: AppDatabase) {

    /** 数据变更后由 Graph 挂接：重排提醒 + 刷新桌面小组件 */
    var onDataChanged: (suspend () -> Unit)? = null

    private suspend fun changed() {
        onDataChanged?.invoke()
    }

    // ---------------- 查询 ----------------

    fun semesters(): Flow<List<Semester>> = db.semesterDao().all()
    fun currentSemester(): Flow<Semester?> = db.semesterDao().current()
    suspend fun currentSemesterOnce(): Semester? = db.semesterDao().currentOnce()

    /** 切学期或恢复备份时，三个小组件应看到同一次提交的完整课表。 */
    internal suspend fun currentTimetable(): CurrentTimetable = db.withTransaction {
        val semester = currentSemesterOnce()
        CurrentTimetable(
            semester,
            semester?.let { slotsOnce(it.id) }.orEmpty(),
            semester?.let { coursesOnce(it.id) }.orEmpty(),
        )
    }

    suspend fun semesterById(id: Long): Semester? = db.semesterDao().byId(id)
    suspend fun semesterByNameAndStart(name: String, startDate: String): Semester? =
        db.semesterDao().byNameAndStart(name, startDate)

    fun slots(semesterId: Long): Flow<List<TimeSlot>> = db.timeSlotDao().bySemester(semesterId)
    suspend fun slotsOnce(semesterId: Long): List<TimeSlot> = db.timeSlotDao().bySemesterOnce(semesterId)

    fun coursesWithLessons(semesterId: Long): Flow<List<CourseWithLessons>> = db.courseDao().withLessons(semesterId)
    suspend fun coursesOnce(semesterId: Long): List<CourseWithLessons> = db.courseDao().withLessonsOnce(semesterId)
    suspend fun courseById(id: Long): Course? = db.courseDao().byId(id)

    /** 该学期是否有课程（EXISTS 轻查询，供首页「从未备份」横幅判空） */
    fun hasCourses(semesterId: Long): Flow<Boolean> = db.courseDao().hasCourses(semesterId)

    // ---------------- 学期 ----------------

    /** 返回新建学期 id；slots 为空时用默认节次，copySlotsFrom 指定则复制其节次 */
    suspend fun createSemester(
        name: String,
        startDate: String,
        totalWeeks: Int,
        copySlotsFrom: Long? = null,
        setCurrent: Boolean = false,
        slots: List<Pair<String, String>>? = null,
    ): Long {
        val id = db.withTransaction { insertSemester(name, startDate, totalWeeks, copySlotsFrom, setCurrent, slots) }
        changed()
        return id
    }

    private suspend fun insertSemester(
        name: String,
        startDate: String,
        totalWeeks: Int,
        copySlotsFrom: Long? = null,
        setCurrent: Boolean,
        slots: List<Pair<String, String>>?,
    ): Long {
        val id = db.semesterDao().insert(Semester(name = name, startDate = startDate, totalWeeks = totalWeeks))
        val slotList = when {
            slots != null -> slots.mapIndexed { i, (s, e) -> TimeSlot(semesterId = id, orderIndex = i + 1, startTime = s, endTime = e) }
            copySlotsFrom != null -> db.timeSlotDao().bySemesterOnce(copySlotsFrom)
                .mapIndexed { i, s -> s.copy(id = 0, semesterId = id, orderIndex = i + 1) }
            else -> defaultSlots(id)
        }
        db.timeSlotDao().insertAll(slotList)
        if (setCurrent || db.semesterDao().currentOnce() == null) {
            db.semesterDao().setCurrent(id)
        }
        return id
    }

    /** 默认节次模板：上午 5 节(1-5) + 下午 5 节(6-10) + 晚上 3 节(11-13)；午休/晚休由课间空档自动推导 */
    fun defaultSlots(semesterId: Long): List<TimeSlot> = listOf(
        "08:00" to "08:45", "08:55" to "09:40", "10:00" to "10:45", "10:55" to "11:40", "11:50" to "12:35",
        "14:00" to "14:45", "14:55" to "15:40", "16:00" to "16:45", "16:55" to "17:40", "17:50" to "18:35",
        "19:00" to "19:45", "19:55" to "20:40", "20:50" to "21:35",
    ).mapIndexed { i, (s, e) ->
        TimeSlot(semesterId = semesterId, orderIndex = i + 1, startTime = s, endTime = e)
    }

    suspend fun updateSemester(s: Semester) {
        db.semesterDao().update(s)
        changed()
    }

    suspend fun setCurrentSemester(id: Long) {
        db.semesterDao().setCurrent(id)
        changed()
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        db.semesterDao().byId(id)?.let { db.semesterDao().update(it.copy(isArchived = archived)) }
        changed()
    }

    suspend fun deleteSemester(id: Long) {
        val sem = db.semesterDao().byId(id) ?: return
        db.courseDao().bySemesterOnce(id).forEach { db.courseDao().deleteCourseWithLessons(it.id) }
        db.timeSlotDao().deleteForSemester(id)
        db.semesterDao().delete(id)
        if (sem.isCurrent) {
            db.semesterDao().latestActive()?.let { db.semesterDao().setCurrent(it.id) }
        }
        changed()
    }

    // ---------------- 节次 ----------------

    /** 用给定起止时间整体替换学期节次表（新学期首次导入用） */
    suspend fun replaceSlots(semesterId: Long, ranges: List<Pair<String, String>>) {
        db.timeSlotDao().deleteForSemester(semesterId)
        db.timeSlotDao().insertAll(
            ranges.mapIndexed { i, (s, e) ->
                TimeSlot(semesterId = semesterId, orderIndex = i + 1, startTime = s, endTime = e)
            }
        )
        changed()
    }

    suspend fun updateSlot(slot: TimeSlot) {
        db.timeSlotDao().update(slot)
        changed()
    }

    suspend fun addSlot(semesterId: Long, startTime: String, endTime: String) {
        val next = (db.timeSlotDao().bySemesterOnce(semesterId).maxOfOrNull { it.orderIndex } ?: 0) + 1
        db.timeSlotDao().insert(TimeSlot(semesterId = semesterId, orderIndex = next, startTime = startTime, endTime = endTime))
        changed()
    }

    sealed interface SlotRemoval {
        data object Removed : SlotRemoval
        data object Missing : SlotRemoval
        data class Blocked(val courseNames: List<String>) : SlotRemoval
    }

    suspend fun removeSlot(slot: TimeSlot): SlotRemoval {
        val result = db.withTransaction {
            val slots = db.timeSlotDao().bySemesterOnce(slot.semesterId)
            val current = slots.firstOrNull { it.id == slot.id } ?: return@withTransaction SlotRemoval.Missing
            val affected = db.courseDao().withLessonsOnce(slot.semesterId)
                .filter { course -> course.lessons.any { it.endSlot >= current.orderIndex } }
                .map { it.course.name }
                .distinct()
            if (affected.isNotEmpty()) return@withTransaction SlotRemoval.Blocked(affected)

            db.timeSlotDao().delete(current.id)
            val rest = slots.filter { it.orderIndex > current.orderIndex }
                .map { it.copy(orderIndex = it.orderIndex - 1) }
            db.timeSlotDao().updateAll(rest)
            SlotRemoval.Removed
        }
        if (result == SlotRemoval.Removed) changed()
        return result
    }

    // ---------------- 课程 ----------------

    suspend fun saveCourse(course: Course, lessons: List<Lesson>) {
        db.withTransaction {
            if (course.id == 0L) {
                val id = db.courseDao().insert(course)
                db.lessonDao().insertAll(lessons.map { it.copy(courseId = id) })
            } else {
                db.courseDao().update(course)
                db.courseDao().deleteLessonsOf(course.id)
                db.lessonDao().insertAll(lessons.map { it.copy(id = 0, courseId = course.id) })
            }
        }
        changed()
    }

    suspend fun deleteCourse(courseId: Long) {
        db.courseDao().deleteCourseWithLessons(courseId)
        changed()
    }

    /** 返回与候选时间段冲突的课程（可排除某课程自身，用于编辑场景） */
    suspend fun findConflicts(semesterId: Long, candidate: LessonLike, excludeCourseId: Long): List<CourseWithLessons> =
        db.courseDao().withLessonsOnce(semesterId).filter { cwl ->
            cwl.course.id != excludeCourseId && cwl.lessons.any { WeekLogic.conflicts(candidate, it) }
        }

    // ---------------- 导入 / 导出 ----------------

    /**
     * 把解析好的条目导入学期：先经 ImportPlanner 校验/去重/周次收敛，再在事务里执行。
     * 必须整体是一个事务——中途失败不能留下删了旧课却没进新课的半截数据。
     */
    suspend fun importEntries(semesterId: Long, entries: List<ParsedEntry>, clearExisting: Boolean): ImportResult {
        val result = db.withTransaction { writeImportEntries(semesterId, entries, clearExisting) }
        changed()
        return result
    }

    private suspend fun writeImportEntries(
        semesterId: Long,
        entries: List<ParsedEntry>,
        clearExisting: Boolean,
    ): ImportResult {
        if (clearExisting) {
            db.courseDao().bySemesterOnce(semesterId).forEach { db.courseDao().deleteCourseWithLessons(it.id) }
        }
        val existing = db.courseDao().withLessonsOnce(semesterId).map { cwl ->
            ImportPlanner.ExistingCourse(
                name = cwl.course.name.trim(),
                teacher = cwl.course.teacher.trim(),
                lessons = cwl.lessons.map { l ->
                    ImportPlanner.LessonFingerprint(
                        dayOfWeek = l.dayOfWeek,
                        startSlot = l.startSlot,
                        endSlot = l.endSlot,
                        weeks = l.weekSet,
                        location = l.location.trim(),
                    )
                },
            )
        }
        val slots = db.timeSlotDao().bySemesterOnce(semesterId).sortedBy { it.orderIndex }
        val plan = ImportPlanner.plan(
            entries = entries,
            existing = existing,
            totalWeeks = db.semesterDao().byId(semesterId)?.totalWeeks ?: 0,
        )
        // 识别出的节次超出当前节次表时自动追加行（45 分钟一节、10 分钟间隔顺延），
        // 避免高节次课程（如第 11-12 节）被钳制丢失
        if (slots.isNotEmpty() && plan.maxSlotNeeded > slots.size) {
            var cur = runCatching { java.time.LocalTime.parse(slots.last().endTime) }
                .getOrDefault(java.time.LocalTime.of(21, 0))
            val toAdd = mutableListOf<TimeSlot>()
            for (n in (slots.size + 1)..plan.maxSlotNeeded) {
                val end = cur.plusMinutes(45)
                toAdd.add(
                    TimeSlot(
                        semesterId = semesterId,
                        orderIndex = n,
                        startTime = cur.toString().take(5),
                        endTime = end.toString().take(5),
                    )
                )
                cur = end.plusMinutes(10)
            }
            db.timeSlotDao().insertAll(toAdd)
        }
        var colorIdx = db.courseDao().bySemesterOnce(semesterId).size
        plan.courses.forEach { pc ->
            val courseId = db.courseDao().insert(
                Course(
                    semesterId = semesterId,
                    name = pc.name,
                    teacher = pc.teacher,
                    colorArgb = CourseColors.pick(colorIdx++),
                )
            )
            db.lessonDao().insertAll(pc.lessons.map { pl ->
                Lesson(
                    courseId = courseId,
                    dayOfWeek = pl.dayOfWeek,
                    startSlot = pl.startSlot,
                    endSlot = pl.endSlot,
                    weeks = WeeksCodec.format(pl.weeks),
                    location = pl.location,
                )
            })
        }
        return ImportResult(
            importedCourses = plan.courses.size,
            skippedDuplicates = plan.skippedDuplicates,
            invalid = plan.invalid,
        )
    }

    /** 导入本应用导出的 JSON 文档；学期同名同起始日则合并，否则新建并设为当前 */
    suspend fun importFromDoc(
        doc: ExportDoc,
        entries: List<ParsedEntry> = doc.entries.map { it.toParsedEntry() },
    ): ImportResult {
        val result = db.withTransaction {
            val existing = db.semesterDao().byNameAndStart(doc.semester.name, doc.semester.startDate)
            val semesterId = existing?.id ?: insertSemesterFromDoc(doc)
            writeImportEntries(semesterId, entries, clearExisting = false)
        }
        changed()
        return result
    }

    private suspend fun insertSemesterFromDoc(doc: ExportDoc): Long = insertSemester(
        name = doc.semester.name,
        startDate = doc.semester.startDate,
        totalWeeks = doc.semester.totalWeeks,
        setCurrent = true,
        slots = doc.slots.map { it.start to it.end }.ifEmpty { null },
    )

    /**
     * 从备份文档恢复到指定学期（从备份恢复页专用，区别于普通导入的 importFromDoc）：
     * - [replaceAll] = false：合并恢复——备份课程并入目标学期，重复条目自动跳过，不动学期字段与节次
     * - [replaceAll] = true：完整恢复——学期名称/开学日/总周数与节次表整体以备份为准，
     *   清空目标学期全部课程后写入学期条目；备份无节次数据时保留现有节次表
     * - [semesterId] 为空时按备份新建学期并设为当前；新建与写入课程一起提交
     * 整体包在一个事务里，任何一步失败全部回滚（原有数据分毫不动）。
     * 完整恢复前请先经 [com.balsam.timetable.data.backup.AutoBackup.writeSnapshot] 落盘快照。
     */
    suspend fun restoreDoc(semesterId: Long?, doc: ExportDoc, replaceAll: Boolean): ImportResult {
        val result = db.withTransaction {
            val entries = doc.entries.map { it.toParsedEntry() }
            if (semesterId == null) {
                return@withTransaction writeImportEntries(insertSemesterFromDoc(doc), entries, clearExisting = false)
            }
            val sem = db.semesterDao().byId(semesterId) ?: error("目标学期不存在，可能已被删除")
            if (replaceAll) {
                db.semesterDao().update(
                    sem.copy(
                        name = doc.semester.name.ifBlank { sem.name },
                        startDate = doc.semester.startDate,
                        totalWeeks = doc.semester.totalWeeks.coerceIn(1, 40),
                    ),
                )
                if (doc.slots.isNotEmpty()) {
                    db.timeSlotDao().deleteForSemester(semesterId)
                    db.timeSlotDao().insertAll(
                        doc.slots.mapIndexed { i, s ->
                            TimeSlot(semesterId = semesterId, orderIndex = i + 1, startTime = s.start, endTime = s.end)
                        },
                    )
                }
            }
            writeImportEntries(semesterId, entries, clearExisting = replaceAll)
        }
        changed() // 事务确认提交后再统一重排提醒 + 刷小组件
        return result
    }

    suspend fun exportDoc(semesterId: Long): ExportDoc? {
        val sem = db.semesterDao().byId(semesterId) ?: return null
        val slots = db.timeSlotDao().bySemesterOnce(semesterId).sortedBy { it.orderIndex }
        val courses = db.courseDao().withLessonsOnce(semesterId)
        return ExportDoc(
            semester = com.balsam.timetable.data.importer.ExportSemester(sem.name, sem.startDate, sem.totalWeeks),
            slots = slots.map { com.balsam.timetable.data.importer.ExportSlot(it.startTime, it.endTime) },
            entries = courses.flatMap { cwl ->
                cwl.lessons.map { l ->
                    com.balsam.timetable.data.importer.ExportEntry.fromWeeks(
                        name = cwl.course.name,
                        teacher = cwl.course.teacher,
                        location = l.location,
                        day = l.dayOfWeek,
                        startSlot = l.startSlot,
                        endSlot = l.endSlot,
                        weekSet = l.weekSet,
                    )
                }
            },
        )
    }
}
