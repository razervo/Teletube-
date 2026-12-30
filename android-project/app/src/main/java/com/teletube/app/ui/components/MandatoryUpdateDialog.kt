package com.teletube.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teletube.app.BuildConfig
import com.teletube.app.model.AppUpdateInfo
import com.teletube.app.model.AppUpdateState

/**
 * Mandatory, non-dismissible update dialog displayed above all screens (including auth gate)
 * whenever a newer TeleTube release is detected. Users must tap Update (or Retry on download
 * error) to download, verify SHA-256, grant unknown-apps permission if needed, and install.
 */
@Composable
fun MandatoryUpdateDialog(
    info: AppUpdateInfo,
    updateState: AppUpdateState,
    onStartOrRetryUpdate: () -> Unit,
    onInstallReadyApk: () -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error

    val isError = updateState is AppUpdateState.Error
    val isVerifying = updateState is AppUpdateState.Verifying
    val isDownloading = updateState is AppUpdateState.Downloading

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, onBg.copy(alpha = 0.08f))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isError -> errorColor.copy(alpha = 0.14f)
                                    else -> accent.copy(alpha = 0.16f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isError -> Icons.Outlined.ErrorOutline
                                isVerifying -> Icons.Outlined.Shield
                                else -> Icons.Outlined.SystemUpdate
                            },
                            contentDescription = null,
                            tint = if (isError) errorColor else accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Required",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = onBg
                        )
                        Text(
                            text = "TeleTube v${info.versionName} · build ${info.versionCode}",
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = onBg.copy(alpha = 0.04f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Installed",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.BASE_VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = onBg
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Package",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted
                            )
                            Text(
                                text = listOfNotNull(
                                    info.abi,
                                    info.sizeBytes.takeIf { it > 0L }?.let { formatFileBytes(it) }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = onBg
                            )
                        }
                    }
                }

                if (info.changelog.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "What's new",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onBg
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 132.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = info.changelog,
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                when (updateState) {
                    is AppUpdateState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { (updateState.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = accent,
                            trackColor = onBg.copy(alpha = 0.08f)
                        )
                        Spacer(Modifier.height(8.dp))
                        val sizeLine = if (updateState.totalBytes > 0L) {
                            "${formatFileBytes(updateState.bytesDownloaded)} / ${formatFileBytes(updateState.totalBytes)}"
                        } else {
                            formatFileBytes(updateState.bytesDownloaded)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Downloading APK · $sizeLine",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = muted
                            )
                            Text(
                                text = "${updateState.progressPercent.toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = onBg,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is AppUpdateState.Verifying -> {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = accent,
                            trackColor = onBg.copy(alpha = 0.08f)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Verifying SHA-256 signature checksum…",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                        )
                    }

                    is AppUpdateState.PermissionRequired -> {
                        Text(
                            text = "Enable \"Install unknown apps\" for TeleTube, then tap below to finish updating.",
                            style = MaterialTheme.typography.bodySmall,
                            color = errorColor
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onInstallReadyApk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                        ) {
                            Text("Allow Unknown Apps & Install", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        Button(
                            onClick = onInstallReadyApk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                        ) {
                            Text("Install Update", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "If Android warns about a conflicting signature, uninstall the old debug build once before installing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                        )
                    }

                    is AppUpdateState.Error -> {
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = errorColor
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onStartOrRetryUpdate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                        ) {
                            Text("Retry Update", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    else -> {
                        Button(
                            onClick = onStartOrRetryUpdate,
                            enabled = !isDownloading && !isVerifying,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                        ) {
                            Text("Update Now", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = muted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "SHA-256 verified release update required to continue",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
            }
        }
    }
}
