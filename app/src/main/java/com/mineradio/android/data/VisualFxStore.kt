package com.mineradio.android.data

import android.content.Context
import org.json.JSONObject

enum class RhythmMode(val id: String, val label: String, val gain: Float) {
    OFF("off", "关闭", 0f),
    SOFT("soft", "柔和", 0.36f),
    VIVID("vivid", "清晰", 1f);

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: VIVID
    }
}

internal class VisualFxStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("visual_fx", Context.MODE_PRIVATE)

    fun load(): RhythmMode = decode(preferences.getString(KEY_JSON, null))

    fun save(mode: RhythmMode) {
        preferences.edit().putString(KEY_JSON, encode(mode).toString()).apply()
    }

    companion object {
        private const val KEY_JSON = "settings_json"

        // Always rebuild the object so old presets and other retired keys cannot survive a save.
        fun encode(mode: RhythmMode): JSONObject = JSONObject().put("rhythmMode", mode.id)

        fun decode(raw: String?): RhythmMode {
            if (raw.isNullOrBlank()) return RhythmMode.VIVID
            return runCatching { RhythmMode.fromId(JSONObject(raw).optString("rhythmMode")) }
                .getOrDefault(RhythmMode.VIVID)
        }
    }
}
