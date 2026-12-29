package com.company.noir.core

import android.media.MediaCodecList
import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import java.util.Locale

data class SmartRankPreferences(
    val preferredLanguage: String = "Tamil",
    val prioritizeTamil: Boolean = true,
    val preferDirectPlayable: Boolean = true,
    val preferredHeight: Int = 1080,
    val supportedVideoCodecs: Set<String> = emptySet(),
    val preferMultiAudio: Boolean = true
)

enum class StreamFilterOption(val label: String) {
    ALL("All"),
    RECOMMENDED("Recommended"),
    VERIFIED_ONLY("Verified Only"),
    UHD_4K("4K"),
    HD_1080P("1080p"),
    MULTI_AUDIO("Multi Audio"),
    TAMIL_AUDIO("Tamil Audio"),
    CACHED("Cached"),
    DIRECT("Direct"),
    P2P("P2P")
}

object SmartSourceRanker {

    fun detectDeviceVideoCodecs(): Set<String> = runCatching {
        val codecs = mutableSetOf<String>()
        val list = MediaCodecList(MediaCodecList.ALL_CODECS)
        for (info in list.codecInfos) {
            if (info.isEncoder) continue
            for (type in info.supportedTypes) {
                when (type.lowercase(Locale.US)) {
                    "video/hevc" -> {
                        codecs.add("HEVC")
                        codecs.add("H265")
                        codecs.add("x265")
                    }
                    "video/avc" -> {
                        codecs.add("H264")
                        codecs.add("AVC")
                        codecs.add("x264")
                    }
                    "video/av01" -> codecs.add("AV1")
                    "video/x-vnd.on2.vp9" -> codecs.add("VP9")
                    "video/dolby-vision" -> codecs.add("DV")
                }
            }
        }
        codecs
    }.getOrDefault(setOf("H264", "HEVC", "VP9"))

    fun isCodecCompatible(stream: StreamSource, supportedVideoCodecs: Set<String>): Boolean {
        val codec = stream.codec?.trim()?.uppercase(Locale.US) ?: return true
        if (supportedVideoCodecs.isEmpty()) return true
        return when {
            codec.contains("HEVC") || codec.contains("265") ->
                supportedVideoCodecs.any { it.equals("HEVC", true) || it.equals("H265", true) || it.equals("x265", true) }
            codec.contains("AV1") -> supportedVideoCodecs.any { it.equals("AV1", true) }
            codec.contains("VP9") -> supportedVideoCodecs.any { it.equals("VP9", true) }
            codec.contains("264") || codec.contains("AVC") -> true
            else -> true
        }
    }

    fun scoreStream(
        stream: StreamSource,
        prefs: SmartRankPreferences = SmartRankPreferences()
    ): StreamSource {
        var score = 0.0
        val reasons = mutableListOf<String>()
        val health = stream.healthReport

        // 1. Health & real playback verification (highest priority)
        if (health.verifiedPlayed) {
            score += 45.0
            reasons.add("Verified playback")
        }
        when (health.state) {
            StreamHealthState.EXCELLENT -> {
                score += 48.0
                reasons.add("Fast verified stream")
            }
            StreamHealthState.GOOD -> {
                score += 34.0
                reasons.add("Healthy stream")
            }
            StreamHealthState.AVERAGE -> {
                score += 14.0
            }
            StreamHealthState.UNSTABLE -> {
                score -= 18.0
            }
            StreamHealthState.UNAVAILABLE -> {
                score -= 140.0
            }
            StreamHealthState.CHECKING, StreamHealthState.UNKNOWN -> Unit
        }

        // Legacy health string compatibility
        if (health.state == StreamHealthState.UNKNOWN) {
            if (stream.healthStatus == "ok") score += 20.0
            else if (stream.healthStatus == "dead") score -= 100.0
        }

        // 2. Measured latency/TTFB boost
        val measuredTtfb = health.ttfbMs ?: stream.latencyMs
        if (measuredTtfb != null && health.state != StreamHealthState.UNAVAILABLE) {
            when {
                measuredTtfb <= 400L -> score += 16.0
                measuredTtfb <= 900L -> score += 10.0
                measuredTtfb <= 2000L -> score += 4.0
                measuredTtfb > 4000L -> score -= 8.0
            }
        }

        // 3. Direct playback & cached reliability
        if (stream.isCached) {
            score += 40.0
            reasons.add("Instant cached")
        } else if (stream.isDirectPlayable && !stream.isTorrent) {
            score += 35.0
            if (prefs.preferDirectPlayable) score += 8.0
            reasons.add("Direct HTTPS")
        } else if (stream.isExternalOnly) {
            score -= 60.0
        } else if (stream.isTorrent) {
            score -= 12.0
        }

        // 4. Language & Multi-Audio Priority (Tamil / Multi-Audio weighted strongly)
        val wantsTamil = prefs.prioritizeTamil || prefs.preferredLanguage.equals("Tamil", ignoreCase = true)
        if (wantsTamil) {
            when {
                stream.hasTamilAudio && stream.audioState == AudioVerificationState.VERIFIED -> {
                    score += 55.0
                    reasons.add("Tamil verified")
                }
                stream.hasTamilAudio && stream.audioState == AudioVerificationState.LIKELY -> {
                    score += 40.0
                    reasons.add("Tamil likely")
                }
                stream.hasTamilAudio -> {
                    score += 24.0
                    reasons.add("Tamil")
                }
            }
        }
        val prefLang = prefs.preferredLanguage.trim()
        if (prefLang.isNotBlank() && stream.languages.any { it.equals(prefLang, ignoreCase = true) }) {
            score += 22.0
            if (!reasons.contains(prefLang) && !reasons.contains("Tamil verified")) {
                reasons.add(prefLang)
            }
        }
        if (stream.isMultiAudio || stream.languages.size >= 2) {
            score += if (prefs.preferMultiAudio) 22.0 else 10.0
            reasons.add("Multi-Audio")
        }

        // 5. Device Codec & Format compatibility
        if (!isCodecCompatible(stream, prefs.supportedVideoCodecs)) {
            score -= 22.0
        } else if (!stream.codec.isNullOrBlank()) {
            score += 6.0
        }

        when (stream.format) {
            StreamFormat.HLS -> score += 12.0
            StreamFormat.MP4 -> score += 10.0
            StreamFormat.MKV, StreamFormat.WEBM -> score += 8.0
            StreamFormat.DASH -> score += 7.0
            StreamFormat.DIRECT -> score += 6.0
            else -> Unit
        }

        // 6. Video Quality & Preferred Resolution Alignment
        val height = stream.resolutionHeight
        score += when {
            height >= 2160 -> 26.0
            height >= 1080 -> 22.0
            height >= 720 -> 14.0
            height >= 480 -> 6.0
            else -> 0.0
        }
        if (height > 0 && prefs.preferredHeight > 0 && height == prefs.preferredHeight) {
            score += 10.0
        }
        if (!stream.hdrTag.isNullOrBlank()) score += 4.0
        if (stream.subtitles.isNotEmpty()) score += 5.0

        // 7. Torrent Seeder & Peer Health (verified tracker seeders override raw addon seeders)
        val liveSeeds = health.seeders ?: stream.seeders
        if (liveSeeds != null && (stream.isTorrent || !stream.isDirectPlayable)) {
            score += when {
                liveSeeds >= 200 -> 24.0
                liveSeeds >= 60 -> 18.0
                liveSeeds >= 15 -> 11.0
                liveSeeds >= 5 -> 4.0
                liveSeeds == 0 -> -45.0
                else -> -10.0
            }
        }
        val livePeers = health.peers ?: stream.peers
        if (livePeers != null && livePeers > 0 && stream.isTorrent) {
            score += minOf(8.0, livePeers / 25.0)
        }

        // 8. Extreme file size safeguard (avoid multi-40GB sluggish streams unless requested)
        val gb = (stream.sizeBytes ?: 0L) / (1024.0 * 1024.0 * 1024.0)
        if (gb > 35.0) score -= 12.0
        else if (gb in 0.8..12.0) score += 6.0

        return stream.copy(
            smartScore = score,
            scoreReasons = reasons.distinct().take(4)
        )
    }

