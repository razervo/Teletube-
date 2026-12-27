package com.teletube.app.engine

import android.os.Build
import com.teletube.app.BuildConfig
import com.teletube.app.model.AppUpdateInfo
import com.teletube.app.model.AppUpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateChecker {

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
            val minSdk = json.optInt("minSdk", 24)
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
