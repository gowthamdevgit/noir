package com.company.noir

import com.company.noir.core.SmartSourceRanker
import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import org.junit.Assert.assertEquals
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
            hasTamilAudio = true,
            audioState = AudioVerificationState.VERIFIED,
            isDirectPlayable = true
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
    fun sortsByResolutionInQualityMode() {
        val hd = StreamSource("a", "p", "P", "720p", resolutionHeight = 720)
        val uhd = StreamSource("b", "p", "P", "4K", resolutionHeight = 2160)
        val ranked = SmartSourceRanker.rankStreams(listOf(hd, uhd), StreamSortMode.QUALITY)
        assertEquals("b", ranked.first().id)
    }
}
