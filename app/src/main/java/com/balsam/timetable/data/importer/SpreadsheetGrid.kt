package com.balsam.timetable.data.importer

/** Physical row coordinates survive empty rows and sparse worksheets. No merge rectangle is expanded. */
data class SheetGeometry(
    val sourceRows: List<Int>,
    val verticalEnds: Map<Pair<Int, Int>, Int>,
) {
    fun indexOfEnd(row: Int, column: Int): Int? {
        val end = verticalEnds[sourceRows[row] to column] ?: return null
        return sourceRows.binarySearch(end).takeIf { it >= row }
    }
}

data class ExcelTable(val rows: List<List<String>>, val geometry: SheetGeometry)

/** Read the explicit syntax exported by registrars before falling back to the loose grid/OCR syntax. */
internal object SpreadsheetGrid {
    private val count = Regex("""[（(]\s*\d{1,5}\s*人\s*[)）]""")
    private const val INTERVAL = """\d{1,2}(?:\s*[-~～—–至]\s*\d{1,2})?"""
    private val weekField = Regex("""(?:第\s*)?($INTERVAL(?:\s*[,，、]\s*$INTERVAL)*)\s*周(?:\s*[（(]?\s*([单双])\s*周?\s*[)）]?)?""")
    private val teacherSuffix = Regex("""\s*[（(]([\p{IsHan}·]{2,6}(?:[、,，][\p{IsHan}·]{2,6})*)[)）]\s*$""")
    private val roomPrefix = Regex("""^([A-Za-z]{1,5}[-－]?\d{2,5}[A-Za-z]?(?:[（(][^()（）\s]{1,9}[)）])?)\s+""")
    private val space = Regex("""\s+""")
    private val separator = Regex("""\s*[,，、]\s*""")
    private const val SLOT = """([0-9一二三四五六七八九十]+(?:\s*[-~～—–至、]\s*[0-9一二三四五六七八九十]+)?)"""
    private val slotLabel = Regex("""(?:第\s*)?$SLOT\s*节""")
    private val plainSlot = Regex(SLOT)

    fun slot(row: List<String>, column: Int): Pair<Int, Int>? {
        val value = row.getOrNull(column)?.trim()?.lineSequence()?.firstOrNull() ?: return null
        val token = (slotLabel.find(value) ?: plainSlot.matchEntire(value.trim()))?.groupValues?.get(1) ?: return null
        return TextParsers.rangeIn(token)
    }

    fun parseCell(text: String, day: Int, start: Int, end: Int, total: Int): List<ParsedEntry> {
        val blocks = if (count.containsMatchIn(text)) count.split(text).filter(String::isNotBlank)
        else blocksEndingWithWeeks(text)
        if (blocks.isEmpty()) {
            return listOfNotNull(OcrParser.parseCellText(text, day, start, end)?.forTerm(total)?.copy(original = text))
        }
        return blocks.mapNotNull { officialBlock(it.trim(), day, start, end, total) }
    }

    /** In the same export without enrolment counts, require a metadata prefix/suffix AND terminal weeks. */
    private fun blocksEndingWithWeeks(text: String): List<String> {
        var previous = 0
        val blocks = mutableListOf<String>()
        for (match in weekField.findAll(text)) {
            val prefix = text.substring(previous, match.range.first).trim()
            if (!roomPrefix.containsMatchIn(prefix) && !teacherSuffix.containsMatchIn(prefix)) return emptyList()
            blocks.add(text.substring(previous, match.range.last + 1).trim())
            previous = match.range.last + 1
        }
        return blocks.takeIf { text.substring(previous).isBlank() }.orEmpty()
    }

    private fun officialBlock(block: String, day: Int, start: Int, end: Int, total: Int): ParsedEntry? {
        val field = weekField.find(block)
        val body = block.replace(weekField, " ").trim()
        val room = roomPrefix.find(body)
        val title = body.removePrefix(room?.value.orEmpty()).trim()
        val teacher = teacherSuffix.find(title)
        val name = title.removeSuffix(teacher?.value.orEmpty()).replace(space, " ").trim()
        if (name.isBlank()) return null
        val weeks = if (field == null) (1..total).toSet() else {
            val parity = field.groupValues[2]
            field.groupValues[1].split(separator).flatMap { part ->
                val range = TextParsers.rangeIn(part) ?: return@flatMap emptyList()
                (range.first..range.second).filter { it > 0 && (parity.isEmpty() || (it % 2 == 1) == (parity == "单")) }
            }.toSet()
        }
        return ParsedEntry(
            name, teacher?.groupValues?.get(1).orEmpty(), room?.groupValues?.get(1).orEmpty(),
            day, start, end, weeks, original = block, implicitWeeks = field == null,
        )
    }

    /** Text from a spreadsheet is exact: adjacent OCR-style near matches are not interchangeable names. */
    fun joinAdjacent(entries: List<ParsedEntry>): List<ParsedEntry> {
        val joined = mutableListOf<ParsedEntry>()
        val lastIndices = mutableMapOf<ParsedEntry, Int>()
        entries.sortedWith(compareBy({ it.dayOfWeek }, { it.startSlot })).forEach { entry ->
            val key = entry.copy(startSlot = 0, endSlot = 0, original = "")
            val index = lastIndices[key]
            val previous = index?.let(joined::get)
            if (index != null && previous != null && entry.startSlot > 0 && entry.startSlot == previous.endSlot + 1) {
                joined[index] = previous.copy(endSlot = entry.endSlot)
            } else {
                lastIndices[key] = joined.size
                joined.add(entry)
            }
        }
        return joined
    }
}
