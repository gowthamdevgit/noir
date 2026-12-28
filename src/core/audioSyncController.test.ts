import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AUDIO_SYNC_CONSTANTS,
  AudioSyncCoordinator,
  AudioSyncSnapshot,
  buildAudioSyncKey,
  computeMappedAudioPositionMs,
  detectDurationMismatch,
  evaluateDriftCorrection,
  formatAudioOffsetLabel,
  formatAudioSyncDebugLog,
  formatCompactOffsetStep,
} from './audioSyncController';

test('computeMappedAudioPositionMs applies fixed offset and clamps boundaries', () => {
  const positive = computeMappedAudioPositionMs(2_120_000, 2_000);
  assert.equal(positive.targetMs, 2_122_000);
  assert.equal(positive.clamped, false);
  assert.equal(positive.outOfRange, 'none');

  const negativeClamped = computeMappedAudioPositionMs(1_000, -5_000);
  assert.equal(negativeClamped.targetMs, 0);
  assert.equal(negativeClamped.clamped, true);
  assert.equal(negativeClamped.outOfRange, 'before_start');

  const endClamped = computeMappedAudioPositionMs(99_000, 5_000, [], 100_000);
  assert.equal(endClamped.targetMs, 100_000 - AUDIO_SYNC_CONSTANTS.END_BOUNDARY_GUARD_MS);
  assert.equal(endClamped.clamped, true);
  assert.equal(endClamped.outOfRange, 'after_end');
});

test('computeMappedAudioPositionMs uses nearest preceding anchor without scaling duration', () => {
  const anchors = [
    { id: 'a1', videoPositionMs: 60_000, audioPositionMs: 62_000, label: 'After studio logo' },
    { id: 'a2', videoPositionMs: 600_000, audioPositionMs: 598_500, label: 'After extended scene' },
  ];

  // Before first anchor: only manual offset applies
  const before = computeMappedAudioPositionMs(30_000, 500, anchors, 900_000);
  assert.equal(before.targetMs, 30_500);
  assert.equal(before.activeAnchorId, null);

  // After first anchor: delta +2000ms + manual offset +500ms = +2500ms
  const mid = computeMappedAudioPositionMs(120_000, 500, anchors, 900_000);
  assert.equal(mid.targetMs, 122_500);
  assert.equal(mid.activeAnchorId, 'a1');

  // After second anchor: delta -1500ms + manual offset +500ms = -1000ms
  const late = computeMappedAudioPositionMs(700_000, 500, anchors, 900_000);
  assert.equal(late.targetMs, 699_000);
  assert.equal(late.activeAnchorId, 'a2');
});

