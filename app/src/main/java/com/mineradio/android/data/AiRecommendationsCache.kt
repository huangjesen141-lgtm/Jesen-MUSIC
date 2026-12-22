package com.mineradio.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Disk cache for DeepSeek recommendation results so reopening the page does not re-call the API. */
internal class AiRecommendationsCache(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): CachedAiRecommendations? {
        val raw = preferences.getString(KEY_SONGS, null) ?: return null
        return runCatching {
            val array = JSONArray(raw)
            if (array.length() == 0) return null
            val songs = buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(
                        Song(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            artist = o.optString("artist"),
                            cover = MineradioApi.normalizeImageUrl(o.optString("cover")),
                            provider = o.optString("provider", "netease"),
                            recommendationReason = o.optString("reason"),
                        ),
                    )
                }
            }
            if (songs.isEmpty()) null
            else CachedAiRecommendations(
                songs = songs,
                stage = preferences.getString(KEY_STAGE, null)
                    ?.takeIf { it.isNotBlank() }
                    ?: "已生成 ${songs.size} 首推荐",
            )
        }.getOrNull()
    }

    fun save(songs: List<Song>, stage: String) {
        if (songs.isEmpty()) {
            clear()
            return
        }
        val array = JSONArray()
        songs.forEach { song ->
            array.put(
                JSONObject()
                    .put("id", song.id)
                    .put("name", song.name)
                    .put("artist", song.artist)
                    .put("cover", MineradioApi.normalizeImageUrl(song.cover))
                    .put("provider", song.provider)
                    .put("reason", song.recommendationReason),
            )
        }
        preferences.edit()
            .putString(KEY_SONGS, array.toString())
            .putString(KEY_STAGE, stage)
            .apply()
    }

    fun clear() {
        preferences.edit().remove(KEY_SONGS).remove(KEY_STAGE).apply()
    }

    companion object {
        private const val PREFS = "ai_recommendations"
        private const val KEY_SONGS = "songs_json"
        private const val KEY_STAGE = "stage"
    }
}

internal data class CachedAiRecommendations(
    val songs: List<Song>,
    val stage: String,
)
