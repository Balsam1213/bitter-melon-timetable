package com.balsam.timetable.data.db

import android.util.Log
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.data.importer.ParsedEntry
import com.balsam.timetable.data.repo.TimetableRepository
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.system.measureNanoTime

/** 仅按需在独立测试库中运行，避免用共享设备的计时结果判定 CI 成败。 */
class IndexBenchmark {
    private val candidates = mapOf(
        "courses" to ("courses(semesterId,name)" to "SELECT * FROM courses WHERE semesterId=1 ORDER BY name"),
        "lessons" to ("lessons(courseId)" to "SELECT * FROM lessons WHERE courseId IN (1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20)"),
        "slots" to ("time_slots(semesterId,orderIndex)" to "SELECT * FROM time_slots WHERE semesterId=1 ORDER BY orderIndex"),
    )

    @Test
    fun compare() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "index-benchmark.db"
        for (terms in listOf(2, 20)) {
            context.deleteDatabase(name)
            val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            try {
                val repo = TimetableRepository(db)
                val entries = (1..20).map { ParsedEntry(name = "课程$it") }
                db.withTransaction {
                    repeat(terms) { i ->
                        val id = repo.createSemester("学期$i", "2026-09-07", 20)
                        repeat(if (terms == 2) 20 else 100) { j ->
                            val course = db.courseDao().insert(Course(semesterId = id, name = "课程$j"))
                            db.lessonDao().insertAll((1..3).map { day ->
                                Lesson(courseId = course, dayOfWeek = day, startSlot = 1, endSlot = 2, weeks = "1,2,3")
                            })
                        }
                    }
                }
                val sql = db.openHelper.writableDatabase
                val scenarios = listOf("none") + candidates.keys
                val times = mutableMapOf<String, MutableList<Long>>()
                // 交错运行对照组和单索引组，避免把 JIT 预热收益算到某个索引上。
                repeat(8) { round ->
                    for (key in if (round % 2 == 0) scenarios else scenarios.reversed()) {
                        val index = candidates[key]
                        if (index != null) sql.execSQL("CREATE INDEX candidate ON ${index.first}")
                        if (terms == 2) {
                            repo.importEntries(1, entries, true)
                            val course = repo.coursesOnce(1).first()
                            sample(times, "$key/save") { repo.saveCourse(course.course, course.lessons) }
                            sample(times, "$key/import") { repo.importEntries(1, entries, true) }
                        } else {
                            for ((table, candidate) in candidates) {
                                if (key != "none" && key != table) continue
                                val query = candidate.second
                                if (round == 0) sql.query("EXPLAIN QUERY PLAN $query").use { cursor ->
                                    while (cursor.moveToNext()) Log.i(TAG, "$key/$table ${cursor.getString(3)}")
                                }
                                sample(times, "$key/$table") {
                                    sql.query(query).use { cursor -> while (cursor.moveToNext()) cursor.getLong(0) }
                                }
                            }
                            sample(times, "$key/relation") { repo.coursesOnce(1) }
                        }
                        if (index != null) sql.execSQL("DROP INDEX candidate")
                    }
                }
                for ((key, values) in times) {
                    val sorted = values.sorted()
                    Log.i(TAG, "$terms terms $key n=${sorted.size} P95=${sorted[sorted.size * 95 / 100 - 1] / 1e6} ms")
                }
            } finally {
                db.close()
                context.deleteDatabase(name)
            }
        }
    }

    private suspend fun sample(times: MutableMap<String, MutableList<Long>>, key: String, run: suspend () -> Unit) {
        repeat(3) { run() }
        val samples = times.getOrPut(key) { mutableListOf() }
        repeat(10) { samples.add(measureNanoTime { run() }) }
    }

    private companion object {
        const val TAG = "IndexBenchmark"
    }
}
