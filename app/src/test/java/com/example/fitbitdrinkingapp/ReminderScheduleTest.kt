package com.example.fitbitdrinkingapp

import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderScheduleTest {
    private val daytime = ReminderSchedule()
    private val overnight = ReminderSchedule(start = LocalTime.of(22, 0), end = LocalTime.of(6, 0))

    @Test
    fun nextReminderUsesTheStartOfTheWindowAndExcludesTheEnd() {
        assertNext(daytime, "2026-11-30T07:59Z", "2026-11-30T08:00Z")
        assertNext(daytime, "2026-11-30T08:01Z", "2026-11-30T09:00Z")
        assertNext(daytime, "2026-11-30T21:00Z", "2026-12-01T08:00Z")
        assertNext(daytime.copy(intervalMinutes = 90), "2026-11-30T08:00Z", "2026-11-30T09:30Z")
    }

    @Test
    fun overnightScheduleKeepsThePreviousDaysWindowAfterMidnight() {
        assertNext(overnight, "2026-12-01T00:01Z", "2026-12-01T01:00Z")
        assertNext(overnight, "2026-12-01T05:00Z", "2026-12-01T22:00Z")
    }

    @Test
    fun delayedRemindersDeliverOnlyDuringTheirOriginalWindow() {
        val due = ZonedDateTime.parse("2026-11-30T23:00Z").toInstant()
        assertFalse(overnight.canDeliver(due, ZonedDateTime.parse("2026-11-30T22:59Z")))
        assertTrue(overnight.canDeliver(due, ZonedDateTime.parse("2026-12-01T00:05Z")))
        assertFalse(overnight.canDeliver(due, ZonedDateTime.parse("2026-12-01T06:00Z")))
        assertFalse(overnight.canDeliver(due, ZonedDateTime.parse("2026-12-01T22:05Z")))
    }

    @Test
    fun clockChangesPreserveTheDailyWindow() {
        val early = ReminderSchedule(start = LocalTime.of(1, 0), end = LocalTime.of(4, 0))
        assertNext(
            early,
            "2026-03-29T01:01+01:00[Europe/Warsaw]",
            "2026-03-29T03:00+02:00[Europe/Warsaw]"
        )
        assertNext(
            early,
            "2026-03-29T03:01+02:00[Europe/Warsaw]",
            "2026-03-30T01:00+02:00[Europe/Warsaw]"
        )
    }

    private fun assertNext(schedule: ReminderSchedule, now: String, expected: String) {
        assertEquals(
            ZonedDateTime.parse(expected).toInstant(),
            schedule.nextAfter(ZonedDateTime.parse(now))
        )
    }
}
