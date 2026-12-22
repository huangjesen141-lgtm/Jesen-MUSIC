package com.mineradio.android.player

import com.mineradio.android.data.HomeDiscover
import com.mineradio.android.data.LoginStatus
import com.mineradio.android.data.Song
import com.mineradio.android.data.SongUrlInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStateTest {
    private val signedIn = MineradioUiState(
        loginStatus = LoginStatus(loggedIn = true, uid = 123),
        accountChecked = true,
    )
    private val track = Song("1", "Song", "Artist", "cover.jpg")

    @Test
    fun coldStartOnlyChecksAccountAndDoesNotFetchRadioOrRecommendations() {
        val initial = MineradioUiState()
        assertFalse(initial.showStage)
        assertFalse(initial.discoverOpen)
        assertEquals(setOf(HomeLoad.ACCOUNT), initial.pendingLoads())
        assertTrue(signedIn.pendingLoads().isEmpty())
        assertTrue(initial.copy(accountChecked = true).pendingLoads().isEmpty())
    }

    @Test
    fun radioNeedsExplicitTapAndDoesNotLoadOtherSections() {
        assertEquals(setOf(HomeLoad.WEATHER), signedIn.pendingLoads(HomeLoad.WEATHER))
        assertEquals(setOf(HomeLoad.PRIVATE_FM), signedIn.pendingLoads(HomeLoad.PRIVATE_FM))
        val guest = MineradioUiState(accountChecked = true)
        assertTrue(guest.pendingLoads(HomeLoad.PRIVATE_FM).isEmpty())
        assertEquals(setOf(HomeLoad.WEATHER), guest.pendingLoads(HomeLoad.WEATHER))
        val busy = signedIn.copy(weatherRadio = signedIn.weatherRadio.copy(loading = true))
        assertTrue(busy.pendingLoads(HomeLoad.WEATHER).isEmpty())
    }

    @Test
    fun discoveryTracksLoadedAndInFlightSectionsIndependently() {
        val open = signedIn.copy(discoverOpen = true)
        assertEquals(setOf(HomeLoad.DAILY, HomeLoad.PLAYLISTS, HomeLoad.LIKES), open.pendingLoads())
        val partial = open.copy(homeDiscover = HomeDiscover(dailyLoaded = true), likeBusy = true)
        assertEquals(setOf(HomeLoad.PLAYLISTS), partial.pendingLoads())
        val loading = partial.copy(homeDiscover = partial.homeDiscover.copy(playlistsLoading = true))
        assertTrue(loading.pendingLoads().isEmpty())
        assertEquals(setOf(HomeLoad.LIKES), signedIn.copy(currentSong = track).pendingLoads())
    }

    @Test
    fun emptyQueueDropsPreviousCoverStreamAndPanels() {
        val playing = signedIn.copy(likedSongIds = setOf(track.id)).withQueue(
            PlaybackEngine.Snapshot(
                queue = listOf(track), queueIndex = 0, currentSong = track,
                songUrlInfo = SongUrlInfo("stream", true, false, "standard"),
            ),
        )
        assertTrue(playing.showStage)
        assertTrue(playing.currentSongLiked)
        assertEquals("cover.jpg", playing.currentSong?.cover)
        val cleared = playing.copy(queueOpen = true).withQueue(PlaybackEngine.Snapshot())
        assertNull(cleared.currentSong)
        assertNull(cleared.songUrlInfo)
        assertFalse(cleared.currentSongLiked)
        assertFalse(cleared.showStage)
        assertFalse(cleared.queueOpen)
        assertTrue(cleared.queue.isEmpty())
        assertEquals(-1, cleared.queueIndex)
    }

    @Test
    fun stageStopsWhenPausedBackgroundedOrCovered() {
        val paused = signedIn.copy(currentSong = track)
        val playing = paused.copy(playback = paused.playback.copy(playing = true))
        assertTrue(playing.shouldAnimateStage(resumed = true))
        assertFalse(paused.shouldAnimateStage(resumed = true))
        assertFalse(playing.shouldAnimateStage(resumed = false))
        assertFalse(playing.copy(discoverOpen = true).shouldAnimateStage(resumed = true))
        assertFalse(playing.copy(queueOpen = true).shouldAnimateStage(resumed = true))
        assertFalse(playing.copy(currentSong = null).shouldAnimateStage(resumed = true))
    }

    @Test
    fun stageOnlyMountsForVisiblePlaybackPage() {
        val active = signedIn.copy(currentSong = track)
        assertTrue(active.showStage)
        assertFalse(active.copy(discoverOpen = true).showStage)
        for (page in AppPage.entries.filterNot { it == AppPage.HOME }) {
            assertFalse(active.copy(page = page).showStage)
        }
    }
}
