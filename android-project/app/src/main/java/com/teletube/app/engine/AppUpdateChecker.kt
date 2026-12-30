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
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLException

object AppUpdateChecker {

    const val EXTRA_OPEN_UPDATE = "com.teletube.app.OPEN_UPDATE"
    private const val MAX_REDIRECTS = 5
    private val USER_AGENT = "TeleTube-Android/${BuildConfig.VERSION_NAME} (build ${BuildConfig.BASE_VERSION_CODE})"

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
            val cacheBustedUrl = appendCacheBuster(trimmed)
            val body = httpGet(cacheBustedUrl)
            val json = JSONObject(body)

            val remoteVersionCode = json.getInt("versionCode")
            val remoteVersionName = json.getString("versionName")
            val changelog = json.optString("changelog", "Bug fixes and improvements.")
            val minSdk = json.optInt("minSdk", 26)
            val assets = json.optJSONObject("apks") ?: error("No APK entries found in update manifest.")

            val deviceAbis = Build.SUPPORTED_ABIS.toList()
            val selectedKey = deviceAbis.firstOrNull { assets.has(it) }
                ?: if (assets.has("universal")) "universal" else error("No compatible APK found for ${primaryAbi()}.")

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

            // Always compare base build numbers (GITHUB_RUN_NUMBER).
            // Never compare ABI-scaled versionCode (base * 10 + offset) against BuildConfig.VERSION_CODE,
            // because AGP keeps BuildConfig.VERSION_CODE at defaultConfig.versionCode (the base number).
            val isNewer = remoteVersionCode > BuildConfig.BASE_VERSION_CODE

            if (!isNewer) {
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
            AppUpdateState.Error(mapUpdateError(error))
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

            val conn = openHttpsWithRedirects(
                urlString = info.downloadUrl,
                accept = "application/vnd.android.package-archive, application/octet-stream, */*",
                connectTimeoutMs = 15_000,
                readTimeoutMs = 60_000
            )

            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error(describeHttpError(code, isApkDownload = true))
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
        }.recoverCatching { err ->
            throw IllegalStateException(mapUpdateError(err), err)
        }
    }

    enum class InstallResult {
        LAUNCHED,
        ALREADY_INSTALLED,
        PERMISSION_REQUIRED,
        FAILED
    }

    @Suppress("DEPRECATION")
    private fun isArchiveAlreadyInstalledOrOlder(context: Context, apkFile: File): Boolean = runCatching {
        val pm = context.packageManager
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, 0) ?: return false
        val installedInfo = pm.getPackageInfo(context.packageName, 0)
        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedInfo.longVersionCode
        } else {
            installedInfo.versionCode.toLong()
        }
        archiveInfo.packageName == context.packageName && archiveCode <= installedCode
    }.getOrDefault(false)

    fun installApk(context: Context, apkFile: File): InstallResult {
        if (!apkFile.exists() || apkFile.length() == 0L) return InstallResult.FAILED
        if (isArchiveAlreadyInstalledOrOlder(context, apkFile)) {
            runCatching { apkFile.delete() }
            return InstallResult.ALREADY_INSTALLED
        }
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

    private fun httpGet(urlString: String): String {
        val conn = openHttpsWithRedirects(
            urlString = urlString,
            accept = "application/json",
            connectTimeoutMs = 10_000,
            readTimeoutMs = 15_000
        )
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                error(describeHttpError(code, isApkDownload = false))
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openHttpsWithRedirects(
        urlString: String,
        accept: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        var current = urlString
        repeat(MAX_REDIRECTS + 1) { hop ->
            require(current.startsWith("https://", ignoreCase = true)) {
                "Update URL must use HTTPS."
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
                setRequestProperty("Pragma", "no-cache")
            }
            val code = conn.responseCode
            val isRedirect = code in setOf(
                HttpURLConnection.HTTP_MOVED_PERM,
                HttpURLConnection.HTTP_MOVED_TEMP,
                HttpURLConnection.HTTP_SEE_OTHER,
                307,
                308
            )
            if (!isRedirect) return conn

            val location = conn.getHeaderField("Location")?.trim()
            conn.disconnect()
            if (location.isNullOrBlank()) {
                error("Redirect from update server missing Location header (HTTP $code).")
            }
            if (hop >= MAX_REDIRECTS) {
                error("Too many redirects while reaching update server.")
            }
            current = URL(URL(current), location).toString()
        }
        error("Too many redirects while reaching update server.")
    }

    private fun appendCacheBuster(url: String): String {
        val sep = if (url.contains('?')) "&" else "?"
        return "${url}${sep}t=${System.currentTimeMillis()}"
    }

    private fun describeHttpError(code: Int, isApkDownload: Boolean): String {
        val target = if (isApkDownload) "APK download" else "Update feed"
        return when (code) {
            404 -> if (isApkDownload) {
                "APK file not found (HTTP 404). Make sure the release APK is published to a public releases repo."
            } else {
                "Update feed not found (HTTP 404). If the repo is private, publish update.json & APKs to a public releases repo."
            }
            401, 403 -> "$target denied access (HTTP $code). Check that the releases repo is public and not rate-limited."
            in 500..599 -> "Update server error (HTTP $code). Please retry shortly."
            else -> "$target failed (HTTP $code)."
        }
    }

    private fun mapUpdateError(error: Throwable): String = when (error) {
        is UnknownHostException -> "No internet connection or DNS error while checking updates."
        is SocketTimeoutException -> "Update connection timed out. Check your network and retry."
        is SSLException -> "Secure connection (TLS) failed while reaching update server."
        is JSONException -> "Update manifest is invalid or corrupted (not valid JSON)."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Failed to check for updates."
    }
}
