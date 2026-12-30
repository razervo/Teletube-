package com.teletube.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.IndeterminateCheckBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.CatalogArtist
import com.teletube.app.model.CatalogRelease
import com.teletube.app.model.CatalogTrack
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.ReleaseType
import com.teletube.app.storage.MediaStorage
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.formatDurationSec
import com.teletube.app.ui.theme.accentColorForKey

/**
 * Full Artist Discography picker bottom sheet:
 * - Segmented Albums / EPs / Singles tabs
 * - Expandable release rows with lazy-loaded tracklists
 * - Multi-select checkboxes for individual tracks OR one-tap Download Album
 * - Format selector (MP3 320 / M4A / MP3 192) and nested Artist/Album path preview
 */
@Composable
fun ArtistDiscographySheetContent(
    artist: CatalogArtist,
    releases: List<CatalogRelease>,
    isLoading: Boolean,
    errorMessage: String?,
    initialExpandedReleaseId: String?,
    albumTracksCache: Map<String, List<CatalogTrack>>,
    loadingAlbumIds: Set<String>,
    defaultPreset: OutputPreset,
    onRetry: () -> Unit,
    onExpandRelease: (CatalogRelease) -> Unit,
    onDownloadTracks: (artistName: String, release: CatalogRelease, tracks: List<CatalogTrack>, preset: OutputPreset) -> Unit,
    onDownloadMultipleReleases: (artistName: String, selections: List<Pair<CatalogRelease, List<CatalogTrack>>>, preset: OutputPreset) -> Unit,
    onClose: () -> Unit
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary
    val haptic = LocalHapticFeedback.current
    val artTint = remember(artist.name) { accentColorForKey(artist.name) }

    val availableTypes = remember(releases) {
        val grouped = releases.groupBy { it.type }
        listOf(ReleaseType.ALBUM, ReleaseType.EP, ReleaseType.SINGLE).filter { !grouped[it].isNullOrEmpty() }
            .ifEmpty { listOf(ReleaseType.ALBUM) }
    }

    var activeType by remember(artist.id, availableTypes) {
        val fromInitial = initialExpandedReleaseId?.let { id -> releases.firstOrNull { it.id == id }?.type }
        mutableStateOf(fromInitial ?: availableTypes.first())
    }
    var selectedPreset by remember {
        mutableStateOf(
            if (defaultPreset.extension == "mp4") OutputPreset.AUDIO_MP3_320 else defaultPreset
        )
    }
    val expandedIds = remember(artist.id) { mutableStateMapOf<String, Boolean>() }
    val selectedTrackIds = remember(artist.id) { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(initialExpandedReleaseId, releases) {
        val targetId = initialExpandedReleaseId ?: return@LaunchedEffect
        val targetRelease = releases.firstOrNull { it.id == targetId } ?: return@LaunchedEffect
        activeType = targetRelease.type
        expandedIds[targetId] = true
        onExpandRelease(targetRelease)
    }

    val filteredReleases = remember(releases, activeType) {
        releases.filter { it.type == activeType }
    }

    val audioPresets = remember {
        listOf(OutputPreset.AUDIO_MP3_320, OutputPreset.AUDIO_M4A, OutputPreset.AUDIO_MP3_192)
    }

    val totalSelectedCount = selectedTrackIds.count { it.value }
    val selectedFolderPreview = remember(artist.name, filteredReleases, expandedIds.size) {
        val firstOpen = filteredReleases.firstOrNull { expandedIds[it.id] == true } ?: filteredReleases.firstOrNull()
        val safeArtist = MediaStorage.sanitizeFolderName(artist.name)
        val safeAlbum = firstOpen?.title?.let { MediaStorage.sanitizeFolderName(it) } ?: "Album"
        "Downloads/TeleTube/$safeArtist/$safeAlbum/01 - Title.${selectedPreset.extension}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .padding(horizontal = 20.dp)
    ) {
        // Artist Hero Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            artTint.copy(alpha = 0.30f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                    )
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkThumb(
                title = artist.name,
                thumbnailUrl = artist.artworkUrl,
                isVideo = false,
                size = 64.dp,
                cornerRadius = 32.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val summary = buildList {
                    if (releases.isNotEmpty()) {
                        val aCount = releases.count { it.type == ReleaseType.ALBUM }
                        val eCount = releases.count { it.type == ReleaseType.EP }
                        val sCount = releases.count { it.type == ReleaseType.SINGLE }
                        if (aCount > 0) add("$aCount album${if (aCount == 1) "" else "s"}")
                        if (eCount > 0) add("$eCount EP${if (eCount == 1) "" else "s"}")
                        if (sCount > 0) add("$sCount single${if (sCount == 1) "" else "s"}")
                    } else if (isLoading) {
                        add("Loading discography…")
                    } else {
                        add("Artist Discography")
                    }
                }.joinToString(" · ")
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = muted)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Nested save path indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text = selectedFolderPreview,
                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(10.dp))

        // Format selector row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(audioPresets, key = { it.id }) { preset ->
                val active = selectedPreset == preset
                FilterChip(
                    selected = active,
                    onClick = { selectedPreset = preset },
                    label = {
                        Text(
                            preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = onSurface
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Segmented Release Type Tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(ReleaseType.ALBUM, ReleaseType.EP, ReleaseType.SINGLE).forEach { type ->
                val count = releases.count { it.type == type }
                val active = activeType == type
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .clickable(enabled = count > 0 || isLoading) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeType = type
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (count > 0) "${type.label} ($count)" else type.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) onPrimary else if (count > 0) onSurface else muted.copy(alpha = 0.5f),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Main Release List
        Box(modifier = Modifier.weight(1f)) {
            when {
                isLoading && releases.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp, color = accent)
                        Spacer(Modifier.height(12.dp))
                        Text("Fetching official discography…", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
                !errorMessage.isNullOrBlank() && releases.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(10.dp)) {
                            Text("Retry")
                        }
                    }
                }
                filteredReleases.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.Album, contentDescription = null, tint = muted.copy(alpha = 0.5f), modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("No ${activeType.label.lowercase()} listed for ${artist.name}", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredReleases, key = { it.id }) { release ->
                            val isExpanded = expandedIds[release.id] == true
                            val tracks = albumTracksCache[release.id] ?: release.tracks
                            val isTracksLoading = release.id in loadingAlbumIds
                            val allTracksSelected = tracks.isNotEmpty() && tracks.all { selectedTrackIds[it.id] == true }
                            val someTracksSelected = tracks.any { selectedTrackIds[it.id] == true }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (someTracksSelected) 1.dp else 0.dp,
                                        color = if (someTracksSelected) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val next = !isExpanded
                                                expandedIds[release.id] = next
                                                if (next && tracks.isEmpty()) {
                                                    onExpandRelease(release)
                                                }
                                            }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ArtworkThumb(
                                            title = release.title,
                                            thumbnailUrl = release.artworkUrl,
                                            isVideo = false,
                                            size = 52.dp,
                                            cornerRadius = 10.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = release.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            val meta = listOfNotNull(
                                                release.releaseYear,
                                                when {
                                                    tracks.isNotEmpty() -> "${tracks.size} tracks"
                                                    release.trackCount > 0 -> "${release.trackCount} tracks"
                                                    else -> release.type.label.removeSuffix("s")
                                                }
                                            ).joinToString(" · ")
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                                color = muted
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onDownloadTracks(artist.name, release, tracks, selectedPreset)
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Download,
                                                contentDescription = "Download full release",
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                                            tint = muted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically(),
                                        exit = shrinkVertically()
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp)) {
                                            HorizontalDivider(color = onSurface.copy(alpha = 0.08f))
                                            if (isTracksLoading && tracks.isEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 14.dp),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Loading tracklist…", style = MaterialTheme.typography.labelSmall, color = muted)
                                                }
                                            } else if (tracks.isEmpty()) {
                                                Text(
                                                    text = "No tracks returned yet. Tap Download to fetch full release.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = muted,
                                                    modifier = Modifier.padding(vertical = 10.dp)
                                                )
                                            } else {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 6.dp, bottom = 2.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .clickable {
                                                                val nextVal = !allTracksSelected
                                                                tracks.forEach { t -> selectedTrackIds[t.id] = nextVal }
                                                            }
                                                            .padding(vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = when {
                                                                allTracksSelected -> Icons.Outlined.CheckBox
                                                                someTracksSelected -> Icons.Outlined.IndeterminateCheckBox
                                                                else -> Icons.Outlined.CheckBoxOutlineBlank
                                                            },
                                                            contentDescription = "Toggle album tracks",
                                                            tint = if (someTracksSelected) accent else muted,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = if (allTracksSelected) "Clear album" else "Select all ${tracks.size}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = onSurface
                                                        )
                                                    }
                                                    TextButton(
                                                        onClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onDownloadTracks(artist.name, release, tracks, selectedPreset)
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Download Album", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
                                                    }
                                                }

                                                tracks.forEach { track ->
                                                    val checked = selectedTrackIds[track.id] == true
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                selectedTrackIds[track.id] = !checked
                                                            }
                                                            .padding(vertical = 7.dp, horizontal = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                                            contentDescription = null,
                                                            tint = if (checked) accent else muted.copy(alpha = 0.7f),
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(
                                                            text = track.trackNumber.toString().padStart(2, '0'),
                                                            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                                            color = muted,
                                                            modifier = Modifier.width(22.dp)
                                                        )
                                                        Text(
                                                            text = track.title,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        if (track.durationSeconds > 0L) {
                                                            Spacer(Modifier.width(8.dp))
                                                            Text(
                                                                text = formatDurationSec(track.durationSeconds),
                                                                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                                                color = muted
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Bottom Action Bar
        HorizontalDivider(color = onSurface.copy(alpha = 0.08f))
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (totalSelectedCount > 0) {
                TextButton(
                    onClick = { selectedTrackIds.clear() },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Clear", color = muted)
                }
            }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (totalSelectedCount > 0) {
                        val selections = releases.mapNotNull { rel ->
                            val cached = albumTracksCache[rel.id] ?: rel.tracks
                            val picked = cached.filter { selectedTrackIds[it.id] == true }
                            if (picked.isNotEmpty()) rel to picked else null
                        }
                        if (selections.isNotEmpty()) {
                            onDownloadMultipleReleases(artist.name, selections, selectedPreset)
                        }
                    } else if (filteredReleases.isNotEmpty()) {
                        val target = filteredReleases.firstOrNull { expandedIds[it.id] == true } ?: filteredReleases.first()
                        val cached = albumTracksCache[target.id] ?: target.tracks
                        onDownloadTracks(artist.name, target, cached, selectedPreset)
                    }
                },
                enabled = totalSelectedCount > 0 || filteredReleases.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primary,
                    contentColor = onPrimary
                )
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                val label = when {
                    totalSelectedCount > 0 -> "Download $totalSelectedCount Selected"
                    filteredReleases.isNotEmpty() -> {
                        val target = filteredReleases.firstOrNull { expandedIds[it.id] == true } ?: filteredReleases.first()
                        "Download \"${target.title.take(18)}\""
                    }
                    else -> "Select Release"
                }
                Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
