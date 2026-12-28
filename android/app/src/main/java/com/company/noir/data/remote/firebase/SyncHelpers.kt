package com.company.noir.data.remote.firebase

import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.WatchProgress
import java.security.MessageDigest
import java.util.Locale

data class FirestoreUsageEstimate(
    val dailyReads: Int,
    val dailyWrites: Int,
    val freeTierReadPct: Double,
    val freeTierWritePct: Double
)

object SyncHelpers {

    fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[/\\#?\[\]]+"""), "_")
            .replace(Regex("""\s+"""), "_")
            .take(120)
        return cleaned.ifBlank { "doc_${raw.hashCode()}" }
    }

    fun computeProgressPercentage(positionMs: Long, durationMs: Long): Double {
        if (durationMs <= 0L || positionMs <= 0L) return 0.0
        return ((positionMs.toDouble() / durationMs.toDouble()) * 100.0).coerceIn(0.0, 100.0)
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
            "url", "streamurl", "directurl", "externalurl", "infohash", "magnet",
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
