package com.company.noir.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class SportCategory {
    ALL,
    CRICKET,
    FOOTBALL,
    F1,
    TENNIS,
    BASKETBALL,
    KABADDI,
    MOTORSPORT,
    OTHER
}

@Serializable
enum class MatchStatus {
    LIVE,
    UPCOMING,
    FINAL
}

@Serializable
data class SportsMatch(
    val id: String,
    val title: String,
    val league: String,
    val category: SportCategory,
    val status: MatchStatus,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: String? = null,
    val awayScore: String? = null,
    val startTimeEpochMs: Long = 0L,
    val startTimeLabel: String = "",
    val venue: String? = null,
    val streamUrl: String? = null,
    val channelId: String? = null,
    val thumbnailUrl: String? = null,
    val isTamilCommentary: Boolean = false
)

@Serializable
enum class LiveTvCategory {
    ALL,
    TAMIL,
    SPORTS,
    MOVIES,
    NEWS,
    MUSIC,
    KIDS,
    ENTERTAINMENT,
    DOCUMENTARY,
    OTHER
}

@Serializable
data class EpgProgram(
    val id: String,
    val channelId: String,
    val title: String,
    val description: String = "",
    val startEpochMs: Long,
    val endEpochMs: Long,
    val category: String? = null
) {
    fun progressAt(nowMs: Long): Float {
        val total = (endEpochMs - startEpochMs).coerceAtLeast(1L)
        return ((nowMs - startEpochMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
}

@Serializable
data class LiveTvChannel(
    val id: String,
    val name: String,
    val url: String,
    val logoUrl: String? = null,
    val group: String = "General",
    val category: LiveTvCategory = LiveTvCategory.OTHER,
    val language: String? = null,
    val tvgId: String? = null,
    val playlistId: String = "default",
    val headers: Map<String, String> = emptyMap(),
    val isFavorite: Boolean = false,
    val isTamil: Boolean = false,
    val isSports: Boolean = false,
    val currentProgram: EpgProgram? = null,
    val nextProgram: EpgProgram? = null
)

@Serializable
data class LiveTvPlaylist(
    val id: String,
    val name: String,
    val url: String,
    val epgUrl: String? = null,
    val channelCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L,
    val isBuiltIn: Boolean = false,
    val enabled: Boolean = true
)
