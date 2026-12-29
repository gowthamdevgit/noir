package com.company.noir

import com.company.noir.core.HealthCheckConfig
import com.company.noir.core.StreamHealthChecker
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSource
import com.company.noir.data.remote.NoirHttpClient
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamHealthCheckerTest {

    private val mp4HeaderBytes = byteArrayOf(
        0x00, 0x00, 0x00, 0x18,
        'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
        'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte()
    )

    @Test
    fun workingDirectMp4StreamReturnsExcellentAndUsesRangeValidation() = runTest {
        val http = mockk<NoirHttpClient>()
        coEvery {
            http.probeHttp(url = "https://cdn.example.com/movie.mp4", method = "HEAD", any(), any(), any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://cdn.example.com/movie.mp4",
            contentType = "video/mp4",
            contentLength = 1_500_000_000L,
            contentRangeTotalLength = null,
            latencyMs = 95L,
            ttfbMs = 90L
        )
        coEvery {
            http.probeHttp(url = "https://cdn.example.com/movie.mp4", method = "GET", any(), rangeHeader = "bytes=0-32767", any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 206,
            finalUrl = "https://cdn.example.com/movie.mp4",
            contentType = "video/mp4",
            contentLength = 32768L,
            contentRangeTotalLength = 1_500_000_000L,
            bodyPrefixBytes = mp4HeaderBytes,
            latencyMs = 120L,
            ttfbMs = 110L
        )

        val checker = StreamHealthChecker(http)
        val stream = StreamSource(
            id = "mp4-ok",
            providerId = "p",
            providerName = "CDN",
            title = "1080p MP4",
            url = "https://cdn.example.com/movie.mp4",
            format = StreamFormat.MP4
        )
        val report = checker.checkStream(stream)
        assertEquals(StreamHealthState.EXCELLENT, report.state)
        assertEquals(110L, report.ttfbMs)
        assertFalse(report.isHtmlError)
        assertFalse(report.isExpiredUrl)
    }

    @Test
    fun expiredSignedUrlIsRejectedBeforeNetworkAndHttp410MarksUnavailable() = runTest {
        val http = mockk<NoirHttpClient>()
        val now = 1_700_000_000_000L
        val checker = StreamHealthChecker(http, clockMs = { now })

        val expiredSigned = StreamSource(
            id = "exp-signed",
            providerId = "p",
            providerName = "CDN",
            title = "Signed Old",
            url = "https://cdn.example.com/video.mp4?expires=1600000000&sig=abc",
            format = StreamFormat.MP4
        )
        val expReport = checker.checkStream(expiredSigned)
        assertEquals(StreamHealthState.UNAVAILABLE, expReport.state)
        assertTrue(expReport.isExpiredUrl)

        coEvery {
            http.probeHttp(url = "https://cdn.example.com/gone.mp4", method = "HEAD", any(), any(), any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 410,
            finalUrl = "https://cdn.example.com/gone.mp4",
            contentType = "text/plain",
            contentLength = null,
            contentRangeTotalLength = null,
            latencyMs = 140L,
            ttfbMs = 140L
        )
        val goneReport = checker.checkStream(
            StreamSource("gone", "p", "CDN", "Gone", url = "https://cdn.example.com/gone.mp4", format = StreamFormat.MP4)
        )
        assertEquals(StreamHealthState.UNAVAILABLE, goneReport.state)
        assertTrue(goneReport.isExpiredUrl)
    }

    @Test
    fun slowStreamingServerClassifiesAsAverage() = runTest {
        val http = mockk<NoirHttpClient>()
        coEvery {
            http.probeHttp(url = "https://slow.example.com/video.mp4", method = "HEAD", any(), any(), any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://slow.example.com/video.mp4",
            contentType = "video/mp4",
            contentLength = 800_000_000L,
            contentRangeTotalLength = null,
            latencyMs = 2100L,
            ttfbMs = 2000L
        )
        coEvery {
            http.probeHttp(url = "https://slow.example.com/video.mp4", method = "GET", any(), rangeHeader = "bytes=0-32767", any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 206,
            finalUrl = "https://slow.example.com/video.mp4",
            contentType = "video/mp4",
            contentLength = 32768L,
            contentRangeTotalLength = 800_000_000L,
            bodyPrefixBytes = mp4HeaderBytes,
            latencyMs = 2400L,
            ttfbMs = 2200L
        )

        val checker = StreamHealthChecker(http)
        val report = checker.checkStream(
            StreamSource("slow", "p", "Slow", "Slow", url = "https://slow.example.com/video.mp4", format = StreamFormat.MP4)
        )
        assertEquals(StreamHealthState.AVERAGE, report.state)
        assertEquals(2200L, report.ttfbMs)
    }

    @Test
    fun htmlErrorPageReturnedWithHttp200IsDetectedAsUnavailable() = runTest {
        val http = mockk<NoirHttpClient>()
        coEvery {
            http.probeHttp(url = "https://bad.example.com/movie.mkv", method = "HEAD", any(), any(), any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 405,
            finalUrl = "https://bad.example.com/movie.mkv",
            contentType = null,
            contentLength = null,
            contentRangeTotalLength = null
        )
        coEvery {
            http.probeHttp(url = "https://bad.example.com/movie.mkv", method = "GET", any(), rangeHeader = "bytes=0-32767", any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://bad.example.com/movie.mkv",
            contentType = "text/html; charset=utf-8",
            contentLength = 1280L,
            contentRangeTotalLength = null,
            bodyPrefixBytes = "<!DOCTYPE html><html><body>Stream link expired</body></html>".encodeToByteArray(),
            latencyMs = 150L,
            ttfbMs = 150L
        )

        val checker = StreamHealthChecker(http)
        val report = checker.checkStream(
            StreamSource("html200", "p", "P", "Broken MKV", url = "https://bad.example.com/movie.mkv", format = StreamFormat.MKV)
        )
        assertEquals(StreamHealthState.UNAVAILABLE, report.state)
        assertTrue(report.isHtmlError)
        assertTrue(report.isExpiredUrl)
    }

    @Test
    fun hlsAndDashManifestWithSegmentValidationPassCleanly() = runTest {
        val http = mockk<NoirHttpClient>()
        val masterPlaylist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=3500000,RESOLUTION=1920x1080
            1080p/index.m3u8
        """.trimIndent()
        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            seg_0001.ts
        """.trimIndent()

        coEvery {
            http.probeHttp(url = "https://hls.example.com/master.m3u8", method = "GET", any(), null, any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://hls.example.com/master.m3u8",
            contentType = "application/vnd.apple.mpegurl",
            contentLength = masterPlaylist.length.toLong(),
            contentRangeTotalLength = null,
            bodyPrefixBytes = masterPlaylist.encodeToByteArray(),
            latencyMs = 110L,
            ttfbMs = 100L
        )
        coEvery {
            http.probeHttp(url = "https://hls.example.com/1080p/index.m3u8", method = "GET", any(), null, any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://hls.example.com/1080p/index.m3u8",
            contentType = "application/vnd.apple.mpegurl",
            contentLength = mediaPlaylist.length.toLong(),
            contentRangeTotalLength = null,
            bodyPrefixBytes = mediaPlaylist.encodeToByteArray(),
            latencyMs = 95L,
            ttfbMs = 90L
        )
        coEvery {
            http.probeHttp(url = "https://hls.example.com/1080p/seg_0001.ts", method = "GET", any(), rangeHeader = "bytes=0-16383", any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 206,
            finalUrl = "https://hls.example.com/1080p/seg_0001.ts",
            contentType = "video/mp2t",
            contentLength = 16384L,
            contentRangeTotalLength = 1200000L,
            bodyPrefixBytes = byteArrayOf(0x47, 0x40, 0x00, 0x10),
            latencyMs = 140L,
            ttfbMs = 130L
        )

        val dashXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011">
              <Period><AdaptationSet><Representation>
                <SegmentTemplate initialization="init.mp4"/>
              </Representation></AdaptationSet></Period>
            </MPD>
        """.trimIndent()
        coEvery {
            http.probeHttp(url = "https://dash.example.com/stream.mpd", method = "GET", any(), null, any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://dash.example.com/stream.mpd",
            contentType = "application/dash+xml",
            contentLength = dashXml.length.toLong(),
            contentRangeTotalLength = null,
            bodyPrefixBytes = dashXml.encodeToByteArray(),
            latencyMs = 700L,
            ttfbMs = 680L
        )
        coEvery {
            http.probeHttp(url = "https://dash.example.com/init.mp4", method = "GET", any(), rangeHeader = "bytes=0-16383", any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 206,
            finalUrl = "https://dash.example.com/init.mp4",
            contentType = "video/mp4",
            contentLength = 1024L,
            contentRangeTotalLength = 1024L,
            bodyPrefixBytes = mp4HeaderBytes,
            latencyMs = 820L,
            ttfbMs = 800L
        )

        val checker = StreamHealthChecker(http)
        val hlsReport = checker.checkStream(
            StreamSource("hls", "p", "HLS", "HLS", url = "https://hls.example.com/master.m3u8", format = StreamFormat.HLS)
        )
        val dashReport = checker.checkStream(
            StreamSource("dash", "p", "DASH", "DASH", url = "https://dash.example.com/stream.mpd", format = StreamFormat.DASH)
        )

        assertEquals(StreamHealthState.EXCELLENT, hlsReport.state)
        assertEquals(StreamHealthState.GOOD, dashReport.state)
    }

    @Test
    fun torrentWithZeroSeedersAndMissingTrackersDoesNotMarkPlayable() = runTest {
        val http = mockk<NoirHttpClient>()
        coEvery {
            http.probeHttp(match { it.startsWith("https://tracker.example.com/scrape") }, method = "GET", any(), any(), any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 200,
            finalUrl = "https://tracker.example.com/scrape",
            contentType = "text/plain",
            contentLength = 40L,
            contentRangeTotalLength = null,
            bodyPrefixBytes = "d5:filesd20:12345678901234567890d8:completei0e10:incompletei0eeee".encodeToByteArray(),
            latencyMs = 200L,
            ttfbMs = 200L
        )

        val checker = StreamHealthChecker(http)
        val stalled = StreamSource(
            id = "p2p-stalled",
            providerId = "t",
            providerName = "Torrentio",
            title = "Stalled Release",
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            trackers = listOf("https://tracker.example.com/announce"),
            format = StreamFormat.MAGNET,
            isTorrent = true,
            seeders = 50 // stale addon count should be overridden by 0 live tracker seeders
        )
        val stalledReport = checker.checkStream(stalled)
        assertEquals(StreamHealthState.UNAVAILABLE, stalledReport.state)
        assertEquals(0, stalledReport.seeders)

        val noTracker = StreamSource(
            id = "p2p-notracker",
            providerId = "t",
            providerName = "Torrentio",
            title = "No Tracker",
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            format = StreamFormat.MAGNET,
            isTorrent = true,
            seeders = 200
        )
        assertEquals(StreamHealthState.UNKNOWN, checker.checkStream(noTracker).state)
    }

    @Test
    fun transientRetryCacheHitAndNetworkInvalidationBehaveCorrectly() = runTest {
        val http = mockk<NoirHttpClient>()
        var attempts = 0
        coEvery {
            http.probeHttp(url = "https://flaky.example.com/v.mp4", method = "HEAD", any(), any(), any(), any(), any(), any())
        } answers {
            attempts++
            if (attempts == 1) {
                NoirHttpClient.HttpProbeResponse(0, "https://flaky.example.com/v.mp4", null, null, null, latencyMs = 5000L, errorMessage = "Socket timed out")
            } else {
                NoirHttpClient.HttpProbeResponse(200, "https://flaky.example.com/v.mp4", "video/mp4", 500_000L, null, latencyMs = 300L, ttfbMs = 280L)
            }
        }
        coEvery {
            http.probeHttp(url = "https://flaky.example.com/v.mp4", method = "GET", any(), rangeHeader = "bytes=0-32767", any(), any(), any(), any())
        } returns NoirHttpClient.HttpProbeResponse(
            statusCode = 206,
            finalUrl = "https://flaky.example.com/v.mp4",
            contentType = "video/mp4",
            contentLength = 32768L,
            contentRangeTotalLength = 500_000L,
            bodyPrefixBytes = mp4HeaderBytes,
            latencyMs = 320L,
            ttfbMs = 300L
        )

        var now = 1_700_000_000_000L
        val checker = StreamHealthChecker(
            http = http,
            config = HealthCheckConfig(cacheTtlMs = 180_000L),
            clockMs = { now }
        )
        val stream = StreamSource("flaky", "p", "P", "Flaky", url = "https://flaky.example.com/v.mp4", format = StreamFormat.MP4)
        val first = checker.checkStream(stream)
        assertEquals(StreamHealthState.UNSTABLE, first.state)
        assertEquals(2, attempts)

        // Cached within TTL: no additional network calls
        now += 60_000L
        val second = checker.checkStream(stream)
        assertEquals(first, second)
        assertEquals(2, attempts)

        // Network change invalidates cache cleanly
        checker.invalidateCache()
        val third = checker.checkStream(stream)
        assertEquals(StreamHealthState.EXCELLENT, third.state)
        assertEquals(3, attempts)
    }

    @Test
    fun batchCheckHonorsCancellationWhenLeavingSheet() = runTest {
        val http = mockk<NoirHttpClient>()
        coEvery { http.probeHttp(any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            delay(500L)
            NoirHttpClient.HttpProbeResponse(200, "https://x.com/v.mp4", "video/mp4", 1024L, null)
        }
        val checker = StreamHealthChecker(http)
        val streams = (1..10).map {
            StreamSource("s$it", "p", "P", "Stream $it", url = "https://x.com/v$it.mp4", format = StreamFormat.MP4)
        }
        var results = 0
        val job = launch {
            checker.checkBatch(streams, prioritizeIds = setOf("s1", "s2")) { _, _ -> results++ }
        }
        delay(50L)
        job.cancelAndJoin()
        assertEquals(0, results)
    }
}
