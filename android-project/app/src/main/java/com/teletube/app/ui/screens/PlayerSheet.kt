package com.teletube.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.RepeatModeState
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.dragReorderItem
import com.teletube.app.ui.components.formatClockMs
import com.teletube.app.ui.components.rememberDragReorderState
import com.teletube.app.ui.theme.accentColorForHex

@Composable
fun MiniPlayerBar(
    state: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val item = state.currentItem ?: return
    val accent = accentColorForHex(state.accentColorHex)
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onOpenPlayer() },
        color = surface,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.background(
                Brush.horizontalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.28f),
                        surface.copy(alpha = 0.96f)
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkThumb(
                    title = item.name.substringBeforeLast('.'),
                    thumbnailUrl = state.artworkUrl ?: item.thumbnailUrl,
                    isVideo = item.isVideo,
                    size = 40.dp,
                    cornerRadius = 9.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name.substringBeforeLast('.'),
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            state.isBuffering -> "Buffering..."
                            state.isOnlinePreview -> "Online preview"
                            state.streamingFromCloud -> "Telegram stream"
                            state.isPlaying -> "Playing offline"
                            else -> "Paused"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = onSurface
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        Icons.Outlined.SkipNext,
                        contentDescription = "Next",
                        tint = muted
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = onSurface.copy(alpha = 0.08f)
            )
        }
    }
}

