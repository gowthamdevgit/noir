import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import {
  AppSettings,
  AudioVerificationState,
  BackupPayload,
  ContentOrigin,
  DownloadItem,
  DownloadState,
  EpisodeItem,
  ExtensionErrorLog,
  ExtensionInstallPreview,
  ExtensionItem,
  ExtensionKind,
  ExtensionStatus,
  HomeFeedData,
  HomeSectionType,
  LiveTvChannel,
  LiveTvPlaylist,
  MatchStatus,
  MediaItem,
  MediaType,
  PersonalServerConfig,
  SportCategory,
  SportsMatch,
  StreamSource,
  UserProfile,
  WatchProgress,
} from '@/models/types';
import {
  fetchAniList,
  fetchStremioCatalog,
  fetchStremioMeta,
  fetchStremioStreams,
  fetchStremioSubtitles,
  fetchTmdbDetails,
  fetchTmdbList,
  fetchMdbListRatings,
  inspectExtensionUrl,
  proxyFetch,
  addonSupportsResource,
} from '@/core/apiClients';
import { BUILTIN_M3U_PLAYLISTS } from '@/core/builtinExtensions';
import { parseM3uPlaylist, parseXmlTvEpg } from '@/core/liveTvParsers';
import { LogRedactor } from '@/core/logRedactor';
import {
  buildFullBackup,
  buildExtensionConfigBackup,
  downloadJsonFile,
  loadApiSecrets,
  loadDownloads,
  loadErrorLogs,
  loadExtensions,
  loadFavorites,
  loadHistory,
  loadLiveChannels,
  loadLiveFavIds,
  loadLivePlaylists,
  loadMatchReminders,
  loadPersonalServers,
  loadProfiles,
  loadSearchHistory,
  loadSettings,
  loadWatchProgress,
  loadWatchlist,
  saveApiSecrets,
  saveDownloads,
  saveErrorLogs,
  saveExtensions,
  saveFavorites,
  saveHistory,
  saveLiveChannels,
  saveLiveFavIds,
  saveLivePlaylists,
  saveMatchReminders,
  savePersonalServers,
  saveProfiles,
  saveSearchHistory,
  saveSettings,
  saveWatchProgress,
  saveWatchlist,
} from '@/core/storage';

import { useFirebase } from '@/firebase/FirebaseContext';
import { resolvePlaybackConflict } from '@/firebase/syncHelpers';

export type AppRoute =
  | 'home'
  | 'explore'
  | 'live'
  | 'library'
  | 'profile'
  | 'anime'
  | 'details'
  | 'player'
  | 'settings'
  | 'extensions'
  | 'integrations'
  | 'auth'
  | 'profiles'
  | 'cloudSync';

export interface ActivePlayback {
  media: MediaItem;
  episode?: EpisodeItem | null;
  stream: StreamSource;
  availableStreams: StreamSource[];
  externalAudioStream?: StreamSource | null;
  resumePositionMs?: number;
  isLive?: boolean;
}

export interface StreamSheetTarget {
  media: MediaItem;
  episode?: EpisodeItem | null;
  preloadedStreams?: StreamSource[];
}

export interface ToastNotice {
  id: number;
  message: string;
  tone: 'info' | 'success' | 'error';
}

interface RouteEntry {
  route: AppRoute;
  detailsItem?: MediaItem | null;
}

interface AppContextValue {
  route: AppRoute;
  canGoBack: boolean;
  navigate: (route: AppRoute, options?: { detailsItem?: MediaItem; resetStack?: boolean }) => void;
  goBack: () => void;
  detailsItem: MediaItem | null;
  openDetails: (item: MediaItem) => void;
  enrichMediaDetails: (item: MediaItem) => Promise<MediaItem>;

  settings: AppSettings;
  updateSettings: (patch: Partial<AppSettings> | ((prev: AppSettings) => AppSettings)) => void;

  profiles: UserProfile[];
  activeProfile: UserProfile;
  switchProfile: (id: number) => void;
  createProfile: (name: string, colorHex: string) => void;
  deleteProfile: (id: number) => void;

  watchlist: MediaItem[];
  toggleWatchlist: (item: MediaItem) => void;
  isInWatchlist: (id: string) => boolean;

  favorites: MediaItem[];
  toggleFavorite: (item: MediaItem) => void;
  isFavorite: (id: string) => boolean;

  watchProgress: WatchProgress[];
  savePlaybackProgress: (entry: Omit<WatchProgress, 'profileId' | 'updatedAtEpochMs'>, immediate?: boolean) => void;
  getMediaProgress: (mediaId: string, season?: number | null, episode?: number | null) => WatchProgress | undefined;
  removeProgress: (mediaId: string) => void;

  history: MediaItem[];
  markWatched: (item: MediaItem) => void;
  clearHistory: () => void;

  searchHistory: string[];
  addSearchHistory: (query: string) => void;
  removeSearchHistory: (query: string) => void;
  clearSearchHistory: () => void;

  extensions: ExtensionItem[];
  errorLogs: ExtensionErrorLog[];
  installExtension: (preview: ExtensionInstallPreview) => void;
  toggleExtension: (id: string) => void;
  moveExtensionPriority: (id: string, direction: 'up' | 'down') => void;
  refreshExtension: (id: string) => Promise<void>;
  refreshAllExtensions: () => Promise<void>;
  removeExtension: (id: string) => void;
  clearErrorLogs: () => void;
  logExtensionError: (ext: Pick<ExtensionItem, 'id' | 'name'>, code: string, message: string) => void;

  liveTvPlaylists: LiveTvPlaylist[];
  liveTvChannels: LiveTvChannel[];
  liveFavIds: string[];
  addM3uPlaylist: (name: string, m3uUrl: string, epgUrl?: string) => Promise<number>;
  removeM3uPlaylist: (playlistId: string) => void;
  toggleLiveFav: (channelId: string) => void;

  sportsMatches: SportsMatch[];
  matchReminders: string[];
  toggleMatchReminder: (matchId: string) => void;

  downloads: DownloadItem[];
  queueDownload: (media: MediaItem, stream: StreamSource, episode?: EpisodeItem | null) => void;
  updateDownloadState: (id: string, state: DownloadState) => void;
  removeDownload: (id: string) => void;
  clearCompletedDownloads: () => void;

  personalServers: PersonalServerConfig[];
  addPersonalServer: (server: Omit<PersonalServerConfig, 'id'>, token: string) => void;
  removePersonalServer: (id: string) => void;

  apiSecrets: Record<string, string>;
  setApiSecret: (key: string, value: string) => void;
  clearApiSecret: (key: string) => void;

  homeFeed: HomeFeedData;
  homeLoading: boolean;
  homeError: string | null;
  refreshHomeFeed: () => Promise<void>;

  catalogCache: MediaItem[];

  streamSheetTarget: StreamSheetTarget | null;
  openStreamSheet: (media: MediaItem, episode?: EpisodeItem | null, preloadedStreams?: StreamSource[]) => void;
  closeStreamSheet: () => void;
  fetchStreamsForTarget: (
    media: MediaItem,
    episode: EpisodeItem | null | undefined,
    onProgress: (providerId: string, status: 'loading' | 'done' | 'error', count: number, error?: string) => void,
    onStreams: (streams: StreamSource[]) => void
  ) => Promise<void>;
  fetchSubtitlesForTarget: (media: MediaItem, episode?: EpisodeItem | null) => Promise<StreamSource['subtitles']>;

  activePlayback: ActivePlayback | null;
  startPlayback: (playback: ActivePlayback) => void;
  closePlayback: () => void;

  exportFullBackupJson: () => string;
  downloadFullBackup: () => void;
  restoreFullBackupJson: (raw: string) => { ok: boolean; message: string };
  exportExtensionConfigJson: () => string;
  importExtensionConfigJson: (raw: string) => Promise<{ ok: boolean; message: string }>;

  toast: ToastNotice | null;
  showToast: (message: string, tone?: ToastNotice['tone']) => void;
  dismissToast: () => void;
}

