package com.wippix.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Independent Lock Screen face configuration — each saved Lock Screen stores its own
 * vertical clock stretch, subtle width, vertical offset, weight, opacity, Glass/Solid mode,
 * color, 3-layer Depth Effect settings, customizable widget slots, and optional wallpaper path.
 */
internal data class LockScreenFace(
    val id: String,
    val name: String,
    val clockStyle: String = "Classic",
    val clockHeight: Float = 1.48f,
    val clockWidth: Float = 0.94f,
    val clockOffsetY: Float = 0.0f,
    val clockWeight: Float = 0.56f,
    val clockOpacity: Float = 0.88f,
    val clockGlass: Boolean = true,
    val clockMaterial: String = if (clockGlass) "Liquid Glass" else "Classic",
    val clockColorArgb: Int = android.graphics.Color.WHITE,
    val depthEnabled: Boolean = true,
    val depthManualCutoff: Float = -1f, // < 0f = Automatic subject segmentation; 0.15f..0.85f = Manual override
    val depthSensitivity: Float = 0.52f, // 0.2f..0.9f edge sensitivity for auto segmentation
    val manualMaskPath: String? = null,
    val lockWidgets: List<String> = DEFAULT_LOCK_WIDGETS,
    val bottomLeftAction: String = "flashlight",
    val bottomRightAction: String = "camera",
    val wallpaperPath: String? = null
) {
    companion object {
        val DEFAULT_LOCK_WIDGETS = listOf("weather", "battery", "notifications")
    }
}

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
                    val widgetsArr = o.optJSONArray("lockWidgets")
                    val widgets = if (widgetsArr != null && widgetsArr.length() > 0) {
                        (0 until widgetsArr.length()).mapNotNull { wi ->
                            widgetsArr.optString(wi).takeIf { it.isNotBlank() }
                        }.take(4)
                    } else {
                        LockScreenFace.DEFAULT_LOCK_WIDGETS
                    }
                    val glass = o.optBoolean("clockGlass", true)
                    val material = o.optString("clockMaterial", "").ifBlank {
                        if (glass) "Liquid Glass" else "Classic"
                    }
                    LockScreenFace(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                        name = o.optString("name").ifBlank { "Lock Screen ${i + 1}" },
                        clockStyle = o.optString("clockStyle", "Classic").ifBlank { "Classic" },
                        clockHeight = o.optDouble("clockHeight", 1.48).toFloat().coerceIn(1.0f, 2.85f),
                        clockWidth = o.optDouble("clockWidth", 0.94).toFloat().coerceIn(0.76f, 1.06f),
                        clockOffsetY = o.optDouble("clockOffsetY", 0.0).toFloat().coerceIn(-0.06f, 0.24f),
                        clockWeight = o.optDouble("clockWeight", 0.56).toFloat().coerceIn(0f, 1f),
                        clockOpacity = o.optDouble("clockOpacity", 0.88).toFloat().coerceIn(0.20f, 1f),
                        clockGlass = material != "Classic",
                        clockMaterial = material,
                        clockColorArgb = o.optInt("clockColorArgb", android.graphics.Color.WHITE),
                        depthEnabled = o.optBoolean("depthEnabled", true),
                        depthManualCutoff = o.optDouble("depthManualCutoff", -1.0).toFloat(),
                        depthSensitivity = o.optDouble("depthSensitivity", 0.52).toFloat().coerceIn(0.2f, 0.9f),
                        manualMaskPath = o.optString("manualMaskPath", "").ifBlank { null },
                        lockWidgets = widgets,
                        bottomLeftAction = o.optString("bottomLeftAction", "flashlight").ifBlank { "flashlight" },
                        bottomRightAction = o.optString("bottomRightAction", "camera").ifBlank { "camera" },
                        wallpaperPath = o.optString("wallpaperPath", "").ifBlank { null }
                    )
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return parsed
        }
        val legacyGlass = sp.getBoolean("lock_clock_glass", true)
        val legacyMaterial = sp.getString("lock_clock_material", null).orEmpty().ifBlank {
            if (legacyGlass) "Liquid Glass" else "Classic"
        }
        return listOf(
            LockScreenFace(
                id = "main",
                name = "Main Lock Screen",
                clockStyle = sp.getString("lock_clock_style", "Classic").orEmpty().ifBlank { "Classic" },
                clockHeight = sp.getFloat("lock_clock_height", 1.48f).coerceIn(1.0f, 2.85f),
                clockWidth = sp.getFloat("lock_clock_width", 0.94f).coerceIn(0.76f, 1.06f),
                clockOffsetY = sp.getFloat("lock_clock_offset_y", 0f).coerceIn(-0.06f, 0.24f),
                clockWeight = sp.getFloat("lock_clock_weight", 0.56f).coerceIn(0f, 1f),
                clockOpacity = sp.getFloat("lock_clock_opacity", 0.88f).coerceIn(0.20f, 1f),
                clockGlass = legacyMaterial != "Classic",
                clockMaterial = legacyMaterial,
                clockColorArgb = sp.getInt("lock_clock_color_argb", android.graphics.Color.WHITE),
                depthEnabled = sp.getBoolean("lock_depth_enabled", true),
                depthManualCutoff = sp.getFloat("lock_depth_manual_cutoff", -1f),
                depthSensitivity = sp.getFloat("lock_depth_sensitivity", 0.52f).coerceIn(0.2f, 0.9f),
                bottomLeftAction = sp.getString("lock_bottom_left_action", "flashlight").orEmpty().ifBlank { "flashlight" },
                bottomRightAction = sp.getString("lock_bottom_right_action", "camera").orEmpty().ifBlank { "camera" },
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
            val wArr = JSONArray()
            f.lockWidgets.take(4).forEach { wArr.put(it) }
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("clockStyle", f.clockStyle)
                    .put("clockHeight", f.clockHeight.toDouble())
                    .put("clockWidth", f.clockWidth.toDouble())
                    .put("clockOffsetY", f.clockOffsetY.toDouble())
                    .put("clockWeight", f.clockWeight.toDouble())
                    .put("clockOpacity", f.clockOpacity.toDouble())
                    .put("clockGlass", f.clockMaterial != "Classic")
                    .put("clockMaterial", f.clockMaterial)
                    .put("clockColorArgb", f.clockColorArgb)
                    .put("depthEnabled", f.depthEnabled)
                    .put("depthManualCutoff", f.depthManualCutoff.toDouble())
                    .put("depthSensitivity", f.depthSensitivity.toDouble())
                    .put("manualMaskPath", f.manualMaskPath.orEmpty())
                    .put("lockWidgets", wArr)
                    .put("bottomLeftAction", f.bottomLeftAction)
                    .put("bottomRightAction", f.bottomRightAction)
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
            .putFloat("lock_clock_width", face.clockWidth)
            .putFloat("lock_clock_offset_y", face.clockOffsetY)
            .putFloat("lock_clock_weight", face.clockWeight)
            .putFloat("lock_clock_opacity", face.clockOpacity)
            .putBoolean("lock_clock_glass", face.clockMaterial != "Classic")
            .putString("lock_clock_material", face.clockMaterial)
            .putInt("lock_clock_color_argb", face.clockColorArgb)
            .putBoolean("lock_depth_enabled", face.depthEnabled)
            .putFloat("lock_depth_manual_cutoff", face.depthManualCutoff)
            .putFloat("lock_depth_sensitivity", face.depthSensitivity)
            .putString("lock_bottom_left_action", face.bottomLeftAction)
            .putString("lock_bottom_right_action", face.bottomRightAction)
    }
}
