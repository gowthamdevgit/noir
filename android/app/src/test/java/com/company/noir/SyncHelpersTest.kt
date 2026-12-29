package com.company.noir

import com.company.noir.data.model.MediaType
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.SyncHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncHelpersTest {

    @Test
    fun sanitizesFirestoreDocIds() {
        assertEquals("tt12345_s1_e2", SyncHelpers.sanitizeDocId("tt12345/s1/e2"))
        assertEquals("user_example_com", SyncHelpers.sanitizeDocId("user@example.com"))
    }

    @Test
    fun mapsMediaAndAddonTypesToRulesSchema() {
        assertEquals("movie", SyncHelpers.mediaTypeToWire(MediaType.MOVIE))
        assertEquals("tv", SyncHelpers.mediaTypeToWire(MediaType.LIVE))
        assertEquals(MediaType.SERIES, SyncHelpers.mediaTypeFromWire("series"))
        assertEquals("ta", SyncHelpers.languageToCode("Tamil"))
        assertEquals("Tamil", SyncHelpers.languageCodeToLabel("ta"))
    }

    @Test
    fun stripsSensitiveStreamFields() {
        val raw = mapOf(
            "mediaId" to "tt123",
            "audioOffsetMs" to 1500L,
            "streamUrl" to "https://secret.example/video.m3u8",
            "headers" to mapOf("Authorization" to "Bearer secret"),
            "accessToken" to "tok_abc"
        )
        val clean = SyncHelpers.stripSensitiveStreamFields(raw)
        assertTrue(clean.containsKey("mediaId"))
        assertTrue(clean.containsKey("audioOffsetMs"))
        assertFalse(clean.containsKey("streamUrl"))
        assertFalse(clean.containsKey("headers"))
        assertFalse(clean.containsKey("accessToken"))
    }

    @Test
    fun chunksBackupsAtMax50Items() {
        val items = (1..120).toList()
        val chunks = SyncHelpers.chunkItems(items, 50)
        assertEquals(3, chunks.size)
        assertEquals(50, chunks[0].size)
        assertEquals(50, chunks[1].size)
        assertEquals(20, chunks[2].size)
    }

    @Test
    fun resolvesPlaybackConflictPreferringNewerOrFurtherProgress() {
        val local = WatchProgress("tt1", "Film", MediaType.MOVIE, positionMs = 10_000L, durationMs = 100_000L, lastWatchedEpochMs = 100_000L)
        val remoteNewer = local.copy(positionMs = 5_000L, lastWatchedEpochMs = 140_000L)
        assertEquals(remoteNewer, SyncHelpers.resolvePlaybackConflict(local, remoteNewer))

        val remoteClose = local.copy(positionMs = 18_000L, lastWatchedEpochMs = 105_000L)
        assertEquals(remoteClose, SyncHelpers.resolvePlaybackConflict(local, remoteClose))
    }
}
