package com.balsam.timetable.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.SizeMode
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.balsam.timetable.data.db.CourseWithLessons
import com.balsam.timetable.data.model.DAY_LABELS
import com.balsam.timetable.data.model.WeekLogic
import com.balsam.timetable.ui.MainActivity

/** 周视图里的一条课程（纯数据，供单测） */
internal data class WeekEntry(val name: String, val location: String, val startSlot: Int)

/** 某天（可能是调休映射后的周几）在某周要上的课，按节次排序 */
internal fun weekEntriesFor(
    courses: List<CourseWithLessons>,
    week: Int,
    dayOfWeek: Int,
): List<WeekEntry> = courses.flatMap { cwl ->
    cwl.lessons
        .filter { it.dayOfWeek == dayOfWeek && WeekLogic.lessonActive(week, it.weekSet) }
        .map { WeekEntry(cwl.course.name, it.location, it.startSlot) }
}.sortedBy { it.startSlot }

internal data class DayColumn(
    val dow: Int,
    val label: String,
    val entries: List<WeekEntry>,
    val offDay: Boolean,
)

internal data class WeekData(
    val weekLabel: String,
    val todayDow: Int?,
    val days: List<DayColumn> = emptyList(),
    val errorText: String? = null,
)

internal fun buildWeekData(snapshot: WidgetSnapshot): WeekData {
    val semester = snapshot.table.semester
        ?: return WeekData("未设置学期", null, errorText = "先在应用里设置学期")
    val today = snapshot.now.toLocalDate()
    val week = WeekLogic.weekOf(today, semester.startDate, semester.totalWeeks)
        ?: return WeekData("假期中", null, errorText = "假期中，没有要上的课")
    val settings = snapshot.settings
    val holidayCal = snapshot.holidays
    val courses = snapshot.table.courses
    val weekStart = WeekLogic.weekMonday(semester.startDate, week)
    val dayCount = if (settings.showWeekend) 7 else 5

    val days = (1..dayCount).map { dow ->
        val date = weekStart.plusDays((dow - 1).toLong())
        val off = holidayCal.isOff(date)
        // 调休上班日按用户设置的周几的课表（默认当天自然星期）
        val effDow = holidayCal.effectiveDayOfWeek(date)
        DayColumn(
            dow = dow,
            label = DAY_LABELS[dow - 1].removePrefix("周"),
            entries = if (off) emptyList() else weekEntriesFor(courses, week, effDow),
            offDay = off,
        )
    }
    return WeekData("第${week}周", today.dayOfWeek.value, days)
}

/** 本周课程概览桌面小组件：一天一列，今天高亮 */
class WeekWidget : GlanceAppWidget() {

    /** 按真实尺寸渲染，按高度决定每列显示几门课 */
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Widgets.ensureLoaded(context)
        val openIntent = Intent(context, MainActivity::class.java)
        provideContent {
            val views by Widgets.views.collectAsState()
            GlanceTheme(colors = widgetColors(views.theme, views.appearance)) {
                val data = views.week ?: WeekData("数据加载失败", null, errorText = "数据加载失败，点这里重试")
                Content(data, openIntent)
            }
        }
    }

    @Composable
    private fun Content(data: WeekData, openIntent: Intent) {
        WidgetGlassPanel(openIntent, 11.dp, 20.dp) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    data.weekLabel,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onSurface,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    "本周课程",
                    style = TextStyle(fontSize = 11.sp, color = GlanceTheme.colors.onSurfaceVariant),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(8.dp))
            if (data.errorText != null && data.days.isEmpty()) {
                Column(
                    GlanceModifier.defaultWeight().fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        data.errorText,
                        style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant),
                        maxLines = 2,
                    )
                }
            } else {
                Row(GlanceModifier.defaultWeight().fillMaxWidth()) {
                    // 七列加六个 Spacer 会超出 Glance 的十子项上限，改用列内留白。
                    data.days.forEach { day ->
                        Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(horizontal = 2.dp)) {
                            DayColumnContent(day, data.todayDow, LocalSize.current.height.value)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun DayColumnContent(
        day: DayColumn,
        todayDow: Int?,
        widgetHeightDp: Float,
    ) {
        val isToday = day.dow == todayDow
        val colBg = if (isToday) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant
        val headerColor = if (isToday) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
        Box(
            GlanceModifier.fillMaxWidth().fillMaxHeight()
                .background(if (isToday) GlanceTheme.colors.primary else GlanceTheme.colors.outline)
                .cornerRadius(10.dp)
                .padding(1.dp),
        ) {
            Column(
                GlanceModifier.fillMaxWidth().fillMaxHeight()
                    .background(colBg)
                    .cornerRadius(9.dp)
                    .padding(horizontal = 3.dp, vertical = 3.dp),
            ) {
                Text(
                    day.label,
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        color = headerColor,
                    ),
                    maxLines = 1,
                )
                when {
                    day.offDay -> Text(
                        "休",
                        style = TextStyle(fontSize = 10.sp, color = headerColor),
                        maxLines = 1,
                    )
                    day.entries.isEmpty() -> Text(
                        "—",
                        style = TextStyle(fontSize = 10.sp, color = headerColor),
                        maxLines = 1,
                    )
                    else -> {
                        val capacity = maxEntriesFor(widgetHeightDp)
                        day.entries.take(capacity).forEach { e ->
                            Column(GlanceModifier.padding(top = 3.dp)) {
                                Text(
                                    e.name,
                                    style = TextStyle(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isToday) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                                    ),
                                    maxLines = 2,
                                )
                                if (e.location.isNotBlank()) {
                                    Text(
                                        e.location,
                                        style = TextStyle(
                                            fontSize = 9.sp,
                                            color = headerColor,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (day.entries.size > capacity) {
                            Spacer(GlanceModifier.height(2.dp))
                            Text(
                                "+${day.entries.size - capacity}",
                                style = TextStyle(
                                    fontSize = 9.sp,
                                    color = if (isToday) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.primary,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    private companion object {
        /** 估算该高度下每列能完整显示几门课：外框22 + 头部30 + 列头16，每条约 40 */
        fun maxEntriesFor(heightDp: Float): Int =
            (((heightDp - 68f) / 40f).toInt()).coerceIn(1, 5)
    }
}

class WeekWidgetReceiver : TimetableWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()
}
