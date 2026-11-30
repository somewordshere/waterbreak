package com.example.fitbitdrinkingapp.transport

import android.content.Context
import androidx.annotation.MainThread
import dev.airpulse.fitbit_air.FitbitAirPlugin
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** A short Bluetooth session for one pulse at the tracker's current strength. */
@MainThread
class FitbitAirTransport(context: Context) : AutoCloseable {
    private val binding = FlutterPlugin.FlutterPluginBinding(context.applicationContext)
    private val plugin = FitbitAirPlugin().also { it.onAttachedToEngine(binding) }

    fun tap(onComplete: (Boolean) -> Unit) {
        plugin.onMethodCall(MethodCall("tap"), object : MethodChannel.Result {
            override fun success(result: Any?) {
                onComplete((result as? Map<*, *>)?.get("verified") == true)
            }

            override fun error(code: String, message: String?, details: Any?) = onComplete(false)

            override fun notImplemented() = onComplete(false)
        })
    }

    override fun close() {
        plugin.onDetachedFromEngine(binding)
    }
}
