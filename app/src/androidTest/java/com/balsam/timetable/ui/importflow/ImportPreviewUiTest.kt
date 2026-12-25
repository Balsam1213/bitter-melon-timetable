package com.balsam.timetable.ui.importflow

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.Graph
import com.balsam.timetable.data.db.AppDatabase
import com.balsam.timetable.data.importer.ParsedEntry
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 导入预览页（确认课程步骤）的 Compose UI 测试：无效条目标注、条目间冲突标注，
 * 以及 font_scale 1.5（10-26 大字体教训）下的自动化回归线——关键节点仍可达、不崩。
 * 走 vm.loadExternal 注入，不依赖文件/OCR/教务网来源。
 */
@RunWith(AndroidJUnit4::class)
class ImportPreviewUiTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var vm: ImportViewModel

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        Graph.swapForTest(db)
        runBlocking {
            // loadExternal 的默认周次取当前学期总周数
            Graph.repository.createSemester("当前学期", "2026-09-07", totalWeeks = 16, setCurrent = true)
        }
        vm = ImportViewModel()
    }

    @After
    fun tearDown() {
        db.close()
    }

    /** 正常×1 + 无效×1（星期 0）+ 互相冲突×2（周三 1-2 节 与 2-3 节） */
    private fun entries() = listOf(
        ParsedEntry(name = "高等数学", teacher = "王老师", location = "X302", dayOfWeek = 1, startSlot = 1, endSlot = 2),
        ParsedEntry(name = "坏星期", dayOfWeek = 0),
        ParsedEntry(name = "大学英语", teacher = "李老师", location = "X101", dayOfWeek = 3, startSlot = 1, endSlot = 2),
        ParsedEntry(name = "大学物理", teacher = "周老师", location = "X201", dayOfWeek = 3, startSlot = 2, endSlot = 3),
    )

    private fun setContent(fontScale: Float = 1f) {
        compose.setContent {
            TimetableTheme(colorTheme = ColorTheme.PURPLE) {
                val d = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = d.density, fontScale = fontScale),
                ) {
                    ImportScreen(freshSemester = true, onBack = {}, onManualAdd = {}, onOpenWebImport = {}, vm = vm)
                }
            }
        }
    }

    @Test
    fun 预览页标注无效与冲突条目且无效默认不勾选() {
        setContent()
        vm.loadExternal(entries())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("共 4 条记录", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        // 无效条目：红字原因 + 默认不勾选 → 按钮计数只剩 3 门
        compose.onNodeWithText("已默认不勾选", substring = true).assertExists()
        // 冲突条目：两条各有一条精确标注（onNodeWithText 要求唯一匹配）
        compose.onNodeWithText("⊗ 与 大学英语（1-16周） 时间冲突").assertExists()
        compose.onNodeWithText("⊗ 与 大学物理（1-16周） 时间冲突").assertExists()
        compose.onNodeWithText(
            "⚠ 有 2 条记录与其他所选课程时间冲突（同一天且节次、周次重叠），请确认是否真的要同时保留：",
            substring = true,
        ).assertExists()
        compose.onNodeWithText("导入所选 3 门课程").assertExists()
        // 入库前状态一致
        assertEquals(3, vm.ui.value.entries.count { it.include })
    }

    @Test
    fun 大字体1点5倍下预览关键元素仍可达() {
        setContent(fontScale = 1.5f)
        vm.loadExternal(entries())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("共 4 条记录", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("已默认不勾选", substring = true).performScrollTo().assertExists()
        // 精确文本：子串「时间冲突」在汇总行与两条标注上共 3 处，无法唯一定位
        compose.onNodeWithText("⊗ 与 大学英语（1-16周） 时间冲突").performScrollTo().assertExists()
        compose.onNodeWithText("⊗ 与 大学物理（1-16周） 时间冲突").performScrollTo().assertExists()
        compose.onNodeWithText("导入所选 3 门课程").performScrollTo().assertExists()
    }

    @Test
    fun 一键平移超界周次后红字消失并自动勾选() {
        setContent()
        vm.loadExternal(listOf(ParsedEntry(name = "错位课", dayOfWeek = 1, startSlot = 1, endSlot = 2, weeks = (17..20).toSet())))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("一键平移超出学期总周数的周次").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("一键平移超出学期总周数的周次").performClick()
        compose.waitUntil(5_000) { !vm.hasOutOfRangeWeeks() }
        compose.onNodeWithText("一键平移超出学期总周数的周次").assertDoesNotExist()
        // 平移进学期内（17-20、16 周学期 → 13-16）且自动勾选
        assertEquals((13..16).toSet(), vm.ui.value.entries[0].weeks)
        assertEquals(true, vm.ui.value.entries[0].include)
    }

    @Test
    fun 旧版备份仅写入修改后勾选的记录() {
        val json = """
            {"version":1,"semester":{"name":"当前学期","startDate":"2026-09-07","totalWeeks":16},
             "entries":[{"name":"英语","day":2,"startSlot":3,"endSlot":4},
                        {"name":"体育","day":1,"startSlot":1,"endSlot":2}]}
        """.trimIndent()
        vm.parseFile(json.toByteArray(), "旧课表.json")
        compose.waitUntil(5000) { vm.ui.value.entries.size == 2 }
        vm.updateEntry(0, vm.ui.value.entries.first().copy(name = "大学英语", location = "A321"))
        vm.toggleInclude(1)
        vm.confirmImport()
        compose.waitUntil(5000) { vm.ui.value.importResult != null }
        runBlocking {
            val repo = Graph.repository
            val current = checkNotNull(repo.currentSemesterOnce())
            val course = repo.coursesOnce(current.id).single()
            assertEquals("大学英语", course.course.name)
            assertEquals("A321", course.lessons.single().location)
        }
    }

    @Test
    fun 新学期绑定后切换当前学期不会改变目标() {
        val id = runBlocking {
            vm.bindSemester(true)
            val repo = Graph.repository
            val original = checkNotNull(repo.currentSemesterOnce()).id
            repo.createSemester("另一个学期", "2027-02-01", 20, setCurrent = true)
            original
        }
        vm.loadExternal(entries())
        compose.waitUntil(5000) { vm.ui.value.entries.isNotEmpty() }
        assertEquals(id, vm.ui.value.targetId)
        vm.confirmImport()
        compose.waitUntil(5000) { vm.ui.value.importResult != null }
        assertEquals(3, runBlocking { Graph.repository.coursesOnce(id).size })
    }

    @Test
    fun 三份模板回导及多表选择() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val csv = assets.open("templates/list.csv").use { it.readBytes() } + "\n周一,1-2,英语".toByteArray()
        vm.parseFile(csv, "选课.csv")
        compose.waitUntil(5000) { vm.ui.value.entries.isNotEmpty() }
        assertEquals("英语", vm.ui.value.entries.single().name)
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            listOf("list", "grid").forEachIndexed { index, name ->
                val xml = java.util.zip.ZipInputStream(assets.open("templates/$name.xlsx")).use { input ->
                    while (checkNotNull(input.nextEntry).name != "xl/worksheets/sheet1.xml") input.closeEntry()
                    input.readBytes().decodeToString()
                }
                val fields = if (index == 0) listOf("周一", "1-2", "英语") else listOf("1-2", "数学\n李老师\nA101\n1-16周")
                val cells = fields.mapIndexed { i, value ->
                    """<c r="${'A' + i}2" t="inlineStr"><is><t>$value</t></is></c>"""
                }.joinToString("")
                val body = xml.substringBefore("</row>") + "</row><row>$cells</row></sheetData></worksheet>"
                zip.putNextEntry(java.util.zip.ZipEntry("xl/worksheets/sheet${index + 1}.xml"))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        vm.parseFile(out.toByteArray(), "工作簿.xlsx")
        compose.waitUntil(5000) { vm.ui.value.tables.size == 2 }
        for ((i, sheet) in vm.ui.value.tables.withIndex()) {
            vm.selectSheet(sheet)
            compose.waitUntil(5000) { !vm.ui.value.busy }
            val entry = vm.ui.value.entries.single()
            assertEquals(if (i == 0) "英语" else "数学", entry.name)
            assertEquals(2, entry.endSlot)
            if (i == 1) assertEquals("A101", entry.location)
        }
    }

    @Test
    fun 长截图与多页文档离线识别() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 50f }
        val longImage = android.graphics.Bitmap.createBitmap(1400, 4500, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(longImage).apply {
            drawColor(android.graphics.Color.WHITE)
            drawText("高等数学 周三 第三节", 60f, 160f, paint)
            drawText("大学英语 周五 第5节", 60f, 4100f, paint)
        }
        val png = java.io.File(context.cacheDir, "long.png")
        png.outputStream().use { longImage.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        longImage.recycle()
        vm.parseImage(android.net.Uri.fromFile(png))
        compose.waitUntil(30000) { !vm.ui.value.busy }
        val rows = vm.ui.value.entries
        check(rows.any { "数学" in it.original } && rows.any { "英语" in it.original }) { vm.ui.value.toString() }
        val pdf = java.io.File(context.cacheDir, "pages.pdf")
        val doc = android.graphics.pdf.PdfDocument()
        try {
            listOf("大学英语", "大学物理", "高等数学").forEachIndexed { i, name ->
                val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(1200, 800, i + 1).create())
                page.canvas.drawText("$name 周三 第3节", 60f, 160f, paint)
                doc.finishPage(page)
            }
            pdf.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        vm.parseFileFromUri(android.net.Uri.fromFile(pdf))
        compose.waitUntil(5000) { !vm.ui.value.busy }
        vm.selectPages(checkNotNull(vm.ui.value.pdf), setOf(0, 2))
        compose.waitUntil(30000) { !vm.ui.value.busy }
        val pages = vm.ui.value.entries.map { it.original.substringBefore(" ·") }.distinct()
        assertEquals(listOf("第 1 页", "第 3 页"), pages)
    }

    @Test
    fun 五天七天与裁切的课表图片() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 44f
            textAlign = android.graphics.Paint.Align.CENTER
        }
        for (days in listOf(5, 7, 0)) {
            val bitmap = android.graphics.Bitmap.createBitmap(2100, 900, android.graphics.Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(bitmap).apply {
                drawColor(android.graphics.Color.WHITE)
                repeat(days) { i -> drawText("周" + "一二三四五六日"[i], 270f + 270f * i, 100f, paint) }
                if (days > 0) repeat(3) { i -> drawText((i + 1).toString(), 65f, 300f + 220f * i, paint) }
                drawText("高等数学", 540f, 300f, paint)
                drawText("大学英语", 1080f, 520f, paint)
            }
            val png = java.io.File(context.cacheDir, "grid$days.png")
            png.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            vm.parseImage(android.net.Uri.fromFile(png))
            compose.waitUntil(30000) { !vm.ui.value.busy }
            val result = vm.ui.value
            val math = checkNotNull(result.entries.find { "高等" in it.name }) { result.toString() }
            check(math.name == "高等数学" || (!math.include && math.alternateName == "高等数学")) { result.toString() }
            if (days == 0) {
                assertEquals(false, math.include)
                assertEquals(0, math.dayOfWeek)
            } else {
                assertEquals(result.toString(), 2, math.dayOfWeek)
                assertEquals(result.toString(), 1, math.startSlot)
            }
        }
    }
}
