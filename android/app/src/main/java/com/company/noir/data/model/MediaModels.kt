package com.company.noir.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    MOVIE,
    SERIES,
    ANIME,
    LIVE,
    DOCUMENTARY
}

@Serializable
enum class AudioVerificationState {
    VERIFIED,
    LIKELY,
    UNVERIFIED,
    UNKNOWN
}

@Serializable
data class ContentOrigin(
    val sourceId: String,
    val sourceName: String,
    val isBuiltIn: Boolean = false
)

@Serializable
data class MediaRatings(
    val imdb: Double? = null,
    val tmdb: Double? = null,
    val rottenTomatoes: Int? = null,
    val metacritic: Int? = null,
    val anilist: Int? = null
)

@Serializable
data class CastMember(
    val id: String,
    val name: String,
    val character: String = "",
    val profileUrl: String? = null
)

@Serializable
data class EpisodeItem(
    val id: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val overview: String = "",
    val thumbnailUrl: String? = null,
    val released: String? = null,
    val runtimeMinutes: Int? = null,
    val airDateEpochMs: Long? = null
)

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType,
    val year: Int? = null,
    val releaseDate: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val overview: String = "",
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    val certification: String? = null,
    val ratings: MediaRatings = MediaRatings(),
    val cast: List<CastMember> = emptyList(),
    val director: String? = null,
    val country: String? = null,
    val originalLanguage: String? = null,
    val isTamilNative: Boolean = false,
    val isTamilDubbed: Boolean = false,
    val audioLanguages: List<String> = emptyList(),
    val subtitleLanguages: List<String> = emptyList(),
    val episodes: List<EpisodeItem> = emptyList(),
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val totalSeasons: Int? = null,
    val totalEpisodes: Int? = null,
    val status: String? = null,
    val trailerUrl: String? = null,
    val origin: ContentOrigin? = null,
    val popularity: Double = 0.0,
    val matchScore: Double? = null
) {
    val primaryRating: Double?
        get() = ratings.imdb ?: ratings.tmdb ?: ratings.anilist?.let { it / 10.0 }
}

@Serializable
enum class StreamFormat {
    HLS,
    DASH,
    MP4,
    MKV,
    MAGNET,
    DIRECT,
    UNKNOWN
}

@Serializable
enum class StreamSortMode {
    SMART,
    QUALITY,
    TAMIL_FIRST,
    FASTEST,
    SMALLEST
}

@Serializable
data class SubtitleTrackInfo(
    val id: String,
    val url: String,
    val lang: String,
    val label: String,
    val provider: String = "External",
    val isEmbedded: Boolean = false
)

@Serializable
data class StreamSource(
    val id: String,
    val providerId: String,
    val providerName: String,
    val title: String,
    val description: String = "",
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val format: StreamFormat = StreamFormat.UNKNOWN,
    val resolution: String? = null,
    val resolutionHeight: Int = 0,
    val codec: String? = null,
    val hdrTag: String? = null,
    val audioCodec: String? = null,
    val audioChannels: String? = null,
    val languages: List<String> = emptyList(),
    val hasTamilAudio: Boolean = false,
    val tamilConfidence: Double = 0.0,
    val audioState: AudioVerificationState = AudioVerificationState.UNKNOWN,
    val sizeBytes: Long? = null,
    val sizeLabel: String? = null,
    val seeders: Int? = null,
    val isCached: Boolean = false,
    val isDirectPlayable: Boolean = false,
    val isExternalOnly: Boolean = false,
    val isTorrent: Boolean = false,
    val isLive: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrackInfo> = emptyList(),
    val smartScore: Double = 0.0,
    val scoreReasons: List<String> = emptyList(),
    val healthStatus: String? = null,
    val latencyMs: Long? = null
)

fun buildStreamBadges(stream: StreamSource): List<String> = buildList {
    when {
        stream.resolutionHeight >= 2160 || stream.resolution?.contains("4K", ignoreCase = true) == true -> add("4K")
        stream.resolutionHeight >= 1080 -> add("1080p")
        stream.resolutionHeight >= 720 -> add("720p")
        stream.resolutionHeight >= 480 -> add("480p")
        !stream.resolution.isNullOrBlank() -> add(stream.resolution)
    }
    if (!stream.hdrTag.isNullOrBlank()) add(stream.hdrTag)
    if (stream.hasTamilAudio) add("Tamil")
    if (stream.isCached) add("Cached")
    if (!stream.audioCodec.isNullOrBlank()) add(stream.audioCodec)
    if (!stream.sizeLabel.isNullOrBlank()) add(stream.sizeLabel)
    if (stream.format == StreamFormat.HLS) add("HLS")
    if (stream.format == StreamFormat.DASH) add("DASH")
    if (stream.isTorrent && !stream.isCached) add("P2P")
}
