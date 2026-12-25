package com.balsam.timetable.ui.timetable

import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.db.Lesson
import com.balsam.timetable.data.model.WeeksCodec

/** 周网格里的课程色块卡片：颜色自适应文字、单节小卡压缩排版；字号随显示设置 */
@Composable
internal fun LessonCard(
    cwl: CourseWithLessons,
    lesson: Lesson,
    totalWeeks: Int,
    metrics: GridMetrics,
    modifier: Modifier = Modifier,
    grey: Boolean = false,
    hint: String? = null,
    onClick: () -> Unit,
) {
    val (fill, rim, onColor) = lessonMaterial(Color(cwl.course.colorArgb.toInt()), grey)
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val spans = lesson.endSlot - lesson.startSlot + 1
    val compact = spans <= 1
    val shape = RoundedCornerShape(if (compact) 7.dp else 8.dp)
    val weekLabel = WeeksCodec.label(lesson.weekSet, totalWeeks)
    Column(
        modifier
            .clip(shape)
            .background(fill)
            .border(if (dark) 1.dp else .6.dp, rim, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = metrics.cardPaddingH, vertical = metrics.cardPaddingV),
    ) {
        Text(
            cwl.course.name,
            fontWeight = if (dark) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (compact) metrics.nameCompactSp else metrics.nameSp,
            lineHeight = if (compact) metrics.nameCompactLineHeight else metrics.nameLineHeight,
            color = onColor,
            maxLines = when {
                hint != null && compact -> 2
                hint != null -> 3
                compact -> 3
                else -> 4
            },
            overflow = TextOverflow.Ellipsis,
        )
        if (lesson.location.isNotBlank() && (!compact || cwl.course.name.length <= 5)) {
            Text(
                lesson.location,
                fontSize = metrics.subSp,
                lineHeight = metrics.subLineHeight,
                color = onColor.copy(alpha = if (!dark && !grey) 1f else .88f),
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 单节小卡只在带单双周信息时才挤得下周次标签
        val showWeek = weekLabel != null &&
            (!compact || weekLabel.contains("单周") || weekLabel.contains("双周"))
        if (showWeek) {
            Text(
                weekLabel,
                fontSize = metrics.subSp,
                lineHeight = metrics.subLineHeight,
                color = onColor.copy(alpha = if (!dark && !grey) 1f else .88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hint != null) {
            Text(
                hint,
                fontSize = metrics.subSp,
                lineHeight = metrics.subLineHeight,
                fontWeight = FontWeight.SemiBold,
                color = onColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class LessonMaterial(val fill: Brush, val rim: Brush, val onColor: Color)

@Composable
private fun lessonMaterial(color: Color, grey: Boolean): LessonMaterial {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    // Keep the demo's flat shape. The assigned hue is the primary content signal;
    // reserve the pale neutral for lessons outside the selected week.
    if (!dark) return lightLessonMaterial(color, grey)
    val base = if (grey) lerp(colors.surface, colors.onSurfaceVariant, .16f)
        else lerp(colors.surface, color, .74f)
    val onColor = if (grey) colors.onSurfaceVariant
        else if (base.luminance() > .179f) Color.Black else Color.White
    // Keep the assigned course hue. Limit the lighter center sheen when the label is
    // white, and the darker edge when it is black, so legibility is not traded for glass.
    val top = lerp(base, Color.White, if (onColor == Color.White) .035f else .11f)
    val bottom = lerp(base, Color.Black, if (onColor == Color.Black) .035f else .08f)
    val rim = Brush.linearGradient(listOf(
        Color.White.copy(alpha = .33f),
        lerp(base, Color.White, .26f).copy(alpha = .42f),
        lerp(base, colors.onSurface, .36f).copy(alpha = .60f),
    ))
    return LessonMaterial(Brush.verticalGradient(0f to top, .32f to base, 1f to bottom), rim, onColor)
}

@Composable
private fun lightLessonMaterial(color: Color, grey: Boolean): LessonMaterial {
    val colors = MaterialTheme.colorScheme
    val panel = colors.surfaceContainerLowest
    val base = if (grey) lerp(panel, colors.onSurfaceVariant, .10f)
        else lerp(panel, color, .82f)
    val ink = if (grey) colors.onSurfaceVariant else if (base.luminance() >= .18f) Color.Black else Color.White
    // A softly lit, flat frosted card, not a colored glass lens or bevel.
    // Keep the surface nearly even; edge contrast is isolated in the thin rim.
    val fill = Brush.verticalGradient(listOf(
        lerp(base, Color.White, .02f).copy(alpha = .99f),
        base.copy(alpha = .98f),
    ))
    val rim = Brush.linearGradient(listOf(
        Color.White.copy(alpha = .78f),
        lerp(base, colors.onSurfaceVariant, .15f).copy(alpha = .48f),
    ))
    return LessonMaterial(fill, rim, ink)
}
