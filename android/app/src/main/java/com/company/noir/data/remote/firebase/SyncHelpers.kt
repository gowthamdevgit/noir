package com.company.noir.data.remote.firebase

import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.WatchProgress
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

data class FirestoreUsageEstimate(
    val dailyReads: Int,
    val dailyWrites: Int,
    val freeTierReadPct: Double,
    val freeTierWritePct: Double
)

object SyncHelpers {

    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_-]+$")

    /**
     * Produces a Firestore-safe document ID matching ^[a-zA-Z0-9_\-]+$ (1..128 chars).
     */
    fun sanitizeDocId(raw: String, fallbackPrefix: String = "doc"): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^a-zA-Z0-9_-]+"""), "_")
            .replace(Regex("""^_+|_+$"""), "")
            .take(120)
        if (cleaned.isNotBlank() && VALID_ID_REGEX.matches(cleaned)) {
            return cleaned
        }
        val hash = abs(raw.hashCode()).toString(16)
        return "${fallbackPrefix}_$hash".take(128)
    }

    fun sanitizeHttpUrlOrEmpty(raw: String?, maxLen: Int = 600): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 8 || trimmed.length > maxLen) return ""
        return if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) trimmed else ""
    }

    fun mediaTypeToWire(type: MediaType): String = when (type) {
        MediaType.MOVIE -> "movie"
        MediaType.SERIES -> "series"
        MediaType.ANIME -> "anime"
        MediaType.LIVE -> "tv"
        MediaType.DOCUMENTARY -> "movie"
    }

    fun mediaTypeFromWire(raw: String?): MediaType = when (raw?.trim()?.lowercase(Locale.US)) {
        "series", "tv_show", "show" -> MediaType.SERIES
        "anime" -> MediaType.ANIME
        "tv", "live", "livetv", "live_tv", "channel", "sports" -> MediaType.LIVE
        else -> MediaType.MOVIE
    }

    fun extensionKindToCloudType(kind: ExtensionKind): String = when (kind) {
        ExtensionKind.STREMIO -> "STREMIO"
        ExtensionKind.NUVIO -> "NUVIO_REPO"
        ExtensionKind.M3U -> "M3U"
        ExtensionKind.CLOUDSTREAM_UNSUPPORTED -> "CUSTOM"
    }

    fun languageToCode(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return "en"
        return when (clean.lowercase(Locale.US)) {
            "tamil", "ta" -> "ta"
            "english", "en" -> "en"
            "hindi", "hi" -> "hi"
            "telugu", "te" -> "te"
            "malayalam", "ml" -> "ml"
            "kannada", "kn" -> "kn"
            "japanese", "ja" -> "ja"
            "korean", "ko" -> "ko"
            "spanish", "es" -> "es"
            "french", "fr" -> "fr"
            else -> clean.take(12)
        }
    }

    fun languageCodeToLabel(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return "Tamil"
        return when (clean.lowercase(Locale.US)) {
            "ta" -> "Tamil"
            "en" -> "English"
            "hi" -> "Hindi"
            "te" -> "Telugu"
            "ml" -> "Malayalam"
            "kn" -> "Kannada"
            "ja" -> "Japanese"
            "ko" -> "Korean"
            "es" -> "Spanish"
            "fr" -> "French"
            else -> clean
        }
    }

    fun aspectRatioToWire(mode: AspectRatioMode): String = when (mode) {
        AspectRatioMode.FILL -> "Fill"
        AspectRatioMode.ZOOM -> "Zoom"
        else -> "Fit"
    }

    fun validHexOrFallback(hex: String?, fallback: String = "#FF334B"): String {
        val clean = hex?.trim().orEmpty()
        return if (Regex("^#[0-9a-fA-F]{6}$").matches(clean)) clean else fallback
    }

    fun computeProgressPercentage(positionMs: Long, durationMs: Long): Double {
        if (durationMs <= 0L || positionMs <= 0L) return 0.0
        val pct = (positionMs.toDouble() / durationMs.toDouble()) * 100.0
        return (Math.round(pct * 10.0) / 10.0).coerceIn(0.0, 100.0)
    }

    fun isCompleted(positionMs: Long, durationMs: Long): Boolean {
        return computeProgressPercentage(positionMs, durationMs) >= 92.0
    }

    /**
     * Last-write-wins conflict resolution with slight preference for greater progress
     * when timestamps are within 15 seconds of each other.
     */
    fun resolvePlaybackConflict(local: WatchProgress, remote: WatchProgress): WatchProgress {
        val timeDiff = remote.lastWatchedEpochMs - local.lastWatchedEpochMs
        return when {
            timeDiff > 15_000L -> remote
            timeDiff < -15_000L -> local
            remote.positionMs >= local.positionMs -> remote
            else -> local
        }
    }

    fun normalizeManifestUrl(raw: String): String {
        return raw.trim()
            .lowercase(Locale.US)
            .removeSuffix("/")
            .substringBefore("#")
    }

    fun dedupeByManifestUrl(items: List<ExtensionItem>): List<ExtensionItem> {
        val seen = LinkedHashSet<String>()
        return items.filter { seen.add(normalizeManifestUrl(it.manifestUrl)) }
    }

    /**
     * Strips any stream URLs, auth headers, or tokens before writing audioMappings or backups to Firestore.
     */
    fun stripSensitiveStreamFields(map: Map<String, Any?>): Map<String, Any?> {
        val forbidden = setOf(
            "url", "streamurl", "directurl", "externalurl", "signedurl", "infohash", "magnet",
            "headers", "proxyheaders", "token", "accesstoken", "apikey", "password",
            "authorization", "cookie", "secret"
        )
        return map.filterKeys { it.lowercase(Locale.US) !in forbidden }
    }

    fun <T> chunkItems(items: List<T>, chunkSize: Int = 50): List<List<T>> {
        val safeSize = chunkSize.coerceIn(1, 50)
        return items.chunked(safeSize)
    }

    fun hashProfilePin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.trim().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hasMigratableGuestData(
        watchlistCount: Int,
        favoritesCount: Int,
        historyCount: Int,
        progressCount: Int,
        customExtensionsCount: Int
    ): Boolean {
        return (watchlistCount + favoritesCount + historyCount + progressCount + customExtensionsCount) > 0
    }

    fun estimateDailyFirestoreUsage(
        hoursWatchedPerDay: Double = 2.0,
        devices: Int = 2,
        titlesBrowsedPerDay: Int = 10
    ): FirestoreUsageEstimate {
        // 60s cloud throttle = 60 writes/hr during playback + occasional metadata updates
        val writes = ((hoursWatchedPerDay * 60.0) + titlesBrowsedPerDay * 2 + 10).toInt()
        val reads = ((devices * 35) + titlesBrowsedPerDay * 3 + 20)
        return FirestoreUsageEstimate(
            dailyReads = reads,
            dailyWrites = writes,
            freeTierReadPct = ((reads / 50_000.0) * 100.0).coerceAtMost(100.0),
            freeTierWritePct = ((writes / 20_000.0) * 100.0).coerceAtMost(100.0)
        )
    }
}
