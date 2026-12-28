import {
  AppSettings,
  BackupPayload,
  DEFAULT_APP_SETTINGS,
  DownloadItem,
  ExtensionConfigBackup,
  ExtensionErrorLog,
  ExtensionItem,
  ExtensionKind,
  HomeSectionType,
  LiveTvChannel,
  LiveTvPlaylist,
  MediaItem,
  PersonalServerConfig,
  UserProfile,
  WatchProgress,
} from '@/models/types';
import { mergeWithBuiltinExtensions } from './builtinExtensions';
import type { AudioSyncConfig } from './audioSyncController';

const PREFIX = 'noir_v1_';

const KEYS = {
  settings: `${PREFIX}settings`,
  profiles: `${PREFIX}profiles`,
  watchlist: `${PREFIX}watchlist`,
  favorites: `${PREFIX}favorites`,
  progress: `${PREFIX}progress`,
  history: `${PREFIX}history`,
  searchHistory: `${PREFIX}search_history`,
  extensions: `${PREFIX}extensions`,
  errorLogs: `${PREFIX}error_logs`,
  livePlaylists: `${PREFIX}live_playlists`,
  liveChannels: `${PREFIX}live_channels`,
  liveFavIds: `${PREFIX}live_fav_ids`,
  matchReminders: `${PREFIX}match_reminders`,
  downloads: `${PREFIX}downloads`,
  servers: `${PREFIX}personal_servers`,
  secrets: `${PREFIX}api_secrets`,
  audioSyncConfigs: `${PREFIX}audio_sync_configs`,
} as const;

export type ApiSecretKey =
  | 'tmdb'
  | 'mdblist'
  | 'trakt'
  | 'anilist'
  | 'opensubtitles'
  | `server_${string}`;

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson<T>(key: string, value: T): void {
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore quota errors cleanly
  }
}

export const DEFAULT_PROFILE: UserProfile = {
  id: 1,
  name: 'Primary',
  avatarColorHex: '#FF334B',
  avatarGlyph: 'N',
  isActive: true,
  createdAtEpochMs: Date.now(),
};

export function loadSettings(): AppSettings {
  const stored = readJson<Partial<AppSettings>>(KEYS.settings, {});
  const storedSections = Array.isArray(stored.homeSections) ? stored.homeSections : [];
  const allTypes = Object.values(HomeSectionType);
  const existingTypes = new Set(storedSections.map((s) => s.type));
  const mergedSections = [
    ...storedSections.filter((s) => allTypes.includes(s.type)),
    ...allTypes
      .filter((t) => !existingTypes.has(t))
      .map((type, idx) => ({ type, enabled: true, order: storedSections.length + idx })),
  ].sort((a, b) => a.order - b.order);

  return {
    ...DEFAULT_APP_SETTINGS,
    ...stored,
    subtitleStyle: {
      ...DEFAULT_APP_SETTINGS.subtitleStyle,
      ...(stored.subtitleStyle ?? {}),
    },
    videoEnhancement: {
      ...DEFAULT_APP_SETTINGS.videoEnhancement,
      ...(stored.videoEnhancement ?? {}),
    },
    homeSections: mergedSections,
  };
}

export function saveSettings(settings: AppSettings): void {
  writeJson(KEYS.settings, settings);
}

export function loadProfiles(): UserProfile[] {
  const list = readJson<UserProfile[]>(KEYS.profiles, []);
  return list.length > 0 ? list : [DEFAULT_PROFILE];
}

export function saveProfiles(profiles: UserProfile[]): void {
  writeJson(KEYS.profiles, profiles);
}

export function loadWatchlist(): MediaItem[] {
  return readJson<MediaItem[]>(KEYS.watchlist, []);
}

export function saveWatchlist(items: MediaItem[]): void {
  writeJson(KEYS.watchlist, items);
}

export function loadFavorites(): MediaItem[] {
  return readJson<MediaItem[]>(KEYS.favorites, []);
}

export function saveFavorites(items: MediaItem[]): void {
  writeJson(KEYS.favorites, items);
}

export function loadWatchProgress(): WatchProgress[] {
  return readJson<WatchProgress[]>(KEYS.progress, []);
}

export function saveWatchProgress(items: WatchProgress[]): void {
  writeJson(KEYS.progress, items);
}

export function loadHistory(): MediaItem[] {
  return readJson<MediaItem[]>(KEYS.history, []);
}

export function saveHistory(items: MediaItem[]): void {
  writeJson(KEYS.history, items.slice(0, 120));
}

export function loadSearchHistory(): string[] {
  return readJson<string[]>(KEYS.searchHistory, []);
}

export function saveSearchHistory(items: string[]): void {
  writeJson(KEYS.searchHistory, items.slice(0, 20));
}

export function loadExtensions(): ExtensionItem[] {
  const list = readJson<ExtensionItem[] | null>(KEYS.extensions, null);
  return mergeWithBuiltinExtensions(list);
}

export function saveExtensions(items: ExtensionItem[]): void {
  writeJson(KEYS.extensions, items);
}

export function loadErrorLogs(): ExtensionErrorLog[] {
  return readJson<ExtensionErrorLog[]>(KEYS.errorLogs, []);
}

