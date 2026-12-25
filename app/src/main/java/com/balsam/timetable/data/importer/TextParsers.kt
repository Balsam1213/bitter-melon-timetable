package com.balsam.timetable.data.importer

import com.balsam.timetable.data.model.WeekPattern
import com.balsam.timetable.data.model.WeeksCodec
import kotlinx.serialization.json.Json

object TextParsers {

    private val cnDigits = mapOf(
        "一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5,
        "六" to 6, "七" to 7, "八" to 8, "九" to 9, "十" to 10,
    )

    @Suppress("ReturnCount")
    fun cnToInt(s: String): Int? {
        s.toIntOrNull()?.let { return it }
        if (s.isEmpty()) return null
        return when {
            s == "十" -> 10
            s.startsWith("十") -> 10 + (cnDigits[s.drop(1)] ?: return null)
            s.endsWith("十") -> (cnDigits[s.dropLast(1)] ?: return null) * 10
            s.contains("十") -> {
                val (a, b) = s.split("十")
                (cnDigits[a] ?: return null) * 10 + (cnDigits[b] ?: return null)
            }
            else -> cnDigits[s]
        }
    }

    /** 提取文本中的数字（阿拉伯优先，其次中文数字） */
    fun numbersIn(text: String): List<Int> {
        val arabic = Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
        if (arabic.isNotEmpty()) return arabic
        val result = mutableListOf<Int>()
        Regex("[一二三四五六七八九十]{1,3}").findAll(text).forEach {
            cnToInt(it.value)?.let(result::add)
        }
        return result
    }

    /** "1-2"、"三、四"、"第3~4节" → (1,2)；单个数字 → (n,n) */
    fun rangeIn(text: String): Pair<Int, Int>? {
        val nums = numbersIn(text)
        if (nums.isEmpty()) return null
        return nums.min() to nums.max()
    }

    /** 星期解析：周一/星期一/礼拜一/1/一/Mon → 1..7 */
    @Suppress("ReturnCount")
    fun dayOfWeek(text: String): Int? {
        val t = text.trim()
            .removePrefix("星期").removePrefix("礼拜").removePrefix("周")
            .trim()
        if (t.isEmpty()) return null
        when (t) {
            "一" -> return 1
            "二" -> return 2
            "三" -> return 3
            "四" -> return 4
            "五" -> return 5
            "六" -> return 6
            "日", "天" -> return 7
        }
        t.toIntOrNull()?.let { if (it in 1..7) return it }
        val lower = t.lowercase()
        val en = mapOf("mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7)
        en.forEach { (k, v) -> if (lower.startsWith(k)) return v }
        // 形如 "周一1-2节" 之类的整串
        rangeIn(t)?.let { (a, _) -> if (a in 1..7) return a }
        return null
    }

    fun pattern(text: String): WeekPattern = when {
        text.contains("单周") || (text.contains("单") && !text.contains("双")) -> WeekPattern.ODD
        text.contains("双周") || (text.contains("双") && !text.contains("单")) -> WeekPattern.EVEN
        else -> WeekPattern.EVERY
    }

    /** 字节解码：UTF-8 → GBK 兜底（教务系统导出常见编码），处理 BOM */
    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if ((bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xFE) {
                return String(bytes, Charsets.UTF_16LE).trimStart('\uFEFF')
            }
            if ((bytes[0].toInt() and 0xFF) == 0xFE && (bytes[1].toInt() and 0xFF) == 0xFF) {
                return String(bytes, Charsets.UTF_16BE).trimStart('\uFEFF')
            }
        }
        val utf8 = String(bytes, Charsets.UTF_8).trimStart('\uFEFF')
        if (!utf8.contains('\uFFFD')) return utf8
        return String(bytes, java.nio.charset.Charset.forName("GBK"))
    }

    /** CSV/TSV 解析（支持引号包裹、逗号内嵌） */
    @Suppress("DoubleMutabilityForCollection")
    fun parseCsv(text: String): List<List<String>> {
        val delimiter = if (text.lineSequence().take(10).any { it.contains('\t') }) '\t' else ','
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        var cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            cell.append('"'); i++
                        } else inQuotes = false
                    } else cell.append(c)
                }
                c == '"' -> inQuotes = true
                c == delimiter -> {
                    row.add(cell.toString()); cell = StringBuilder()
                }
                c == '\n' -> {
                    row.add(cell.toString()); rows.add(row)
                    row = mutableListOf(); cell = StringBuilder()
                }
                c == '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString()); rows.add(row)
        }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }
}

object JsonImporter {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): ExportDoc = json.decodeFromString(ExportDoc.serializer(), text)
}

object CsvImporter {
    fun parse(bytes: ByteArray): List<ParsedEntry> =
        RowMapper.fromRows(TextParsers.parseCsv(TextParsers.decodeBytes(bytes)))
}

/** 把「行 × 列」文本网格映射为课程条目，CSV 与 Excel 共用 */
object RowMapper {

