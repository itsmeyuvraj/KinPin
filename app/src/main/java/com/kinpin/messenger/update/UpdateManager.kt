package com.kinpin.messenger.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class UpdateChannel(val label: String) {
    STABLE("Stable"),
    ALPHA("Alpha")
}

data class AppUpdateInfo(
    val isUpdateAvailable: Boolean,
    val latestVersionName: String,
    val latestVersionCode: Long = 0L,
    val releaseNotes: String = "",
    val downloadUrl: String = "",
    val statusMessage: String? = null
)

/**
 * MySocial-style in-app updater powered by GitHub Releases.
 * Checks Stable (latest non-prerelease) or Alpha (newest release including prereleases),
 * downloads KinPin.apk into cacheDir/updates/, verifies size, and prompts Android install.
 */
class UpdateManager(private val context: Context) {

    companion object {
        private const val TAG = "UpdateManager"
        const val GITHUB_REPO = "itsmeyuvraj/KinPin"
        private const val GITHUB_LATEST_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
        private const val GITHUB_RELEASES_URL = "https://api.github.com/repos/$GITHUB_REPO/releases?per_page=15"
    }

    val currentVersionName: String
        get() = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "0.1.0"
        }.getOrDefault("0.1.0")

    val currentVersionCode: Long
        get() = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong()
        }.getOrDefault(1L)

    suspend fun checkForUpdate(channel: UpdateChannel = UpdateChannel.ALPHA): AppUpdateInfo =
        withContext(Dispatchers.IO) {
            val targetUrl = if (channel == UpdateChannel.STABLE) GITHUB_LATEST_URL else GITHUB_RELEASES_URL
            try {
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "KinPin-Android")
                }

                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    conn.disconnect()
                    return@withContext AppUpdateInfo(
                        isUpdateAvailable = false,
                        latestVersionName = currentVersionName,
                        latestVersionCode = currentVersionCode,
                        releaseNotes = getEmbeddedReleaseNotes(),
                        statusMessage = "Updates aren't available right now."
                    )
                }
                if (code !in 200..299) {
                    conn.disconnect()
                    return@withContext AppUpdateInfo(
                        isUpdateAvailable = false,
                        latestVersionName = currentVersionName,
                        latestVersionCode = currentVersionCode,
                        releaseNotes = getEmbeddedReleaseNotes(),
                        statusMessage = "Couldn't check for updates right now."
                    )
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val releaseJson: JSONObject? = if (channel == UpdateChannel.STABLE) {
                    JSONObject(body)
                } else {
                    pickBestRelease(JSONArray(body))
                }

                if (releaseJson != null) {
                    val tagName = releaseJson.optString("tag_name", "")
                    val notes = releaseJson.optString("body", "").ifBlank { "Bug fixes and improvements." }
                    var apkUrl = ""
                    val assets = releaseJson.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "")
                                break
                            }
                        }
                    }
                    if (apkUrl.isBlank() && tagName.isNotBlank()) {
                        apkUrl = "https://github.com/$GITHUB_REPO/releases/download/$tagName/KinPin.apk"
                    }

                    if (tagName.isNotBlank() && isNewerVersion(tagName, currentVersionName)) {
                        return@withContext AppUpdateInfo(
                            isUpdateAvailable = true,
                            latestVersionName = tagName,
                            latestVersionCode = 0L,
                            releaseNotes = notes,
                            downloadUrl = apkUrl
                        )
                    }

                    return@withContext AppUpdateInfo(
                        isUpdateAvailable = false,
                        latestVersionName = tagName.ifBlank { currentVersionName },
                        latestVersionCode = currentVersionCode,
                        releaseNotes = notes,
                        statusMessage = "You're on the latest version."
                    )
                }
            } catch (e: Exception) {
                Log.d(TAG, "Update check failed: ${e.localizedMessage}")
                return@withContext AppUpdateInfo(
                    isUpdateAvailable = false,
                    latestVersionName = currentVersionName,
                    latestVersionCode = currentVersionCode,
                    releaseNotes = getEmbeddedReleaseNotes(),
                    statusMessage = "Couldn't check for updates. Check your connection."
                )
            }

            AppUpdateInfo(
                isUpdateAvailable = false,
                latestVersionName = currentVersionName,
                latestVersionCode = currentVersionCode,
                releaseNotes = getEmbeddedReleaseNotes(),
                statusMessage = "You're on the latest version."
            )
        }

    private fun pickBestRelease(array: JSONArray): JSONObject? {
        var best: JSONObject? = null
        var bestTag = ""
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            val tag = obj.optString("tag_name", "")
            if (tag.isBlank()) continue
            if (best == null || isNewerVersion(tag, bestTag)) {
                best = obj
                bestTag = tag
            }
        }
        return best
    }

    fun getEmbeddedReleaseNotes(): String {
        return runCatching {
            context.assets.open("release_notes.txt").bufferedReader().use { it.readText() }.trim()
        }.getOrDefault("")
    }

    suspend fun downloadApk(
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
        val apkFile = File(updatesDir, "KinPin_update.apk").apply { if (exists()) delete() }

        try {
            var currentUrl = downloadUrl
            var conn: HttpURLConnection? = null
            var redirects = 0
            while (redirects < 5) {
                val attempt = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    setRequestProperty("User-Agent", "KinPin-Android")
                }
                val respCode = attempt.responseCode
                if (respCode in listOf(301, 302, 303, 307, 308)) {
                    val next = attempt.getHeaderField("Location")
                    attempt.disconnect()
                    if (next.isNullOrBlank()) break
                    currentUrl = next
                    redirects++
                } else {
                    conn = attempt
                    break
                }
            }

            val activeConn = conn ?: return@withContext null
            if (activeConn.responseCode !in 200..299) {
                activeConn.disconnect()
                return@withContext null
            }

            val contentLength = activeConn.contentLengthLong
            var totalRead = 0L
            activeConn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        totalRead += read
                        if (contentLength > 0L) {
                            onProgress((totalRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
            activeConn.disconnect()

            if (contentLength > 0L && totalRead < contentLength) {
                apkFile.delete()
                return@withContext null
            }
            apkFile
        } catch (e: Exception) {
            Log.e(TAG, "APK download failed: ${e.localizedMessage}", e)
            apkFile.delete()
            null
        }
    }

    fun promptInstall(apkFile: File) {
        if (!apkFile.exists()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(permIntent)
            return
        }
        runCatching {
            val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(installIntent)
        }.onFailure { err ->
            Log.e(TAG, "Failed to launch installer: ${err.localizedMessage}", err)
        }
    }

    internal fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val cleanRemote = remoteVersion.trimStart('v', 'V').trim()
        val cleanCurrent = currentVersion.trimStart('v', 'V').trim()

        val remoteCore = cleanRemote.substringBefore('-').substringBefore('+')
        val currentCore = cleanCurrent.substringBefore('-').substringBefore('+')
        val remotePre = cleanRemote.substringAfter('-', "")
        val currentPre = cleanCurrent.substringAfter('-', "")

        val remoteParts = remoteCore.split(".").mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val currentParts = currentCore.split(".").mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }

        // Same core version: stable > prerelease; alpha.3 > alpha.2
        if (currentPre.isNotEmpty() && remotePre.isEmpty()) return true
        if (currentPre.isEmpty() && remotePre.isNotEmpty()) return false
        if (currentPre.isNotEmpty() && remotePre.isNotEmpty()) {
            val rNum = remotePre.substringAfterLast('.').toIntOrNull()
            val cNum = currentPre.substringAfterLast('.').toIntOrNull()
            if (rNum != null && cNum != null && remotePre.substringBeforeLast('.') == currentPre.substringBeforeLast('.')) {
                return rNum > cNum
            }
            return remotePre > currentPre
        }
        return false
    }
}
