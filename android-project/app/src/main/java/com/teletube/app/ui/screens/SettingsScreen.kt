package com.teletube.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.ThemePreference
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.theme.AlabasterPrimary
import com.teletube.app.ui.theme.ObsidianCanvas
import com.teletube.app.ui.theme.PlatinumMuted
import com.teletube.app.ui.theme.SubtleSignalRose

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    telegramAuth: TelegramAuthState,
    onSignOutTelegram: () -> Unit,
    onAutoUploadChanged: (Boolean) -> Unit,
    onRetentionPolicyChanged: (LocalRetentionPolicy) -> Unit,
    onWifiOnlyChanged: (Boolean) -> Unit,
    onMaxConcurrentChanged: (Int) -> Unit,
    onDefaultPresetChanged: (OutputPreset) -> Unit,
    onThemeChanged: (ThemePreference) -> Unit,
    onCheckAppUpdate: () -> Unit,
    onUpdateExtractor: () -> Unit
) {
    val profile = (telegramAuth as? TelegramAuthState.Ready)?.profile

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
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(22.dp))

        // 1. Account (Sign Out returns to mandatory OTP gate)
        SettingsSectionHeader("Account")
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.04f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = profile?.displayName ?: "Telegram Account",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = listOfNotNull(
                            profile?.username?.let { "@$it" },
                            profile?.maskedPhone
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = PlatinumMuted
                    )
                }
                TextButton(onClick = onSignOutTelegram) {
                    Text("Sign Out", color = SubtleSignalRose)
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // 2. Storage & Auto-Cleanup
        SettingsSectionHeader("Storage")
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-upload to Saved Messages", style = MaterialTheme.typography.bodyMedium)
                Text("Sync completed downloads privately", style = MaterialTheme.typography.bodySmall, color = PlatinumMuted)
            }
            Switch(
                checked = uiState.autoUploadToSavedMessages,
                onCheckedChange = onAutoUploadChanged,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianCanvas,
                    checkedTrackColor = AlabasterPrimary
                )
            )
        }

        Spacer(Modifier.height(6.dp))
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
                        selectedColor = AlabasterPrimary,
                        unselectedColor = PlatinumMuted
                    )
                )
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(policy.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(policy.subtitle, style = MaterialTheme.typography.bodySmall, color = PlatinumMuted)
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = Color.White.copy(alpha = 0.06f))

        // 3. Background Downloads
        SettingsSectionHeader("Downloads")
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                Text("Pause queued background jobs on cellular", style = MaterialTheme.typography.bodySmall, color = PlatinumMuted)
            }
            Switch(
                checked = uiState.wifiOnlyDownloads,
                onCheckedChange = onWifiOnlyChanged,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianCanvas,
                    checkedTrackColor = AlabasterPrimary
                )
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Concurrent jobs", style = MaterialTheme.typography.bodyMedium)
            Row {
                listOf(1, 2, 3).forEach { count ->
                    val active = uiState.maxConcurrentDownloads == count
                    TextButton(onClick = { onMaxConcurrentChanged(count) }) {
                        Text(
                            "$count",
                            color = if (active) AlabasterPrimary else PlatinumMuted,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(OutputPreset.AUDIO_MP3_320, OutputPreset.VIDEO_1080P, OutputPreset.VIDEO_720P).forEach { preset ->
                val active = uiState.defaultPreset == preset
                TextButton(onClick = { onDefaultPresetChanged(preset) }) {
                    Text(
                        preset.label,
                        color = if (active) AlabasterPrimary else PlatinumMuted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = Color.White.copy(alpha = 0.06f))

        // 4. Appearance & Updates
        SettingsSectionHeader("Appearance")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePreference.entries.forEach { pref ->
                val active = uiState.themePreference == pref
                TextButton(onClick = { onThemeChanged(pref) }) {
                    Text(
                        pref.label,
                        color = if (active) AlabasterPrimary else PlatinumMuted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onUpdateExtractor, shape = RoundedCornerShape(12.dp)) {
                Text("Update Engine", color = AlabasterPrimary)
            }
            OutlinedButton(onClick = onCheckAppUpdate, shape = RoundedCornerShape(12.dp)) {
                Text("Check Update", color = AlabasterPrimary)
            }
        }

        Spacer(Modifier.height(104.dp))
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = PlatinumMuted,
        modifier = Modifier.padding(bottom = 10.dp)
    )
}
