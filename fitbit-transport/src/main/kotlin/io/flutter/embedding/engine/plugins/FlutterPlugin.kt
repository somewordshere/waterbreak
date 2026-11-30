package io.flutter.embedding.engine.plugins

import android.content.Context

// The transport uses this interface to receive its Android context.
interface FlutterPlugin {
    class FlutterPluginBinding(val applicationContext: Context) {
        val binaryMessenger = Unit
    }

    fun onAttachedToEngine(binding: FlutterPluginBinding)
    fun onDetachedFromEngine(binding: FlutterPluginBinding)
}
