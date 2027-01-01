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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.AudioEqPreset
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.RepeatModeState
import com.teletube.app.storage.PlaybackCacheManager
import com.teletube.app.ui.theme.accentColorHexForKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
 * - Artwork metadata, accent tinting, synced lyrics, 5-band EQ + bass boost
 * - Smart Play Next queue, Auto Radio mode, fullscreen video & Picture-in-Picture flags
 * - Shared ExoPlayer instance wired to TeleTubePlaybackService for lock-screen & Bluetooth controls
 */
@OptIn(UnstableApi::class)
class TeleTubePlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = TeleTubePreferences(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioEffects = AudioEffectsManager()

    val player: ExoPlayer = TeleTubePlayerHolder.getOrCreate(appContext)

    private val initialDsp = prefs.getAudioDspSettings()
    private val initialEqEnabled = initialDsp.eqEnabled
    private val initialEqPreset = initialDsp.eqPreset
    private val initialEqBands = initialDsp.eqBands
    private val initialBassBoost = initialDsp.bassBoost
    private val initialAutoRadio = prefs.getAutoRadioEnabled()

    private val _state = MutableStateFlow(
        PlaybackUiState(
            autoRadioEnabled = initialAutoRadio,
            eqEnabled = initialEqEnabled,
            eqPreset = initialEqPreset,
            eqBands = initialEqBands,
            bassBoost = initialBassBoost,
            gaplessEnabled = initialDsp.gaplessEnabled,
            crossfadeSeconds = initialDsp.crossfadeSeconds,
            skipSilenceEnabled = initialDsp.skipSilenceEnabled,
            normalizeLoudnessEnabled = initialDsp.normalizeLoudnessEnabled,
            targetLoudnessMb = initialDsp.targetLoudnessMb
        )
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var mediaController: MediaController? = null
    private var lyricsJob: Job? = null
    private var libraryPool: List<LibraryEntry.MediaFile> = emptyList()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId > 0 && player.playbackState == Player.STATE_READY) {
                audioEffects.attachToSession(audioSessionId)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val safeDuration = runCatching { player.duration.coerceAtLeast(0L) }.getOrDefault(0L)
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = safeDuration
                )
            }
            if (playbackState == Player.STATE_READY) {
                val sessionId = runCatching { player.audioSessionId }.getOrDefault(0)
                if (sessionId > 0) {
                    audioEffects.attachToSession(sessionId)
                }
            } else if (playbackState == Player.STATE_ENDED) {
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
    }

    init {
        audioEffects.applySettings(
            enabled = initialEqEnabled,
            bands = initialEqBands,
            bassBoostAmount = initialBassBoost,
            normalizeLoudnessEnabled = initialDsp.normalizeLoudnessEnabled,
            targetLoudnessMb = initialDsp.targetLoudnessMb
        )
        runCatching { player.skipSilenceEnabled = initialDsp.skipSilenceEnabled }

        TeleTubePlayerHolder.onSkipNext = { skipNext() }
        TeleTubePlayerHolder.onSkipPrevious = { skipPrevious() }

        player.addListener(playerListener)

        // Connect to background MediaSessionService for lock-screen & Bluetooth controls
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
                val endAt = _state.value.sleepTimerEndsAtMs
                if (endAt != null && System.currentTimeMillis() >= endAt) {
                    runCatching { player.pause() }
                    _state.update { it.copy(sleepTimerMinutes = null, sleepTimerEndsAtMs = null) }
                }
                runCatching {
                    if (player.isPlaying || _state.value.isBuffering) {
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val dur = player.duration.coerceAtLeast(0L)
                        val xfadeSec = _state.value.crossfadeSeconds
                        if (xfadeSec > 0 && dur > xfadeSec * 1000L + 2000L) {
                            val remainingMs = dur - pos
                            val xfadeMs = xfadeSec * 1000L
                            val targetVol = when {
                                remainingMs in 1..xfadeMs -> (remainingMs.toFloat() / xfadeMs).coerceIn(0.08f, 1f)
                                pos in 0..minOf(xfadeMs, 2500L) -> (pos.toFloat() / minOf(xfadeMs, 2500L).coerceAtLeast(1L)).coerceIn(0.25f, 1f)
                                else -> 1f
                            }
                            player.volume = targetVol
                        } else if (player.volume != 1f) {
                            player.volume = 1f
                        }
                        _state.update {
                            it.copy(
                                positionMs = pos,
                                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                                durationMs = dur
                            )
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    fun updateLibraryPool(items: List<LibraryEntry.MediaFile>) {
        libraryPool = items
    }

    fun playItem(
        item: LibraryEntry.MediaFile,
        queue: List<LibraryEntry.MediaFile> = listOf(item),
        isOnlinePreview: Boolean = false
    ) {
        val uri = runCatching {
            when {
                item.contentUri != null -> item.contentUri
                item.file?.let { it.exists() && it.length() > 0L } == true ->
                    android.net.Uri.fromFile(item.file)
                item.telegramRecord?.cachedLocalPath?.let { path ->
                    val f = File(path)
                    f.exists() && f.length() > 0L
                } == true ->
                    android.net.Uri.fromFile(File(item.telegramRecord!!.cachedLocalPath!!))
                item.telegramRecord != null && item.telegramRecord.fileId > 0 ->
                    TdLibStreamDataSource.buildUri(item.telegramRecord.fileId)
                !item.remoteStreamUrl.isNullOrBlank() -> {
                    val trimmed = item.remoteStreamUrl.trim()
                    if (trimmed.startsWith("/")) android.net.Uri.fromFile(File(trimmed))
                    else android.net.Uri.parse(trimmed)
                }
                else -> null
            }
        }.getOrNull()

        if (uri == null) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "No playable source available for \"${item.name}\". File may have been moved or deleted."
                )
            }
            return
        }

        val normalizedQueue = if (queue.any { it.id == item.id }) queue else listOf(item) + queue
        val idx = normalizedQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        val streamingCloud = uri.scheme == TdLibStreamDataSource.SCHEME || isOnlinePreview
        val cleanTitle = item.name.substringBeforeLast('.').ifBlank { item.name }
        val accentHex = accentColorHexForKey(cleanTitle)
        val trackChanged = _state.value.currentItem?.id != item.id

        _state.update {
            it.copy(
                currentItem = item,
                queue = normalizedQueue,
                currentIndex = idx,
                isOnlinePreview = isOnlinePreview,
                streamingFromCloud = streamingCloud,
                isBuffering = true,
                artworkUrl = item.thumbnailUrl,
                accentColorHex = accentHex,
                isFullscreenVideo = if (!item.isVideo) false else it.isFullscreenVideo,
                lyrics = if (trackChanged) null else it.lyrics,
                lyricsLoading = if (trackChanged) false else it.lyricsLoading,
                errorMessage = null,
                positionMs = 0L
            )
        }

        if (streamingCloud) {
            val protected = buildSet {
                item.file?.absolutePath?.let(::add)
                item.telegramRecord?.cachedLocalPath?.let(::add)
            }
            PlaybackCacheManager.enforceLimitAsync(
                context = appContext,
                limitMb = prefs.getPlaybackCacheLimitMb(),
                protectedPaths = protected
            )
        }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(cleanTitle)
            .setAlbumTitle(item.albumName)
            .setArtist(
                when {
                    !item.sourceChannelTitle.isNullOrBlank() -> item.sourceChannelTitle
                    !item.albumName.isNullOrBlank() -> item.albumName
                    isOnlinePreview -> "Online preview"
                    streamingCloud -> "TeleTube Cloud"
                    else -> "TeleTube Library"
                }
            )
        val rawArt = item.thumbnailUrl?.trim()
        if (!rawArt.isNullOrBlank()) {
            runCatching {
                val artUri = if (rawArt.startsWith("/")) {
                    android.net.Uri.fromFile(File(rawArt))
                } else {
                    android.net.Uri.parse(rawArt)
                }
                metadataBuilder.setArtworkUri(artUri)
            }
        }

        val playOutcome = runCatching {
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setMediaId(item.id)
                .setMediaMetadata(metadataBuilder.build())
                .build()

            player.setMediaItem(mediaItem)
            player.prepare()
            player.play()
        }

        if (playOutcome.isFailure) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = playOutcome.exceptionOrNull()?.localizedMessage ?: "Failed to start playback."
                )
            }
            return
        }

        if (trackChanged) {
            scope.launch(Dispatchers.IO) {
                prefs.recordTrackPlay(
                    itemId = item.id,
                    title = cleanTitle,
                    artist = item.sourceChannelTitle ?: item.albumName.orEmpty(),
                    listenedMs = (item.durationSeconds ?: 0L) * 1000L
                )
            }
        }

        if (trackChanged && !item.isVideo) {
            loadLyricsForCurrent()
        } else if (trackChanged) {
            lyricsJob?.cancel()
        }
    }

    fun loadLyricsForCurrent() {
        val item = _state.value.currentItem ?: return
        lyricsJob?.cancel()
        _state.update { it.copy(lyricsLoading = true, lyrics = null) }
        lyricsJob = scope.launch {
            val loaded = runCatching { LyricsRepository.loadLyrics(appContext, item) }.getOrNull()
            if (_state.value.currentItem?.id == item.id) {
                _state.update { it.copy(lyrics = loaded, lyricsLoading = false) }
            }
        }
    }

    fun playNext(item: LibraryEntry.MediaFile) {
        _state.update { cur ->
            if (cur.currentItem?.id == item.id) return@update cur
            val mutable = cur.queue.toMutableList()
            val existingIdx = mutable.indexOfFirst { it.id == item.id }
            var currentIdx = cur.currentIndex
            if (existingIdx >= 0) {
                mutable.removeAt(existingIdx)
                if (existingIdx < currentIdx) currentIdx -= 1
            }
            val insertAt = (currentIdx + 1).coerceIn(0, mutable.size)
            mutable.add(insertAt, item)
            cur.copy(queue = mutable, currentIndex = currentIdx)
        }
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
        runCatching {
            val curItem = _state.value.currentItem
            if (player.mediaItemCount == 0 && curItem != null) {
                playItem(curItem, _state.value.queue, _state.value.isOnlinePreview)
                return
            }
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.play()
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = err.localizedMessage ?: "Unable to toggle playback."
                )
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        runCatching {
            player.seekTo(clamped)
            _state.update { it.copy(positionMs = clamped) }
        }
    }

    fun skipBy(deltaMs: Long) {
        val dur = runCatching { player.duration.coerceAtLeast(0L) }.getOrDefault(0L)
        val raw = runCatching { player.currentPosition }.getOrDefault(0L) + deltaMs
        val next = if (dur > 0L) raw.coerceIn(0L, dur) else raw.coerceAtLeast(0L)
        seekTo(next)
    }

    fun skipNext() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        cur.currentItem?.let { current ->
            if (cur.positionMs < 20_000L) {
                scope.launch(Dispatchers.IO) { prefs.recordTrackSkip(current.id) }
            }
        }
        if (cur.shuffleEnabled && cur.queue.size > 1) {
            val nextIndex = cur.queue.indices.filter { it != cur.currentIndex }.random()
            playItem(cur.queue[nextIndex], cur.queue)
            return
        }
        val atEnd = cur.currentIndex >= cur.queue.lastIndex
        if (atEnd && cur.repeatMode == RepeatModeState.OFF && cur.autoRadioEnabled) {
            if (playNextRadioRecommendation(cur)) return
        }
        val nextIndex = (cur.currentIndex + 1) % cur.queue.size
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

    fun toggleAutoRadio() {
        val next = !_state.value.autoRadioEnabled
        prefs.setAutoRadioEnabled(next)
        _state.update { it.copy(autoRadioEnabled = next) }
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
        val clamped = speed.coerceIn(0.25f, 3.0f)
        runCatching { player.setPlaybackSpeed(clamped) }
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setSleepTimer(minutes: Int?) {
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerMinutes = null, sleepTimerEndsAtMs = null) }
        } else {
            _state.update {
                it.copy(
                    sleepTimerMinutes = minutes,
                    sleepTimerEndsAtMs = System.currentTimeMillis() + minutes * 60_000L
                )
            }
        }
    }

    // --- Audio DSP: Gapless, Crossfade, Skip Silence, Loudness, Equalizer & Bass Boost ---

    fun setGaplessEnabled(enabled: Boolean) {
        _state.update { cur ->
            val updated = cur.copy(gaplessEnabled = enabled)
            persistDsp(updated)
            updated
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        if (clamped == 0) runCatching { player.volume = 1f }
        _state.update { cur ->
            val updated = cur.copy(crossfadeSeconds = clamped)
            persistDsp(updated)
            updated
        }
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        runCatching { player.skipSilenceEnabled = enabled }
        _state.update { cur ->
            val updated = cur.copy(skipSilenceEnabled = enabled)
            persistDsp(updated)
            updated
        }
    }

    fun setNormalizeLoudnessEnabled(enabled: Boolean) {
        _state.update { cur ->
            audioEffects.applySettings(
                enabled = cur.eqEnabled,
                bands = cur.eqBands,
                bassBoostAmount = cur.bassBoost,
                normalizeLoudnessEnabled = enabled,
                targetLoudnessMb = cur.targetLoudnessMb
            )
            val updated = cur.copy(normalizeLoudnessEnabled = enabled)
            persistDsp(updated)
            updated
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        prefs.setEqEnabled(enabled)
        _state.update { cur ->
            audioEffects.applySettings(enabled, cur.eqBands, cur.bassBoost, cur.normalizeLoudnessEnabled, cur.targetLoudnessMb)
            cur.copy(eqEnabled = enabled)
        }
    }

    fun setEqPreset(preset: AudioEqPreset) {
        val nextBands = if (preset == AudioEqPreset.CUSTOM) _state.value.eqBands else preset.bands
        val nextBass = if (preset == AudioEqPreset.CUSTOM) _state.value.bassBoost else preset.bassBoost
        prefs.setEqPreset(preset)
        prefs.setEqBands(nextBands)
        prefs.setBassBoost(nextBass)
        _state.update { cur ->
            val enableEq = if (preset != AudioEqPreset.FLAT) true else cur.eqEnabled
            if (enableEq != cur.eqEnabled) prefs.setEqEnabled(enableEq)
            audioEffects.applySettings(enableEq, nextBands, nextBass, cur.normalizeLoudnessEnabled, cur.targetLoudnessMb)
            cur.copy(eqEnabled = enableEq, eqPreset = preset, eqBands = nextBands, bassBoost = nextBass)
        }
    }

    fun setEqBand(index: Int, value: Float) {
        if (index !in 0..4) return
        val clamped = value.coerceIn(-1f, 1f)
        _state.update { cur ->
            val nextBands = cur.eqBands.toMutableList().apply {
                while (size < 5) add(0f)
                this[index] = clamped
            }
            prefs.setEqPreset(AudioEqPreset.CUSTOM)
            prefs.setEqBands(nextBands)
            if (!cur.eqEnabled) prefs.setEqEnabled(true)
            audioEffects.applySettings(true, nextBands, cur.bassBoost, cur.normalizeLoudnessEnabled, cur.targetLoudnessMb)
            cur.copy(eqEnabled = true, eqPreset = AudioEqPreset.CUSTOM, eqBands = nextBands)
        }
    }

    fun setBassBoost(amount: Float) {
        val clamped = amount.coerceIn(0f, 1f)
        prefs.setBassBoost(clamped)
        _state.update { cur ->
            val enableEq = if (clamped > 0.02f) true else cur.eqEnabled
            if (enableEq != cur.eqEnabled) prefs.setEqEnabled(enableEq)
            audioEffects.applySettings(enableEq, cur.eqBands, clamped, cur.normalizeLoudnessEnabled, cur.targetLoudnessMb)
            cur.copy(eqEnabled = enableEq, bassBoost = clamped)
        }
    }

    private fun persistDsp(cur: PlaybackUiState) {
        prefs.saveAudioDspSettings(
            com.teletube.app.model.AudioDspSettings(
                gaplessEnabled = cur.gaplessEnabled,
                crossfadeSeconds = cur.crossfadeSeconds,
                skipSilenceEnabled = cur.skipSilenceEnabled,
                normalizeLoudnessEnabled = cur.normalizeLoudnessEnabled,
                targetLoudnessMb = cur.targetLoudnessMb,
                eqEnabled = cur.eqEnabled,
                eqPreset = cur.eqPreset,
                eqBands = cur.eqBands,
                bassBoost = cur.bassBoost
            )
        )
    }

    fun updateItemAfterRename(oldId: String, updated: LibraryEntry.MediaFile) {
        _state.update { cur ->
            val newQueue = cur.queue.map { if (it.id == oldId) updated else it }
            val newCurrent = if (cur.currentItem?.id == oldId) updated else cur.currentItem
            cur.copy(currentItem = newCurrent, queue = newQueue)
        }
    }

    fun removeItemFromState(itemId: String) {
        _state.update { cur ->
            val newQueue = cur.queue.filterNot { it.id == itemId }
            if (cur.currentItem?.id == itemId) {
                player.stop()
                lyricsJob?.cancel()
                cur.copy(
                    currentItem = null,
                    queue = newQueue,
                    currentIndex = -1,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    lyrics = null,
                    lyricsLoading = false
                )
            } else {
                val newIdx = cur.currentItem?.let { c -> newQueue.indexOfFirst { it.id == c.id } } ?: -1
                cur.copy(queue = newQueue, currentIndex = newIdx)
            }
        }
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

    fun showPlaybackError(message: String) {
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = message
            )
        }
    }

    fun startResolvingPreview() {
        _state.update {
            it.copy(
                isBuffering = true,
                errorMessage = null
            )
        }
    }

    private fun pickRadioCandidate(cur: PlaybackUiState): LibraryEntry.MediaFile? {
        val current = cur.currentItem ?: return null
        val inQueueIds = cur.queue.map { it.id }.toSet()
        val unplayed = libraryPool.filter { it.id !in inQueueIds && it.id != current.id }
        val candidates = if (unplayed.isNotEmpty()) unplayed else libraryPool.filter { it.id != current.id }
        if (candidates.isEmpty()) return null

        return candidates.maxByOrNull { cand ->
            var score = 0
            if (cand.isVideo == current.isVideo) score += 20
            if (!current.albumName.isNullOrBlank() && cand.albumName.equals(current.albumName, true)) score += 35
            if (!current.sourceChannelTitle.isNullOrBlank() && cand.sourceChannelTitle.equals(current.sourceChannelTitle, true)) score += 25
            if (cand.folderId != null && cand.folderId == current.folderId) score += 15
            if (cand.extension.equals(current.extension, true)) score += 8
            if (cand.tags.isNotEmpty() && cand.tags.any { t -> current.tags.contains(t) }) score += 18
            score
        }
    }

    private fun playNextRadioRecommendation(cur: PlaybackUiState): Boolean {
        val candidate = pickRadioCandidate(cur) ?: return false
        val updatedQueue = if (cur.queue.any { it.id == candidate.id }) cur.queue else cur.queue + candidate
        playItem(candidate, updatedQueue)
        return true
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
                } else if (cur.autoRadioEnabled) {
                    playNextRadioRecommendation(cur)
                }
            }
        }
    }

    fun release() {
        lyricsJob?.cancel()
        audioEffects.release()
        player.removeListener(playerListener)
        TeleTubePlayerHolder.onSkipNext = null
        TeleTubePlayerHolder.onSkipPrevious = null
        mediaController?.release()
    }
}
