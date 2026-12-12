package com.balsam.timetable.remind

internal inline fun scheduleWithFallback(canScheduleExact: Boolean, exact: () -> Unit, fallback: () -> Unit) {
    if (canScheduleExact) {
        try {
            exact()
            return
        } catch (_: SecurityException) {
            // 权限可能在检查之后、提交闹钟之前变化。
        }
    }
    fallback()
}
