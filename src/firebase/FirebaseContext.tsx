import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { User, onAuthStateChanged } from 'firebase/auth';
import {
  DEFAULT_REMOTE_CONFIG,
  RemoteConfigValues,
  auth,
  fetchValidatedRemoteConfig,
  firebaseDatabaseId,
  firebaseProjectId,
  testConnection,
} from './config';
import {
  deleteCurrentAccount,
  loginWithEmail,
  refreshAuthUser,
  registerWithEmail,
  requestPasswordReset,
  resendVerificationEmail,
  signInWithGooglePopup,
  signOutAccount,
  updateAccountProfile,
} from './authManager';
import {
  CloudAddonRecord,
  CloudAudioMappingDoc,
  CloudBackupDoc,
  CloudContinueWatchingDoc,
  CloudDeviceDoc,
  CloudMediaListDoc,
  CloudProfileDoc,
  clearPendingOps,
  createCloudBackup,
  deleteAllUserCloudData,
  deleteCloudAddon,
  deleteCloudProfile,
  deleteContinueWatchingEntry,
  ensureDefaultProfile,
  ensureUserAccountDoc,
  fetchPublicAppConfigDocs,
  getOrCreateDeviceId,
  loadPendingOps,
  registerCurrentDevice,
  restoreCloudBackup,
  revokeDevice,
  subscribeBackups,
  subscribeCloudAddons,
  subscribeDevices,
  subscribeProfileCollection,
  subscribeProfiles,
  syncAddonItem,
  syncAudioMappingEntry,
  syncContinueWatchingEntry,
  syncMediaListItem,
  syncProfilePreferences,
  syncSearchHistoryItem,
  updateUserAccountDoc,
  upsertCloudProfile,
} from './cloudSyncService';
import {
  DEFAULT_SYNC_CATEGORIES,
  SyncCategoryToggles,
  hashProfilePin,
  sanitizeDocId,
} from './syncHelpers';
import { formatAuthError, isQuotaExceededError } from './errors';
import type { AppSettings, ExtensionItem, MediaItem, WatchProgress } from '@/models/types';
import type { AudioSyncConfig } from '@/core/audioSyncController';

export type CloudSyncState =
  | 'guest'
  | 'offline'
  | 'unverified'
  | 'syncing'
  | 'synced'
  | 'error'
  | 'disabled';

const SYNC_ENABLED_KEY = 'noir_v1_cloud_sync_enabled';
const SYNC_CATS_KEY = 'noir_v1_cloud_sync_categories';
const LAST_SYNCED_KEY = 'noir_v1_cloud_last_synced_ms';
const ACTIVE_CLOUD_PROFILE_KEY = 'noir_v1_cloud_active_profile';
const MIGRATION_DONE_KEY = 'noir_v1_cloud_migration_v1_done';

export interface FirebaseContextValue {
  projectId: string;
  databaseId: string;
  authReady: boolean;
  user: User | null;
  isEmailVerified: boolean;
  isOnline: boolean;
  cloudSyncEnabled: boolean;
  setCloudSyncEnabled: (enabled: boolean) => void;
  syncCategories: SyncCategoryToggles;
  toggleSyncCategory: (key: keyof SyncCategoryToggles) => void;
  syncStatus: CloudSyncState;
  syncError: string | null;
  lastSyncedAtMs: number | null;
  pendingCount: number;
  deviceId: string;

  cloudProfiles: CloudProfileDoc[];
  activeCloudProfileId: string;
  activeCloudProfile: CloudProfileDoc | null;
  selectCloudProfile: (profileId: string) => void;
  saveCloudProfile: (params: {
    profileId?: string;
    name: string;
    avatarColorHex: string;
    isKids: boolean;
    pin?: string;
    preferredAudioLanguage: string;
    preferredSubtitleLanguage: string;
    aspectRatioMode?: 'Fit' | 'Fill' | 'Zoom';
    autoNextEpisode?: boolean;
  }) => Promise<string>;
  removeCloudProfile: (profileId: string) => Promise<void>;
  verifyProfilePin: (profile: CloudProfileDoc, pin: string) => boolean;

  devices: CloudDeviceDoc[];
  backups: CloudBackupDoc[];
  cloudWatchlist: CloudMediaListDoc[];
  cloudFavorites: CloudMediaListDoc[];
  cloudHistory: CloudMediaListDoc[];
  cloudContinueWatching: CloudContinueWatchingDoc[];
  cloudAddons: CloudAddonRecord[];
  cloudAudioMappings: CloudAudioMappingDoc[];

