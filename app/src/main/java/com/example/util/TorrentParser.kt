package com.example.util

import android.net.Uri
import java.security.MessageDigest

data class TorrentFileEntry(
    val path: String,
    val sizeBytes: Long,
    val webSeedUrl: String? = null
)

data class ParsedTorrentInfo(
    val name: String,
    val infoHash: String,
    val totalBytes: Long,
    val pieceLength: Long,
    val trackers: List<String>,
    val webSeeds: List<String>,
    val files: List<TorrentFileEntry>,
    val isMagnetOnly: Boolean
)

/**
 * Pure Kotlin BEncode (.torrent) & Magnet URI parser.
 * Supports inspecting full file trees, metadata, trackers, and resolving real HTTP WebSeed (BEP-19) download URLs.
 */
object TorrentParser {

    fun parseMagnetUri(magnetUri: String): ParsedTorrentInfo? {
        if (!magnetUri.startsWith("magnet:?", ignoreCase = true)) return null
        val query = magnetUri.substringAfter('?', "")
        if (query.isBlank()) return null

        val params = mutableMapOf<String, MutableList<String>>()
        query.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val key = (if (idx >= 0) pair.substring(0, idx) else pair).lowercase()
            val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
            val decoded = runCatching { java.net.URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            params.getOrPut(key) { mutableListOf() }.add(decoded)
        }

        val xt = params["xt"]?.firstOrNull().orEmpty()
        val infoHash = xt.substringAfterLast(':').uppercase()
        val displayName = params["dn"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: "Magnet_${infoHash.take(8).ifBlank { "Task" }}"
        val trackers = params["tr"].orEmpty().distinct()
        val webSeeds = (params["ws"].orEmpty() + params["as"].orEmpty())
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
        val exactLength = params["xl"]?.firstOrNull()?.toLongOrNull() ?: -1L
        val files = if (webSeeds.isNotEmpty()) {
            listOf(
                TorrentFileEntry(
                    path = displayName,
                    sizeBytes = exactLength,
                    webSeedUrl = webSeeds.first()
                )
            )
        } else {
            emptyList()
        }
        return ParsedTorrentInfo(
            name = displayName,
            infoHash = infoHash.ifBlank { "UNKNOWN" },
            totalBytes = exactLength,
            pieceLength = 0L,
            trackers = trackers,
            webSeeds = webSeeds,
            files = files,
            isMagnetOnly = true
        )
    }

    fun parseTorrentBytes(bytes: ByteArray): ParsedTorrentInfo? {
        val decoder = BencodeDecoder(bytes)
        val root = runCatching { decoder.readValue() }.getOrNull() as? Map<*, *> ?: return null
        val infoMap = root["info"] as? Map<*, *> ?: return null

        val name = (infoMap["name.utf-8"] as? ByteArray ?: infoMap["name"] as? ByteArray)
            ?.toString(Charsets.UTF_8) ?: "Unnamed Torrent"
        val pieceLength = (infoMap["piece length"] as? Long) ?: 0L

        val trackers = mutableListOf<String>()
        (root["announce"] as? ByteArray)?.toString(Charsets.UTF_8)?.let { trackers += it }
        (root["announce-list"] as? List<*>)?.forEach { tier ->
            (tier as? List<*>)?.forEach { item ->
                (item as? ByteArray)?.toString(Charsets.UTF_8)?.let { trackers += it }
            }
        }

        val webSeeds = mutableListOf<String>()
        when (val ul = root["url-list"]) {
            is ByteArray -> webSeeds += ul.toString(Charsets.UTF_8)
            is List<*> -> ul.forEach { item ->
                (item as? ByteArray)?.toString(Charsets.UTF_8)?.let { webSeeds += it }
            }
        }
        val validWebSeeds = webSeeds
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()

        val files = mutableListOf<TorrentFileEntry>()
        val multiFiles = infoMap["files"] as? List<*>
        val totalBytes: Long
        if (multiFiles != null) {
            var sum = 0L
            for (entry in multiFiles) {
                val map = entry as? Map<*, *> ?: continue
                val len = (map["length"] as? Long) ?: 0L
                val pathList = (map["path.utf-8"] as? List<*> ?: map["path"] as? List<*>)
                    ?.mapNotNull { (it as? ByteArray)?.toString(Charsets.UTF_8) }
                    .orEmpty()
                val relPath = pathList.joinToString("/")
                val seedUrl = validWebSeeds.firstOrNull()?.let { base ->
                    val cleanBase = base.trimEnd('/')
                    "$cleanBase/$name/$relPath"
                }
                sum += len
                files += TorrentFileEntry(path = relPath.ifBlank { name }, sizeBytes = len, webSeedUrl = seedUrl)
            }
            totalBytes = sum
        } else {
            val len = (infoMap["length"] as? Long) ?: 0L
            totalBytes = len
            val seedUrl = validWebSeeds.firstOrNull()?.let { base ->
                if (base.endsWith("/")) "$base$name" else base
            }
            files += TorrentFileEntry(path = name, sizeBytes = len, webSeedUrl = seedUrl)
        }

        val infoRange = decoder.infoSliceRange
        val infoHash = if (infoRange != null) {
            val sha1 = MessageDigest.getInstance("SHA-1")
            sha1.update(bytes, infoRange.first, infoRange.last - infoRange.first + 1)
            sha1.digest().joinToString("") { "%02X".format(it) }
        } else {
            "UNKNOWN"
        }

        return ParsedTorrentInfo(
            name = name,
            infoHash = infoHash,
            totalBytes = totalBytes,
            pieceLength = pieceLength,
            trackers = trackers.distinct(),
            webSeeds = validWebSeeds,
            files = files,
            isMagnetOnly = false
        )
    }

    private class BencodeDecoder(private val data: ByteArray) {
        private var pos = 0
        var infoSliceRange: IntRange? = null

        fun readValue(): Any {
            if (pos >= data.size) error("Unexpected EOF")
            return when (data[pos].toInt().toChar()) {
                'i' -> readInt()
                'l' -> readList()
                'd' -> readDict()
                in '0'..'9' -> readBytes()
                else -> error("Invalid bencode token at $pos")
            }
        }

        private fun readInt(): Long {
            pos++ // skip 'i'
            val start = pos
            while (pos < data.size && data[pos].toInt().toChar() != 'e') pos++
            val num = String(data, start, pos - start, Charsets.US_ASCII).toLong()
            pos++ // skip 'e'
            return num
        }

        private fun readBytes(): ByteArray {
            val start = pos
            while (pos < data.size && data[pos].toInt().toChar() != ':') pos++
            val len = String(data, start, pos - start, Charsets.US_ASCII).toInt()
            pos++ // skip ':'
            val slice = data.copyOfRange(pos, (pos + len).coerceAtMost(data.size))
            pos += len
            return slice
        }

        private fun readList(): List<Any> {
            pos++ // skip 'l'
            val list = mutableListOf<Any>()
            while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                list += readValue()
            }
            pos++ // skip 'e'
            return list
        }

        private fun readDict(): Map<String, Any> {
            pos++ // skip 'd'
            val map = linkedMapOf<String, Any>()
            while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                val key = readBytes().toString(Charsets.UTF_8)
                val valStart = pos
                val value = readValue()
                val valEnd = pos - 1
                if (key == "info" && infoSliceRange == null) {
                    infoSliceRange = valStart..valEnd
                }
                map[key] = value
            }
            pos++ // skip 'e'
            return map
        }
    }
}
