package org.cashero.ai.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.cashero.ai.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

const val GITHUB_REPO_OWNER = "Achiever10123"
const val GITHUB_REPO_NAME = "Cashero-app"
const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/latest"
const val GITHUB_RELEASES_PAGE_URL = "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/latest"

@Serializable
private data class GitHubAssetJson(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L,
)

@Serializable
private data class GitHubReleaseJson(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubAssetJson> = emptyList(),
)

data class AppUpdateInfo(
    val latestTag: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val sha256Url: String? = null,
    val isUpdateAvailable: Boolean,
)

sealed interface UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val verifying: Boolean = false,
    ) : UpdateDownloadState
    data class ReadyToInstall(val apkPath: String) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

object AppUpdateManager {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdates(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(GITHUB_LATEST_RELEASE_API)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "CasheroAI/${BuildConfig.VERSION_NAME}")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate(currentVersionName, "v$currentVersionName")
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub returned status $code. Try again shortly.")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val info = parseReleaseJson(body, currentVersionName, currentVersionCode)
                ?: return@withContext UpdateCheckResult.UpToDate(currentVersionName, "v$currentVersionName")
            if (info.isUpdateAvailable) {
                UpdateCheckResult.Available(info)
            } else {
                UpdateCheckResult.UpToDate(currentVersionName, info.latestTag)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to check GitHub for updates right now.")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long, verifying: Boolean) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = info.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("This release does not include an APK file."))
        if (!isAllowedDownloadUrl(downloadUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Refusing to download APK from untrusted URL."))
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Remove stale APKs before downloading a new build.
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".apk", ignoreCase = true)) {
                old.delete()
            }
        }

        val targetFile = File(updatesDir, "cashero-ai-update.apk")
        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(downloadUrl)
            val status = connection.responseCode
            if (status !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Download failed (HTTP $status)."))
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: info.apkSizeBytes
            var downloaded = 0L
            var lastReportedMs = 0L

            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportedMs >= 60L || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastReportedMs = now
                            onProgress(downloaded, totalBytes, false)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L || !targetFile.exists()) {
                targetFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK file was empty."))
            }

            val checksumUrl = info.sha256Url
            if (!checksumUrl.isNullOrBlank() && isAllowedDownloadUrl(checksumUrl)) {
                onProgress(downloaded, totalBytes.coerceAtLeast(downloaded), true)
                val expectedHash = fetchSha256(checksumUrl)
                if (expectedHash != null && !verifyFileSha256(targetFile, expectedHash)) {
                    targetFile.delete()
                    return@withContext Result.failure(IllegalStateException("APK checksum verification failed. Please retry."))
                }
            }

            Result.success(targetFile)
        } catch (e: CancellationException) {
            targetFile.delete()
            throw e
        } catch (e: Exception) {
            targetFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String, maxRedirects: Int = 5): HttpURLConnection {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects <= maxRedirects) {
            if (!isAllowedDownloadUrl(currentUrl)) {
                throw IllegalArgumentException("Blocked redirect to untrusted host.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "CasheroAI/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/octet-stream, */*")
            }
            val code = conn.responseCode
            if (code in 301..308 && code != 304 && code != 306) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
                continue
            }
            return conn
        }
        throw IllegalStateException("Too many redirects while downloading update.")
    }

    private fun fetchSha256(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openFollowingRedirects(url)
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            parseSha256Text(text)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun buildInstallUnknownAppsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    internal fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val url = runCatching { URL(rawUrl) }.getOrNull() ?: return false
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        val host = url.host.lowercase()
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host == "githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    internal fun parseSha256Text(rawText: String): String? {
        val match = Regex("\\b([a-fA-F0-9]{64})\\b").find(rawText) ?: return null
        return match.groupValues[1].lowercase()
    }

    internal fun verifyFileSha256(file: File, expectedHex: String): Boolean {
        if (!file.exists()) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(actual.toByteArray(), expectedHex.trim().lowercase().toByteArray())
    }

    internal fun parseReleaseJson(
        rawJson: String,
        currentVersionName: String,
        currentVersionCode: Int,
    ): AppUpdateInfo? {
        val release = runCatching { json.decodeFromString<GitHubReleaseJson>(rawJson) }.getOrNull()
            ?: return null
        if (release.draft || release.tag_name.isBlank()) return null

        val apkAsset = release.assets.firstOrNull { asset ->
            asset.name.equals("cashero-ai-latest.apk", ignoreCase = true)
        } ?: release.assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true)
        }

        val shaAsset = release.assets.firstOrNull { asset ->
            apkAsset != null && asset.name.equals("${apkAsset.name}.sha256", ignoreCase = true)
        } ?: release.assets.firstOrNull { asset ->
            asset.name.endsWith(".sha256", ignoreCase = true)
        }

        val newer = isRemoteNewer(
            remoteTag = release.tag_name,
            remoteName = release.name,
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
        )

        val cleanedNotes = release.body
            .replace("\u2014", "-")
            .trim()
            .take(1200)

        return AppUpdateInfo(
            latestTag = release.tag_name.trim(),
            title = release.name.ifBlank { release.tag_name }.trim(),
            releaseNotes = cleanedNotes,
            releasePageUrl = release.html_url.ifBlank { GITHUB_RELEASES_PAGE_URL },
            apkDownloadUrl = apkAsset?.browser_download_url?.takeIf { isAllowedDownloadUrl(it) },
            apkName = apkAsset?.name?.takeIf { it.isNotBlank() },
            apkSizeBytes = apkAsset?.size ?: 0L,
            sha256Url = shaAsset?.browser_download_url?.takeIf { isAllowedDownloadUrl(it) },
            isUpdateAvailable = newer,
        )
    }

    internal fun isRemoteNewer(
        remoteTag: String,
        remoteName: String = "",
        currentVersionName: String,
        currentVersionCode: Int,
    ): Boolean {
        val remoteSemver = extractVersionParts(remoteTag) ?: extractVersionParts(remoteName)
        val localSemver = extractVersionParts(currentVersionName)
        if (remoteSemver != null && localSemver != null) {
            val cmp = compareVersionParts(remoteSemver, localSemver)
            if (cmp != 0) return cmp > 0
        }
        val remoteBuild = extractBuildNumber(remoteTag) ?: extractBuildNumber(remoteName)
        if (remoteBuild != null) {
            return remoteBuild > currentVersionCode
        }
        return false
    }

    internal fun extractVersionParts(text: String): List<Int>? {
        val match = Regex("v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?").find(text.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        return listOf(major, minor, patch)
    }

    private fun extractBuildNumber(text: String): Int? {
        val match = Regex("(?:build[\\s\\-._]*|\\+)(\\d+)", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun compareVersionParts(a: List<Int>, b: List<Int>): Int {
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) "%.1f MB".format(mb) else "${(bytes / 1024L).coerceAtLeast(1)} KB"
    }
}