  remoteConfig: RemoteConfigValues;
  migrationCompleted: boolean;
  markMigrationCompleted: () => Promise<void>;

  // Auth Actions
  signInGoogle: () => Promise<{ ok: boolean; message?: string }>;
  signInEmail: (email: string, password: string) => Promise<{ ok: boolean; message?: string }>;
  signUpEmail: (email: string, password: string, displayName: string) => Promise<{ ok: boolean; message?: string }>;
  sendReset: (email: string) => Promise<{ ok: boolean; message?: string }>;
  resendVerification: () => Promise<{ ok: boolean; message?: string }>;
  recheckVerification: () => Promise<boolean>;
  updateDisplayName: (name: string) => Promise<{ ok: boolean; message?: string }>;
  signOut: () => Promise<void>;
  deleteAccountAndCloudData: () => Promise<{ ok: boolean; message?: string }>;

  // Sync / Backup / Device Actions
  syncNow: (localState: {
    settings: AppSettings;
    watchlist: MediaItem[];
    favorites: MediaItem[];
    history: MediaItem[];
    watchProgress: WatchProgress[];
    extensions: ExtensionItem[];
    audioSyncConfigs: Record<string, AudioSyncConfig>;
  }) => Promise<{ ok: boolean; message: string }>;
  createBackupSnapshot: (
    label: string,
    localState: {
      settings: AppSettings;
      watchlist: MediaItem[];
      favorites: MediaItem[];
      history: MediaItem[];
      watchProgress: WatchProgress[];
      extensions: ExtensionItem[];
      audioSyncConfigs: Record<string, AudioSyncConfig>;
    }
  ) => Promise<{ ok: boolean; message: string }>;
  fetchBackupData: (backupId: string) => Promise<Record<string, Record<string, unknown>[]> | null>;
  deleteAllCloudData: () => Promise<{ ok: boolean; message: string }>;
  revokeConnectedDevice: (deviceId: string) => Promise<void>;

  // Incremental hooks for AppContext / PlayerScreen
  pushListChange: (list: 'watchlist' | 'favorites' | 'watchHistory', item: MediaItem, action: 'upsert' | 'delete') => void;
  pushProgressEntry: (entry: WatchProgress, sessionId: string) => void;
  pushRemoveProgress: (mediaId: string, season?: number | null, episode?: number | null) => void;
  pushSettings: (settings: AppSettings) => void;
  pushAddon: (ext: ExtensionItem) => void;
  pushRemoveAddon: (addonId: string) => void;
  pushSearch: (queryText: string, action: 'upsert' | 'delete') => void;
  pushAudioMapping: (params: {
    contentId: string;
    seasonNumber?: number | null;
    episodeNumber?: number | null;
    source1ProviderId: string;
    source2ProviderId: string;
    selectedAudioLanguage?: string;
    selectedSubtitleLanguage?: string;
    sourceEdition?: string;
    config: AudioSyncConfig;
  }) => void;
}

const FirebaseContext = createContext<FirebaseContextValue | null>(null);

function readLocalBool(key: string, fallback: boolean): boolean {
  try {
    const v = window.localStorage.getItem(key);
    return v === null ? fallback : v === '1';
  } catch {
    return fallback;
  }
}

function readLocalCats(): SyncCategoryToggles {
  try {
    const raw = window.localStorage.getItem(SYNC_CATS_KEY);
    return raw ? { ...DEFAULT_SYNC_CATEGORIES, ...(JSON.parse(raw) as Partial<SyncCategoryToggles>) } : DEFAULT_SYNC_CATEGORIES;
  } catch {
    return DEFAULT_SYNC_CATEGORIES;
  }
}

