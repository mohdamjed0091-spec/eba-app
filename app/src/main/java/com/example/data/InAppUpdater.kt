package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class RemoteAppUpdate(
    val versionName: String,
    val downloadUrl: String,
    val notes: String
)

sealed interface InAppUpdateState {
    data object Idle : InAppUpdateState
    data class Downloading(val progressPercent: Int?) : InAppUpdateState
    data object ReadyToInstall : InAppUpdateState
    data class Error(val message: String) : InAppUpdateState
}

/**
 * Downloads an APK from an HTTPS URL into app cache and launches Android's package installer
 * via FileProvider, eliminating the need to leave the app when a direct APK URL is provided.
 */
object InAppUpdater {
    private const val UPDATES_DIR = "updates"
    private const val APK_FILE_NAME = "eba-update.apk"
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val GITHUB_LATEST_RELEASE_URL =
        "https://api.github.com/repos/mohdamjed0091-spec/eba-app/releases/latest"

    /**
     * Checks GitHub Releases for a newer APK than [installedVersionName].
     * Returns null if up-to-date, offline, or no APK asset is attached.
     */
    suspend fun fetchLatestGitHubRelease(installedVersionName: String): RemoteAppUpdate? =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(GITHUB_LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = CONNECT_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "EBA-Android-Updater")
                }
                if (conn.responseCode !in 200..299) return@withContext null
                val bodyText = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(bodyText)
                val tagName = json.optString("tag_name", "").trim()
                val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
                if (remoteVersion.isEmpty() || !isRemoteVersionNewer(remoteVersion, installedVersionName)) {
                    return@withContext null
                }
                val assets = json.optJSONArray("assets") ?: return@withContext null
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                        apkUrl = url
                        break
                    }
                }
                if (apkUrl.isEmpty()) return@withContext null
                val notes = json.optString("body", "").trim().lineSequence().firstOrNull().orEmpty().take(180)
                RemoteAppUpdate(
                    versionName = remoteVersion,
                    downloadUrl = apkUrl,
                    notes = notes
                )
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    fun isRemoteVersionNewer(remoteVersion: String, installedVersion: String): Boolean {
        val remoteParts = remoteVersion.removePrefix("v").removePrefix("V")
            .split(".")
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val localParts = installedVersion.removePrefix("v").removePrefix("V")
            .split(".")
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    fun getCachedApkFile(context: Context): File {
        val dir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        return File(dir, APK_FILE_NAME)
    }

    /**
     * Converts common Google Drive share links into direct-download URLs when possible.
     */
    fun normalizeApkUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val driveFileRegex = Regex("""^https://drive\.google\.com/file/d/([a-zA-Z0-9_-]+)""")
        val driveMatch = driveFileRegex.find(trimmed)
        if (driveMatch != null) {
            val fileId = driveMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&id=$fileId&confirm=t"
        }
        val driveOpenRegex = Regex("""^https://drive\.google\.com/open\?id=([a-zA-Z0-9_-]+)""")
        val openMatch = driveOpenRegex.find(trimmed)
        if (openMatch != null) {
            val fileId = openMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&id=$fileId&confirm=t"
        }
        return trimmed
    }

    suspend fun downloadApk(
        context: Context,
        rawUrl: String,
        onProgress: (Int?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeApkUrl(rawUrl)
        if (!cleanUrl.startsWith("https://") || cleanUrl.length <= 8) {
            return@withContext Result.failure(
                IllegalArgumentException(context.getString(R.string.settings_update_url_error))
            )
        }

        val targetFile = getCachedApkFile(context)
        val partFile = File(targetFile.parentFile, "$APK_FILE_NAME.part")
        if (partFile.exists()) partFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(cleanUrl)
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException(context.getString(R.string.update_download_failed_http, statusCode))
                )
            }

            val contentType = connection.contentType.orEmpty().lowercase()
            if (contentType.contains("text/html")) {
                return@withContext Result.failure(NonApkResponseException())
            }

            val totalBytes = connection.contentLengthLong
            onProgress(if (totalBytes > 0L) 0 else null)

            var bytesReadTotal = 0L
            var lastReportedPercent = -1
            var isZipMagicChecked = false

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (!isZipMagicChecked && read >= 2) {
                            isZipMagicChecked = true
                            // Every valid .apk is a ZIP archive starting with 'PK' (0x50 0x4B).
                            if (buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                                return@withContext Result.failure(NonApkResponseException())
                            }
                        }
                        output.write(buffer, 0, read)
                        bytesReadTotal += read
                        if (totalBytes > 0L) {
                            val percent = ((bytesReadTotal * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }

            if (bytesReadTotal <= 0L || !partFile.exists()) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException(context.getString(R.string.update_download_failed_generic))
                )
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (e: NonApkResponseException) {
            partFile.delete()
            Result.failure(e)
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: context.getString(R.string.update_download_failed_generic)
                )
            )
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Launches the Android system package installer for [apkFile], or opens the
     * "Install unknown apps" permission screen first on Android 8.0+ if not yet allowed.
     *
     * @return true if the installer activity was launched, false if permission settings were opened.
     */
    fun launchApkInstaller(
        context: Context,
        apkFile: File,
        onError: (String) -> Unit
    ): Boolean {
        if (!apkFile.exists()) {
            onError(context.getString(R.string.update_download_failed_generic))
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            try {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                onError(context.getString(R.string.update_allow_unknown_sources))
            } catch (_: Exception) {
                onError(context.getString(R.string.update_install_failed))
            }
            return false
        }

        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        } catch (_: Exception) {
            onError(context.getString(R.string.update_install_failed))
            false
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val url = URL(currentUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "EBA-Android-Updater")
            }
            conn.connect()
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location").orEmpty().trim()
                conn.disconnect()
                if (!location.startsWith("https://")) {
                    throw IllegalStateException("Redirect target must use https://")
                }
                currentUrl = location
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading update")
    }
}

class NonApkResponseException : Exception("URL did not return a direct APK file")
