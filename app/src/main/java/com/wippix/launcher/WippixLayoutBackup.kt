package com.wippix.launcher

import android.app.ActivityManager
import android.content.Context
import org.json.JSONObject

/**
 * Budget-device auto-detection & Layout Backup / Restore (JSON export/import) for Wippix Launcher.
 */
internal object WippixDeviceTier {
    @Volatile
    private var cachedBudget: Boolean? = null

    fun isBudgetDevice(context: Context): Boolean {
        cachedBudget?.let { return it }
        val result = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            val cores = Runtime.getRuntime().availableProcessors()
            (am?.isLowRamDevice == true) || (totalGb in 0.1..4.2) || cores <= 4
        }.getOrDefault(false)
        cachedBudget = result
        return result
    }
}

internal object WippixLayoutBackup {
    private const val PREFS = "wippix_settings"

    fun exportJson(context: Context): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return JSONObject()
            .put("wippix_backup_version", 1)
            .put("app_order", sp.getString("home_app_order", "").orEmpty())
            .put("dock_packages", sp.getString("dock_packages", "").orEmpty())
            .put("home_folders", sp.getString("home_folders", "[]").orEmpty())
            .put("home_page_count", sp.getInt("home_page_count", 1))
            .put("home_page_assignments", sp.getString("home_page_assignments", "{}").orEmpty())
            .put("home_grid_columns", sp.getInt("home_grid_columns", 4))
            .put("home_grid_rows", sp.getInt("home_grid_rows", 4))
            .put("lock_saved_faces_v2", sp.getString("lock_saved_faces_v2", "").orEmpty())
            .toString(2)
    }

    fun importJson(context: Context, raw: String): Result<String> = runCatching {
        val obj = JSONObject(raw.trim())
        if (!obj.has("wippix_backup_version")) {
            error("Not a valid Wippix layout backup")
        }
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit().apply {
            if (obj.has("app_order")) putString("home_app_order", obj.optString("app_order"))
            if (obj.has("dock_packages")) {
                putString("dock_packages", obj.optString("dock_packages"))
                putBoolean("dock_configured", true)
            }
            if (obj.has("home_folders")) putString("home_folders", obj.optString("home_folders", "[]"))
            if (obj.has("home_page_count")) putInt("home_page_count", obj.optInt("home_page_count", 1).coerceIn(1, 9))
            if (obj.has("home_page_assignments")) putString("home_page_assignments", obj.optString("home_page_assignments", "{}"))
            if (obj.has("home_grid_columns")) putInt("home_grid_columns", obj.optInt("home_grid_columns", 4).coerceIn(3, 6))
            if (obj.has("home_grid_rows")) putInt("home_grid_rows", obj.optInt("home_grid_rows", 4).coerceIn(3, 6))
            val faces = obj.optString("lock_saved_faces_v2")
            if (faces.isNotBlank()) putString("lock_saved_faces_v2", faces)
        }.apply()
        "Layout restored! Restart or return Home to see your pages, folders & Dock."
    }
}
