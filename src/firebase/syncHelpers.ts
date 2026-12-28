export type CloudAddonType = 'STREMIO' | 'NUVIO_REPO' | 'M3U' | 'SUBTITLE' | 'SPORTS' | 'CUSTOM';

export interface SyncCategoryToggles {
  watchHistory: boolean;
  continueWatching: boolean;
  favorites: boolean;
  watchlist: boolean;
  addons: boolean;
  playerSettings: boolean;
  audioMapping: boolean;
  searchHistory: boolean;
}

export const DEFAULT_SYNC_CATEGORIES: SyncCategoryToggles = {
  watchHistory: true,
  continueWatching: true,
  favorites: true,
  watchlist: true,
  addons: true,
  playerSettings: true,
  audioMapping: true,
  searchHistory: true,
};

const VALID_ID_RE = /^[a-zA-Z0-9_-]+$/;

function fnv1aHash(input: string): string {
  let hash = 0x811c9dc5;
  for (let i = 0; i < input.length; i++) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 0x01000193);
  }
  return (hash >>> 0).toString(16).padStart(8, '0');
}

/**
 * Produces a Firestore-safe document ID matching ^[a-zA-Z0-9_\-]+$ (1..128 chars).
 */
export function sanitizeDocId(raw: string, fallbackPrefix = 'doc'): string {
  const input = (raw ?? '').trim();
  if (!input) return `${fallbackPrefix}_${fnv1aHash(String(Date.now()))}`;
  const cleaned = input.replace(/[^a-zA-Z0-9_-]+/g, '_').replace(/^_+|_+$/g, '');
  if (cleaned.length >= 1 && cleaned.length <= 100 && VALID_ID_RE.test(cleaned) && cleaned === input) {
    return cleaned;
  }
  const suffix = fnv1aHash(input);
  const head = (cleaned || fallbackPrefix).slice(0, Math.max(1, 118 - suffix.length));
  const candidate = `${head}_${suffix}`;
  return VALID_ID_RE.test(candidate) ? candidate.slice(0, 128) : `${fallbackPrefix}_${suffix}`;
}

export function computeProgressPercentage(positionMs: number, durationMs: number): number {
  if (!Number.isFinite(positionMs) || !Number.isFinite(durationMs) || durationMs <= 0) return 0;
  const pct = (Math.max(0, positionMs) / durationMs) * 100;
  return Math.max(0, Math.min(100, Math.round(pct * 10) / 10));
}

export interface ConflictCandidate {
  updatedAtMs: number;
  positionMs: number;
  isCompleted: boolean;
  playbackSessionId: string;
}

/**
 * Resolves playback progress conflicts between local and remote devices.
 * Newer server/client timestamp wins; ties prefer completed state or further progress.
 */
export function resolvePlaybackConflict(
  local: ConflictCandidate,
  remote: ConflictCandidate
): 'local' | 'remote' {
  if (remote.updatedAtMs > local.updatedAtMs) return 'remote';
  if (local.updatedAtMs > remote.updatedAtMs) return 'local';
  if (remote.isCompleted && !local.isCompleted) return 'remote';
  if (local.isCompleted && !remote.isCompleted) return 'local';
  return remote.positionMs >= local.positionMs ? 'remote' : 'local';
}

export function normalizeManifestUrl(url: string): string {
  const trimmed = (url ?? '').trim();
  if (!trimmed) return '';
  try {
    const parsed = new URL(trimmed);
    parsed.hash = '';
    const pathname = parsed.pathname.replace(/\/+$/, '') || '';
    return `${parsed.protocol.toLowerCase()}//${parsed.host.toLowerCase()}${pathname}${parsed.search}`;
  } catch {
    return trimmed.toLowerCase().replace(/\/+$/, '');
  }
}

export function dedupeByManifestUrl<T extends { manifestUrl: string; priority: number }>(
  items: T[]
): T[] {
  const map = new Map<string, T>();
  for (const item of items) {
    const key = normalizeManifestUrl(item.manifestUrl);
    if (!key) continue;
    const prev = map.get(key);
    if (!prev || item.priority > prev.priority) {
      map.set(key, item);
    }
  }
  return Array.from(map.values()).sort((a, b) => b.priority - a.priority);
}

