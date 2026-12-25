@file:Suppress("TooManyFunctions")

package com.balsam.timetable.ui.importflow

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.balsam.timetable.Graph
import com.balsam.timetable.data.importer.forTerm
import android.graphics.pdf.PdfRenderer
import kotlinx.coroutines.CancellationException
import com.balsam.timetable.data.importer.ExportDoc
import com.balsam.timetable.data.importer.ImportPlanner
import com.balsam.timetable.data.importer.JsonImporter
import com.balsam.timetable.data.importer.OcrParser
import com.balsam.timetable.data.importer.ParsedEntry
import com.balsam.timetable.data.importer.RowMapper
import com.balsam.timetable.data.importer.SheetGeometry
import com.balsam.timetable.data.importer.TextParsers
import com.balsam.timetable.data.importer.XlsxParser
import com.balsam.timetable.data.importer.friendlyParseError
import com.balsam.timetable.data.model.SemesterDefaults
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ImportViewModel : ViewModel() {

    private val repo = Graph.repository

    /** true = 从「新建学期」流程进入，导入必须落到当前学期（忽略文件内嵌的学期元数据） */
    var freshSemester: Boolean = false

    /** 导入前临时确认的学期信息：无学期时先让用户核对，避免静默用「本周一」当开学日 */
    data class SemesterDraft(
        val name: String,
        val startDate: String,
        val totalWeeks: Int,
    )

    data class Table(val name: String, val rows: List<List<String>>, val geometry: SheetGeometry? = null)
    data class Pdf(val uri: Uri, val pages: Int)

    data class UiState(
        val targetId: Long? = null,
        val targetName: String = "待创建学期",
        val tables: List<Table> = emptyList(),
        val mapping: Table? = null,
        val pdf: Pdf? = null,
        val busy: Boolean = false,
        val sourceLabel: String? = null,
        val entries: List<ParsedEntry> = emptyList(),
        val jsonDoc: ExportDoc? = null,
        val error: String? = null,
        val importResult: com.balsam.timetable.data.importer.ImportResult? = null,
        val pendingNewSemester: SemesterDraft? = null,
        /** 目标学期周数（JSON 取内嵌值，其余取当前学期或 20），预览页逐条校验用 */
        val totalWeeks: Int = 20,
        /** 目标学期节数（编辑记录弹窗的节次下拉上限），取当前学期真实节数或默认模板 */
        val slotCount: Int = 13,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    fun reset() {
        _ui.value = UiState()
    }

    private var freshId: Long? = null
    private val resolver get() = Graph.appContext.contentResolver

    suspend fun bindSemester(fresh: Boolean) {
        freshSemester = fresh
        if (fresh && freshId == null) freshId = repo.currentSemesterOnce()?.id
    }

    private fun parse(block: suspend () -> UiState) {
        if (_ui.value.busy) return
        val previous = _ui.value
        _ui.value = previous.copy(busy = true, error = null)
        viewModelScope.launch {
            _ui.value = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                previous.copy(error = friendlyParseError(e))
            }
        }
    }

    fun parseFileFromUri(uri: Uri) = parse {
        val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "课表"
        val type = resolver.getType(uri).orEmpty()
        when {
            type.startsWith("image/") -> imageState(uri)
            type == "application/pdf" || name.endsWith(".pdf", true) ||
                resolver.openInputStream(uri)?.use { input ->
                    val header = ByteArray(5)
                    input.read(header) == 5 && header.decodeToString() == "%PDF-"
                } == true ->
                renderer(uri).use { UiState(pdf = Pdf(uri, it.pageCount)) }
            else -> {
                val bytes = checkNotNull(resolver.openInputStream(uri)).use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        require(out.size() + n <= 16 * 1024 * 1024) { "表格超过 16 MB，请拆分后导入" }
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
                fileState(bytes, name)
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        Graph.appContext.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()

    /** 装载预览条目：无效条目默认不勾选（预览页逐条标注原因，用户可改字段后手动勾选） */
    private fun loadedEntries(entries: List<ParsedEntry>, totalWeeks: Int): List<ParsedEntry> =
        entries.map { if (ImportPlanner.validate(it, totalWeeks) != null) it.copy(include = false) else it }

    private suspend fun preview(label: String, entries: List<ParsedEntry>, doc: ExportDoc? = null): UiState {
        require(entries.isNotEmpty()) { "没有发现可导入的课程" }
        val embedded = doc?.semester?.takeUnless { freshSemester }
        val target = when {
            embedded != null -> repo.semesterByNameAndStart(embedded.name, embedded.startDate)
            freshId != null -> repo.semesterById(checkNotNull(freshId)) ?: error("新建的学期已删除")
            else -> repo.currentSemesterOnce()
        }
        val total = target?.totalWeeks ?: embedded?.totalWeeks ?: SemesterDefaults.TOTAL_WEEKS
        return UiState(
            targetName = target?.name ?: embedded?.let { "新建 " + it.name } ?: "待创建学期",
            targetId = target?.id,
            sourceLabel = label,
            entries = loadedEntries(entries.map { it.forTerm(total) }, total),
            jsonDoc = doc,
            totalWeeks = total,
            slotCount = target?.let { repo.slotsOnce(it.id).size }?.takeIf { it > 0 }
                ?: doc?.slots?.size?.takeIf { it > 0 } ?: repo.defaultSlots(0).size,
        )
    }

    fun parseFile(bytes: ByteArray, fileName: String) = parse { fileState(bytes, fileName) }

    private suspend fun fileState(bytes: ByteArray, name: String): UiState {
        if (bytes.take(2) == listOf(80.toByte(), 75.toByte())) {
            val sheets = XlsxParser.tables(bytes).map { (key, sheet) -> Table("$name · $key", sheet.rows, sheet.geometry) }
            require(sheets.isNotEmpty()) { "工作簿为空" }
            return if (sheets.size > 1) UiState(tables = sheets) else tableState(sheets.single())
        }
        require(bytes.take(4).map { it.toInt() and 255 } != listOf(208, 207, 17, 224)) {
            "旧版 .xls 请在 Office / WPS 中另存为 .xlsx 或 CSV 再导入"
        }
        val text = TextParsers.decodeBytes(bytes)
        if (text.trimStart().startsWith("{") || name.endsWith(".json", true)) {
            val doc = JsonImporter.parse(text)
            return preview(name, doc.entries.map { it.toParsedEntry() }, doc)
        }
        return tableState(Table(name, TextParsers.parseCsv(text)))
    }

    fun selectSheet(table: Table, layout: RowMapper.Mapping? = RowMapper.detect(table.rows)) =
        parse { tableState(table, layout).copy(tables = _ui.value.tables) }

    private suspend fun tableState(table: Table, layout: RowMapper.Mapping? = RowMapper.detect(table.rows)): UiState {
        require(table.rows.isNotEmpty()) { "没有读到表格数据" }
        val entries = RowMapper.fromRows(table.rows, mapping = layout, geometry = table.geometry)
        return if (entries.isEmpty()) UiState(mapping = table, error = "请选择首行数据并对应课程列")
        else preview(table.name, entries).copy(mapping = table)
    }

    fun parseImage(uri: Uri) = parse { imageState(uri) }

    private suspend fun imageState(uri: Uri): UiState {
        val bitmap = decodeSampled(uri) ?: error("设备无法解码此图片，请转为 PNG 或 JPG")
        return preview(queryDisplayName(uri) ?: "截图识别", recognizePage(bitmap))
    }

    private suspend fun recognizePage(bitmap: Bitmap): List<ParsedEntry> {
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        try {
            val tiles = mutableListOf<Pair<Int, Text>>()
            var y = 0
            while (y < bitmap.height) {
                val height = minOf(2200, bitmap.height - y)
                val tile = Bitmap.createBitmap(bitmap, 0, y, bitmap.width, height)
                tiles.add(y to recognize(recognizer, tile))
                if (tile !== bitmap) tile.recycle()
                if (y + height == bitmap.height) break
                y += height - 120
            }
            val entries = OcrParser.parseTiles(tiles)
            return verifyNames(bitmap, tiles, entries, recognizer)
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
    }

    // 以独立裁片复核课名。批量排在白底上，避免每个格子都启动一次识别。
    private suspend fun verifyNames(
        bitmap: Bitmap,
        tiles: List<Pair<Int, Text>>,
        entries: List<ParsedEntry>,
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
    ): List<ParsedEntry> {
        val names = entries.map { it.name }.toSet()
        val boxes = mutableMapOf<String, android.graphics.Rect>()
        for ((top, result) in tiles) {
            for (line in result.textBlocks.flatMap { it.lines }) {
                val key = line.text.replace(" ", "")
                val bounds = line.boundingBox
                if (key !in names || bounds == null) continue
                val rect = android.graphics.Rect(bounds)
                rect.offset(0, top)
                rect.inset(-5, -5)
                if (rect.intersect(0, 0, bitmap.width, bitmap.height)) boxes[key] = rect
            }
        }
        val alternatives = mutableMapOf<String, String>()
        for (batch in boxes.entries.chunked(12)) {
            val sheet = createBitmap(960, batch.size * 144)
            try {
                val canvas = android.graphics.Canvas(sheet)
                canvas.drawColor(android.graphics.Color.WHITE)
                val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                batch.forEachIndexed { index, (_, rect) ->
                    val scale = minOf(920f / rect.width(), 94f / rect.height())
                    val y = index * 144f + 24
                    val dest = android.graphics.RectF(20f, y, 20f + rect.width() * scale, y + rect.height() * scale)
                    canvas.drawBitmap(bitmap, rect, dest, paint)
                }
                val lines = recognize(recognizer, sheet).textBlocks.flatMap { it.lines }
                for (line in lines) {
                    val name = line.boundingBox?.let { batch.getOrNull(it.centerY() / 144)?.key } ?: continue
                    val alternate = line.text.replace(" ", "")
                    if (alternate != name && alternate.length >= 2) alternatives[name] = alternate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 复核失败时仍保留首次识别结果，交由用户确认。
                batch.forEach { alternatives[it.key] = "" }
            } finally {
                sheet.recycle()
            }
        }
        return entries.map { entry ->
            alternatives[entry.name]?.let { entry.copy(include = false, alternateName = it) } ?: entry
        }
    }

    private fun renderer(uri: Uri): PdfRenderer {
        val fd = checkNotNull(resolver.openFileDescriptor(uri, "r"))
        return try {
            PdfRenderer(fd)
        } catch (e: Exception) {
            fd.close()
            throw e
        }
    }

    fun selectPages(pdf: Pdf, pages: Set<Int>) = parse {
        val entries = mutableListOf<ParsedEntry>()
        val failed = mutableListOf<Int>()
        renderer(pdf.uri).use { document ->
            for (index in pages.sorted()) {
                try {
                    val bitmap = document.openPage(index).use { page ->
                        val scale = 2400f / maxOf(page.width, page.height)
                        createBitmap(
                            (page.width * scale).toInt().coerceAtLeast(1),
                            (page.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        ).also {
                            it.eraseColor(android.graphics.Color.WHITE)
                            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                    entries.addAll(recognizePage(bitmap).map {
                        it.copy(original = "第 ${index + 1} 页 · ${it.original}")
                    })
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed.add(index + 1)
                }
            }
        }
        preview("PDF · 第 " + pages.sorted().joinToString { (it + 1).toString() } + " 页", entries)
            .copy(error = failed.takeIf { it.isNotEmpty() }?.let { "以下页未识别，请补录：" + it.joinToString() })
    }

    fun appendEntry(entry: ParsedEntry) {
        _ui.value = _ui.value.copy(entries = _ui.value.entries + entry)
    }

    fun toggleInclude(index: Int) {
        val s = _ui.value
        val updated = s.entries.mapIndexed { i, e -> if (i == index) e.copy(include = !e.include) else e }
        _ui.value = s.copy(entries = updated)
    }

    fun updateEntry(index: Int, entry: ParsedEntry) {
        val s = _ui.value
        _ui.value = s.copy(entries = s.entries.mapIndexed { i, e -> if (i == index) entry else e })
    }

    /** 存在「周次全部超出学期总周数」的条目时，预览页提供一键平移修复 */
    fun hasOutOfRangeWeeks(): Boolean =
        _ui.value.entries.any { ImportPlanner.validate(it, _ui.value.totalWeeks) == ImportPlanner.REASON_WEEKS_OUT_OF_RANGE }

    /** 一键修复：全超界条目平移进学期内（保持区间形状）并自动勾选；返回修复条数 */
    fun fixOutOfRangeWeeks(): Int {
        val s = _ui.value
        var fixed = 0
        val updated = s.entries.map { e ->
            if (ImportPlanner.validate(e, s.totalWeeks) == ImportPlanner.REASON_WEEKS_OUT_OF_RANGE) {
                fixed++
                ImportPlanner.shiftWeeksIntoRange(e, s.totalWeeks).copy(include = true)
            } else {
                e
            }
        }
        _ui.value = s.copy(entries = updated)
        return fixed
    }

    /** 教务网导入等外部来源：直接装载解析结果进入预览 */
    fun loadExternal(entries: List<ParsedEntry>) = parse { preview("教务网导入", entries) }

    fun confirmImport() {
        val state = _ui.value
        val selected = state.entries.filter { it.include && ImportPlanner.validate(it, state.totalWeeks) == null }
        if (state.busy || selected.isEmpty()) return
        viewModelScope.launch {
            _ui.value = state.copy(busy = true, error = null)
            try {
                val doc = state.jsonDoc
                val result = if (doc != null && !freshSemester) {
                    repo.importFromDoc(doc, selected)
                } else {
                    val sem = state.targetId?.let { repo.semesterById(it) ?: error("目标学期已删除") }
                    if (sem == null) {
                        // 首次导入没有学期：弹窗让用户核对学期信息后再建，
                        // 不再静默用「本周一」当开学日（那会让周次与提醒全错位）
                        _ui.value = _ui.value.copy(
                            busy = false,
                            pendingNewSemester = SemesterDraft(
                                name = SemesterDefaults.nameSuggestion(),
                                startDate = SemesterDefaults.startSuggestion(),
                                totalWeeks = SemesterDefaults.TOTAL_WEEKS,
                            ),
                        )
                        return@launch
                    }
                    repo.importEntries(
                        sem.id,
                        selected,
                        clearExisting = false,
                    )
                }
                _ui.value = _ui.value.copy(busy = false, importResult = result)
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(busy = false, error = "导入失败：${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** 用户在「先建个学期」弹窗里确认后：建学期并继续导入所选条目 */
    fun confirmNewSemesterAndImport(draft: SemesterDraft) {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true, pendingNewSemester = null)
            try {
                val id = repo.createSemester(draft.name.trim(), draft.startDate, draft.totalWeeks, setCurrent = true)
                val sem = repo.semesterById(id) ?: error("学期创建失败")
                val slotCount = repo.slotsOnce(sem.id).size
                val result = repo.importEntries(sem.id, _ui.value.entries.filter { it.include }.map { it.forTerm(draft.totalWeeks) }, clearExisting = false)
                _ui.value = _ui.value.copy(busy = false, importResult = result, slotCount = slotCount)
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(busy = false, error = "导入失败：${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** 取消「先建个学期」弹窗，回到预览页（条目保留，可改完再导） */
    fun dismissNewSemester() {
        _ui.value = _ui.value.copy(pendingNewSemester = null)
    }

    private fun decodeSampled(uri: Uri, maxDim: Int = 2048): Bitmap? {
        val cr = Graph.appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (w / 2 >= maxDim || w.toLong() * h > 10_000_000L) {
            w /= 2; h /= 2; sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null
        // 手机保存的 JPG 常带 EXIF 旋转标记，BitmapFactory 不处理，需手动转正
        val rotated = runCatching { applyExifRotation(cr, uri, bmp) }.getOrNull()
        return rotated ?: bmp
    }

    private fun applyExifRotation(cr: android.content.ContentResolver, uri: Uri, bmp: Bitmap): Bitmap? {
        val orientation = cr.openInputStream(uri)?.use { stream ->
            androidx.exifinterface.media.ExifInterface(stream).getAttributeInt(
                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return null
        val m = android.graphics.Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private suspend fun recognize(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        bmp: Bitmap,
    ): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { t -> if (cont.isActive) cont.resume(t) }
            .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
    }
}
