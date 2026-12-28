export interface SyncAnchorPoint {
  id: string;
  videoPositionMs: number;
  audioPositionMs: number;
  label?: string;
}

export interface AudioSyncConfig {
  offsetMs: number;
  anchors: SyncAnchorPoint[];
  updatedAtEpochMs: number;
}

export type AudioSyncStatus =
  | 'SINGLE_SOURCE'
  | 'INITIALIZING'
  | 'SYNCHRONIZED'
  | 'SOFT_CORRECTING'
  | 'HARD_RESYNCING'
  | 'BUFFERING_VIDEO'
  | 'BUFFERING_AUDIO'
  | 'OUT_OF_RANGE'
  | 'ERROR';

export type DriftCorrectionAction = 'none' | 'soft' | 'hard' | 'out_of_range';

export interface AudioSyncSnapshot {
  videoPositionMs: number;
  audioPositionMs: number;
  expectedAudioPositionMs: number;
  driftMs: number;
  offsetMs: number;
  appliedOffsetMs: number;
  seekGenerationId: number;
  bufferingState: 'none' | 'video' | 'audio' | 'both';
  correctionMethod: DriftCorrectionAction;
  playbackSpeed: number;
  appliedAudioSpeed: number;
  status: AudioSyncStatus;
  durationDiffMs: number;
  durationMismatchWarning: string | null;
  outOfRange: 'none' | 'before_start' | 'after_end';
  isExternalAudioActive: boolean;
  userPaused: boolean;
}

export const AUDIO_SYNC_CONSTANTS = {
  DEADZONE_MS: 80,
  SOFT_MAX_MS: 250,
  CHECK_INTERVAL_MS: 500,
  HARD_RESYNC_COOLDOWN_MS: 2_500,
  DURATION_MISMATCH_THRESHOLD_MS: 15_000,
  SEEK_DEBOUNCE_MS: 150,
  BUFFER_RECOVERY_TIMEOUT_MS: 10_000,
  MAX_SPEED_DELTA: 0.06,
  MIN_PLAYBACK_SPEED: 0.25,
  MAX_PLAYBACK_SPEED: 3.0,
  END_BOUNDARY_GUARD_MS: 50,
  MAX_OFFSET_MS: 600_000,
} as const;

export const MANUAL_OFFSET_STEPS_MS = [
  -10_000,
  -5_000,
  -1_000,
  -500,
  -100,
  100,
  500,
  1_000,
  5_000,
  10_000,
] as const;

export const DEFAULT_AUDIO_SYNC_CONFIG: AudioSyncConfig = {
  offsetMs: 0,
  anchors: [],
  updatedAtEpochMs: 0,
};

