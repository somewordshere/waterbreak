package com.example.fitbitdrinkingapp

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.Instant
import java.time.ZonedDateTime

/** Delivers a scheduled wrist reminder during a short background Bluetooth session. */
class ReminderNotifications(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // A previous attempt may have reached the tracker before the process stopped.
        if (runAttemptCount > 0) return Result.success()

        val due = Instant.ofEpochMilli(inputData.getLong(DUE, 0L))
        val expires = Instant.ofEpochMilli(inputData.getLong(EXPIRES, 0L))
        val revision = inputData.getLong(REVISION, -1L)
        val scheduler = ReminderScheduler(applicationContext)
        val hydration = HydrationStore(applicationContext)
        FitbitHaptics(applicationContext).tap {
            val now = ZonedDateTime.now()
            val schedule = scheduler.schedule
            now.toInstant() < expires && scheduler.revision == revision &&
                schedule.enabled && schedule.canDeliver(due, now) &&
                !hydration.today(now.toLocalDate()).goalReached
        }
        return Result.success()
    }

    companion object {
        private const val DUE = "due"
        private const val EXPIRES = "expires"
        private const val REVISION = "revision"

        internal fun enqueue(context: Context, due: Instant, revision: Long, expires: Instant): Operation {
            val delivery = OneTimeWorkRequestBuilder<ReminderNotifications>()
                .setInputData(
                    workDataOf(
                        DUE to due.toEpochMilli(),
                        EXPIRES to expires.toEpochMilli(),
                        REVISION to revision
                    )
                )
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            return WorkManager.getInstance(context).enqueue(delivery)
        }
    }
}
