package com.example.fitbitdrinkingapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.HealthPermissions
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.ReadRecordsResponse
import android.health.connect.datatypes.HeightRecord
import android.health.connect.datatypes.InstantRecord
import android.health.connect.datatypes.WeightRecord
import android.os.Build
import android.os.ext.SdkExtensions
import androidx.core.os.asOutcomeReceiver
import kotlinx.coroutines.suspendCancellableCoroutine

internal enum class HealthAccess { UNAVAILABLE, NOT_CONNECTED, CONNECTED }

internal enum class HealthRead { IDLE, READING, DONE, FAILED }

/** What the screens need to know about Health Connect. */
internal data class HealthState(
    val access: HealthAccess = HealthAccess.UNAVAILABLE,
    val read: HealthRead = HealthRead.IDLE,
    val measurements: BodyMeasurements = BodyMeasurements(),
    val declined: Boolean = false
)

/**
 * Reads height and weight from Health Connect, which is part of Android 14 and later.
 * Health Connect has no record for sex or date of birth, so the user enters those.
 */
internal class HealthConnect(private val context: Context) {
    private val manager: HealthConnectManager? =
        context.getSystemService(HealthConnectManager::class.java)

    // Without the history permission, reads reach back only 30 days. Height is often saved once.
    val permissions: Array<String> = buildList {
        add(HealthPermissions.READ_HEIGHT)
        add(HealthPermissions.READ_WEIGHT)
        if (SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 13) {
            add(HealthPermissions.READ_HEALTH_DATA_HISTORY)
        }
    }.toTypedArray()

    fun access(): HealthAccess = when {
        manager == null -> HealthAccess.UNAVAILABLE
        isGranted(HealthPermissions.READ_HEIGHT) || isGranted(HealthPermissions.READ_WEIGHT) ->
            HealthAccess.CONNECTED
        else -> HealthAccess.NOT_CONNECTED
    }

    fun settingsIntent(): Intent = Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
        .putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)

    /** The latest usable height and weight, or null if Health Connect couldn't be read. */
    suspend fun latestMeasurements(): BodyMeasurements? = try {
        BodyMeasurements(
            heightCm = latest<HeightRecord>(HealthPermissions.READ_HEIGHT)?.let {
                Measurement((it.height.inMeters * 100).roundToTenth(), it.time)
            }?.takeIf { it.value in heightRangeCm },
            weightKg = latest<WeightRecord>(HealthPermissions.READ_WEIGHT)?.let {
                Measurement((it.weight.inGrams / 1_000).roundToTenth(), it.time)
            }?.takeIf { it.value in weightRangeKg }
        )
    } catch (_: HealthConnectException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    }

    private suspend inline fun <reified T : InstantRecord> latest(permission: String): T? {
        val manager = manager ?: return null
        if (!isGranted(permission)) return null
        val request = ReadRecordsRequestUsingFilters.Builder(T::class.java)
            .setAscending(false)
            .setPageSize(1)
            .build()
        val response = suspendCancellableCoroutine<ReadRecordsResponse<T>> { continuation ->
            manager.readRecords(request, context.mainExecutor, continuation.asOutcomeReceiver())
        }
        return response.records.firstOrNull()
    }

    private fun isGranted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}