    val labels = listOf("星期", "节次", "课程", "教师", "地点", "开始周", "结束周", "单双周", "周次", "上课时间")
    private val aliases = listOf(
        "星期|星期几|周几|周|day|weekday|上课星期", "节次|节|节数|上课节次|节次范围|period",
        "课程|课程名|课程名称|科目|名称|name|course|科目名称", "教师|任课教师|授课教师|老师|teacher",
        "地点|教室|上课地点|上课教室|位置|room", "开始周|起始周|起周", "结束周|截止周|止周",
        "单双周|单双|周类型", "周次|上课周次|周数|教学周|weeks", "时间|上课时间|时间地点|上课时间地点",
    ).map { it.split('|') }
    private val weekday = Regex("""(?:星期|周|礼拜)[一二三四五六日天1-7]""")
    private val slotPart = Regex("""第?([0-9一二三四五六七八九十]+(?:[-~—至、][0-9一二三四五六七八九十]+)?)节""")
    private val weekPart = Regex("""[0-9,，、~至—-]+周""")

    data class Mapping(val first: Int, val columns: List<Int>, val days: Map<Int, Int> = emptyMap())

    fun detect(rows: List<List<String>>): Mapping? {
        rows.take(40).forEachIndexed { i, row ->
            val header = row.map { it.lowercase().replace(Regex("""\s+"""), "") }
            val cols = aliases.map { choices -> header.indexOfFirst { it in choices } }
            val days = header.mapIndexedNotNull { index, text ->
                val day = weekday.find(text)?.value ?: text.takeIf { it.matches(Regex("[一二三四五六日天]|mon|tue|wed|thu|fri|sat|sun")) }
                day?.let { TextParsers.dayOfWeek(it) }?.let { index to it }
            }.toMap()
            if (days.values.distinct().size >= 2) return Mapping(i + 1, cols, days)
            if (cols[2] >= 0 && (cols[0] >= 0 || cols[1] >= 0 || cols[9] >= 0)) return Mapping(i + 1, cols)
        }
        val first = rows.indexOfFirst { it.size >= 3 && TextParsers.dayOfWeek(it.first()) != null }
        return if (first < 0) null else Mapping(first, (0..7).toList() + listOf(-1, -1))
    }

    fun fromRows(
        rows: List<List<String>>, totalWeeks: Int = 16, mapping: Mapping? = detect(rows), geometry: SheetGeometry? = null,
    ): List<ParsedEntry> {
        val layout = mapping ?: return emptyList()
        val entries = rows.indices.drop(layout.first).flatMap { i ->
            val row = rows[i]
            val source = "第${i + 1}行 · " + row.joinToString("  ").take(300)
            if (layout.days.isEmpty()) listOfNotNull(listEntry(row, layout, totalWeeks, source))
            else gridEntries(rows, i, layout, totalWeeks, geometry)
        }
        return if (layout.days.isEmpty()) entries else SpreadsheetGrid.joinAdjacent(entries)
    }

    private fun gridEntries(
        rows: List<List<String>>, rowIndex: Int, layout: Mapping, total: Int, geometry: SheetGeometry?,
    ): List<ParsedEntry> {
        val row = rows[rowIndex]
        val slotColumn = layout.columns[1].takeIf { it >= 0 } ?: 0
        val range = SpreadsheetGrid.slot(row, slotColumn)
        return layout.days.flatMap { (column, day) ->
            val text = row.getOrNull(column)?.trim().orEmpty()
            if (text in listOf("", "-", "—", "无")) return@flatMap emptyList()
            val endRow = geometry?.indexOfEnd(rowIndex, column)
            val end = endRow?.let { SpreadsheetGrid.slot(rows[it], slotColumn)?.second }
            val start = range?.first ?: 0
            val last = end?.takeIf { range != null && it >= range.second } ?: range?.second ?: 0
            SpreadsheetGrid.parseCell(text, day, start, last, total)
        }
    }

    private fun listEntry(row: List<String>, layout: Mapping, total: Int, source: String): ParsedEntry? {
        fun field(i: Int) = row.getOrNull(layout.columns[i])?.trim().orEmpty()
        val time = field(9).replace(" ", "")
        val day = TextParsers.dayOfWeek(field(0).ifBlank { weekday.find(time)?.value.orEmpty() }) ?: 0
        val slot = field(1).ifBlank { slotPart.find(time)?.groupValues?.get(1).orEmpty() }
        val range = if (':' in slot) null else TextParsers.rangeIn(slot)
        val name = field(2)
        if (name.isBlank() && day == 0 && range == null) return null
        val weekText = field(8).ifBlank { weekPart.find(time)?.value.orEmpty() }
        val pattern = TextParsers.pattern(field(7) + weekText + time)
        val start = field(5).toIntOrNull()
        val end = field(6).toIntOrNull()
        val explicit = weekText.ifBlank { field(7) }.takeIf { it.any(Char::isDigit) }
        val weeks = when {
            start != null || end != null -> WeeksCodec.fromRange(
                (start ?: end ?: 1).coerceIn(1, 999), (end ?: start ?: 1).coerceIn(1, 999), pattern,
            )
            explicit != null -> explicit.split(',', '，', '、').flatMap { part ->
                val pair = TextParsers.rangeIn(part) ?: return@flatMap emptyList()
                WeeksCodec.fromRange(pair.first.coerceAtMost(999), pair.second.coerceAtMost(999), pattern)
            }.toSet()
            else -> WeeksCodec.fromRange(1, total, pattern)
        }
        return ParsedEntry(
            name, field(3), field(4), day, range?.first ?: 0, range?.second ?: 0, weeks,
            original = source, implicitWeeks = start == null && end == null && explicit == null,
        )
    }
}
