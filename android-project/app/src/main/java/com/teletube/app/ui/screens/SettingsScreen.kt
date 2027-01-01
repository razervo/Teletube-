package com.teletube.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.BuildConfig
import com.teletube.app.engine.AppUpdateChecker
import com.teletube.app.model.AppUpdateState
import com.teletube.app.model.EngineHealthStatus
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.TelegramAccountRecord
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TelegramCloudChannelInfo
import com.teletube.app.model.ThemePreference
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.storage.PlaybackCacheManager
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.components.formatFileBytes

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    telegramAuth: TelegramAuthState,
    accounts: List<TelegramAccountRecord>,
    activeAccountId: String,
    cloudChannel: TelegramCloudChannelInfo?,
    onAddAccount: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onSignOutAccount: (String) -> Unit,
    onOpenCloudChannel: () -> Unit,
    onReconnectCloudChannel: () -> Unit,
    onOpenDownloadsFolder: () -> Unit,
    onAutoUploadChanged: (Boolean) -> Unit,
    onRetentionPolicyChanged: (LocalRetentionPolicy) -> Unit,
    onPlaybackCacheLimitChanged: (Int) -> Unit,
    onClearPlaybackCache: () -> Unit,
    onWifiOnlyChanged: (Boolean) -> Unit,
    onMaxConcurrentChanged: (Int) -> Unit,
    onDefaultPresetChanged: (OutputPreset) -> Unit,
    onThemeChanged: (ThemePreference) -> Unit,
    onCheckAppUpdate: () -> Unit,
    onDownloadAndInstallUpdate: () -> Unit,
    onInstallReadyApk: () -> Unit,
    onUpdateExtractor: () -> Unit,
    onAskBeforeDownloadChanged: (Boolean) -> Unit = {},
    onAutoUpdateEnginesChanged: (Boolean) -> Unit = {}
) {
    val profile = (telegramAuth as? TelegramAuthState.Ready)?.profile
    val context = LocalContext.current
    val localPrefs = remember { TeleTubePreferences(context) }
    var sponsorBlockEnabled by remember { mutableStateOf(localPrefs.getSponsorBlockEnabled()) }
    var embedLyricsEnabled by remember { mutableStateOf(localPrefs.getEmbedLyricsEnabled()) }
    var autoSplitEnabled by remember { mutableStateOf(localPrefs.getAutoSplitEnabled()) }
    var encryptDefault by remember { mutableStateOf(localPrefs.getEncryptionDefaultEnabled()) }
    var passphraseDraft by remember { mutableStateOf(localPrefs.getEncryptionPassphrase().orEmpty()) }
    var showPassphraseEditor by remember { mutableStateOf(false) }
    val onBg = MaterialTheme.colorScheme.onBackground
    val surface = MaterialTheme.colorScheme.surface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall,
            color = onBg,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(16.dp))

        // Top Update Banner when a release update is actionable
        when (val s = uiState.appUpdateState) {
            is AppUpdateState.UpdateAvailable,
            is AppUpdateState.Downloading,
            is AppUpdateState.Verifying,
            is AppUpdateState.ReadyToInstall,
            is AppUpdateState.PermissionRequired -> {
                AppUpdateStatusCard(
                    state = s,
                    onDownloadAndInstall = onDownloadAndInstallUpdate,
                    onInstallReadyApk = onInstallReadyApk
                )
                Spacer(Modifier.height(18.dp))
            }
            else -> Spacer(Modifier.height(6.dp))
        }

        // 1. Multi-Account Telegram Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SettingsSectionHeader("Telegram Accounts")
            TextButton(onClick = onAddAccount) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Account", color = onBg, style = MaterialTheme.typography.labelMedium)
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val displayAccounts = if (accounts.isNotEmpty()) {
                    accounts
                } else if (profile != null) {
                    listOf(
                        TelegramAccountRecord(
                            accountId = activeAccountId,
                            userId = profile.userId,
                            displayName = profile.displayName,
                            username = profile.username,
                            maskedPhone = profile.maskedPhone
                        )
                    )
                } else {
                    emptyList()
                }

                displayAccounts.forEachIndexed { idx, acc ->
                    val isActive = acc.accountId == activeAccountId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isActive) { onSwitchAccount(acc.accountId) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) accent.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = acc.displayName.take(1).uppercase().ifBlank { "T" },
                                color = if (isActive) accent else onBg,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = acc.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onBg,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isActive) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = "Active",
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = listOfNotNull(
                                    acc.username?.let { "@$it" },
                                    acc.maskedPhone.takeIf { it.isNotBlank() },
                                    if (isActive) "Active" else "Tap to switch"
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { onSignOutAccount(acc.accountId) }) {
                            Text("Sign Out", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (idx < displayAccounts.lastIndex) {
                        HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // 2. TeleTube Cloud & Storage
        SettingsSectionHeader("TeleTube Cloud & Storage")
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.CloudDone,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cloudChannel?.title ?: "TeleTube Cloud",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onBg,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                cloudChannel == null -> "Private channel · connects automatically when signed in"
                                cloudChannel.isFallbackSavedMessages -> "Using Saved Messages fallback · tap Reconnect to retry private channel"
                                else -> "Private channel · auto-syncing YouTube, web & Telegram downloads"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenCloudChannel,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Channel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onReconnectCloudChannel,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reconnect")
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onOpenDownloadsFolder,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Downloads/TeleTube")
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-sync all downloads to TeleTube Cloud", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Sync YouTube, web & Telegram downloads privately", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = uiState.autoUploadToSavedMessages,
                onCheckedChange = onAutoUploadChanged,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = onPrimary,
                    checkedTrackColor = primary
                )
            )
        }

        Spacer(Modifier.height(4.dp))
        LocalRetentionPolicy.entries.forEach { policy ->
            val selected = uiState.retentionPolicy == policy
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRetentionPolicyChanged(policy) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.Top
            ) {
                RadioButton(
                    selected = selected,
                    onClick = { onRetentionPolicyChanged(policy) },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = primary,
                        unselectedColor = muted
                    )
                )
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(policy.title, style = MaterialTheme.typography.bodyMedium, color = onBg, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (policy == LocalRetentionPolicy.AUTO_DELETE_AFTER_VERIFIED_UPLOAD) {
                            "Removes the real Downloads/TeleTube copy only after TDLib confirms the uploaded file size."
                        } else {
                            policy.subtitle
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                val limitBytes = uiState.playbackCacheLimitMb.toLong() * 1024L * 1024L
                val usedFraction = (uiState.playbackCacheUsedBytes.toFloat() / limitBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val limitLabel = if (uiState.playbackCacheLimitMb >= 1024) {
                    "${uiState.playbackCacheLimitMb / 1024} GB"
                } else {
                    "${uiState.playbackCacheLimitMb} MB"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Playback Cache",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onBg,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${formatFileBytes(uiState.playbackCacheUsedBytes)} / $limitLabel cached streams",
                            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                            color = muted
                        )
                    }
                    OutlinedButton(
                        onClick = onClearPlaybackCache,
                        enabled = uiState.playbackCacheUsedBytes > 0L,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = onBg.copy(alpha = 0.08f)
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlaybackCacheManager.SIZE_LIMIT_OPTIONS_MB.forEach { mb ->
                        val active = uiState.playbackCacheLimitMb == mb
                        val chipLabel = if (mb >= 1024) "${mb / 1024} GB" else "${mb} MB"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) accent.copy(alpha = 0.2f) else onBg.copy(alpha = 0.05f))
                                .clickable { onPlaybackCacheLimitChanged(mb) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                color = if (active) accent else muted,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = onBg.copy(alpha = 0.08f))

        // 3. Background Downloads
        SettingsSectionHeader("Downloads")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ask before downloading", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Off = instant one-tap using your saved preset", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = uiState.askBeforeDownload,
                onCheckedChange = onAskBeforeDownloadChanged,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = onPrimary,
                    checkedTrackColor = primary
                )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Pause queued background jobs on cellular", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = uiState.wifiOnlyDownloads,
                onCheckedChange = onWifiOnlyChanged,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = onPrimary,
                    checkedTrackColor = primary
                )
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Concurrent jobs", style = MaterialTheme.typography.bodyMedium, color = onBg)
            Row {
                listOf(1, 2, 3).forEach { count ->
                    val active = uiState.maxConcurrentDownloads == count
                    TextButton(onClick = { onMaxConcurrentChanged(count) }) {
                        Text(
                            "$count",
                            color = if (active) accent else muted,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        Text("Default quality", style = MaterialTheme.typography.bodySmall, color = muted)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                OutputPreset.AUDIO_FLAC,
                OutputPreset.AUDIO_OPUS_160,
                OutputPreset.AUDIO_MP3_320,
                OutputPreset.AUDIO_M4A,
                OutputPreset.VIDEO_1080P,
                OutputPreset.VIDEO_720P
            ).forEach { preset ->
                val active = uiState.defaultPreset == preset
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent.copy(alpha = 0.2f) else surface)
                        .clickable { onDefaultPresetChanged(preset) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) accent else muted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("SponsorBlock removal", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Skip sponsors, promos and filler intros", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = sponsorBlockEnabled,
                onCheckedChange = {
                    sponsorBlockEnabled = it
                    localPrefs.setSponsorBlockEnabled(it)
                },
                colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Embed ID3, cover art & lyrics", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Keep metadata self-contained inside downloaded files", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = embedLyricsEnabled,
                onCheckedChange = {
                    embedLyricsEnabled = it
                    localPrefs.setEmbedLyricsEnabled(it)
                },
                colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-split files above 1.9 GiB", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Split large archives for Telegram's 2 GB limit with resume", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = autoSplitEnabled,
                onCheckedChange = {
                    autoSplitEnabled = it
                    localPrefs.setAutoSplitEnabled(it)
                },
                colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Encrypt private cloud uploads", style = MaterialTheme.typography.bodyMedium, color = onBg)
                Text("Client-side AES-256-GCM (.ttenc) before Telegram upload", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Switch(
                checked = encryptDefault,
                onCheckedChange = {
                    encryptDefault = it
                    localPrefs.setEncryptionDefaultEnabled(it)
                    if (it && passphraseDraft.isBlank()) showPassphraseEditor = true
                },
                colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary)
            )
        }

        if (encryptDefault || showPassphraseEditor) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Encryption passphrase (stored locally)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBg
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Telegram cannot recover a forgotten passphrase.",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passphraseDraft,
                        onValueChange = { passphraseDraft = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        placeholder = { Text("Minimum 6 characters") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = {
                            localPrefs.setEncryptionPassphrase(passphraseDraft.takeIf { it.length >= 6 })
                            showPassphraseEditor = false
                        }) {
                            Text("Save Passphrase", color = primary)
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = onBg.copy(alpha = 0.08f))

        // 4. Appearance & Updates
        SettingsSectionHeader("Appearance")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePreference.entries.forEach { pref ->
                val active = uiState.themePreference == pref
                TextButton(onClick = { onThemeChanged(pref) }) {
                    Text(
                        pref.label,
                        color = if (active) accent else muted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        val signingKind = uiState.buildSigningKind
        val isDebugFallback = signingKind == AppUpdateChecker.BuildSigningKind.DEBUG_FALLBACK
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isDebugFallback) MaterialTheme.colorScheme.error.copy(alpha = 0.09f) else accent.copy(alpha = 0.10f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = "Update signing: ${signingKind.label}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDebugFallback) MaterialTheme.colorScheme.error else onBg
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = signingKind.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.BASE_VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = onBg.copy(alpha = 0.8f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsSectionHeader("Smart Engines")
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-update extraction engine",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onBg,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Update yt-dlp on launch (any network) & auto-fix extraction errors",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                    }
                    Switch(
                        checked = uiState.autoUpdateEnginesOnWifi,
                        onCheckedChange = onAutoUpdateEnginesChanged,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = onPrimary,
                            checkedTrackColor = primary
                        )
                    )
                }

                if (uiState.engineComponents.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = onBg.copy(alpha = 0.06f)
                    )
                    uiState.engineComponents.forEachIndexed { idx, comp ->
                        val isBusy = comp.status == EngineHealthStatus.CHECKING ||
                            comp.status == EngineHealthStatus.UPDATING ||
                            comp.status == EngineHealthStatus.REPAIRING
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = comp.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onBg,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        comp.version.takeIf { it.isNotBlank() },
                                        comp.detail.takeIf { it.isNotBlank() }
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall.merge(
                                        TextStyle(fontFeatureSettings = "tnum")
                                    ),
                                    color = muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = comp.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isBusy) primary else accent,
                                maxLines = 1
                            )
                        }
                        if (idx < uiState.engineComponents.lastIndex) {
                            HorizontalDivider(color = onBg.copy(alpha = 0.04f))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        val isUpdateBusy = uiState.appUpdateState is AppUpdateState.Checking ||
            uiState.appUpdateState is AppUpdateState.Downloading ||
            uiState.appUpdateState is AppUpdateState.Verifying

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onUpdateExtractor,
                enabled = uiState.engineUpdateState != EngineUpdateState.UPDATING,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (uiState.engineUpdateState == EngineUpdateState.UPDATING) "Updating…" else "Update & Repair",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onCheckAppUpdate,
                enabled = !isUpdateBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (uiState.appUpdateState is AppUpdateState.Checking) "Checking…" else "Check Update",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!uiState.engineUpdateMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(uiState.engineUpdateMessage, style = MaterialTheme.typography.labelSmall, color = muted)
        }

        Spacer(Modifier.height(8.dp))
        when (val s = uiState.appUpdateState) {
            is AppUpdateState.Idle -> Unit
            is AppUpdateState.NotConfigured -> Text(
                "No public update feed URL is configured for this build.",
                style = MaterialTheme.typography.labelSmall,
                color = muted
            )
            is AppUpdateState.Checking -> Text(
                "Checking for updates…",
                style = MaterialTheme.typography.labelSmall,
                color = muted
            )
            is AppUpdateState.UpToDate -> Text(
                "Up to date (v${s.currentVersion}, build ${BuildConfig.BASE_VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
            is AppUpdateState.Error -> Text(
                "${s.message} Tap Check Update to retry.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
            is AppUpdateState.UpdateAvailable,
            is AppUpdateState.Downloading,
            is AppUpdateState.Verifying,
            is AppUpdateState.ReadyToInstall,
            is AppUpdateState.PermissionRequired -> AppUpdateStatusCard(
                state = s,
                onDownloadAndInstall = onDownloadAndInstallUpdate,
                onInstallReadyApk = onInstallReadyApk
            )
        }

        Spacer(Modifier.height(112.dp))
    }
}

@Composable
private fun AppUpdateStatusCard(
    state: AppUpdateState,
    onDownloadAndInstall: () -> Unit,
    onInstallReadyApk: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.secondary
    val surface = MaterialTheme.colorScheme.surface

    val info = when (state) {
        is AppUpdateState.UpdateAvailable -> state.info
        is AppUpdateState.Downloading -> state.info
        is AppUpdateState.Verifying -> state.info
        is AppUpdateState.ReadyToInstall -> state.info
        is AppUpdateState.PermissionRequired -> state.info
        else -> return
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TeleTube v${info.versionName} available",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onBg,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = listOfNotNull(
                            info.abi,
                            info.sizeBytes.takeIf { it > 0L }?.let { formatFileBytes(it) }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
            }

            if (info.changelog.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = info.changelog,
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))
            when (state) {
                is AppUpdateState.UpdateAvailable -> {
                    Button(
                        onClick = onDownloadAndInstall,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Download & Install")
                    }
                }
                is AppUpdateState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = onBg.copy(alpha = 0.08f)
                    )
                    Spacer(Modifier.height(6.dp))
                    val sizeLine = if (state.totalBytes > 0L) {
                        "${formatFileBytes(state.bytesDownloaded)} / ${formatFileBytes(state.totalBytes)}"
                    } else {
                        formatFileBytes(state.bytesDownloaded)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Downloading APK · $sizeLine", style = MaterialTheme.typography.labelSmall, color = muted)
                        Text("${state.progressPercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = onBg, fontWeight = FontWeight.SemiBold)
                    }
                }
                is AppUpdateState.Verifying -> {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = onBg.copy(alpha = 0.08f)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Verifying SHA-256 checksum…", style = MaterialTheme.typography.labelSmall, color = muted)
                }
                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = onInstallReadyApk,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Install Update")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "If Android reports a conflicting signature, uninstall the old debug build once before installing.",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
                is AppUpdateState.PermissionRequired -> {
                    Text(
                        "Allow \"Install unknown apps\" for TeleTube, then tap below to finish installing.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onInstallReadyApk,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Allow & Install")
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}
