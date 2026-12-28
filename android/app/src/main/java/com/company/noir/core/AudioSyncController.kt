package com.company.noir.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

enum class AudioSyncState {
    IDLE,
    SYNCING,
    BUFFERING,
    LOCKED,
    DRIFTING,
    ERROR
}

enum class DriftCorrectionAction {
    NONE,
    MICRO_SPEED_UP,
    MICRO_SLOW_DOWN,
    HARD_SEEK
}

@Serializable
data class SyncAnchorPoint(
    val id: String,
    val label: String,
    val videoPositionMs: Long,
    val audioPositionMs: Long,
    val createdAtEpochMs: Long = System.currentTimeMillis()
) {
    val computedOffsetMs: Long
        get() = audioPositionMs - videoPositionMs
}

@Serializable
data class AudioSyncConfig(
    val mediaId: String,
    val audioOffsetMs: Long = 0L,
    val playbackSpeedRatio: Float = 1.0f,
    val languageLabel: String = "Tamil",
    val anchors: List<SyncAnchorPoint> = emptyList(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class AudioSyncSnapshot(
    val state: AudioSyncState = AudioSyncState.IDLE,
    val masterVideoPositionMs: Long = 0L,
    val targetAudioPositionMs: Long = 0L,
    val actualAudioPositionMs: Long = 0L,
    val driftMs: Long = 0L,
    val appliedOffsetMs: Long = 0L,
    val playbackRateAdjustment: Float = 1.0f,
    val durationMismatchDetected: Boolean = false,
    val durationDiffMs: Long = 0L,
    val activeSeekGeneration: Long = 0L,
    val lastMessage: String = ""
)

data class DriftEvaluation(
    val action: DriftCorrectionAction,
    val driftMs: Long,
    val recommendedRate: Float
)

/**
 * Computes the mapped audio position in Source 2 relative to the master Source 1 video timeline.
 * targetAudioPositionMs = videoPositionMs + audioOffsetMs
 */
fun computeMappedAudioPositionMs(
    videoPositionMs: Long,
    audioOffsetMs: Long,
    audioDurationMs: Long? = null,
    playbackSpeedRatio: Float = 1.0f
): Long {
    val safeVideoMs = videoPositionMs.coerceAtLeast(0L)
    val scaledMs = (safeVideoMs * playbackSpeedRatio.toDouble()).toLong()
    val rawTarget = (scaledMs + audioOffsetMs).coerceAtLeast(0L)
    return if (audioDurationMs != null && audioDurationMs > 0L) {
        rawTarget.coerceAtMost((audioDurationMs - 250L).coerceAtLeast(0L))
    } else {
        rawTarget
    }
}

fun detectDurationMismatch(
    videoDurationMs: Long,
    audioDurationMs: Long,
    thresholdMs: Long = 15_000L
): Pair<Boolean, Long> {
    if (videoDurationMs <= 0L || audioDurationMs <= 0L) return false to 0L
    val diff = audioDurationMs - videoDurationMs
    return (abs(diff) >= thresholdMs) to diff
}

fun evaluateDriftCorrection(
    masterVideoPositionMs: Long,
    actualAudioPositionMs: Long,
    audioOffsetMs: Long,
    playbackSpeedRatio: Float = 1.0f,
    softThresholdMs: Long = 80L,
    hardThresholdMs: Long = 350L
): DriftEvaluation {
    val target = computeMappedAudioPositionMs(
        videoPositionMs = masterVideoPositionMs,
        audioOffsetMs = audioOffsetMs,
        playbackSpeedRatio = playbackSpeedRatio
    )
    val driftMs = actualAudioPositionMs - target
    val absDrift = abs(driftMs)
    return when {
        absDrift >= hardThresholdMs -> DriftEvaluation(
            action = DriftCorrectionAction.HARD_SEEK,
            driftMs = driftMs,
            recommendedRate = 1.0f
        )
        absDrift >= softThresholdMs && driftMs < 0 -> DriftEvaluation(
            action = DriftCorrectionAction.MICRO_SPEED_UP,
            driftMs = driftMs,
            recommendedRate = 1.04f
        )
        absDrift >= softThresholdMs && driftMs > 0 -> DriftEvaluation(
            action = DriftCorrectionAction.MICRO_SLOW_DOWN,
            driftMs = driftMs,
            recommendedRate = 0.96f
        )
        else -> DriftEvaluation(
            action = DriftCorrectionAction.NONE,
            driftMs = driftMs,
            recommendedRate = 1.0f
        )
    }
}

/**
 * Coordinates master video (Source 1) and secondary external audio (Source 2) timeline locks.
 * Supports seek generation cancellation to prevent stale seek callbacks from fighting each other.
 */
class AudioSyncCoordinator(
    private val logListener: ((String) -> Unit)? = null
) {
    private var seekGeneration: Long = 0L
    private var videoReady: Boolean = false
    private var audioReady: Boolean = false
    private var lastHardSeekAtMs: Long = 0L
    private var pendingUserPlay: Boolean = false

    var offsetMs: Long = 0L
    var playbackSpeedRatio: Float = 1.0f
    var snapshot: AudioSyncSnapshot = AudioSyncSnapshot()
        private set

    fun beginSeek(requestedVideoMs: Long, resumeWhenReady: Boolean): Long {
        seekGeneration += 1L
        videoReady = false
        audioReady = false
        pendingUserPlay = resumeWhenReady
        val targetAudio = computeMappedAudioPositionMs(requestedVideoMs, offsetMs, playbackSpeedRatio = playbackSpeedRatio)
        snapshot = snapshot.copy(
            state = AudioSyncState.SYNCING,
            masterVideoPositionMs = requestedVideoMs.coerceAtLeast(0L),
            targetAudioPositionMs = targetAudio,
            appliedOffsetMs = offsetMs,
            activeSeekGeneration = seekGeneration,
            lastMessage = "Synchronizing audio to ${TimeFormatters.formatDurationMs(requestedVideoMs)}"
        )
        log("Seek gen=$seekGeneration video=${requestedVideoMs}ms targetAudio=${targetAudio}ms offset=${offsetMs}ms")
        return seekGeneration
    }

    fun isCurrentGeneration(gen: Long): Boolean = gen == seekGeneration

    fun markVideoReady(gen: Long, resolvedVideoMs: Long, videoDurationMs: Long): Long? {
        if (!isCurrentGeneration(gen)) return null
        videoReady = true
        val targetAudio = computeMappedAudioPositionMs(resolvedVideoMs, offsetMs, playbackSpeedRatio = playbackSpeedRatio)
        snapshot = snapshot.copy(
            masterVideoPositionMs = resolvedVideoMs,
            targetAudioPositionMs = targetAudio
        )
        log("Video ready gen=$gen resolved=${resolvedVideoMs}ms -> audioSeek=${targetAudio}ms (dur=$videoDurationMs)")
        return targetAudio
    }

    fun markAudioReady(gen: Long, actualAudioMs: Long, videoDurationMs: Long, audioDurationMs: Long): Boolean {
        if (!isCurrentGeneration(gen)) return false
        audioReady = true
        val (mismatch, diff) = detectDurationMismatch(videoDurationMs, audioDurationMs)
        val drift = actualAudioMs - snapshot.targetAudioPositionMs
        snapshot = snapshot.copy(
            state = if (videoReady) AudioSyncState.LOCKED else AudioSyncState.SYNCING,
            actualAudioPositionMs = actualAudioMs,
            driftMs = drift,
            durationMismatchDetected = mismatch,
            durationDiffMs = diff,
            lastMessage = if (videoReady) "Locked (drift ${drift}ms)" else "Waiting for video"
        )
        return videoReady && audioReady && pendingUserPlay
    }

    fun evaluateTick(
        videoPosMs: Long,
        audioPosMs: Long,
        videoDurationMs: Long,
        audioDurationMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        baseSpeed: Float = 1.0f
    ): DriftEvaluation {
        val eval = evaluateDriftCorrection(
            masterVideoPositionMs = videoPosMs,
            actualAudioPositionMs = audioPosMs,
            audioOffsetMs = offsetMs,
            playbackSpeedRatio = playbackSpeedRatio
        )
        val (mismatch, diff) = detectDurationMismatch(videoDurationMs, audioDurationMs)
        val cooldownActive = (nowMs - lastHardSeekAtMs) < 1_500L
        val finalAction = if (eval.action == DriftCorrectionAction.HARD_SEEK && cooldownActive) {
            DriftCorrectionAction.NONE
        } else {
            eval.action
        }
        if (finalAction == DriftCorrectionAction.HARD_SEEK) {
            lastHardSeekAtMs = nowMs
        }

        val state = when {
            finalAction == DriftCorrectionAction.HARD_SEEK -> AudioSyncState.DRIFTING
            abs(eval.driftMs) < 80L -> AudioSyncState.LOCKED
            else -> AudioSyncState.DRIFTING
        }

        snapshot = snapshot.copy(
            state = state,
            masterVideoPositionMs = videoPosMs,
            targetAudioPositionMs = computeMappedAudioPositionMs(videoPosMs, offsetMs, audioDurationMs, playbackSpeedRatio),
            actualAudioPositionMs = audioPosMs,
            driftMs = eval.driftMs,
            appliedOffsetMs = offsetMs,
            playbackRateAdjustment = baseSpeed * eval.recommendedRate,
            durationMismatchDetected = mismatch,
            durationDiffMs = diff
        )
        return eval.copy(action = finalAction, recommendedRate = baseSpeed * eval.recommendedRate)
    }

    fun reset() {
        seekGeneration += 1L
        videoReady = false
        audioReady = false
        pendingUserPlay = false
        offsetMs = 0L
        playbackSpeedRatio = 1.0f
        snapshot = AudioSyncSnapshot()
    }

    private fun log(message: String) {
        logListener?.invoke(LogRedactor.redactText("[AudioSync] $message"))
    }
}
