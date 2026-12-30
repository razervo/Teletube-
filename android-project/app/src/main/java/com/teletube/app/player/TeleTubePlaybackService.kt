package com.teletube.app.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.teletube.app.MainActivity

/**
 * Background Media3 playback service attached to the single shared ExoPlayer instance
 * in TeleTubePlayerHolder so lock-screen, notification, Wear OS, and Bluetooth AVRCP
 * controls always drive the exact active track, queue, and Auto Radio.
 */
@OptIn(UnstableApi::class)
class TeleTubePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val basePlayer = TeleTubePlayerHolder.getOrCreate(this)
        val sessionPlayer = object : ForwardingPlayer(basePlayer) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands()
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_BACK)
                    .add(Player.COMMAND_SEEK_FORWARD)
                    .build()
            }

            override fun hasNextMediaItem(): Boolean = true

            override fun hasPreviousMediaItem(): Boolean = true

            override fun seekToNext() {
                val handler = TeleTubePlayerHolder.onSkipNext
                if (handler != null) handler() else super.seekToNext()
            }

            override fun seekToNextMediaItem() {
                val handler = TeleTubePlayerHolder.onSkipNext
                if (handler != null) handler() else super.seekToNextMediaItem()
            }

            override fun seekToPrevious() {
                val handler = TeleTubePlayerHolder.onSkipPrevious
                if (handler != null) handler() else super.seekToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                val handler = TeleTubePlayerHolder.onSkipPrevious
                if (handler != null) handler() else super.seekToPreviousMediaItem()
            }

            override fun seekBack() {
                val target = (currentPosition - 10_000L).coerceAtLeast(0L)
                seekTo(target)
            }

            override fun seekForward() {
                val dur = duration.coerceAtLeast(0L)
                val raw = currentPosition + 10_000L
                seekTo(if (dur > 0L) raw.coerceAtMost(dur) else raw)
            }
        }

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // Only release the MediaSession wrapper; the shared ExoPlayer lives in TeleTubePlayerHolder
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
