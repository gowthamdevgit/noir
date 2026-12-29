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
enum class StreamHealthState {
    EXCELLENT,
    GOOD,
    AVERAGE,
    UNSTABLE,
    UNAVAILABLE,
    UNKNOWN,
    CHECKING
}

@Serializable
data class StreamHealthReport(
    val state: StreamHealthState = StreamHealthState.UNKNOWN,
    val latencyMs: Long? = null,
    val ttfbMs: Long? = null,
    val contentType: String? = null,
    val detail: String = "",
    val startupReadiness: String = "",
    val peers: Int? = null,
    val seeders: Int? = null,
    val checkedAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long? = null,
    val isExpiredUrl: Boolean = false,
    val isHtmlError: Boolean = false,
    val verifiedPlayed: Boolean = false
)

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
    val voteCount: Int? = null,
    val rottenTomatoes: Int? = null,
    val metacritic: Int? = null,
    val anilist: Int? = null
)

@Serializable
data class CastMember(
    val id: String,
    val tmdbPersonId: Int? = null,
    val name: String,
    val character: String = "",
    val role: String = "Cast",
    val department: String = "Acting",
    val profileUrl: String? = null
)

@Serializable
data class VideoTrailerItem(
    val id: String,
    val name: String,
    val key: String,
    val site: String = "YouTube",
    val type: String = "Trailer",
    val official: Boolean = false
) {
    val youtubeUrl: String?
        get() = if (site.equals("YouTube", ignoreCase = true) && key.isNotBlank()) {
            "https://www.youtube.com/watch?v=$key"
        } else null

    val thumbnailUrl: String?
        get() = if (site.equals("YouTube", ignoreCase = true) && key.isNotBlank()) {
            "https://img.youtube.com/vi/$key/hqdefault.jpg"
        } else null
}

@Serializable
data class ReviewItem(
    val id: String,
    val author: String,
    val content: String,
    val rating: Double? = null,
    val createdAt: String? = null
)

@Serializable
data class ActorCreditItem(
    val tmdbId: Int,
    val title: String,
    val character: String = "",
    val mediaType: MediaType = MediaType.MOVIE,
    val year: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Double? = null,
    val popularity: Double = 0.0
)

@Serializable
data class PersonDetails(
    val id: Int,
    val name: String,
    val biography: String = "",
    val birthday: String? = null,
    val deathday: String? = null,
    val placeOfBirth: String? = null,
    val knownForDepartment: String? = null,
    val profileUrl: String? = null,
    val credits: List<ActorCreditItem> = emptyList()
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
    val airDateEpochMs: Long? = null,
    val rating: Double? = null
)

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val originalTitle: String? = null,
    val tagline: String? = null,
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
    val crew: List<CastMember> = emptyList(),
    val director: String? = null,
    val writers: List<String> = emptyList(),
    val producers: List<String> = emptyList(),
    val creators: List<String> = emptyList(),
    val productionCompanies: List<String> = emptyList(),
    val country: String? = null,
    val countries: List<String> = emptyList(),
    val originalLanguage: String? = null,
    val isTamilNative: Boolean = false,
    val isTamilDubbed: Boolean = false,
    val audioLanguages: List<String> = emptyList(),
    val subtitleLanguages: List<String> = emptyList(),
    val episodes: List<EpisodeItem> = emptyList(),
    val videos: List<VideoTrailerItem> = emptyList(),
    val similar: List<MediaItem> = emptyList(),
    val recommendations: List<MediaItem> = emptyList(),
    val reviews: List<ReviewItem> = emptyList(),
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
    WEBM,
    MAGNET,
    DIRECT,
    UNKNOWN
}

@Serializable
enum class StreamSortMode {
    SMART,
    FASTEST,
    QUALITY,
    MULTI_AUDIO,
    TAMIL_FIRST,
    HIGHEST_SEEDERS,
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
    val providerLogoUrl: String? = null,
    val title: String,
    val description: String = "",
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val trackers: List<String> = emptyList(),
    val format: StreamFormat = StreamFormat.UNKNOWN,
    val resolution: String? = null,
    val resolutionHeight: Int = 0,
    val codec: String? = null,
    val hdrTag: String? = null,
    val audioCodec: String? = null,
    val audioChannels: String? = null,
    val languages: List<String> = emptyList(),
    val isMultiAudio: Boolean = false,
    val hasTamilAudio: Boolean = false,
    val tamilConfidence: Double = 0.0,
    val audioState: AudioVerificationState = AudioVerificationState.UNKNOWN,
    val sizeBytes: Long? = null,
    val sizeLabel: String? = null,
    val seeders: Int? = null,
    val peers: Int? = null,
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
    val latencyMs: Long? = null,
    val healthReport: StreamHealthReport = StreamHealthReport()
)

fun buildStreamBadges(stream: StreamSource): List<String> = buildList {
    when {
        stream.resolutionHeight >= 2160 || stream.resolution?.contains("4K", ignoreCase = true) == true -> add("4K UHD")
        stream.resolutionHeight >= 1080 -> add("1080p")
        stream.resolutionHeight >= 720 -> add("720p")
        stream.resolutionHeight >= 480 -> add("480p")
        !stream.resolution.isNullOrBlank() -> add(stream.resolution)
    }
    if (!stream.codec.isNullOrBlank()) add(stream.codec)
    if (!stream.hdrTag.isNullOrBlank()) add(stream.hdrTag)
    if (!stream.audioCodec.isNullOrBlank()) add(stream.audioCodec)
    if (stream.isMultiAudio) add("Multi-Audio")
    if (stream.hasTamilAudio) add("Tamil")
    if (stream.isCached) add("Cached")
    if (stream.subtitles.isNotEmpty()) add("Subs")
    if (stream.format == StreamFormat.HLS) add("HLS")
    if (stream.format == StreamFormat.DASH) add("DASH")
    if (stream.isTorrent && !stream.isCached) add("P2P")
}
