package com.balsam.timetable.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.balsam.timetable.data.model.ColorTheme

/** 每主题只定制品牌相关的 7 个角色，其余维持 Material3 默认 */
private data class ThemeColors(
    val light: ColorScheme,
    val dark: ColorScheme,
    val lightPrimary: Color,
)

private val Purple = ThemeColors(
    light = lightColorScheme(
        primary = Color(0xFF7050CD),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFC6B4FF),
        onPrimaryContainer = Color(0xFF2A1155),
        secondary = Color(0xFF7A67C9),
        secondaryContainer = Color(0xFFE6DEFF),
        onSecondaryContainer = Color(0xFF231552),
    ),
    dark = darkColorScheme(
        primary = Color(0xFFC9B8FF),
        onPrimary = Color(0xFF3A1D71),
        primaryContainer = Color(0xFF5236A5),
        onPrimaryContainer = Color(0xFFE9DFFF),
        secondary = Color(0xFFC8BDF5),
        secondaryContainer = Color(0xFF4A3A85),
        onSecondaryContainer = Color(0xFFE6DEFF),
    ),
    lightPrimary = Color(0xFF7050CD),
)

private val Blue = ThemeColors(
    light = lightColorScheme(
        primary = Color(0xFF4668E8),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB8CBFF),
        onPrimaryContainer = Color(0xFF0F1E5E),
        secondary = Color(0xFF5B6BC0),
        secondaryContainer = Color(0xFFDEE3FF),
        onSecondaryContainer = Color(0xFF16264F),
    ),
    dark = darkColorScheme(
        primary = Color(0xFFB7C4FF),
        onPrimary = Color(0xFF1A2C6B),
        primaryContainer = Color(0xFF3A4FA5),
        onPrimaryContainer = Color(0xFFDDE4FF),
        secondary = Color(0xFFBFC6F0),
        secondaryContainer = Color(0xFF3B457F),
        onSecondaryContainer = Color(0xFFDEE3FF),
    ),
    lightPrimary = Color(0xFF4668E8),
)

private val Green = ThemeColors(
    light = lightColorScheme(
        primary = Color(0xFF157E70),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFA6DCCF),
        onPrimaryContainer = Color(0xFF063730),
        secondary = Color(0xFF4CA69B),
        secondaryContainer = Color(0xFFCFF1EA),
        onSecondaryContainer = Color(0xFF0A3F38),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF8FD8CD),
        onPrimary = Color(0xFF063730),
        primaryContainer = Color(0xFF1F6157),
        onPrimaryContainer = Color(0xFFCFF2EC),
        secondary = Color(0xFF9CCFC6),
        secondaryContainer = Color(0xFF2C5A52),
        onSecondaryContainer = Color(0xFFCFF1EA),
    ),
    lightPrimary = Color(0xFF157E70),
)

private val Pink = ThemeColors(
    light = lightColorScheme(
        primary = Color(0xFFAA237F),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF0A6D8),
        onPrimaryContainer = Color(0xFF470737),
        secondary = Color(0xFF82366F),
        secondaryContainer = Color(0xFFF1C0E3),
        onSecondaryContainer = Color(0xFF4A173C),
    ),
    dark = darkColorScheme(
        primary = Color(0xFFFFB1C2),
        onPrimary = Color(0xFF5A0F26),
        primaryContainer = Color(0xFF8E3A52),
        onPrimaryContainer = Color(0xFFFFD9E1),
        secondary = Color(0xFFE8B7C2),
        secondaryContainer = Color(0xFF7A3D4E),
        onSecondaryContainer = Color(0xFFFFD9E0),
    ),
    lightPrimary = Color(0xFFAA237F),
)

private val Red = ThemeColors(
    light = lightColorScheme(
        primary = Color(0xFFA92825),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFF2AAA1),
        onPrimaryContainer = Color(0xFF601011),
        secondary = Color(0xFF983F38),
        secondaryContainer = Color(0xFFF7D2CD),
        onSecondaryContainer = Color(0xFF521F1A),
    ),
    dark = darkColorScheme(
        primary = Color(0xFFFFB4AE),
        onPrimary = Color(0xFF680B0F),
        primaryContainer = Color(0xFF94302D),
        onPrimaryContainer = Color(0xFFFFDAD5),
        secondary = Color(0xFFE6B8B1),
        secondaryContainer = Color(0xFF703B36),
        onSecondaryContainer = Color(0xFFFFDAD5),
    ),
    lightPrimary = Color(0xFFA92825),
)

private val themes = mapOf(
    ColorTheme.PURPLE to Purple,
    ColorTheme.BLUE to Blue,
    ColorTheme.GREEN to Green,
    ColorTheme.PINK to Pink,
    ColorTheme.RED to Red,
)

/** Glance 小组件取应用主题的浅/深配色（widget 包用，避免色值在两处重复维护） */
internal fun glanceColorSchemesOf(theme: ColorTheme): Pair<ColorScheme, ColorScheme> {
    val t = themes[theme] ?: Purple
    return t.light to t.dark
}

/** 设置页主题选项的色点预览（固定用浅色 primary，不随当前深浅色变） */
fun primarySwatchOf(theme: ColorTheme): Color =
    themes[theme]?.lightPrimary ?: Purple.lightPrimary

/** 预设主题（默认兰紫），不用动态取色，保证品牌观感一致 */
@Composable
fun TimetableTheme(
    colorTheme: ColorTheme = ColorTheme.PURPLE,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = themes[colorTheme] ?: Purple
    val palette = if (darkTheme) colors.dark else colors.light
    // The default Material light surface is violet across every theme. Soft neutral
    // paper is lightly adjusted by the selected hue, as in the original demo.
    val paper = if (darkTheme) lerp(palette.surface, palette.primary, .035f)
        else lerp(Color(0xFFF3F7F8), palette.primary, .025f)
    val presented = if (darkTheme) palette.copy(
        background = paper, surface = paper,
        surfaceContainerHighest = lerp(palette.surface, palette.primary, .075f),
    ) else palette.copy(
        background = paper,
        surface = paper,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = lerp(paper, Color.White, .48f),
        surfaceContainer = lerp(paper, palette.primary, .035f),
        surfaceContainerHigh = lerp(paper, palette.primary, .065f),
        surfaceContainerHighest = lerp(paper, palette.primary, .095f),
        surfaceVariant = lerp(paper, palette.primary, .085f),
    )
    MaterialTheme(
        colorScheme = presented,
        shapes = androidx.compose.material3.Shapes(
            medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        ),
        content = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides presented.onSurface,
                content = content,
            )
        },
    )
}
