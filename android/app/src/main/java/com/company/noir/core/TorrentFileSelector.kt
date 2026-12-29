package com.company.noir.core

import java.util.Locale

data class TorrentFileEntry(
    val index: Int,
    val path: String,
    val sizeBytes: Long
)

data class TorrentVideoCandidate(
    val fileIndex: Int,
    val path: String,
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val isSampleOrExtra: Boolean,
    val selectionScore: Int
)

object TorrentFileSelector {

    private val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m4v", "webm", "mov", "ts", "m2ts", "avi")
    private val SAMPLE_OR_EXTRA_PATTERN = Regex(
        """(^|[\s._/\-\[\(])(sample|trailer|rarbg\.com|preview|bonus|featurette|deleted|interview|extra|nced|ncop)($|[\s._/\-\]\)])""",
        RegexOption.IGNORE_CASE
    )
    private const val MIN_PRIMARY_VIDEO_BYTES = 15L * 1024L * 1024L

    fun selectVideoCandidates(
        entries: List<TorrentFileEntry>,
        preferredFileIndex: Int? = null,
        season: Int? = null,
        episode: Int? = null
    ): List<TorrentVideoCandidate> {
        val rawVideos = entries.mapNotNull { entry ->
            val ext = entry.path.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext !in VIDEO_EXTENSIONS || entry.sizeBytes <= 0L) return@mapNotNull null
            val fileName = entry.path.substringAfterLast('/')
            val isSample = SAMPLE_OR_EXTRA_PATTERN.containsMatchIn(entry.path)
            entry to isSample
        }
        if (rawVideos.isEmpty()) return emptyList()

        val maxVideoSize = rawVideos.maxOf { it.first.sizeBytes }.coerceAtLeast(1L)

        return rawVideos.map { (entry, isSampleName) ->
            val fileName = entry.path.substringAfterLast('/')
            val isSmallExtra = isSampleName ||
                (maxVideoSize > 80L * 1024L * 1024L && entry.sizeBytes < MIN_PRIMARY_VIDEO_BYTES)

            var score = 0
            if (preferredFileIndex != null && entry.index == preferredFileIndex && !isSmallExtra) {
                score += 600
            }
            if (season != null && episode != null) {
                if (matchesSeasonEpisode(entry.path, season, episode)) {
                    score += 1200
                } else if (matchesEpisodeOnly(entry.path, episode)) {
                    score += 350
                }
            } else if (episode != null && matchesEpisodeOnly(entry.path, episode)) {
                score += 350
            }
            if (isSmallExtra) {
                score -= 2000
            }

            // Favor MP4/MKV/WebM natively supported containers in ExoPlayer
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            score += when (ext) {
                "mkv", "mp4", "m4v", "webm" -> 120
                "ts", "m2ts", "mov" -> 60
                else -> 10
            }

            // Proportional size score (largest real video file wins when no episode filter applies)
            score += ((entry.sizeBytes.toDouble() / maxVideoSize.toDouble()) * 500.0).toInt()

            TorrentVideoCandidate(
                fileIndex = entry.index,
                path = entry.path,
                fileName = fileName,
                sizeBytes = entry.sizeBytes,
                mimeType = mimeTypeForPath(fileName),
                isSampleOrExtra = isSmallExtra,
                selectionScore = score
            )
        }.sortedWith(
            compareByDescending<TorrentVideoCandidate> { it.selectionScore }
                .thenByDescending { it.sizeBytes }
        )
    }

    fun pickBestVideo(
        entries: List<TorrentFileEntry>,
        preferredFileIndex: Int? = null,
        season: Int? = null,
        episode: Int? = null
    ): TorrentVideoCandidate? =
        selectVideoCandidates(entries, preferredFileIndex, season, episode).firstOrNull()

    fun mimeTypeForPath(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "ts", "m2ts" -> "video/mp2t"
        "avi" -> "video/x-msvideo"
        else -> "video/mp4"
    }

    private fun matchesSeasonEpisode(path: String, season: Int, episode: Int): Boolean {
        val s2 = season.toString().padStart(2, '0')
        val e2 = episode.toString().padStart(2, '0')
        val patterns = listOf(
            Regex("""(?:^|\D)S0?$season[\s._\-]*E0?$episode(?:\D|$)""", RegexOption.IGNORE_CASE),
            Regex("""(?:^|\D)${s2}x$e2(?:\D|$)""", RegexOption.IGNORE_CASE),
            Regex("""(?:^|\D)${season}x0?$episode(?:\D|$)""", RegexOption.IGNORE_CASE)
        )
        return patterns.any { it.containsMatchIn(path) }
    }

    private fun matchesEpisodeOnly(path: String, episode: Int): Boolean {
        val e2 = episode.toString().padStart(2, '0')
        val p1 = Regex("""(?:^|\D)(?:E|EP|Episode)[\s._\-]*0?$episode(?:\D|$)""", RegexOption.IGNORE_CASE)
        val p2 = Regex("""(?:^|[\s._\-\[])($e2)(?:$|[\s._\-\]])""")
        return p1.containsMatchIn(path) || p2.containsMatchIn(path)
    }
}
