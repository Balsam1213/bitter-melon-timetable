package com.balsam.timetable.widget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.color.ColorProviders
import androidx.glance.color.ColorProvider
import androidx.glance.color.colorProviders
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.data.model.Appearance
import com.balsam.timetable.ui.theme.glanceColorSchemesOf

/**
 * 小组件主题：应用内设置的五主题（兰紫/靛蓝/松绿/玫粉/朱红）映射到 Glance 色板，
 * 浅色/深色各一套（ColorProvider(day, night) 由系统深色模式自动选择）。
 * 其余角色（tertiary/error 等）沿用 Glance 默认，组件只用到这里覆盖的角色。
 */
internal fun widgetColors(theme: ColorTheme, appearance: Appearance = Appearance.SYSTEM): ColorProviders {
    fun tone(day: Color, night: Color) = ColorProvider(
        if (appearance == Appearance.DARK) night else day,
        if (appearance == Appearance.LIGHT) day else night,
    )
    val (light, dark) = glanceColorSchemesOf(theme)
    return colorProviders(
        primary = tone(light.primary, dark.primary),
        onPrimary = tone(light.onPrimary, dark.onPrimary),
        primaryContainer = tone(light.primaryContainer, dark.primaryContainer),
        onPrimaryContainer = tone(light.onPrimaryContainer, dark.onPrimaryContainer),
        secondary = tone(light.secondary, dark.secondary),
        onSecondary = tone(light.onSecondary, dark.onSecondary),
        secondaryContainer = tone(light.secondaryContainer, dark.secondaryContainer),
        onSecondaryContainer = tone(light.onSecondaryContainer, dark.onSecondaryContainer),
        tertiary = tone(light.tertiary, dark.tertiary),
        onTertiary = tone(light.onTertiary, dark.onTertiary),
        tertiaryContainer = tone(light.tertiaryContainer, dark.tertiaryContainer),
        onTertiaryContainer = tone(light.onTertiaryContainer, dark.onTertiaryContainer),
        error = tone(light.error, dark.error),
        errorContainer = tone(light.errorContainer, dark.errorContainer),
        onError = tone(light.onError, dark.onError),
        onErrorContainer = tone(light.onErrorContainer, dark.onErrorContainer),
        background = tone(light.background, dark.background),
        onBackground = tone(light.onBackground, dark.onBackground),
        // RemoteViews 没有背景实时模糊；用高不透明度的主题磨砂底保持壁纸上的文字对比度。
        surface = tone(
            lerp(light.surface, light.primary, .07f).copy(alpha = .97f),
            lerp(dark.surface, dark.primary, .06f).copy(alpha = .97f),
        ),
        onSurface = tone(light.onSurface, dark.onSurface),
        surfaceVariant = tone(
            lerp(light.surface, light.primary, .12f),
            lerp(dark.surface, dark.primary, .14f),
        ),
        onSurfaceVariant = tone(light.onSurfaceVariant, dark.onSurfaceVariant),
        outline = tone(
            lerp(light.surface, light.primary, .38f),
            lerp(dark.surface, Color.White, .29f),
        ),
        inverseOnSurface = tone(light.inverseOnSurface, dark.inverseOnSurface),
        inverseSurface = tone(light.inverseSurface, dark.inverseSurface),
        inversePrimary = tone(light.inversePrimary, dark.inversePrimary),
    )
}

/** Glance 的单像素玻璃边框和独立内层；不用虚假的壁纸采样，也不额外占用内容空间。 */
@Composable
internal fun WidgetGlassPanel(
    openIntent: Intent,
    inset: Dp,
    radius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        GlanceModifier.fillMaxSize()
            .background(GlanceTheme.colors.outline)
            .cornerRadius(radius)
            .padding(1.dp)
            .clickable(onClick = actionStartActivity(openIntent)),
    ) {
        Column(
            GlanceModifier.fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(radius - 1.dp)
                .padding(inset - 1.dp),
            content = content,
        )
    }
}
