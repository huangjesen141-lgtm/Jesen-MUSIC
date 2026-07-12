package com.mineradio.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONArray

/**
 * Pure JSON round-trip rules for recent-play ordering (same structure as [ListenHistoryStore]).
 * Avoids needing an Android Context in JVM unit tests.
 */
class ListenHistoryStoreTest {
    @Test
    fun newestRecordMovesToFrontAndDedupes() {
        val first = songJson("1", "晴天", "周杰伦")
        val second = songJson("2", "稻香", "周杰伦")
        val replay = songJson("1", "晴天", "周杰伦")
        val array = JSONArray().put(first).put(second)
        val merged = prependDedup(array, replay)
        assertEquals(2, merged.length())
        assertEquals("1", merged.getJSONObject(0).getString("id"))
        assertEquals("2", merged.getJSONObject(1).getString("id"))
    }

    @Test
    fun capsAtMax() {
        var array = JSONArray()
        repeat(60) { i ->
            array = prependDedup(array, songJson(i.toString(), "s$i", "a"))
        }
        assertTrue(array.length() <= 48)
        assertEquals("59", array.getJSONObject(0).getString("id"))
    }

    private fun songJson(id: String, name: String, artist: String) =
        org.json.JSONObject()
            .put("id", id)
            .put("name", name)
            .put("artist", artist)
            .put("cover", "")
            .put("provider", "netease")
            .put("playedAt", System.currentTimeMillis())

    private fun prependDedup(existing: JSONArray, next: org.json.JSONObject, max: Int = 48): JSONArray {
        val key = next.getString("provider") + ":" + next.getString("id")
        val out = JSONArray().put(next)
        for (i in 0 until existing.length()) {
            val o = existing.getJSONObject(i)
            val k = o.getString("provider") + ":" + o.getString("id")
            if (k == key) continue
            out.put(o)
            if (out.length() >= max) break
        }
        return out
    }
}
