package com.example.fitbitdrinkingapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.work.Operation
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

internal class ReminderScheduler(private val context: Context) {
    val preferences: SharedPreferences =
        context.getSharedPreferences("water_reminders", Context.MODE_PRIVATE)

    val schedule: ReminderSchedule
        get() {
            val defaults = ReminderSchedule()
            return ReminderSchedule(
                enabled = preferences.getBoolean("enabled", defaults.enabled),
                intervalMinutes = preferences.getInt("interval", defaults.intervalMinutes),
                start = readTime("start", defaults.start),
                end = readTime("end", defaults.end)
            )
        }

    val nextReminder: Instant?
        get() = preferences.getLong(EXTRA_DUE, 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    val revision: Long
        get() = preferences.getLong("schedule_revision", 0L)

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun update(schedule: ReminderSchedule) {
        preferences.edit()
            .putBoolean("enabled", schedule.enabled)
            .putInt("interval", schedule.intervalMinutes)
            .putInt("start", schedule.start.toSecondOfDay())
            .putInt("end", schedule.end.toSecondOfDay())
            .putLong("schedule_revision", revision + 1)
            .apply()
        reschedule()
    }

    fun restoreIfNeeded() {
        if (schedule.enabled && (nextReminder == null || pendingAlarm() == null)) {
            reschedule()
        }
    }

    fun onSystemScheduleChange() {
        preferences.edit().putLong("schedule_revision", revision + 1).apply()
        reschedule()
    }

    private fun reschedule(now: ZonedDateTime = ZonedDateTime.now()) {
        val schedule = schedule
        if (!schedule.enabled) {
            pendingAlarm()?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
            preferences.edit().remove(EXTRA_DUE).apply()
            return
        }

        val due = schedule.nextAfter(now).toEpochMilli()
        val intent = alarmIntent().putExtra(EXTRA_DUE, due)
        val alarm = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            intent,
            ALARM_FLAGS or PendingIntent.FLAG_CANCEL_CURRENT
        )
        preferences.edit().putLong(EXTRA_DUE, due).apply()
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm)
    }

    fun onAlarm(dueMillis: Long): Operation? {
        val due = nextReminder ?: return null
        if (due.toEpochMilli() != dueMillis) return null

        val now = ZonedDateTime.now()
        val schedule = schedule
        reschedule(now)
        if (!schedule.enabled || !schedule.canDeliver(due, now)) return null

        return ReminderNotifications.enqueue(context, due, revision, now.plusMinutes(5).toInstant())
    }

    private fun readTime(key: String, default: LocalTime): LocalTime =
        LocalTime.ofSecondOfDay(preferences.getInt(key, default.toSecondOfDay()).toLong())

    private fun alarmIntent() = Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND)

    private fun pendingAlarm(): PendingIntent? = PendingIntent.getBroadcast(
        context,
        ALARM_REQUEST,
        alarmIntent(),
        ALARM_FLAGS or PendingIntent.FLAG_NO_CREATE
    )

    companion object {
        private const val ALARM_REQUEST = 1
        private const val ALARM_FLAGS = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        const val ACTION_REMIND = "com.example.fitbitdrinkingapp.REMIND"
        const val EXTRA_DUE = "due"
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = ReminderScheduler(context)
        when (intent.action) {
            ReminderScheduler.ACTION_REMIND -> {
                val due = intent.getLongExtra(ReminderScheduler.EXTRA_DUE, 0L)
                val enqueue = scheduler.onAlarm(due) ?: return
                val pending = goAsync()
                enqueue.result.addListener(pending::finish, context.mainExecutor)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> scheduler.onSystemScheduleChange()
        }
    }
}
