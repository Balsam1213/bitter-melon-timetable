@file:Suppress("TooManyFunctions")

package com.balsam.timetable.ui.settings

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.balsam.timetable.BuildConfig
import com.balsam.timetable.Graph
import com.balsam.timetable.data.model.AppSettings
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.data.model.Appearance
import com.balsam.timetable.data.model.HolidayCalendar
import com.balsam.timetable.data.model.TextScale
import com.balsam.timetable.data.repo.DEFAULT_HOLIDAYS
import com.balsam.timetable.data.repo.DEFAULT_MAKEUP_DAYS
import com.balsam.timetable.data.update.UpdateChecker
import com.balsam.timetable.data.update.UpdateFound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel : ViewModel() {
    private val settingsRepo = Graph.settingsRepository
    private val repo = Graph.repository

    val settings: StateFlow<AppSettings?> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // 提醒相关设置变更后立即重排闹钟，否则要等下次数据变更/重启才生效
    fun setReminderEnabled(v: Boolean) = viewModelScope.launch {
        settingsRepo.setReminderEnabled(v)
        Graph.refreshReminders()
    }

    fun setLeadMinutes(v: Int) = viewModelScope.launch {
        settingsRepo.setLeadMinutes(v.coerceIn(0, 120))
        Graph.refreshReminders()
    }

    fun setShowWeekend(v: Boolean) = viewModelScope.launch {
        settingsRepo.setShowWeekend(v)
        Graph.refreshWidgets()
    }

    fun setTextScale(v: TextScale) = viewModelScope.launch { settingsRepo.setTextScale(v) }

    fun setCompactGrid(v: Boolean) = viewModelScope.launch { settingsRepo.setCompactGrid(v) }

    fun setAppearance(v: Appearance) = viewModelScope.launch {
        settingsRepo.setAppearance(v)
        Graph.refreshWidgets()
    }

    fun setColorTheme(v: ColorTheme) = viewModelScope.launch {
        settingsRepo.setColorTheme(v)
        Graph.refreshWidgets()
    }

    /** 自动备份开关：开 → 保证已排期；关 → 取消周期任务 */
    fun setAutoBackupEnabled(v: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoBackupEnabled(v)
        if (v) {
            com.balsam.timetable.data.backup.AutoBackup.ensureScheduled(Graph.appContext)
        } else {
            com.balsam.timetable.data.backup.AutoBackup.cancel(Graph.appContext)
        }
    }

    /** 立即备份（异步执行，结果见 backupUi 变化） */
    fun backupNow() = com.balsam.timetable.data.backup.AutoBackup.runNow(Graph.appContext)

    /** 备份状态（数据区块展示）。旧版本只记成功时间，没有 ok 标记时视为成功，避免老用户误报红字 */
    sealed interface BackupUiState {
        data object Never : BackupUiState
        data class Done(val timeMillis: Long) : BackupUiState
        data class Failed(val timeMillis: Long) : BackupUiState
    }

    val backupUi: StateFlow<BackupUiState> = kotlinx.coroutines.flow.combine(
        settingsRepo.lastBackupTime,
        settingsRepo.lastBackupOk,
    ) { time, ok ->
        when {
            time == null -> BackupUiState.Never
            ok == false -> BackupUiState.Failed(time)
            else -> BackupUiState.Done(time)
        }
    }.stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), BackupUiState.Never)

    // 日历管理页（节假日/调休的增删、同步）在 ui/holidays，有自己的 ViewModel
    val holidayCalendar: StateFlow<HolidayCalendar> = settingsRepo.holidayCalendar
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            HolidayCalendar(offDays = DEFAULT_HOLIDAYS, makeupDays = DEFAULT_MAKEUP_DAYS),
        )

    fun setHolidaySkipEnabled(v: Boolean) = viewModelScope.launch {
        settingsRepo.setHolidaySkipEnabled(v)
        Graph.refreshReminders()
    }

    /** 通知可达性：33+ 查运行时权限，再以系统通知总开关兜底（渠道被关等场景） */
    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            Graph.appContext.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return androidx.core.app.NotificationManagerCompat.from(Graph.appContext).areNotificationsEnabled()
    }

    /** 精确闹钟是否可用（31+ 用户可撤销；低版本恒可用）。false 时提醒降级、可能延迟 */
    fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = Graph.appContext.getSystemService(android.content.Context.ALARM_SERVICE) as? AlarmManager
        return am?.canScheduleExactAlarms() ?: true
    }

    // ACTION 常量编译期内联，低版本引用安全；该 Intent 只会在 31+ 的精确闹钟引导里使用
    @android.annotation.SuppressLint("InlinedApi")
    fun requestExactAlarmIntent(): Intent =
        Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            "package:${Graph.appContext.packageName}".toUri(),
        )

    fun notificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, Graph.appContext.packageName)

    /** 导出当前学期 JSON；返回错误信息（成功返回 null） */
    suspend fun exportToUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val semester = repo.currentSemesterOnce() ?: return@withContext "没有当前学期"
            val doc = repo.exportDoc(semester.id) ?: return@withContext "导出失败"
            val json = kotlinx.serialization.json.Json {
                prettyPrint = true
                ignoreUnknownKeys = true
                encodeDefaults = true
            }.encodeToString(
                com.balsam.timetable.data.importer.ExportDoc.serializer(), doc,
            )
            Graph.appContext.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(json.toByteArray(Charsets.UTF_8))
            } ?: return@withContext "无法写入所选文件"
            null
        } catch (e: Exception) {
            "导出失败：${e.message}"
        }
    }

    // ---------------- 检查更新 ----------------

    /** 手动检查更新的状态；与启动检查共用 UpdateFoundDialog */
    sealed interface UpdateCheckState {
        data object Idle : UpdateCheckState
        data object Checking : UpdateCheckState
        data object UpToDate : UpdateCheckState
        data class Found(val found: UpdateFound) : UpdateCheckState
        data object Failed : UpdateCheckState
    }

    private val _updateCheck = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateCheck: StateFlow<UpdateCheckState> = _updateCheck.asStateFlow()

    fun setUpdateAutoCheck(v: Boolean) = viewModelScope.launch {
        settingsRepo.setUpdateAutoCheck(v)
    }

    /** 手动检查：不受「忽略此版本」影响，失败给出温和提示（启动自动检查才是静默） */
    fun checkForUpdate() {
        if (_updateCheck.value == UpdateCheckState.Checking) return
        _updateCheck.value = UpdateCheckState.Checking
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                UpdateChecker.fetchLatest(Build.SUPPORTED_ABIS.toList())
            }
            _updateCheck.value = when {
                found == null -> UpdateCheckState.Failed
                !UpdateChecker.isUpdateAvailable(BuildConfig.VERSION_NAME, found.tagName) ->
                    UpdateCheckState.UpToDate
                else -> UpdateCheckState.Found(found)
            }
        }
    }

    fun dismissUpdateDialog() {
        _updateCheck.value = UpdateCheckState.Idle
    }

    /** 离开设置页时重置手动检查结果（已是最新/失败文案只在本次进页有意义） */
    fun resetUpdateCheck() {
        _updateCheck.value = UpdateCheckState.Idle
    }

    /** 忽略此版本：记录 tag（此后自动检查不再弹该版），手动检查不受影响 */
    fun ignoreUpdate() {
        val found = (_updateCheck.value as? UpdateCheckState.Found)?.found ?: return
        _updateCheck.value = UpdateCheckState.Idle
        viewModelScope.launch { settingsRepo.setUpdateIgnored(found.tagName) }
    }
}
