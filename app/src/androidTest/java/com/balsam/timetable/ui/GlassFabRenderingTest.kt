package com.balsam.timetable.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.ui.theme.TimetableTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class GlassFabRenderingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun roseLightFabHasNoRectangleBehindInk() = checkFab(dark = false)

    @Test fun roseDarkFabHasNoRectangleBehindInk() = checkFab(dark = true)

    private fun checkFab(dark: Boolean) {
        var clicked = false
        compose.setContent {
            TimetableTheme(colorTheme = ColorTheme.PINK, darkTheme = dark) {
                // Exercise the actual root recording path, not just an isolated material preview.
                GlassRoot(selected = -1, choose = {}) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        GlassFab(
                            modifier = Modifier.width(156.dp),
                            onClick = { clicked = true },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("新建学期") },
                        )
                    }
                }
            }
        }
        val node = compose.onNodeWithTag("glass-fab")
        compose.waitForIdle()
        val bitmap = node.captureToImage().toPixelMap()
        assertTrue(bitmap.width > 80 && bitmap.height > 40)
        // Rounding and grade run vertically. Across each central row, pixels not belonging to
        // the high-contrast glyph should be near the same background color. The old artifact
        // instead brightened most of the ink bounds by exactly ~8–10 levels of RGB.
        for (fraction in listOf(.44f, .52f, .60f, .68f, .76f, .80f)) {
            val y = (bitmap.height * fraction).toInt()
            val reference = bitmap[(bitmap.width * .105f).toInt(), y]
            val interior = ((bitmap.width * .20f).toInt()..(bitmap.width * .79f).toInt())
                .map { x -> bitmap[x, y] }
                .filter { channelDifference(reference, it) < .18f }
            assertTrue(interior.size > bitmap.width / 5)
            val sorted = interior.map { channelDifference(reference, it) }.sorted()
            val median = sorted[sorted.size / 2]
            assertTrue("unexpected rectangular paint at row=$fraction; median=$median", median <= .026f)
        }
        node.performClick()
        compose.runOnIdle { assertTrue(clicked) }
    }

    private fun channelDifference(a: Color, b: Color) =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))
}
