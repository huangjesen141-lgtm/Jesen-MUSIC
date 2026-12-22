package com.mineradio.android.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenHistoryStoreTest {
    private fun track(id: String) = Song(id, "歌$id", "歌手", "http://p2.music.126.net/$id.jpg")

    @Test
    fun newestRecordMovesToFrontAndDedupes() {
        val old = ListenHistoryStore.prepend(emptyList(), track("1"), 1)
        val next = ListenHistoryStore.prepend(old, track("2"), 2)
        val merged = ListenHistoryStore.prepend(next, track("1"), 3)
        assertEquals(listOf("1", "2"), merged.map { it.id })
        assertEquals(3L, merged.first().playedAt)
        assertEquals("https://p2.music.126.net/1.jpg", merged.first().cover)
    }

    @Test
    fun capsAtMax() {
        var records = emptyList<ListenRecord>()
        repeat(60) { records = ListenHistoryStore.prepend(records, track(it.toString()), it.toLong()) }
        assertEquals(48, records.size)
        assertEquals("59", records.first().id)
    }

    @Test
    fun previousHistoryUpgradesArtworkWithoutChangingIdentityOrderOrTime() {
        val raw = """[
            {"id":"1","name":"晴天","artist":"周杰伦","cover":"HTTP://p2.music.126.net/a==/b.jpg","playedAt":123},
            {"id":"2","name":"Song","cover":"https://images.example.org/c.jpg","provider":"other"},
            {"id":"3","name":"No cover"},
            {"id":""}
        ]"""
        val records = ListenHistoryStore.decode(raw)
        assertEquals(listOf("1", "2", "3"), records.map { it.id })
        assertEquals(123L, records[0].playedAt)
        assertEquals(Song("1", "晴天", "周杰伦", "https://p2.music.126.net/a==/b.jpg"), records[0].toSong())
        assertEquals("other", records[1].provider)
        assertEquals("", records[2].cover)
        val saved = ListenHistoryStore.encode(records)
        assertEquals(records, ListenHistoryStore.decode(saved))
        assertEquals(records.first().cover, JSONArray(saved).getJSONObject(0).getString("cover"))
        assertEquals(records.take(1), ListenHistoryStore.decode(raw, 1))
        assertTrue(ListenHistoryStore.decode("not-json").isEmpty())
    }
}
