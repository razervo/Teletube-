package com.teletube.app.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.teletube.app.BuildConfig
import com.teletube.app.model.AppUpdateInfo
import com.teletube.app.model.AppUpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

object AppUpdateChecker {

    enum class BuildSigningKind(val label: String, val detail: String) {
        RELEASE_SIGNED(
            label = "Release-signed",
            detail = "Ready for seamless over-the-top updates"
        ),
        DEBUG_FALLBACK(
            label = "Debug-signed fallback",
            detail = "First release-signed APK needs one clean reinstall"
        ),
        UNKNOWN(
            label = "Signing status unavailable",
            detail = "Updates install over-the-top when signed with the same key"
        )
    }

    @Suppress("DEPRECATION")
    fun detectSigningKind(context: Context): BuildSigningKind = runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val rawCertBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return BuildSigningKind.UNKNOWN
            val sigs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return BuildSigningKind.UNKNOWN

        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(rawCertBytes)) as? X509Certificate
            ?: return BuildSigningKind.UNKNOWN
        val subject = cert.subjectX500Principal?.name.orEmpty().lowercase()
        when {
            subject.contains("android debug") || subject.contains("o=android") -> BuildSigningKind.DEBUG_FALLBACK
            subject.contains("cn=teletube") || subject.isNotBlank() -> BuildSigningKind.RELEASE_SIGNED
            else -> BuildSigningKind.UNKNOWN
        }
    }.getOrDefault(BuildSigningKind.UNKNOWN)

    fun primaryAbi(): String = Build.SUPPORTED_ABIS.firstOrNull() ?: "universal"

    suspend fun checkForUpdate(): AppUpdateState =
        checkForUpdates(BuildConfig.UPDATE_MANIFEST_URL)

    suspend fun checkForUpdates(manifestUrl: String): AppUpdateState = withContext(Dispatchers.IO) {
        val trimmed = manifestUrl.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppUpdateState.NotConfigured
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return@withContext AppUpdateState.Error("Update manifest URL must use HTTPS.")
        }

        runCatching {
            val body = httpGet(trimmed) ?: error("Unable to reach update manifest.")
            val json = JSONObject(body)

            val remoteVersionCode = json.getInt("versionCode")
            val remoteVersionName = json.getString("versionName")
            val changelog = json.optString("changelog", "Bug fixes and improvements.")
            val minSdk = json.optInt("minSdk", 26)
            val assets = json.optJSONObject("apks") ?: error("No APK entries found in manifest.")

            val deviceAbis = Build.SUPPORTED_ABIS.toList()
            val selectedKey = deviceAbis.firstOrNull { assets.has(it) }
                ?: if (assets.has("universal")) "universal" else error("No compatible APK found.")

            val asset = assets.getJSONObject(selectedKey)
            val downloadUrl = asset.getString("url").trim()
            require(downloadUrl.startsWith("https://", ignoreCase = true)) {
                "Update download URL must use HTTPS."
            }

            if (Build.VERSION.SDK_INT < minSdk) {
                return@runCatching AppUpdateState.Error(
                    "Version $remoteVersionName requires Android API $minSdk or newer."
                )
            }

            if (remoteVersionCode <= BuildConfig.VERSION_CODE) {
                return@runCatching AppUpdateState.UpToDate(BuildConfig.VERSION_NAME)
            }

            AppUpdateState.UpdateAvailable(
                AppUpdateInfo(
                    versionCode = remoteVersionCode,
                    versionName = remoteVersionName,
                    changelog = changelog,
                    minSdk = minSdk,
                    abi = selectedKey,
                    downloadUrl = downloadUrl,
                    sizeBytes = asset.optLong("sizeBytes", 0L),
                    sha256 = asset.optString("sha256", "")
                )
            )
        }.getOrElse { error ->
            AppUpdateState.Error(error.message ?: "Failed to check for updates.")
        }
    }

    /**
     * Downloads the matching release APK to cacheDir/AppUpdates/, verifies SHA-256 digest while
     * streaming, and removes corrupt partial files immediately on mismatch or failure.
     */
    suspend fun downloadAndVerifyApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (progressPercent: Float, bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "AppUpdates").apply {
            mkdirs()
            // Remove stale previous APKs to keep cache tidy
            listFiles()?.forEach { old -> if (old.isFile) old.delete() }
        }
        val safeName = "TeleTube-v${info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")}-${info.abi}.apk"
        val targetFile = File(updatesDir, safeName)
        val tmpFile = File(updatesDir, "$safeName.part")

        runCatching {
            require(info.downloadUrl.startsWith("https://", ignoreCase = true)) {
                "Update download URL must use HTTPS."
            }

            val conn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }

            try {
                if (conn.responseCode !in 200..299) {
                    error("Download failed (HTTP ${conn.responseCode}).")
                }
                val headerLength = conn.contentLengthLong
                val totalBytes = if (headerLength > 0L) headerLength else info.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastEmit = 0L

                conn.inputStream.use { inp ->
                    tmpFile.outputStream().use { out ->
                        while (true) {
                            val read = inp.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastEmit = now
                                val pct = if (totalBytes > 0L) (downloaded * 100f / totalBytes).coerceIn(0f, 100f) else 0f
                                onProgress(pct, downloaded, totalBytes)
                            }
                        }
                    }
                }

                val expectedSha = info.sha256.trim().lowercase()
                if (expectedSha.isNotBlank()) {
                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actualSha != expectedSha) {
                        tmpFile.delete()
                        error("APK checksum verification failed. Please retry.")
                    }
                }

                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                targetFile
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            tmpFile.delete()
            targetFile.delete()
        }
    }

    enum class InstallResult {
        LAUNCHED,
        PERMISSION_REQUIRED,
        FAILED
    }

    fun installApk(context: Context, apkFile: File): InstallResult {
        if (!apkFile.exists() || apkFile.length() == 0L) return InstallResult.FAILED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
            }
            return InstallResult.PERMISSION_REQUIRED
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallResult.LAUNCHED
        }.getOrDefault(InstallResult.FAILED)
    }

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
