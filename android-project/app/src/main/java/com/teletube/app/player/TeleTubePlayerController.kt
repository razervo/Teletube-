package com.teletube.app.player

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.RepeatModeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Unified Media3 controller supporting:
 * - Local files (Downloads/TeleTube)
 * - Direct online preview streams (YouTube HTTP streams before downloading)
 * - Telegram MP3/video streaming via TdLibStreamDataSource (partial-byte seeking, zero wait)
 * - Full queue management including drag-and-drop queue reordering
 */
@OptIn(UnstableApi::class)
class TeleTubePlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory { TeleTubeRoutingDataSource(appContext) }
        )
        .build()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var mediaController: MediaController? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = player.duration.coerceAtLeast(0L)
                    )
                }
                if (playbackState == Player.STATE_ENDED) {
                    handleTrackEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Unable to play this media."
                    )
                }
            }
        })

        // Connect to background MediaSessionService for lock-screen & notification controls
        runCatching {
            val token = SessionToken(appContext, ComponentName(appContext, TeleTubePlaybackService::class.java))
            val future = MediaController.Builder(appContext, token).buildAsync()
            future.addListener(
                { mediaController = runCatching { future.get() }.getOrNull() },
                ContextCompat.getMainExecutor(appContext)
            )
        }

        scope.launch {
            while (true) {
                if (player.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.coerceAtLeast(0L)
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    fun playItem(
        item: LibraryEntry.MediaFile,
        queue: List<LibraryEntry.MediaFile> = listOf(item),
        isOnlinePreview: Boolean = false
    ) {
        val uri = when {
            item.file?.exists() == true -> android.net.Uri.fromFile(item.file)
            item.contentUri != null -> item.contentUri
            item.telegramRecord?.cachedLocalPath?.let { File(it).exists() } == true ->
                android.net.Uri.fromFile(File(item.telegramRecord.cachedLocalPath!!))
            item.telegramRecord != null -> TdLibStreamDataSource.buildUri(item.telegramRecord.fileId)
            !item.remoteStreamUrl.isNullOrBlank() -> android.net.Uri.parse(item.remoteStreamUrl)
            else -> {
                _state.update { it.copy(errorMessage = "No playable source available for ${item.name}.") }
                return
            }
        }

        val idx = queue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        val streamingCloud = uri.scheme == TdLibStreamDataSource.SCHEME || isOnlinePreview

        _state.update {
            it.copy(
                currentItem = item,
                queue = queue,
                currentIndex = idx,
                isOnlinePreview = isOnlinePreview,
                streamingFromCloud = streamingCloud,
                errorMessage = null,
                positionMs = 0L
            )
        }

        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(item.id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.name.substringBeforeLast('.'))
                    .setArtist(if (streamingCloud) "Streaming online" else "TeleTube Library")
                    .build()
            )
            .build()

        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    fun addToQueue(item: LibraryEntry.MediaFile) {
        _state.update { cur ->
            if (cur.queue.any { it.id == item.id }) cur
            else cur.copy(queue = cur.queue + item)
        }
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        _state.update { cur ->
            if (fromIndex !in cur.queue.indices || toIndex !in cur.queue.indices || fromIndex == toIndex) return@update cur
            val mutable = cur.queue.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            val newCurrentIndex = cur.currentItem?.let { current ->
                mutable.indexOfFirst { it.id == current.id }
            } ?: cur.currentIndex
            cur.copy(queue = mutable, currentIndex = newCurrentIndex)
        }
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipBy(deltaMs: Long) {
        val next = (player.currentPosition + deltaMs).coerceIn(0L, player.duration.coerceAtLeast(0L))
        seekTo(next)
    }

    fun skipNext() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        val nextIndex = if (cur.shuffleEnabled && cur.queue.size > 1) {
            cur.queue.indices.filter { it != cur.currentIndex }.random()
        } else {
            (cur.currentIndex + 1) % cur.queue.size
        }
        playItem(cur.queue[nextIndex], cur.queue)
    }

    fun skipPrevious() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        if (player.currentPosition > 4000L) {
            seekTo(0L)
            return
        }
        val prevIndex = if (cur.currentIndex - 1 < 0) cur.queue.lastIndex else cur.currentIndex - 1
        playItem(cur.queue[prevIndex], cur.queue)
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        _state.update {
            val next = when (it.repeatMode) {
                RepeatModeState.OFF -> RepeatModeState.ALL
                RepeatModeState.ALL -> RepeatModeState.ONE
                RepeatModeState.ONE -> RepeatModeState.OFF
            }
            it.copy(repeatMode = next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        _state.update { it.copy(playbackSpeed = speed) }
    }

    private fun handleTrackEnded() {
        val cur = _state.value
        when (cur.repeatMode) {
            RepeatModeState.ONE -> {
                seekTo(0L)
                player.play()
            }
            RepeatModeState.ALL -> skipNext()
            RepeatModeState.OFF -> {
                if (cur.currentIndex in 0 until cur.queue.lastIndex) {
                    skipNext()
                }
            }
        }
    }

    fun release() {
        mediaController?.release()
        player.release()
    }
}
