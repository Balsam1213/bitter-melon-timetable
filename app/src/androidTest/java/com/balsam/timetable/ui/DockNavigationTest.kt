package com.balsam.timetable.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.Graph
import com.balsam.timetable.data.db.AppDatabase
import com.balsam.timetable.data.importer.ParsedEntry
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class DockNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun homeIsReachableFromEveryTabAfterImport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            Graph.swapForTest(db)
            runBlocking {
                val semester = Graph.repository.createSemester("回归测试", "2026-09-07", totalWeeks = 16, setCurrent = true)
                Graph.repository.importEntries(semester, listOf(ParsedEntry("线性代数")), clearExisting = false)
            }
            compose.setContent { TimetableTheme(colorTheme = ColorTheme.PURPLE) { AppNavHost() } }
            fun waitHome() = compose.waitUntil(7_000) {
                compose.onAllNodesWithContentDescription("切换学期").fetchSemanticsNodes().isNotEmpty()
            }
            waitHome()
            for ((tab, text) in listOf(3 to "开启课前提醒", 2 to "预览与保存导入模板", 1 to "学期管理", 3 to "开启课前提醒")) {
                compose.onNodeWithTag("tab-$tab").performClick()
                compose.waitUntil(7_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("tab-0").performClick()
                waitHome()
            }
        } finally { db.close() }
    }
}
