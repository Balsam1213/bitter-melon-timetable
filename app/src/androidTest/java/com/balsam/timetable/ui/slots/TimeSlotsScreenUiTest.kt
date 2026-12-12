package com.balsam.timetable.ui.slots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TimeSlotsScreenUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun 大字体下可以查看受影响课程并关闭提示() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            Graph.swapForTest(db)
            runBlocking {
                val repo = Graph.repository
                val id = repo.createSemester("测试学期", "2026-09-07", totalWeeks = 16)
                repo.importEntries(id, listOf(ParsedEntry("高等数学", dayOfWeek = 1, startSlot = 1, endSlot = 3)), false)
            }
            compose.setContent {
                TimetableTheme(colorTheme = ColorTheme.PURPLE) {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                        TimeSlotsScreen(onBack = {})
                    }
                }
            }
            compose.waitUntil(5_000) {
                compose.onAllNodesWithContentDescription("删除第2节").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("删除第2节").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("高等数学").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("高等数学").assertExists()
            compose.onNodeWithText("知道了").performClick()
            compose.onNodeWithContentDescription("删除第2节").assertExists()
        } finally {
            db.close()
        }
    }
}
