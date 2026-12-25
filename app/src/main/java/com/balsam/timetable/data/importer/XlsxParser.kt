package com.balsam.timetable.data.importer

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * 轻量 .xlsx 解析：xlsx 本质是 zip + XML，不引入 Apache POI（太重）。
 * 解析 sharedStrings.xml 与各个 worksheet，输出行列文本网格，交给 RowMapper。
 */
object XlsxParser {

    fun parse(bytes: ByteArray): List<List<String>> = sheets(bytes).values.first()

    fun sheets(bytes: ByteArray): Map<String, List<List<String>>> = tables(bytes).mapValues { it.value.rows }

    fun tables(bytes: ByteArray): Map<String, ExcelTable> {
        val parts = sortedMapOf<String, ByteArray>()
        var shared: List<String> = emptyList()
        var remaining = 32 * 1024 * 1024
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val data = readEntry(zis, remaining)
                remaining -= data.size
                when {
                    entry.name == "xl/sharedStrings.xml" -> shared = parseSharedStrings(data)
                    entry.name.startsWith("xl/worksheets/") && entry.name.endsWith(".xml") ->
                        parts[entry.name.substringAfterLast('/').removeSuffix(".xml")] = data
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        require(parts.isNotEmpty()) { "不是有效的 Excel(.xlsx) 文件" }
        return try {
            parts.mapValues { parseSheet(it.value, shared) }
        } catch (e: org.xmlpull.v1.XmlPullParserException) {
            throw IllegalArgumentException("表格内容损坏，无法读取该 .xlsx 文件；请在 Office / WPS 中重新导出", e)
        }
    }

    private fun readEntry(zis: ZipInputStream, remaining: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = zis.read(buf)
            if (n < 0) break
            require(out.size() + n <= remaining) { "工作簿过大，请单独导出课表页" }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun parseSharedStrings(data: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(data), null)
        val current = StringBuilder()
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "t") inT = true
                XmlPullParser.TEXT -> if (inT) current.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t") inT = false
                    if (parser.name == "si") {
                        list.add(current.toString())
                        current.setLength(0)
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    // currentRow 在行边界整体替换是流式解析的自然写法；XML 事件分派分支多是解析器的固有形态
    @Suppress("DoubleMutabilityForCollection", "CyclomaticComplexMethod")
    private fun parseSheet(data: ByteArray, shared: List<String>): ExcelTable {
        val sourceRows = mutableListOf<Int>()
        val verticalEnds = mutableMapOf<Pair<Int, Int>, Int>()
        var rowNumber = 0
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(data), null)
        var inV = false
        var inIs = false
        var inIsT = false
        var cellType = ""
        var cellRef = ""
        val value = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        rowNumber = parser.getAttributeValue(null, "r")?.toIntOrNull() ?: (rowNumber + 1)
                        currentRow = mutableListOf()
                    }
                    "mergeCell" -> recordVerticalEnd(parser.getAttributeValue(null, "ref"), verticalEnds)
                    "c" -> {
                        cellRef = parser.getAttributeValue(null, "r") ?: ""
                        cellType = parser.getAttributeValue(null, "t") ?: ""
                        value.setLength(0)
                    }
                    "v" -> inV = true
                    "is" -> inIs = true
                    "t" -> if (inIs) inIsT = true
                }
                XmlPullParser.TEXT -> if (inV || inIsT) value.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inV = false
                    "t" -> if (inIs) inIsT = false
                    "is" -> inIs = false
                    "c" -> {
                        val idx = columnIndex(cellRef)
                        require(idx in 0..1023) { "工作表列数过多，请删除空白列" }
                        while (currentRow.size < idx) currentRow.add("")
                        val text = when (cellType) {
                            "s" -> shared.getOrNull(value.toString().toIntOrNull() ?: -1).orEmpty()
                            else -> value.toString()
                        }
                        currentRow.add(text.trim())
                    }
                    "row" -> if (currentRow.any { it.isNotBlank() }) {
                        rows.add(currentRow.toList())
                        sourceRows.add(rowNumber)
                    }
                }
            }
            event = parser.next()
        }
        return ExcelTable(rows, SheetGeometry(sourceRows, verticalEnds))
    }

    private val verticalRef = Regex("""([A-Z]{1,3})([1-9]\d{0,6}):\1([1-9]\d{0,6})""")

    private fun recordVerticalEnd(ref: String?, into: MutableMap<Pair<Int, Int>, Int>) {
        val match = verticalRef.matchEntire(ref.orEmpty()) ?: return
        val (col, first, last) = match.destructured
        val start = first.toInt()
        val end = last.toInt()
        if (end > start) into[start to columnIndex(col)] = end
    }

    /** "A1"→0，"B3"→1，"AA1"→26 */
    private fun columnIndex(ref: String): Int {
        val letters = ref.takeWhile { it in 'A'..'Z' }
        if (letters.isEmpty()) return 0
        return letters.fold(0) { acc, c -> acc * 26 + (c - 'A' + 1) } - 1
    }
}
