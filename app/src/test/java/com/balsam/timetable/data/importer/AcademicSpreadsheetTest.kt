package com.balsam.timetable.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AcademicSpreadsheetTest {
    private fun worksheet(xml: String): ExcelTable {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(xml.toByteArray())
            zip.closeEntry()
        }
        return XlsxParser.tables(out.toByteArray()).values.single()
    }

    private fun cell(ref: String, text: String) = """<c r="$ref" t="inlineStr"><is><t>$text</t></is></c>"""
    private fun row(index: Int, vararg cells: String) = """<row r="$index">${cells.joinToString("")}</row>"""

    @Test fun twoBlocksInAMergedCellHaveIndependentFieldsAndExplicitSlotRanges() {
        val source = listOf(
            row(1, cell("A1", "示例课表")),
            row(4, cell("A4", "节次"), cell("B4", "星期一"), cell("C4", "星期二")),
            row(8, cell("A8", "第3节"), cell("B8", "A201 制造基础（甲老师）\n1-8周（20人）\nB302 方法论(乙老师)\n9-16周(0人)"),
                cell("C8", "C202 语言（提高班）(丙老师) 1-5,9-11周(单周)(8人)")),
            row(9, cell("A9", "第4节")),
            row(10, cell("A10", "第5节")),
            row(11, cell("A11", "第6节"), cell("C11", "英语 1-16周(0人)")),
        ).joinToString("")
        val sheet = worksheet("""<worksheet><sheetData>$source</sheetData><mergeCells>
            <mergeCell ref="A1:C1"/><mergeCell ref="B8:B10"/><mergeCell ref="C8:C9"/>
            </mergeCells></worksheet>""")
        val entries = RowMapper.fromRows(sheet.rows, geometry = sheet.geometry)
        assertEquals(listOf("制造基础", "方法论", "语言（提高班）", "英语"), entries.map { it.name })
        assertEquals(listOf("甲老师", "乙老师", "丙老师", ""), entries.map { it.teacher })
        assertEquals(listOf("A201", "B302", "C202", ""), entries.map { it.location })
        assertEquals(listOf(3 to 5, 3 to 5, 3 to 4, 6 to 6), entries.map { it.startSlot to it.endSlot })
        assertEquals(listOf(1, 1, 2, 2), entries.map { it.dayOfWeek })
        assertEquals(listOf((1..8).toSet(), (9..16).toSet(), setOf(1, 3, 5, 9, 11), (1..16).toSet()), entries.map { it.weeks })
        assertFalse(entries[0].original.contains("方法论"))
        assertFalse(entries[0].original.contains("语言"))
    }

    @Test fun exactSpreadsheetNamesNeverFuzzilyMergeAndClocksDoNotBecomePeriods() {
        val rows = listOf(
            listOf("节次", "周一", "周二"),
            listOf("1", "材料工学", "通识课"), listOf("2", "材料工学B", "通识课"),
            listOf("08:00–08:45", "课程实验(甲老师) 1周(0人)"),
        )
        val entries = RowMapper.fromRows(rows).associateBy { it.name }
        assertEquals(4, entries.size)
        assertEquals(1, entries.getValue("材料工学").endSlot)
        assertEquals(2, entries.getValue("材料工学B").startSlot)
        assertEquals(2, entries.getValue("通识课").endSlot)
        assertEquals(0, entries.getValue("课程实验").startSlot)
    }

    @Test fun countsAreOptionalWhenEachBlockHasExplicitWeeksAndMetadata() {
        val rows = listOf(
            listOf("节次", "周一", "周二"),
            listOf("上午第3-4节（09:50–11:25）", "G203 设计(陈老师) 1-4周\nF201 计算(周老师) 5-8周"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(listOf("设计", "计算"), entries.map { it.name })
        assertEquals(listOf("陈老师", "周老师"), entries.map { it.teacher })
        assertEquals(listOf(3 to 4, 3 to 4), entries.map { it.startSlot to it.endSlot })
    }
}
