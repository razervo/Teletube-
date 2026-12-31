package com.teletube.app.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Holds a single shared ExoPlayer instance used by both the in-app player UI
 * and TeleTubePlaybackService so lock-screen, notification, and Bluetooth AVRCP
 * controls always drive the exact active track and playback position.
 */
@OptIn(UnstableApi::class)
object TeleTubePlayerHolder {

    @Volatile
    private var sharedPlayer: ExoPlayer? = null

    @Volatile
    var onSkipNext: (() -> Unit)? = null

    @Volatile
    var onSkipPrevious: (() -> Unit)? = null

    @Synchronized
    fun getOrCreate(context: Context): ExoPlayer {
        sharedPlayer?.let { return it }
        val appContext = context.applicationContext
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val fastLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 10_000,
                /* maxBufferMs = */ 35_000,
                /* bufferForPlaybackMs = */ 800,
                /* bufferForPlaybackAfterRebufferMs = */ 1_800
            )
            .build()
        val hasWakeLockPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WAKE_LOCK
        ) == PackageManager.PERMISSION_GRANTED
        return ExoPlayer.Builder(appContext)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .apply {
                if (hasWakeLockPermission) {
                    setWakeMode(C.WAKE_MODE_NETWORK)
                }
            }
            .setLoadControl(fastLoadControl)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory { TeleTubeRoutingDataSource(appContext) }
            )
            .build()
            .also { sharedPlayer = it }
    }
}
