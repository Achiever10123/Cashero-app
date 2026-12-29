package org.cashero.ai.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
private const val UPDATES_DIR_NAME = "updates"
private const val UPDATE_APK_NAME = "cashero-ai-update.apk"
private const val UPDATE_PART_NAME = "cashero-ai-update.apk.part"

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

sealed interface UpdateCompatibility {
    data object Compatible : UpdateCompatibility
    data class SignatureMismatch(
        val installedSha1: String?,
        val downloadedSha1: String?,
    ) : UpdateCompatibility
    data class VersionDowngrade(
        val installedVersionCode: Long,
        val downloadedVersionCode: Long,
    ) : UpdateCompatibility
    data class InvalidPackage(val reason: String) : UpdateCompatibility
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val verifying: Boolean = false,
    ) : UpdateDownloadState
    data class ReadyToInstall(
        val apkPath: String,
        val compatibility: UpdateCompatibility = UpdateCompatibility.Compatible,
    ) : UpdateDownloadState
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
            if (code == 403) {
                return@withContext UpdateCheckResult.Error("GitHub rate limit reached. Please try again in a few minutes.")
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
        } catch (e: java.net.UnknownHostException) {
            UpdateCheckResult.Error("No internet connection. Connect to the internet and retry.")
        } catch (e: java.net.SocketTimeoutException) {
            UpdateCheckResult.Error("Timed out contacting GitHub. Check your connection and retry.")
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to check GitHub for updates right now.")
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Removes any leftover APK files from previous successful updates or cancelled downloads.
     */
    fun cleanupOldUpdateApks(
        context: Context,
        currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
    ): Int {
        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!updatesDir.exists()) return 0
        var deleted = 0
        updatesDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val lower = file.name.lowercase()
            val shouldDelete = when {
                lower.endsWith(".part") || lower.endsWith(".tmp") -> true
                lower.endsWith(".apk") -> {
                    val archiveVersion = readArchiveVersionCode(context.packageManager, file)
                    // Delete once installed (archive <= current), corrupted, or stale (> 7 days).
                    val ageMs = System.currentTimeMillis() - file.lastModified()
                    archiveVersion == null || archiveVersion <= currentVersionCode || ageMs > 7L * 24L * 3_600_000L
                }
                else -> false
            }
            if (shouldDelete && file.delete()) {
                deleted++
            }
        }
        return deleted
    }

    fun deleteCachedUpdateApks(context: Context) {
        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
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

        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
        // Remove all stale APKs and partial files before starting a fresh download.
        deleteCachedUpdateApks(context)

        val partFile = File(updatesDir, UPDATE_PART_NAME)
        val targetFile = File(updatesDir, UPDATE_APK_NAME)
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
                FileOutputStream(partFile).use { output ->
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

            if (downloaded <= 0L || !partFile.exists()) {
                partFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK file was empty."))
            }

            val checksumUrl = info.sha256Url
            if (!checksumUrl.isNullOrBlank() && isAllowedDownloadUrl(checksumUrl)) {
                onProgress(downloaded, totalBytes.coerceAtLeast(downloaded), true)
                val expectedHash = fetchSha256(checksumUrl)
                if (expectedHash != null && !verifyFileSha256(partFile, expectedHash)) {
                    partFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException("APK checksum verification failed. The file may be corrupted, please retry.")
                    )
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            Result.success(targetFile)
        } catch (e: CancellationException) {
            partFile.delete()
            targetFile.delete()
            throw e
        } catch (e: java.net.UnknownHostException) {
            partFile.delete()
            Result.failure(IllegalStateException("Lost internet connection during download. Please retry."))
        } catch (e: java.net.SocketTimeoutException) {
            partFile.delete()
            Result.failure(IllegalStateException("Download timed out. Please retry on a faster connection."))
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Checks package name, versionCode, and signing certificate before Android's installer runs,
     * catching "App not installed as package conflicts with an existing package" proactively.
     */
    fun verifyUpdateCompatibility(context: Context, apkFile: File): UpdateCompatibility {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return UpdateCompatibility.InvalidPackage("Downloaded APK file is missing or empty.")
        }
        val pm = context.packageManager
        val signingFlag = getSigningFlags()
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(signingFlag.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, signingFlag)
            }
        }.getOrNull() ?: return UpdateCompatibility.InvalidPackage("Could not read APK package metadata.")

        if (archiveInfo.packageName != context.packageName) {
            return UpdateCompatibility.InvalidPackage(
                "Package ID mismatch (${archiveInfo.packageName} vs ${context.packageName})."
            )
        }

        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(signingFlag.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, signingFlag)
            }
        }.getOrNull() ?: return UpdateCompatibility.Compatible

        val installedCerts = extractCertDigests(installedInfo, "SHA-256")
        val downloadedCerts = extractCertDigests(archiveInfo, "SHA-256")
        if (installedCerts.isNotEmpty() && downloadedCerts.isNotEmpty() && installedCerts != downloadedCerts) {
            return UpdateCompatibility.SignatureMismatch(
                installedSha1 = extractCertDigests(installedInfo, "SHA-1").firstOrNull()?.formatColonHex(),
                downloadedSha1 = extractCertDigests(archiveInfo, "SHA-1").firstOrNull()?.formatColonHex(),
            )
        }

        val installedVersion = readVersionCode(installedInfo)
        val downloadedVersion = readVersionCode(archiveInfo)
        if (downloadedVersion < installedVersion) {
            return UpdateCompatibility.VersionDowngrade(installedVersion, downloadedVersion)
        }

        return UpdateCompatibility.Compatible
    }

    fun getInstalledSigningSha1(context: Context): String? {
        val pm = context.packageManager
        val signingFlag = getSigningFlags()
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(signingFlag.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, signingFlag)
            }
        }.getOrNull() ?: return null
        return extractCertDigests(info, "SHA-1").firstOrNull()?.formatColonHex()
    }

    private fun readArchiveVersionCode(pm: PackageManager, apkFile: File): Long? {
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        }.getOrNull() ?: return null
        return readVersionCode(info)
    }

    private fun readVersionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()

    private fun getSigningFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun extractCertDigests(info: PackageInfo, algorithm: String): Set<String> {
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            val sigs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            sigs?.map { it.toByteArray() } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.map { it.toByteArray() } ?: emptyList()
        }
        return sigBytes.mapNotNull { bytes ->
            runCatching {
                MessageDigest.getInstance(algorithm).digest(bytes)
                    .joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    private fun String.formatColonHex(): String =
        uppercase().chunked(2).joinToString(":")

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

    fun buildAppInfoIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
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

        val cleanedTitle = sanitizeReleaseTitle(release.name, release.tag_name)
        val cleanedNotes = sanitizeReleaseNotes(release.body)

        return AppUpdateInfo(
            latestTag = release.tag_name.trim(),
            title = cleanedTitle,
            releaseNotes = cleanedNotes,
            releasePageUrl = release.html_url.ifBlank { GITHUB_RELEASES_PAGE_URL },
            apkDownloadUrl = apkAsset?.browser_download_url?.takeIf { isAllowedDownloadUrl(it) },
            apkName = apkAsset?.name?.takeIf { it.isNotBlank() },
            apkSizeBytes = apkAsset?.size ?: 0L,
            sha256Url = shaAsset?.browser_download_url?.takeIf { isAllowedDownloadUrl(it) },
            isUpdateAvailable = newer,
        )
    }

    internal fun sanitizeReleaseTitle(rawTitle: String, fallbackTag: String): String {
        val base = rawTitle.ifBlank { fallbackTag }.trim().replace("\u2014", "-")
        return base
            .replace(Regex("\\s*\\((?:build|commit)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+build\\s+`?\\d+`?$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .ifBlank { fallbackTag.trim() }
    }

    internal fun sanitizeReleaseNotes(rawNotes: String): String {
        val normalized = rawNotes
            .replace("\u2014", "-")
            .replace("\r", "")
        if (normalized.isBlank()) return ""

        val droppedBulletLabelRegex = Regex(
            "^[-*]\\s*\\*\\*(?:build|run|built|trigger|latest commit|commit|commit time|sha-256|sha-1|signing sha-1|signing key|checksum|direct download|workflow run|release page):\\*\\*",
            RegexOption.IGNORE_CASE,
        )
        val headingRegex = Regex("^#{1,6}\\s+(.+)$")
        val skipSectionHeadingRegex = Regex("^how to install\\b", RegexOption.IGNORE_CASE)
        val trailingCommitHashRegex = Regex("\\s*\\(`?[0-9a-fA-F]{7,40}`?\\)\\s*$")
        val inlineBuildMetaRegex = Regex("\\s*\\((?:build|run|commit)[^)]*\\)", RegexOption.IGNORE_CASE)
        val publishedDateRegex = Regex(
            "^([-*]\\s*\\*\\*)(?:Published)(\\*\\*:\\s*)(\\d{4}-\\d{2}-\\d{2}).*$",
            RegexOption.IGNORE_CASE,
        )
        val publishedDateAltRegex = Regex(
            "^([-*]\\s*\\*\\*Published:\\*\\*\\s*)(\\d{4}-\\d{2}-\\d{2}).*$",
            RegexOption.IGNORE_CASE,
        )
        val directInstallIntroRegex = Regex("^Direct install APK for\\b", RegexOption.IGNORE_CASE)

        val keptLines = mutableListOf<String>()
        var skippingSection = false

        for (rawLine in normalized.split("\n")) {
            val trimmed = rawLine.trim()
            val headingMatch = headingRegex.find(trimmed)
            if (headingMatch != null) {
                val headingTitle = headingMatch.groupValues[1].trim()
                skippingSection = skipSectionHeadingRegex.containsMatchIn(headingTitle)
                if (!skippingSection) {
                    keptLines.add(trimmed)
                }
                continue
            }

            if (skippingSection) continue
            if (directInstallIntroRegex.containsMatchIn(trimmed)) continue
            if (droppedBulletLabelRegex.containsMatchIn(trimmed)) continue

            var cleanedLine = rawLine.trimEnd()
            if (publishedDateAltRegex.matches(trimmed)) {
                val date = publishedDateAltRegex.find(trimmed)?.groupValues?.getOrNull(2).orEmpty()
                cleanedLine = "- **Released:** $date"
            } else if (publishedDateRegex.matches(trimmed)) {
                val date = publishedDateRegex.find(trimmed)?.groupValues?.getOrNull(3).orEmpty()
                cleanedLine = "- **Released:** $date"
            } else if (trimmed.startsWith("-") || trimmed.startsWith("*")) {
                cleanedLine = cleanedLine
                    .replace(inlineBuildMetaRegex, "")
                    .replace(trailingCommitHashRegex, "")
                    .trimEnd()
            }

            keptLines.add(cleanedLine)
        }

        // Remove section headings that ended up with no content under them
        val finalLines = mutableListOf<String>()
        for (i in keptLines.indices) {
            val line = keptLines[i]
            val trimmed = line.trim()
            if (headingRegex.matches(trimmed)) {
                val hasContent = keptLines.drop(i + 1)
                    .takeWhile { !headingRegex.matches(it.trim()) }
                    .any { it.isNotBlank() }
                if (!hasContent) continue
            }
            finalLines.add(line)
        }

        return finalLines
            .joinToString("\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .take(4000)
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
