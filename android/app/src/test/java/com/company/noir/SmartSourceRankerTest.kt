package com.company.noir

import com.company.noir.core.SmartRankPreferences
import com.company.noir.core.SmartSourceRanker
import com.company.noir.core.StreamFilterOption
import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSourceRankerTest {

    @Test
    fun ranksVerifiedTamilDirectAboveUncachedTorrent() {
        val tamilDirect = StreamSource(
            id = "s1",
            providerId = "p1",
            providerName = "InMax",
            title = "1080p Tamil Direct",
            url = "https://example.com/a.mp4",
            format = StreamFormat.MP4,
            resolutionHeight = 1080,
            languages = listOf("Tamil", "English"),
            isMultiAudio = true,
            hasTamilAudio = true,
            audioState = AudioVerificationState.VERIFIED,
            isDirectPlayable = true,
            healthReport = StreamHealthReport(state = StreamHealthState.EXCELLENT, ttfbMs = 120L)
        )
        val torrent = StreamSource(
            id = "s2",
            providerId = "p2",
            providerName = "Torrentio",
            title = "4K English P2P",
            infoHash = "abcdef",
            format = StreamFormat.MAGNET,
            resolutionHeight = 2160,
            isTorrent = true,
            isCached = false
        )
        val ranked = SmartSourceRanker.rankStreams(listOf(torrent, tamilDirect), StreamSortMode.SMART)
        assertEquals("s1", ranked.first().id)
    }

    @Test
    fun putsUnavailableStreamsAtBottomInAllModes() {
        val deadFast = StreamSource(
            id = "dead",
            providerId = "p1",
            providerName = "Broken",
            title = "4K Broken",
            url = "https://example.com/dead.mp4",
            resolutionHeight = 2160,
            healthReport = StreamHealthReport(state = StreamHealthState.UNAVAILABLE, ttfbMs = 10L)
        )
        val workingHd = StreamSource(
            id = "ok",
            providerId = "p2",
            providerName = "Healthy",
            title = "720p Working",
            url = "https://example.com/ok.mp4",
            resolutionHeight = 720,
            isDirectPlayable = true,
            healthReport = StreamHealthReport(state = StreamHealthState.GOOD, ttfbMs = 450L)
        )
        listOf(
            StreamSortMode.SMART,
            StreamSortMode.FASTEST,
            StreamSortMode.QUALITY,
            StreamSortMode.MULTI_AUDIO,
            StreamSortMode.TAMIL_FIRST,
            StreamSortMode.HIGHEST_SEEDERS,
            StreamSortMode.SMALLEST
        ).forEach { mode ->
            val ranked = SmartSourceRanker.rankStreams(listOf(deadFast, workingHd), mode)
            assertEquals("Failed on $mode", "ok", ranked.first().id)
        }
    }

    @Test
    fun sortsByResolutionInQualityModeAndLatencyInFastestMode() {
        val hdFast = StreamSource(
            id = "fast",
            providerId = "p1",
            providerName = "FastCDN",
            title = "720p",
            resolutionHeight = 720,
            isDirectPlayable = true,
            sizeBytes = 900_000_000L,
            healthReport = StreamHealthReport(state = StreamHealthState.EXCELLENT, ttfbMs = 80L)
        )
        val uhdSlower = StreamSource(
            id = "uhd",
            providerId = "p2",
            providerName = "4KCDN",
            title = "4K HDR",
            resolutionHeight = 2160,
            hdrTag = "HDR10",
            isDirectPlayable = true,
            sizeBytes = 12_000_000_000L,
            healthReport = StreamHealthReport(state = StreamHealthState.GOOD, ttfbMs = 950L)
        )
        assertEquals("uhd", SmartSourceRanker.rankStreams(listOf(hdFast, uhdSlower), StreamSortMode.QUALITY).first().id)
        assertEquals("fast", SmartSourceRanker.rankStreams(listOf(uhdSlower, hdFast), StreamSortMode.FASTEST).first().id)
        assertEquals("fast", SmartSourceRanker.rankStreams(listOf(uhdSlower, hdFast), StreamSortMode.SMALLEST).first().id)
    }

    @Test
    fun filtersVerifiedMultiAudioAnd4KCorrectly() {
        val s1 = StreamSource(
            id = "1",
            providerId = "p",
            providerName = "A",
            title = "4K Multi",
            resolutionHeight = 2160,
            isMultiAudio = true,
            languages = listOf("Tamil", "English", "Hindi"),
            hasTamilAudio = true,
            healthReport = StreamHealthReport(state = StreamHealthState.EXCELLENT)
        )
        val s2 = StreamSource(
            id = "2",
            providerId = "p",
            providerName = "B",
            title = "1080p Unknown",
            resolutionHeight = 1080,
            healthReport = StreamHealthReport(state = StreamHealthState.UNKNOWN)
        )
        val s3 = StreamSource(
            id = "3",
            providerId = "p",
            providerName = "C",
            title = "1080p Unavailable",
            resolutionHeight = 1080,
            healthReport = StreamHealthReport(state = StreamHealthState.UNAVAILABLE)
        )

        val all = SmartSourceRanker.rankStreams(
            listOf(s1, s2, s3),
            prefs = SmartRankPreferences(preferredHeight = 2160)
        )
        assertEquals(listOf("1"), SmartSourceRanker.filterStreams(all, StreamFilterOption.VERIFIED_ONLY).map { it.id })
        assertEquals(listOf("1"), SmartSourceRanker.filterStreams(all, StreamFilterOption.MULTI_AUDIO).map { it.id })
        assertEquals(listOf("1"), SmartSourceRanker.filterStreams(all, StreamFilterOption.UHD_4K).map { it.id })
        assertTrue(SmartSourceRanker.filterStreams(all, StreamFilterOption.TAMIL_AUDIO).any { it.id == "1" })
    }
}
