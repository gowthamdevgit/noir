package com.company.noir

import com.company.noir.core.AudioTrackCandidate
import com.company.noir.core.AudioTrackSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTrackSelectorTest {

    @Test
    fun selectsTamilTrackByIsoCodeOverDefaultEnglish() {
        val tracks = listOf(
            AudioTrackCandidate("0:0", 0, 0, "English", "en", "audio/eac3", 6, isSupported = true, isSelected = true),
            AudioTrackCandidate("1:0", 1, 0, "Tamil", "ta", "audio/mp4a-latm", 2, isSupported = true, isSelected = false),
            AudioTrackCandidate("2:0", 2, 0, "Hindi", "hi", "audio/mp4a-latm", 2, isSupported = true, isSelected = false)
        )
        val match = AudioTrackSelector.findPreferredTrack(tracks, primaryLanguage = "Tamil")
        assertEquals("1:0", match?.id)
    }

    @Test
    fun selectsTamilTrackByLabelWhenLanguageIsUndefined() {
        val tracks = listOf(
            AudioTrackCandidate("0:0", 0, 0, "English [5.1]", "en", "audio/eac3", 6, isSupported = true, isSelected = true),
            AudioTrackCandidate("1:0", 1, 0, "Tamil [AAC 2.0]", "und", "audio/mp4a-latm", 2, isSupported = true, isSelected = false)
        )
        val match = AudioTrackSelector.findPreferredTrack(tracks, primaryLanguage = "Tamil")
        assertEquals("1:0", match?.id)
    }

    @Test
    fun ignoresNegativeNonTamilLabelsAndSkipsUnsupportedTracks() {
        val tracks = listOf(
            AudioTrackCandidate("0:0", 0, 0, "Hindi Only - No Tamil", "hi", isSupported = true),
            AudioTrackCandidate("1:0", 1, 0, "Tamil DTS", "ta", isSupported = false),
            AudioTrackCandidate("2:0", 2, 0, "English Stereo", "en", isSupported = true)
        )
        val match = AudioTrackSelector.findPreferredTrack(tracks, primaryLanguage = "Tamil", secondaryLanguage = "English")
        assertEquals("2:0", match?.id)
        assertFalse(AudioTrackSelector.matchesLanguage("hi", "No Tamil", "Tamil"))
    }

    @Test
    fun respectsNonTamilProfilePreference() {
        val tracks = listOf(
            AudioTrackCandidate("0:0", 0, 0, "Tamil", "ta", isSupported = true),
            AudioTrackCandidate("1:0", 1, 0, "Malayalam", "ml", isSupported = true)
        )
        val match = AudioTrackSelector.findPreferredTrack(tracks, primaryLanguage = "Malayalam")
        assertEquals("1:0", match?.id)
    }

    @Test
    fun returnsNullWhenNoPreferredTrackMatches() {
        val tracks = listOf(
            AudioTrackCandidate("0:0", 0, 0, "Japanese", "ja", isSupported = true)
        )
        val match = AudioTrackSelector.findPreferredTrack(tracks, primaryLanguage = "Tamil", secondaryLanguage = "English")
        assertNull(match)
    }

    @Test
    fun formatsReadableTrackLabels() {
        val label = AudioTrackSelector.formatDisplayLabel(0, "ta", null, "audio/mp4a-latm", 2)
        assertTrue(label.contains("Tamil"))
        assertTrue(label.contains("AAC"))
        assertTrue(label.contains("2.0"))
        assertEquals(listOf("ta", "tam", "ta-in", "en", "eng", "en-us", "en-gb"), AudioTrackSelector.buildPreferredAudioCodes("Tamil", "English"))
    }
}
