package com.balsam.timetable.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.ui.theme.glanceColorSchemesOf
import com.balsam.timetable.ui.theme.primarySwatchOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {
    @Test
    fun existingThemeNamesStillRoundTripAndRedIsIndependent() {
        ColorTheme.entries.forEach { theme ->
            assertEquals(theme, ColorTheme.from(theme.name))
        }
        assertEquals(ColorTheme.PURPLE, ColorTheme.from("unknown"))
        assertNotEquals(primarySwatchOf(ColorTheme.PINK), primarySwatchOf(ColorTheme.RED))
    }

    @Test
    fun roseAndRedHaveAccessibleBrandForegroundsInBothModes() {
        for (theme in listOf(ColorTheme.PINK, ColorTheme.RED)) {
            val (light, dark) = glanceColorSchemesOf(theme)
            for (scheme in listOf(light, dark)) {
                assertTrue(contrast(scheme.primary, scheme.onPrimary) >= 4.5f)
                assertTrue(contrast(scheme.primaryContainer, scheme.onPrimaryContainer) >= 4.5f)
                assertTrue(contrast(scheme.secondary, scheme.onSecondary) >= 4.5f)
            }
        }
        val (rose, darkRose) = glanceColorSchemesOf(ColorTheme.PINK)
        assertEquals(Color(0xFFAA237F), rose.primary)
        assertEquals(Color(0xFFFFB1C2), darkRose.primary)
        val (vermilion, _) = glanceColorSchemesOf(ColorTheme.RED)
        assertTrue(rose.primary.blue - vermilion.primary.blue > .25f)
        assertTrue(rose.primaryContainer.blue - vermilion.primaryContainer.blue > .16f)
    }

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
    }
}
