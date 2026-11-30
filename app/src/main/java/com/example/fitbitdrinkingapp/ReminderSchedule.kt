package com.example.fitbitdrinkingapp

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

internal val reminderIntervals = listOf(30, 60, 90, 120)

internal data class ReminderSchedule(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
    val start: LocalTime = LocalTime.of(8, 0),
    val end: LocalTime = LocalTime.of(22, 0)
) {
    init {
        require(intervalMinutes in reminderIntervals)
        require(start != end)
    }

    fun nextAfter(now: ZonedDateTime): Instant {
        val instant = now.toInstant()
        return generateSequence(now.toLocalDate().minusDays(1)) { it.plusDays(1) }
            .firstNotNullOf { date ->
                val (startAt, endAt) = window(date, now.zone)
                val elapsedMinutes = Duration.between(startAt, instant).toMinutes()
                val next = if (instant < startAt) {
                    startAt
                } else {
                    val intervals = elapsedMinutes / intervalMinutes + 1
                    startAt.plusSeconds(intervals * intervalMinutes * 60)
                }
                next.takeIf { it < endAt }
            }
    }

    fun canDeliver(due: Instant, now: ZonedDateTime): Boolean {
        val delivery = now.toInstant()
        if (delivery < due) return false

        val dueDate = due.atZone(now.zone).toLocalDate()
        return listOf(dueDate.minusDays(1), dueDate).any { date ->
            val (startAt, endAt) = window(date, now.zone)
            due >= startAt && delivery < endAt
        }
    }

    private fun window(date: LocalDate, zone: ZoneId): Pair<Instant, Instant> {
        val endDate = if (end < start) date.plusDays(1) else date
        return date.atTime(start).atZone(zone).toInstant() to
            endDate.atTime(end).atZone(zone).toInstant()
    }
}
