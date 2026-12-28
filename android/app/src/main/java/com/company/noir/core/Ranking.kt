package com.company.noir.core

import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.StreamSource
import java.util.Locale

object Ranking {

    fun parseResolutionHeight(text: String): Int {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("2160p") || lower.contains("4k") || lower.contains("uhd") -> 2160
            lower.contains("1440p") || lower.contains("2k") -> 1440
            lower.contains("1080p") || lower.contains("fhd") -> 1080
            lower.contains("720p") || lower.contains("hd") -> 720
            lower.contains("480p") || lower.contains("sd") -> 480
            lower.contains("360p") -> 360
            else -> 0
        }
    }

    fun parseHdrTag(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("dolby vision") || Regex("""\bdv\b""").containsMatchIn(lower) -> "Dolby Vision"
            lower.contains("hdr10+") -> "HDR10+"
            lower.contains("hdr10") || Regex("""\bhdr\b""").containsMatchIn(lower) -> "HDR"
            else -> null
        }
    }

    fun parseCodec(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("av1") -> "AV1"
            lower.contains("hevc") || lower.contains("x265") || lower.contains("h265") || lower.contains("h.265") -> "HEVC"
            lower.contains("x264") || lower.contains("h264") || lower.contains("h.264") || lower.contains("avc") -> "H.264"
            else -> null
        }
    }

    fun parseAudioCodec(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("atmos") -> "Atmos"
            lower.contains("truehd") -> "TrueHD"
            lower.contains("dts-hd") || lower.contains("dts") -> "DTS"
            lower.contains("ddp") || lower.contains("eac3") || lower.contains("e-ac-3") -> "DD+"
            lower.contains("ac3") || lower.contains("dd5") -> "DD"
            lower.contains("aac") -> "AAC"
            lower.contains("opus") -> "Opus"
            else -> null
        }
    }

    fun parseSizeBytes(text: String): Long? {
        val match = Regex("""(\d+(?:\.\d+)?)\s*(GB|GiB|MB|MiB)""", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase(Locale.US)
        return if (unit.startsWith("g")) {
            (value * 1024 * 1024 * 1024).toLong()
        } else {
            (value * 1024 * 1024).toLong()
        }
    }

    fun parseSeeders(text: String): Int? {
        val match = Regex("""(?:👤|seed(?:ers)?[:\s]*)(\d+)""", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun rankMediaByQuery(items: List<MediaItem>, query: String): List<MediaItem> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return items
        return items.sortedByDescending { item ->
            val title = item.title.lowercase(Locale.US)
            var score = item.popularity * 0.01
            when {
                title == q -> score += 100.0
                title.startsWith(q) -> score += 70.0
                title.contains(q) -> score += 40.0
            }
            if (item.isTamilNative) score += 8.0
            item.primaryRating?.let { score += it }
            score
        }
    }

    fun dedupeStreams(streams: List<StreamSource>): List<StreamSource> {
        val seen = LinkedHashSet<String>()
        return streams.filter { stream ->
            val key = when {
                !stream.url.isNullOrBlank() -> "url:${stream.url.trim()}"
                !stream.infoHash.isNullOrBlank() -> "hash:${stream.infoHash.lowercase(Locale.US)}:${stream.fileIdx ?: 0}"
                else -> "id:${stream.id}"
            }
            seen.add(key)
        }
    }
}
