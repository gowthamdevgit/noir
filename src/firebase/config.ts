import { initializeApp, getApps, getApp } from 'firebase/app';
import { getAuth } from 'firebase/auth';
import {
  doc,
  getDocFromServer,
  getFirestore,
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
  Firestore,
} from 'firebase/firestore';
import {
  getRemoteConfig,
  fetchAndActivate,
  getBoolean,
  getNumber,
  getString,
  RemoteConfig,
} from 'firebase/remote-config';
import { initializeAppCheck, ReCaptchaV3Provider } from 'firebase/app-check';
import firebaseConfig from '../../firebase-applet-config.json';

const app = getApps().length > 0 ? getApp() : initializeApp(firebaseConfig);

// Explicit database ID when targeting a named Firestore instance; falls back to (default) otherwise.
function createDb(): Firestore {
  const rawDatabaseId = firebaseConfig.firestoreDatabaseId?.trim();
  const databaseId = rawDatabaseId && rawDatabaseId !== '(default)' ? rawDatabaseId : undefined;
  const settings = {
    localCache: persistentLocalCache({
      tabManager: persistentMultipleTabManager(),
    }),
  };
  try {
    return databaseId
      ? initializeFirestore(app, settings, databaseId)
      : initializeFirestore(app, settings);
  } catch {
    return databaseId ? getFirestore(app, databaseId) : getFirestore(app);
  }
}

export const firebaseApp = app;
export const db = createDb();
export const auth = getAuth(app);
export const firebaseProjectId = firebaseConfig.projectId;
export const firebaseDatabaseId = firebaseConfig.firestoreDatabaseId;

// Optional App Check when a reCAPTCHA site key is configured in firebase-applet-config.json
if (typeof window !== 'undefined' && firebaseConfig.recaptchaSiteKey?.trim()) {
  try {
    initializeAppCheck(app, {
      provider: new ReCaptchaV3Provider(firebaseConfig.recaptchaSiteKey.trim()),
      isTokenAutoRefreshEnabled: true,
    });
  } catch {
    // App Check initialization is non-fatal when unavailable in local preview
  }
}

export interface RemoteConfigValues {
  maintenanceEnabled: boolean;
  maintenanceMessage: string;
  minimumAppVersion: string;
  latestAppVersion: string;
  forceUpdateEnabled: boolean;
  updateUrl: string;
  animeEnabled: boolean;
  liveTvEnabled: boolean;
  sportsEnabled: boolean;
  externalAudioEnabled: boolean;
  cloudSyncEnabled: boolean;
  announcementEnabled: boolean;
  announcementMessage: string;
  providerTimeoutSeconds: number;
}

export const DEFAULT_REMOTE_CONFIG: RemoteConfigValues = {
  maintenanceEnabled: false,
  maintenanceMessage: 'NOIR is undergoing brief maintenance. Local playback remains available.',
  minimumAppVersion: '1.0.0',
  latestAppVersion: '1.0.0',
  forceUpdateEnabled: false,
  updateUrl: '',
  animeEnabled: true,
  liveTvEnabled: true,
  sportsEnabled: true,
  externalAudioEnabled: true,
  cloudSyncEnabled: true,
  announcementEnabled: false,
  announcementMessage: '',
  providerTimeoutSeconds: 12,
};

const REMOTE_CONFIG_CACHE_KEY = 'noir_v1_remote_config_cache';

function loadCachedRemoteConfig(): RemoteConfigValues {
  try {
    const raw = window.localStorage.getItem(REMOTE_CONFIG_CACHE_KEY);
    if (!raw) return DEFAULT_REMOTE_CONFIG;
    return { ...DEFAULT_REMOTE_CONFIG, ...(JSON.parse(raw) as Partial<RemoteConfigValues>) };
  } catch {
    return DEFAULT_REMOTE_CONFIG;
  }
}

let remoteConfigInstance: RemoteConfig | null = null;