export function saveErrorLogs(logs: ExtensionErrorLog[]): void {
  writeJson(KEYS.errorLogs, logs.slice(0, 100));
}

export function loadLivePlaylists(): LiveTvPlaylist[] {
  return readJson<LiveTvPlaylist[]>(KEYS.livePlaylists, []);
}

export function saveLivePlaylists(items: LiveTvPlaylist[]): void {
  writeJson(KEYS.livePlaylists, items);
}

export function loadLiveChannels(): LiveTvChannel[] {
  return readJson<LiveTvChannel[]>(KEYS.liveChannels, []);
}

export function saveLiveChannels(items: LiveTvChannel[]): void {
  writeJson(KEYS.liveChannels, items.slice(0, 1500));
}

export function loadLiveFavIds(): string[] {
  return readJson<string[]>(KEYS.liveFavIds, []);
}

export function saveLiveFavIds(ids: string[]): void {
  writeJson(KEYS.liveFavIds, ids);
}

export function loadMatchReminders(): string[] {
  return readJson<string[]>(KEYS.matchReminders, []);
}

export function saveMatchReminders(ids: string[]): void {
  writeJson(KEYS.matchReminders, ids);
}

export function loadDownloads(): DownloadItem[] {
  return readJson<DownloadItem[]>(KEYS.downloads, []);
}

export function saveDownloads(items: DownloadItem[]): void {
  writeJson(KEYS.downloads, items);
}

export function loadPersonalServers(): PersonalServerConfig[] {
  return readJson<PersonalServerConfig[]>(KEYS.servers, []);
}

export function savePersonalServers(servers: PersonalServerConfig[]): void {
  writeJson(KEYS.servers, servers);
}

export function loadApiSecrets(): Record<string, string> {
  return readJson<Record<string, string>>(KEYS.secrets, {});
}

export function saveApiSecrets(secrets: Record<string, string>): void {
  writeJson(KEYS.secrets, secrets);
}

export function buildExtensionConfigBackup(extensions: ExtensionItem[]): ExtensionConfigBackup {
  return {
    schemaVersion: 1,
    exportedAtEpochMs: Date.now(),
    stremioUrls: extensions
      .filter((e) => e.kind === ExtensionKind.STREMIO_ADDON || e.kind === ExtensionKind.SUBTITLE_ADDON || e.kind === ExtensionKind.SPORTS_ADDON)
      .map((e) => e.sourceUrl),
    nuvioRepoUrls: extensions
      .filter((e) => e.kind === ExtensionKind.NUVIO_REPO || e.kind === ExtensionKind.SKYS_REPO)
      .map((e) => e.sourceUrl),
    m3uUrls: extensions
      .filter((e) => e.kind === ExtensionKind.M3U_PLAYLIST)
      .map((e) => e.sourceUrl),
  };
}

export function buildFullBackup(params: {
  settings: AppSettings;
  profiles: UserProfile[];
  watchlist: MediaItem[];
  favorites: MediaItem[];
  watchProgress: WatchProgress[];
  extensions: ExtensionItem[];
}): BackupPayload {
  return {
    schemaVersion: 1,
    exportedAtEpochMs: Date.now(),
    settings: params.settings,
    profiles: params.profiles,
    watchlistIds: params.watchlist.map((i) => i.id),
    favoriteIds: params.favorites.map((i) => i.id),
    watchProgress: params.watchProgress,
    extensionConfig: buildExtensionConfigBackup(params.extensions),
  };
}

export function downloadJsonFile(filename: string, data: unknown): void {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function loadAllAudioSyncConfigs(): Record<string, AudioSyncConfig> {
  return readJson<Record<string, AudioSyncConfig>>(KEYS.audioSyncConfigs, {});
}

export function loadAudioSyncConfig(key: string): AudioSyncConfig | null {
  if (!key) return null;
  const all = loadAllAudioSyncConfigs();
  return all[key] ?? null;
}

export function saveAudioSyncConfig(key: string, config: AudioSyncConfig): void {
  if (!key) return;
  const all = loadAllAudioSyncConfigs();
  const next: Record<string, AudioSyncConfig> = {
    ...all,
    [key]: {
      offsetMs: Math.round(config.offsetMs),
      anchors: config.anchors ?? [],
      updatedAtEpochMs: config.updatedAtEpochMs || Date.now(),
    },
  };
  // Keep storage bounded to the 200 most recently updated configs
  const entries = Object.entries(next);
  if (entries.length > 200) {
    entries.sort((a, b) => (b[1].updatedAtEpochMs ?? 0) - (a[1].updatedAtEpochMs ?? 0));
    writeJson(KEYS.audioSyncConfigs, Object.fromEntries(entries.slice(0, 200)));
    return;
  }
  writeJson(KEYS.audioSyncConfigs, next);
}

export function deleteAudioSyncConfig(key: string): void {
  if (!key) return;
  const all = loadAllAudioSyncConfigs();
  if (!(key in all)) return;
  const rest = { ...all };
  delete rest[key];
  writeJson(KEYS.audioSyncConfigs, rest);
}
