package dev.vq.sidecarlauncher

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * "Double tap to sleep": Android lets a launcher turn the screen off only through an accessibility
 * service (fingerprint / face unlock keep working, unlike a device-admin lock). It reads nothing on
 * screen and listens to no events; it only performs the "lock screen" action when asked.
 */
class SleepService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        @Volatile private var instance: SleepService? = null
        val enabled get() = instance != null

        /** Locks the screen; false if the service isn't on (then the caller opens its settings). */
        fun sleep(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
    }
}
