package io.flutter.plugin.common

class MethodCall(val method: String, private val arguments: Any? = null) {
    @Suppress("UNCHECKED_CAST")
    fun <T> argument(key: String): T? = (arguments as? Map<*, *>)?.get(key) as? T
}

// The Android host calls the transport directly. No Flutter engine is started.
@Suppress("UNUSED_PARAMETER")
class MethodChannel(messenger: Unit, name: String) {
    fun setMethodCallHandler(handler: MethodCallHandler?) = Unit

    fun interface MethodCallHandler {
        fun onMethodCall(call: MethodCall, result: Result)
    }

    interface Result {
        fun success(result: Any?)
        fun error(code: String, message: String?, details: Any?)
        fun notImplemented()
    }
}

@Suppress("UNUSED_PARAMETER")
class EventChannel(messenger: Unit, name: String) {
    fun setStreamHandler(handler: StreamHandler?) = Unit

    interface StreamHandler {
        fun onListen(arguments: Any?, events: EventSink)
        fun onCancel(arguments: Any?)
    }

    interface EventSink {
        fun success(event: Any?)
        fun error(code: String, message: String?, details: Any?)
        fun endOfStream()
    }
}

object PluginRegistry {
    fun interface RequestPermissionsResultListener {
        fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray): Boolean
    }
}
