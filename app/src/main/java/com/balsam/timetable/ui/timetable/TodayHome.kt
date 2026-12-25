package com.balsam.timetable.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.balsam.timetable.ui.fadingScroll
import com.balsam.timetable.ui.LocalDockSpace
import com.balsam.timetable.ui.glassSurface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.balsam.timetable.data.model.DAY_LABELS
import com.balsam.timetable.data.model.DayStatus
import com.balsam.timetable.data.model.DailySchedule
import com.balsam.timetable.data.model.DayRelation
import com.balsam.timetable.data.model.scheduleForDate
import com.balsam.timetable.data.model.LessonStatus
import com.balsam.timetable.data.model.TodayLesson
import com.balsam.timetable.data.model.TodayLogic
import com.balsam.timetable.ui.theme.makeupDayBadgeColors
import com.balsam.timetable.ui.theme.offDayBadgeColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 今日视图：状态卡（今天有什么 + 当前/下一节倒计时）+ 全天节次时间轴。
 * 选择日期后按该日所属周、调休规则计算课程。仅真实当天每 30 秒刷新倒计时。
 * 大字体遵循 docs/03 第 7 节：长文案都在 weight(1f) 列内换行。
 */
@Composable
fun TodayHome(
    state: TimetableViewModel.UiState.Ready,
    onOpenCourse: (Long) -> Unit,
    modifier: Modifier = Modifier,
    date: LocalDate = state.today,
    topPadding: Dp = 0.dp,
    leadingContent: @Composable () -> Unit = {},
) {
    var now by remember(date, state.today) { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(date, state.today) {
        // Browsing another date never creates a live countdown.
        while (date == state.today) {
            delay(30_000)
            now = LocalDateTime.now()
        }
    }
    val schedule = remember(date, now, state.semester, state.slots, state.courses, state.holidays) {
        scheduleForDate(date, now, state.semester, state.slots, state.courses, state.holidays)
    }
    Column(
        modifier
            .fillMaxWidth()
            .fadingScroll(rememberScrollState(), topFade = 52.dp)
            // The initial clearance is scroll content, not a fixed clipping edge.
            // Content can move beneath the overlaid status bar and title as it fades.
            .padding(top = topPadding, bottom = LocalDockSpace.current)
            .padding(horizontal = 16.dp),
    ) {
        leadingContent()
        Spacer(Modifier.height(4.dp))
        StatusCard(schedule, now, state.todayWeek)
        Spacer(Modifier.height(10.dp))
        if (schedule.week != null && !schedule.isOff) {
            Text(if (schedule.isToday) "今日安排" else "当天安排", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Timeline(state.slots, schedule, onOpenCourse)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatusCard(schedule: DailySchedule, now: LocalDateTime, currentWeek: Int?) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val dark = colors.surface.luminance() < .5f
    val material = if (dark) {
        Modifier.glassSurface(shape = shape, tint = colors.primaryContainer, emphasized = true)
    } else {
        val panel = colors.surfaceContainerLowest
        // The demo's soft diagonal wash is the only full-surface highlight here.
        // The status panel remains frosted content rather than a glass control.
        Modifier.clip(shape).background(Brush.linearGradient(listOf(
            panel.copy(alpha = .86f),
            lerp(panel, colors.primaryContainer, .72f).copy(alpha = .85f),
        ))).border(1.dp, Color.White.copy(alpha = .80f), shape)
    }
    val secondaryInk = if (dark) Color(0xFFF2EFF5) else colors.onSurfaceVariant
    Column(Modifier.fillMaxWidth().then(material).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    schedule.date.format(DateTimeFormatter.ofPattern("M月d日 EEEE").withLocale(Locale.CHINESE)),
                    color = if (dark) Color.White else colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    weekSubtitle(schedule, currentWeek),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryInk,
                )
            }
            HolidayBadge(schedule.dayStatus)
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides if (dark) Color.White else colors.onSurface,
        ) { MainStatusLine(schedule, now) }
    }
}

private fun weekSubtitle(schedule: DailySchedule, currentWeek: Int?): String = when {
    schedule.week != null -> "第${schedule.week}周" + if (schedule.week == currentWeek) " · 本周" else ""
    schedule.beforeTerm -> "假期 / 未开学"
    else -> "假期 / 已结课"
}

@Composable
private fun HolidayBadge(status: DayStatus) {
    when (status) {
        DayStatus.Off -> {
            val c = offDayBadgeColors()
            Badge("休", c.bg, c.fg)
        }
        is DayStatus.Makeup -> {
            val c = makeupDayBadgeColors()
            Badge(if (status.dow != null) "班·${DAY_LABELS[status.dow - 1].removePrefix("周")}" else "班", c.bg, c.fg)
        }
        DayStatus.Normal -> Unit
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color) {
    Box(
        Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MainStatusLine(schedule: DailySchedule, now: LocalDateTime) {
    val current = TodayLogic.currentOrNext(schedule.lessons)
    when {
        schedule.isOff -> StatusMessage(
            if (schedule.isToday) "今天放假" else "当天放假",
            "法定放假日，好好休息；调休上班日会按映射的课表提醒。",
        )
        schedule.week == null -> StatusMessage(
            if (schedule.beforeTerm) "尚未开学" else "学期已结束",
            "所选日期不在本学期的上课范围内。",
        )
        !schedule.isToday -> StatusMessage(
            if (schedule.lessons.isEmpty()) "当天没有课" else "当天有 ${schedule.lessons.size} 项课程安排",
            "正在查看${if (schedule.relation == DayRelation.PAST) "历史" else "未来"}课表。",
        )
        current == null -> StatusMessage(
            if (schedule.lessons.isEmpty()) "今天没有课" else "今天的课已结束",
            "可在「本周」查看整周安排。",
        )
        else -> LiveLessonSummary(current, now, schedule.date)
    }
}

@Composable
private fun StatusMessage(title: String, description: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    Text(description, style = MaterialTheme.typography.bodySmall, color =
        if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFFF2EFF5) else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LiveLessonSummary(lesson: TodayLesson, now: LocalDateTime, date: LocalDate) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            lesson.cwl.course.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(2.dp))
        val where = if (lesson.lesson.location.isNotBlank()) " · ${lesson.lesson.location}" else ""
        val running = lesson.status == LessonStatus.RUNNING
        val label = if (running) "上课中" else "下一节"
        Text("$label · ${lesson.timeText}$where", style = MaterialTheme.typography.bodyMedium)
        val anchor = (if (running) lesson.endAt else lesson.startAt)?.let(date::atTime)
        anchor?.let {
            Text(
                TodayLogic.relativeLabel(now, it),
                style = MaterialTheme.typography.titleMedium,
                color = if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color.White else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Timeline(
    slots: List<com.balsam.timetable.data.db.TimeSlot>,
    schedule: DailySchedule,
    onOpenCourse: (Long) -> Unit,
) {
    val rows = remember(slots) { buildGridRows(slots) }
    val bySlot = remember(schedule.lessons) { schedule.lessons.groupBy { it.lesson.startSlot } }
    val next = if (schedule.isToday) TodayLogic.currentOrNext(schedule.lessons) else null
    Column(Modifier.fillMaxWidth()) {
        rows.forEach { row ->
            when (row) {
                is GridRow.Break -> Text(
                    row.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
                is GridRow.Slot -> TimelineRow(row.slot, bySlot[row.slot.orderIndex].orEmpty(), schedule.isToday, next, onOpenCourse)
            }
        }
    }
}

@Composable
private fun TimelineRow(
    slot: com.balsam.timetable.data.db.TimeSlot,
    items: List<TodayLesson>,
    live: Boolean,
    next: TodayLesson?,
    onOpenCourse: (Long) -> Unit,
) {
    // 跨节次课只在起始行展示。历史或未来日只显示排课，不冒充正在上课。
    val running = live && items.any { it.status == LessonStatus.RUNNING }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(84.dp)) {
            Text(
                "第${slot.orderIndex}节",
                style = MaterialTheme.typography.labelMedium,
                color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (running) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                "${slot.startTime}-${slot.endTime}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier.width(7.dp).height(7.dp).background(
                if (items.isEmpty()) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary,
                androidx.compose.foundation.shape.CircleShape,
            ),
        )
        Spacer(Modifier.width(10.dp))
        if (items.isEmpty()) {
            Surface(
                Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = .52f),
            ) {
                Box(contentAlignment = Alignment.CenterStart) {
                    Text(
                        "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        } else {
            Column(Modifier.weight(1f)) {
                items.forEach { item ->
                    LessonRow(item, live, next == item, onOpenCourse = { onOpenCourse(item.cwl.course.id) })
                }
            }
        }
    }
}

@Composable
private fun LessonRow(
    item: TodayLesson,
    live: Boolean,
    highlighted: Boolean,
    onOpenCourse: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val running = live && item.status == LessonStatus.RUNNING
    val done = live && item.status == LessonStatus.DONE
    val container = when {
        running -> colors.primaryContainer
        done -> colors.surfaceContainerLow
        else -> colors.surfaceContainerHigh
    }
    val dark = colors.surface.luminance() < .5f
    val shape = RoundedCornerShape(16.dp)
    val material = if (dark) Modifier.glassSurface(shape = shape, tint = container, emphasized = running)
        else Modifier.clip(shape)
            .background(colors.surfaceContainerLowest.copy(alpha = if (done) .62f else .82f))
            .border(1.dp, if (running || highlighted) colors.primary.copy(alpha = .48f) else Color.White.copy(alpha = .82f), shape)
    Box(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).then(material).clickable(onClick = onOpenCourse),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!dark) {
                // Restore the demo's compact course-color stripe; reserve the accent color
                // of the surrounding rim for the active/next status rather than this course hue.
                val courseColor = Color(item.cwl.course.colorArgb.toInt())
                Box(Modifier.width(3.dp).height(34.dp)
                    .background(courseColor.copy(alpha = if (done) .55f else 1f), RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(9.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.cwl.course.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (done) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                val sub = buildString {
                    if (item.timeText.isNotBlank()) append(item.timeText)
                    if (item.lesson.location.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(item.lesson.location)
                    }
                    if (item.cwl.course.teacher.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(item.cwl.course.teacher)
                    }
                }
                if (sub.isNotBlank()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!dark) {
                Spacer(Modifier.width(6.dp))
                if (running || highlighted) {
                    Text(
                        if (running) "上课中" else "下一节",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        modifier = Modifier.background(colors.primary.copy(alpha = .08f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        maxLines = 1,
                    )
                } else {
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                }
            } else if (running) {
                Text("上课中", style = MaterialTheme.typography.labelMedium, color = colors.primary)
            }
        }
    }
}
