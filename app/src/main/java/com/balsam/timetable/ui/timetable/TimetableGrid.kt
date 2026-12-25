package com.balsam.timetable.ui.timetable

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.balsam.timetable.ui.fadingScroll
import com.balsam.timetable.ui.LocalDockSpace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.balsam.timetable.data.db.TimeSlot
import com.balsam.timetable.data.model.DAY_LABELS
import com.balsam.timetable.data.model.DayStatus
import com.balsam.timetable.data.model.WeekLogic
import com.balsam.timetable.data.model.WeeksCodec
import com.balsam.timetable.ui.course.CourseEditViewModel
import com.balsam.timetable.ui.theme.makeupDayBadgeColors
import com.balsam.timetable.ui.theme.offDayBadgeColors
import java.time.LocalDate

/** 空白格选区：节次号（课程行顺序号） */
internal data class Sel(val day: Int, val startNum: Int, val endNum: Int)

/** 网格行：普通节次行，或由上下午课间空档推导出的午休/晚休带 */
internal sealed interface GridRow {
    data class Slot(val slot: TimeSlot) : GridRow
    data class Break(val label: String) : GridRow
}

/** 按开始时间划分上午(<12点)/下午(12-18点)/晚上(≥18点)，组间空档生成午休/晚休带 */
internal fun buildGridRows(slots: List<TimeSlot>): List<GridRow> {
    val sorted = slots.sortedBy { it.orderIndex }
    fun startHour(s: TimeSlot) = s.startTime.substringBefore(':').toIntOrNull() ?: 8
    val morning = sorted.filter { startHour(it) < 12 }
    val afternoon = sorted.filter { val h = startHour(it); h in 12..17 }
    val evening = sorted.filter { startHour(it) >= 18 }

    val rows = mutableListOf<GridRow>()
    morning.forEach { rows.add(GridRow.Slot(it)) }
    if (morning.isNotEmpty() && afternoon.isNotEmpty()) {
        rows.add(GridRow.Break("午休"))
    }
    afternoon.forEach { rows.add(GridRow.Slot(it)) }
    if (afternoon.isNotEmpty() && evening.isNotEmpty()) {
        rows.add(GridRow.Break("晚休"))
    }
    evening.forEach { rows.add(GridRow.Slot(it)) }
    return rows
}

