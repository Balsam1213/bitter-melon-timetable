package com.balsam.timetable.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TopAppBarDefaults
import com.balsam.timetable.ui.scrollPageSafeArea
import com.balsam.timetable.ui.ScrollGlassTopBar
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.balsam.timetable.ui.fadingScroll
import com.balsam.timetable.ui.LocalDockSpace
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.data.model.Appearance
import com.balsam.timetable.data.model.TextScale
import com.balsam.timetable.ui.components.UpdateFoundDialog
import com.balsam.timetable.ui.theme.primarySwatchOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
@Suppress("LongMethod")
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenHolidays: () -> Unit,
    onOpenRestore: () -> Unit = {},
) {
    val vm: SettingsViewModel = viewModel()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val backupUi by vm.backupUi.collectAsStateWithLifecycle()

    // 手动检查更新的结果（已是最新/失败）只在本页有意义：离开即重置，避免返回时残留旧文案
    DisposableEffect(Unit) {
        onDispose { vm.resetUpdateCheck() }
    }

    var notifGranted by remember { mutableStateOf(vm.hasNotificationPermission()) }
    var exactAlarmsGranted by remember { mutableStateOf(vm.canScheduleExactAlarms()) }
    var exportError by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { notifGranted = vm.hasNotificationPermission() }
    val exactLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { exactAlarmsGranted = vm.canScheduleExactAlarms() }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let {
            scope.launch { exportError = vm.exportToUri(it) }
        }
    }

    Scaffold(
        topBar = {
            ScrollGlassTopBar {
                TopAppBar(
                    title = { Text("设置") },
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
            SectionCard("课前提醒") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("开启课前提醒", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = settings?.reminderEnabled ?: true,
                        onCheckedChange = { vm.setReminderEnabled(it) },
                    )
                }
                Text("提前", style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = (settings?.leadMinutes ?: 15).toFloat(),
                        onValueChange = { vm.setLeadMinutes(it.toInt()) },
                        valueRange = 0f..120f,
                        steps = 23,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${settings?.leadMinutes ?: 15} 分钟", modifier = Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.height(6.dp))
                if (!notifGranted) {
                    Text(
                        "未授予通知权限，收不到提醒通知。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = { notifLauncher.launch(vm.notificationSettingsIntent()) }) {
                        Text("去开启通知权限")
                    }
                }
                if (!exactAlarmsGranted) {
                    Text(
                        "未授予精确闹钟权限，提醒可能延迟。开启权限可恢复准时提醒。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = { exactLauncher.launch(vm.requestExactAlarmIntent()) }) {
                        Text("去开启精确闹钟")
                    }
                }
                LaunchedEffect(Unit) {
                    notifGranted = vm.hasNotificationPermission()
                    exactAlarmsGranted = vm.canScheduleExactAlarms()
                }
            }

            HolidaySection(vm, settings?.holidaySkipEnabled ?: true, onOpenCalendar = onOpenHolidays)

            SectionCard("显示") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("显示周末", fontWeight = FontWeight.SemiBold)
                        Text(
                            "关闭后周课表只显示周一到周五",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings?.showWeekend ?: true,
                        onCheckedChange = { vm.setShowWeekend(it) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("课表字号", fontWeight = FontWeight.SemiBold)
                // FlowRow 而非 Row：系统大字体下 chips 总宽超出屏幕时整颗换行，
                // 不然最后一个 chip 的文字会被挤成竖排
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextScale.entries.forEach { ts ->
                        FilterChip(
                            selected = settings?.textScale == ts,
                            onClick = { vm.setTextScale(ts) },
                            label = { Text(ts.label) },
                        )
                    }
                }
                Text(
                    "和系统字体缩放叠加生效，调大后每格能放下的文字会变少",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("紧凑课表", fontWeight = FontWeight.SemiBold)
                        Text(
                            "压缩行高和留白，一屏看到更多节次",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings?.compactGrid ?: false,
                        onCheckedChange = { vm.setCompactGrid(it) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                AppearancePicker(settings?.appearance, vm::setAppearance)
                Spacer(Modifier.height(10.dp))
                Text("强调配色", fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ColorTheme.entries.forEach { t ->
                        FilterChip(
                            selected = settings?.colorTheme == t,
                            onClick = { vm.setColorTheme(t) },
                            label = { Text(t.label) },
                            leadingIcon = {
                                Box(
                                    Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(primarySwatchOf(t)),
                                )
                            },
                        )
                    }
                }
            }

            SectionCard("数据") {
                TextButton(onClick = onOpenImport) { Text("导入课表（表格、备份、图片、PDF）") }
                TextButton(onClick = onOpenRestore) { Text("从备份恢复（自动备份 / JSON 文件）") }
                TextButton(onClick = { exportLauncher.launch("课程表备份.json") }) {
                    Text("导出当前学期为 JSON")
                }
                exportError?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自动备份", fontWeight = FontWeight.SemiBold)
                        Text(
                            "每天把当前学期存一份到「文档 / 苦瓜课表」，只保留最近 ${com.balsam.timetable.data.backup.AutoBackup.KEEP_COUNT} 份，全程本机不联网",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings?.autoBackupEnabled ?: true,
                        onCheckedChange = { vm.setAutoBackupEnabled(it) },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.backupNow() }) { Text("立即备份") }
                    // weight(1f)：失败文案长，大字体下不约束宽度会被单行裁切
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.End,
                    ) {
                        when (val b = backupUi) {
                            is SettingsViewModel.BackupUiState.Never -> Text(
                                "尚未备份过",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            is SettingsViewModel.BackupUiState.Done -> Text(
                                "上次备份：${com.balsam.timetable.data.backup.AutoBackup.describeTime(b.timeMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            is SettingsViewModel.BackupUiState.Failed -> Text(
                                "上次备份失败（${com.balsam.timetable.data.backup.AutoBackup.describeTime(b.timeMillis)}），" +
                                    "请检查存储空间；也可改用「导出当前学期为 JSON」",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                Text(
                    "所有数据只保存在本机，不上传任何服务器。导出的 JSON 可用于换机迁移或再导入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard("关于") {
                Text("苦瓜课表 v${com.balsam.timetable.BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
                Text(
                    "本地优先 · 无需登录 · 数据本地存储",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val updateCheck by vm.updateCheck.collectAsStateWithLifecycle()
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自动检查更新", fontWeight = FontWeight.SemiBold)
                        Text(
                            "默认关闭。开启后启动时每天最多联网检查一次新版本" +
                                "（匿名请求 GitHub Releases，不发送任何数据）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings?.updateAutoCheck ?: false,
                        onCheckedChange = { vm.setUpdateAutoCheck(it) },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { vm.checkForUpdate() },
                        enabled = updateCheck != SettingsViewModel.UpdateCheckState.Checking,
                    ) {
                        Text(if (updateCheck == SettingsViewModel.UpdateCheckState.Checking) "正在检查…" else "检查更新")
                    }
                    when (updateCheck) {
                        SettingsViewModel.UpdateCheckState.UpToDate -> Text(
                            "已是最新版本",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SettingsViewModel.UpdateCheckState.Failed -> Text(
                            "检查失败，请稍后再试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        else -> {}
                    }
                }
                (updateCheck as? SettingsViewModel.UpdateCheckState.Found)?.let { foundState ->
                    UpdateFoundDialog(
                        found = foundState.found,
                        onIgnore = { vm.ignoreUpdate() },
                        onDismiss = { vm.dismissUpdateDialog() },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearancePicker(selected: Appearance?, onSelect: (Appearance) -> Unit) {
    Text("外观模式", fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Appearance.entries.forEach { mode ->
            FilterChip(selected = (selected ?: Appearance.SYSTEM) == mode,
                onClick = { onSelect(mode) }, label = { Text(mode.label) })
        }
    }
}

@Composable
private fun HolidaySection(vm: SettingsViewModel, enabled: Boolean, onOpenCalendar: () -> Unit) {
    val cal by vm.holidayCalendar.collectAsStateWithLifecycle()

    SectionCard("节假日") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("节假日不提醒", fontWeight = FontWeight.SemiBold)
                Text(
                    "法定放假日当天不发课前提醒；调休上班日按你设置的周几的课表提醒。列表按国务院安排预置，联网时自动同步（手动改动不会被覆盖）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = { vm.setHolidaySkipEnabled(it) })
        }
        TextButton(onClick = onOpenCalendar) {
            Text("日历管理（放假 ${cal.offDays.size} 天 · 调休 ${cal.makeupDays.size} 天）")
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}
