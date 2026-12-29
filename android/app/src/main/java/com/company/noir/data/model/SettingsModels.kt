package com.company.noir.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class BufferProfile {
    LOW_LATENCY,
    BALANCED,
    LARGE_CACHE
}

@Serializable
enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
    RATIO_16_9("16:9"),
    RATIO_21_9("21:9"),
    ORIGINAL("Original")
}

@Serializable
enum class VideoColorPreset(val label: String) {
    STANDARD("Standard"),
    VIVID("Vivid"),
    CINEMA("Cinema"),
    AMOLED_CONTRAST("AMOLED"),
    WARM_NIGHT("Warm Night"),
    HDR_BOOST("HDR Boost")
}

@Serializable
data class SubtitleStyle(
    val fontSizeSp: Float = 18f,
    val textColorHex: String = "#FFFFFF",
    val backgroundOpacity: Float = 0.55f,
    val edgeShadow: Boolean = true,
    val bottomPaddingDp: Int = 36,
    val bold: Boolean = false
)

@Serializable
data class VideoEnhancementSettings(
    val preset: VideoColorPreset = VideoColorPreset.STANDARD,
    val brightness: Float = 1.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0.0f
)

@Serializable
enum class HomeSectionType {
    CONTINUE_WATCHING,
    TAMIL_PICKS,
    TRENDING_MOVIES,
    TRENDING_SERIES,
    TOP_ANIME,
    LIVE_SPORTS,
    TAMIL_LIVE_TV,
    WATCHLIST,
    DISCOVER_MORE
}

@Serializable
data class HomeSectionConfig(
    val id: String,
    val type: HomeSectionType,
    val title: String,
    val enabled: Boolean = true,
    val order: Int = 0
)

@Serializable
data class AccentPreset(
    val id: String,
    val name: String,
    val hex: String
)

val ACCENT_PRESETS = listOf(
    AccentPreset("crimson", "Crimson", "#FF334B"),
    AccentPreset("amber", "Signal Amber", "#F59E0B"),
    AccentPreset("emerald", "Emerald", "#22C55E"),
    AccentPreset("electric_blue", "Electric Blue", "#38BDF8"),
    AccentPreset("monochrome", "Monochrome", "#E4E4E7")
)

val SUPPORTED_AUDIO_LANGUAGES = listOf(
    "Tamil",
    "English",
    "Malayalam",
    "Telugu",
    "Hindi",
    "Kannada",
    "Japanese",
    "Korean",
    "Spanish",
    "French"
)

@Serializable
data class AppSettings(
    val accentHex: String = "#FF334B",
    val preferredAudioLanguage: String = "Tamil",
    val secondaryAudioLanguage: String = "English",
    val preferredSubtitleLanguage: String = "English",
    val prioritizeTamilAudio: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val autoFallbackOnError: Boolean = true,
    val defaultQuality: String = "Auto",
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val hardwareDecoding: Boolean = true,
    val tunnelMode: Boolean = false,
    val skipIntroSeconds: Int = 85,
    val seekStepSeconds: Int = 10,
    val allowLanHosts: Boolean = false,
    val wifiOnlyDownloads: Boolean = true,
    val cellularStreamWarning: Boolean = true,
    val dataSaverMode: Boolean = false,
    val autoSelectBestStream: Boolean = false,
    val showExternalTorrents: Boolean = true,
    val externalPlayerPackage: String? = null,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val videoEnhancement: VideoEnhancementSettings = VideoEnhancementSettings(),
    val cloudSyncEnabled: Boolean = true,
    val syncOnWifiOnly: Boolean = false,
    val syncWatchHistory: Boolean = true,
    val syncContinueWatching: Boolean = true,
    val syncFavorites: Boolean = true,
    val syncWatchlist: Boolean = true,
    val syncAddons: Boolean = true,
    val syncSearchHistory: Boolean = true,
    val syncAudioMappings: Boolean = true,
    val syncSettings: Boolean = true,
    val tmdbApiKey: String = "",
    val mdblistApiKey: String = "",
    val openSubtitlesApiKey: String = "",
    val homeSections: List<HomeSectionConfig> = defaultHomeSections()
)

fun defaultHomeSections(): List<HomeSectionConfig> = listOf(
    HomeSectionConfig("continue", HomeSectionType.CONTINUE_WATCHING, "Continue Watching", true, 0),
    HomeSectionConfig("tamil_picks", HomeSectionType.TAMIL_PICKS, "Tamil Picks", true, 1),
    HomeSectionConfig("trending_movies", HomeSectionType.TRENDING_MOVIES, "Trending Movies", true, 2),
    HomeSectionConfig("trending_series", HomeSectionType.TRENDING_SERIES, "Trending Series", true, 3),
    HomeSectionConfig("top_anime", HomeSectionType.TOP_ANIME, "Top Anime", true, 4),
    HomeSectionConfig("live_sports", HomeSectionType.LIVE_SPORTS, "Live Sports", true, 5),
    HomeSectionConfig("tamil_live", HomeSectionType.TAMIL_LIVE_TV, "Tamil Live TV", true, 6),
    HomeSectionConfig("watchlist", HomeSectionType.WATCHLIST, "From Your Watchlist", true, 7)
)

@Serializable
data class UserProfile(
    val id: String = "default",
    val name: String = "Guest",
    val avatarColorHex: String = "#FF334B",
    val avatarInitials: String = "N",
    val isKids: Boolean = false,
    val preferredLanguage: String = "Tamil",
    val pinHash: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class WatchProgress(
    val mediaId: String,
    val title: String,
    val type: MediaType,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val percentage: Double = 0.0,
    val completed: Boolean = false,
    val lastWatchedEpochMs: Long = 0L,
    val updatedByDeviceId: String = "",
    val preferredAudioOffsetMs: Long = 0L
)

@Serializable
enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

@Serializable
data class DownloadItem(
    val id: String,
    val mediaId: String,
    val title: String,
    val posterUrl: String? = null,
    val state: DownloadState = DownloadState.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val qualityLabel: String = "1080p",
    val localPath: String? = null,
    val errorMessage: String? = null
)

@Serializable
data class PersonalServerConfig(
    val id: String,
    val name: String,
    val serverType: String, // JELLYFIN or EMBY
    val baseUrl: String,
    val username: String = "",
    val accessToken: String = "",
    val userId: String = "",
    val enabled: Boolean = true,
    val lastSyncedEpochMs: Long = 0L
)

@Serializable
data class DeviceRecord(
    val deviceId: String,
    val deviceName: String,
    val platform: String = "Android",
    val appVersion: String = "1.0.0",
    val lastActiveEpochMs: Long = 0L,
    val osVersion: String = ""
)

@Serializable
data class AppRemoteConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val minSupportedVersion: String = "1.0.0",
    val latestVersion: String = "1.0.0",
    val forceUpdate: Boolean = false,
    val featureCloudSync: Boolean = true,
    val featureCrossSourceAudio: Boolean = true,
    val featureLiveTv: Boolean = true
)

@Serializable
data class SyncStatusSummary(
    val state: String = "idle", // idle, syncing, synced, offline, error
    val lastSyncedEpochMs: Long = 0L,
    val pendingOperations: Int = 0,
    val lastError: String? = null,
    val estimatedDailyReads: Int = 0,
    val estimatedDailyWrites: Int = 0
)