@Composable
fun PlayerTabScreen(
    player: ExoPlayer,
    state: PlaybackUiState,
    recentItems: List<LibraryEntry.MediaFile>,
    onPlayItem: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onReorderQueue: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onDismissError: () -> Unit
) {
    val item = state.currentItem
    val bg = MaterialTheme.colorScheme.background
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = accentColorForHex(state.accentColorHex)

    // Dedicated Picture-in-Picture minimal surface (no controls/chrome)
    if (state.inPipMode && item != null && item.isVideo) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = player
                    }
                },
                update = { view -> view.player = player },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // Fullscreen Video Mode with tap-to-toggle transport overlay
    if (state.isFullscreenVideo && item != null && item.isVideo) {
        var controlsVisible by remember { mutableStateOf(true) }
        val maxDur = state.durationMs.coerceAtLeast(1L).toFloat()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { controlsVisible = !controlsVisible }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = player
                    }
                },
                update = { view -> view.player = player },
                modifier = Modifier.fillMaxSize()
            )

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.name.substringBeforeLast('.'),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onEnterPip) {
                            Icon(Icons.Outlined.PictureInPictureAlt, "Picture-in-Picture", tint = Color.White)
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(Icons.Outlined.FullscreenExit, "Exit fullscreen", tint = Color.White)
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onSkipBy(-10_000L) }) {
                            Icon(Icons.Outlined.Replay10, "Back 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable { onTogglePlay() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                "Play or pause",
                                tint = Color.Black,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        IconButton(onClick = { onSkipBy(10_000L) }) {
                            Icon(Icons.Outlined.Forward10, "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                        Slider(
                            value = state.positionMs.toFloat().coerceIn(0f, maxDur),
                            onValueChange = { onSeek(it.toLong()) },
                            valueRange = 0f..maxDur,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatClockMs(state.positionMs), color = Color.White, style = MaterialTheme.typography.labelSmall)
                            Text(formatClockMs(state.durationMs), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        return
    }

    val dragState = rememberDragReorderState(
        itemCountProvider = { state.queue.size },
        onMove = onReorderQueue,
        estimatedRowHeightPx = 136f
    )

    val gradientWash = Brush.verticalGradient(
        colors = listOf(
            accent.copy(alpha = 0.42f),
            accent.copy(alpha = 0.14f),
            bg
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .background(gradientWash)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Now Playing",
                            style = MaterialTheme.typography.headlineSmall,
                            color = onBg,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        )
                        if (item != null) {
                            Text(
                                text = when {
                                    state.isOnlinePreview -> "Online preview · Not saved"
                                    state.streamingFromCloud -> "Streaming · Telegram"
                                    else -> "Offline · ${item.displayPath ?: "Downloads/TeleTube"}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item?.isVideo == true) {
                        IconButton(onClick = onEnterPip) {
                            Icon(Icons.Outlined.PictureInPictureAlt, "Picture-in-Picture", tint = onBg)
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(Icons.Outlined.Fullscreen, "Fullscreen video", tint = onBg)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            if (item == null) {
                item {
                    Text(
                        text = "Nothing playing yet. Search YouTube or Telegram channels, or pick a file from your Library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                    Spacer(Modifier.height(18.dp))
                    if (recentItems.isNotEmpty()) {
                        Text(
                            text = "Recently in Library",
                            style = MaterialTheme.typography.labelMedium,
                            color = muted,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
                itemsIndexed(recentItems.take(12), key = { _, it -> it.id }) { _, media ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayItem(media, recentItems) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkThumb(
                            title = media.name.substringBeforeLast('.'),
                            thumbnailUrl = media.thumbnailUrl,
                            isVideo = media.isVideo,
                            size = 44.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                media.name.substringBeforeLast('.'),
                                style = MaterialTheme.typography.bodyMedium,
                                color = onBg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                media.sourceChannelTitle ?: if (media.isCloudOnly) "Telegram Saved" else "Local file",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                        }
                        Icon(Icons.Outlined.PlayArrow, "Play", tint = onBg)
                    }
                    HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                }
                return@LazyColumn
            }

            if (state.errorMessage != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, "Dismiss", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Artwork or Video viewport
            item {
                if (item.isVideo) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    this.player = player
                                }
                            },
                            update = { view -> view.player = player },
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            IconButton(onClick = onEnterPip, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.PictureInPictureAlt, "PiP", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Fullscreen, "Fullscreen", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                } else {
                    val artUrl = state.artworkUrl ?: item.thumbnailUrl
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                            .aspectRatio(1f)
                            .shadow(18.dp, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.95f),
                                        accent.copy(alpha = 0.45f),
                                        Color(0xFF101016)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ArtworkThumb(
                            title = item.name.substringBeforeLast('.'),
                            thumbnailUrl = null,
                            isVideo = false,
                            size = 136.dp,
                            cornerRadius = 28.dp
                        )
                        if (!artUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = artUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (state.isBuffering) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = item.name.substringBeforeLast('.'),
                    style = MaterialTheme.typography.titleLarge,
                    color = onBg,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.sourceChannelTitle
                        ?: if (item.isVideo) "MP4 Video" else "${item.extension.uppercase()} Audio",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(14.dp))
                val maxDur = state.durationMs.coerceAtLeast(1L).toFloat()
                Slider(
                    value = state.positionMs.toFloat().coerceIn(0f, maxDur),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..maxDur,
                    colors = SliderDefaults.colors(
                        thumbColor = onBg,
                        activeTrackColor = onBg,
                        inactiveTrackColor = onBg.copy(alpha = 0.16f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatClockMs(state.positionMs), style = MaterialTheme.typography.labelSmall, color = muted)
                    Text(formatClockMs(state.durationMs), style = MaterialTheme.typography.labelSmall, color = muted)
                }

                Spacer(Modifier.height(8.dp))
                // Bold Spotify-style transport bar with -10s / +10s
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Outlined.Shuffle,
                            "Shuffle",
                            tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.secondary else muted
                        )
                    }
                    IconButton(onClick = { onSkipBy(-10_000L) }) {
                        Icon(Icons.Outlined.Replay10, "Back 10 seconds", tint = onBg, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = onPrev) {
                        Icon(Icons.Outlined.SkipPrevious, "Previous", tint = onBg, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(primary)
                            .clickable { onTogglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = onPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Outlined.SkipNext, "Next", tint = onBg, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { onSkipBy(10_000L) }) {
                        Icon(Icons.Outlined.Forward10, "Forward 10 seconds", tint = onBg, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            if (state.repeatMode == RepeatModeState.ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                            contentDescription = state.repeatMode.label,
                            tint = if (state.repeatMode != RepeatModeState.OFF) MaterialTheme.colorScheme.secondary else muted
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        val active = state.playbackSpeed == speed
                        TextButton(
                            onClick = { onSetSpeed(speed) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "${speed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.secondary else muted,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Up Next (${state.queue.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = onBg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Hold & drag to reorder",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            itemsIndexed(state.queue, key = { idx, q -> "${q.id}_$idx" }) { idx, q ->
                val isCurrent = idx == state.currentIndex
                val isDragging = dragState.draggingIndex == idx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragReorderItem(idx, dragState)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                isDragging -> MaterialTheme.colorScheme.surfaceVariant
                                isCurrent -> onBg.copy(alpha = 0.08f)
                                else -> Color.Transparent
                            }
                        )
                        .clickable { onPlayItem(q, state.queue) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.DragHandle,
                        "Hold to reorder",
                        tint = if (isDragging) onBg else muted.copy(alpha = 0.65f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    ArtworkThumb(
                        title = q.name.substringBeforeLast('.'),
                        thumbnailUrl = q.thumbnailUrl,
                        isVideo = q.isVideo,
                        size = 38.dp,
                        cornerRadius = 8.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            q.name.substringBeforeLast('.'),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrent) MaterialTheme.colorScheme.secondary else onBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            q.sourceChannelTitle ?: if (q.isCloudOnly) "Telegram" else "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (idx > 0) {
                        IconButton(onClick = { onReorderQueue(idx, idx - 1) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Outlined.ArrowUpward, "Move up", modifier = Modifier.size(15.dp), tint = muted)
                        }
                    }
                    if (idx < state.queue.lastIndex) {
                        IconButton(onClick = { onReorderQueue(idx, idx + 1) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Outlined.ArrowDownward, "Move down", modifier = Modifier.size(15.dp), tint = muted)
                        }
                    }
                    if (!isCurrent) {
                        IconButton(onClick = { onRemoveFromQueue(idx) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Outlined.Close, "Remove from queue", modifier = Modifier.size(15.dp), tint = muted)
                        }
                    }
                }
            }
        }
    }
}
