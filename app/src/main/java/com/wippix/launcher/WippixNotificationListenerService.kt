package com.wippix.launcher

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Reads notification titles locally so Wippix can show the latest supported
 * activity in its on-launcher Dynamic Island. Notification content is never
 * uploaded or sent outside the device.
 */
class WippixNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val message = (extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(android.app.Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && message.isBlank()) return

        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)

        getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
            .putString("island_notification_title", title.ifBlank { appLabel })
            .putString("island_notification_text", message)
            .putString("island_notification_app", appLabel)
            .putString("island_notification_package", sbn.packageName)
            .putString("island_notification_key", sbn.key)
            .apply()
        sendBroadcast(Intent(ACTION_NOTIFICATION_UPDATED).setPackage(packageName))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        if (prefs.getString("island_notification_key", null) == sbn.key) {
            prefs.edit()
                .remove("island_notification_title")
                .remove("island_notification_text")
                .remove("island_notification_app")
                .remove("island_notification_package")
                .remove("island_notification_key")
                .apply()
            sendBroadcast(Intent(ACTION_NOTIFICATION_UPDATED).setPackage(packageName))
        }
    }

    companion object {
        const val ACTION_NOTIFICATION_UPDATED = "com.wippix.launcher.NOTIFICATION_UPDATED"
    }
}
