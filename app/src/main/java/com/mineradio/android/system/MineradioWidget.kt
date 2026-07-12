package com.mineradio.android.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mineradio.android.MainActivity
import com.mineradio.android.R
import com.mineradio.android.player.PlaybackEngine

class MineradioWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREVIOUS -> {
                PlaybackEngine.ensureInitialized(context)
                val position = PlaybackEngine.player(context).currentPosition
                PlaybackEngine.playPrevious(position)
            }
            ACTION_PLAY_PAUSE -> {
                PlaybackEngine.ensureInitialized(context)
                PlaybackEngine.playPause()
            }
            ACTION_NEXT -> {
                PlaybackEngine.ensureInitialized(context)
                PlaybackEngine.playNext()
            }
            else -> return
        }
        publish(
            context,
            PlaybackEngine.snapshot(),
            PlaybackEngine.player(context).isPlaying,
        )
    }

    companion object {
        private const val ACTION_PREVIOUS = "com.mineradio.android.widget.PREVIOUS"
        private const val ACTION_PLAY_PAUSE = "com.mineradio.android.widget.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.mineradio.android.widget.NEXT"
        private const val PREFS = "widget_playback"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_PLAYING = "playing"

        fun publish(context: Context, snapshot: PlaybackEngine.Snapshot, isPlaying: Boolean) {
            val song = snapshot.currentSong
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TITLE, song?.name.orEmpty())
                .putString(KEY_ARTIST, song?.artist.orEmpty())
                .putBoolean(KEY_PLAYING, isPlaying)
                .apply()
            updateAll(context)
        }

        private fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MineradioWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_TITLE, "Jesen'MUSIC").orEmpty().ifBlank { "Jesen'MUSIC" }
            val artist = prefs.getString(KEY_ARTIST, "打开应用开始播放").orEmpty()
                .ifBlank { "打开应用开始播放" }
            val playing = prefs.getBoolean(KEY_PLAYING, false)
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.mineradio_widget)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)
                views.setTextViewText(R.id.widget_play_pause, if (playing) "Ⅱ" else "▶")
                views.setOnClickPendingIntent(R.id.widget_root, activityIntent(context))
                views.setOnClickPendingIntent(R.id.widget_previous, actionIntent(context, ACTION_PREVIOUS, 11))
                views.setOnClickPendingIntent(R.id.widget_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 12))
                views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 13))
                manager.updateAppWidget(id, views)
            }
        }

        private fun activityIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(context, MineradioWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
