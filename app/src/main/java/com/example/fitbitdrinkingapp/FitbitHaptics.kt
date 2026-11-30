package com.example.fitbitdrinkingapp

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import com.example.fitbitdrinkingapp.transport.FitbitAirTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

internal enum class FitbitAvailability {
    NEEDS_PERMISSION,
    BLUETOOTH_OFF,
    NOT_PAIRED,
    MULTIPLE_TRACKERS,
    UNSUPPORTED,
    READY
}

internal class FitbitHaptics(private val context: Context) {
    fun availability(): FitbitAvailability {
        val manager = context.getSystemService(BluetoothManager::class.java)
        val adapter = manager?.adapter ?: return FitbitAvailability.UNSUPPORTED
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            return FitbitAvailability.UNSUPPORTED
        }
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) return FitbitAvailability.NEEDS_PERMISSION

        return try {
            if (adapter.state != BluetoothAdapter.STATE_ON) {
                FitbitAvailability.BLUETOOTH_OFF
            } else {
                val airCount = adapter.bondedDevices.count {
                    it.name?.contains("Fitbit Air", ignoreCase = true) == true
                }
                when (airCount) {
                    0 -> FitbitAvailability.NOT_PAIRED
                    1 -> FitbitAvailability.READY
                    else -> FitbitAvailability.MULTIPLE_TRACKERS
                }
            }
        } catch (_: SecurityException) {
            FitbitAvailability.NEEDS_PERMISSION
        }
    }

    suspend fun tap(isStillDue: () -> Boolean = { true }): Boolean =
        withContext(Dispatchers.Main.immediate) {
            transportLock.withLock {
                if (!isStillDue() || availability() != FitbitAvailability.READY) return@withLock false

                // Let an in-flight write finish and verify its result if the caller is closed.
                withContext(NonCancellable) { sendPulse() }
            }
        }

    private suspend fun sendPulse(): Boolean = try {
        FitbitAirTransport(context).use { transport ->
            val reply = CompletableDeferred<Boolean>()
            transport.tap { reply.complete(it) }
            withTimeoutOrNull(60.seconds) { reply.await() } == true
        }
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalStateException) {
        false
    } catch (_: LinkageError) {
        false
    }

    companion object {
        private val transportLock = Mutex()
    }
}