test('evaluateDriftCorrection handles deadzone, soft rate correction, hard resync, and cooldown', () => {
  // Deadzone (< 80ms): no correction, restores user speed
  const ok = evaluateDriftCorrection({
    videoPositionMs: 10_000,
    audioPositionMs: 10_050,
    offsetMs: 0,
    userSpeed: 1.5,
    nowMs: 10_000,
    lastHardResyncAtMs: 0,
  });
  assert.equal(ok.action, 'none');
  assert.equal(ok.audioSpeed, 1.5);
  assert.equal(ok.status, 'SYNCHRONIZED');

  // Soft correction ahead (+150ms): slows audio slightly relative to userSpeed
  const softAhead = evaluateDriftCorrection({
    videoPositionMs: 10_000,
    audioPositionMs: 10_150,
    offsetMs: 0,
    userSpeed: 1.25,
    nowMs: 10_000,
    lastHardResyncAtMs: 0,
  });
  assert.equal(softAhead.action, 'soft');
  assert.ok(softAhead.audioSpeed < 1.25);
  assert.ok(softAhead.audioSpeed >= 1.25 - AUDIO_SYNC_CONSTANTS.MAX_SPEED_DELTA);
  assert.equal(softAhead.status, 'SOFT_CORRECTING');

  // Soft correction behind (-180ms): speeds audio slightly relative to userSpeed
  const softBehind = evaluateDriftCorrection({
    videoPositionMs: 10_000,
    audioPositionMs: 9_820,
    offsetMs: 0,
    userSpeed: 1.0,
    nowMs: 10_000,
    lastHardResyncAtMs: 0,
  });
  assert.equal(softBehind.action, 'soft');
  assert.ok(softBehind.audioSpeed > 1.0);
  assert.ok(softBehind.audioSpeed <= 1.0 + AUDIO_SYNC_CONSTANTS.MAX_SPEED_DELTA);

  // Hard resync (> 250ms) when cooldown elapsed
  const hard = evaluateDriftCorrection({
    videoPositionMs: 10_000,
    audioPositionMs: 10_600,
    offsetMs: 0,
    userSpeed: 1.0,
    nowMs: 10_000,
    lastHardResyncAtMs: 5_000,
  });
  assert.equal(hard.action, 'hard');
  assert.equal(hard.targetAudioMs, 10_000);
  assert.equal(hard.shouldRecordCooldown, true);

  // Hard resync suppressed inside cooldown -> falls back to gentle soft adjustment
  const cooled = evaluateDriftCorrection({
    videoPositionMs: 10_000,
    audioPositionMs: 10_600,
    offsetMs: 0,
    userSpeed: 1.0,
    nowMs: 10_000,
    lastHardResyncAtMs: 9_000,
  });
  assert.equal(cooled.action, 'soft');
  assert.equal(cooled.shouldRecordCooldown, false);

  // Skips correction during buffering/seeking/init
  const buffering = evaluateDriftCorrection({
    videoPositionMs: 10_000,
    audioPositionMs: 12_000,
    offsetMs: 0,
    userSpeed: 1.0,
    nowMs: 10_000,
    lastHardResyncAtMs: 0,
    isBuffering: true,
  });
  assert.equal(buffering.action, 'none');
  assert.equal(buffering.status, 'BUFFERING_AUDIO');
});

test('detectDurationMismatch warns above 15s threshold without altering mapping', () => {
  const close = detectDurationMismatch(7_200_000, 7_208_000);
  assert.equal(close.hasMismatch, false);
  assert.equal(close.warning, null);

  const mismatched = detectDurationMismatch(7_200_000, 7_320_000);
  assert.equal(mismatched.hasMismatch, true);
  assert.equal(mismatched.diffMs, 120_000);
  assert.match(mismatched.warning ?? '', /120s longer/);
});

test('buildAudioSyncKey isolates movie, episode, and source combinations without query secrets', () => {
  const keyA = buildAudioSyncKey('tt123', 1, 1, 'https://a.example/v1.m3u8?token=secret', 'https://b.example/a1.m3u8?sig=xyz');
  const keyB = buildAudioSyncKey('tt123', 1, 2, 'https://a.example/v1.m3u8?token=secret', 'https://b.example/a1.m3u8?sig=xyz');
  const keyC = buildAudioSyncKey('tt123', 1, 1, 'https://a.example/v2.m3u8', 'https://b.example/a1.m3u8');

  assert.notEqual(keyA, keyB);
  assert.notEqual(keyA, keyC);
  assert.ok(!keyA.includes('secret'));
  assert.ok(!keyA.includes('xyz'));
});

test('formatAudioOffsetLabel, formatCompactOffsetStep, and formatAudioSyncDebugLog format cleanly', () => {
  assert.equal(formatAudioOffsetLabel(0), '0 ms (In Sync)');
  assert.equal(formatAudioOffsetLabel(2_000), '+2000 ms (Audio Advanced)');
  assert.equal(formatAudioOffsetLabel(-500), '-500 ms (Audio Delayed)');
  assert.equal(formatCompactOffsetStep(-10_000), '-10s');
  assert.equal(formatCompactOffsetStep(500), '+500ms');

  const snap: AudioSyncSnapshot = {
    videoPositionMs: 12_340,
    audioPositionMs: 14_390,
    expectedAudioPositionMs: 14_340,
    driftMs: 50,
    offsetMs: 2_000,
    appliedOffsetMs: 2_000,
    seekGenerationId: 4,
    bufferingState: 'none',
    correctionMethod: 'none',
    playbackSpeed: 1,
    appliedAudioSpeed: 1,
    status: 'SYNCHRONIZED',
    durationDiffMs: 0,
    durationMismatchWarning: null,
    outOfRange: 'none',
    isExternalAudioActive: true,
    userPaused: false,
  };
  const log = formatAudioSyncDebugLog(snap);
  assert.equal(log, '[AudioSync] Video: 12340ms Audio: 14390ms Offset: 2000ms Drift: 50ms Status: SYNCHRONIZED');
});

