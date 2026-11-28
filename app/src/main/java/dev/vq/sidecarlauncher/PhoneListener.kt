package dev.vq.sidecarlauncher

import android.app.Notification
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

data class PhoneNotification(
    val key: String,
    val pkg: String,
    val app: String,
    /** Status-bar icon (monochrome mask) of the posting app. */
    val icon: android.graphics.drawable.Icon?,
    val title: String,
    val text: String,
    val timeMs: Long,
    val intent: PendingIntent?,
    val clearable: Boolean,
)

/** Turn-by-turn navigation in progress (Google Maps / Waze ongoing notification). */
data class NavInfo(
    val pkg: String,
    /** Next instruction, e.g. "250 m" or "Turn right onto …". */
    val title: String,
    val text: String,
    /** Usually the ETA ("Arrival 18:30 · 12 min"). */
    val sub: String,
    /** Manoeuvre arrow (large icon), if any. */
    val icon: android.graphics.drawable.Icon?,
    val intent: PendingIntent?,
)

/**
 * Grants access to media sessions (now playing) and mirrors the phone's notifications into
 * [notifications]. Ongoing/foreground/group-summary/media notifications are skipped.
 */
class PhoneListener : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
        refresh()
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    // Ongoing notifications (music, navigation) update every few seconds and never show in the list:
    // for them only the navigation state is re-read, not the whole list.
    override fun onNotificationPosted(sbn: StatusBarNotification) = if (sbn.isOngoing) refreshNav() else refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification) = if (sbn.isOngoing) refreshNav() else refresh()

    private fun refreshNav() {
        navigation.value = navFrom(runCatching { activeNotifications }.getOrNull().orEmpty())
    }

    private fun navFrom(all: Array<out StatusBarNotification>): NavInfo? = all.firstOrNull { s ->
        s.notification.category == Notification.CATEGORY_NAVIGATION || (s.isOngoing && s.packageName in NAV_APPS)
    }?.let { s ->
        val e = s.notification.extras
        NavInfo(
            pkg = s.packageName,
            title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            sub = (e.getCharSequence(Notification.EXTRA_SUB_TEXT) ?: e.getCharSequence(Notification.EXTRA_INFO_TEXT))?.toString().orEmpty(),
            icon = s.notification.getLargeIcon() ?: s.notification.smallIcon,
            intent = s.notification.contentIntent,
        )
    }

    private fun refresh() {
        val pm = packageManager
        val labels = mutableMapOf<String, String>()
        val all = runCatching { activeNotifications }.getOrNull().orEmpty()
        navigation.value = navFrom(all)
        notifications.value = all
            .filter { s ->
                val n = s.notification
                !s.isOngoing && n.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                    n.category != Notification.CATEGORY_TRANSPORT && s.packageName != packageName
            }
            .sortedByDescending { it.postTime }
            .take(30)
            .map { s ->
                val e = s.notification.extras
                PhoneNotification(
                    key = s.key,
                    pkg = s.packageName,
                    icon = s.notification.smallIcon,
                    app = labels.getOrPut(s.packageName) {
                        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(s.packageName, PackageManager.ApplicationInfoFlags.of(0))).toString() }
                            .getOrDefault(s.packageName)
                    },
                    title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                    text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
                    timeMs = s.postTime,
                    intent = s.notification.contentIntent,
                    clearable = s.isClearable,
                )
            }
    }

    companion object {
        val notifications = MutableStateFlow<List<PhoneNotification>>(emptyList())
        val navigation = MutableStateFlow<NavInfo?>(null)
        private val NAV_APPS = setOf("com.google.android.apps.maps", "com.waze")
        @Volatile var instance: PhoneListener? = null

        fun dismiss(key: String) = runCatching { instance?.cancelNotification(key) }
    }
}
