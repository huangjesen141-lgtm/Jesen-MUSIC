package com.mineradio.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongMatchTest {
    private fun song(id: String, name: String, artist: String) =
        Song(id = id, name = name, artist = artist, cover = "", provider = "netease")

    @Test
    fun prefersExactTitleAndArtistOverFirstHit() {
        val candidates = listOf(
            song("1", "告白气球 (Live)", "群星"),
            song("2", "告白气球", "周杰伦"),
            song("3", "告白气球", "周杰伦 / 群星"),
        )
        val best = SongMatch.best(candidates, "告白气球", "周杰伦")
        assertEquals("2", best?.id)
    }

    @Test
    fun returnsNullForEmptyCandidates() {
        assertNull(SongMatch.best(emptyList(), "任意", "歌手"))
    }

    @Test
    fun fallsBackToFirstWhenNoNameOverlap() {
        val candidates = listOf(
            song("a", "完全无关", "某人"),
            song("b", "另一首", "别人"),
        )
        val best = SongMatch.best(candidates, "目标歌名", "目标歌手")
        assertEquals("a", best?.id)
    }

    @Test
    fun scoresPartialArtistMatch() {
        val hit = song("x", "晴天", "周杰伦 / 费玉清")
        val score = SongMatch.score(hit, "晴天", "周杰伦")
        assertTrue(score >= 100)
    }
}