export function mapExtensionKindToCloudType(kind: string): CloudAddonType {
  const lower = (kind ?? '').toLowerCase();
  if (lower.includes('m3u') || lower.includes('live tv')) return 'M3U';
  if (lower.includes('nuvio') || lower.includes('skystream')) return 'NUVIO_REPO';
  if (lower.includes('subtitle')) return 'SUBTITLE';
  if (lower.includes('sport')) return 'SPORTS';
  if (lower.includes('stremio')) return 'STREMIO';
  return 'CUSTOM';
}

export function sanitizeHttpUrlOrEmpty(raw?: string | null, maxLen = 600): string {
  const trimmed = (raw ?? '').trim();
  if (!trimmed || trimmed.length > maxLen) return '';
  if (!/^https?:\/\//i.test(trimmed)) return '';
  return trimmed;
}

/**
 * Strips any stream URL, signed URL, token, or header fields before cloud sync.
 */
export function stripSensitiveStreamFields<T extends Record<string, unknown>>(obj: T): Record<string, unknown> {
  const forbidden = new Set([
    'streamUrl',
    'url',
    'signedUrl',
    'externalUrl',
    'headers',
    'token',
    'accessToken',
    'apiKey',
    'secret',
    'password',
  ]);
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(obj)) {
    if (!forbidden.has(k) && v !== undefined) {
      out[k] = v;
    }
  }
  return out;
}

/**
 * Splits large arrays into bounded chunks (<= 50 items) to keep backup docs well below 1 MB.
 */
export function chunkItems<T>(items: T[], maxPerChunk = 50): T[][] {
  const safeSize = Math.max(1, Math.min(50, Math.floor(maxPerChunk)));
  if (items.length === 0) return [];
  const chunks: T[][] = [];
  for (let i = 0; i < items.length; i += safeSize) {
    chunks.push(items.slice(i, i + safeSize));
  }
  return chunks;
}

/**
 * Lightweight salted hash so profile PINs are never persisted in plaintext.
 */
export function hashProfilePin(pin: string, salt: string): string {
  const cleaned = pin.replace(/\D/g, '').slice(0, 8);
  if (!cleaned) return '';
  const step1 = fnv1aHash(`${salt}:noir:${cleaned}`);
  const step2 = fnv1aHash(`${step1}:${cleaned}:${salt}`);
  const step3 = fnv1aHash(`v1:${step2}:${step1}`);
  return `pin_${step1}${step2}${step3}`;
}

export interface LocalGuestSnapshotCounts {
  profiles: number;
  watchlist: number;
  favorites: number;
  watchProgress: number;
  history: number;
  searchHistory: number;
  extensions: number;
  audioMappings: number;
}

export function hasMigratableGuestData(counts: LocalGuestSnapshotCounts): boolean {
  return (
    counts.watchlist > 0 ||
    counts.favorites > 0 ||
    counts.watchProgress > 0 ||
    counts.history > 0 ||
    counts.searchHistory > 0 ||
    counts.audioMappings > 0 ||
    counts.profiles > 1
  );
}

export function estimateDailyFirestoreUsage(params: {
  hoursWatchedPerDay: number;
  favoriteActionsPerDay: number;
  deviceSwitchesPerDay: number;
}): {
  estimatedReads: number;
  estimatedWrites: number;
  readBudgetPercent: number;
  writeBudgetPercent: number;
} {
  // 1 cloud playback write/min while watching + lifecycle flushes
  const playbackWrites = Math.round(params.hoursWatchedPerDay * 60) + params.deviceSwitchesPerDay * 4;
  const actionWrites = Math.round(params.favoriteActionsPerDay * 2);
  const estimatedWrites = Math.max(10, playbackWrites + actionWrites);

  // Initial bounded snapshot listeners (~120 docs) + incremental pushes
  const estimatedReads = Math.max(40, 120 + params.deviceSwitchesPerDay * 60 + params.favoriteActionsPerDay * 3);

  return {
    estimatedReads,
    estimatedWrites,
    readBudgetPercent: Math.round((estimatedReads / 50_000) * 1000) / 10,
    writeBudgetPercent: Math.round((estimatedWrites / 40_000) * 1000) / 10,
  };
}