export async function fetchValidatedRemoteConfig(): Promise<RemoteConfigValues> {
  const cached = loadCachedRemoteConfig();
  if (typeof window === 'undefined') return cached;
  // Firebase Remote Config API must be enabled manually in Firebase Console;
  // use Firestore appConfig docs + safe local defaults unless explicitly opted in.
  if (import.meta.env.VITE_ENABLE_REMOTE_CONFIG !== '1') {
    return cached;
  }

  try {
    if (!remoteConfigInstance) {
      remoteConfigInstance = getRemoteConfig(app);
      remoteConfigInstance.settings.minimumFetchIntervalMillis = 3_600_000;
      remoteConfigInstance.defaultConfig = {
        maintenance_enabled: DEFAULT_REMOTE_CONFIG.maintenanceEnabled,
        maintenance_message: DEFAULT_REMOTE_CONFIG.maintenanceMessage,
        minimum_app_version: DEFAULT_REMOTE_CONFIG.minimumAppVersion,
        latest_app_version: DEFAULT_REMOTE_CONFIG.latestAppVersion,
        force_update_enabled: DEFAULT_REMOTE_CONFIG.forceUpdateEnabled,
        update_url: DEFAULT_REMOTE_CONFIG.updateUrl,
        anime_enabled: DEFAULT_REMOTE_CONFIG.animeEnabled,
        live_tv_enabled: DEFAULT_REMOTE_CONFIG.liveTvEnabled,
        sports_enabled: DEFAULT_REMOTE_CONFIG.sportsEnabled,
        external_audio_enabled: DEFAULT_REMOTE_CONFIG.externalAudioEnabled,
        cloud_sync_enabled: DEFAULT_REMOTE_CONFIG.cloudSyncEnabled,
        announcement_enabled: DEFAULT_REMOTE_CONFIG.announcementEnabled,
        announcement_message: DEFAULT_REMOTE_CONFIG.announcementMessage,
        provider_timeout_seconds: DEFAULT_REMOTE_CONFIG.providerTimeoutSeconds,
      };
    }

    await fetchAndActivate(remoteConfigInstance);
    const rawTimeout = getNumber(remoteConfigInstance, 'provider_timeout_seconds');
    const safeTimeout =
      Number.isFinite(rawTimeout) && rawTimeout >= 5 && rawTimeout <= 60
        ? Math.round(rawTimeout)
        : DEFAULT_REMOTE_CONFIG.providerTimeoutSeconds;

    const rawUpdateUrl = getString(remoteConfigInstance, 'update_url').trim();
    const safeUpdateUrl = /^https:\/\//i.test(rawUpdateUrl) ? rawUpdateUrl.slice(0, 512) : '';

    const resolved: RemoteConfigValues = {
      maintenanceEnabled: getBoolean(remoteConfigInstance, 'maintenance_enabled'),
      maintenanceMessage: getString(remoteConfigInstance, 'maintenance_message').slice(0, 400),
      minimumAppVersion: getString(remoteConfigInstance, 'minimum_app_version').slice(0, 32) || '1.0.0',
      latestAppVersion: getString(remoteConfigInstance, 'latest_app_version').slice(0, 32) || '1.0.0',
      forceUpdateEnabled: getBoolean(remoteConfigInstance, 'force_update_enabled'),
      updateUrl: safeUpdateUrl,
      animeEnabled: getBoolean(remoteConfigInstance, 'anime_enabled'),
      liveTvEnabled: getBoolean(remoteConfigInstance, 'live_tv_enabled'),
      sportsEnabled: getBoolean(remoteConfigInstance, 'sports_enabled'),
      externalAudioEnabled: getBoolean(remoteConfigInstance, 'external_audio_enabled'),
      cloudSyncEnabled: getBoolean(remoteConfigInstance, 'cloud_sync_enabled'),
      announcementEnabled: getBoolean(remoteConfigInstance, 'announcement_enabled'),
      announcementMessage: getString(remoteConfigInstance, 'announcement_message').slice(0, 400),
      providerTimeoutSeconds: safeTimeout,
    };

    try {
      window.localStorage.setItem(REMOTE_CONFIG_CACHE_KEY, JSON.stringify(resolved));
    } catch {
      // ignore storage quota errors
    }
    return resolved;
  } catch {
    return cached;
  }
}

let connectionCheckStarted = false;

export async function testConnection(): Promise<boolean> {
  if (connectionCheckStarted) return true;
  connectionCheckStarted = true;
  try {
    await getDocFromServer(doc(db, 'test', 'connection'));
    return true;
  } catch (error) {
    if (error instanceof Error && error.message.includes('the client is offline')) {
      console.error('Please check your Firebase configuration.');
      return false;
    }
    // A permission-denied response on the default-denied sentinel path proves online reachability.
    return true;
  }
}
