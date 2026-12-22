package com.mineradio.android.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.mineradio.android.MainActivity

/**
 * Foreground media path: owns a MediaSession around the shared ExoPlayer so leaving the
 * Compose UI does not tear down transport; system notification / Media controls can play/pause.
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class MineradioPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // Ensure process-scoped engine (and its STATE_ENDED auto-advance listener) is alive
        // even when the Activity/ViewModel has been destroyed.
        PlaybackEngine.ensureInitialized(this)
        val player = PlayerHolder.getOrCreate(this)
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true,
        )
        player.setHandleAudioBecomingNoisy(true)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Subsample during decode, before MediaSession retains the notification artwork.
        val artworkLoader = DataSourceBitmapLoader(
            DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get(),
            DefaultDataSource.Factory(this),
            null,
            SESSION_ART_SIDE,
        )
        mediaSession = MediaSession.Builder(this, player)
            .setBitmapLoader(CacheBitmapLoader(artworkLoader))
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            // Do not release the shared player here — ViewModel may still own UI lifecycle.
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
