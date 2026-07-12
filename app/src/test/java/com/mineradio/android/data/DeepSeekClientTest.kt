package com.mineradio.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class DeepSeekClientTest {
    @Test
    fun parsesWrappedJsonAndDropsDuplicatesOrMissingFields() {
        val content = """说明文字 {"tracks":[
          {"name":"Song A","artist":"Artist A","reason":"理由一"},
          {"name":"Song A","artist":"Artist A","reason":"重复"},
          {"name":"","artist":"Artist B","reason":"缺歌名"},
          {"name":"Song C","artist":"Artist C","reason":"理由三"}
        ]} 完成"""
        val parsed = DeepSeekClient.parseRecommendations(content, 16)
        assertEquals(listOf("Song A", "Song C"), parsed.map { it.name })
        assertEquals("理由一", parsed.first().reason)
    }

    @Test
    fun rejectsNonJsonAndEmptyTrackList() {
        expectFailure { DeepSeekClient.parseRecommendations("not json") }
        expectFailure { DeepSeekClient.parseRecommendations("{\"tracks\":[]}") }
    }

    private fun expectFailure(block: () -> Unit) {
        try {
            block()
            fail("expected parser failure")
        } catch (_: Exception) {
            // Expected.
        }
    }
}