const AppContext = createContext<AppContextValue | null>(null);

function hexToRgbSoft(hex: string): string {
  const clean = hex.replace('#', '');
  if (clean.length !== 6) return 'rgba(255, 51, 75, 0.16)';
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  if ([r, g, b].some(Number.isNaN)) return 'rgba(255, 51, 75, 0.16)';
  return `rgba(${r}, ${g}, ${b}, 0.16)`;
}

function dedupeMedia(items: MediaItem[]): MediaItem[] {
  const seen = new Set<string>();
  const out: MediaItem[] = [];
  for (const item of items) {
    if (!seen.has(item.id)) {
      seen.add(item.id);
      out.push(item);
    }
  }
  return out;
}

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [stack, setStack] = useState<RouteEntry[]>([{ route: 'home' }]);
  const [settings, setSettings] = useState<AppSettings>(() => loadSettings());
  const [profiles, setProfiles] = useState<UserProfile[]>(() => loadProfiles());
  const [watchlist, setWatchlist] = useState<MediaItem[]>(() => loadWatchlist());
  const [favorites, setFavorites] = useState<MediaItem[]>(() => loadFavorites());
  const [watchProgress, setWatchProgress] = useState<WatchProgress[]>(() => loadWatchProgress());
  const [history, setHistory] = useState<MediaItem[]>(() => loadHistory());
  const [searchHistory, setSearchHistory] = useState<string[]>(() => loadSearchHistory());
  const [extensions, setExtensions] = useState<ExtensionItem[]>(() => loadExtensions());
  const [errorLogs, setErrorLogs] = useState<ExtensionErrorLog[]>(() => loadErrorLogs());
  const [liveTvPlaylists, setLiveTvPlaylists] = useState<LiveTvPlaylist[]>(() => loadLivePlaylists());
  const [liveTvChannels, setLiveTvChannels] = useState<LiveTvChannel[]>(() => loadLiveChannels());
  const [liveFavIds, setLiveFavIds] = useState<string[]>(() => loadLiveFavIds());
  const [matchReminders, setMatchReminders] = useState<string[]>(() => loadMatchReminders());
  const [downloads, setDownloads] = useState<DownloadItem[]>(() => loadDownloads());
  const [personalServers, setPersonalServers] = useState<PersonalServerConfig[]>(() => loadPersonalServers());
  const [apiSecrets, setApiSecrets] = useState<Record<string, string>>(() => loadApiSecrets());

  const [homeFeed, setHomeFeed] = useState<HomeFeedData>({
    heroItems: [],
    sections: {},
    hasConfiguredCatalogSources: true,
    statusNotice: null,
  });
  const [homeLoading, setHomeLoading] = useState<boolean>(true);
  const [homeError, setHomeError] = useState<string | null>(null);
  const [catalogCache, setCatalogCache] = useState<MediaItem[]>([]);
  const [sportsMatches, setSportsMatches] = useState<SportsMatch[]>([]);
  const m3uSeededRef = useRef(false);

  const [streamSheetTarget, setStreamSheetTarget] = useState<StreamSheetTarget | null>(null);
  const [activePlayback, setActivePlayback] = useState<ActivePlayback | null>(null);
  const [toast, setToast] = useState<ToastNotice | null>(null);
  const toastTimerRef = useRef<number | null>(null);
  const firebase = useFirebase();
  const lastCloudProgressSyncRef = useRef<Record<string, number>>({});
  const settingsSyncTimerRef = useRef<number | null>(null);
  const playbackSessionIdRef = useRef<string>(`sess_${Date.now().toString(36)}`);

  const current = stack[stack.length - 1];
  const route = current.route;
  const detailsItem = current.detailsItem ?? null;

  const activeProfile = useMemo(
    () => profiles.find((p) => p.id === settings.activeProfileId) ?? profiles[0],
    [profiles, settings.activeProfileId]
  );

  // Sync accent CSS variable live
  useEffect(() => {
    document.documentElement.style.setProperty('--vanta-accent', settings.accentColorHex);
    document.documentElement.style.setProperty('--vanta-accent-soft', hexToRgbSoft(settings.accentColorHex));
  }, [settings.accentColorHex]);

  // Persist slices
  useEffect(() => saveSettings(settings), [settings]);
  useEffect(() => saveProfiles(profiles), [profiles]);
  useEffect(() => saveWatchlist(watchlist), [watchlist]);
  useEffect(() => saveFavorites(favorites), [favorites]);
  useEffect(() => saveWatchProgress(watchProgress), [watchProgress]);
  useEffect(() => saveHistory(history), [history]);
  useEffect(() => saveSearchHistory(searchHistory), [searchHistory]);
  useEffect(() => saveExtensions(extensions), [extensions]);
  useEffect(() => saveErrorLogs(errorLogs), [errorLogs]);
  useEffect(() => saveLivePlaylists(liveTvPlaylists), [liveTvPlaylists]);
  useEffect(() => saveLiveChannels(liveTvChannels), [liveTvChannels]);
  useEffect(() => saveLiveFavIds(liveFavIds), [liveFavIds]);
  useEffect(() => saveMatchReminders(matchReminders), [matchReminders]);
  useEffect(() => saveDownloads(downloads), [downloads]);
  useEffect(() => savePersonalServers(personalServers), [personalServers]);
  useEffect(() => saveApiSecrets(apiSecrets), [apiSecrets]);

  // Merge incoming real-time Firestore lists into local state (never writes back to cloud)
  useEffect(() => {
    if (!firebase.user || firebase.cloudWatchlist.length === 0) return;
    setWatchlist((prev) => {
      const existing = new Set(prev.map((x) => x.id));
      const added: MediaItem[] = [];
      for (const docItem of firebase.cloudWatchlist) {
        if (!existing.has(docItem.mediaId)) {
          added.push({
            id: docItem.mediaId,
            type: docItem.mediaType,
            title: docItem.title,
            posterUrl: docItem.posterUrl ?? null,
            backdropUrl: docItem.backdropUrl ?? null,
            year: docItem.year ?? null,
            imdbId: docItem.imdbId ?? null,
            tmdbId: docItem.tmdbId ? Number(docItem.tmdbId) || null : null,
            sourceName: docItem.sourceName ?? null,
            audioVerification: AudioVerificationState.NOT_TAMIL,
          });
        }
      }
      return added.length > 0 ? dedupeMedia([...added, ...prev]) : prev;
    });
  }, [firebase.user, firebase.cloudWatchlist]);

  useEffect(() => {
    if (!firebase.user || firebase.cloudFavorites.length === 0) return;
    setFavorites((prev) => {
      const existing = new Set(prev.map((x) => x.id));
      const added: MediaItem[] = [];
      for (const docItem of firebase.cloudFavorites) {
        if (!existing.has(docItem.mediaId)) {
          added.push({
            id: docItem.mediaId,
            type: docItem.mediaType,
            title: docItem.title,
            posterUrl: docItem.posterUrl ?? null,
            backdropUrl: docItem.backdropUrl ?? null,
            year: docItem.year ?? null,
            imdbId: docItem.imdbId ?? null,
            tmdbId: docItem.tmdbId ? Number(docItem.tmdbId) || null : null,
            sourceName: docItem.sourceName ?? null,
            audioVerification: AudioVerificationState.NOT_TAMIL,
          });
        }
      }
      return added.length > 0 ? dedupeMedia([...added, ...prev]) : prev;
    });
  }, [firebase.user, firebase.cloudFavorites]);

  useEffect(() => {
    if (!firebase.user || firebase.cloudContinueWatching.length === 0) return;
    setWatchProgress((prev) => {
      let changed = false;
      const next = [...prev];
      for (const remote of firebase.cloudContinueWatching) {
        const remoteMs = remote.updatedAt?.toMillis() ?? remote.lastWatchedAt?.toMillis() ?? 0;
        const idx = next.findIndex(
          (p) =>
            p.mediaId === remote.mediaId &&
            (p.seasonNumber ?? null) === (remote.seasonNumber ?? null) &&
            (p.episodeNumber ?? null) === (remote.episodeNumber ?? null)
        );
        if (idx === -1) {
          next.push({
            mediaId: remote.mediaId,
            mediaType: remote.mediaType,
            title: remote.title,
            posterUrl: remote.posterUrl ?? null,
            backdropUrl: remote.backdropUrl ?? null,
            seasonNumber: remote.seasonNumber ?? null,
            episodeNumber: remote.episodeNumber ?? null,
            episodeTitle: remote.episodeTitle ?? null,
            positionMs: remote.playbackPositionMs,
            durationMs: remote.durationMs,
            updatedAtEpochMs: remoteMs || Date.now(),
            profileId: settings.activeProfileId,
          });
          changed = true;
        } else {
          const local = next[idx];
          const winner = resolvePlaybackConflict(
            {
              updatedAtMs: local.updatedAtEpochMs,
              positionMs: local.positionMs,
              isCompleted: local.positionMs / Math.max(1, local.durationMs) >= 0.92,
              playbackSessionId: playbackSessionIdRef.current,
            },
            {
              updatedAtMs: remoteMs,
              positionMs: remote.playbackPositionMs,
              isCompleted: remote.isCompleted,
              playbackSessionId: remote.playbackSessionId,
            }
          );
          if (winner === 'remote' && remote.playbackPositionMs !== local.positionMs) {
            next[idx] = {
              ...local,
              positionMs: remote.playbackPositionMs,
              durationMs: remote.durationMs,
              updatedAtEpochMs: remoteMs,
            };
            changed = true;
          }
        }
      }
      return changed ? next.sort((a, b) => b.updatedAtEpochMs - a.updatedAtEpochMs).slice(0, 100) : prev;
    });
  }, [firebase.user, firebase.cloudContinueWatching, settings.activeProfileId]);

  const showToast = useCallback((message: string, tone: ToastNotice['tone'] = 'info') => {
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    setToast({ id: Date.now(), message, tone });
    toastTimerRef.current = window.setTimeout(() => setToast(null), 3400);
  }, []);

  const dismissToast = useCallback(() => {
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    setToast(null);
  }, []);

  const navigate = useCallback(
    (next: AppRoute, options?: { detailsItem?: MediaItem; resetStack?: boolean }) => {
      setStack((prev) => {
        if (options?.resetStack) {
          return [{ route: next, detailsItem: options.detailsItem ?? null }];
        }
        const top = prev[prev.length - 1];
        if (top.route === next && !options?.detailsItem) return prev;
        return [...prev, { route: next, detailsItem: options?.detailsItem ?? top.detailsItem ?? null }];
      });
      window.scrollTo({ top: 0, behavior: 'instant' as ScrollBehavior });
    },
    []
  );

  const goBack = useCallback(() => {
    setStack((prev) => (prev.length > 1 ? prev.slice(0, -1) : [{ route: 'home' }]));
  }, []);

  const openDetails = useCallback(
    (item: MediaItem) => {
      navigate('details', { detailsItem: item });
    },
    [navigate]
  );

  const updateSettings = useCallback(
    (patch: Partial<AppSettings> | ((prev: AppSettings) => AppSettings)) => {
      setSettings((prev) => {
        const next = typeof patch === 'function' ? patch(prev) : { ...prev, ...patch };
        if (settingsSyncTimerRef.current) window.clearTimeout(settingsSyncTimerRef.current);
        settingsSyncTimerRef.current = window.setTimeout(() => {
          firebase.pushSettings(next);
        }, 1500);
        return next;
      });
    },
    [firebase]
  );

  const logExtensionError = useCallback(
    (ext: Pick<ExtensionItem, 'id' | 'name'>, code: string, message: string) => {
      setErrorLogs((prev) => [
        {
          id: Date.now() + Math.floor(Math.random() * 1000),
          extensionId: ext.id,
          extensionName: ext.name,
          errorCode: code,
          message: LogRedactor.redact(message),
          timestampEpochMs: Date.now(),
        },
        ...prev,
      ]);
    },
    []
  );

  // Profiles
  const switchProfile = useCallback(
    (id: number) => {
      setProfiles((prev) => prev.map((p) => ({ ...p, isActive: p.id === id })));
      updateSettings({ activeProfileId: id });
      showToast('Profile switched', 'success');
    },
    [updateSettings, showToast]
  );

  const createProfile = useCallback(
    (name: string, colorHex: string) => {
      const trimmed = name.trim();
      if (!trimmed) return;
      const newId = Date.now();
      const newProfile: UserProfile = {
        id: newId,
        name: trimmed,
        avatarColorHex: colorHex,
        avatarGlyph: trimmed.charAt(0).toUpperCase(),
        isActive: true,
        createdAtEpochMs: Date.now(),
      };
      setProfiles((prev) => [...prev.map((p) => ({ ...p, isActive: false })), newProfile]);
      updateSettings({ activeProfileId: newId });
      showToast(`Profile "${trimmed}" created`, 'success');
    },
    [updateSettings, showToast]
  );

  const deleteProfile = useCallback(
    (id: number) => {
      setProfiles((prev) => {
        if (prev.length <= 1) return prev;
        const next = prev.filter((p) => p.id !== id);
        if (settings.activeProfileId === id && next[0]) {
          updateSettings({ activeProfileId: next[0].id });
          return next.map((p, idx) => ({ ...p, isActive: idx === 0 }));
        }
        return next;
      });
    },
    [settings.activeProfileId, updateSettings]
  );

  // Watchlist & Favorites
  const toggleWatchlist = useCallback(
    (item: MediaItem) => {
      setWatchlist((prev) => {
        const exists = prev.some((x) => x.id === item.id);
        showToast(exists ? 'Removed from Watchlist' : 'Added to Watchlist', 'success');
        firebase.pushListChange('watchlist', item, exists ? 'delete' : 'upsert');
        return exists ? prev.filter((x) => x.id !== item.id) : [item, ...prev];
      });
    },
    [showToast, firebase]
  );

  const isInWatchlist = useCallback((id: string) => watchlist.some((x) => x.id === id), [watchlist]);

  const toggleFavorite = useCallback(
    (item: MediaItem) => {
      setFavorites((prev) => {
        const exists = prev.some((x) => x.id === item.id);
        showToast(exists ? 'Removed from Favorites' : 'Saved to Favorites', 'success');
        firebase.pushListChange('favorites', item, exists ? 'delete' : 'upsert');
        return exists ? prev.filter((x) => x.id !== item.id) : [item, ...prev];
      });
    },
    [showToast, firebase]
  );

  const isFavorite = useCallback((id: string) => favorites.some((x) => x.id === id), [favorites]);

  // Watch progress & History (local every ~8s, cloud throttled to ~60s unless immediate flush)
  const savePlaybackProgress = useCallback(
    (entry: Omit<WatchProgress, 'profileId' | 'updatedAtEpochMs'>, immediate = false) => {
      if (!entry.durationMs || entry.durationMs <= 0) return;
      const now = Date.now();
      const updated: WatchProgress = {
        ...entry,
        profileId: settings.activeProfileId,
        updatedAtEpochMs: now,
      };
      setWatchProgress((prev) => {
        const keyMatches = (p: WatchProgress) =>
          p.mediaId === entry.mediaId &&
          p.profileId === settings.activeProfileId &&
          (p.seasonNumber ?? null) === (entry.seasonNumber ?? null) &&
          (p.episodeNumber ?? null) === (entry.episodeNumber ?? null);
        return [updated, ...prev.filter((p) => !keyMatches(p))].slice(0, 100);
      });
      const syncKey = `${entry.mediaId}_${entry.seasonNumber ?? 'm'}_${entry.episodeNumber ?? '0'}`;
      const lastMs = lastCloudProgressSyncRef.current[syncKey] ?? 0;
      if (immediate || now - lastMs >= 60_000) {
        lastCloudProgressSyncRef.current[syncKey] = now;
        firebase.pushProgressEntry(updated, playbackSessionIdRef.current);
      }
    },
    [settings.activeProfileId, firebase]
  );

  const getMediaProgress = useCallback(
    (mediaId: string, season?: number | null, episode?: number | null) =>
      watchProgress.find(
        (p) =>
          p.mediaId === mediaId &&
          p.profileId === settings.activeProfileId &&
          (season === undefined ? true : (p.seasonNumber ?? null) === (season ?? null)) &&
          (episode === undefined ? true : (p.episodeNumber ?? null) === (episode ?? null))
      ),
    [watchProgress, settings.activeProfileId]
  );

  const removeProgress = useCallback(
    (mediaId: string) => {
      setWatchProgress((prev) => prev.filter((p) => p.mediaId !== mediaId));
      firebase.pushRemoveProgress(mediaId);
    },
    [firebase]
  );

  const markWatched = useCallback(
    (item: MediaItem) => {
      setHistory((prev) => [item, ...prev.filter((x) => x.id !== item.id)]);
      firebase.pushListChange('watchHistory', item, 'upsert');
      showToast('Marked as watched', 'success');
    },
    [showToast, firebase]
  );

  const clearHistory = useCallback(() => {
    setHistory([]);
    showToast('History cleared');
  }, [showToast]);

  // Search history
  const addSearchHistory = useCallback(
    (query: string) => {
      const trimmed = query.trim();
      if (!trimmed) return;
      setSearchHistory((prev) => [trimmed, ...prev.filter((q) => q.toLowerCase() !== trimmed.toLowerCase())].slice(0, 16));
      firebase.pushSearch(trimmed, 'upsert');
    },
    [firebase]
  );

  const removeSearchHistory = useCallback(
    (query: string) => {
      setSearchHistory((prev) => prev.filter((q) => q !== query));
      firebase.pushSearch(query, 'delete');
    },
    [firebase]
  );

  const clearSearchHistory = useCallback(() => setSearchHistory([]), []);

  // Extensions
  const installExtension = useCallback(
    (preview: ExtensionInstallPreview) => {
      setExtensions((prev) => {
        const filtered = prev.filter((e) => e.id !== preview.id && e.sourceUrl !== preview.url);
        const newItem: ExtensionItem = {
          id: preview.id,
          name: preview.name,
          version: preview.version,
          kind: preview.detectedKind,
          description: preview.description,
          logoUrl: preview.logoUrl ?? null,
          sourceUrl: preview.url,
          enabled: true,
          priority: Math.max(10, ...prev.map((p) => p.priority), 0) + 10,
          providerCount: preview.providerNames?.length ?? 1,
          supportedTypes: preview.supportedTypes,
          supportedResources: preview.supportedResources,
          idPrefixes: preview.idPrefixes ?? [],
          catalogs: preview.catalogs ?? [],
          requiredPermissions: preview.requiredPermissions,
          configurable: Boolean(preview.configurable),
          configurationRequired: Boolean(preview.configurationRequired),
          status:
            preview.detectedKind === ExtensionKind.CLOUDSTREAM_COMPAT
              ? ExtensionStatus.UNSUPPORTED
              : ExtensionStatus.HEALTHY,
          lastUpdatedEpochMs: Date.now(),
          lastCheckedEpochMs: Date.now(),
        };
        firebase.pushAddon(newItem);
        return [...filtered, newItem].sort((a, b) => b.priority - a.priority);
      });
      showToast(`Installed ${preview.name}`, 'success');
    },
    [showToast, firebase]
  );

  const toggleExtension = useCallback(
    (id: string) => {
      setExtensions((prev) => {
        const next = prev.map((e) =>
          e.id === id
            ? {
                ...e,
                enabled: !e.enabled,
                status: !e.enabled ? ExtensionStatus.HEALTHY : ExtensionStatus.DISABLED,
              }
            : e
        );
        const changed = next.find((e) => e.id === id);
        if (changed) firebase.pushAddon(changed);
        return next;
      });
    },
    [firebase]
  );

  const moveExtensionPriority = useCallback(
    (id: string, direction: 'up' | 'down') => {
      setExtensions((prev) => {
        const sorted = [...prev].sort((a, b) => b.priority - a.priority);
        const idx = sorted.findIndex((e) => e.id === id);
        if (idx < 0) return prev;
        const targetIdx = direction === 'up' ? idx - 1 : idx + 1;
        if (targetIdx < 0 || targetIdx >= sorted.length) return prev;
        const temp = sorted[idx];
        sorted[idx] = sorted[targetIdx];
        sorted[targetIdx] = temp;
        const reordered = sorted.map((item, i) => ({ ...item, priority: (sorted.length - i) * 10 }));
        const moved = reordered.find((e) => e.id === id);
        const swapped = reordered.find((e) => e.id === temp.id);
        if (moved) firebase.pushAddon(moved);
        if (swapped) firebase.pushAddon(swapped);
        return reordered;
      });
    },
    [firebase]
  );

  const refreshExtension = useCallback(
    async (id: string) => {
      const target = extensions.find((e) => e.id === id);
      if (!target) return;
      const started = Date.now();
      try {
        const preview = await inspectExtensionUrl(
          target.sourceUrl,
          [],
          [],
          settings.allowLocalNetworkServers
        );
        const latency = Date.now() - started;
        setExtensions((prev) =>
          prev.map((e) =>
            e.id === id
              ? {
                  ...e,
                  name: preview.name,
                  version: preview.version,
                  description: preview.description,
                  supportedTypes: preview.supportedTypes,
                  supportedResources: preview.supportedResources,
                  idPrefixes: preview.idPrefixes ?? [],
                  catalogs: preview.catalogs ?? [],
                  providerCount: preview.providerNames?.length ?? 1,
                  status:
                    e.kind === ExtensionKind.CLOUDSTREAM_COMPAT
                      ? ExtensionStatus.UNSUPPORTED
                      : e.enabled
                      ? ExtensionStatus.HEALTHY
                      : ExtensionStatus.DISABLED,
                  availableUpdateVersion: preview.version !== e.version ? preview.version : null,
                  lastCheckedEpochMs: Date.now(),
                  lastSuccessEpochMs: Date.now(),
                  responseTimeMs: latency,
                  lastError: null,
                }
              : e
          )
        );
        showToast(`${target.name} verified (${latency}ms)`, 'success');
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Health check failed';
        logExtensionError(target, 'REFRESH_FAILED', msg);
        setExtensions((prev) =>
          prev.map((e) =>
            e.id === id
              ? {
                  ...e,
                  status: ExtensionStatus.UNAVAILABLE,
                  lastCheckedEpochMs: Date.now(),
                  lastError: LogRedactor.redact(msg),
                }
              : e
          )
        );
        showToast(`${target.name}: ${msg}`, 'error');
      }
    },
    [extensions, settings.allowLocalNetworkServers, logExtensionError, showToast]
  );

  const refreshAllExtensions = useCallback(async () => {
    for (const ext of extensions.filter((e) => e.enabled && e.kind !== ExtensionKind.M3U_PLAYLIST && e.kind !== ExtensionKind.XMLTV_EPG)) {
      await refreshExtension(ext.id);
    }
  }, [extensions, refreshExtension]);

  const removeExtension = useCallback(
    (id: string) => {
      setExtensions((prev) => prev.filter((e) => e.id !== id));
      firebase.pushRemoveAddon(id);
      showToast('Extension removed');
    },
    [showToast, firebase]
  );

  const clearErrorLogs = useCallback(() => setErrorLogs([]), []);

  // Live TV & Sports
  const addM3uPlaylist = useCallback(
    async (name: string, m3uUrl: string, epgUrl?: string): Promise<number> => {
      const playlistId = `pl_${Date.now()}`;
      const resp = await proxyFetch(m3uUrl.trim(), { allowLan: settings.allowLocalNetworkServers });
      if (!resp.ok) throw new Error(`Playlist HTTP ${resp.status}`);
      let channels = parseM3uPlaylist(playlistId, resp.text);
      if (channels.length === 0) {
        throw new Error('No playable HTTP/HLS channels found in M3U playlist.');
      }

      if (epgUrl?.trim()) {
        try {
          const epgResp = await proxyFetch(epgUrl.trim(), { allowLan: settings.allowLocalNetworkServers });
          if (epgResp.ok) {
            const programs = parseXmlTvEpg(epgResp.text);
            const now = Date.now();
            channels = channels.map((ch) => {
              if (!ch.epgChannelId) return ch;
              const matches = programs
                .filter((p) => p.channelId.toLowerCase() === ch.epgChannelId!.toLowerCase())
                .sort((a, b) => a.startEpochMs - b.startEpochMs);
              const nowPlaying = matches.find((p) => p.startEpochMs <= now && p.endEpochMs > now) ?? null;
              const nextProgram = matches.find((p) => p.startEpochMs > now) ?? null;
              return { ...ch, nowPlaying, nextProgram };
            });
          }
        } catch {
          // EPG is optional
        }
      }

      const playlist: LiveTvPlaylist = {
        id: playlistId,
        name: name.trim() || 'M3U Playlist',
        url: m3uUrl.trim(),
        epgUrl: epgUrl?.trim() || null,
        channelCount: channels.length,
        addedAtEpochMs: Date.now(),
      };
      setLiveTvPlaylists((prev) => [playlist, ...prev]);
      setLiveTvChannels((prev) => [...prev, ...channels]);
      showToast(`Imported ${channels.length} channels from ${playlist.name}`, 'success');
      return channels.length;
    },
    [settings.allowLocalNetworkServers, showToast]
  );

  const removeM3uPlaylist = useCallback(
    (playlistId: string) => {
      setLiveTvPlaylists((prev) => prev.filter((p) => p.id !== playlistId));
      setLiveTvChannels((prev) => prev.filter((c) => c.playlistId !== playlistId));
      showToast('Playlist removed');
    },
    [showToast]
  );

  const toggleLiveFav = useCallback((channelId: string) => {
    setLiveFavIds((prev) =>
      prev.includes(channelId) ? prev.filter((id) => id !== channelId) : [...prev, channelId]
    );
  }, []);

  // Sports matches are populated live from configured sports add-ons (e.g. Sports Streams)
  // Auto-seed built-in M3U Live TV playlists once if not already loaded
  useEffect(() => {
    if (m3uSeededRef.current) return;
    m3uSeededRef.current = true;
    const existingUrls = new Set(liveTvPlaylists.map((p) => p.url.trim().toLowerCase()));
    const missing = BUILTIN_M3U_PLAYLISTS.filter((b) => !existingUrls.has(b.url.toLowerCase()));
    if (missing.length === 0) return;

    (async () => {
      for (const seed of missing) {
        try {
          const resp = await proxyFetch(seed.url, {
            allowLan: settings.allowLocalNetworkServers,
            timeoutMs: 12000,
          });
          if (!resp.ok) continue;
          const channels = parseM3uPlaylist(seed.id, resp.text).map((ch) => ({
            ...ch,
            language: ch.language ?? seed.defaultLanguage,
          }));
          if (channels.length === 0) continue;
          const playlist: LiveTvPlaylist = {
            id: seed.id,
            name: seed.name,
            url: seed.url,
            epgUrl: null,
            channelCount: channels.length,
            addedAtEpochMs: Date.now(),
          };
          setLiveTvPlaylists((prev) =>
            prev.some((p) => p.id === seed.id || p.url.toLowerCase() === seed.url.toLowerCase())
              ? prev
              : [...prev, playlist]
          );
          setLiveTvChannels((prev) => {
            const existingIds = new Set(prev.map((c) => c.id));
            return [...prev, ...channels.filter((c) => !existingIds.has(c.id))];
          });
        } catch {
          // Silently skip unreachable playlist during background seed
        }
      }
    })();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const toggleMatchReminder = useCallback(
    (matchId: string) => {
      setMatchReminders((prev) => {
        const has = prev.includes(matchId);
        showToast(has ? 'Reminder removed' : 'Match reminder set', 'success');
        return has ? prev.filter((id) => id !== matchId) : [...prev, matchId];
      });
    },
    [showToast]
  );

  // Downloads (honest browser queue / real anchor trigger for direct HTTPS links)
  const queueDownload = useCallback(
    (media: MediaItem, stream: StreamSource, episode?: EpisodeItem | null) => {
      if (!stream.url) {
        showToast('Only direct HTTP/MP4 links can be downloaded in browser.', 'error');
        return;
      }
      const id = `dl_${stream.id}`;
      const newItem: DownloadItem = {
        id,
        mediaId: media.id,
        title: media.title,
        subtitle: episode ? `S${episode.seasonNumber}E${episode.episodeNumber} · ${episode.title}` : stream.providerName,
        posterUrl: media.posterUrl ?? null,
        url: stream.url,
        quality: stream.resolution ?? stream.format,
        state: DownloadState.QUEUED,
        progressPercent: 0,
        bytesDownloaded: 0,
        totalBytes: stream.fileSizeBytes ?? 0,
        speedBytesPerSec: 0,
        subtitleUrl: stream.subtitles?.[0]?.url ?? null,
        createdAtEpochMs: Date.now(),
      };
      setDownloads((prev) => [newItem, ...prev.filter((d) => d.id !== id)]);
      showToast('Added to Downloads queue', 'success');
    },
    [showToast]
  );

  const updateDownloadState = useCallback((id: string, state: DownloadState) => {
    setDownloads((prev) => prev.map((d) => (d.id === id ? { ...d, state } : d)));
  }, []);

  const removeDownload = useCallback((id: string) => {
    setDownloads((prev) => prev.filter((d) => d.id !== id));
  }, []);

  const clearCompletedDownloads = useCallback(() => {
    setDownloads((prev) => prev.filter((d) => d.state !== DownloadState.COMPLETED));
  }, []);

  // Personal Servers & API Secrets
  const setApiSecret = useCallback(
    (key: string, value: string) => {
      const trimmed = value.trim();
      if (!trimmed) return;
      setApiSecrets((prev) => ({ ...prev, [key]: trimmed }));
      showToast('Key saved locally', 'success');
    },
    [showToast]
  );

  const clearApiSecret = useCallback(
    (key: string) => {
      setApiSecrets((prev) => {
        const next = { ...prev };
        delete next[key];
        return next;
      });
      showToast('Key cleared');
    },
    [showToast]
  );

  const addPersonalServer = useCallback(
    (server: Omit<PersonalServerConfig, 'id'>, token: string) => {
      const id = `srv_${Date.now()}`;
      setPersonalServers((prev) => [...prev, { ...server, id }]);
      if (token.trim()) {
        setApiSecrets((prev) => ({ ...prev, [`server_${id}`]: token.trim() }));
      }
      showToast(`${server.name} saved`, 'success');
    },
    [showToast]
  );

  const removePersonalServer = useCallback((id: string) => {
    setPersonalServers((prev) => prev.filter((s) => s.id !== id));
    setApiSecrets((prev) => {
      const next = { ...prev };
      delete next[`server_${id}`];
      return next;
    });
  }, []);

  // Fetch Home Feed from ALL enabled built-in/custom catalog add-ons + AniList + optional TMDB
  const refreshHomeFeed = useCallback(async () => {
    setHomeLoading(true);
    setHomeError(null);
    const tmdbKey = apiSecrets.tmdb?.trim();
    const sections: Partial<Record<HomeSectionType, MediaItem[]>> = {};
    const collected: MediaItem[] = [];
    const appendToSection = (type: HomeSectionType, items: MediaItem[]) => {
      if (!items.length) return;
      sections[type] = dedupeMedia([...(sections[type] ?? []), ...items]);
    };

    try {
      const tasks: Array<Promise<void>> = [];
      const allowLan = settings.allowLocalNetworkServers;
      const timeoutMs = Math.max(8000, settings.providerTimeoutSeconds * 1000);

      // Live AniList trending anime (zero API key required)
      tasks.push(
        fetchAniList({ sort: 'TRENDING_DESC', perPage: 16 })
          .then((items) => {
            if (items.length) {
              appendToSection(HomeSectionType.TRENDING_ANIME, items);
              collected.push(...items);
            }
          })
          .catch(() => {})
      );

      const catalogAddons = extensions
        .filter((e) => e.enabled && e.supportedResources.some((r) => r.toLowerCase() === 'catalog'))
        .sort((a, b) => b.priority - a.priority);

      const handledIds = new Set<string>();
      const findAddon = (id: string) => catalogAddons.find((a) => a.id === id);

      // 1. Nuvio Regional Catalog · Tamil (real TMDB-powered Tamil movies & series!)
      const nuvioTamil = findAddon('org.nuvio.regionalcatalog');
      if (nuvioTamil) {
        handledIds.add(nuvioTamil.id);
        const taHints = { audioVerification: AudioVerificationState.VERIFIED_ORIGINAL_TAMIL, originCategory: ContentOrigin.ORIGINAL_TAMIL };
        const taSeriesHints = { audioVerification: AudioVerificationState.VERIFIED_ORIGINAL_TAMIL, originCategory: ContentOrigin.TAMIL_WEB_SERIES };
        tasks.push(
          fetchStremioCatalog(nuvioTamil, 'movie', 'regional.movie.ta.popular', { allowLan, timeoutMs, hints: taHints })
            .then((items) => {
              appendToSection(HomeSectionType.TRENDING_TAMIL_NADU, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(nuvioTamil, 'movie', 'regional.movie.ta.new', { allowLan, timeoutMs, hints: taHints })
            .then((items) => {
              appendToSection(HomeSectionType.TAMIL_OTT_RELEASES, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(nuvioTamil, 'movie', 'regional.movie.ta.top_rated', { allowLan, timeoutMs, hints: taHints })
            .then((items) => {
              appendToSection(HomeSectionType.TOP_RATED_IMDB, items.slice(0, 12));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(nuvioTamil, 'series', 'regional.series.ta.popular', { allowLan, timeoutMs, hints: taSeriesHints })
            .then((items) => {
              appendToSection(HomeSectionType.POPULAR_TAMIL_WEB_SERIES, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
      }

      // 2. Seetiyo (Tamil movies, OTT, Tamil dubbed, animation, series)
      const seetiyo = findAddon('community.seetiyo');
      if (seetiyo) {
        handledIds.add(seetiyo.id);
        const taHints = { audioVerification: AudioVerificationState.VERIFIED_ORIGINAL_TAMIL, originCategory: ContentOrigin.ORIGINAL_TAMIL };
        const dubHints = { audioVerification: AudioVerificationState.VERIFIED_DUBBED_TAMIL, originCategory: ContentOrigin.TAMIL_DUBBED_HOLLYWOOD };
        const dubAnimeHints = { audioVerification: AudioVerificationState.VERIFIED_DUBBED_TAMIL, originCategory: ContentOrigin.TAMIL_DUBBED_ANIME };
        tasks.push(
          fetchStremioCatalog(seetiyo, 'movie', 'ta_latest', { allowLan, timeoutMs, hints: taHints })
            .then((items) => {
              appendToSection(HomeSectionType.LATEST_TAMIL_MOVIES, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(seetiyo, 'movie', 'ta_mixed_dubbed', { allowLan, timeoutMs, hints: dubHints })
            .then((items) => {
              appendToSection(HomeSectionType.TAMIL_DUBBED_HOLLYWOOD, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(seetiyo, 'movie', 'ta_mixed_dubbed_animation', { allowLan, timeoutMs, hints: dubAnimeHints })
            .then((items) => {
              appendToSection(HomeSectionType.TAMIL_DUBBED_ANIME, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(seetiyo, 'movie', 'ta_browse_ott_movies', { allowLan, timeoutMs, hints: taHints })
            .then((items) => {
              appendToSection(HomeSectionType.TAMIL_OTT_RELEASES, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
      }

      // 3. InMax (Recent Tamil / Indian multi-language movies)
      const inmax = findAddon('org.tamilmv.recent');
      if (inmax) {
        handledIds.add(inmax.id);
        tasks.push(
          fetchStremioCatalog(inmax, 'movie', 'tamilmv-now', {
            allowLan,
            timeoutMs,
            hints: { audioVerification: AudioVerificationState.VERIFIED_ORIGINAL_TAMIL, originCategory: ContentOrigin.ORIGINAL_TAMIL },
          })
            .then((items) => {
              appendToSection(HomeSectionType.RECENTLY_ADDED, items.slice(0, 24));
              collected.push(...items);
            })
            .catch(() => {})
        );
      }

      // 4. IndiaStreams (Trending movies & series in India)
      const indiaStreams = findAddon('in.rdata.indiastreams');
      if (indiaStreams) {
        handledIds.add(indiaStreams.id);
        tasks.push(
          fetchStremioCatalog(indiaStreams, 'movie', 'trendingmovies', { allowLan, timeoutMs })
            .then((items) => {
              appendToSection(HomeSectionType.NEW_RELEASES, items.slice(0, 20));
              collected.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(indiaStreams, 'series', 'trendingtv', { allowLan, timeoutMs })
            .then((items) => {
              appendToSection(HomeSectionType.RECOMMENDED_FOR_YOU, items.slice(0, 20));
              collected.push(...items);
            })
            .catch(() => {})
        );
      }

      // 5. Cinemeta (Popular global movies/series + genres)
      const cinemeta = findAddon('com.linvo.cinemeta');
      if (cinemeta) {
        handledIds.add(cinemeta.id);
        tasks.push(
          fetchStremioCatalog(cinemeta, 'movie', 'top', { allowLan, timeoutMs })
            .then((items) => {
              if (items.length) {
                appendToSection(HomeSectionType.NEW_RELEASES, items.slice(0, 20));
                const sortedByRating = [...items]
                  .filter((i) => (i.ratings?.imdb ?? 0) > 0)
                  .sort((a, b) => (b.ratings?.imdb ?? 0) - (a.ratings?.imdb ?? 0));
                appendToSection(HomeSectionType.TOP_RATED_IMDB, sortedByRating.slice(0, 18));
                const action = items.filter((i) => i.genres?.some((g) => /action|adventure/i.test(g)));
                if (action.length >= 4) appendToSection(HomeSectionType.ACTION_ADVENTURE, action);
                const scifi = items.filter((i) => i.genres?.some((g) => /sci-?fi|science/i.test(g)));
                if (scifi.length >= 3) appendToSection(HomeSectionType.SCIENCE_FICTION, scifi);
                const horror = items.filter((i) => i.genres?.some((g) => /horror|thriller/i.test(g)));
                if (horror.length >= 3) appendToSection(HomeSectionType.HORROR_THRILLER, horror);
                collected.push(...items);
              }
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(cinemeta, 'series', 'top', { allowLan, timeoutMs })
            .then((items) => {
              if (items.length) {
                appendToSection(HomeSectionType.RECOMMENDED_FOR_YOU, items.slice(0, 20));
                collected.push(...items);
              }
            })
            .catch(() => {})
        );
      }

      // 6. Sports Streams add-on (real live sports channels/fixtures)
      const sportsAddon = findAddon('community.sports.fly');
      if (sportsAddon) {
        handledIds.add(sportsAddon.id);
        tasks.push(
          fetchStremioCatalog(sportsAddon, 'sport', 'sports_live', { allowLan, timeoutMs })
            .then((items) => {
              if (items.length) {
                const liveHome = items.map((i) => ({ ...i, type: MediaType.SPORTS, isLive: true }));
                appendToSection(HomeSectionType.LIVE_SPORTS_NOW, liveHome.slice(0, 16));
                const mappedMatches: SportsMatch[] = items.map((m) => ({
                  id: m.id,
                  category: /cricket/i.test(m.title)
                    ? SportCategory.CRICKET
                    : /football|soccer/i.test(m.title)
                    ? SportCategory.FOOTBALL
                    : /f1|formula/i.test(m.title)
                    ? SportCategory.FORMULA_1
                    : /ufc|mma/i.test(m.title)
                    ? SportCategory.UFC
                    : /wwe/i.test(m.title)
                    ? SportCategory.WWE
                    : /tennis/i.test(m.title)
                    ? SportCategory.TENNIS
                    : /nba|basketball/i.test(m.title)
                    ? SportCategory.BASKETBALL
                    : SportCategory.OTHER,
                  tournament: m.sourceName || 'Sports Streams',
                  title: m.title,
                  homeTeam: m.title,
                  awayTeam: '',
                  homeLogoUrl: m.posterUrl ?? null,
                  startTimeEpochMs: Date.now(),
                  status: MatchStatus.LIVE,
                  statusVerified: true,
                  availableLanguages: [],
                  hasTamilCommentary: /tamil/i.test(m.title),
                  sourceAddonId: sportsAddon.id,
                  streamType: 'sport',
                  streams: [],
                }));
                setSportsMatches(mappedMatches);
                collected.push(...liveHome);
              }
            })
            .catch(() => {})
        );
      }

      // 7. Generic fallback for any user-added custom Stremio catalog add-on
      const customCatalogAddons = catalogAddons.filter(
        (a) =>
          !handledIds.has(a.id) &&
          a.id !== 'com.cncverse.stremiobridge.p0w1h8kl2m1r1eu' &&
          a.id !== 'com.bingecat.nuvio' &&
          a.catalogs &&
          a.catalogs.length > 0
      );
      for (const addon of customCatalogAddons.slice(0, 3)) {
        const firstMovieCat = addon.catalogs?.find(
          (c) =>
            (c.type === 'movie' || c.type === 'series') &&
            !(c.extra ?? []).some((x) => x.isRequired)
        );
        if (firstMovieCat) {
          tasks.push(
            fetchStremioCatalog(addon, firstMovieCat.type, firstMovieCat.id, { allowLan, timeoutMs })
              .then((items) => {
                if (items.length) {
                  appendToSection(HomeSectionType.RECENTLY_ADDED, items.slice(0, 12));
                  collected.push(...items);
                }
              })
              .catch(() => {})
          );
        }
      }

      // 8. Optional live TMDB Tamil & global rows when user configures TMDB API key
      if (tmdbKey) {
        const tmdbJobs: Array<[HomeSectionType, string, MediaType | null, ContentOrigin]> = [
          [HomeSectionType.TRENDING_TAMIL_NADU, '/discover/movie?with_original_language=ta&sort_by=popularity.desc&region=IN', MediaType.MOVIE, ContentOrigin.ORIGINAL_TAMIL],
          [HomeSectionType.LATEST_TAMIL_MOVIES, '/discover/movie?with_original_language=ta&sort_by=primary_release_date.desc&vote_count.gte=1', MediaType.MOVIE, ContentOrigin.ORIGINAL_TAMIL],
          [HomeSectionType.POPULAR_TAMIL_WEB_SERIES, '/discover/tv?with_original_language=ta&sort_by=popularity.desc', MediaType.SERIES, ContentOrigin.TAMIL_WEB_SERIES],
          [HomeSectionType.KOREAN_DRAMAS, '/discover/tv?with_original_language=ko&sort_by=popularity.desc', MediaType.SERIES, ContentOrigin.KOREAN_DRAMA],
          [HomeSectionType.UPCOMING_MOVIES, '/movie/upcoming?region=IN', MediaType.MOVIE, ContentOrigin.INTERNATIONAL_MOVIE],
          [HomeSectionType.HORROR_THRILLER, '/discover/movie?with_genres=27,53&sort_by=popularity.desc', MediaType.MOVIE, ContentOrigin.INTERNATIONAL_MOVIE],
          [HomeSectionType.SCIENCE_FICTION, '/discover/movie?with_genres=878&sort_by=popularity.desc', MediaType.MOVIE, ContentOrigin.INTERNATIONAL_MOVIE],
          [HomeSectionType.ACTION_ADVENTURE, '/discover/movie?with_genres=28,12&sort_by=popularity.desc', MediaType.MOVIE, ContentOrigin.INTERNATIONAL_MOVIE],
        ];
        for (const [sec, path, type, origin] of tmdbJobs) {
          tasks.push(
            fetchTmdbList(path, tmdbKey, type, origin)
              .then((items) => {
                if (items.length) {
                  appendToSection(sec, items);
                  collected.push(...items);
                }
              })
              .catch(() => {})
          );
        }
      }

      await Promise.all(tasks);

      const heroPool = dedupeMedia([
        ...(sections[HomeSectionType.TRENDING_TAMIL_NADU] ?? []),
        ...(sections[HomeSectionType.LATEST_TAMIL_MOVIES] ?? []),
        ...(sections[HomeSectionType.NEW_RELEASES] ?? []),
        ...(sections[HomeSectionType.TRENDING_ANIME] ?? []),
      ]).filter((i) => i.backdropUrl || i.posterUrl);

      setHomeFeed({
        heroItems: heroPool.slice(0, 8),
        sections,
        hasConfiguredCatalogSources: catalogAddons.length > 0 || Boolean(tmdbKey),
        statusNotice: tmdbKey
          ? null
          : 'Loaded live catalogs from built-in Tamil & global providers. Add an optional TMDB key in Integrations for cast, crew, and K-Drama rows.',
      });
      setCatalogCache(dedupeMedia(collected));
      if (collected.length === 0) {
        setHomeError('Could not load live catalogs. Check your connection or add-on health in Extensions.');
      }
    } catch (err) {
      setHomeError(err instanceof Error ? err.message : 'Failed to load discovery feed');
    } finally {
      setHomeLoading(false);
    }
  }, [apiSecrets.tmdb, extensions, settings.allowLocalNetworkServers, settings.providerTimeoutSeconds]);

  useEffect(() => {
    refreshHomeFeed();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [apiSecrets.tmdb]);

  // Enrich Details on demand
  const enrichMediaDetails = useCallback(
    async (item: MediaItem): Promise<MediaItem> => {
      let enriched = { ...item };
      const tmdbKey = apiSecrets.tmdb?.trim();
      if (tmdbKey && item.tmdbId) {
        try {
          const fresh = await fetchTmdbDetails(item.tmdbId, item.type === MediaType.SERIES, tmdbKey);
          enriched = { ...enriched, ...fresh, ratings: { ...enriched.ratings, ...fresh.ratings } };
        } catch {
          // keep base item
        }
      } else if (item.id.startsWith('tt')) {
        const metaAddons = extensions
          .filter((e) => e.enabled && e.supportedResources.some((r) => r.toLowerCase() === 'meta'))
          .sort((a, b) => b.priority - a.priority);
        const typeStr = item.type === MediaType.SERIES ? 'series' : 'movie';
        for (const addon of metaAddons.slice(0, 2)) {
          try {
            const fresh = await fetchStremioMeta(addon, typeStr, item.id, settings.allowLocalNetworkServers);
            if (fresh) {
              enriched = {
                ...enriched,
                ...fresh,
                posterUrl: fresh.posterUrl || enriched.posterUrl,
                backdropUrl: fresh.backdropUrl || enriched.backdropUrl,
                ratings: { ...enriched.ratings, ...fresh.ratings },
              };
              break;
            }
          } catch {
            // try next meta addon
          }
        }
      }

      const mdbKey = apiSecrets.mdblist?.trim();
      const imdbId = enriched.imdbId || (enriched.id.startsWith('tt') ? enriched.id : null);
      if (mdbKey && imdbId) {
        const mdbRatings = await fetchMdbListRatings(imdbId, mdbKey);
        if (mdbRatings) {
          enriched.ratings = { ...enriched.ratings, ...mdbRatings };
        }
      }
      return enriched;
    },
    [apiSecrets.tmdb, apiSecrets.mdblist, extensions, settings.allowLocalNetworkServers]
  );

  // Stream sheet & multi-provider fetch
  const openStreamSheet = useCallback(
    (media: MediaItem, episode?: EpisodeItem | null, preloadedStreams?: StreamSource[]) => {
      setStreamSheetTarget({ media, episode: episode ?? null, preloadedStreams });
    },
    []
  );

  const closeStreamSheet = useCallback(() => setStreamSheetTarget(null), []);

  const fetchStreamsForTarget = useCallback(
    async (
      media: MediaItem,
      episode: EpisodeItem | null | undefined,
      onProgress: (providerId: string, status: 'loading' | 'done' | 'error', count: number, error?: string) => void,
      onStreams: (streams: StreamSource[]) => void
    ) => {
      const typeStr =
        media.extraMetadata?.stremio_raw_type ||
        (media.type === MediaType.SPORTS
          ? 'sport'
          : media.type === MediaType.LIVE_TV || media.type === MediaType.CHANNEL
          ? 'tv'
          : media.type === MediaType.SERIES || media.type === MediaType.ANIME
          ? 'series'
          : 'movie');
      const baseId = media.imdbId || media.id;
      const videoId =
        episode && typeStr === 'series'
          ? episode.id.includes(':')
            ? episode.id
            : `${baseId}:${episode.seasonNumber}:${episode.episodeNumber}`
          : baseId;

      const streamAddons = extensions
        .filter((e) => addonSupportsResource(e, 'stream', typeStr, videoId))
        .sort((a, b) => b.priority - a.priority);

      const collected: StreamSource[] = [];
      await Promise.all(
        streamAddons.map(async (addon) => {
          onProgress(addon.id, 'loading', 0);
          try {
            const streams = await fetchStremioStreams(
              addon,
              typeStr,
              videoId,
              settings.allowLocalNetworkServers,
              settings.providerTimeoutSeconds * 1000
            );
            collected.push(...streams);
            onProgress(addon.id, 'done', streams.length);
            onStreams([...collected]);
          } catch (err) {
            const msg = err instanceof Error ? err.message : 'Failed';
            onProgress(addon.id, 'error', 0, msg);
          }
        })
      );
      onStreams([...collected]);
    },
    [extensions, settings.allowLocalNetworkServers, settings.providerTimeoutSeconds]
  );

  const fetchSubtitlesForTarget = useCallback(
    async (media: MediaItem, episode?: EpisodeItem | null) => {
      const typeStr = media.type === MediaType.SERIES || media.type === MediaType.ANIME ? 'series' : 'movie';
      const baseId = media.imdbId || media.id;
      const videoId =
        episode && typeStr === 'series'
          ? episode.id.includes(':')
            ? episode.id
            : `${baseId}:${episode.seasonNumber}:${episode.episodeNumber}`
          : baseId;

      const subAddons = extensions.filter((e) => addonSupportsResource(e, 'subtitles', typeStr, videoId));
      const all = await Promise.all(
        subAddons.map((addon) =>
          fetchStremioSubtitles(addon, typeStr, videoId, settings.allowLocalNetworkServers).catch(() => [])
        )
      );
      return all.flat();
    },
    [extensions, settings.allowLocalNetworkServers]
  );

  // Player controls
  const startPlayback = useCallback(
    (playback: ActivePlayback) => {
      playbackSessionIdRef.current = `sess_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
      setStreamSheetTarget(null);
      setActivePlayback(playback);
      navigate('player');
    },
    [navigate]
  );

  const closePlayback = useCallback(() => {
    setActivePlayback(null);
    goBack();
  }, [goBack]);

  // Backups
  const exportFullBackupJson = useCallback(() => {
    return JSON.stringify(
      buildFullBackup({ settings, profiles, watchlist, favorites, watchProgress, extensions }),
      null,
      2
    );
  }, [settings, profiles, watchlist, favorites, watchProgress, extensions]);

  const downloadFullBackup = useCallback(() => {
    downloadJsonFile(
      `noir-backup-${new Date().toISOString().slice(0, 10)}.json`,
      buildFullBackup({ settings, profiles, watchlist, favorites, watchProgress, extensions })
    );
    showToast('Backup file downloaded', 'success');
  }, [settings, profiles, watchlist, favorites, watchProgress, extensions, showToast]);

  const restoreFullBackupJson = useCallback(
    (raw: string): { ok: boolean; message: string } => {
      try {
        const payload = JSON.parse(raw) as BackupPayload;
        if (payload.settings) {
          setSettings((prev) => ({
            ...prev,
            ...payload.settings,
            subtitleStyle: { ...prev.subtitleStyle, ...(payload.settings.subtitleStyle ?? {}) },
            videoEnhancement: { ...prev.videoEnhancement, ...(payload.settings.videoEnhancement ?? {}) },
          }));
        }
        if (Array.isArray(payload.profiles) && payload.profiles.length > 0) {
          setProfiles(payload.profiles);
        }
        if (Array.isArray(payload.watchProgress)) {
          setWatchProgress(payload.watchProgress);
        }
        showToast('Backup restored successfully', 'success');
        return { ok: true, message: 'Settings, profiles, and progress restored.' };
      } catch (err) {
        return { ok: false, message: err instanceof Error ? err.message : 'Invalid backup JSON' };
      }
    },
    [showToast]
  );

  const exportExtensionConfigJson = useCallback(() => {
    return JSON.stringify(buildExtensionConfigBackup(extensions), null, 2);
  }, [extensions]);

  const importExtensionConfigJson = useCallback(
    async (raw: string): Promise<{ ok: boolean; message: string }> => {
      try {
        const cfg = JSON.parse(raw) as {
          stremioUrls?: string[];
          nuvioRepoUrls?: string[];
          m3uUrls?: string[];
        };
        const urls = [...(cfg.stremioUrls ?? []), ...(cfg.nuvioRepoUrls ?? [])];
        let added = 0;
        for (const u of urls) {
          try {
            const preview = await inspectExtensionUrl(
              u,
              extensions.map((e) => e.sourceUrl),
              extensions.map((e) => e.id),
              settings.allowLocalNetworkServers
            );
            installExtension(preview);
            added++;
          } catch {
            // skip failing URL
          }
        }
        return { ok: true, message: `Imported ${added} of ${urls.length} extensions.` };
      } catch (err) {
        return { ok: false, message: err instanceof Error ? err.message : 'Invalid config JSON' };
      }
    },
    [extensions, settings.allowLocalNetworkServers, installExtension]
  );

  const value: AppContextValue = {
    route,
    canGoBack: stack.length > 1,
    navigate,
    goBack,
    detailsItem,
    openDetails,
    enrichMediaDetails,
    settings,
    updateSettings,
    profiles,
    activeProfile,
    switchProfile,
    createProfile,
    deleteProfile,
    watchlist,
    toggleWatchlist,
    isInWatchlist,
    favorites,
    toggleFavorite,
    isFavorite,
    watchProgress,
    savePlaybackProgress,
    getMediaProgress,
    removeProgress,
    history,
    markWatched,
    clearHistory,
    searchHistory,
    addSearchHistory,
    removeSearchHistory,
    clearSearchHistory,
    extensions,
    errorLogs,
    installExtension,
    toggleExtension,
    moveExtensionPriority,
    refreshExtension,
    refreshAllExtensions,
    removeExtension,
    clearErrorLogs,
    logExtensionError,
    liveTvPlaylists,
    liveTvChannels,
    liveFavIds,
    addM3uPlaylist,
    removeM3uPlaylist,
    toggleLiveFav,
    sportsMatches,
    matchReminders,
    toggleMatchReminder,
    downloads,
    queueDownload,
    updateDownloadState,
    removeDownload,
    clearCompletedDownloads,
    personalServers,
    addPersonalServer,
    removePersonalServer,
    apiSecrets,
    setApiSecret,
    clearApiSecret,
    homeFeed,
    homeLoading,
    homeError,
    refreshHomeFeed,
    catalogCache,
    streamSheetTarget,
    openStreamSheet,
    closeStreamSheet,
    fetchStreamsForTarget,
    fetchSubtitlesForTarget,
    activePlayback,
    startPlayback,
    closePlayback,
    exportFullBackupJson,
    downloadFullBackup,
    restoreFullBackupJson,
    exportExtensionConfigJson,
    importExtensionConfigJson,
    toast,
    showToast,
    dismissToast,
  };

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
};

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
