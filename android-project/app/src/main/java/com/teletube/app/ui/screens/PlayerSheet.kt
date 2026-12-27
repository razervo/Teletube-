package com.teletube.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.RepeatModeState
import com.teletube.app.ui.theme.AlabasterPrimary
import com.teletube.app.ui.theme.ObsidianCanvas
import com.teletube.app.ui.theme.ObsidianSurface
import com.teletube.app.ui.theme.PlatinumMuted

@Composable
fun MiniPlayerBar(
    state: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val item = state.currentItem ?: return
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenPlayer() },
        color = ObsidianSurface
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.MusicNote, null, tint = AlabasterPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name.substringBeforeLast('.'),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.isOnlinePreview) "Streaming online" else if (state.isPlaying) "Playing" else "Paused",
                        style = MaterialTheme.typography.labelSmall,
                        color = PlatinumMuted
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Play or pause", tint = AlabasterPrimary)
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Outlined.SkipNext, "Next", tint = PlatinumMuted)
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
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
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onReorderQueue: (Int, Int) -> Unit
) {
    val item = state.currentItem

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Player",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(18.dp))

        if (item == null) {
            Text(
                text = "Nothing playing yet. Search a song or video to begin.",
                style = MaterialTheme.typography.bodySmall,
                color = PlatinumMuted
            )
            Spacer(Modifier.height(16.dp))
            LazyColumn {
                itemsIndexed(recentItems.take(8), key = { _, it -> it.id }) { _, media ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayItem(media, recentItems) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null, tint = AlabasterPrimary)
                        Spacer(Modifier.width(12.dp))
                        Text(media.name.substringBeforeLast('.'), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                }
            }
            return
        }

        if (item.isVideo) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = player
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(224.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.04f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.MusicNote, null, tint = AlabasterPrimary.copy(alpha = 0.8f), modifier = Modifier.size(64.dp))
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = item.name.substringBeforeLast('.'),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = when {
                state.isOnlinePreview -> "Online preview · Not downloaded"
                state.streamingFromCloud -> "Telegram Saved Messages"
                else -> "Offline · Downloads/TeleTube"
            },
            style = MaterialTheme.typography.bodySmall,
            color = PlatinumMuted
        )

        Spacer(Modifier.height(12.dp))
        val maxDur = state.durationMs.coerceAtLeast(1L).toFloat()
        Slider(
            value = state.positionMs.toFloat().coerceIn(0f, maxDur),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..maxDur,
            colors = SliderDefaults.colors(
                thumbColor = AlabasterPrimary,
                activeTrackColor = AlabasterPrimary,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatMs(state.positionMs), style = MaterialTheme.typography.labelSmall, color = PlatinumMuted)
            Text(formatMs(state.durationMs), style = MaterialTheme.typography.labelSmall, color = PlatinumMuted)
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(Icons.Outlined.Shuffle, "Shuffle", tint = if (state.shuffleEnabled) AlabasterPrimary else PlatinumMuted)
            }
            IconButton(onClick = onPrev) {
                Icon(Icons.Outlined.SkipPrevious, "Previous", tint = AlabasterPrimary, modifier = Modifier.size(28.dp))
            }
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(AlabasterPrimary)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    "Play or pause",
                    tint = ObsidianCanvas,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Outlined.SkipNext, "Next", tint = AlabasterPrimary, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(Icons.Outlined.Repeat, state.repeatMode.label, tint = if (state.repeatMode != RepeatModeState.OFF) AlabasterPrimary else PlatinumMuted)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                val active = state.playbackSpeed == speed
                TextButton(onClick = { onSetSpeed(speed) }) {
                    Text(
                        "${speed}x",
                        color = if (active) AlabasterPrimary else PlatinumMuted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Up Next (${state.queue.size})", style = MaterialTheme.typography.labelMedium, color = PlatinumMuted)
        Spacer(Modifier.height(4.dp))

        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(state.queue, key = { idx, q -> "${q.id}_$idx" }) { idx, q ->
                val isCurrent = idx == state.currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayItem(q, state.queue) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.DragHandle, "Reorder queue", tint = PlatinumMuted.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        q.name.substringBeforeLast('.'),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) AlabasterPrimary else PlatinumMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (idx > 0) {
                        IconButton(onClick = { onReorderQueue(idx, idx - 1) }) {
                            Icon(Icons.Outlined.ArrowUpward, "Move up", modifier = Modifier.size(16.dp), tint = PlatinumMuted)
                        }
                    }
                    if (idx < state.queue.lastIndex) {
                        IconButton(onClick = { onReorderQueue(idx, idx + 1) }) {
                            Icon(Icons.Outlined.ArrowDownward, "Move down", modifier = Modifier.size(16.dp), tint = PlatinumMuted)
                        }
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}
