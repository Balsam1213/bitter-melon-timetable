package com.balsam.timetable.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RowMapperTest {

    @Test
    fun `表头列名识别`() {
        val rows = listOf(
            listOf("星期", "节次", "课程名称", "教师", "地点", "开始周", "结束周", "单双周"),
            listOf("周一", "1-2节", "高等数学", "王老师", "A101", "1", "16", "每周"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(1, entries.size)
        val e = entries.first()
        assertEquals("高等数学", e.name)
        assertEquals("王老师", e.teacher)
        assertEquals("A101", e.location)
        assertEquals(1, e.dayOfWeek)
        assertEquals(1, e.startSlot)
        assertEquals(2, e.endSlot)
        assertEquals((1..16).toSet(), e.weeks)
    }

    @Test
    fun `表头乱序列映射`() {
        // 列顺序与模板不同也能按表头名找到
        val rows = listOf(
            listOf("课程", "周几", "节数", "教室", "老师", "起始周", "截止周"),
            listOf("大学英语", "周五", "3~4", "B202", "李老师", "2", "17"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(1, entries.size)
        val e = entries.first()
        assertEquals("大学英语", e.name)
        assertEquals(5, e.dayOfWeek)
        assertEquals(3, e.startSlot)
        assertEquals(4, e.endSlot)
        assertEquals((2..17).toSet(), e.weeks)
    }

    @Test
    fun `无表头按模板顺序`() {
        // 模板列序：星期,节次,课程,教师,地点,开始周,结束周,单双周
        val rows = listOf(
            listOf("周一", "1-2", "大学英语", "李老师", "B202", "2", "17", "双周"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(1, entries.size)
        val e = entries.first()
        assertEquals("大学英语", e.name)
        assertEquals(1, e.dayOfWeek)
        assertEquals("B202", e.location)
        assertEquals(((2..17).filter { it % 2 == 0 }).toSet(), e.weeks)
    }

    @Test
    fun `明确周次不混入节次`() {
        val rows = listOf(
            listOf("周一", "1-2", "高等数学", "", "A101", "", "", "3-4周 单周"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(1, entries.size)
        assertEquals(setOf(3), entries.first().weeks)
    }

    @Test
    fun `缺节次保留待补且周次默认全学期`() {
        // 节次列留空（不能用「节」，它会被表头检测识别成列名）
        val rows = listOf(
            listOf("周一", "", "高等数学", "", "A101", "", "", ""),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(1, entries.size)
        assertEquals((1..16).toSet(), entries.first().weeks)
        assertEquals(0, entries.first().startSlot)
        assertEquals(0, entries.first().endSlot)
    }

    @Test
    fun `无效行保留原文并标记待修正`() {
        val rows = listOf(
            listOf("星期", "节次", "课程名称"),
            listOf("", "1-2", "无名课程"),
            listOf("周八", "1-2", "星期无效"),
            listOf("周一", "", "节次缺失"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(3, entries.size)
        assertTrue(entries.all { it.original.contains(it.name) && ImportPlanner.validate(it, 16) != null })
    }

    @Test
    fun `标题行与乱序TSV保留显式周次`() {
        val rows = TextParsers.parseCsv("课表\n课程名称\t上课时间\n英语\t1-16周 周三 第3-4节\n体育\t周四 第5节")
        val entries = RowMapper.fromRows(rows).map { it.forTerm(20) }
        assertEquals(2, entries.size)
        assertEquals(3, entries.first().dayOfWeek)
        assertEquals(4, entries.first().endSlot)
        assertEquals((1..16).toSet(), entries.first().weeks)
        assertEquals((1..20).toSet(), entries.last().weeks)
    }

    @Test
    fun `五日网格合并连堂`() {
        val rows = listOf(
            listOf("节次", "周一", "周二", "周三", "周四", "周五"),
            listOf("1", "高等数学\nA101\n1-16周"),
            listOf("2", "高等数学\nA101\n1-16周"),
        )
        val entry = RowMapper.fromRows(rows, 20).single()
        assertEquals(2, entry.endSlot)
        assertEquals("高等数学", entry.name)
        assertEquals(16, entry.weeks.max())
    }

    @Test
    fun `CsvImporter GBK 字节流`() {
        val csv = "星期,节次,课程名称,地点\n周一,1-2节,高等数学,A101\n"
        val bytes = csv.toByteArray(java.nio.charset.Charset.forName("GBK"))
        val entries = CsvImporter.parse(bytes)
        assertEquals(1, entries.size)
        assertEquals("高等数学", entries.first().name)
        assertEquals("A101", entries.first().location)
    }

    @Test
    fun `空表无条目`() {
        assertTrue(RowMapper.fromRows(emptyList()).isEmpty())
    }

    @Test
    fun `空字节 CSV 返回空条目`() {
        assertTrue(CsvImporter.parse(ByteArray(0)).isEmpty())
    }

    @Test
    fun `仅表头无数据行返回空`() {
        val rows = listOf(listOf("星期", "节次", "课程名称"))
        assertTrue(RowMapper.fromRows(rows).isEmpty())
    }

    @Test
    fun `行末缺列不崩溃缺省为空`() {
        val rows = listOf(
            listOf("星期", "节次", "课程名称", "教师", "地点", "开始周", "结束周", "单双周"),
            listOf("周一", "1-2", "高等数学"), // 教师/地点/周次列缺失
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals(1, entries.size)
        assertEquals("", entries.first().teacher)
        assertEquals("", entries.first().location)
        assertEquals((1..16).toSet(), entries.first().weeks)
    }

    @Test
    fun `周次区间倒序按最小最大归一`() {
        val rows = listOf(
            listOf("星期", "节次", "课程名称", "教师", "地点", "开始周", "结束周"),
            listOf("周一", "1-2", "高等数学", "王老师", "A101", "16", "1"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals((1..16).toSet(), entries.first().weeks)
    }

    @Test
    fun `负数与超大周次按区间归一入库前再由学期收敛`() {
        val rows = listOf(
            listOf("星期", "节次", "课程名称", "教师", "地点", "开始周", "结束周"),
            listOf("周一", "1-2", "高等数学", "王老师", "A101", "-1", "999"),
        )
        val entries = RowMapper.fromRows(rows)
        assertEquals((1..999).toSet(), entries.first().weeks)
    }

    @Test
    fun 截图残行保留原文并识别汉字节次() {
        val partial = checkNotNull(OcrParser.candidate("高等数学 第三节"))
        assertEquals("高等数学 第三节", partial.original)
        assertEquals(3, partial.startSlot)
        assertEquals(false, partial.include)
        val entry = checkNotNull(OcrParser.candidate("大学英语 第3周 星期三 第5-6节"))
        assertEquals(setOf(3), entry.forTerm(20).weeks)
        assertEquals(3, entry.dayOfWeek)
        assertEquals(6, entry.endSlot)
    }
}
