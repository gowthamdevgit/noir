import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  chunkItems,
  computeProgressPercentage,
  dedupeByManifestUrl,
  estimateDailyFirestoreUsage,
  hasMigratableGuestData,
  hashProfilePin,
  mapExtensionKindToCloudType,
  normalizeManifestUrl,
  resolvePlaybackConflict,
  sanitizeDocId,
  stripSensitiveStreamFields,
} from './syncHelpers.ts';

describe('firebase syncHelpers', () => {
  it('sanitizes doc IDs strictly to ^[a-zA-Z0-9_-]+$ <= 128 chars', () => {
    const simple = sanitizeDocId('tt1234567');
    assert.equal(simple, 'tt1234567');

    const tricky = sanitizeDocId('https://example.com/manifest.json?foo=bar&baz=1');
    assert.match(tricky, /^[a-zA-Z0-9_-]+$/);
    assert.ok(tricky.length <= 128);

    const longId = sanitizeDocId('a'.repeat(300));
    assert.ok(longId.length <= 128);
    assert.match(longId, /^[a-zA-Z0-9_-]+$/);
  });

  it('computes safe bounded progress percentage', () => {
    assert.equal(computeProgressPercentage(0, 1000), 0);
    assert.equal(computeProgressPercentage(500, 1000), 50);
    assert.equal(computeProgressPercentage(1500, 1000), 100);
    assert.equal(computeProgressPercentage(100, 0), 0);
  });

  it('resolves cross-device playback conflicts without overwriting newer sessions', () => {
    const older = { updatedAtMs: 1000, positionMs: 500_000, isCompleted: false, playbackSessionId: 's1' };
    const newer = { updatedAtMs: 2000, positionMs: 100_000, isCompleted: false, playbackSessionId: 's2' };
    assert.equal(resolvePlaybackConflict(older, newer), 'remote');
    assert.equal(resolvePlaybackConflict(newer, older), 'local');

    const completedTie = { updatedAtMs: 2000, positionMs: 100_000, isCompleted: true, playbackSessionId: 's3' };
    assert.equal(resolvePlaybackConflict(newer, completedTie), 'remote');
  });

  it('dedupes cloud add-ons by normalized manifest URL keeping highest priority', () => {
    const deduped = dedupeByManifestUrl([
      { id: '1', manifestUrl: 'https://Example.com/manifest.json/', priority: 10 },
      { id: '2', manifestUrl: 'https://example.com/manifest.json', priority: 50 },
      { id: '3', manifestUrl: 'https://other.example/manifest.json', priority: 20 },
    ]);
    assert.equal(deduped.length, 2);
    assert.equal(deduped[0].priority, 50);
    assert.equal(normalizeManifestUrl('HTTPS://FOO.BAR/a///'), 'https://foo.bar/a');
  });

  it('maps extension kinds and strips sensitive stream URL/credential fields', () => {
    assert.equal(mapExtensionKindToCloudType('Live TV M3U'), 'M3U');
    assert.equal(mapExtensionKindToCloudType('Nuvio Plugin Repo'), 'NUVIO_REPO');
    assert.equal(mapExtensionKindToCloudType('Stremio Add-on'), 'STREMIO');

    const cleaned = stripSensitiveStreamFields({
      contentId: 'tt123',
      audioOffsetMs: 250,
      streamUrl: 'https://signed.example.com/movie.mkv?token=abc',
      headers: { Authorization: 'Bearer secret' },
      apiKey: 'secret',
    });
    assert.equal(cleaned.contentId, 'tt123');
    assert.equal(cleaned.audioOffsetMs, 250);
    assert.equal('streamUrl' in cleaned, false);
    assert.equal('headers' in cleaned, false);
    assert.equal('apiKey' in cleaned, false);
  });

  it('chunks backups safely to <= 50 items per doc and hashes PINs deterministically', () => {
    const chunks = chunkItems(Array.from({ length: 120 }, (_, i) => i), 50);
    assert.equal(chunks.length, 3);
    assert.equal(chunks[0].length, 50);
    assert.equal(chunks[1].length, 50);
    assert.equal(chunks[2].length, 20);

    const h1 = hashProfilePin('1234', 'uid_a');
    const h2 = hashProfilePin('1234', 'uid_a');
    const h3 = hashProfilePin('1234', 'uid_b');
    assert.equal(h1, h2);
    assert.notEqual(h1, h3);
    assert.ok(!h1.includes('1234'));
  });

  it('detects migratable guest data and estimates free-tier quota safely', () => {
    assert.equal(
      hasMigratableGuestData({
        profiles: 1,
        watchlist: 0,
        favorites: 0,
        watchProgress: 0,
        history: 0,
        searchHistory: 0,
        extensions: 23,
        audioMappings: 0,
      }),
      false
    );
    assert.equal(
      hasMigratableGuestData({
        profiles: 1,
        watchlist: 2,
        favorites: 0,
        watchProgress: 0,
        history: 0,
        searchHistory: 0,
        extensions: 23,
        audioMappings: 0,
      }),
      true
    );
    const est = estimateDailyFirestoreUsage({
      hoursWatchedPerDay: 2,
      favoriteActionsPerDay: 5,
      deviceSwitchesPerDay: 2,
    });
    assert.ok(est.estimatedReads < 50_000);
    assert.ok(est.estimatedWrites < 40_000);
  });
});
