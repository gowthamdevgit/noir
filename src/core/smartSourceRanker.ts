import { AudioVerificationState, StreamSource } from '@/models/types';

export enum SourceHealthState {
  READY = 'Ready',
  SLOW = 'Slow',
  UNAVAILABLE = 'Unavailable',
  CHECKING = 'Checking',
  LOW_TORRENT = 'Low Seeds',
  UNVERIFIED = 'Unverified',
}

export interface SourceHealthMetrics {
  state: SourceHealthState;
  detail: string;
  responseTimeMs?: number | null;
  measuredThroughputBps?: number | null;
  verifiedAtEpochMs: number;
  seeds?: number | null;
  peers?: number | null;
  isHtmlError?: boolean;
  isExpiredUrl?: boolean;
}

export interface RankedStreamResult {
  stream: StreamSource;
  score: number;
  health: SourceHealthMetrics;
  badges: string[];
  estimatedStartupMs: number | null;
}

export const SmartSourceRanker = {
  estimateRequiredBitrateBps(stream: StreamSource): number {
    if (stream.estimatedBitrateBps && stream.estimatedBitrateBps > 0) {
      return stream.estimatedBitrateBps;
    }
    const upper = stream.resolution?.toUpperCase();
    const h =
      stream.resolutionHeight ??
      (upper === '4K' || upper === '2160P' || upper === 'UHD'
        ? 2160
        : upper === '1080P' || upper === 'FHD'
        ? 1080
        : upper === '720P' || upper === 'HD'
        ? 720
        : upper === '480P' || upper === 'SD'
        ? 480
        : 1080);

    if (h >= 2160) return 18_000_000;
    if (h >= 1080) return 6_500_000;
    if (h >= 720) return 3_000_000;
    return 1_200_000;
  },

  scoreStream(
    stream: StreamSource,
    health: SourceHealthMetrics,
    preferredLanguage = 'ta',
    preferredProviderId?: string | null,
    allow4k = true
  ): RankedStreamResult {
    if (health.state === SourceHealthState.UNAVAILABLE || (!stream.url && !stream.infoHash)) {
      return {
        stream,
        score: 0,
        health: { ...health, state: SourceHealthState.UNAVAILABLE },
        badges: [],
        estimatedStartupMs: null,
      };
    }

    const requiredBps = Math.max(500_000, this.estimateRequiredBitrateBps(stream));

    let throughputScore = 0.5;
    if (health.measuredThroughputBps != null) {
      const measuredBits = health.measuredThroughputBps * 8;
      throughputScore = Math.max(0, Math.min(1, measuredBits / (requiredBps * 1.5)));
    } else if (health.state === SourceHealthState.READY) {
      throughputScore = 0.65;
    } else if (health.state === SourceHealthState.SLOW) {
      throughputScore = 0.3;
    } else if (health.state === SourceHealthState.LOW_TORRENT) {
      throughputScore = 0.25;
    }

    const availabilityScore =
      health.state === SourceHealthState.READY
        ? 1.0
        : health.state === SourceHealthState.CHECKING
        ? 0.55
        : health.state === SourceHealthState.UNVERIFIED
        ? 0.5
        : health.state === SourceHealthState.SLOW
        ? 0.45
        : health.state === SourceHealthState.LOW_TORRENT
        ? 0.25
        : 0.0;

    const latencyMs = health.responseTimeMs ?? stream.responseTimeMs ?? null;
    const latencyScore =
      latencyMs == null
        ? 0.45
        : latencyMs <= 250
        ? 1.0
        : latencyMs <= 600
        ? 0.85
        : latencyMs <= 1200
        ? 0.65
        : latencyMs <= 2500
        ? 0.4
        : 0.15;

    const stabilityScore = Math.max(
      0,
      Math.min(
        1,
        stream.stabilityScore + (stream.providerId && stream.providerId === preferredProviderId ? 0.15 : 0)
      )
    );

    const isVerifiedTamil =
      stream.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL ||
      stream.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL;
    const hasPreferredLang = stream.audioLanguages.some(
      (l) =>
        l.toLowerCase() === preferredLanguage.toLowerCase() ||
        (preferredLanguage.toLowerCase() === 'ta' && l.toLowerCase().includes('tamil'))
    );
    const audioScore =
      isVerifiedTamil && stream.isMultiAudio
        ? 1.0
        : isVerifiedTamil || hasPreferredLang
        ? 0.9
        : stream.isMultiAudio
        ? 0.7
        : 0.35;

    const height = stream.resolutionHeight ?? 0;
    const rawQuality =
      height >= 2160 && allow4k
        ? 1.0
        : height >= 1080
        ? 0.85
        : height >= 720
        ? 0.6
        : height >= 480
        ? 0.35
        : 0.5;
    const qualityScore = health.state === SourceHealthState.SLOW && height >= 2160 ? rawQuality * 0.4 : rawQuality;

    const total = Math.max(
      0,
      Math.min(
        100,
        Math.round(
          throughputScore * 35 +
            availabilityScore * 20 +
            latencyScore * 15 +
            stabilityScore * 15 +
            audioScore * 10 +
            qualityScore * 5
        )
      )
    );

    const badges: string[] = [];
    if (isVerifiedTamil || hasPreferredLang) badges.push('Tamil Audio');
    if (stream.isMultiAudio) badges.push('Multi Audio');
    if (height >= 2160 && stream.hdrFormat) badges.push('4K HDR');
    if (health.state === SourceHealthState.READY && latencyMs != null && latencyMs <= 600) badges.push('Fastest');
    if (stream.stabilityScore >= 0.82 && health.state === SourceHealthState.READY) badges.push('Stable');
    if (health.state === SourceHealthState.LOW_TORRENT) badges.push('Low Seeds');
    if (health.state === SourceHealthState.SLOW) badges.push('Slow Connection');

    const estimatedStartupMs =
      latencyMs != null
        ? !stream.url && stream.infoHash
          ? latencyMs + 3500
          : health.state === SourceHealthState.SLOW
          ? latencyMs * 2 + 1800
          : latencyMs + 750
        : null;

    return {
      stream,
      score: total,
      health,
      badges: Array.from(new Set(badges)),
      estimatedStartupMs,
    };
  },

  rankAll(
    streams: StreamSource[],
    healthMap: Record<string, SourceHealthMetrics>,
    preferredLanguage = 'ta',
    preferredProviderId?: string | null,
    allow4k = true
  ): RankedStreamResult[] {
    const scored = streams
      .map((s) => {
        const h: SourceHealthMetrics = healthMap[s.id] ?? {
          state: s.url || s.infoHash ? SourceHealthState.UNVERIFIED : SourceHealthState.UNAVAILABLE,
          detail: '',
          verifiedAtEpochMs: 0,
        };
        return this.scoreStream(s, h, preferredLanguage, preferredProviderId, allow4k);
      })
      .sort((a, b) => {
        if (b.score !== a.score) return b.score - a.score;
        const aReady = a.health.state === SourceHealthState.READY ? 1 : 0;
        const bReady = b.health.state === SourceHealthState.READY ? 1 : 0;
        if (bReady !== aReady) return bReady - aReady;
        return (a.health.responseTimeMs ?? Infinity) - (b.health.responseTimeMs ?? Infinity);
      });

    const topIdx = scored.findIndex(
      (x) => x.health.state === SourceHealthState.READY || x.health.state === SourceHealthState.UNVERIFIED
    );
    if (topIdx >= 0 && scored[topIdx].score >= 50) {
      scored[topIdx] = {
        ...scored[topIdx],
        badges: Array.from(new Set(['Recommended', ...scored[topIdx].badges])),
      };
    }
    return scored;
  },
};