function sanitizeSourceSegment(raw?: string | null): string {
  if (!raw) return 'none';
  // Keep keys free of query tokens/secrets while staying stable for identical URLs/IDs.
  const trimmed = raw.trim();
  const withoutQuery = trimmed.replace(/[?#].*$/, '');
  return withoutQuery.slice(0, 120).replace(/[^a-zA-Z0-9._:-]/g, '_') || 'unknown';
}

export function buildAudioSyncKey(
  mediaId: string,
  seasonNumber?: number | null,
  episodeNumber?: number | null,
  videoSourceId?: string | null,
  audioSourceId?: string | null
): string {
  const s = seasonNumber != null ? `s${seasonNumber}` : 's0';
  const e = episodeNumber != null ? `e${episodeNumber}` : 'e0';
  return [
    sanitizeSourceSegment(mediaId),
    s,
    e,
    sanitizeSourceSegment(videoSourceId),
    sanitizeSourceSegment(audioSourceId),
  ].join('::');
}

export function clampOffsetMs(offsetMs: number): number {
  if (!Number.isFinite(offsetMs)) return 0;
  return Math.max(
    -AUDIO_SYNC_CONSTANTS.MAX_OFFSET_MS,
    Math.min(AUDIO_SYNC_CONSTANTS.MAX_OFFSET_MS, Math.round(offsetMs))
  );
}

export function clampPlaybackSpeed(speed: number): number {
  if (!Number.isFinite(speed)) return 1;
  return Math.max(
    AUDIO_SYNC_CONSTANTS.MIN_PLAYBACK_SPEED,
    Math.min(AUDIO_SYNC_CONSTANTS.MAX_PLAYBACK_SPEED, Number(speed.toFixed(3)))
  );
}

export interface MappedAudioResult {
  targetMs: number;
  rawTargetMs: number;
  appliedOffsetMs: number;
  clamped: boolean;
  outOfRange: 'none' | 'before_start' | 'after_end';
  activeAnchorId: string | null;
}

/**
 * Maps Source 1 (master video clock) position to Source 2 (external audio) position.
 * Uses the nearest preceding anchor point delta (for multi-cut editions) plus the
 * user's manual offsetMs. Never blindly scales by total duration.
 */
export function computeMappedAudioPositionMs(
  videoPositionMs: number,
  offsetMs: number,
  anchors: readonly SyncAnchorPoint[] = [],
  audioDurationMs?: number | null
): MappedAudioResult {
  const safeVideoMs = Math.max(0, Number.isFinite(videoPositionMs) ? videoPositionMs : 0);
  const safeOffsetMs = clampOffsetMs(offsetMs);

  let anchorDeltaMs = 0;
  let activeAnchorId: string | null = null;

  if (anchors.length > 0) {
    let bestAnchor: SyncAnchorPoint | null = null;
    for (const anchor of anchors) {
      if (
        !Number.isFinite(anchor.videoPositionMs) ||
        !Number.isFinite(anchor.audioPositionMs)
      ) {
        continue;
      }
      if (anchor.videoPositionMs <= safeVideoMs) {
        if (!bestAnchor || anchor.videoPositionMs > bestAnchor.videoPositionMs) {
          bestAnchor = anchor;
        }
      }
    }
    if (bestAnchor) {
      anchorDeltaMs = bestAnchor.audioPositionMs - bestAnchor.videoPositionMs;
      activeAnchorId = bestAnchor.id;
    }
  }

  const appliedOffsetMs = Math.round(anchorDeltaMs + safeOffsetMs);
  const rawTargetMs = Math.round(safeVideoMs + appliedOffsetMs);

  if (rawTargetMs < 0) {
    return {
      targetMs: 0,
      rawTargetMs,
      appliedOffsetMs,
      clamped: true,
      outOfRange: 'before_start',
      activeAnchorId,
    };
  }

  if (
    audioDurationMs != null &&
    Number.isFinite(audioDurationMs) &&
    audioDurationMs > 0
  ) {
    const maxAudioMs = Math.max(
      0,
      Math.round(audioDurationMs - AUDIO_SYNC_CONSTANTS.END_BOUNDARY_GUARD_MS)
    );
    if (rawTargetMs > maxAudioMs) {
      return {
        targetMs: maxAudioMs,
        rawTargetMs,
        appliedOffsetMs,
        clamped: true,
        outOfRange: 'after_end',
        activeAnchorId,
      };
    }
  }

  return {
    targetMs: rawTargetMs,
    rawTargetMs,
    appliedOffsetMs,
    clamped: false,
    outOfRange: 'none',
    activeAnchorId,
  };
}

export interface DurationMismatchResult {
  diffMs: number;
  absDiffMs: number;
  hasMismatch: boolean;
  warning: string | null;
}

export function detectDurationMismatch(
  videoDurationMs?: number | null,
  audioDurationMs?: number | null
): DurationMismatchResult {
  if (
    videoDurationMs == null ||
    audioDurationMs == null ||
    !Number.isFinite(videoDurationMs) ||
    !Number.isFinite(audioDurationMs) ||
    videoDurationMs <= 0 ||
    audioDurationMs <= 0
  ) {
    return { diffMs: 0, absDiffMs: 0, hasMismatch: false, warning: null };
  }

  const diffMs = Math.round(audioDurationMs - videoDurationMs);
  const absDiffMs = Math.abs(diffMs);
  if (absDiffMs < AUDIO_SYNC_CONSTANTS.DURATION_MISMATCH_THRESHOLD_MS) {
    return { diffMs, absDiffMs, hasMismatch: false, warning: null };
  }

  const diffSec = Math.round(absDiffMs / 1000);
  const direction = diffMs > 0 ? 'longer' : 'shorter';
  return {
    diffMs,
    absDiffMs,
    hasMismatch: true,
    warning: `External audio is ${diffSec}s ${direction} than video (possible different cut/edition). Use manual offset or anchor points — positions are not scaled automatically.`,
  };
}

export interface DriftEvaluationParams {
  videoPositionMs: number;
  audioPositionMs: number;
  offsetMs: number;
  anchors?: readonly SyncAnchorPoint[];
  userSpeed: number;
  nowMs: number;
  lastHardResyncAtMs: number;
  audioDurationMs?: number | null;
  isBuffering?: boolean;
  isSeeking?: boolean;
  isInitializing?: boolean;
}

export interface DriftEvaluationResult {
  action: DriftCorrectionAction;
  targetAudioMs: number;
  expectedAudioMs: number;
  appliedOffsetMs: number;
  driftMs: number;
  audioSpeed: number;
  status: AudioSyncStatus;
  outOfRange: 'none' | 'before_start' | 'after_end';
  shouldRecordCooldown: boolean;
}

/**
 * Evaluates drift between Source 2 actual audio position and Source 1 mapped position.
 * Positive drift => audio is ahead of expected (slow audio slightly or hard resync back).
 * Negative drift => audio is behind expected (speed audio slightly or hard resync forward).
 */
export function evaluateDriftCorrection(
  params: DriftEvaluationParams
): DriftEvaluationResult {
  const baseSpeed = clampPlaybackSpeed(params.userSpeed);
  const mapped = computeMappedAudioPositionMs(
    params.videoPositionMs,
    params.offsetMs,
    params.anchors ?? [],
    params.audioDurationMs
  );

  const safeAudioMs = Math.max(0, Number.isFinite(params.audioPositionMs) ? params.audioPositionMs : 0);
  const driftMs = Math.round(safeAudioMs - mapped.targetMs);
  const absDriftMs = Math.abs(driftMs);

  if (params.isInitializing) {
    return {
      action: 'none',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.targetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed: baseSpeed,
      status: 'INITIALIZING',
      outOfRange: mapped.outOfRange,
      shouldRecordCooldown: false,
    };
  }

  if (params.isBuffering) {
    return {
      action: 'none',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.targetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed: baseSpeed,
      status: 'BUFFERING_AUDIO',
      outOfRange: mapped.outOfRange,
      shouldRecordCooldown: false,
    };
  }

  if (params.isSeeking) {
    return {
      action: 'none',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.targetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed: baseSpeed,
      status: 'HARD_RESYNCING',
      outOfRange: mapped.outOfRange,
      shouldRecordCooldown: false,
    };
  }

  if (mapped.outOfRange !== 'none') {
    return {
      action: 'out_of_range',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.rawTargetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed: baseSpeed,
      status: 'OUT_OF_RANGE',
      outOfRange: mapped.outOfRange,
      shouldRecordCooldown: false,
    };
  }

  if (absDriftMs <= AUDIO_SYNC_CONSTANTS.DEADZONE_MS) {
    return {
      action: 'none',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.targetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed: baseSpeed,
      status: 'SYNCHRONIZED',
      outOfRange: 'none',
      shouldRecordCooldown: false,
    };
  }

  if (absDriftMs <= AUDIO_SYNC_CONSTANTS.SOFT_MAX_MS) {
    // Proportional micro-adjustment clamped within ±MAX_SPEED_DELTA of user's base speed
    const normalized = absDriftMs / AUDIO_SYNC_CONSTANTS.SOFT_MAX_MS;
    const magnitude = Math.max(0.015, Math.min(AUDIO_SYNC_CONSTANTS.MAX_SPEED_DELTA, normalized * AUDIO_SYNC_CONSTANTS.MAX_SPEED_DELTA));
    const delta = driftMs > 0 ? -magnitude : magnitude;
    const audioSpeed = clampPlaybackSpeed(baseSpeed + delta);
    return {
      action: 'soft',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.targetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed,
      status: 'SOFT_CORRECTING',
      outOfRange: 'none',
      shouldRecordCooldown: false,
    };
  }

  const cooldownElapsed = params.nowMs - params.lastHardResyncAtMs >= AUDIO_SYNC_CONSTANTS.HARD_RESYNC_COOLDOWN_MS;
  if (cooldownElapsed) {
    return {
      action: 'hard',
      targetAudioMs: mapped.targetMs,
      expectedAudioMs: mapped.targetMs,
      appliedOffsetMs: mapped.appliedOffsetMs,
      driftMs,
      audioSpeed: baseSpeed,
      status: 'HARD_RESYNCING',
      outOfRange: 'none',
      shouldRecordCooldown: true,
    };
  }

  // Within hard-resync cooldown: apply gentle soft correction instead of stuttering seek
  const fallbackDelta = driftMs > 0 ? -AUDIO_SYNC_CONSTANTS.MAX_SPEED_DELTA : AUDIO_SYNC_CONSTANTS.MAX_SPEED_DELTA;
  return {
    action: 'soft',
    targetAudioMs: mapped.targetMs,
    expectedAudioMs: mapped.targetMs,
    appliedOffsetMs: mapped.appliedOffsetMs,
    driftMs,
    audioSpeed: clampPlaybackSpeed(baseSpeed + fallbackDelta),
    status: 'SOFT_CORRECTING',
    outOfRange: 'none',
    shouldRecordCooldown: false,
  };
}

export function formatAudioOffsetLabel(offsetMs: number): string {
  const rounded = Math.round(offsetMs);
  if (rounded === 0) return '0 ms (In Sync)';
  if (rounded > 0) return `+${rounded} ms (Audio Advanced)`;
  return `${rounded} ms (Audio Delayed)`;
}

export function formatCompactOffsetStep(stepMs: number): string {
  const abs = Math.abs(stepMs);
  const sign = stepMs > 0 ? '+' : '-';
  if (abs >= 1000 && abs % 1000 === 0) {
    return `${sign}${abs / 1000}s`;
  }
  return `${sign}${abs}ms`;
}

/**
 * Redacted debug log formatter. Contains only numeric timeline metadata and status —
 * never private stream URLs, headers, API keys, or auth tokens.
 */
export function formatAudioSyncDebugLog(snapshot: AudioSyncSnapshot): string {
  return `[AudioSync] Video: ${Math.round(snapshot.videoPositionMs)}ms Audio: ${Math.round(
    snapshot.audioPositionMs
  )}ms Offset: ${Math.round(snapshot.offsetMs)}ms Drift: ${Math.round(
    snapshot.driftMs
  )}ms Status: ${snapshot.status}`;
}

export interface AudioSyncAdapter {
  getVideoPositionMs: () => number;
  getAudioPositionMs: () => number;
  getVideoDurationMs: () => number | null;
  getAudioDurationMs: () => number | null;
  isVideoReady: () => boolean;
  isAudioReady: () => boolean;
  isExternalAudioActive: () => boolean;
  pauseVideo: () => void;
  pauseAudio: () => void;
  playVideo: () => Promise<void> | void;
  playAudio: () => Promise<void> | void;
  seekVideo: (positionMs: number) => void;
  seekAudio: (positionMs: number) => void;
  setVideoRate: (rate: number) => void;
  setAudioRate: (rate: number) => void;
  onSnapshot?: (snapshot: AudioSyncSnapshot) => void;
  onDebugLog?: (message: string) => void;
}

export interface AudioSyncCoordinatorOptions {
  now?: () => number;
  scheduleInterval?: (cb: () => void, ms: number) => unknown;
  clearInterval?: (handle: unknown) => void;
  scheduleTimeout?: (cb: () => void, ms: number) => unknown;
  clearTimeout?: (handle: unknown) => void;
  debugEnabled?: boolean;
}

/**
 * Stateful coordinator keeping Source 1 (master video) and Source 2 (external audio)
 * synchronized across seeks, scrubbing, buffering, speed changes, and playback drift.
 */
export class AudioSyncCoordinator {
  private readonly adapter: AudioSyncAdapter;
  private readonly now: () => number;
  private readonly scheduleIntervalFn: (cb: () => void, ms: number) => unknown;
  private readonly clearIntervalFn: (handle: unknown) => void;
  private readonly scheduleTimeoutFn: (cb: () => void, ms: number) => unknown;
  private readonly clearTimeoutFn: (handle: unknown) => void;
  private readonly debugEnabled: boolean;

  private offsetMs = 0;
  private anchors: SyncAnchorPoint[] = [];
  private userSpeed = 1;
  private appliedAudioSpeed = 1;
  private userPaused = false;
  private isInitializing = false;
  private isSeeking = false;
  private isInternalSync = false;
  private videoBuffering = false;
  private audioBuffering = false;
  private seekGenerationId = 0;
  private pendingResumeAfterSeek = false;
  private lastHardResyncAtMs = 0;
  private lastCorrectionMethod: DriftCorrectionAction = 'none';
  private lastStatus: AudioSyncStatus = 'SINGLE_SOURCE';
  private hasError = false;
  private disposed = false;

  private tickHandle: unknown = null;
  private seekDebounceHandle: unknown = null;
  private seekReadyTimeoutHandle: unknown = null;
  private bufferRecoveryHandle: unknown = null;

  constructor(adapter: AudioSyncAdapter, options: AudioSyncCoordinatorOptions = {}) {
    this.adapter = adapter;
    this.now = options.now ?? (() => Date.now());
    this.scheduleIntervalFn = options.scheduleInterval ?? ((cb, ms) => setInterval(cb, ms));
    this.clearIntervalFn = options.clearInterval ?? ((h) => clearInterval(h as ReturnType<typeof setInterval>));
    this.scheduleTimeoutFn = options.scheduleTimeout ?? ((cb, ms) => setTimeout(cb, ms));
    this.clearTimeoutFn = options.clearTimeout ?? ((h) => clearTimeout(h as ReturnType<typeof setTimeout>));
    this.debugEnabled = options.debugEnabled ?? false;
  }

  public start(): void {
    if (this.disposed || this.tickHandle != null) return;
    this.tickHandle = this.scheduleIntervalFn(() => {
      this.runDriftCheck();
    }, AUDIO_SYNC_CONSTANTS.CHECK_INTERVAL_MS);
  }

  public stop(): void {
    if (this.tickHandle != null) {
      this.clearIntervalFn(this.tickHandle);
      this.tickHandle = null;
    }
    this.clearSeekTimers();
    this.clearBufferRecoveryTimer();
  }

  public dispose(): void {
    this.disposed = true;
    this.stop();
  }

  public isPerformingInternalSync(): boolean {
    return this.isInternalSync;
  }

  public getSeekGenerationId(): number {
    return this.seekGenerationId;
  }

  public isUserPaused(): boolean {
    return this.userPaused;
  }

  public setUserPaused(paused: boolean): void {
    if (this.isInternalSync) return;
    this.userPaused = paused;
    this.emitSnapshot();
  }

  public setInitializing(initializing: boolean): void {
    this.isInitializing = initializing;
    if (initializing) {
      this.hasError = false;
      this.lastStatus = this.adapter.isExternalAudioActive() ? 'INITIALIZING' : 'SINGLE_SOURCE';
    } else if (!this.adapter.isExternalAudioActive()) {
      this.lastStatus = 'SINGLE_SOURCE';
    }
    this.emitSnapshot();
  }

  public setError(hasError: boolean): void {
    this.hasError = hasError;
    if (hasError) {
      this.lastStatus = 'ERROR';
    }
    this.emitSnapshot();
  }

  public setConfig(offsetMs: number, anchors: readonly SyncAnchorPoint[]): void {
    this.offsetMs = clampOffsetMs(offsetMs);
    this.anchors = [...anchors];
    if (this.adapter.isExternalAudioActive() && !this.isInitializing && !this.hasError) {
      this.resyncAudioImmediately(false);
    } else {
      this.emitSnapshot();
    }
  }

  public setPlaybackSpeed(speed: number): void {
    this.userSpeed = clampPlaybackSpeed(speed);
    this.appliedAudioSpeed = this.userSpeed;
    this.runWithInternalGuard(() => {
      this.adapter.setVideoRate(this.userSpeed);
      if (this.adapter.isExternalAudioActive()) {
        this.adapter.setAudioRate(this.userSpeed);
      }
    });
    this.emitSnapshot();
  }

  public requestDebouncedSeek(targetVideoPositionMs: number, delayMs = AUDIO_SYNC_CONSTANTS.SEEK_DEBOUNCE_MS): number {
    const generationId = ++this.seekGenerationId;
    if (this.seekDebounceHandle != null) {
      this.clearTimeoutFn(this.seekDebounceHandle);
      this.seekDebounceHandle = null;
    }

    const clampedTargetMs = Math.max(0, Math.round(targetVideoPositionMs));
    this.seekDebounceHandle = this.scheduleTimeoutFn(() => {
      this.seekDebounceHandle = null;
      if (this.disposed || generationId !== this.seekGenerationId) return;
      this.executeCoordinatedSeek(clampedTargetMs, generationId);
    }, delayMs);

    return generationId;
  }

  public requestImmediateSeek(targetVideoPositionMs: number): number {
    if (this.seekDebounceHandle != null) {
      this.clearTimeoutFn(this.seekDebounceHandle);
      this.seekDebounceHandle = null;
    }
    const generationId = ++this.seekGenerationId;
    this.executeCoordinatedSeek(Math.max(0, Math.round(targetVideoPositionMs)), generationId);
    return generationId;
  }

  public notifyVideoSeeked(): void {
    if (this.isInternalSync || !this.adapter.isExternalAudioActive()) return;
    if (this.isSeeking) {
      this.completeSeekIfReady(this.seekGenerationId);
      return;
    }
    // External/native seek on video element — sync Source 2 cleanly using a new generation
    const videoMs = this.adapter.getVideoPositionMs();
    this.requestImmediateSeek(videoMs);
  }

  public notifyAudioReady(): void {
    if (this.isSeeking) {
      this.completeSeekIfReady(this.seekGenerationId);
    }
    this.onAudioBufferingChange(false);
  }

  public notifyVideoReady(): void {
    if (this.isSeeking) {
      this.completeSeekIfReady(this.seekGenerationId);
    }
    this.onVideoBufferingChange(false);
  }

  public onVideoBufferingChange(isBuffering: boolean): void {
    if (!this.adapter.isExternalAudioActive()) {
      this.videoBuffering = isBuffering;
      this.emitSnapshot();
      return;
    }
    if (this.videoBuffering === isBuffering) return;
    this.videoBuffering = isBuffering;

    if (isBuffering) {
      this.runWithInternalGuard(() => {
        this.adapter.pauseAudio();
      });
      this.lastStatus = 'BUFFERING_VIDEO';
      this.startBufferRecoveryTimer();
      this.emitSnapshot();
    } else {
      this.tryResumeAfterBuffering();
    }
  }

  public onAudioBufferingChange(isBuffering: boolean): void {
    if (!this.adapter.isExternalAudioActive()) {
      this.audioBuffering = false;
      return;
    }
    if (this.audioBuffering === isBuffering) return;
    this.audioBuffering = isBuffering;

    if (isBuffering) {
      this.runWithInternalGuard(() => {
        this.adapter.pauseVideo();
      });
      this.lastStatus = 'BUFFERING_AUDIO';
      this.startBufferRecoveryTimer();
      this.emitSnapshot();
    } else {
      this.tryResumeAfterBuffering();
    }
  }

  public playBoth(): void {
    this.userPaused = false;
    this.runWithInternalGuard(() => {
      if (this.adapter.isExternalAudioActive()) {
        const videoMs = this.adapter.getVideoPositionMs();
        const mapped = computeMappedAudioPositionMs(
          videoMs,
          this.offsetMs,
          this.anchors,
          this.adapter.getAudioDurationMs()
        );
        if (mapped.outOfRange === 'none') {
          this.adapter.seekAudio(mapped.targetMs);
        }
        this.adapter.setVideoRate(this.userSpeed);
        this.adapter.setAudioRate(this.userSpeed);
        this.appliedAudioSpeed = this.userSpeed;
        void this.adapter.playVideo();
        if (mapped.outOfRange === 'none') {
          void this.adapter.playAudio();
        }
      } else {
        this.adapter.setVideoRate(this.userSpeed);
        void this.adapter.playVideo();
      }
    });
    this.emitSnapshot();
  }

  public pauseBoth(): void {
    this.userPaused = true;
    this.runWithInternalGuard(() => {
      this.adapter.pauseVideo();
      if (this.adapter.isExternalAudioActive()) {
        this.adapter.pauseAudio();
      }
    });
    this.emitSnapshot();
  }

  public resyncAudioImmediately(forceHard = true): void {
    if (!this.adapter.isExternalAudioActive()) return;
    const videoMs = this.adapter.getVideoPositionMs();
    const mapped = computeMappedAudioPositionMs(
      videoMs,
      this.offsetMs,
      this.anchors,
      this.adapter.getAudioDurationMs()
    );

    if (mapped.outOfRange !== 'none') {
      this.lastStatus = 'OUT_OF_RANGE';
      this.lastCorrectionMethod = 'out_of_range';
      this.runWithInternalGuard(() => {
        this.adapter.pauseAudio();
      });
      this.emitSnapshot();
      return;
    }

    this.runWithInternalGuard(() => {
      this.adapter.seekAudio(mapped.targetMs);
      this.adapter.setAudioRate(this.userSpeed);
      this.appliedAudioSpeed = this.userSpeed;
      if (!this.userPaused && !this.videoBuffering && !this.audioBuffering) {
        void this.adapter.playAudio();
      }
    });

    if (forceHard) {
      this.lastHardResyncAtMs = this.now();
    }
    this.lastCorrectionMethod = 'hard';
    this.lastStatus = 'SYNCHRONIZED';
    this.emitSnapshot();
  }

  public runDriftCheck(): DriftEvaluationResult | null {
    if (this.disposed) return null;
    if (!this.adapter.isExternalAudioActive()) {
      this.lastStatus = 'SINGLE_SOURCE';
      this.lastCorrectionMethod = 'none';
      return null;
    }
    if (this.hasError) {
      this.lastStatus = 'ERROR';
      this.emitSnapshot();
      return null;
    }

    const result = evaluateDriftCorrection({
      videoPositionMs: this.adapter.getVideoPositionMs(),
      audioPositionMs: this.adapter.getAudioPositionMs(),
      offsetMs: this.offsetMs,
      anchors: this.anchors,
      userSpeed: this.userSpeed,
      nowMs: this.now(),
      lastHardResyncAtMs: this.lastHardResyncAtMs,
      audioDurationMs: this.adapter.getAudioDurationMs(),
      isBuffering: this.videoBuffering || this.audioBuffering,
      isSeeking: this.isSeeking,
      isInitializing: this.isInitializing,
    });

    this.lastCorrectionMethod = result.action;
    this.lastStatus = this.videoBuffering
      ? 'BUFFERING_VIDEO'
      : this.audioBuffering
      ? 'BUFFERING_AUDIO'
      : result.status;

    // Do not adjust rates or hard-seek while user has manually paused playback.
    if (!this.userPaused && !this.videoBuffering && !this.audioBuffering && !this.isSeeking && !this.isInitializing) {
      if (result.action === 'soft') {
        if (Math.abs(this.appliedAudioSpeed - result.audioSpeed) > 0.001) {
          this.appliedAudioSpeed = result.audioSpeed;
          this.runWithInternalGuard(() => {
            this.adapter.setAudioRate(result.audioSpeed);
          });
        }
      } else if (result.action === 'none') {
        if (Math.abs(this.appliedAudioSpeed - this.userSpeed) > 0.001) {
          this.appliedAudioSpeed = this.userSpeed;
          this.runWithInternalGuard(() => {
            this.adapter.setAudioRate(this.userSpeed);
          });
        }
      } else if (result.action === 'hard') {
        if (result.shouldRecordCooldown) {
          this.lastHardResyncAtMs = this.now();
        }
        this.appliedAudioSpeed = this.userSpeed;
        this.runWithInternalGuard(() => {
          this.adapter.setAudioRate(this.userSpeed);
          this.adapter.seekAudio(result.targetAudioMs);
        });
      } else if (result.action === 'out_of_range') {
        this.appliedAudioSpeed = this.userSpeed;
        this.runWithInternalGuard(() => {
          this.adapter.pauseAudio();
          this.adapter.setAudioRate(this.userSpeed);
        });
      }
    }

    this.emitSnapshot(result.driftMs, result.expectedAudioMs, result.appliedOffsetMs, result.outOfRange);
    return result;
  }

  public getSnapshot(): AudioSyncSnapshot {
    const isExt = this.adapter.isExternalAudioActive();
    const videoMs = Math.max(0, Math.round(this.adapter.getVideoPositionMs()));
    const audioMs = isExt ? Math.max(0, Math.round(this.adapter.getAudioPositionMs())) : videoMs;
    const videoDur = this.adapter.getVideoDurationMs();
    const audioDur = isExt ? this.adapter.getAudioDurationMs() : null;
    const mismatch = detectDurationMismatch(videoDur, audioDur);
    const mapped = computeMappedAudioPositionMs(videoMs, this.offsetMs, this.anchors, audioDur);
    const driftMs = isExt ? Math.round(audioMs - mapped.targetMs) : 0;

    const bufferingState =
      this.videoBuffering && this.audioBuffering
        ? 'both'
        : this.videoBuffering
        ? 'video'
        : this.audioBuffering
        ? 'audio'
        : 'none';

    return {
      videoPositionMs: videoMs,
      audioPositionMs: audioMs,
      expectedAudioPositionMs: isExt ? mapped.targetMs : videoMs,
      driftMs,
      offsetMs: this.offsetMs,
      appliedOffsetMs: isExt ? mapped.appliedOffsetMs : 0,
      seekGenerationId: this.seekGenerationId,
      bufferingState,
      correctionMethod: isExt ? this.lastCorrectionMethod : 'none',
      playbackSpeed: this.userSpeed,
      appliedAudioSpeed: isExt ? this.appliedAudioSpeed : this.userSpeed,
      status: isExt ? this.lastStatus : 'SINGLE_SOURCE',
      durationDiffMs: mismatch.diffMs,
      durationMismatchWarning: isExt ? mismatch.warning : null,
      outOfRange: isExt ? mapped.outOfRange : 'none',
      isExternalAudioActive: isExt,
      userPaused: this.userPaused,
    };
  }

  private executeCoordinatedSeek(targetVideoPositionMs: number, generationId: number): void {
    if (this.disposed || generationId !== this.seekGenerationId) return;

    if (!this.adapter.isExternalAudioActive()) {
      this.runWithInternalGuard(() => {
        this.adapter.seekVideo(targetVideoPositionMs);
      });
      this.emitSnapshot();
      return;
    }

    this.pendingResumeAfterSeek = !this.userPaused;
    this.isSeeking = true;
    this.lastStatus = 'HARD_RESYNCING';
    this.lastCorrectionMethod = 'hard';
    this.clearSeekReadyTimeout();

    this.runWithInternalGuard(() => {
      // 1. Pause both sources to avoid playing stale buffered audio
      this.adapter.pauseVideo();
      this.adapter.pauseAudio();
      // 2. Seek master clock (Source 1)
      this.adapter.seekVideo(targetVideoPositionMs);
      // 3. Read actual resolved video position (handles browser rounding/keyframe clamp)
      const resolvedVideoMs = this.adapter.getVideoPositionMs();
      const effectiveVideoMs =
        Math.abs(resolvedVideoMs - targetVideoPositionMs) < 100
          ? resolvedVideoMs
          : targetVideoPositionMs;
      // 4. Map and seek Source 2 audio
      const mapped = computeMappedAudioPositionMs(
        effectiveVideoMs,
        this.offsetMs,
        this.anchors,
        this.adapter.getAudioDurationMs()
      );
      this.adapter.setAudioRate(this.userSpeed);
      this.appliedAudioSpeed = this.userSpeed;
      if (mapped.outOfRange === 'none') {
        this.adapter.seekAudio(mapped.targetMs);
      }
    });

    this.lastHardResyncAtMs = this.now();
    this.emitSnapshot();

    if (this.adapter.isVideoReady() && this.adapter.isAudioReady()) {
      this.completeSeekIfReady(generationId);
      return;
    }

    // Timeout guard so playback does not hang forever waiting on a slow readiness event
    this.seekReadyTimeoutHandle = this.scheduleTimeoutFn(() => {
      this.seekReadyTimeoutHandle = null;
      if (this.disposed || generationId !== this.seekGenerationId) return;
      this.finishSeek(generationId);
    }, 2_500);
  }

  private completeSeekIfReady(generationId: number): void {
    if (this.disposed || !this.isSeeking || generationId !== this.seekGenerationId) return;
    if (!this.adapter.isVideoReady() || !this.adapter.isAudioReady()) return;
    this.finishSeek(generationId);
  }

  private finishSeek(generationId: number): void {
    if (this.disposed || !this.isSeeking || generationId !== this.seekGenerationId) return;
    this.clearSeekReadyTimeout();
    this.isSeeking = false;

    const mapped = computeMappedAudioPositionMs(
      this.adapter.getVideoPositionMs(),
      this.offsetMs,
      this.anchors,
      this.adapter.getAudioDurationMs()
    );

    this.lastStatus = mapped.outOfRange === 'none' ? 'SYNCHRONIZED' : 'OUT_OF_RANGE';
    this.runWithInternalGuard(() => {
      this.adapter.setVideoRate(this.userSpeed);
      this.adapter.setAudioRate(this.userSpeed);
      this.appliedAudioSpeed = this.userSpeed;
      if (this.pendingResumeAfterSeek && !this.userPaused && !this.videoBuffering && !this.audioBuffering) {
        void this.adapter.playVideo();
        if (mapped.outOfRange === 'none') {
          void this.adapter.playAudio();
        }
      }
    });
    this.emitSnapshot();
  }

  private tryResumeAfterBuffering(): void {
    if (this.videoBuffering || this.audioBuffering) {
      this.lastStatus = this.videoBuffering ? 'BUFFERING_VIDEO' : 'BUFFERING_AUDIO';
      this.emitSnapshot();
      return;
    }
    this.clearBufferRecoveryTimer();

    if (!this.adapter.isExternalAudioActive()) return;

    const mapped = computeMappedAudioPositionMs(
      this.adapter.getVideoPositionMs(),
      this.offsetMs,
      this.anchors,
      this.adapter.getAudioDurationMs()
    );

    this.runWithInternalGuard(() => {
      if (mapped.outOfRange === 'none') {
        const audioMs = this.adapter.getAudioPositionMs();
        if (Math.abs(audioMs - mapped.targetMs) > AUDIO_SYNC_CONSTANTS.DEADZONE_MS) {
          this.adapter.seekAudio(mapped.targetMs);
        }
      }
      this.adapter.setVideoRate(this.userSpeed);
      this.adapter.setAudioRate(this.userSpeed);
      this.appliedAudioSpeed = this.userSpeed;
      if (!this.userPaused && !this.isSeeking) {
        void this.adapter.playVideo();
        if (mapped.outOfRange === 'none') {
          void this.adapter.playAudio();
        }
      }
    });

    this.lastStatus = mapped.outOfRange === 'none' ? 'SYNCHRONIZED' : 'OUT_OF_RANGE';
    this.emitSnapshot();
  }

  private startBufferRecoveryTimer(): void {
    this.clearBufferRecoveryTimer();
    this.bufferRecoveryHandle = this.scheduleTimeoutFn(() => {
      this.bufferRecoveryHandle = null;
      if (this.disposed || !this.adapter.isExternalAudioActive()) return;
      if (this.videoBuffering || this.audioBuffering) {
        // Recovery attempt: re-align audio position and let ready source proceed if user didn't pause
        if (this.adapter.isVideoReady()) this.videoBuffering = false;
        if (this.adapter.isAudioReady()) this.audioBuffering = false;
        this.tryResumeAfterBuffering();
      }
    }, AUDIO_SYNC_CONSTANTS.BUFFER_RECOVERY_TIMEOUT_MS);
  }

  private clearSeekReadyTimeout(): void {
    if (this.seekReadyTimeoutHandle != null) {
      this.clearTimeoutFn(this.seekReadyTimeoutHandle);
      this.seekReadyTimeoutHandle = null;
    }
  }

  private clearSeekTimers(): void {
    if (this.seekDebounceHandle != null) {
      this.clearTimeoutFn(this.seekDebounceHandle);
      this.seekDebounceHandle = null;
    }
    this.clearSeekReadyTimeout();
  }

  private clearBufferRecoveryTimer(): void {
    if (this.bufferRecoveryHandle != null) {
      this.clearTimeoutFn(this.bufferRecoveryHandle);
      this.bufferRecoveryHandle = null;
    }
  }

  private runWithInternalGuard(fn: () => void): void {
    const prev = this.isInternalSync;
    this.isInternalSync = true;
    try {
      fn();
    } finally {
      this.isInternalSync = prev;
    }
  }

  private emitSnapshot(
    overrideDriftMs?: number,
    overrideExpectedMs?: number,
    overrideAppliedOffsetMs?: number,
    overrideOutOfRange?: 'none' | 'before_start' | 'after_end'
  ): void {
    const base = this.getSnapshot();
    const snapshot: AudioSyncSnapshot = {
      ...base,
      driftMs: overrideDriftMs ?? base.driftMs,
      expectedAudioPositionMs: overrideExpectedMs ?? base.expectedAudioPositionMs,
      appliedOffsetMs: overrideAppliedOffsetMs ?? base.appliedOffsetMs,
      outOfRange: overrideOutOfRange ?? base.outOfRange,
    };
    this.adapter.onSnapshot?.(snapshot);
    if (this.debugEnabled && snapshot.isExternalAudioActive) {
      this.adapter.onDebugLog?.(formatAudioSyncDebugLog(snapshot));
    }
  }
}
