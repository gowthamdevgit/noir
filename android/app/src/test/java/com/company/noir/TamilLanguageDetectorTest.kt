package com.company.noir

import com.company.noir.core.TamilLanguageDetector
import com.company.noir.data.model.AudioVerificationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TamilLanguageDetectorTest {

    @Test
    fun detectsExplicitTamilMarkerAndScript() {
        val res = TamilLanguageDetector.detect("Vikram 2022 4K Tamil HDR")
        assertTrue(res.hasTamil)
        assertTrue(res.confidence >= 0.7)

        val script = TamilLanguageDetector.detect("தமிழ் திரைப்படம்")
        assertTrue(script.hasTamil)
    }

    @Test
    fun verifiesOriginalLanguageTag() {
        val res = TamilLanguageDetector.detect("Movie Title", originalLanguage = "ta")
        assertEquals(AudioVerificationState.VERIFIED, res.state)
    }

    @Test
    fun rejectsExplicitNonTamilOnly() {
        val res = TamilLanguageDetector.detect("Movie Hindi Only 1080p")
        assertFalse(res.hasTamil)
        assertEquals(AudioVerificationState.UNKNOWN, res.state)
    }
}
