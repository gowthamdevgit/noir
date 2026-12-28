package com.company.noir

import com.company.noir.core.AudioSyncCoordinator
import com.company.noir.core.DriftCorrectionAction
import com.company.noir.core.computeMappedAudioPositionMs
import com.company.noir.core.detectDurationMismatch
import com.company.noir.core.evaluateDriftCorrection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSyncControllerTest {

    @Test
    fun mapsPositiveAndNegativeOffsets() {
        assertEquals(2_122_000L, computeMappedAudioPositionMs(2_120_000L, 2_000L))
        assertEquals(0L, computeMappedAudioPositionMs(500L, -2_000L))
    }

    @Test
    fun clampsMappedAudioToAudioDuration() {
        assertEquals(99_750L, computeMappedAudioPositionMs(105_000L, 1_000L, audioDurationMs = 100_000L))
    }

    @Test
    fun detectsDurationMismatchOverThreshold() {
        val (mismatch, diff) = detectDurationMismatch(7_200_000L, 7_240_000L)
        assertTrue(mismatch)
        assertEquals(40_000L, diff)
        assertFalse(detectDurationMismatch(7_200_000L, 7_205_000L).first)
    }

    @Test
    fun evaluatesMicroAndHardDriftCorrections() {
        assertEquals(
            DriftCorrectionAction.NONE,
            evaluateDriftCorrection(10_000L, 10_020L, 0L).action
        )
        assertEquals(
            DriftCorrectionAction.MICRO_SPEED_UP,
            evaluateDriftCorrection(10_000L, 9_850L, 0L).action
        )
        assertEquals(
            DriftCorrectionAction.MICRO_SLOW_DOWN,
            evaluateDriftCorrection(10_000L, 10_150L, 0L).action
        )
        assertEquals(
            DriftCorrectionAction.HARD_SEEK,
            evaluateDriftCorrection(10_000L, 10_600L, 0L).action
        )
    }

    @Test
    fun staleSeekGenerationIsCancelled() {
        val coordinator = AudioSyncCoordinator()
        coordinator.offsetMs = 2_000L
        val gen1 = coordinator.beginSeek(10_000L, resumeWhenReady = true)
        val gen2 = coordinator.beginSeek(25_000L, resumeWhenReady = true)

        assertNull(coordinator.markVideoReady(gen1, 10_000L, 100_000L))
        assertEquals(27_000L, coordinator.markVideoReady(gen2, 25_000L, 100_000L))
        assertNotNull(coordinator.markAudioReady(gen2, 27_010L, 100_000L, 100_000L))
    }
}
