package com.mineradio.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Local recent-play history (Win `listenStats` history subset). */
internal class ListenHistoryStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(limit: Int = 24): List<ListenRecord> {
        val raw = preferences.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length().coerceAtMost(limit)) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        ListenRecord(
                            id = id,
                            name = o.optString("name"),
                            artist = o.optString("artist"),
                            cover = o.optString("cover"),
                            provider = o.optString("provider", "netease"),
                            playedAt = o.optLong("playedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun record(song: Song, playedAt: Long = System.currentTimeMillis()) {
        if (song.id.isBlank()) return
        val key = "${song.provider}:${song.id}"
        val existing = load(MAX)
        val next = listOf(
            ListenRecord(
                id = song.id,
                name = song.name,
                artist = song.artist,
                cover = song.cover,
                provider = song.provider,
                playedAt = playedAt,
            ),
        ) + existing.filter { "${it.provider}:${it.id}" != key }
        save(next.take(MAX))
    }

    private fun save(records: List<ListenRecord>) {
        val array = JSONArray()
        records.forEach { r ->
            array.put(
                JSONObject()
                    .put("id", r.id)
                    .put("name", r.name)
                    .put("artist", r.artist)
                    .put("cover", r.cover)
                    .put("provider", r.provider)
                    .put("playedAt", r.playedAt),
            )
        }
        preferences.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    companion object {
        private const val PREFS = "listen_history"
        private const val KEY_HISTORY = "history_json"
        private const val MAX = 48
    }
}
