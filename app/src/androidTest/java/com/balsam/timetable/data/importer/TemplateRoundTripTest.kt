package com.balsam.timetable.data.importer

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateRoundTripTest {
    private fun read(name: String): ByteArray = InstrumentationRegistry.getInstrumentation()
        .targetContext.assets.open("templates/$name").use { it.readBytes() }

    @Test
    fun downloadableSamplesAgreeOnAllSixLessonsAndWeekRules() {
        val csv = CsvImporter.parse(read("list-sample.csv")).sortedBy { it.dayOfWeek }
        assertEquals(listOf("高等数学", "大学英语", "物理实验", "工业设计", "体育", "艺术鉴赏"), csv.map { it.name })
        assertEquals((1..6).toList(), csv.map { it.dayOfWeek })
        assertEquals((1..15 step 2).toSet(), csv[1].weeks)
        assertEquals((2..16 step 2).toSet(), csv[2].weeks)
        assertEquals((5..8).toSet(), csv.last().weeks)
        for (asset in listOf("list-sample.xlsx", "grid-sample.xlsx")) {
            val parsed = RowMapper.fromRows(XlsxParser.parse(read(asset))).sortedBy { it.dayOfWeek }
            assertEquals(asset, csv.map { it.copy(original = "") }, parsed.map { it.copy(original = "") })
        }
    }

    @Test
    fun blankDownloadsNeverImportDemonstrationCourses() {
        assertTrue(CsvImporter.parse(read("list.csv")).isEmpty())
        for (asset in listOf("list.xlsx", "grid.xlsx"))
            assertTrue(asset, RowMapper.fromRows(XlsxParser.parse(read(asset))).isEmpty())
    }
}
