package com.balsam.timetable.remind

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

internal data class ScheduleStamp(
    val elapsed: Long,
    val wall: Instant,
    val zone: ZoneId,
    val exact: Boolean,
    val notifications: Boolean,
) {
    fun stillValid(now: ScheduleStamp): Boolean {
        val age = now.elapsed - elapsed
        // 用单调时钟识别用户校时，允许两次时钟采样间的微小偏差。
        return age in 0L until 300_000L &&
            abs(now.wall.toEpochMilli() - wall.toEpochMilli() - age) < 1_000L &&
            zone == now.zone && wall.atZone(zone).toLocalDate() == now.wall.atZone(zone).toLocalDate() &&
            exact == now.exact && notifications == now.notifications
    }
}

/** 仅在调度锁内使用。先清掉旧记录，避免取消旧闹钟后出错却仍命中上一次成功。 */
internal class ResumeGate {
    private var lastSuccess: ScheduleStamp? = null

    inline fun run(now: ScheduleStamp, ifNeeded: Boolean, schedule: () -> Unit) {
        if (ifNeeded && lastSuccess?.stillValid(now) == true) return
        lastSuccess = null
        schedule()
        lastSuccess = now
    }
}