    fun rankStreams(
        streams: List<StreamSource>,
        sortMode: StreamSortMode = StreamSortMode.SMART,
        prefs: SmartRankPreferences = SmartRankPreferences()
    ): List<StreamSource> {
        val scored = streams.map { scoreStream(it, prefs) }
        return when (sortMode) {
            StreamSortMode.SMART -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenByDescending { it.smartScore }
                    .thenBy { it.healthReport.ttfbMs ?: it.latencyMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.resolutionHeight }
            )
            StreamSortMode.FASTEST -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenBy { it.healthReport.ttfbMs ?: it.latencyMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.isCached || it.isDirectPlayable }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.QUALITY -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenByDescending { it.resolutionHeight }
                    .thenByDescending { if (!it.hdrTag.isNullOrBlank()) 1 else 0 }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.MULTI_AUDIO -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenByDescending { it.isMultiAudio || it.languages.size >= 2 }
                    .thenByDescending { it.languages.size }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.TAMIL_FIRST -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenByDescending { it.hasTamilAudio }
                    .thenByDescending { it.tamilConfidence }
                    .thenByDescending { it.isMultiAudio }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.HIGHEST_SEEDERS -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenByDescending { it.healthReport.seeders ?: it.seeders ?: -1 }
                    .thenByDescending { it.healthReport.peers ?: it.peers ?: -1 }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.SMALLEST -> scored.sortedWith(
                compareByDescending<StreamSource> { it.healthReport.state != StreamHealthState.UNAVAILABLE }
                    .thenBy { it.sizeBytes ?: Long.MAX_VALUE }
                    .thenByDescending { it.smartScore }
            )
        }
    }

    fun filterStreams(
        streams: List<StreamSource>,
        filter: StreamFilterOption
    ): List<StreamSource> = when (filter) {
        StreamFilterOption.ALL -> streams
        StreamFilterOption.RECOMMENDED -> streams.filter {
            it.healthReport.state != StreamHealthState.UNAVAILABLE && it.smartScore >= 30.0
        }
        StreamFilterOption.VERIFIED_ONLY -> streams.filter {
            it.healthReport.state in setOf(StreamHealthState.EXCELLENT, StreamHealthState.GOOD, StreamHealthState.AVERAGE) ||
                it.healthReport.verifiedPlayed
        }
        StreamFilterOption.UHD_4K -> streams.filter { it.resolutionHeight >= 2160 }
        StreamFilterOption.HD_1080P -> streams.filter { it.resolutionHeight in 1000..1999 }
        StreamFilterOption.MULTI_AUDIO -> streams.filter { it.isMultiAudio || it.languages.size >= 2 }
        StreamFilterOption.TAMIL_AUDIO -> streams.filter { it.hasTamilAudio }
        StreamFilterOption.CACHED -> streams.filter { it.isCached }
        StreamFilterOption.DIRECT -> streams.filter { it.isDirectPlayable && !it.isTorrent }
        StreamFilterOption.P2P -> streams.filter { it.isTorrent && !it.isCached }
    }
}
