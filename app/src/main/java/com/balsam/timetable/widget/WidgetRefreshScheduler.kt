package com.balsam.timetable.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.balsam.timetable.remind.scheduleWithFallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 「下一节课」小组件的定点翻面：在「当前课结束 / 下一节开课」时刻触发一次 updateAll。
 * 需求码用独立区间（1001），与 ReminderScheduler 的 0..49 互不干扰；
 * 每次小组件重建数据后自动排下一个翻面时刻（自续链），重启后由 BootReceiver 的
 * Widgets.updateAll 兜底重排（alarm 丢失后 30 分钟系统兜底 + 回前台刷新补位）。
 */
object WidgetRefreshScheduler {

    private const val REQUEST_CODE = 1001

    /** 没有下一次翻面或最后一个组件已移除时，清掉上一次排下的闹钟。 */
    fun schedule(context: Context, instant: LocalDateTime?) {
        val triggerAt = instant?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, WidgetRefreshReceiver::class.java)
        if (triggerAt == null || triggerAt <= System.currentTimeMillis()) {
            PendingIntent.getBroadcast(
                context, REQUEST_CODE, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )?.let { am.cancel(it) }
            return
        }
        val pi = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        scheduleWithFallback(
            canExact,
            exact = { am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, pi), pi) },
            fallback = { am.cancel(pi) },
        )
    }
}

/** 闹钟触发后统一刷新，按同一份课表续排。 */
class WidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                com.balsam.timetable.Graph.refreshWidgets()
            } finally {
                pending.finish()
            }
        }
    }
}
