package com.balsam.timetable.ui.timetable

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import com.balsam.timetable.data.model.WeekLogic
import com.balsam.timetable.ui.glassSurface
import com.balsam.timetable.ui.frostedPageBackdrop
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.heightIn
import com.balsam.timetable.ui.ScrollGlassTopBar
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import com.balsam.timetable.ui.GlassMenu
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.unit.IntOffset
import com.balsam.timetable.ui.GlassSelectionEasing
import com.balsam.timetable.ui.MODE_TRANSITION_MS
import com.balsam.timetable.ui.pageEnter
import com.balsam.timetable.ui.pageExit
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.balsam.timetable.data.model.HomeViewMode
import com.balsam.timetable.ui.course.CourseEditSheet
import com.balsam.timetable.ui.course.CourseEditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    onOpenImport: () -> Unit,
    onOpenSlots: () -> Unit,
    onOpenSemesters: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCourseList: () -> Unit,
) {
    val vm: TimetableViewModel = viewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()

    when (val s = state) {
        is TimetableViewModel.UiState.Loading ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

        is TimetableViewModel.UiState.Empty -> EmptyHome(onOpenImport, onOpenSemesters)

        is TimetableViewModel.UiState.Ready -> key(s.semester.id) { ReadyHome(
            state = s,
            vm = vm,
            onOpenImport = onOpenImport,
            onOpenSlots = onOpenSlots,
            onOpenSemesters = onOpenSemesters,
            onOpenSettings = onOpenSettings,
            onOpenCourseList = onOpenCourseList,
        ) }
    }
}

