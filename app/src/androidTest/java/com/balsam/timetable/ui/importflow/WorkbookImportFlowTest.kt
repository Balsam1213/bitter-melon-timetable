package com.balsam.timetable.ui.importflow

import android.net.Uri
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.Graph
import com.balsam.timetable.data.db.AppDatabase
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WorkbookImportFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fileUriShowsSplitCoursesAndPersistsMergedPeriods() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val xlsx = File.createTempFile("grid-import-", ".xlsx", context.cacheDir)
        try {
            Graph.swapForTest(db)
            runBlocking { Graph.repository.createSemester("演示", "2026-09-07", 16, setCurrent = true) }
            ZipOutputStream(xlsx.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
                zip.write(WORKSHEET.toByteArray())
                zip.closeEntry()
            }
            val vm = ImportViewModel()
            compose.setContent {
                TimetableTheme(colorTheme = ColorTheme.PURPLE) {
                    ImportScreen(freshSemester = true, onBack = {}, onManualAdd = {}, onOpenWebImport = {}, vm = vm)
                }
            }
            compose.runOnIdle { vm.parseFileFromUri(Uri.fromFile(xlsx)) }
            compose.waitUntil(10_000) { !vm.ui.value.busy && vm.ui.value.entries.size == 2 }
            compose.onNodeWithText("共 2 条记录", substring = true).assertExists()
            val entries = vm.ui.value.entries
            assertEquals(listOf("图形基础", "材料构成"), entries.map { it.name })
            assertEquals(listOf("王老师", "李老师"), entries.map { it.teacher })
            assertEquals(listOf("B201", "D302"), entries.map { it.location })
            assertEquals(listOf(3 to 4, 3 to 4), entries.map { it.startSlot to it.endSlot })
            assertEquals(listOf((1..8).toSet(), (9..16).toSet()), entries.map { it.weeks })
            compose.runOnIdle { vm.confirmImport() }
            compose.waitUntil(10_000) { vm.ui.value.importResult != null }
            runBlocking {
                val repo = Graph.repository
                val records = repo.coursesOnce(checkNotNull(repo.currentSemesterOnce()).id)
                assertEquals(setOf("图形基础", "材料构成"), records.map { it.course.name }.toSet())
                assertEquals(setOf(3 to 4), records.flatMap { it.lessons }.map { it.startSlot to it.endSlot }.toSet())
            }
        } finally {
            xlsx.delete()
            db.close()
        }
    }

    private companion object {
        val WORKSHEET = """<worksheet><sheetData>
            <row r="1"><c r="A1" t="inlineStr"><is><t>节次</t></is></c>
            <c r="B1" t="inlineStr"><is><t>周一</t></is></c><c r="C1" t="inlineStr"><is><t>周二</t></is></c></row>
            <row r="2"><c r="A2" t="inlineStr"><is><t>第3节</t></is></c>
            <c r="B2" t="inlineStr"><is><t>B201 图形基础（王老师）1-8周（5人）
            D302 材料构成（李老师）9-16周（0人）</t></is></c></row>
            <row r="3"><c r="A3" t="inlineStr"><is><t>第4节</t></is></c></row>
            </sheetData><mergeCells><mergeCell ref="B2:B3"/></mergeCells></worksheet>"""
    }
}
