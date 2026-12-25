package com.balsam.timetable.ui.importflow

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TopAppBarDefaults
import com.balsam.timetable.ui.scrollPageSafeArea
import com.balsam.timetable.ui.ScrollGlassTopBar
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import com.balsam.timetable.ui.components.DropdownPicker
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.balsam.timetable.ui.fadingScroll
import com.balsam.timetable.ui.LocalDockSpace
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.balsam.timetable.data.importer.ImportPlanner
import com.balsam.timetable.data.importer.ParsedEntry
import com.balsam.timetable.data.model.DAY_LABELS
import com.balsam.timetable.data.model.WeekLogic
import com.balsam.timetable.data.model.WeeksCodec
import com.balsam.timetable.ui.components.DayDropdown
import com.balsam.timetable.ui.components.SlotDropdown
import com.balsam.timetable.ui.components.WeeksPicker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
fun ImportScreen(
    freshSemester: Boolean = false,
    onBack: () -> Unit,
    onManualAdd: () -> Unit,
    onOpenWebImport: () -> Unit = {},
    vm: ImportViewModel = viewModel(),
    /** 教务网导入等外部来源经导航 SavedStateHandle 一次性传入的解析结果（v1.6 起） */
    consumeHandoff: () -> Unit = {},
    handoff: List<com.balsam.timetable.data.importer.ParsedEntry>? = null,
) {
    val state by vm.ui.collectAsStateWithLifecycle()


    LaunchedEffect(freshSemester, handoff) {
        vm.bindSemester(freshSemester)
        handoff?.let {
            vm.loadExternal(it)
            consumeHandoff()
        }
    }

    Scaffold(
        topBar = {
            ScrollGlassTopBar {
                TopAppBar(
                    title = { Text("导入课表") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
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
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .scrollPageSafeArea(padding)
                .fadingScroll(rememberScrollState())
                .padding(top = padding.calculateTopPadding())
                .padding(bottom = LocalDockSpace.current)
                .padding(horizontal = 16.dp),
        ) {
            if (state.importResult != null) {
                val r = state.importResult
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("✅ 已导入 ${r?.importedCourses ?: 0} 门课程", fontWeight = FontWeight.SemiBold)
                        if ((r?.skippedDuplicates ?: 0) > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "↺ 跳过 ${r?.skippedDuplicates} 条与现有课程完全重复的条目",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        r?.invalid?.let { invalid ->
                            if (invalid.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "⚠ ${invalid.size} 条无效已忽略（" +
                                        invalid.groupingBy { it.reason }.eachCount()
                                            .entries.joinToString("、") { (reason, n) -> "$reason $n 条" } +
                                        "），请检查原始文件后手动补充",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "如果学期开学日期不正确，请到「学期管理」中修改，否则周次和提醒会错位。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { vm.reset(); onBack() }) { Text("完成") }
                    }
                }
                Spacer(Modifier.height(24.dp))
                return@Column
            }

            ImportSources(state, vm, onManualAdd, onOpenWebImport)
            if (state.busy) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.height(20.dp))
                    Spacer(Modifier.padding(start = 12.dp))
                    Text("正在解析 / 识别中…")
                }
            }
            state.error?.let {
                Spacer(Modifier.height(10.dp))
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            ImportPreview(state, vm, freshSemester)
            state.pendingNewSemester?.let { draft ->
                NewSemesterDialog(
                    draft = draft,
                    onDismiss = { vm.dismissNewSemester() },
                    onConfirm = { vm.confirmNewSemesterAndImport(it) },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 首次导入没有学期时：先核对学期信息再建（开学日期决定周次与提醒，不能静默拍脑袋） */
@Composable
private fun NewSemesterDialog(
    draft: ImportViewModel.SemesterDraft,
    onDismiss: () -> Unit,
    onConfirm: (ImportViewModel.SemesterDraft) -> Unit,
) {
    var name by remember { mutableStateOf(draft.name) }
    var startDate by remember { mutableStateOf(draft.startDate) }
    var totalWeeks by remember { mutableStateOf(draft.totalWeeks.toString()) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("先建个学期") },
        // 内容加滚动：AlertDialog 高度有上限，大字体下整块表单会被裁掉底部
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "还没有学期，课程需要归属到某个学期。开学日期决定「今天是第几周」，请核对：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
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
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && totalWeeks.toIntOrNull()?.let { it in 1..40 } == true,
                onClick = { onConfirm(ImportViewModel.SemesterDraft(name.trim(), startDate, totalWeeks.toIntOrNull() ?: 20)) },
            ) { Text("创建并导入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showDatePicker) {
        val initial = runCatching { WeekLogic.parseDate(startDate) }.getOrDefault(java.time.LocalDate.now())
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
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
private fun SourceCard(
    icon: @Composable () -> Unit,
    title: String,
    desc: String,
    onClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.padding(start = 12.dp))
            // weight(1f)：描述文案较长，大字体下不约束宽度会单行溢出卡片
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: ParsedEntry,
    reason: String?,
    conflicts: List<String>?,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(enabled = reason == null, checked = entry.include, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(entry.name.ifBlank { "（未命名课程）" }, fontWeight = FontWeight.SemiBold)
            Text(
                buildString {
                    append(DAY_LABELS.getOrElse(entry.dayOfWeek - 1) { "周?" })
                    if (entry.startSlot <= 0) append(" 待补节次") else append(" 第${entry.startSlot}-${entry.endSlot}节")
                    append(" · " + (WeeksCodec.label(entry.weeks, 0) ?: "全学期"))
                    if (entry.location.isNotBlank()) append(" · ${entry.location}")
                    if (entry.teacher.isNotBlank()) append(" · ${entry.teacher}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            entry.alternateName?.let { alternate ->
                val tip = if (alternate.isBlank()) "课名未能复核" else "课名也可能是「$alternate」"
                Text("$tip，请核对", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
            }
            reason?.let {
                Text(
                    "⚠ $it，已默认不勾选；点击修正后可勾选",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (conflicts != null && reason == null) {
                Text(
                    "⊗ 与 ${conflicts.joinToString("、")} 时间冲突",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}

@Composable
private fun EntryEditDialog(
    entry: ParsedEntry,
    totalWeeks: Int,
    slotCount: Int,
    onDismiss: () -> Unit,
    onSave: (ParsedEntry) -> Unit,
) {
    var name by remember { mutableStateOf(entry.name) }
    var teacher by remember { mutableStateOf(entry.teacher) }
    var location by remember { mutableStateOf(entry.location) }
    var day by remember { mutableStateOf(entry.dayOfWeek) }
    var startSlot by remember { mutableStateOf(entry.startSlot) }
    var endSlot by remember { mutableStateOf(entry.endSlot) }
    var weeks by remember { mutableStateOf(entry.weeks) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑记录") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (entry.original.isNotBlank()) Text("原文 · " + entry.original, style = MaterialTheme.typography.bodySmall)
                entry.alternateName?.takeIf { it.isNotBlank() }?.let { alternate ->
                    TextButton(onClick = { name = alternate }) { Text("采用复核结果 · $alternate") }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("课程") }, singleLine = true)
                OutlinedTextField(value = teacher, onValueChange = { teacher = it }, label = { Text("教师") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("地点") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                DayDropdown(day) { d -> day = d }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.padding(start = 6.dp))
                    SlotDropdown(startSlot, slotCount) { v -> startSlot = v; if (endSlot < v) endSlot = v }
                    Text("~")
                    SlotDropdown(endSlot, slotCount) { v -> endSlot = v; if (startSlot > v) startSlot = v }
                }
                Spacer(Modifier.height(6.dp))
                // 周数用目标学期的真实值；入库时仍会按学期总周数兜底收敛
                WeeksPicker(selected = weeks, totalWeeks = totalWeeks, onChange = { weeks = it })
            }
        },
        confirmButton = {
            val edited = entry.copy(
                name = name.trim(), teacher = teacher.trim(), location = location.trim(), alternateName = null,
                dayOfWeek = day, startSlot = startSlot, endSlot = endSlot,
                weeks = weeks, implicitWeeks = entry.implicitWeeks && weeks == entry.weeks,
            )
            Button(enabled = weeks.isNotEmpty() && ImportPlanner.validate(edited, totalWeeks) == null,
                onClick = { onSave(edited) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ImportSources(
    state: ImportViewModel.UiState,
    vm: ImportViewModel,
    onManualAdd: () -> Unit,
    onOpenWebImport: () -> Unit,
) {
    if (state.busy) return
    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { vm.parseFileFromUri(it) } }
    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { vm.parseImage(it) } }

    var mapping by remember { mutableStateOf(false) }
    if (state.entries.isEmpty() && state.pdf == null && state.mapping == null && state.tables.isEmpty()) {
        Templates()
        Text(
            "选择导入方式。所有解析结果都会先进入预览，确认无误后才写入课表。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        SourceCard(
            icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
            title = "表格与 PDF",
            desc = "XLSX、CSV、TSV 或多页 PDF，可直接使用教务表格",
            onClick = {
                pickFile.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/pdf", "text/tab-separated-values", "application/vnd.ms-excel",
                        "text/csv", "text/comma-separated-values", "text/plain",
                        "application/json", "application/octet-stream",
                    )
                )
            },
        )
        SourceCard(
            icon = { Icon(Icons.Default.DateRange, null) },
            title = "JSON 备份文件",
            desc = "本应用导出的备份，或按示例 JSON 格式准备",
            onClick = { pickFile.launch(arrayOf("application/json", "application/octet-stream")) },
        )
        SourceCard(
            icon = { Icon(Icons.Default.Search, null) },
            title = "课表截图识别",
            desc = "周课表、选课记录或照片 · PNG、JPG、WebP、设备支持的 HEIC",
            onClick = {
                pickImage.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
        )
        SourceCard(
            icon = { Icon(Icons.Default.Add, null) },
            title = "手动添加",
            desc = "逐门添加课程",
            onClick = onManualAdd,
        )
        SourceCard(
            icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
            title = "教务网导入（需联网）",
            desc = "登录教务网后一键解析选课结果页面",
            onClick = onOpenWebImport,
        )

    } else {
        Row {
            TextButton(onClick = { vm.reset() }) { Text("重选来源") }
            if (state.mapping != null) TextButton(onClick = { mapping = true }) { Text("手动对应列") }
        }
        state.pdf?.let { PageSelection(it, vm) }
        if (state.tables.isNotEmpty()) {
            DropdownPicker("选择工作表", state.tables.map { it.name }) { vm.selectSheet(state.tables[it]) }
        }
        if (mapping) state.mapping?.let { ColumnMapping(it, vm) { mapping = false } }
    }

}

@Composable
private fun ImportPreview(state: ImportViewModel.UiState, vm: ImportViewModel, freshSemester: Boolean) {
    if (state.entries.isNotEmpty() && !state.busy) {
        Spacer(Modifier.height(14.dp))
        Text(
            buildString {
                append(state.sourceLabel)
                append(" · 共 ${state.entries.size} 条记录，点击可修改")
            },
            fontWeight = FontWeight.SemiBold,
        )
        // JSON 备份带学期元数据：让用户在预览阶段就知道会合并到哪个学期（同名同起始日合并，否则新建）
        Text("目标学期 · " + state.targetName, color = MaterialTheme.colorScheme.primary)
        state.jsonDoc?.takeUnless { freshSemester }?.let { doc ->
            Spacer(Modifier.height(4.dp))
            Text(
                "内嵌学期：${doc.semester.name} · 开学 ${doc.semester.startDate} · ${doc.semester.totalWeeks} 周",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        var editingIndex by remember { mutableStateOf<Int?>(null) }
        TextButton(onClick = { editingIndex = state.entries.size }, enabled = !state.busy) { Text("＋ 补录课程") }
        val reasons = remember(state.entries, state.totalWeeks) {
            state.entries.map { ImportPlanner.validate(it, state.totalWeeks) }
        }
        // 条目间时间冲突：仅提示不拦导入（勾选变化会实时重算）
        val conflicts = remember(state.entries, state.totalWeeks) {
            ImportPlanner.conflictsAmong(state.entries, state.totalWeeks)
        }
        // 一键修复全超界条目：平移进学期内（保持区间形状），修复后红字自动消失
        if (vm.hasOutOfRangeWeeks()) {
            TextButton(onClick = { vm.fixOutOfRangeWeeks() }) {
                Text("一键平移超出学期总周数的周次")
            }
        }
        if (conflicts.isNotEmpty()) {
            Text(
                "⚠ 有 ${conflicts.size} 条记录与其他所选课程时间冲突（同一天且节次、周次重叠），请确认是否真的要同时保留：",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        state.entries.forEachIndexed { i, e ->
            EntryRow(
                entry = e,
                reason = reasons[i],
                conflicts = conflicts[i],
                onToggle = { vm.toggleInclude(i) },
                onEdit = { editingIndex = i },
            )
        }
        Spacer(Modifier.height(10.dp))
        val selected = state.entries.count { it.include }
        Button(
            onClick = { vm.confirmImport() },
            enabled = selected > 0 && !state.busy,
            // heightIn 而非固定 height：大字体下按钮文案折两行不被裁切
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text("导入所选 $selected 门课程")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "同名同教师的记录会合并为一门课；导入不会清空已有课程。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        editingIndex?.let { idx ->
            EntryEditDialog(
                entry = state.entries.getOrNull(idx) ?: ParsedEntry(
                    name = "", dayOfWeek = 0, startSlot = 0, endSlot = 0,
                    weeks = (1..state.totalWeeks).toSet(), implicitWeeks = true,
                ),
                totalWeeks = state.totalWeeks,
                slotCount = state.slotCount,
                onDismiss = { editingIndex = null },
                onSave = {
                    if (idx == state.entries.size) vm.appendEntry(it) else vm.updateEntry(idx, it)
                    editingIndex = null
                },
            )
        }
    }
}
