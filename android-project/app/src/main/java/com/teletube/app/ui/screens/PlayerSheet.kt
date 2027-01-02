package com.teletube.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.teletube.app.model.AudioEqPreset
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.RepeatModeState
import com.teletube.app.model.VideoAspectMode
import com.teletube.app.ui.components.AddToPlaylistSheet
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.DeleteMediaDialog
import com.teletube.app.ui.components.MoveToFolderSheet
import com.teletube.app.ui.components.RenameMediaDialog
import com.teletube.app.ui.components.dragReorderItem
import com.teletube.app.ui.components.formatClockMs
import com.teletube.app.ui.components.rememberDragReorderState
import com.teletube.app.ui.theme.accentColorForHex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class AudioStageTab(val label: String) {
    ARTWORK("Art"),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    EQ("EQ")
}

private val EQ_BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun MiniPlayerBar(
    state: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPrev: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val item = state.currentItem ?: return
    val accent = accentColorForHex(state.accentColorHex)
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(item.id) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumX = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccumX += dragAmount },
                    onDragEnd = {
                        if (dragAccumX < -80f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        } else if (dragAccumX > 80f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrev()
                        }
                        dragAccumX = 0f
                    }
                )
            }
            .pointerInput(item.id) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccumY = 0f },
                    onVerticalDrag = { _, dragAmount -> dragAccumY += dragAmount },
                    onDragEnd = {
                        if (dragAccumY < -55f) onOpenPlayer()
                        dragAccumY = 0f
                    }
                )
            }
            .clickable { onOpenPlayer() },
        color = surface,
        border = BorderStroke(0.5.dp, onSurface.copy(alpha = 0.08f)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.background(
                Brush.horizontalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.24f),
                        surface.copy(alpha = 0.98f)
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkThumb(
                    title = item.name.substringBeforeLast('.'),
                    thumbnailUrl = state.artworkUrl ?: item.thumbnailUrl,
                    miniThumbnailBase64 = item.miniThumbnailBase64,
                    isVideo = item.isVideo,
                    size = 42.dp,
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
                    val posClock = if (state.durationMs > 0L) {
                        "${formatClockMs(state.positionMs)} / ${formatClockMs(state.durationMs)}"
                    } else null
                    val sourceLabel = when {
                        state.isBuffering -> "Buffering…"
                        state.isOnlinePreview -> "Online preview"
                        state.streamingFromCloud -> "Telegram stream"
                        state.isPlaying -> "Playing offline"
                        else -> "Paused"
                    }
                    Text(
                        text = listOfNotNull(sourceLabel, posClock).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePlay()
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        Icons.Outlined.SkipNext,
                        contentDescription = "Next",
                        tint = muted,
                        modifier = Modifier.size(22.dp)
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
    playlists: List<CustomPlaylist>,
    folders: List<MediaFolder>,
    onPlayItem: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleAutoRadio: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onReorderQueue: (Int, Int) -> Unit,
    onPlayNextInQueue: (LibraryEntry.MediaFile) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onRetryLyrics: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSelectEqPreset: (AudioEqPreset) -> Unit,
    onSetEqBand: (Int, Float) -> Unit,
    onSetBassBoost: (Float) -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit,
    onCreatePlaylist: (String) -> String?,
    onMoveItemToFolder: (String, String?) -> Unit,
    onCreateFolder: (String) -> String?,
    onRenameItem: (LibraryEntry.MediaFile, String) -> Unit,
    onDeleteItemWithScope: (LibraryEntry.MediaFile, DeleteScope) -> Unit,
    onShareItem: (LibraryEntry.MediaFile) -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onDismissError: () -> Unit,
    onSetGaplessEnabled: (Boolean) -> Unit = {},
    onSetCrossfadeSeconds: (Int) -> Unit = {},
    onSetSkipSilenceEnabled: (Boolean) -> Unit = {},
    onSetNormalizeLoudnessEnabled: (Boolean) -> Unit = {},
    onRetryPlayback: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val item = state.currentItem
    val bg = MaterialTheme.colorScheme.background
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = accentColorForHex(state.accentColorHex)

    var audioStageTab by remember { mutableStateOf(AudioStageTab.ARTWORK) }
    var videoAspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    var isVideoTouchLocked by remember { mutableStateOf(false) }
    var audioOnlyMode by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }

    val cycleVideoAspect: () -> Unit = {
        val all = VideoAspectMode.entries
        videoAspectMode = all[(all.indexOf(videoAspectMode) + 1) % all.size]
    }
    val resolveResizeMode: (VideoAspectMode) -> Int = { mode ->
        when (mode) {
            VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            VideoAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
    }

    LaunchedEffect(item?.id) {
        if (item == null || !item.isVideo) {
            audioOnlyMode = false
            isVideoTouchLocked = false
        }
    }

    val hasOpenModal = showPlaylistSheet || showMoveSheet || showRenameDialog || showDeleteDialog
    BackHandler(enabled = hasOpenModal || audioStageTab != AudioStageTab.ARTWORK) {
        when {
            showPlaylistSheet -> showPlaylistSheet = false
            showMoveSheet -> showMoveSheet = false
            showRenameDialog -> showRenameDialog = false
            showDeleteDialog -> showDeleteDialog = false
            audioStageTab != AudioStageTab.ARTWORK -> audioStageTab = AudioStageTab.ARTWORK
        }
    }

    // Dedicated Picture-in-Picture minimal surface (no controls/chrome)
    if (state.inPipMode && item != null && item.isVideo) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) {
                        view.player = player
                    }
                },
                onRelease = { view ->
                    if (view.player === player) {
                        view.player = null
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // Fullscreen Video Mode with tap-to-toggle transport overlay & touch lock
    if (state.isFullscreenVideo && item != null && item.isVideo) {
        var controlsVisible by remember { mutableStateOf(true) }
        val maxDur = state.durationMs.coerceAtLeast(1L).toFloat()

        VideoGestureSurface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            gesturesEnabled = !isVideoTouchLocked,
            onSingleTap = { controlsVisible = !controlsVisible },
            onSkipBy = { delta ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSkipBy(delta)
            }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        resizeMode = resolveResizeMode(videoAspectMode)
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) {
                        view.player = player
                    }
                    view.resizeMode = resolveResizeMode(videoAspectMode)
                },
                onRelease = { view ->
                    if (view.player === player) {
                        view.player = null
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isVideoTouchLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { }
                ) {
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isVideoTouchLocked = false
                            controlsVisible = true
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 24.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.LockOpen, "Unlock controls", tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Locked · Tap to unlock", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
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
                            TextButton(onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cycleVideoAspect()
                            }) {
                                Icon(Icons.Outlined.AspectRatio, "Aspect ratio", tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(videoAspectMode.label, color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isVideoTouchLocked = true
                            }) {
                                Icon(Icons.Outlined.Lock, "Lock controls", tint = Color.White)
                            }
                            IconButton(onClick = {
                                audioOnlyMode = true
                                onToggleFullscreen()
                            }) {
                                Icon(Icons.Outlined.Headphones, "Audio only", tint = Color.White)
                            }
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
                            val clockStyle = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum"))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(formatClockMs(state.positionMs), color = Color.White, style = clockStyle)
                                Text(formatClockMs(state.durationMs), color = Color.White.copy(alpha = 0.8f), style = clockStyle)
                            }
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

            if (state.errorMessage != null) {
                item(key = "playback_error_banner") {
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
                        TextButton(onClick = onRetryPlayback) {
                            Text("Retry", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, "Dismiss", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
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
                            miniThumbnailBase64 = media.miniThumbnailBase64,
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

            // Artwork / Lyrics / EQ or Gesture-enabled Video viewport
            item {
                if (item.isVideo && !audioOnlyMode) {
                    VideoGestureSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black),
                        gesturesEnabled = !isVideoTouchLocked,
                        onSingleTap = { onTogglePlay() },
                        onSkipBy = { delta ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipBy(delta)
                        }
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    keepScreenOn = true
                                    resizeMode = resolveResizeMode(videoAspectMode)
                                    this.player = player
                                }
                            },
                            update = { view ->
                                if (view.player !== player) {
                                    view.player = player
                                }
                                view.resizeMode = resolveResizeMode(videoAspectMode)
                            },
                            onRelease = { view ->
                                if (view.player === player) {
                                    view.player = null
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isVideoTouchLocked) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { }
                            ) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isVideoTouchLocked = false
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier.align(Alignment.Center)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.LockOpen, "Unlock", tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text("Unlock", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.58f)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        cycleVideoAspect()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(videoAspectMode.label, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isVideoTouchLocked = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Outlined.Lock, "Lock", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        audioOnlyMode = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Outlined.Headphones, "Audio only", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = onEnterPip, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.PictureInPictureAlt, "PiP", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Fullscreen, "Fullscreen", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Swipe left: brightness · right: volume · double-tap: ±10s",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    if (item.isVideo && audioOnlyMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f))
                                .clickable { audioOnlyMode = false }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Videocam, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Audio-only active · Tap to restore video",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.58f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AudioStageTab.entries.forEach { tab ->
                            val selected = audioStageTab == tab
                            val tabIcon = when (tab) {
                                AudioStageTab.ARTWORK -> Icons.Outlined.PlayArrow
                                AudioStageTab.LYRICS -> Icons.Outlined.Lyrics
                                AudioStageTab.QUEUE -> Icons.Outlined.QueueMusic
                                AudioStageTab.EQ -> Icons.Outlined.GraphicEq
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        audioStageTab = tab
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    tabIcon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.secondary else muted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) onBg else muted,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    AnimatedContent(
                        targetState = audioStageTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "audio_stage_transition"
                    ) { stage ->
                        when (stage) {
                            AudioStageTab.ARTWORK -> {
                                val artUrl = state.artworkUrl ?: item.thumbnailUrl
                                var artSwipeX by remember(item.id) { mutableFloatStateOf(0f) }
                                val artworkScale by animateFloatAsState(
                                    targetValue = if (state.isPlaying) 1f else 0.94f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "artwork_play_scale"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp)
                                        .aspectRatio(1f)
                                        .scale(artworkScale)
                                        .shadow(16.dp, RoundedCornerShape(22.dp))
                                        .clip(RoundedCornerShape(22.dp))
                                        .pointerInput(item.id) {
                                            detectHorizontalDragGestures(
                                                onDragStart = { artSwipeX = 0f },
                                                onHorizontalDrag = { _, dragAmount -> artSwipeX += dragAmount },
                                                onDragEnd = {
                                                    if (artSwipeX < -95f) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onNext()
                                                    } else if (artSwipeX > 95f) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onPrev()
                                                    }
                                                    artSwipeX = 0f
                                                },
                                                onDragCancel = { artSwipeX = 0f }
                                            )
                                        }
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
                                        miniThumbnailBase64 = item.miniThumbnailBase64,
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
                            AudioStageTab.LYRICS -> {
                                LyricsStagePanel(
                                    state = state,
                                    accent = accent,
                                    onSeek = { ms ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeek(ms)
                                    },
                                    onRetry = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRetryLyrics()
                                    }
                                )
                            }
                            AudioStageTab.QUEUE -> {
                                QueueStagePanel(
                                    state = state,
                                    onPlayItem = { q -> onPlayItem(q, state.queue) },
                                    onPlayNext = { q ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPlayNextInQueue(q)
                                    },
                                    onRemoveFromQueue = { idx ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRemoveFromQueue(idx)
                                    },
                                    onToggleAutoRadio = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleAutoRadio()
                                    }
                                )
                            }
                            AudioStageTab.EQ -> {
                                EqualizerStagePanel(
                                    state = state,
                                    onToggleEnabled = { enabled ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetEqEnabled(enabled)
                                    },
                                    onSelectPreset = { preset ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectEqPreset(preset)
                                    },
                                    onBandChange = onSetEqBand,
                                    onBassBoostChange = onSetBassBoost,
                                    onSetGaplessEnabled = onSetGaplessEnabled,
                                    onSetCrossfadeSeconds = onSetCrossfadeSeconds,
                                    onSetSkipSilenceEnabled = onSetSkipSilenceEnabled,
                                    onSetNormalizeLoudnessEnabled = onSetNormalizeLoudnessEnabled
                                )
                            }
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
                    text = listOfNotNull(
                        item.albumName,
                        item.sourceChannelTitle ?: if (item.isVideo) "MP4 Video" else "${item.extension.uppercase()} Audio"
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(14.dp))
                val maxDur = state.durationMs.coerceAtLeast(1L).toFloat()
                val bufferedFrac = (state.bufferedPositionMs.toFloat() / maxDur).coerceIn(0f, 1f)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(
                        progress = { bufferedFrac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = onBg.copy(alpha = 0.28f),
                        trackColor = Color.Transparent
                    )
                    Slider(
                        value = state.positionMs.toFloat().coerceIn(0f, maxDur),
                        onValueChange = { onSeek(it.toLong()) },
                        valueRange = 0f..maxDur,
                        colors = SliderDefaults.colors(
                            thumbColor = onBg,
                            activeTrackColor = onBg,
                            inactiveTrackColor = onBg.copy(alpha = 0.14f)
                        )
                    )
                }
                val clockStyle = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum"))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatClockMs(state.positionMs), style = clockStyle, color = muted)
                    Text(formatClockMs(state.durationMs), style = clockStyle, color = muted)
                }

                Spacer(Modifier.height(8.dp))
                // Bold Spotify-style transport bar with -10s / +10s
                val playInteraction = remember { MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                val playScale by animateFloatAsState(
                    targetValue = if (playPressed) 0.9f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "play_button_scale"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleShuffle()
                    }) {
                        Icon(
                            Icons.Outlined.Shuffle,
                            "Shuffle",
                            tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.secondary else muted
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipBy(-10_000L)
                    }) {
                        Icon(Icons.Outlined.Replay10, "Back 10 seconds", tint = onBg, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrev()
                    }) {
                        Icon(Icons.Outlined.SkipPrevious, "Previous", tint = onBg, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .scale(playScale)
                            .clip(CircleShape)
                            .background(primary)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePlay()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = onPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    }) {
                        Icon(Icons.Outlined.SkipNext, "Next", tint = onBg, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipBy(10_000L)
                    }) {
                        Icon(Icons.Outlined.Forward10, "Forward 10 seconds", tint = onBg, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleRepeat()
                    }) {
                        Icon(
                            if (state.repeatMode == RepeatModeState.ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                            contentDescription = state.repeatMode.label,
                            tint = if (state.repeatMode != RepeatModeState.OFF) MaterialTheme.colorScheme.secondary else muted
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canManageFile = !state.isOnlinePreview
                    Box {
                        PlayerActionChip(
                            icon = {
                                Text(
                                    text = "${state.playbackSpeed}x",
                                    style = MaterialTheme.typography.labelMedium.merge(
                                        TextStyle(fontFeatureSettings = "tnum")
                                    ),
                                    color = if (state.playbackSpeed != 1.0f) MaterialTheme.colorScheme.secondary else onBg,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            label = "Speed",
                            enabled = true,
                            onClick = { showSpeedMenu = true }
                        )
                        DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${speed}x",
                                            fontWeight = if (state.playbackSpeed == speed) FontWeight.Bold else FontWeight.Normal,
                                            color = if (state.playbackSpeed == speed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showSpeedMenu = false
                                        onSetSpeed(speed)
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        PlayerActionChip(
                            icon = {
                                Icon(
                                    Icons.Outlined.Timer,
                                    contentDescription = "Sleep timer",
                                    tint = if (state.sleepTimerMinutes != null) MaterialTheme.colorScheme.secondary else onBg,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = state.sleepTimerMinutes?.let { "${it}m" } ?: "Timer",
                            enabled = true,
                            onClick = { showSleepMenu = true }
                        )
                        DropdownMenu(expanded = showSleepMenu, onDismissRequest = { showSleepMenu = false }) {
                            listOf<Int?>(null, 15, 30, 45, 60).forEach { mins ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (mins == null) "Timer off" else "$mins minutes",
                                            fontWeight = if (state.sleepTimerMinutes == mins) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showSleepMenu = false
                                        onSetSleepTimer(mins)
                                    }
                                )
                            }
                        }
                    }

                    PlayerActionChip(
                        icon = {
                            Icon(
                                Icons.Outlined.PlaylistAdd,
                                contentDescription = "Add to playlist",
                                tint = if (canManageFile) onBg else muted.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = "Playlist",
                        enabled = canManageFile,
                        onClick = { showPlaylistSheet = true }
                    )

                    Box {
                        PlayerActionChip(
                            icon = {
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    contentDescription = "More actions",
                                    tint = if (canManageFile) onBg else muted.copy(alpha = 0.4f),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = "More",
                            enabled = canManageFile,
                            onClick = { showMoreMenu = true }
                        )
                        DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Rename File…") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = {
                                    showMoreMenu = false
                                    showRenameDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Move to Folder…") },
                                leadingIcon = { Icon(Icons.Outlined.DriveFileMove, null) },
                                onClick = {
                                    showMoreMenu = false
                                    showMoveSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                onClick = {
                                    showMoreMenu = false
                                    onShareItem(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteDialog = true
                                }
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
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAutoRadio()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Radio,
                            contentDescription = "Auto Radio",
                            tint = if (state.autoRadioEnabled) MaterialTheme.colorScheme.secondary else muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (state.autoRadioEnabled) "Auto Radio On" else "Auto Radio",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.autoRadioEnabled) MaterialTheme.colorScheme.secondary else muted,
                            fontWeight = if (state.autoRadioEnabled) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            itemsIndexed(state.queue, key = { idx, q -> "${q.id}_$idx" }) { idx, q ->
                val isCurrent = idx == state.currentIndex
                val isDragging = dragState.draggingIndex == idx
                var rowSwipeX by remember(q.id, idx) { mutableFloatStateOf(0f) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragReorderItem(idx, dragState)
                        .pointerInput(q.id, idx, isCurrent) {
                            if (!isCurrent) {
                                detectHorizontalDragGestures(
                                    onDragStart = { rowSwipeX = 0f },
                                    onHorizontalDrag = { _, dragAmount ->
                                        if (dragAmount < 0f || rowSwipeX < 0f) {
                                            rowSwipeX = (rowSwipeX + dragAmount).coerceAtMost(0f)
                                        }
                                    },
                                    onDragEnd = {
                                        if (rowSwipeX < -110f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onRemoveFromQueue(idx)
                                        }
                                        rowSwipeX = 0f
                                    }
                                )
                            }
                        }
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
                        miniThumbnailBase64 = q.miniThumbnailBase64,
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
                    if (!isCurrent && idx != state.currentIndex + 1) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayNextInQueue(q)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Outlined.QueuePlayNext, "Play next", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (!isCurrent) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemoveFromQueue(idx)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Outlined.Close, "Remove from queue", modifier = Modifier.size(15.dp), tint = muted)
                        }
                    }
                }
            }
        }
    }

    if (showPlaylistSheet && item != null) {
        AddToPlaylistSheet(
            item = item,
            playlists = playlists,
            onDismiss = { showPlaylistSheet = false },
            onSelectPlaylist = { playlistId -> onAddTrackToPlaylist(playlistId, item.id) },
            onCreatePlaylist = onCreatePlaylist
        )
    }

    if (showMoveSheet && item != null) {
        MoveToFolderSheet(
            item = item,
            folders = folders,
            onDismiss = { showMoveSheet = false },
            onSelectFolder = { folderId -> onMoveItemToFolder(item.id, folderId) },
            onCreateFolder = onCreateFolder
        )
    }

    if (showRenameDialog && item != null) {
        RenameMediaDialog(
            item = item,
            onDismiss = { showRenameDialog = false },
            onConfirmRename = { newBase -> onRenameItem(item, newBase) }
        )
    }

    if (showDeleteDialog && item != null) {
        DeleteMediaDialog(
            item = item,
            onDismiss = { showDeleteDialog = false },
            onConfirmDelete = { scope -> onDeleteItemWithScope(item, scope) }
        )
    }
}

@Composable
private fun PlayerActionChip(
    icon: @Composable () -> Unit,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon()
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        )
    }
}

@Composable
private fun VideoGestureSurface(
    modifier: Modifier,
    gesturesEnabled: Boolean = true,
    onSingleTap: () -> Unit,
    onSkipBy: (Long) -> Unit,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val scope = rememberCoroutineScope()

    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudFraction by remember { mutableFloatStateOf(0f) }
    var hudIsBrightness by remember { mutableStateOf(true) }
    var seekBadge by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .pointerInput(gesturesEnabled) {
                if (!gesturesEnabled) return@pointerInput
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { offset ->
                        val isForward = offset.x > size.width / 2f
                        onSkipBy(if (isForward) 10_000L else -10_000L)
                        seekBadge = if (isForward) "+10s" else "−10s"
                        scope.launch {
                            delay(650L)
                            seekBadge = null
                        }
                    }
                )
            }
            .pointerInput(gesturesEnabled) {
                if (!gesturesEnabled) return@pointerInput
                var adjustingBrightness = true
                var currentLevel = 0.5f
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        adjustingBrightness = startOffset.x < size.width / 2f
                        hudIsBrightness = adjustingBrightness
                        currentLevel = if (adjustingBrightness) {
                            val raw = activity?.window?.attributes?.screenBrightness ?: -1f
                            if (raw in 0f..1f) raw else 0.5f
                        } else {
                            val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                            val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (max / 2)
                            cur.toFloat() / max.toFloat()
                        }
                        hudFraction = currentLevel
                        hudLabel = if (adjustingBrightness) "Brightness" else "Volume"
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / size.height.coerceAtLeast(180).toFloat()
                        currentLevel = (currentLevel + delta).coerceIn(0.02f, 1f)
                        hudFraction = currentLevel
                        if (adjustingBrightness) {
                            activity?.window?.let { win ->
                                val attrs = win.attributes
                                attrs.screenBrightness = currentLevel
                                win.attributes = attrs
                            }
                            hudLabel = "Brightness"
                        } else {
                            audioManager?.let { am ->
                                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val target = (currentLevel * max).roundToInt().coerceIn(0, max)
                                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            }
                            hudLabel = "Volume"
                        }
                    },
                    onDragEnd = {
                        scope.launch {
                            delay(450L)
                            hudLabel = null
                        }
                    },
                    onDragCancel = { hudLabel = null }
                )
            }
    ) {
        content()

        if (hudLabel != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (hudIsBrightness) Icons.Outlined.BrightnessMedium else Icons.Outlined.VolumeUp,
                    contentDescription = hudLabel,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                LinearProgressIndicator(
                    progress = { hudFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .width(96.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
                Text(
                    text = "${(hudFraction * 100f).roundToInt()}%",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum"))
                )
            }
        }

        if (seekBadge != null) {
            Box(
                modifier = Modifier
                    .align(if (seekBadge == "+10s") Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = seekBadge ?: "",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum"))
                )
            }
        }
    }
}

@Composable
private fun LyricsStagePanel(
    state: PlaybackUiState,
    accent: Color,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val lyrics = state.lyrics
    val listState = rememberLazyListState()

    val activeLineIndex = remember(lyrics, state.positionMs) {
        if (lyrics == null || !lyrics.isSynced) -1
        else lyrics.lines.indexOfLast { it.timestampMs in 0..state.positionMs }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && lyrics != null && activeLineIndex in lyrics.lines.indices) {
            val target = (activeLineIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .aspectRatio(1f)
            .shadow(14.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.36f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    )
                )
            )
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = lyrics?.source ?: "Lyrics",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onRetry, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Refresh, "Reload lyrics", tint = muted, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(6.dp))

            when {
                state.lyricsLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Finding synced lyrics…", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                }
                lyrics == null || lyrics.lines.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Lyrics, null, tint = muted.copy(alpha = 0.55f), modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "No lyrics found for this track.",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "Place a matching .lrc file next to local media or tap Retry.",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(lyrics.lines) { idx, line ->
                            val isActive = idx == activeLineIndex
                            Text(
                                text = line.text,
                                style = if (isActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isActive -> onBg
                                    lyrics.isSynced && idx < activeLineIndex -> muted.copy(alpha = 0.55f)
                                    else -> onBg.copy(alpha = 0.72f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = lyrics.isSynced && line.timestampMs >= 0L) {
                                        onSeek(line.timestampMs)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerStagePanel(
    state: PlaybackUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (AudioEqPreset) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onSetGaplessEnabled: (Boolean) -> Unit = {},
    onSetCrossfadeSeconds: (Int) -> Unit = {},
    onSetSkipSilenceEnabled: (Boolean) -> Unit = {},
    onSetNormalizeLoudnessEnabled: (Boolean) -> Unit = {}
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val secondary = MaterialTheme.colorScheme.secondary
    val presets = remember { AudioEqPreset.entries.filter { it != AudioEqPreset.CUSTOM } }
    val numStyle = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum"))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .shadow(14.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Audio DSP & Equalizer", style = MaterialTheme.typography.titleSmall, color = onBg, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.eqEnabled) "Active · ${state.eqPreset.label}" else "Bypassed",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
                Switch(
                    checked = state.eqEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = secondary)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    val active = state.eqPreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) secondary.copy(alpha = 0.24f) else onBg.copy(alpha = 0.06f))
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) secondary else muted
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                EQ_BAND_LABELS.forEachIndexed { idx, label ->
                    val valNorm = state.eqBands.getOrElse(idx) { 0f }
                    val db = (valNorm * 12f).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth().height(30.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = numStyle, color = muted, modifier = Modifier.width(44.dp))
                        Slider(
                            value = valNorm,
                            onValueChange = { onBandChange(idx, it) },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = if (state.eqEnabled) secondary else muted,
                                activeTrackColor = if (state.eqEnabled) secondary else muted,
                                inactiveTrackColor = onBg.copy(alpha = 0.12f)
                            )
                        )
                        Text(
                            text = if (db > 0) "+${db}dB" else "${db}dB",
                            style = numStyle,
                            color = onBg.copy(alpha = if (state.eqEnabled) 0.9f else 0.5f),
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(40.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bass", style = numStyle, color = secondary, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
                Slider(
                    value = state.bassBoost,
                    onValueChange = onBassBoostChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = secondary,
                        activeTrackColor = secondary,
                        inactiveTrackColor = onBg.copy(alpha = 0.12f)
                    )
                )
                Text(
                    text = "${(state.bassBoost * 100f).roundToInt()}%",
                    style = numStyle,
                    color = secondary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(40.dp)
                )
            }

            HorizontalDivider(color = onBg.copy(alpha = 0.08f))

            Row(
                modifier = Modifier.fillMaxWidth().height(30.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fade", style = numStyle, color = muted, modifier = Modifier.width(44.dp))
                Slider(
                    value = state.crossfadeSeconds.toFloat(),
                    onValueChange = { onSetCrossfadeSeconds(it.roundToInt()) },
                    valueRange = 0f..12f,
                    steps = 11,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = secondary,
                        activeTrackColor = secondary,
                        inactiveTrackColor = onBg.copy(alpha = 0.12f)
                    )
                )
                Text(
                    text = if (state.crossfadeSeconds == 0) "Off" else "${state.crossfadeSeconds}s",
                    style = numStyle,
                    color = onBg,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(40.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("Gapless", state.gaplessEnabled, onSetGaplessEnabled),
                    Triple("Skip Silence", state.skipSilenceEnabled, onSetSkipSilenceEnabled),
                    Triple("Normalize", state.normalizeLoudnessEnabled, onSetNormalizeLoudnessEnabled)
                ).forEach { (label, active, onToggle) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) secondary.copy(alpha = 0.2f) else onBg.copy(alpha = 0.06f))
                            .clickable { onToggle(!active) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) secondary else muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueStagePanel(
    state: PlaybackUiState,
    onPlayItem: (LibraryEntry.MediaFile) -> Unit,
    onPlayNext: (LibraryEntry.MediaFile) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onToggleAutoRadio: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .aspectRatio(1f)
            .shadow(14.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Up Next (${state.queue.size})",
                    style = MaterialTheme.typography.titleSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    fontWeight = FontWeight.Bold,
                    color = onBg,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onToggleAutoRadio,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        Icons.Outlined.Radio,
                        contentDescription = "Auto Radio",
                        tint = if (state.autoRadioEnabled) secondary else muted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (state.autoRadioEnabled) "Auto Radio" else "Radio Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.autoRadioEnabled) secondary else muted,
                        fontWeight = if (state.autoRadioEnabled) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (state.queue.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Queue is empty. Play a track or folder to queue items.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(state.queue, key = { idx, q -> "stage_${q.id}_$idx" }) { idx, q ->
                        val isCurrent = idx == state.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isCurrent) secondary.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onPlayItem(q) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkThumb(
                                title = q.name.substringBeforeLast('.'),
                                thumbnailUrl = q.thumbnailUrl,
                                miniThumbnailBase64 = q.miniThumbnailBase64,
                                isVideo = q.isVideo,
                                size = 36.dp,
                                cornerRadius = 8.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = q.name.substringBeforeLast('.'),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) secondary else onBg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        q.sourceChannelTitle ?: if (q.isCloudOnly) "Telegram" else "Offline",
                                        q.extension.uppercase()
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!isCurrent && idx != state.currentIndex + 1) {
                                IconButton(
                                    onClick = { onPlayNext(q) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Outlined.QueuePlayNext, "Play next", modifier = Modifier.size(16.dp), tint = secondary)
                                }
                            }
                            if (!isCurrent) {
                                IconButton(
                                    onClick = { onRemoveFromQueue(idx) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Outlined.Close, "Remove", modifier = Modifier.size(15.dp), tint = muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

