package com.mineradio.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal class ListenHistoryStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("listen_history", Context.MODE_PRIVATE)

    fun load(limit: Int = 24): List<ListenRecord> =
        decode(preferences.getString(KEY_HISTORY, null), limit)

    fun record(song: Song, playedAt: Long = System.currentTimeMillis()) {
        if (song.id.isBlank()) return
        val records = prepend(load(MAX), song, playedAt)
        preferences.edit().putString(KEY_HISTORY, encode(records)).apply()
    }

    companion object {
        private const val KEY_HISTORY = "history_json"
        private const val MAX = 48

        internal fun decode(raw: String?, limit: Int = MAX): List<ListenRecord> {
            if (raw.isNullOrBlank()) return emptyList()
            val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            return buildList {
                for (i in 0 until array.length().coerceAtMost(limit)) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        ListenRecord(
                            id = id,
                            name = o.optString("name"),
                            artist = o.optString("artist"),
                            cover = MineradioApi.normalizeImageUrl(o.optString("cover")),
                            provider = o.optString("provider", "netease"),
                            playedAt = o.optLong("playedAt", 0L),
                        ),
                    )
                }
            }
        }

        internal fun prepend(existing: List<ListenRecord>, song: Song, playedAt: Long): List<ListenRecord> {
            val latest = ListenRecord(
                id = song.id,
                name = song.name,
                artist = song.artist,
                cover = MineradioApi.normalizeImageUrl(song.cover),
                provider = song.provider,
                playedAt = playedAt,
            )
            return (listOf(latest) + existing.filterNot { it.provider == song.provider && it.id == song.id }).take(MAX)
        }

        internal fun encode(records: List<ListenRecord>): String {
            val array = JSONArray()
            records.forEach { r ->
                array.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("name", r.name)
                        .put("artist", r.artist)
                        .put("cover", MineradioApi.normalizeImageUrl(r.cover))
                        .put("provider", r.provider)
                        .put("playedAt", r.playedAt),
                )
            }
            return array.toString()
        }
    }
}