/** 周网格：左右滑切周（带滑动动画）+ 星期表头 + 节次列 + 课程块 */
@Composable
internal fun TimetableGrid(
    state: TimetableViewModel.UiState.Ready,
    modifier: Modifier = Modifier,
    pager: PagerState,
    onOpenCourse: (Long) -> Unit,
    onAddAt: (CourseEditViewModel.LessonPrefill) -> Unit,
) {
    val vertical = rememberScrollState()
    HorizontalPager(
        state = pager, modifier = modifier.fillMaxSize().testTag("week-pager"),
        key = { page -> "${state.semester.id}:$page" },
    ) { page ->
        WeekContent(state, page + 1, vertical, onOpenCourse, onAddAt)
    }
}

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
private fun WeekContent(
    state: TimetableViewModel.UiState.Ready,
    week: Int,
    vertical: ScrollState,
    onOpenCourse: (Long) -> Unit,
    onAddAt: (CourseEditViewModel.LessonPrefill) -> Unit,
) {
    val metrics = GridMetrics.of(state.textScale, state.compactGrid)
    val slotHeight = metrics.slotHeight
    val bandHeight = metrics.bandHeight
    val density = androidx.compose.ui.platform.LocalDensity.current
    val timeColWidth = maxOf(metrics.timeColWidth, 44.dp * density.fontScale.coerceAtMost(1.6f))
    val days = if (state.showWeekend) 7 else 5
    val dockSpace = LocalDockSpace.current
    val weekStart: LocalDate = WeekLogic.weekMonday(state.semester.startDate, week)
    val todayDow = state.today.dayOfWeek.value
    val totalWeeks = state.semester.totalWeeks

    // 切周动画期间新旧两页同时存在，按每页实际显示的周次缓存。
    val groupsByDay = remember(state.semester.id, state.courses, week) { weekGroups(state.courses, week) }
    val rows = remember(state.slots) { buildGridRows(state.slots) }
    // metrics 变化（切字号/紧凑）必须重建行高布局，否则网格不重排
    val layout = remember(rows, metrics) {
        val slotY = mutableMapOf<Int, Dp>()
        val bands = mutableListOf<Triple<Dp, Dp, GridRow.Break>>()
        var y = 0.dp
        rows.forEach { r ->
            when (r) {
                is GridRow.Slot -> {
                    slotY[r.slot.orderIndex] = y
                    y += slotHeight
                }
                is GridRow.Break -> {
                    bands.add(Triple(y, y + bandHeight, r))
                    y += bandHeight
                }
            }
        }
        Triple(slotY, bands, y)
    }
    val slotY = layout.first
    val bands = layout.second
    val totalHeight = layout.third

    var sel by remember { mutableStateOf<Sel?>(null) }
    var dragAnchor by remember { mutableStateOf(1) }
    var overlapShow by remember { mutableStateOf<List<LessonRef>?>(null) }

    fun slotNumberAt(y: Dp): Int? {
        rows.forEach { r ->
            if (r is GridRow.Slot) {
                val top = slotY[r.slot.orderIndex] ?: return@forEach
                if (y >= top && y < top + slotHeight) return r.slot.orderIndex
            }
        }
        return null
    }

    BoxWithConstraints(Modifier.fillMaxSize().testTag("week-page-$week")) {
        val dayWidth = (maxWidth - timeColWidth) / days
        Column(Modifier.fillMaxSize()) {
            // 星期表头
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    density.density, density.fontScale.coerceAtMost((dayWidth.value / 34f).coerceAtLeast(1f)),
                ),
            ) {
                // Neighbouring pages must share a baseline even when only one contains a holiday.
                val headerHeight = 52.dp * density.fontScale.coerceIn(1f, 1.35f)
                Row(Modifier.height(headerHeight)) {
                    Spacer(Modifier.width(timeColWidth))
                    repeat(days) { i ->
                        val dow = i + 1
                        val date = weekStart.plusDays((dow - 1).toLong())
                        val isToday = state.todayWeek == week && dow == todayDow
                        Column(
                            Modifier.width(dayWidth).fillMaxHeight().padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top,
                        ) {
                            Text(
                                DAY_LABELS[i],
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${date.monthValue}/${date.dayOfMonth}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                // 节假日「休」/ 调休「班」标记
                                when (val st = state.holidays.statusOf(date)) {
                                    DayStatus.Off -> {
                                        val c = offDayBadgeColors()
                                        Text(
                                            "休",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.fg,
                                            modifier = Modifier
                                                .padding(start = 2.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(c.bg)
                                                .padding(horizontal = 3.dp),
                                        )
                                    }
                                    is DayStatus.Makeup -> {
                                        val c = makeupDayBadgeColors()
                                        Text(
                                            if (st.dow != null) "班·${DAY_LABELS[st.dow - 1].removePrefix("周")}" else "班",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.fg,
                                            modifier = Modifier
                                                .padding(start = 2.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(c.bg)
                                                .padding(horizontal = 3.dp),
                                        )
                                    }
                                    DayStatus.Normal -> Unit
                                }
                            }
                        }
                    }
                }
            }
            // The calendar header stays fixed; the body itself fades softly at this seam.
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .26f))
            // 主体
            Box(Modifier.weight(1f).fillMaxWidth().testTag("grid-viewport")) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .fadingScroll(vertical, topFade = 32.dp)
                        .padding(bottom = dockSpace)
                ) {
                    Column(Modifier.width(timeColWidth)) {
                        rows.forEach { r ->
                            when (r) {
                                // 节次号不独占一行：号在左垂直居中，起止时间在右两行，
                                // 保证紧凑模式（行高 46dp）下时间列也完整可见
                                is GridRow.Slot -> Row(
                                    Modifier
                                        .height(slotHeight)
                                        .fillMaxWidth()
                                        .padding(horizontal = 1.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${r.slot.orderIndex}",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Column {
                                        Text(
                                            r.slot.startTime,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                        Text(
                                            r.slot.endTime,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                is GridRow.Break -> Box(
                                    Modifier
                                        .height(bandHeight)
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        r.label,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    repeat(days) { i ->
                        val dow = i + 1
                        val isToday = state.todayWeek == week && dow == todayDow
                        val placeholderColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = .62f)
                        val bandColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .6f)
                        val selColor = MaterialTheme.colorScheme.primary

                        Box(
                            Modifier
                                .width(dayWidth)
                                .height(totalHeight)
                                .background(
                                    if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
                                    else Color.Transparent
                                )
                                .pointerInput(state.slots, dow, metrics) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { off ->
                                            val n = slotNumberAt(off.y.toDp())
                                            if (n != null) {
                                                dragAnchor = n
                                                sel = Sel(dow, n, n)
                                            } else sel = null
                                        },
                                    ) { change, _ ->
                                        if (sel?.day == dow) {
                                            change.consume()
                                            slotNumberAt(change.position.y.toDp())?.let { n ->
                                                sel = Sel(dow, minOf(n, dragAnchor), maxOf(n, dragAnchor))
                                            }
                                        }
                                    }
                                }
                                .pointerInput(state.slots, dow, metrics) {
                                    // 单击空白格：选中一节；再点已选区或午休/晚休带：取消。
                                    // 这里只挂点按手势，垂直拖动交给外层滚动，保证任意区域都能滑
                                    detectTapGestures { off ->
                                        val yDp = off.y.toDp()
                                        val n = slotNumberAt(yDp)
                                        val c = sel
                                        when {
                                            n == null -> sel = null
                                            c != null && c.day == dow && n in c.startNum..c.endNum -> sel = null
                                            else -> sel = Sel(dow, n, n)
                                        }
                                    }
                                },
                        ) {
                            // 空格子占位：与课程卡同形状的圆角块
                            state.slots.forEach { slot ->
                                val top = slotY[slot.orderIndex] ?: return@forEach
                                Box(
                                    Modifier
                                        .offset(x = 1.dp, y = top + 2.dp)
                                        .width(dayWidth - 2.dp)
                                        .height(slotHeight - 4.dp)
                                        .background(placeholderColor, RoundedCornerShape(8.dp)),
                                )
                            }
                            // 午休 / 晚休：每列画一段、首尾列带圆角，视觉上连成横穿整周的长条；
                            // 标签只出现在左侧时间列，不在每列重复
                            val bandShape = when {
                                days == 1 -> RoundedCornerShape(7.dp)
                                i == 0 -> RoundedCornerShape(topStart = 7.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 7.dp)
                                i == days - 1 -> RoundedCornerShape(topStart = 0.dp, topEnd = 7.dp, bottomEnd = 7.dp, bottomStart = 0.dp)
                                else -> RoundedCornerShape(0.dp)
                            }
                            bands.forEach { (top, _, _) ->
                                Box(
                                    Modifier
                                        .offset(y = top + 2.dp)
                                        .width(dayWidth)
                                        .height(bandHeight - 4.dp)
                                        .background(bandColor, bandShape),
                                )
                            }
                            // 选区高亮：拖选扩选手势只挂在这个 Box 上——
                            // 无选区时整个课表自由滚动；有选区时从选区内拖动才扩选
                            val cur = sel
                            if (cur != null && cur.day == dow) {
                                val top = slotY[cur.startNum] ?: 0.dp
                                val bottom = (slotY[cur.endNum] ?: 0.dp) + slotHeight
                                Box(
                                    Modifier
                                        .offset(x = 1.dp, y = top + 1.dp)
                                        .width(dayWidth - 2.dp)
                                        .height(bottom - top - 2.dp)
                                        .testTag("grid-selection")
                                        .background(selColor.copy(alpha = 0.15f))
                                        .border(1.5.dp, selColor, RoundedCornerShape(8.dp))
                                        .pointerInput(state.slots, dow, metrics) {
                                            detectVerticalDragGestures(
                                                onDragStart = { off ->
                                                    val c = sel ?: return@detectVerticalDragGestures
                                                    val yAbs = (slotY[c.startNum] ?: 0.dp) + off.y.toDp() + 1.dp
                                                    dragAnchor = (slotNumberAt(yAbs) ?: c.startNum)
                                                        .coerceIn(c.startNum, c.endNum)
                                                },
                                                onVerticalDrag = { change, _ ->
                                                    change.consume()
                                                    val c = sel ?: return@detectVerticalDragGestures
                                                    val yAbs = (slotY[c.startNum] ?: 0.dp) +
                                                        change.position.y.toDp() + 1.dp
                                                    val n = slotNumberAt(yAbs)
                                                    if (n != null) {
                                                        sel = Sel(dow, minOf(dragAnchor, n), maxOf(dragAnchor, n))
                                                    }
                                                },
                                            )
                                        },
                                )
                            }
                            // 课程块：按时间段重叠分组。组内优先显示本周课程；
                            // 非本周灰显 + 底部「非本周」；重叠多门时底部「另有N门」，点击弹列表选择
                            groupsByDay[dow].orEmpty().forEach { group ->
                                val rep = group.representative
                                val startTop = slotY[rep.lesson.startSlot] ?: return@forEach
                                val endBottom = (slotY[rep.lesson.endSlot] ?: startTop) + slotHeight
                                LessonCard(
                                    cwl = rep.cwl,
                                    lesson = rep.lesson,
                                    totalWeeks = totalWeeks,
                                    metrics = metrics,
                                    grey = !rep.active,
                                    hint = group.hint,
                                    modifier = Modifier
                                        .padding(horizontal = 1.dp)
                                        .offset(y = startTop + 1.dp)
                                        .width(dayWidth - 2.dp)
                                        .height(endBottom - startTop - 3.dp),
                                    onClick = {
                                        if (group.entries.size > 1) {
                                            overlapShow = group.entries
                                        } else {
                                            onOpenCourse(rep.cwl.course.id)
                                        }
                                    },
                                )
                            }

                        }
                    }
                }
                sel?.takeIf { it.day in 1..days }?.let { selected ->
                    val top = slotY[selected.startNum]
                    val bottom = slotY[selected.endNum]?.plus(slotHeight)
                    if (top != null && bottom != null) {
                        SelectionAddAction(
                            modifier = Modifier.matchParentSize(),
                            scroll = vertical,
                            start = top,
                            end = bottom,
                            columnStart = timeColWidth + dayWidth * (selected.day - 1),
                            columnWidth = dayWidth,
                            timeColWidth = timeColWidth,
                            dockSpace = dockSpace,
                        ) {
                            sel = null
                            onAddAt(CourseEditViewModel.LessonPrefill(selected.day, selected.startNum, selected.endNum))
                        }
                    }
                }
            }
        }
    }

    // 时间重叠的多门课程选择列表
    overlapShow?.let { group ->
        AlertDialog(
            onDismissRequest = { overlapShow = null },
            title = { Text("时间重叠的课程") },
            text = {
                Column {
                    Text(
                        "同一时间段有多门课，点击选择要查看的那一门",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    group.forEach { ref ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    overlapShow = null
                                    onOpenCourse(ref.cwl.course.id)
                                }
                                .padding(vertical = 8.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(12.dp)
                                    .background(
                                        Color(ref.cwl.course.colorArgb.toInt()).copy(
                                            alpha = if (ref.active) 1f else 0.35f
                                        ),
                                        CircleShape,
                                    ),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ref.cwl.course.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${DAY_LABELS.getOrElse(ref.lesson.dayOfWeek - 1) { "" }} " +
                                        "第${ref.lesson.startSlot}-${ref.lesson.endSlot}节 · " +
                                        (WeeksCodec.label(ref.lesson.weekSet, totalWeeks) ?: "全学期"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                if (ref.active) "本周" else "非本周",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ref.active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { overlapShow = null }) { Text("关闭") }
            },
        )
    }
}

/**
 * A separately measured action in the visible viewport rather than a child of the selected
 * weekday column. Its location tracks scroll position and the *visual* row bounds, including
 * custom slot numbering and breaks. The dock never receives the action's touch target.
 */
@Composable
@Suppress("LongParameterList")
private fun SelectionAddAction(
    modifier: Modifier,
    scroll: ScrollState,
    start: Dp,
    end: Dp,
    columnStart: Dp,
    columnWidth: Dp,
    timeColWidth: Dp,
    dockSpace: Dp,
    onClick: () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 2.dp,
                modifier = Modifier.testTag("grid-add-course").clickable(role = Role.Button, onClick = onClick),
            ) {
                Box(
                    Modifier.defaultMinSize(minHeight = 40.dp).padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "＋ 添加课程",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val viewportWidth = constraints.maxWidth
        val viewportHeight = constraints.maxHeight
        val margin = 4.dp.roundToPx()
        val safeBottom = viewportHeight - dockSpace.roundToPx() - margin
        val dayAreaLeft = timeColWidth.roundToPx() + margin
        val minX = if (viewportWidth - dayAreaLeft > 100.dp.roundToPx()) dayAreaLeft else margin
        val maxWidth = (viewportWidth - minX - margin).coerceAtLeast(0)
        val maxHeight = (safeBottom - margin).coerceAtLeast(0)
        val button = measurables.single().measure(Constraints(maxWidth = maxWidth, maxHeight = maxHeight))

        layout(viewportWidth, viewportHeight) {
            val selectedTop = start.roundToPx() - scroll.value
            val selectedBottom = end.roundToPx() - scroll.value
            if (button.width > 0 && button.height > 0 && selectedBottom > margin && selectedTop < safeBottom) {
                val selectedLeft = columnStart.roundToPx()
                val selectedRight = (columnStart + columnWidth).roundToPx()
                val maxX = (viewportWidth - margin - button.width).coerceAtLeast(minX)
                val centerX = (selectedLeft + (selectedRight - selectedLeft - button.width) / 2)
                    .coerceIn(minX, maxX)
                val maxY = (safeBottom - button.height).coerceAtLeast(margin)
                val below = selectedBottom + margin
                val above = selectedTop - margin - button.height
                val sideY = ((selectedTop + selectedBottom - button.height) / 2).coerceIn(margin, maxY)
                val right = selectedRight + margin
                val left = selectedLeft - margin - button.width

                // Prefer under (or above) the range, then its side for a tall drag selection.
                // In the genuinely impossible case of no room around the range, retain an
                // accessible action pinned inside the safe viewport, never beneath the dock.
                val (x, y) = when {
                    below <= maxY -> centerX to below.coerceAtLeast(margin)
                    above >= margin -> centerX to above
                    right <= maxX -> right.coerceAtLeast(minX) to sideY
                    left >= minX -> left to sideY
                    selectedTop - margin >= safeBottom - selectedBottom -> centerX to margin
                    else -> centerX to maxY
                }
                button.placeRelative(x, y)
            }
        }
    }
}