test('AudioSyncCoordinator cancels stale debounced seeks and preserves manual pause across buffering', () => {
  let videoPos = 0;
  let audioPos = 0;
  let videoRate = 1;
  let audioRate = 1;
  let videoPaused = false;
  let audioPaused = false;
  let videoSeeks: number[] = [];
  let audioSeeks: number[] = [];

  let nextTimerId = 1;
  const timeouts = new Map<number, () => void>();
  let nowMs = 1_000;

  const coordinator = new AudioSyncCoordinator(
    {
      getVideoPositionMs: () => videoPos,
      getAudioPositionMs: () => audioPos,
      getVideoDurationMs: () => 120_000,
      getAudioDurationMs: () => 120_000,
      isVideoReady: () => true,
      isAudioReady: () => true,
      isExternalAudioActive: () => true,
      pauseVideo: () => { videoPaused = true; },
      pauseAudio: () => { audioPaused = true; },
      playVideo: () => { videoPaused = false; },
      playAudio: () => { audioPaused = false; },
      seekVideo: (ms) => { videoPos = ms; videoSeeks.push(ms); },
      seekAudio: (ms) => { audioPos = ms; audioSeeks.push(ms); },
      setVideoRate: (r) => { videoRate = r; },
      setAudioRate: (r) => { audioRate = r; },
    },
    {
      now: () => nowMs,
      scheduleInterval: () => 999,
      clearInterval: () => {},
      scheduleTimeout: (cb) => {
        const id = nextTimerId++;
        timeouts.set(id, cb);
        return id;
      },
      clearTimeout: (handle) => {
        timeouts.delete(handle as number);
      },
    }
  );

  coordinator.setConfig(2_000, []);
  assert.deepEqual(audioSeeks, [2_000]);
  audioSeeks = [];

  coordinator.setPlaybackSpeed(1.5);
  assert.equal(videoRate, 1.5);
  assert.equal(audioRate, 1.5);

  // Rapid debounced seeks: only the final one should execute
  coordinator.requestDebouncedSeek(10_000);
  coordinator.requestDebouncedSeek(25_000);
  const lastGen = coordinator.requestDebouncedSeek(40_000);
  assert.equal(coordinator.getSeekGenerationId(), lastGen);
  assert.equal(timeouts.size, 1);

  const pending = [...timeouts.values()][0];
  timeouts.clear();
  pending();

  assert.deepEqual(videoSeeks, [40_000]);
  assert.deepEqual(audioSeeks, [42_000]);
  assert.equal(videoPaused, false);
  assert.equal(audioPaused, false);

  // Buffering pauses both and resumes together when ready
  coordinator.onVideoBufferingChange(true);
  assert.equal(audioPaused, true);
  coordinator.onVideoBufferingChange(false);
  assert.equal(videoPaused, false);
  assert.equal(audioPaused, false);

  // Manual pause must NOT be overridden when buffering resolves
  coordinator.pauseBoth();
  assert.equal(videoPaused, true);
  assert.equal(audioPaused, true);
  coordinator.onAudioBufferingChange(true);
  coordinator.onAudioBufferingChange(false);
  assert.equal(videoPaused, true);
  assert.equal(audioPaused, true);

  // Drift check restores user speed when back in deadzone
  coordinator.playBoth();
  nowMs += 5_000;
  videoPos = 40_000;
  audioPos = 42_160; // +160ms drift -> soft correction
  const soft = coordinator.runDriftCheck();
  assert.equal(soft?.action, 'soft');
  assert.ok(audioRate < 1.5);

  audioPos = 42_020; // back inside 80ms deadzone
  const ok = coordinator.runDriftCheck();
  assert.equal(ok?.action, 'none');
  assert.equal(audioRate, 1.5);

  coordinator.dispose();
});