export const FirebaseProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [authReady, setAuthReady] = useState(false);
  const [user, setUser] = useState<User | null>(null);
  const [isOnline, setIsOnline] = useState<boolean>(typeof navigator !== 'undefined' ? navigator.onLine : true);
  const [cloudSyncEnabled, setCloudSyncEnabledState] = useState<boolean>(() => readLocalBool(SYNC_ENABLED_KEY, true));
  const [syncCategories, setSyncCategories] = useState<SyncCategoryToggles>(() => readLocalCats());
  const [syncStatus, setSyncStatus] = useState<CloudSyncState>('guest');
  const [syncError, setSyncError] = useState<string | null>(null);
  const [lastSyncedAtMs, setLastSyncedAtMs] = useState<number | null>(() => {
    try {
      const v = Number(window.localStorage.getItem(LAST_SYNCED_KEY));
      return Number.isFinite(v) && v > 0 ? v : null;
    } catch {
      return null;
    }
  });
  const [pendingCount, setPendingCount] = useState<number>(() => loadPendingOps().length);

  const [cloudProfiles, setCloudProfiles] = useState<CloudProfileDoc[]>([]);
  const [activeCloudProfileId, setActiveCloudProfileId] = useState<string>(() => {
    try {
      return window.localStorage.getItem(ACTIVE_CLOUD_PROFILE_KEY) || 'default';
    } catch {
      return 'default';
    }
  });
  const [devices, setDevices] = useState<CloudDeviceDoc[]>([]);
  const [backups, setBackups] = useState<CloudBackupDoc[]>([]);
  const [cloudWatchlist, setCloudWatchlist] = useState<CloudMediaListDoc[]>([]);
  const [cloudFavorites, setCloudFavorites] = useState<CloudMediaListDoc[]>([]);
  const [cloudHistory, setCloudHistory] = useState<CloudMediaListDoc[]>([]);
  const [cloudContinueWatching, setCloudContinueWatching] = useState<CloudContinueWatchingDoc[]>([]);
  const [cloudAddons, setCloudAddons] = useState<CloudAddonRecord[]>([]);
  const [cloudAudioMappings, setCloudAudioMappings] = useState<CloudAudioMappingDoc[]>([]);

  const [remoteConfig, setRemoteConfig] = useState<RemoteConfigValues>(DEFAULT_REMOTE_CONFIG);
  const [migrationCompleted, setMigrationCompleted] = useState<boolean>(() => readLocalBool(MIGRATION_DONE_KEY, false));
  const deviceId = useMemo(() => getOrCreateDeviceId(), []);
  const bootstrappedUidRef = useRef<string | null>(null);

  const markSyncedNow = useCallback(() => {
    const now = Date.now();
    setLastSyncedAtMs(now);
    setSyncStatus('synced');
    setSyncError(null);
    clearPendingOps();
    setPendingCount(0);
    try {
      window.localStorage.setItem(LAST_SYNCED_KEY, String(now));
    } catch {
      // ignore
    }
  }, []);

  const canWriteCloud = useMemo(
    () =>
      Boolean(
        authReady &&
          user &&
          user.emailVerified &&
          cloudSyncEnabled &&
          remoteConfig.cloudSyncEnabled &&
          isOnline
      ),
    [authReady, user, cloudSyncEnabled, remoteConfig.cloudSyncEnabled, isOnline]
  );

  // Startup connection check & Remote Config fetch (non-blocking)
  useEffect(() => {
    testConnection().then((ok) => {
      if (!ok) setIsOnline(false);
    });
    fetchValidatedRemoteConfig().then(async (cfg) => {
      const publicDocs = await fetchPublicAppConfigDocs();
      const general = publicDocs.general as Partial<RemoteConfigValues> | undefined;
      const maint = publicDocs.maintenance as Partial<RemoteConfigValues> | undefined;
      setRemoteConfig({
        ...cfg,
        ...(general?.announcementEnabled !== undefined ? { announcementEnabled: Boolean(general.announcementEnabled) } : {}),
        ...(general?.announcementMessage ? { announcementMessage: String(general.announcementMessage).slice(0, 400) } : {}),
        ...(maint?.maintenanceEnabled !== undefined ? { maintenanceEnabled: Boolean(maint.maintenanceEnabled) } : {}),
        ...(maint?.maintenanceMessage ? { maintenanceMessage: String(maint.maintenanceMessage).slice(0, 400) } : {}),
      });
    });
  }, []);

  // Online / offline listeners
  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  // Auth readiness gate
  useEffect(() => {
    const unsub = onAuthStateChanged(auth, (nextUser) => {
      setUser(nextUser);
      setAuthReady(true);
      if (!nextUser) {
        bootstrappedUidRef.current = null;
        setCloudProfiles([]);
        setDevices([]);
        setBackups([]);
        setCloudWatchlist([]);
        setCloudFavorites([]);
        setCloudHistory([]);
        setCloudContinueWatching([]);
        setCloudAddons([]);
        setCloudAudioMappings([]);
        setSyncStatus('guest');
      }
    });
    return unsub;
  }, []);

  // Derive sync status cleanly
  useEffect(() => {
    if (!authReady) return;
    if (!user) {
      setSyncStatus('guest');
    } else if (!cloudSyncEnabled || !remoteConfig.cloudSyncEnabled) {
      setSyncStatus('disabled');
    } else if (!user.emailVerified) {
      setSyncStatus('unverified');
    } else if (!isOnline) {
      setSyncStatus('offline');
    } else if (syncStatus === 'guest' || syncStatus === 'offline' || syncStatus === 'unverified' || syncStatus === 'disabled') {
      setSyncStatus('synced');
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [authReady, user, user?.emailVerified, cloudSyncEnabled, remoteConfig.cloudSyncEnabled, isOnline]);

  // Bootstrap user doc, default profile, and device registration once per verified session
  useEffect(() => {
    if (!canWriteCloud || !user) return;
    if (bootstrappedUidRef.current === user.uid) return;
    bootstrappedUidRef.current = user.uid;

    (async () => {
      try {
        setSyncStatus('syncing');
        const acct = await ensureUserAccountDoc(user);
        await ensureDefaultProfile(user.uid, acct.displayName);
        await registerCurrentDevice(user.uid);
        if (acct.migrationVersion && acct.migrationVersion >= 1) {
          setMigrationCompleted(true);
          try {
            window.localStorage.setItem(MIGRATION_DONE_KEY, '1');
          } catch {
            // ignore
          }
        }
        markSyncedNow();
      } catch (err) {
        setSyncStatus('error');
        setSyncError(isQuotaExceededError(err) ? 'Daily Firestore free-tier quota exceeded. Resets midnight Pacific.' : 'Could not initialize cloud account.');
      }
    })();
  }, [canWriteCloud, user, markSyncedNow]);

  // Subscribe to account-level collections (profiles, devices, backups, addons)
  useEffect(() => {
    if (!authReady || !user || !cloudSyncEnabled || !remoteConfig.cloudSyncEnabled) return;
    const uid = user.uid;
    const unsubs = [
      subscribeProfiles(uid, (list) => {
        setCloudProfiles(list);
        if (list.length > 0 && !list.some((p) => p.profileId === activeCloudProfileId)) {
          const def = list.find((p) => p.isDefault) ?? list[0];
          setActiveCloudProfileId(def.profileId);
        }
      }),
      subscribeDevices(uid, setDevices),
      subscribeBackups(uid, setBackups),
      subscribeCloudAddons(uid, (addons) => setCloudAddons(addons)),
    ];
    return () => {
      unsubs.forEach((u) => u());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [authReady, user?.uid, cloudSyncEnabled, remoteConfig.cloudSyncEnabled]);

  // Subscribe to active profile collections (bounded & cleanly torn down on switch/logout)
  useEffect(() => {
    if (!authReady || !user || !cloudSyncEnabled || !remoteConfig.cloudSyncEnabled) return;
    if (cloudProfiles.length === 0) return;
    const uid = user.uid;
    const pid = sanitizeDocId(activeCloudProfileId, 'default');
    if (!cloudProfiles.some((p) => p.profileId === pid)) return;

    const unsubs = [
      subscribeProfileCollection<CloudMediaListDoc>(uid, pid, 'watchlist', 100, (items) => setCloudWatchlist(items)),
      subscribeProfileCollection<CloudMediaListDoc>(uid, pid, 'favorites', 100, (items) => setCloudFavorites(items)),
      subscribeProfileCollection<CloudMediaListDoc>(uid, pid, 'watchHistory', 100, (items) => setCloudHistory(items)),
      subscribeProfileCollection<CloudContinueWatchingDoc>(uid, pid, 'continueWatching', 60, (items) =>
        setCloudContinueWatching(items)
      ),
      subscribeProfileCollection<CloudAudioMappingDoc>(uid, pid, 'audioMappings', 100, (items) =>
        setCloudAudioMappings(items)
      ),
    ];
    return () => {
      unsubs.forEach((u) => u());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [authReady, user?.uid, activeCloudProfileId, cloudProfiles.length, cloudSyncEnabled, remoteConfig.cloudSyncEnabled]);

  const setCloudSyncEnabled = useCallback(
    (enabled: boolean) => {
      setCloudSyncEnabledState(enabled);
      try {
        window.localStorage.setItem(SYNC_ENABLED_KEY, enabled ? '1' : '0');
      } catch {
        // ignore
      }
      if (user?.emailVerified) {
        updateUserAccountDoc(user.uid, { cloudSyncEnabled: enabled }).catch(() => {});
      }
    },
    [user]
  );

  const toggleSyncCategory = useCallback((key: keyof SyncCategoryToggles) => {
    setSyncCategories((prev) => {
      const next = { ...prev, [key]: !prev[key] };
      try {
        window.localStorage.setItem(SYNC_CATS_KEY, JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
  }, []);

  const selectCloudProfile = useCallback(
    (profileId: string) => {
      const safeId = sanitizeDocId(profileId, 'default');
      setActiveCloudProfileId(safeId);
      try {
        window.localStorage.setItem(ACTIVE_CLOUD_PROFILE_KEY, safeId);
      } catch {
        // ignore
      }
      if (canWriteCloud && user) {
        updateUserAccountDoc(user.uid, { lastProfileId: safeId }).catch(() => {});
      }
    },
    [canWriteCloud, user]
  );

  const saveCloudProfile = useCallback(
    async (params: {
      profileId?: string;
      name: string;
      avatarColorHex: string;
      isKids: boolean;
      pin?: string;
      preferredAudioLanguage: string;
      preferredSubtitleLanguage: string;
      aspectRatioMode?: 'Fit' | 'Fill' | 'Zoom';
      autoNextEpisode?: boolean;
    }): Promise<string> => {
      if (!user || !user.emailVerified) throw new Error('Sign in with a verified account to save cloud profiles.');
      const pid = params.profileId ? sanitizeDocId(params.profileId, 'profile') : `p_${Date.now().toString(36)}`;
      const pinHash = params.pin?.trim() ? hashProfilePin(params.pin.trim(), user.uid) : undefined;
      return upsertCloudProfile(user.uid, {
        profileId: pid,
        name: params.name,
        avatarColorHex: params.avatarColorHex,
        avatarGlyph: params.name.trim().charAt(0).toUpperCase() || 'N',
        isKids: params.isKids,
        isDefault: pid === 'default',
        pinHash,
        preferredAudioLanguage: params.preferredAudioLanguage,
        preferredSubtitleLanguage: params.preferredSubtitleLanguage,
        aspectRatioMode: params.aspectRatioMode,
        autoNextEpisode: params.autoNextEpisode,
      });
    },
    [user]
  );

  const removeCloudProfile = useCallback(
    async (profileId: string) => {
      if (!user || !user.emailVerified) return;
      await deleteCloudProfile(user.uid, profileId);
    },
    [user]
  );

  const verifyProfilePin = useCallback(
    (profile: CloudProfileDoc, pin: string): boolean => {
      if (!profile.pinHash) return true;
      if (!user) return true;
      return hashProfilePin(pin, user.uid) === profile.pinHash;
    },
    [user]
  );

  const markMigrationCompleted = useCallback(async () => {
    setMigrationCompleted(true);
    try {
      window.localStorage.setItem(MIGRATION_DONE_KEY, '1');
    } catch {
      // ignore
    }
    if (canWriteCloud && user) {
      await updateUserAccountDoc(user.uid, { migrationVersion: 1 }).catch(() => {});
    }
  }, [canWriteCloud, user]);

  // Auth wrappers
  const signInGoogle = useCallback(async () => {
    try {
      await signInWithGooglePopup();
      return { ok: true };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, []);

  const signInEmail = useCallback(async (email: string, password: string) => {
    try {
      await loginWithEmail(email, password);
      return { ok: true };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, []);

  const signUpEmail = useCallback(async (email: string, password: string, displayName: string) => {
    try {
      await registerWithEmail(email, password, displayName);
      return { ok: true, message: 'Account created. Check your inbox to verify your email and unlock cloud sync.' };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, []);

  const sendReset = useCallback(async (email: string) => {
    try {
      await requestPasswordReset(email);
      return { ok: true, message: 'Password reset link sent to your email.' };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, []);

  const resendVerification = useCallback(async () => {
    try {
      await resendVerificationEmail();
      return { ok: true, message: 'Verification email sent.' };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, []);

  const recheckVerification = useCallback(async () => {
    const refreshed = await refreshAuthUser();
    if (refreshed) setUser(refreshed);
    return Boolean(refreshed?.emailVerified);
  }, []);

  const updateDisplayName = useCallback(async (name: string) => {
    try {
      await updateAccountProfile({ displayName: name });
      if (auth.currentUser?.emailVerified) {
        await updateUserAccountDoc(auth.currentUser.uid, { displayName: name });
      }
      setUser(auth.currentUser);
      return { ok: true, message: 'Display name updated.' };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, []);

  const signOut = useCallback(async () => {
    await signOutAccount();
  }, []);

  const deleteAccountAndCloudData = useCallback(async () => {
    if (!user) return { ok: false, message: 'Not signed in.' };
    try {
      if (user.emailVerified) {
        await deleteAllUserCloudData(user.uid);
      }
      await deleteCurrentAccount();
      return { ok: true, message: 'Account and cloud data deleted.' };
    } catch (err) {
      return { ok: false, message: formatAuthError(err) };
    }
  }, [user]);

  // Full manual Sync Now / Migration
  const syncNow = useCallback<FirebaseContextValue['syncNow']>(
    async (localState) => {
      if (!user) return { ok: false, message: 'Sign in first to sync to the cloud.' };
      if (!user.emailVerified) return { ok: false, message: 'Verify your email address to enable cloud sync.' };
      if (!isOnline) return { ok: false, message: 'You are offline. Changes are saved locally.' };
      setSyncStatus('syncing');
      try {
        await ensureUserAccountDoc(user);
        await ensureDefaultProfile(user.uid, user.displayName || 'Primary');
        await registerCurrentDevice(user.uid);
        const pid = activeCloudProfileId || 'default';

        if (syncCategories.playerSettings) {
          await syncProfilePreferences(user.uid, pid, localState.settings, syncCategories);
        }
        if (syncCategories.watchlist) {
          for (const item of localState.watchlist.slice(0, 40)) {
            await syncMediaListItem(user.uid, pid, 'watchlist', item, 'upsert');
          }
        }
        if (syncCategories.favorites) {
          for (const item of localState.favorites.slice(0, 40)) {
            await syncMediaListItem(user.uid, pid, 'favorites', item, 'upsert');
          }
        }
        if (syncCategories.watchHistory) {
          for (const item of localState.history.slice(0, 40)) {
            await syncMediaListItem(user.uid, pid, 'watchHistory', item, 'upsert', true);
          }
        }
        if (syncCategories.continueWatching) {
          const sess = `sync_${Date.now().toString(36)}`;
          for (const wp of localState.watchProgress.slice(0, 30)) {
            await syncContinueWatchingEntry(user.uid, pid, wp, sess);
          }
        }
        if (syncCategories.addons) {
          for (const ext of localState.extensions.slice(0, 40)) {
            await syncAddonItem(user.uid, ext, false);
          }
        }
        if (syncCategories.audioMapping) {
          for (const [key, cfg] of Object.entries(localState.audioSyncConfigs).slice(0, 30)) {
            const parts = key.split('::');
            await syncAudioMappingEntry(user.uid, pid, {
              contentId: parts[0] || 'media',
              seasonNumber: parts[1] && parts[1] !== 'movie' ? Number(parts[1]) || null : null,
              episodeNumber: parts[2] ? Number(parts[2]) || null : null,
              source1ProviderId: sanitizeDocId(parts[3] || 'source1', 's1'),
              source2ProviderId: sanitizeDocId(parts[4] || 'source2', 's2'),
              config: cfg,
            });
          }
        }
        await updateUserAccountDoc(user.uid, { migrationVersion: 1 });
        setMigrationCompleted(true);
        try {
          window.localStorage.setItem(MIGRATION_DONE_KEY, '1');
        } catch {
          // ignore
        }
        markSyncedNow();
        return { ok: true, message: 'Cloud sync complete.' };
      } catch (err) {
        setSyncStatus('error');
        const msg = isQuotaExceededError(err)
          ? 'Daily Firestore free-tier quota exceeded.'
          : err instanceof Error
          ? err.message
          : 'Cloud sync failed.';
        setSyncError(msg);
        return { ok: false, message: msg };
      }
    },
    [user, isOnline, activeCloudProfileId, syncCategories, markSyncedNow]
  );

  const createBackupSnapshot = useCallback<FirebaseContextValue['createBackupSnapshot']>(
    async (label, localState) => {
      if (!canWriteCloud || !user) return { ok: false, message: 'Sign in with a verified account while online to back up.' };
      setSyncStatus('syncing');
      try {
        const bkp = await createCloudBackup(user.uid, label, {
          watchlist: localState.watchlist.map((m) => ({ id: m.id, title: m.title, type: m.type, posterUrl: m.posterUrl || '', year: m.year || null })),
          favorites: localState.favorites.map((m) => ({ id: m.id, title: m.title, type: m.type, posterUrl: m.posterUrl || '', year: m.year || null })),
          watchHistory: localState.history.map((m) => ({ id: m.id, title: m.title, type: m.type, posterUrl: m.posterUrl || '' })),
          continueWatching: localState.watchProgress.map((p) => ({
            mediaId: p.mediaId,
            title: p.title,
            mediaType: p.mediaType,
            positionMs: p.positionMs,
            durationMs: p.durationMs,
            seasonNumber: p.seasonNumber ?? null,
            episodeNumber: p.episodeNumber ?? null,
          })),
          addons: localState.extensions.map((e) => ({ id: e.id, name: e.name, sourceUrl: e.sourceUrl, enabled: e.enabled, priority: e.priority })),
          settings: [
            {
              preferredAudioLanguage: localState.settings.preferredAudioLanguage,
              secondaryAudioLanguage: localState.settings.secondaryAudioLanguage,
              preferredSubtitleLanguage: localState.settings.preferredSubtitleLanguage,
              accentColorHex: localState.settings.accentColorHex,
              aspectRatioMode: localState.settings.aspectRatioMode,
              autoNextEpisode: localState.settings.autoNextEpisode,
            },
          ],
          audioMappings: Object.entries(localState.audioSyncConfigs).map(([k, v]) => ({ key: k, offsetMs: v.offsetMs })),
        });
        markSyncedNow();
        return { ok: true, message: `Backup "${bkp.label}" saved (${bkp.totalItems} items in ${bkp.chunkCount} chunks).` };
      } catch (err) {
        setSyncStatus('error');
        return { ok: false, message: err instanceof Error ? err.message : 'Backup failed.' };
      }
    },
    [canWriteCloud, user, markSyncedNow]
  );

  const fetchBackupData = useCallback(
    async (backupId: string) => {
      if (!user) return null;
      return restoreCloudBackup(user.uid, backupId);
    },
    [user]
  );

  const deleteAllCloudData = useCallback(async () => {
    if (!user || !user.emailVerified) return { ok: false, message: 'Verified sign-in required.' };
    try {
      await deleteAllUserCloudData(user.uid);
      await ensureUserAccountDoc(user);
      await ensureDefaultProfile(user.uid, user.displayName || 'Primary');
      markSyncedNow();
      return { ok: true, message: 'All cloud data deleted. Local data preserved.' };
    } catch (err) {
      return { ok: false, message: err instanceof Error ? err.message : 'Could not delete cloud data.' };
    }
  }, [user, markSyncedNow]);

  const revokeConnectedDevice = useCallback(
    async (targetDeviceId: string) => {
      if (!user || !user.emailVerified) return;
      await revokeDevice(user.uid, targetDeviceId);
    },
    [user]
  );

  // Lightweight fire-and-forget incremental sync hooks
  const pushListChange = useCallback(
    (list: 'watchlist' | 'favorites' | 'watchHistory', item: MediaItem, action: 'upsert' | 'delete') => {
      if (!canWriteCloud || !user) return;
      const enabled =
        list === 'watchlist'
          ? syncCategories.watchlist
          : list === 'favorites'
          ? syncCategories.favorites
          : syncCategories.watchHistory;
      if (!enabled) return;
      syncMediaListItem(user.uid, activeCloudProfileId, list, item, action, list === 'watchHistory' ? true : undefined)
        .then(markSyncedNow)
        .catch(() => {
          setPendingCount((c) => c + 1);
          setSyncStatus('error');
        });
    },
    [canWriteCloud, user, syncCategories, activeCloudProfileId, markSyncedNow]
  );

  const pushProgressEntry = useCallback(
    (entry: WatchProgress, sessionId: string) => {
      if (!canWriteCloud || !user || !syncCategories.continueWatching) return;
      syncContinueWatchingEntry(user.uid, activeCloudProfileId, entry, sessionId)
        .then(markSyncedNow)
        .catch(() => setPendingCount((c) => c + 1));
    },
    [canWriteCloud, user, syncCategories.continueWatching, activeCloudProfileId, markSyncedNow]
  );

  const pushRemoveProgress = useCallback(
    (mediaId: string, season?: number | null, episode?: number | null) => {
      if (!canWriteCloud || !user || !syncCategories.continueWatching) return;
      deleteContinueWatchingEntry(user.uid, activeCloudProfileId, mediaId, season, episode)
        .then(markSyncedNow)
        .catch(() => {});
    },
    [canWriteCloud, user, syncCategories.continueWatching, activeCloudProfileId, markSyncedNow]
  );

  const pushSettings = useCallback(
    (settings: AppSettings) => {
      if (!canWriteCloud || !user || !syncCategories.playerSettings) return;
      syncProfilePreferences(user.uid, activeCloudProfileId, settings, syncCategories)
        .then(markSyncedNow)
        .catch(() => {});
    },
    [canWriteCloud, user, syncCategories, activeCloudProfileId, markSyncedNow]
  );

  const pushAddon = useCallback(
    (ext: ExtensionItem) => {
      if (!canWriteCloud || !user || !syncCategories.addons) return;
      syncAddonItem(user.uid, ext, false).then(markSyncedNow).catch(() => {});
    },
    [canWriteCloud, user, syncCategories.addons, markSyncedNow]
  );

  const pushRemoveAddon = useCallback(
    (addonId: string) => {
      if (!canWriteCloud || !user || !syncCategories.addons) return;
      deleteCloudAddon(user.uid, addonId).then(markSyncedNow).catch(() => {});
    },
    [canWriteCloud, user, syncCategories.addons, markSyncedNow]
  );

  const pushSearch = useCallback(
    (queryText: string, action: 'upsert' | 'delete') => {
      if (!canWriteCloud || !user || !syncCategories.searchHistory) return;
      syncSearchHistoryItem(user.uid, activeCloudProfileId, queryText, action).catch(() => {});
    },
    [canWriteCloud, user, syncCategories.searchHistory, activeCloudProfileId]
  );

  const pushAudioMapping = useCallback<FirebaseContextValue['pushAudioMapping']>(
    (params) => {
      if (!canWriteCloud || !user || !syncCategories.audioMapping) return;
      syncAudioMappingEntry(user.uid, activeCloudProfileId, params).then(markSyncedNow).catch(() => {});
    },
    [canWriteCloud, user, syncCategories.audioMapping, activeCloudProfileId, markSyncedNow]
  );

  const activeCloudProfile = useMemo(
    () => cloudProfiles.find((p) => p.profileId === activeCloudProfileId) ?? cloudProfiles[0] ?? null,
    [cloudProfiles, activeCloudProfileId]
  );

  const value: FirebaseContextValue = {
    projectId: firebaseProjectId,
    databaseId: firebaseDatabaseId,
    authReady,
    user,
    isEmailVerified: Boolean(user?.emailVerified),
    isOnline,
    cloudSyncEnabled,
    setCloudSyncEnabled,
    syncCategories,
    toggleSyncCategory,
    syncStatus,
    syncError,
    lastSyncedAtMs,
    pendingCount,
    deviceId,
    cloudProfiles,
    activeCloudProfileId,
    activeCloudProfile,
    selectCloudProfile,
    saveCloudProfile,
    removeCloudProfile,
    verifyProfilePin,
    devices,
    backups,
    cloudWatchlist,
    cloudFavorites,
    cloudHistory,
    cloudContinueWatching,
    cloudAddons,
    cloudAudioMappings,
    remoteConfig,
    migrationCompleted,
    markMigrationCompleted,
    signInGoogle,
    signInEmail,
    signUpEmail,
    sendReset,
    resendVerification,
    recheckVerification,
    updateDisplayName,
    signOut,
    deleteAccountAndCloudData,
    syncNow,
    createBackupSnapshot,
    fetchBackupData,
    deleteAllCloudData,
    revokeConnectedDevice,
    pushListChange,
    pushProgressEntry,
    pushRemoveProgress,
    pushSettings,
    pushAddon,
    pushRemoveAddon,
    pushSearch,
    pushAudioMapping,
  };

  return <FirebaseContext.Provider value={value}>{children}</FirebaseContext.Provider>;
};

export function useFirebase(): FirebaseContextValue {
  const ctx = useContext(FirebaseContext);
  if (!ctx) throw new Error('useFirebase must be used inside FirebaseProvider');
  return ctx;
}
