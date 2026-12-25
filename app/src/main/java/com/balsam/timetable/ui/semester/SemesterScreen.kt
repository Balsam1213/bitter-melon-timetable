package com.balsam.timetable.ui.semester

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TopAppBarDefaults
import com.balsam.timetable.ui.scrollPageSafeArea
import com.balsam.timetable.ui.ScrollGlassTopBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.zIndex
import com.balsam.timetable.ui.LocalDockSpace
import com.balsam.timetable.ui.GlassFab
import com.balsam.timetable.ui.GlassMenu
import com.balsam.timetable.ui.glassSurface
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.balsam.timetable.ui.fadingEdges
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.balsam.timetable.data.db.Semester
import com.balsam.timetable.data.model.SemesterDefaults
import com.balsam.timetable.data.model.WeekLogic
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterScreen(
    onBack: () -> Unit,
    onOpenImport: () -> Unit = {},
) {
    val vm: SemesterViewModel = viewModel()
    val listing by vm.listing.collectAsStateWithLifecycle()
    val semesters = listing?.items.orEmpty()
    val loaded = listing != null
    val sortEditor = remember { SemesterSortEditor() }
    val customEditing = sortEditor.draft != null
    val displaySemesters = sortEditor.draft?.ordered(semesters) ?: semesters
    BackHandler(enabled = customEditing) { sortEditor.cancel() }

    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Semester?>(null) }
    var deleting by remember { mutableStateOf<Semester?>(null) }

    Scaffold(
        topBar = {
            ScrollGlassTopBar {
                TopAppBar(
                    title = { Text(if (customEditing) "学期排序" else "学期管理") },
                    actions = {
                        SemesterSortActions(listing, sortEditor, vm)
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (customEditing) sortEditor.cancel() else onBack() },
                            enabled = !sortEditor.saving) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )
            }
        },
        floatingActionButton = {
            if (!customEditing) GlassFab(
                modifier = Modifier.padding(bottom = LocalDockSpace.current),
                onClick = { creating = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("新建学期") },
            )
        },
    ) { padding ->
        when {
            !loaded -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            semesters.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("还没有学期，点击右下角新建", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> SemesterList(
                displaySemesters, sortEditor, vm, onBack,
                onEdit = { editing = it }, onDelete = { deleting = it },
                modifier = Modifier.fillMaxSize().scrollPageSafeArea(padding).padding(horizontal = 16.dp),
                topPadding = PaddingValues(top = padding.calculateTopPadding()),
            )
        }
    }

    if (sortEditor.error) {
        AlertDialog(
            onDismissRequest = sortEditor::dismissError,
            title = { Text("暂时无法保存排序") },
            text = { Text("你的调整仍在编辑中，请稍后重试。") },
            confirmButton = { TextButton(onClick = sortEditor::dismissError) { Text("知道了") } },
        )
    }
    if (creating) {
        SemesterEditDialog(
            title = "新建学期",
            initialName = SemesterDefaults.nameSuggestion(),
            initialStartDate = SemesterDefaults.startSuggestion(),
            initialTotalWeeks = SemesterDefaults.TOTAL_WEEKS,
            semesters = semesters,
            onDismiss = { creating = false },
            onConfirm = { name, start, weeks, copyFrom, importAfter ->
                vm.create(name, start, weeks, copyFrom) {
                    creating = false
                    if (importAfter) onOpenImport()
                }
            },
        )
    }
    editing?.let { sem ->
        SemesterEditDialog(
            title = "编辑学期",
            initialName = sem.name,
            initialStartDate = sem.startDate,
            initialTotalWeeks = sem.totalWeeks,
            semesters = semesters,
            onDismiss = { editing = null },
            onConfirm = { name, start, weeks, _, _ ->
                vm.update(sem, name, start, weeks)
                editing = null
            },
        )
    }
    deleting?.let { sem ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除学期") },
            text = { Text("确定删除「${sem.name}」吗？其中的课程与节次时间会一并删除，且不可恢复。") },
            confirmButton = {
                TextButton(onClick = { vm.delete(sem.id); deleting = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

/** Local editor state. Only explicit confirmation writes the chosen order. */
private class SemesterSortEditor {
    var draft by mutableStateOf<SemesterOrderDraft?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf(false)
        private set
    private var beforeDrag: SemesterOrderDraft? = null

    fun begin(listing: SemesterViewModel.Listing) {
        draft = SemesterOrderDraft.begin(listing.items, listing.order)
    }

    fun cancel() {
        if (!saving) {
            draft = null
            beforeDrag = null
        }
    }

    fun move(rows: List<Semester>, id: Long, direction: Int): Boolean {
        if (saving) return false
        val moved = draft?.move(rows, id, direction) ?: return false
        draft = moved
        return true
    }

    fun startDrag() { beforeDrag = draft }
    fun finishDrag() { beforeDrag = null }
    fun rollbackDrag() {
        beforeDrag?.let { draft = it }
        beforeDrag = null
    }

    fun confirm(vm: SemesterViewModel) {
        val current = draft ?: return
        if (saving) return
        saving = true
        vm.confirmOrder(current) { success ->
            saving = false
            if (success) cancel() else error = true
        }
    }

    fun dismissError() { error = false }
}

@Composable
private fun SemesterSortActions(
    listing: SemesterViewModel.Listing?,
    editor: SemesterSortEditor,
    vm: SemesterViewModel,
) {
    var menuOpen by remember { mutableStateOf(false) }
    if (editor.draft != null) {
        TextButton(onClick = editor::cancel, enabled = !editor.saving,
            modifier = Modifier.testTag("semester-sort-cancel")) { Text("取消") }
        TextButton(onClick = { editor.confirm(vm) }, enabled = !editor.saving,
            modifier = Modifier.testTag("semester-sort-confirm")) { Text("确认") }
    } else {
        if (listing?.mode == "自定义") {
            TextButton(onClick = { editor.begin(listing) }, modifier = Modifier.testTag("semester-sort-edit")) {
                Text("排序")
            }
        }
        Box {
            TextButton(onClick = { menuOpen = true }, enabled = listing != null,
                modifier = Modifier.testTag("semester-sort-menu")) { Text("排序方式") }
            GlassMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                listOf("最近创建", "开学日期从新到旧", "开学日期从旧到新", "自定义").forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(if (mode == listing?.mode) "✓ $mode" else mode) },
                        modifier = Modifier.testTag("semester-sort-mode-$mode"),
                        onClick = {
                            menuOpen = false
                            if (mode == "自定义") listing?.let(editor::begin) else vm.sort(mode)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SemesterCard(
    sem: Semester,
    customEditing: Boolean,
    handle: @Composable () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onSetCurrent: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.medium
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .glassSurface(shape = shape, tint = colors.surfaceContainerHigh, emphasized = sem.isCurrent)
            .then(if (customEditing) Modifier else Modifier.clickable { onOpen() }),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            handle()
            Column(Modifier.weight(1f)) {
                Text(sem.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (sem.isCurrent) Text("当前学期", color = MaterialTheme.colorScheme.primary)
                Text(
                    "第1周周一：${sem.startDate} · 共${sem.totalWeeks}周",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!customEditing) Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                }
                GlassMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("编辑") },
                        onClick = { menuOpen = false; onEdit() },
                    )
                    if (!sem.isCurrent) {
                        DropdownMenuItem(
                            text = { Text("设为当前学期") },
                            onClick = { menuOpen = false; onSetCurrent() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (sem.isArchived) "取消归档" else "归档") },
                        onClick = { menuOpen = false; onArchive() },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SemesterEditDialog(
    title: String,
    initialName: String,
    initialStartDate: String,
    initialTotalWeeks: Int,
    semesters: List<Semester>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, startDate: String, totalWeeks: Int, copySlotsFrom: Long?, importAfter: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var startDate by remember { mutableStateOf(initialStartDate) }
    var totalWeeks by remember { mutableStateOf(initialTotalWeeks.toString()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var copySlots by remember { mutableStateOf(false) }
    var copyFrom by remember { mutableStateOf<Semester?>(null) }
    var copyMenuOpen by remember { mutableStateOf(false) }
    var importAfter by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("学期名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("第1周周一：", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { showDatePicker = true }) { Text(startDate) }
                }
                Text(
                    "开学那天或其所在周的周一为第1周起点",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("总周数：", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = totalWeeks,
                        onValueChange = { v -> if (v.all(Char::isDigit) && v.length <= 2) totalWeeks = v },
                        modifier = Modifier.width(80.dp),
                        singleLine = true,
                    )
                }
                if (title == "新建学期" && semesters.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = copySlots, onCheckedChange = { copySlots = it })
                        Text("复制已有学期的节次时间", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (copySlots) {
                        Box {
                            OutlinedButton(onClick = { copyMenuOpen = true }) {
                                Text(copyFrom?.name ?: semesters.first().name)
                            }
                            GlassMenu(expanded = copyMenuOpen, onDismissRequest = { copyMenuOpen = false }) {
                                semesters.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.name) },
                                        onClick = { copyFrom = s; copyMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                }
                if (title == "新建学期") {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = importAfter, onCheckedChange = { importAfter = it })
                        Text("创建后立即导入课表文件", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (importAfter) {
                        Text(
                            "确定后将打开导入页，课程会导入到这个新学期",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && totalWeeks.toIntOrNull()?.let { it in 1..40 } == true,
                onClick = {
                    onConfirm(
                        name, startDate, totalWeeks.toIntOrNull() ?: 20,
                        if (copySlots) copyFrom?.id ?: semesters.firstOrNull()?.id else null,
                        importAfter,
                    )
                },
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showDatePicker) {
        val initial = runCatching { WeekLogic.parseDate(startDate) }.getOrDefault(LocalDate.now())
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        startDate = WeekLogic.mondayOf(d).toString()
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } },
        ) {
            DatePicker(state = pickerState)
        }
    }
}


@Composable
private fun SemesterList(
    rows: List<Semester>,
    editor: SemesterSortEditor,
    vm: SemesterViewModel,
    onBack: () -> Unit,
    onEdit: (Semester) -> Unit,
    onDelete: (Semester) -> Unit,
    modifier: Modifier,
    topPadding: PaddingValues,
) {
    val custom = editor.draft != null
    val latestRows by rememberUpdatedState(rows)
    var moving by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableStateOf(0f) }
    val state = rememberLazyListState()
    LazyColumn(modifier.fadingEdges(state), state, contentPadding = topPadding) {
        if (custom) item(key = "sort-instructions") {
            Text(
                "拖动左侧图标调整同组内顺序，确认后保存。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        }
        listOf(false, true).forEach { archived ->
            item(key = "semester-group-$archived") {
                Text(if (archived) "已归档" else "进行中", Modifier.padding(vertical = 10.dp))
            }
            items(rows.filter { it.isArchived == archived }, key = { it.id }) { sem ->
                val active = moving == sem.id
                Box(if (active) Modifier.zIndex(1f).graphicsLayer { translationY = offset } else Modifier.animateItem()) {
                    SemesterCard(
                        sem = sem,
                        customEditing = custom,
                        onOpen = { vm.setCurrent(sem.id); onBack() },
                        onEdit = { onEdit(sem) },
                        onSetCurrent = { vm.setCurrent(sem.id) },
                        onArchive = { vm.setArchived(sem.id, !sem.isArchived) },
                        onDelete = { onDelete(sem) },
                        handle = {
                            if (custom) Box(
                                Modifier.size(48.dp)
                                    .testTag("semester-sort-handle-${sem.id}")
                                    .semantics {
                                        contentDescription = "拖动排序：${sem.name}"
                                        customActions = listOf(
                                            CustomAccessibilityAction("上移") { editor.move(latestRows, sem.id, -1) },
                                            CustomAccessibilityAction("下移") { editor.move(latestRows, sem.id, 1) },
                                        )
                                    }.pointerInput(sem.id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                editor.startDrag()
                                                moving = sem.id
                                                offset = 0f
                                            },
                                            onDragEnd = {
                                                moving = null
                                                offset = 0f
                                                editor.finishDrag()
                                            },
                                            onDragCancel = {
                                                moving = null
                                                offset = 0f
                                                editor.rollbackDrag()
                                            },
                                        ) { change, delta ->
                                            change.consume()
                                            offset += delta.y
                                            val direction = if (offset > 0) 1 else -1
                                            val next = latestRows.getOrNull(
                                                latestRows.indexOfFirst { it.id == sem.id } + direction,
                                            )
                                            val height = state.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == next?.id }?.size
                                            if (height != null && kotlin.math.abs(offset) > height / 2 &&
                                                editor.move(latestRows, sem.id, direction)
                                            ) {
                                                offset -= direction * height
                                            } else if (next?.isArchived != sem.isArchived) offset = 0f
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("☰", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(88.dp + LocalDockSpace.current)) }
    }
}