@Composable
private fun EmptyHome(onOpenImport: () -> Unit, onOpenSemesters: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("欢迎来到苦瓜课表", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "本地优先、无需登录。三步开始使用：",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "1. 导入课表（没有学期会先帮你建一个，开学日期可核对）\n" +
                "2. 核对开学日期与节次时间\n" +
                "3. 在设置里打开课前提醒",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpenImport) { Text("导入课表") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenSemesters) { Text("先创建学期") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "LongParameterList")
private fun ReadyHome(
    state: TimetableViewModel.UiState.Ready,
    vm: TimetableViewModel,
    onOpenImport: () -> Unit,
    onOpenSlots: () -> Unit,
    onOpenSemesters: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCourseList: () -> Unit,
) {
    val semester = state.semester
    val semesters by vm.semesters.collectAsStateWithLifecycle()
    val viewMode = state.viewMode
    var menuOpen by remember { mutableStateOf(false) }
    var semesterDialog by remember { mutableStateOf(false) }
    var sheetCourseId by remember { mutableStateOf<Long?>(null) }
    var sheetPrefill by remember { mutableStateOf<CourseEditViewModel.LessonPrefill?>(null) }
    var shareFile by remember { mutableStateOf<java.io.File?>(null) }
    val shareScope = rememberCoroutineScope()
    val shareContext = androidx.compose.ui.platform.LocalContext.current

    // 首页状态横幅：回前台刷新（权限可能已变）；同一种类本会话内关闭后不再显示
    val banner by vm.banner.collectAsStateWithLifecycle()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.refreshBanner()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val pager = rememberPagerState(initialPage = (state.week - 1).coerceIn(0, semester.totalWeeks - 1)) {
        semester.totalWeeks
    }
    val week = (pager.currentPage + 1).coerceIn(1, semester.totalWeeks)
    val navigationScope = rememberCoroutineScope()
    var lastCalendarWeek by rememberSaveable { mutableStateOf(state.todayWeek) }
    LaunchedEffect(state.todayWeek) {
        // Follow the calendar across Monday only when the reader wasn't browsing a different week.
        if (state.todayWeek != lastCalendarWeek && pager.settledPage + 1 == (lastCalendarWeek ?: 1)) {
            pager.requestScrollToPage((state.todayWeek ?: 1) - 1)
        }
        lastCalendarWeek = state.todayWeek
    }
    fun selectWeek(w: Int) {
        val page = (w - 1).coerceIn(0, semester.totalWeeks - 1)
        if (viewMode == HomeViewMode.WEEK) navigationScope.launch { pager.animateScrollToPage(page) }
        else pager.requestScrollToPage(page)
    }

    // A stable calendar index is the single date source for the header, the pager
    // and external date controls. No swipe-end reset or recomposed blank neighbour.
    val dayPager = rememberPagerState(initialPage = calendarPage(state.today)) { CALENDAR_PAGE_COUNT }
    val date = calendarDate(dayPager.currentPage)
    var lastToday by rememberSaveable { mutableStateOf(state.today.toEpochDay()) }
    LaunchedEffect(state.today) {
        if (lastToday != state.today.toEpochDay() && calendarDate(dayPager.settledPage).toEpochDay() == lastToday) {
            dayPager.requestScrollToPage(calendarPage(state.today))
        }
        lastToday = state.today.toEpochDay()
    }
    var syncedDate by rememberSaveable { mutableStateOf(dayPager.settledPage) }
    LaunchedEffect(dayPager.settledPage) {
        val settled = dayPager.settledPage
        if (syncedDate != settled) {
            WeekLogic.weekOf(calendarDate(settled), semester.startDate, semester.totalWeeks)?.let { pager.requestScrollToPage(it - 1) }
            syncedDate = settled
        }
    }
    fun selectDate(day: LocalDate) {
        dayPager.requestScrollToPage(calendarPage(day))
    }

    Scaffold(
        modifier = Modifier.frostedPageBackdrop(),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            HomeHeader(
                state = state,
                week = week,
                date = date,
                chooseWeek = ::selectWeek,
                chooseDate = ::selectDate,
                chooseMode = vm::setViewMode,
                onSemesters = { semesterDialog = true },
                menu = { menuWidth ->
                    Box {
                        HeaderAction(Icons.Default.MoreVert, "菜单", menuWidth) { menuOpen = true }
                        GlassMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (viewMode == HomeViewMode.WEEK) {
                                DropdownMenuItem(
                                    text = { Text("分享课表图片") },
                                    onClick = {
                                        menuOpen = false
                                        shareScope.launch(Dispatchers.IO) {
                                            val bmp = TimetableImageExporter.render(
                                                state.semester, state.slots, state.courses,
                                                week, state.showWeekend, state.today,
                                            )
                                            shareFile = TimetableImageExporter.writePng(shareContext, bmp)
                                        }
                                    },
                                )
                            }
                            DropdownMenuItem(text = { Text("导入课表") }, onClick = { menuOpen = false; onOpenImport() })
                            DropdownMenuItem(
                                text = { Text("添加课程") },
                                onClick = {
                                    menuOpen = false
                                    sheetPrefill = null
                                    sheetCourseId = -1L
                                },
                            )
                            DropdownMenuItem(text = { Text("全部课程") }, onClick = { menuOpen = false; onOpenCourseList() })
                            DropdownMenuItem(text = { Text("学期管理") }, onClick = { menuOpen = false; onOpenSemesters() })
                            DropdownMenuItem(text = { Text("节次时间") }, onClick = { menuOpen = false; onOpenSlots() })
                            DropdownMenuItem(text = { Text("设置") }, onClick = { menuOpen = false; onOpenSettings() })
                        }
                    }
                },
            )
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safe = Modifier.fillMaxSize().padding(
            start = padding.calculateStartPadding(layoutDirection),
            end = padding.calculateEndPadding(layoutDirection),
            bottom = padding.calculateBottomPadding(),
        )
        val pinnedTop = padding.calculateTopPadding()
        val bannerContent: @Composable () -> Unit = {
            banner?.let { b ->
                HomeBannerCard(
                    text = b.text,
                    onClick = onOpenSettings,
                    onDismiss = { vm.dismissBanner(b.kind) },
                )
            }
        }
        if (state.slots.isEmpty()) {
            Column(
                safe.padding(top = pinnedTop),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                bannerContent()
                Text("还没有节次时间")
                Spacer(Modifier.height(8.dp))
                Button(onClick = onOpenSlots) { Text("去设置节次时间") }
            }
        } else {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val entering = with(density) { 30.dp.roundToPx() }
            val leaving = with(density) { 26.dp.roundToPx() }
            AnimatedContent(
                modifier = safe,
                targetState = viewMode,
                transitionSpec = {
                    val direction = if (targetState == HomeViewMode.WEEK) 1 else -1
                    pageEnter(direction, entering, MODE_TRANSITION_MS) togetherWith
                        pageExit(direction, leaving, MODE_TRANSITION_MS)
                },
                label = "homeView",
            ) { mode ->
                if (mode == HomeViewMode.TODAY) {
                    HorizontalPager(state = dayPager, modifier = Modifier.fillMaxSize().testTag("day-pager")) { page ->
                        val pageDate = calendarDate(page)
                        TodayHome(
                            state = state,
                            date = pageDate,
                            onOpenCourse = { id ->
                                sheetPrefill = null
                                sheetCourseId = id
                            },
                            modifier = Modifier.fillMaxSize().testTag("day-page-$pageDate"),
                            topPadding = pinnedTop,
                            leadingContent = bannerContent,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(top = pinnedTop)) {
                        bannerContent()
                        TimetableGrid(
                            state = state,
                            modifier = Modifier.weight(1f),
                            pager = pager,
                            onOpenCourse = { id ->
                                sheetPrefill = null
                                sheetCourseId = id
                            },
                            onAddAt = { prefill ->
                                sheetPrefill = prefill
                                sheetCourseId = -1L
                            },
                        )
                    }
                }
            }
        }
    }

    if (semesterDialog) {
        SemesterSwitchDialog(
            semesters = semesters,
            currentId = semester.id,
            onSelect = {
                vm.setCurrentSemester(it)
                semesterDialog = false
            },
            onBackToToday = {
                selectDate(state.today)
                selectWeek(state.todayWeek ?: 1)
                semesterDialog = false
            },
            onManage = {
                semesterDialog = false
                onOpenSemesters()
            },
            onDismiss = { semesterDialog = false },
        )
    }

    sheetCourseId?.let { cid ->
        CourseEditSheet(
            courseId = cid,
            prefill = sheetPrefill,
            onDismiss = {
                sheetCourseId = null
                sheetPrefill = null
            },
        )
    }

    shareFile?.let { file ->
        ShareImageSheet(file = file, onDismiss = { shareFile = null })
    }
}

/** 首页状态横幅：长文案在 weight(1f) 列内换行（docs/03 第 7 节） */
// Covers the full picker range, dates outside a semester, and navigation across year boundaries.
private val FIRST_CALENDAR_DATE: LocalDate = LocalDate.of(1, 1, 1)
private val CALENDAR_PAGE_COUNT = (LocalDate.of(9999, 12, 31).toEpochDay() - FIRST_CALENDAR_DATE.toEpochDay() + 1).toInt()

private fun calendarPage(date: LocalDate): Int =
    (date.toEpochDay() - FIRST_CALENDAR_DATE.toEpochDay()).coerceIn(0L, CALENDAR_PAGE_COUNT.toLong() - 1).toInt()

private fun calendarDate(page: Int): LocalDate = FIRST_CALENDAR_DATE.plusDays(page.toLong())

@Composable
private fun HomeBannerCard(text: String, onClick: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = onClick),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            )
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("知道了", color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongParameterList")
internal fun HomeHeader(
    state: TimetableViewModel.UiState.Ready,
    week: Int,
    date: LocalDate,
    chooseWeek: (Int) -> Unit,
    chooseDate: (LocalDate) -> Unit,
    chooseMode: (HomeViewMode) -> Unit,
    onSemesters: () -> Unit,
    menu: @Composable (Dp) -> Unit,
) {
    val view = state.viewMode
    val dayMode = view == HomeViewMode.TODAY
    val density = androidx.compose.ui.platform.LocalDensity.current
    ScrollGlassTopBar {
        BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding()) {
            // Keep both modes visible at every width. Share width across the whole toolbar
            // rather than dropping the selected segment on a compact/high-font-scale phone.
            val compact = maxWidth < 378.dp || density.fontScale > 1.2f
            val standalone = if (compact) 34.dp else 42.dp
            val arrowWidth = if (compact) 24.dp else 32.dp
            val menuWidth = if (compact) 38.dp else 44.dp
            val resetWidth = if (compact) standalone else standalone + 8.dp
            val maxModeWidth = maxWidth - 17.dp - standalone - arrowWidth * 2 - resetWidth - menuWidth - 46.dp
            val preferredModeWidth = if (compact) (maxWidth / 3f).coerceIn(102.dp, 116.dp) else 118.dp
            val modeWidth = minOf(preferredModeWidth, maxModeWidth.coerceAtLeast(86.dp))
            // 8 dp outer padding and three 3 dp gaps. A longer two-digit week gets
            // the remaining space up to 66 dp; on wider screens the spacer absorbs it.
            val labelWidth = (maxWidth - 17.dp - standalone - arrowWidth * 2 - resetWidth -
                modeWidth - menuWidth).coerceIn(46.dp, 66.dp)
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp).testTag("home-header"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderAction(Icons.Default.DateRange, "切换学期", standalone, onClick = onSemesters)
                Spacer(Modifier.width(3.dp))
                Row(
                    Modifier.height(48.dp).glassSurface(CircleShape, headerControlTint(), opacity = .68f)
                        .testTag("period-group"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeaderAction(Icons.Default.KeyboardArrowLeft, if (dayMode) "上一天" else "上一周",
                        arrowWidth, enabled = dayMode || week > 1, glass = false) {
                        if (dayMode) chooseDate(date.minusDays(1)) else chooseWeek(week - 1)
                    }
                    Box(Modifier.width(labelWidth)) {
                        PeriodPicker(state, week, date, labelWidth, chooseWeek, chooseDate)
                    }
                    HeaderAction(Icons.Default.KeyboardArrowRight, if (dayMode) "下一天" else "下一周",
                        arrowWidth, enabled = dayMode || week < state.semester.totalWeeks, glass = false) {
                        if (dayMode) chooseDate(date.plusDays(1)) else chooseWeek(week + 1)
                    }
                }
                Spacer(Modifier.width(3.dp))
                HeaderReset(dayMode, compact, standalone) {
                    if (dayMode) chooseDate(state.today) else chooseWeek(state.todayWeek ?: 1)
                }
                Spacer(Modifier.weight(1f))
                HomeModeSwitch(view, modeWidth, chooseMode)
                Spacer(Modifier.width(3.dp))
                menu(menuWidth)
            }
        }
    }
}

