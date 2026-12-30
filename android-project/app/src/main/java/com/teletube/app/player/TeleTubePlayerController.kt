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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.RepeatModeState
import com.teletube.app.ui.theme.accentColorHexForKey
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
 * - Local files & Scoped Storage content:// URIs (Downloads/TeleTube)
 * - Direct online preview streams (YouTube HTTP streams before downloading)
 * - Telegram MP3/video streaming via TdLibStreamDataSource (partial-byte seeking, zero wait)
 * - Artwork metadata, accent tinting, fullscreen video & Picture-in-Picture flags
 * - Full queue management including long-press drag-and-drop reordering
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
                delay(350L)
            }
        }
    }

    fun playItem(
        item: LibraryEntry.MediaFile,
        queue: List<LibraryEntry.MediaFile> = listOf(item),
        isOnlinePreview: Boolean = false
    ) {
        val uri = when {
            item.contentUri != null -> item.contentUri
            item.file?.exists() == true -> android.net.Uri.fromFile(item.file)
            item.telegramRecord?.cachedLocalPath?.let { File(it).exists() } == true ->
                android.net.Uri.fromFile(File(item.telegramRecord.cachedLocalPath!!))
            item.telegramRecord != null -> TdLibStreamDataSource.buildUri(item.telegramRecord.fileId)
            !item.remoteStreamUrl.isNullOrBlank() -> android.net.Uri.parse(item.remoteStreamUrl)
            else -> {
                _state.update { it.copy(errorMessage = "No playable source available for ${item.name}.") }
                return
            }
        }

        val normalizedQueue = if (queue.any { it.id == item.id }) queue else listOf(item) + queue
        val idx = normalizedQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        val streamingCloud = uri.scheme == TdLibStreamDataSource.SCHEME || isOnlinePreview
        val cleanTitle = item.name.substringBeforeLast('.')
        val accentHex = accentColorHexForKey(cleanTitle)

        _state.update {
            it.copy(
                currentItem = item,
                queue = normalizedQueue,
                currentIndex = idx,
                isOnlinePreview = isOnlinePreview,
                streamingFromCloud = streamingCloud,
                artworkUrl = item.thumbnailUrl,
                accentColorHex = accentHex,
                isFullscreenVideo = if (!item.isVideo) false else it.isFullscreenVideo,
                errorMessage = null,
                positionMs = 0L
            )
        }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(cleanTitle)
            .setArtist(
                when {
                    !item.sourceChannelTitle.isNullOrBlank() -> item.sourceChannelTitle
                    isOnlinePreview -> "Online preview"
                    streamingCloud -> "Telegram Saved Messages"
                    else -> "TeleTube Library"
                }
            )
        if (!item.thumbnailUrl.isNullOrBlank()) {
            runCatching { metadataBuilder.setArtworkUri(android.net.Uri.parse(item.thumbnailUrl)) }
        }

        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(item.id)
            .setMediaMetadata(metadataBuilder.build())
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

    fun removeFromQueue(index: Int) {
        _state.update { cur ->
            if (index !in cur.queue.indices) return@update cur
            val mutable = cur.queue.toMutableList()
            val removed = mutable.removeAt(index)
            val newIndex = when {
                mutable.isEmpty() -> -1
                removed.id == cur.currentItem?.id -> cur.currentIndex.coerceIn(0, mutable.lastIndex)
                index < cur.currentIndex -> (cur.currentIndex - 1).coerceAtLeast(0)
                else -> cur.currentIndex
            }
            cur.copy(queue = mutable, currentIndex = newIndex)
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
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipBy(deltaMs: Long) {
        val dur = player.duration.coerceAtLeast(0L)
        val raw = player.currentPosition + deltaMs
        val next = if (dur > 0L) raw.coerceIn(0L, dur) else raw.coerceAtLeast(0L)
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

    fun setFullscreen(fullscreen: Boolean) {
        _state.update { it.copy(isFullscreenVideo = fullscreen) }
    }

    fun setInPipMode(inPip: Boolean) {
        _state.update { it.copy(inPipMode = inPip) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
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
