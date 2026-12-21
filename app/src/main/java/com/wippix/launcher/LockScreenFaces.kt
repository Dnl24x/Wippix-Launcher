package com.wippix.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Independent Lock Screen face configuration — each saved Lock Screen stores its own
 * clock style, stretch, weight, opacity, Glass/Solid mode, color, and optional wallpaper path.
 */
internal data class LockScreenFace(
    val id: String,
    val name: String,
    val clockStyle: String = "Classic",
    val clockHeight: Float = 1.08f,
    val clockWeight: Float = 0.62f,
    val clockOpacity: Float = 0.84f,
    val clockGlass: Boolean = true,
    val clockColorArgb: Int = android.graphics.Color.WHITE,
    val wallpaperPath: String? = null
)

internal object LockScreenFaceStore {
    private const val PREFS = "wippix_settings"
    private const val KEY_FACES_V2 = "lock_saved_faces_v2"
    private const val KEY_ACTIVE_IDX = "lock_active_preset"

    fun loadFaces(context: Context): List<LockScreenFace> {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_FACES_V2, null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    LockScreenFace(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                        name = o.optString("name").ifBlank { "Lock Screen ${i + 1}" },
                        clockStyle = o.optString("clockStyle", "Classic").ifBlank { "Classic" },
                        clockHeight = o.optDouble("clockHeight", 1.08).toFloat().coerceIn(1.0f, 2.35f),
                        clockWeight = o.optDouble("clockWeight", 0.62).toFloat().coerceIn(0f, 1f),
                        clockOpacity = o.optDouble("clockOpacity", 0.84).toFloat().coerceIn(0.18f, 1f),
                        clockGlass = o.optBoolean("clockGlass", true),
                        clockColorArgb = o.optInt("clockColorArgb", android.graphics.Color.WHITE),
                        wallpaperPath = o.optString("wallpaperPath", "").ifBlank { null }
                    )
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return parsed
        }
        // Migrate cleanly from legacy single-face prefs -> 1 default "Main Lock Screen"
        return listOf(
            LockScreenFace(
                id = "main",
                name = "Main Lock Screen",
                clockStyle = sp.getString("lock_clock_style", "Classic").orEmpty().ifBlank { "Classic" },
                clockHeight = sp.getFloat("lock_clock_height", 1.08f).coerceIn(1.0f, 2.35f),
                clockWeight = sp.getFloat("lock_clock_weight", 0.62f).coerceIn(0f, 1f),
                clockOpacity = sp.getFloat("lock_clock_opacity", 0.84f).coerceIn(0.18f, 1f),
                clockGlass = sp.getBoolean("lock_clock_glass", true),
                clockColorArgb = sp.getInt("lock_clock_color_argb", android.graphics.Color.WHITE),
                wallpaperPath = sp.getString("custom_lock_wallpaper_path", null)
            )
        )
    }

    fun activeIndex(context: Context, size: Int): Int {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sp.getInt(KEY_ACTIVE_IDX, 0).coerceIn(0, (size - 1).coerceAtLeast(0))
    }

    fun saveFaces(context: Context, faces: List<LockScreenFace>, activeIdx: Int) {
        val safe = faces.ifEmpty { listOf(LockScreenFace("main", "Main Lock Screen")) }
        val idx = activeIdx.coerceIn(0, safe.lastIndex)
        val arr = JSONArray()
        safe.forEach { f ->
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("clockStyle", f.clockStyle)
                    .put("clockHeight", f.clockHeight.toDouble())
                    .put("clockWeight", f.clockWeight.toDouble())
                    .put("clockOpacity", f.clockOpacity.toDouble())
                    .put("clockGlass", f.clockGlass)
                    .put("clockColorArgb", f.clockColorArgb)
                    .put("wallpaperPath", f.wallpaperPath.orEmpty())
            )
        }
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = sp.edit()
            .putString(KEY_FACES_V2, arr.toString())
            .putInt(KEY_ACTIVE_IDX, idx)
        syncLegacyPrefs(editor, safe[idx])
        editor.apply()
    }

    fun updateActiveFace(context: Context, transform: (LockScreenFace) -> LockScreenFace): List<LockScreenFace> {
        val current = loadFaces(context).toMutableList()
        val idx = activeIndex(context, current.size)
        current[idx] = transform(current[idx])
        saveFaces(context, current, idx)
        return current
    }

    private fun syncLegacyPrefs(editor: SharedPreferences.Editor, face: LockScreenFace) {
        editor
            .putString("lock_clock_style", face.clockStyle)
            .putFloat("lock_clock_height", face.clockHeight)
            .putFloat("lock_clock_weight", face.clockWeight)
            .putFloat("lock_clock_opacity", face.clockOpacity)
            .putBoolean("lock_clock_glass", face.clockGlass)
            .putInt("lock_clock_color_argb", face.clockColorArgb)
    }
}
