package com.company.noir

import com.company.noir.core.LocalTorrentHttpServer
import com.company.noir.core.TorrentByteStreamSource
import com.company.noir.core.TorrentFileEntry
import com.company.noir.core.TorrentFileSelector
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentPlaybackTest {

    private var server: LocalTorrentHttpServer? = null

    @After
    fun tearDown() {
        server?.stop()
        server = null
    }

    @Test
    fun selectsLargestPlayableVideoAndIgnoresSamplesAndSubtitles() {
        val entries = listOf(
            TorrentFileEntry(0, "Movie/sample.mkv", 25L * 1024 * 1024),
            TorrentFileEntry(1, "Movie/Subtitles/en.srt", 90_000L),
            TorrentFileEntry(2, "Movie/Trailer.mp4", 40L * 1024 * 1024),
            TorrentFileEntry(3, "Movie/Feature.Film.2025.1080p.WEB-DL.mkv", 3_200L * 1024 * 1024)
        )
        val picked = TorrentFileSelector.pickBestVideo(entries)
        assertNotNull(picked)
        assertEquals(3, picked!!.fileIndex)
        assertEquals("video/x-matroska", picked.mimeType)
    }

    @Test
    fun selectsMatchingEpisodeInMultiFileSeriesTorrent() {
        val entries = listOf(
            TorrentFileEntry(0, "Show/Show.S01E01.mkv", 800L * 1024 * 1024),
            TorrentFileEntry(1, "Show/Show.S01E02.mkv", 820L * 1024 * 1024),
            TorrentFileEntry(2, "Show/Show.S01E03.mkv", 790L * 1024 * 1024),
            TorrentFileEntry(3, "Show/Show.S01E03.srt", 55_000L)
        )
        val candidates = TorrentFileSelector.selectVideoCandidates(entries, season = 1, episode = 3)
        assertEquals(3, candidates.size)
        assertEquals(2, candidates.first().fileIndex)
        assertEquals("Show.S01E03.mkv", candidates.first().fileName)
    }

    @Test
    fun loopbackHttpServerSupportsRange206HeadAnd416() {
        val payload = ByteArray(1024) { idx -> (idx % 251).toByte() }
        val rangeCalls = AtomicInteger(0)
        val source = object : TorrentByteStreamSource {
            override val fileSize: Long = payload.size.toLong()
            override val fileName: String = "BigBuckBunny.mp4"
            override val mimeType: String = "video/mp4"
            override fun isSessionActive(): Boolean = true
            override fun onRangeRequested(offset: Long, length: Long) {
                rangeCalls.incrementAndGet()
            }
            override fun readVerifiedAt(offset: Long, buffer: ByteArray, length: Int, isAborted: () -> Boolean): Int {
                if (offset >= payload.size) return -1
                val avail = minOf(length, (payload.size - offset.toInt()))
                System.arraycopy(payload, offset.toInt(), buffer, 0, avail)
                return avail
            }
        }

        val http = LocalTorrentHttpServer().also { server = it }
        val streamUrl = http.bindSource(source)
        assertTrue(streamUrl.startsWith("http://127.0.0.1:"))

        // HEAD check
        val headConn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
        }
        assertEquals(200, headConn.responseCode)
        assertEquals("bytes", headConn.getHeaderField("Accept-Ranges"))
        assertEquals("1024", headConn.getHeaderField("Content-Length"))
        headConn.disconnect()

        // Partial Content 206 check
        val rangeConn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=100-199")
        }
        assertEquals(206, rangeConn.responseCode)
        assertEquals("bytes 100-199/1024", rangeConn.getHeaderField("Content-Range"))
        assertEquals("video/mp4", rangeConn.contentType)
        val chunk = rangeConn.inputStream.readBytes()
        rangeConn.disconnect()
        assertArrayEquals(payload.copyOfRange(100, 200), chunk)
        assertTrue(rangeCalls.get() >= 1)

        // Invalid range -> 416
        val badConn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=5000-6000")
        }
        assertEquals(416, badConn.responseCode)
        assertEquals("bytes */1024", badConn.getHeaderField("Content-Range"))
        badConn.disconnect()
    }
}
