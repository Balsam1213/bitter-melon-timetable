package com.balsam.timetable.remind

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ResumeGateTest {
    private val gate = ResumeGate()
    private val start = ScheduleStamp(1000L, Instant.parse("2026-01-01T23:59:59.900Z"), ZoneId.of("UTC"), true, true)
    private var calls = 0

    @Test
    fun coldStartAndFiveResumesShareOneScheduleButForcedChangesAlwaysRun() {
        repeat(6) { gate.run(start, true) { calls++ } }
        assertEquals(1, calls)
        repeat(2) { gate.run(start, false) { calls++ } }
        assertEquals(3, calls)
    }

    @Test
    fun failedForcedScheduleInvalidatesEarlierSuccess() {
        gate.run(start, true) { calls++ }
        runCatching { gate.run(start, false) { error("failed") } }
        gate.run(start, true) { calls++ }
        assertEquals(2, calls)
    }

    @Test
    fun changesBypassFiveMinuteWindow() {
        val baseline = start.copy(wall = Instant.parse("2026-01-01T12:00:00Z"))
        for (next in listOf(
            baseline.copy(exact = false), baseline.copy(notifications = false),
            baseline.copy(zone = ZoneId.of("Asia/Shanghai")),
            baseline.copy(wall = baseline.wall.minusSeconds(10)),
            baseline.copy(wall = baseline.wall.plusSeconds(10)),
            baseline.copy(elapsed = 301000, wall = baseline.wall.plusSeconds(300)),
        )) {
            gate.run(baseline, false) { calls++ }
            gate.run(next, true) { calls++ }
        }
        gate.run(start, false) { calls++ }
        gate.run(start.copy(wall = start.wall.plusMillis(120), elapsed = 1120), true) { calls++ }
        assertEquals(14, calls)
    }
}
