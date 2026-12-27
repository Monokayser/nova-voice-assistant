package app.nova.assistant.service

import android.app.Notification
import android.service.notification.NotificationListenerService

/** Optional: lets "read my notifications" work. Nothing is stored; they are read only when asked for. */
class NotificationReader : NotificationListenerService() {
    override fun onListenerConnected() {
        active = this
    }

    override fun onListenerDisconnected() {
        active = null
    }

    fun latest(limit: Int): List<String> = runCatching { activeNotifications }.getOrNull().orEmpty()
        .filter { it.isClearable && it.packageName != packageName && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
        .sortedByDescending { it.postTime }
        .mapNotNull { item ->
            val extras = item.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val app = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(item.packageName, 0)).toString() }.getOrDefault("")
            listOf(app, listOf(title, text).filter { it.isNotBlank() }.joinToString(": ")).filter { it.isNotBlank() }.joinToString(", ")
                .take(200).ifBlank { null }
        }.distinct().take(limit)

    companion object {
        @Volatile var active: NotificationReader? = null
            private set
    }
}
