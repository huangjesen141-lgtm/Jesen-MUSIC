package com.mineradio.android.data

import android.content.Context
import org.json.JSONObject

/** Persist mobile visual DIY settings (Win localStorage fx archive lite). */
internal class VisualFxStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): VisualFxSettings {
        val raw = preferences.getString(KEY_JSON, null) ?: return VisualFxSettings.DEFAULT
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(VisualFxSettings.DEFAULT)
    }

    fun save(settings: VisualFxSettings) {
        preferences.edit().putString(KEY_JSON, encode(settings).toString()).apply()
    }

    companion object {
        private const val PREFS = "visual_fx"
        private const val KEY_JSON = "settings_json"

        fun encode(settings: VisualFxSettings): JSONObject =
            JSONObject()
                .put("preset", settings.preset.id)
                .put("quality", settings.quality.id)
                .put("colorMode", settings.colorMode.id)
                .put("particles", settings.particlesEnabled)
                .put("bloom", settings.bloomEnabled)
                .put("lyricGlow", settings.lyricGlowEnabled)
                .put("cinema", settings.cinemaShake)
                .put("edge", settings.edgeHighlight)
                .put("camGesture", settings.cameraGesture)
                .put("intensity", settings.clampedIntensity.toDouble())

        fun decode(o: JSONObject): VisualFxSettings =
            VisualFxSettings(
                preset = VisualPreset.fromId(o.optString("preset")),
                quality = VisualQuality.fromId(o.optString("quality")),
                colorMode = VisualColorMode.fromId(o.optString("colorMode")),
                particlesEnabled = o.optBoolean("particles", true),
                bloomEnabled = o.optBoolean("bloom", true),
                lyricGlowEnabled = o.optBoolean("lyricGlow", true),
                cinemaShake = o.optBoolean("cinema", false),
                edgeHighlight = o.optBoolean("edge", false),
                cameraGesture = o.optBoolean("camGesture", false),
                intensity = o.optDouble("intensity", 0.85).toFloat().coerceIn(0.3f, 1.2f),
            )
    }
}
