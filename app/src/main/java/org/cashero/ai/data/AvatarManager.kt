package org.cashero.ai.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.math.min

/**
 * Secure, zero-permission profile picture manager.
 * - Custom images come from Android Photo Picker (no broad storage permission).
 * - Remote Google photos are validated against HTTPS + trusted Google hosts.
 * - Every image is decoded with bounds checking, center-cropped to max 256x256,
 *   re-encoded to JPEG (implicitly stripping EXIF metadata), and stored inside
 *   app-private filesDir/avatars/<sha256(uid)>.jpg with canonical path verification.
 */
object AvatarManager {
    private const val AVATAR_DIR = "avatars"
    private const val MAX_INPUT_BYTES = 8 * 1024 * 1024
    private const val MAX_REMOTE_BYTES = 2 * 1024 * 1024
    private const val TARGET_SIZE_PX = 256
    private const val MAX_DIMENSION_PX = 4096
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000
    const val MAX_AVATAR_BASE64_LENGTH = 160_000

    internal fun isValidBase64Length(length: Int): Boolean = length in 16..MAX_AVATAR_BASE64_LENGTH

    private val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    private val ALLOWED_GOOGLE_HOST_SUFFIXES = listOf(
        "googleusercontent.com",
        "ggpht.com",
    )

    internal fun safeFileKey(userId: String): String {
        val cleaned = userId.trim().ifEmpty { GUEST_USER_ID }
        val digest = MessageDigest.getInstance("SHA-256").digest(cleaned.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    internal fun isAllowedRemoteAvatarUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank() || rawUrl.length > 1024) return false
        return try {
            val uri = URI(rawUrl.trim())
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            ALLOWED_GOOGLE_HOST_SUFFIXES.any { suffix ->
                host == suffix || host.endsWith(".$suffix")
            }
        } catch (_: Exception) {
            false
        }
    }

    internal fun isSupportedImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return isJpeg || isPng || isWebp
    }

    private fun resolveAvatarFile(context: Context, userId: String): File {
        val dir = File(context.applicationContext.filesDir, AVATAR_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val target = File(dir, "${safeFileKey(userId)}.jpg")
        val canonicalDir = dir.canonicalPath + File.separator
        val canonicalTarget = target.canonicalPath
        require(canonicalTarget.startsWith(canonicalDir)) { "Invalid avatar path" }
        return target
    }

    fun hasAvatar(context: Context, userId: String): Boolean {
        val file = runCatching { resolveAvatarFile(context, userId) }.getOrNull() ?: return false
        return file.exists() && file.length() > 0L
    }

    suspend fun loadAvatarBitmap(context: Context, userId: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = runCatching { resolveAvatarFile(context, userId) }.getOrNull() ?: return@withContext null
        if (!file.exists() || file.length() <= 0L || file.length() > MAX_REMOTE_BYTES) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    suspend fun saveCustomAvatarFromUri(
        context: Context,
        userId: String,
        uri: Uri,
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.applicationContext.contentResolver
            val mime = resolver.getType(uri)?.lowercase()
            require(mime == null || mime in ALLOWED_MIME_TYPES) {
                "Choose a JPG, PNG, or WebP image."
            }
            val bytes = resolver.openInputStream(uri)?.use { stream ->
                readBounded(stream, MAX_INPUT_BYTES)
            } ?: error("Could not read the selected image.")
            require(isSupportedImageHeader(bytes)) {
                "Selected file is not a valid image."
            }
            val sanitized = decodeCropAndScale(bytes)
                ?: error("Could not process the selected image.")
            writeSanitizedJpeg(context, userId, sanitized)
            sanitized
        }
    }

    suspend fun fetchGoogleAvatarIfMissing(
        context: Context,
        userId: String,
        photoUrl: String?,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val existing = loadAvatarBitmap(context, userId)
        if (existing != null) return@withContext existing
        val rawUrl = photoUrl?.trim().orEmpty()
        if (!isAllowedRemoteAvatarUrl(rawUrl)) return@withContext null

        runCatching {
            val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "image/jpeg,image/png,image/webp")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val contentType = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
                if (contentType != null && contentType !in ALLOWED_MIME_TYPES) return@runCatching null
                val bytes = conn.inputStream.use { stream -> readBounded(stream, MAX_REMOTE_BYTES) }
                if (!isSupportedImageHeader(bytes)) return@runCatching null
                val sanitized = decodeCropAndScale(bytes) ?: return@runCatching null
                writeSanitizedJpeg(context, userId, sanitized)
                sanitized
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun encodeBitmapToBase64(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
        val qualities = listOf(82, 68, 52)
        for (quality in qualities) {
            val out = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (!ok) continue
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (isValidBase64Length(encoded.length)) {
                return@withContext encoded
            }
        }
        null
    }

    suspend fun saveAvatarFromBase64(
        context: Context,
        userId: String,
        base64: String,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cleaned = base64.trim()
        if (!isValidBase64Length(cleaned.length)) return@withContext null
        runCatching {
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            if (bytes.size > MAX_REMOTE_BYTES || !isSupportedImageHeader(bytes)) {
                return@runCatching null
            }
            val sanitized = decodeCropAndScale(bytes) ?: return@runCatching null
            writeSanitizedJpeg(context, userId, sanitized)
            sanitized
        }.getOrNull()
    }

    suspend fun deleteAvatar(context: Context, userId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveAvatarFile(context, userId)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    suspend fun copyAvatarIfMissing(
        context: Context,
        fromUserId: String,
        toUserId: String,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (hasAvatar(context, toUserId)) return@withContext loadAvatarBitmap(context, toUserId)
        val source = loadAvatarBitmap(context, fromUserId) ?: return@withContext null
        runCatching { writeSanitizedJpeg(context, toUserId, source) }.getOrNull() ?: return@withContext null
        source
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { "Image is too large. Choose a smaller photo." }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun decodeCropAndScale(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0 || w > MAX_DIMENSION_PX || h > MAX_DIMENSION_PX) {
            return null
        }
        var sampleSize = 1
        while ((w / sampleSize) > TARGET_SIZE_PX * 2 && (h / sampleSize) > TARGET_SIZE_PX * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val size = min(decoded.width, decoded.height)
        val x = (decoded.width - size) / 2
        val y = (decoded.height - size) / 2
        val cropped = Bitmap.createBitmap(decoded, x, y, size, size)
        if (cropped !== decoded) decoded.recycle()
        val scaled = if (size != TARGET_SIZE_PX) {
            Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true).also {
                if (it !== cropped) cropped.recycle()
            }
        } else {
            cropped
        }
        return scaled
    }

    private fun writeSanitizedJpeg(context: Context, userId: String, bitmap: Bitmap) {
        val target = resolveAvatarFile(context, userId)
        val temp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(temp).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
            fos.fd.sync()
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }
}
