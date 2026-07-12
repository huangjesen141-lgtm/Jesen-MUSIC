package com.mineradio.android.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Process-wide ExoPlayer so [MineradioViewModel] and [MineradioPlaybackService]
 * share one transport for MediaSession + UI control.
 */
object PlayerHolder {
    @Volatile
    private var player: ExoPlayer? = null

    @Synchronized
    @androidx.annotation.OptIn(UnstableApi::class)
    fun getOrCreate(context: Context): ExoPlayer {
        player?.let { return it }
        val app = context.applicationContext
        return ExoPlayer.Builder(app, BeatRenderersFactory(app)).build().also { player = it }
    }

    fun get(): ExoPlayer? = player

    @Synchronized
    fun release() {
        player?.release()
        player = null
    }
}
