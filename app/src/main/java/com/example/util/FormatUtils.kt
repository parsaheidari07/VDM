package com.example.util

import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.data.local.SmartSortRuleEntity
import java.io.File
import java.io.FileInputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown"
        if (bytes == 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups == 0) {
            String.format(Locale.US, "%d %s", bytes, units[0])
        } else {
            String.format(Locale.US, "%.2f %s", value, units[digitGroups])
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 B/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(remainingBytes: Long, speedBytesPerSec: Long): String {
        if (remainingBytes <= 0L || speedBytesPerSec <= 0L) return "--:--"
        val totalSeconds = remainingBytes / speedBytesPerSec
        if (totalSeconds > 86400 * 7) return ">7d"
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %02dm", hours, minutes)
            else -> String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val sec = ms / 1000
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatTimestamp(ms: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        return sdf.format(Date(ms))
    }

    fun formatDateShort(ms: Long): String {
        if (ms <= 0L) return "—"
        val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
        return sdf.format(Date(ms))
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim('.')
        return if (cleaned.isBlank()) "download_${System.currentTimeMillis()}.bin" else cleaned.take(180)
    }

    fun inferFileNameFromUrl(url: String, contentDisposition: String? = null, mimeType: String? = null): String {
        if (!contentDisposition.isNullOrBlank()) {
            val utf8Match = Regex("filename\\*=UTF-8''([^;\\r\\n]+)", RegexOption.IGNORE_CASE).find(contentDisposition)
            if (utf8Match != null) {
                return sanitizeFileName(runCatching { URLDecoder.decode(utf8Match.groupValues[1], "UTF-8") }.getOrDefault(utf8Match.groupValues[1]))
            }
            val plainMatch = Regex("filename=\"?([^\";\\r\\n]+)\"?", RegexOption.IGNORE_CASE).find(contentDisposition)
            if (plainMatch != null) {
                return sanitizeFileName(plainMatch.groupValues[1])
            }
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val lastSeg = uri?.lastPathSegment?.substringBefore('?')?.substringBefore('#')
        val candidate = if (!lastSeg.isNullOrBlank() && lastSeg.length < 150) {
            runCatching { URLDecoder.decode(lastSeg, "UTF-8") }.getOrDefault(lastSeg)
        } else {
            "vdm_file_${System.currentTimeMillis()}"
        }
        val sanitized = sanitizeFileName(candidate)
        if (!sanitized.contains('.') && !mimeType.isNullOrBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.substringBefore(';').trim())
            if (!ext.isNullOrBlank()) return "$sanitized.$ext"
        }
        return sanitized
    }

    fun resolveCategoryAndFolder(
        fileName: String,
        rules: List<SmartSortRuleEntity>,
        smartSortEnabled: Boolean
    ): Pair<String, String> {
        if (!smartSortEnabled) return "Other" to "Other"
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isBlank()) return "Other" to "Other"
        for (rule in rules) {
            if (!rule.enabled) continue
            val exts = rule.extensionsCsv.split(',').map { it.trim().lowercase(Locale.US) }
            if (ext in exts) {
                return rule.categoryName to rule.folderName
            }
        }
        return "Other" to "Other"
    }

    fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isBlank()) return "application/octet-stream"
        val explicit = when (ext) {
            "apk" -> "application/vnd.android.package-archive"
            "m3u8" -> "application/vnd.apple.mpegurl"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts", "m2ts" -> "video/mp2t"
            "flv" -> "video/x-flv"
            "3gp" -> "video/3gpp"
            "wmv" -> "video/x-ms-wmv"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "epub" -> "application/epub+zip"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "txt", "log", "srt", "ass", "vtt" -> "text/plain"
            else -> null
        }
        return explicit
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    fun isDownloadableUrl(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("magnet:?", ignoreCase = true)
    }

    /**
     * Extracts all separate downloadable URLs (http, https, magnet) from arbitrary clipboard/batch text,
     * handling newline-separated lists, space/comma-separated links, mixed text, and ADM wildcard ranges [01-10].
     */
    fun extractUrlsFromText(rawInput: String): List<String> {
        if (rawInput.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        val rangeRegex = Regex("\\[(\\d+)-(\\d+)]")
        val urlTokenRegex = Regex("(?:https?://|magnet:\\?)[^\\s\"'<>]+", RegexOption.IGNORE_CASE)

        for (match in urlTokenRegex.findAll(rawInput)) {
            var token = match.value.trim()
            if (!token.startsWith("magnet:?", ignoreCase = true)) {
                token = token.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
            }
            if (token.isBlank()) continue

            val rangeMatch = rangeRegex.find(token)
            if (rangeMatch != null) {
                val startStr = rangeMatch.groupValues[1]
                val endStr = rangeMatch.groupValues[2]
                val start = startStr.toIntOrNull()
                val end = endStr.toIntOrNull()
                if (start != null && end != null && end >= start && (end - start) <= 200) {
                    val padLen = if (startStr.startsWith("0")) startStr.length else 0
                    for (n in start..end) {
                        val formatted = if (padLen > 0) n.toString().padStart(padLen, '0') else n.toString()
                        result += token.replaceRange(rangeMatch.range, formatted)
                    }
                    continue
                }
            }

            if (isDownloadableUrl(token)) {
                result += token
            }
        }
        return result.distinct()
    }

    /**
     * Expands ADM-style wildcard numeric patterns and extracts all separate URLs.
     */
    fun expandBatchUrls(rawInput: String): List<String> = extractUrlsFromText(rawInput)

    fun computeFileHashes(file: File): Pair<String, String> {
        if (!file.exists() || !file.isFile) return "" to ""
        val md5 = MessageDigest.getInstance("MD5")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                md5.update(buffer, 0, read)
                sha256.update(buffer, 0, read)
            }
        }
        val md5Hex = md5.digest().joinToString("") { "%02x".format(it) }
        val shaHex = sha256.digest().joinToString("") { "%02x".format(it) }
        return md5Hex to shaHex
    }

    fun formatDaysMask(mask: Int): String {
        if (mask == 127) return "Every day"
        if (mask == 31) return "Weekdays"
        if (mask == 96) return "Weekends"
        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val active = names.indices.filter { (mask and (1 shl it)) != 0 }.map { names[it] }
        return if (active.isEmpty()) "No days" else active.joinToString(", ")
    }
}
