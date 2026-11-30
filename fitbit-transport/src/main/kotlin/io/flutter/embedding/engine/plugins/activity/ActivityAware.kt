package io.flutter.embedding.engine.plugins.activity

import android.app.Activity
import io.flutter.plugin.common.PluginRegistry.RequestPermissionsResultListener

interface ActivityAware {
    fun onAttachedToActivity(binding: ActivityPluginBinding)
    fun onDetachedFromActivityForConfigChanges()
    fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding)
    fun onDetachedFromActivity()
}

// Water Break handles Android permissions before calling the transport.
@Suppress("UNUSED_PARAMETER")
class ActivityPluginBinding(val activity: Activity) {
    fun addRequestPermissionsResultListener(listener: RequestPermissionsResultListener) = Unit
    fun removeRequestPermissionsResultListener(listener: RequestPermissionsResultListener) = Unit
}
