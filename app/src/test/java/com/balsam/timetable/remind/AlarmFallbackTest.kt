package com.balsam.timetable.remind

import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmFallbackTest {
    @Test
    fun 精确可用时只安排精确闹钟() {
        val calls = mutableListOf<String>()
        scheduleWithFallback(true, { calls.add("精确") }, { calls.add("降级") })
        assertEquals(listOf("精确"), calls)
    }

    @Test
    fun 精确权限不可用时直接降级() {
        val calls = mutableListOf<String>()
        scheduleWithFallback(false, { calls.add("精确") }, { calls.add("降级") })
        assertEquals(listOf("降级"), calls)
    }

    @Test
    fun 精确调用被系统拒绝时再降级() {
        val calls = mutableListOf<String>()
        scheduleWithFallback(
            true,
            {
                calls.add("精确")
                throw SecurityException()
            },
            { calls.add("降级") },
        )
        assertEquals(listOf("精确", "降级"), calls)
    }
}