/** Navigation controls need a readable theme tint in daylight without looking like course blocks. */
@Composable
private fun headerControlTint(): Color {
    val colors = MaterialTheme.colorScheme
    return if (colors.surface.luminance() < .5f) colors.surfaceContainerHigh
    else lerp(colors.surfaceContainerHigh, colors.primaryContainer, .52f)
}

@Composable
private fun HeaderAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    width: Dp,
    enabled: Boolean = true,
    glass: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(width, 48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val tile = Modifier.size(minOf(38.dp, width), 38.dp)
        Box(if (glass) tile.glassSurface(CircleShape, headerControlTint(), opacity = .72f) else tile,
            contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(if (glass) 22.dp else 20.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .36f))
        }
    }
}

@Composable
private fun HeaderReset(dayMode: Boolean, compact: Boolean, width: Dp, onClick: () -> Unit) {
    val description = if (dayMode) "回到今天" else "回到本周"
    if (compact) {
        HeaderAction(Icons.Default.Refresh, description, width, onClick = onClick)
    } else {
        Box(
            Modifier.size(width + 8.dp, 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxWidth().height(34.dp).glassSurface(CircleShape, headerControlTint(), opacity = .78f),
                contentAlignment = Alignment.Center) {
                Text(if (dayMode) "回今天" else "回本周", maxLines = 1,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(
    state: TimetableViewModel.UiState.Ready,
    week: Int,
    date: LocalDate,
    labelWidth: Dp,
    chooseWeek: (Int) -> Unit,
    chooseDate: (LocalDate) -> Unit,
) {
    val dayMode = state.viewMode == HomeViewMode.TODAY
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { open = true }
                .testTag(if (dayMode) "date-selector" else "week-selector"),
            contentAlignment = Alignment.Center,
        ) {
            FittedHeaderText(
                text = if (dayMode) "${date.monthValue}/${date.dayOfMonth}" else "第${week}周",
                width = labelWidth,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (dayMode && open) {
            val picker = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { open = false },
                confirmButton = {
                    TextButton({
                        picker.selectedDateMillis?.let { chooseDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                        open = false
                    }) { Text("确定") }
                },
                dismissButton = { TextButton({ open = false }) { Text("取消") } },
            ) { DatePicker(picker, showModeToggle = true) }
        } else {
            GlassMenu(open, { open = false }) {
                WeekMatrix(state.semester.totalWeeks, week, state.todayWeek) { chosen ->
                    open = false
                    chooseWeek(chosen)
                }
            }
        }
    }
}

/** A compact five-column calendar rather than a forty-row dropdown. Every week fits on normal phones. */
@Composable
private fun WeekMatrix(total: Int, selected: Int, todayWeek: Int?, choose: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.width(262.dp).padding(9.dp).selectableGroup().testTag("week-matrix")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("选择周次", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (todayWeek != null) Text("本周 · 第${todayWeek}周", color = c.primary,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        for (group in (1..total).chunked(5)) {
            Row(Modifier.fillMaxWidth()) {
                group.forEach { w ->
                    val active = w == selected
                    val marker = w == todayWeek
                    val cell = Modifier.weight(1f).heightIn(min = 48.dp).padding(2.dp)
                    Column(
                        (if (active) cell.glassSurface(RoundedCornerShape(12.dp), c.primaryContainer,
                            emphasized = true, opacity = .94f) else cell.clip(RoundedCornerShape(12.dp)))
                            .selectable(active, role = Role.RadioButton) { choose(w) }
                            .semantics { contentDescription = "第${w}周" + if (marker) "，本周" else "" }
                            .testTag("week-option-$w"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(w.toString(), fontWeight = if (active || marker) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) c.onPrimaryContainer else if (marker) c.primary else c.onSurface,
                            style = MaterialTheme.typography.bodyMedium)
                        if (marker) Text("本周", color = if (active) c.onPrimaryContainer else c.primary,
                            style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                repeat(5 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun HomeModeSwitch(current: HomeViewMode, width: Dp, choose: (HomeViewMode) -> Unit) {
    val c = MaterialTheme.colorScheme
    val inner = width - 6.dp
    val offset by animateDpAsState(
        if (current == HomeViewMode.TODAY) 0.dp else inner / 2,
        tween(MODE_TRANSITION_MS, easing = GlassSelectionEasing), label = "modePill",
    )
    Box(Modifier.width(width).height(48.dp).selectableGroup().testTag("mode-switch")) {
        // The painted capsule is only 40 dp tall; both touch targets span the full toolbar row.
        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().height(40.dp)
                .glassSurface(CircleShape, c.surfaceContainerHigh, opacity = .67f).padding(3.dp),
        ) {
            Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.width(inner / 2).fillMaxHeight()
                .glassSurface(CircleShape, c.primaryContainer, emphasized = true, opacity = .84f)
                .testTag("mode-indicator"))
        }
        Row(Modifier.matchParentSize().padding(horizontal = 3.dp)) {
            listOf(HomeViewMode.TODAY to "今日", HomeViewMode.WEEK to "本周").forEach { (mode, label) ->
                val active = current == mode
                val ink by animateColorAsState(
                    if (active) c.onPrimaryContainer else c.onSurfaceVariant,
                    tween(MODE_TRANSITION_MS, easing = GlassSelectionEasing), label = "modeInk",
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(active, role = Role.RadioButton,
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                        ) { choose(mode) }
                        .testTag(if (mode == HomeViewMode.TODAY) "mode-today" else "mode-week"),
                    contentAlignment = Alignment.Center,
                ) {
                    FittedHeaderText(label, inner / 2, MaterialTheme.typography.labelLarge, ink)
                }
            }
        }
    }
}


/** Measure the actual glyph advances (including Android's nonlinear font scaling). Semantics
 * alone can't catch text clipped by a fixed width, notably the two-digit Chinese week label. */
@Composable
private fun FittedHeaderText(text: String, width: Dp, style: TextStyle, color: Color) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = rememberTextMeasurer()
    val target = with(density) { (width - 3.dp).roundToPx().coerceAtLeast(1) }
    val fitted = remember(measurer, density.fontScale, density.density, text, target, style) {
        var font = style.fontSize.value
        repeat(6) {
            val measured = measurer.measure(text, style.copy(fontSize = font.sp),
                maxLines = 1, softWrap = false).size.width
            if (measured <= target) return@remember font.sp
            font = minOf(font - .18f, font * target.toFloat() / measured).coerceAtLeast(5f)
        }
        font.sp
    }
    Text(text, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
        style = style, fontSize = fitted, color = color)
}
