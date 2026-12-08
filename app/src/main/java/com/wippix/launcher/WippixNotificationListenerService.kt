package com.wippix.launcher

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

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

        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val history = runCatching { JSONArray(prefs.getString("notification_history", "[]")) }
            .getOrDefault(JSONArray())
        // Replace an updated notification with the same key instead of creating duplicates.
        val retained = JSONArray()
        for (index in 0 until history.length()) {
            val item = history.optJSONObject(index) ?: continue
            if (item.optString("key") != sbn.key) retained.put(item)
        }
        retained.put(JSONObject()
            .put("key", sbn.key)
            .put("package", sbn.packageName)
            .put("app", appLabel)
            .put("title", title.ifBlank { appLabel })
            .put("text", message)
            .put("posted_at", sbn.postTime))
        val bounded = JSONArray()
        val first = (retained.length() - MAX_HISTORY_ITEMS).coerceAtLeast(0)
        for (index in first until retained.length()) bounded.put(retained.getJSONObject(index))
        prefs.edit()
            .putString("island_notification_title", title.ifBlank { appLabel })
            .putString("island_notification_text", message)
            .putString("island_notification_app", appLabel)
            .putString("island_notification_package", sbn.packageName)
            .putString("island_notification_key", sbn.key)
            .putString("notification_history", bounded.toString())
            .apply()
        sendBroadcast(Intent(ACTION_NOTIFICATION_UPDATED).setPackage(packageName))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val history = runCatching { JSONArray(prefs.getString("notification_history", "[]")) }
            .getOrDefault(JSONArray())
        val retained = JSONArray()
        for (index in 0 until history.length()) {
            val item = history.optJSONObject(index) ?: continue
            if (item.optString("key") != sbn.key) retained.put(item)
        }
        val editor = prefs.edit().putString("notification_history", retained.toString())
        if (prefs.getString("island_notification_key", null) == sbn.key) {
            editor.remove("island_notification_title")
                .remove("island_notification_text")
                .remove("island_notification_app")
                .remove("island_notification_package")
                .remove("island_notification_key")
        }
        editor.apply()
        sendBroadcast(Intent(ACTION_NOTIFICATION_UPDATED).setPackage(packageName))
    }

    companion object {
        const val ACTION_NOTIFICATION_UPDATED = "com.wippix.launcher.NOTIFICATION_UPDATED"
        private const val MAX_HISTORY_ITEMS = 40
    }
}
