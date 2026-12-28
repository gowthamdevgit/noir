package com.company.noir.core

import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource

data class SmartRankPreferences(
    val preferredLanguage: String = "Tamil",
    val prioritizeTamil: Boolean = true,
    val preferDirectPlayable: Boolean = true,
    val preferredHeight: Int = 1080
)

object SmartSourceRanker {

    fun scoreStream(
        stream: StreamSource,
        prefs: SmartRankPreferences = SmartRankPreferences()
    ): StreamSource {
        var score = 0.0
        val reasons = mutableListOf<String>()

        if (prefs.prioritizeTamil) {
            when {
                stream.audioState == AudioVerificationState.VERIFIED -> {
                    score += 40.0
                    reasons.add("Verified Tamil")
                }
                stream.hasTamilAudio -> {
                    score += 28.0
                    reasons.add("Tamil audio")
                }
                stream.audioState == AudioVerificationState.UNVERIFIED -> {
                    score += 8.0
                }
            }
        }

        if (stream.isDirectPlayable && prefs.preferDirectPlayable) {
            score += 26.0
            reasons.add("Direct playable")
        }

        if (stream.isCached) {
            score += 20.0
            reasons.add("Cached")
        }

        when (stream.format) {
            StreamFormat.HLS, StreamFormat.DASH -> score += 10.0
            StreamFormat.MP4 -> score += 8.0
            StreamFormat.MKV -> score += 6.0
            else -> Unit
        }

        score += when {
            stream.resolutionHeight >= 2160 -> 18.0
            stream.resolutionHeight >= 1080 -> 16.0
            stream.resolutionHeight >= 720 -> 10.0
            stream.resolutionHeight >= 480 -> 4.0
            else -> 0.0
        }

        if (!stream.hdrTag.isNullOrBlank()) {
            score += 5.0
            reasons.add(stream.hdrTag)
        }

        stream.seeders?.let { seeders ->
            score += (seeders.coerceAtMost(200) * 0.08)
            if (seeders >= 20) reasons.add("$seeders seeders")
        }

        stream.latencyMs?.let { latency ->
            if (latency in 1..400) {
                score += 6.0
                reasons.add("Fast (${latency}ms)")
            } else if (latency > 2500) {
                score -= 5.0
            }
        }

        if (stream.healthStatus == "dead") {
            score -= 50.0
            reasons.add("Unreachable")
        } else if (stream.healthStatus == "ok") {
            score += 8.0
            reasons.add("Verified live")
        }

        if (stream.isTorrent && !stream.isCached) {
            score -= 10.0
        }

        return stream.copy(
            smartScore = score.coerceAtLeast(0.0),
            scoreReasons = reasons
        )
    }

    fun rankStreams(
        streams: List<StreamSource>,
        sortMode: StreamSortMode = StreamSortMode.SMART,
        prefs: SmartRankPreferences = SmartRankPreferences()
    ): List<StreamSource> {
        val scored = streams.map { scoreStream(it, prefs) }
        return when (sortMode) {
            StreamSortMode.SMART -> scored.sortedByDescending { it.smartScore }
            StreamSortMode.QUALITY -> scored.sortedWith(
                compareByDescending<StreamSource> { it.resolutionHeight }
                    .thenByDescending { if (it.hdrTag != null) 1 else 0 }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.TAMIL_FIRST -> scored.sortedWith(
                compareByDescending<StreamSource> { if (it.hasTamilAudio) 1 else 0 }
                    .thenByDescending { it.tamilConfidence }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.FASTEST -> scored.sortedWith(
                compareByDescending<StreamSource> { if (it.isDirectPlayable) 1 else 0 }
                    .thenBy { it.latencyMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.SMALLEST -> scored.sortedWith(
                compareBy<StreamSource> { it.sizeBytes ?: Long.MAX_VALUE }
                    .thenByDescending { it.smartScore }
            )
        }
    }
}
