import {
  Timestamp,
  Unsubscribe,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} from 'firebase/firestore';
import { User } from 'firebase/auth';
import { db } from './config';
import { OperationType, handleFirestoreError } from './errors';
import { getAuthProviderId } from './authManager';
import {
  CloudAddonType,
  DEFAULT_SYNC_CATEGORIES,
  SyncCategoryToggles,
  chunkItems,
  computeProgressPercentage,
  mapExtensionKindToCloudType,
  sanitizeDocId,
  sanitizeHttpUrlOrEmpty,
} from './syncHelpers';
import type {
  AppSettings,
  ExtensionItem,
  MediaItem,
  MediaType,
  WatchProgress,
} from '@/models/types';
import type { AudioSyncConfig } from '@/core/audioSyncController';

export interface CloudUserDoc {
  uid: string;
  displayName: string;
  email: string;
  photoUrl?: string;
  authProvider: 'google.com' | 'password';
  lastProfileId?: string;
  cloudSyncEnabled?: boolean;
  migrationVersion?: number;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
  lastLoginAt?: Timestamp;
}

export interface CloudProfileDoc {
  profileId: string;
  uid: string;
  name: string;
  avatarColorHex: string;
  avatarGlyph: string;
  isKids: boolean;
  isDefault: boolean;
  pinHash?: string;
  preferredAudioLanguage: string;
  secondaryAudioLanguage?: string;
  preferredSubtitleLanguage: string;
  secondarySubtitleLanguage?: string;
  playbackSpeed?: number;
  aspectRatioMode?: 'Fit' | 'Fill' | 'Zoom';
  autoNextEpisode?: boolean;
  skipIntro?: boolean;
  favoriteGenres?: string[];
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface CloudContinueWatchingDoc {
  contentId: string;
  uid: string;
  profileId: string;
  mediaId: string;
  tmdbId?: string;
  imdbId?: string;
  title: string;
  posterUrl?: string;
  backdropUrl?: string;
  mediaType: MediaType;
  seasonNumber?: number;
  episodeNumber?: number;
  episodeTitle?: string;
  playbackPositionMs: number;
  durationMs: number;
  progressPercentage: number;
  isCompleted: boolean;
  deviceId: string;
  playbackSessionId: string;
  lastWatchedAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface CloudMediaListDoc {
  contentId: string;
  uid: string;
  profileId: string;
  mediaId: string;
  title: string;
  mediaType: MediaType;
  posterUrl?: string;
  backdropUrl?: string;
  year?: number;
  imdbId?: string;
  tmdbId?: string;
  sourceName?: string;
  isCompleted?: boolean;
  addedAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface CloudAddonRecord {
  id: string;
  uid: string;
  name: string;
  type: CloudAddonType;
  manifestUrl: string;
  enabled: boolean;
  priority: number;
  category?: string;
  version?: string;
  description?: string;
  logoUrl?: string;
  isDefault: boolean;
  status?: string;
  lastResponseTimeMs?: number;
  lastSuccessEpochMs?: number;
  requiresExecutablePermission?: boolean;
  userApprovedExecution?: boolean;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface CloudDeviceDoc {
  deviceId: string;
  uid: string;
  name: string;
  platform: 'web' | 'android' | 'android_tv' | 'ios' | 'desktop';
  userAgent?: string;
  appVersion?: string;
  revoked?: boolean;
  lastActiveAt?: Timestamp;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface CloudBackupDoc {
  backupId: string;
  uid: string;
  label: string;
  schemaVersion: number;
  categories: string[];
  chunkCount: number;
  totalItems: number;
  deviceId?: string;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface CloudAudioMappingDoc {
  mappingId: string;
  uid: string;
  profileId: string;
  contentId: string;
  seasonNumber?: number;
  episodeNumber?: number;
  source1ProviderId: string;
  source2ProviderId: string;
  selectedAudioLanguage?: string;
  selectedSubtitleLanguage?: string;
  audioOffsetMs: number;
  manualDelayMs: number;
  sourceEdition?: string;
  anchors?: Array<{ id: string; videoPositionMs: number; audioPositionMs: number; label: string }>;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

const DEVICE_ID_KEY = 'noir_v1_device_id';
const PENDING_QUEUE_KEY = 'noir_v1_pending_cloud_ops';

export function getOrCreateDeviceId(): string {
  try {
    const existing = window.localStorage.getItem(DEVICE_ID_KEY);
    if (existing && /^[a-zA-Z0-9_-]{8,64}$/.test(existing)) return existing;
    const rand = Math.random().toString(36).slice(2, 10);
    const created = `web_${Date.now().toString(36)}_${rand}`;
    window.localStorage.setItem(DEVICE_ID_KEY, created);
    return created;
  } catch {
    return `web_${Date.now().toString(36)}`;
  }
}

export function getCurrentDeviceLabel(): string {
  if (typeof navigator === 'undefined') return 'Web Browser';
  const ua = navigator.userAgent;
  if (/Android TV|BRAVIA|AFT/i.test(ua)) return 'NOIR Android TV';
  if (/Android/i.test(ua)) return 'NOIR Mobile Web (Android)';
  if (/iPhone|iPad/i.test(ua)) return 'NOIR Mobile Web (iOS)';
  if (/Windows/i.test(ua)) return 'NOIR Web (Windows)';
  if (/Mac OS X/i.test(ua)) return 'NOIR Web (macOS)';
  if (/Linux/i.test(ua)) return 'NOIR Web (Linux)';
  return 'NOIR Web Browser';
}

// Offline pending queue metadata counter (Firestore persistentLocalCache also queues SDK writes)
export interface PendingCloudOp {
  id: string;
  kind: string;
  createdAtMs: number;
  attempts: number;
}

export function loadPendingOps(): PendingCloudOp[] {
  try {
    const raw = window.localStorage.getItem(PENDING_QUEUE_KEY);
    return raw ? (JSON.parse(raw) as PendingCloudOp[]) : [];
  } catch {
    return [];
  }
}

export function recordPendingOp(kind: string): void {
  try {
    const list = loadPendingOps();
    const next = [...list, { id: `${Date.now()}_${Math.random().toString(36).slice(2, 6)}`, kind, createdAtMs: Date.now(), attempts: 0 }].slice(-100);
    window.localStorage.setItem(PENDING_QUEUE_KEY, JSON.stringify(next));
  } catch {
    // ignore storage errors
  }
}

export function clearPendingOps(): void {
  try {
    window.localStorage.removeItem(PENDING_QUEUE_KEY);
  } catch {
    // ignore
  }
}

function validHex(hex?: string | null, fallback = '#FF334B'): string {
  return hex && /^#[0-9a-fA-F]{6}$/.test(hex) ? hex : fallback;
}

function cleanMediaPayload(
  uid: string,
  profileId: string,
  item: MediaItem,
  isCompleted?: boolean
): Omit<CloudMediaListDoc, 'addedAt' | 'updatedAt'> {
  const contentId = sanitizeDocId(item.id, 'media');
  const payload: Omit<CloudMediaListDoc, 'addedAt' | 'updatedAt'> = {
    contentId,
    uid,
    profileId,
    mediaId: item.id.slice(0, 128),
    title: (item.title || 'Untitled').slice(0, 200),
    mediaType: item.type,
  };
  const posterUrl = sanitizeHttpUrlOrEmpty(item.posterUrl, 600);
  if (posterUrl) payload.posterUrl = posterUrl;
  const backdropUrl = sanitizeHttpUrlOrEmpty(item.backdropUrl, 600);
  if (backdropUrl) payload.backdropUrl = backdropUrl;
  if (item.year && item.year >= 1880 && item.year <= 2100) payload.year = Math.round(item.year);
  if (item.imdbId) payload.imdbId = item.imdbId.slice(0, 32);
  if (item.tmdbId != null) payload.tmdbId = String(item.tmdbId).slice(0, 32);
  if (item.sourceName) payload.sourceName = item.sourceName.slice(0, 120);
  if (typeof isCompleted === 'boolean') payload.isCompleted = isCompleted;
  return payload;
}

export async function ensureUserAccountDoc(user: User): Promise<CloudUserDoc> {
  const path = `users/${user.uid}`;
  const ref = doc(db, 'users', user.uid);
  try {
    const snap = await getDoc(ref);
    const provider = getAuthProviderId(user);
    const safeEmail = (user.email || '').slice(0, 254);
    const safeName = (user.displayName || safeEmail.split('@')[0] || 'NOIR User').slice(0, 80);
    const safePhoto = sanitizeHttpUrlOrEmpty(user.photoURL, 512);

    if (!snap.exists()) {
      const payload: Record<string, unknown> = {
        uid: user.uid,
        displayName: safeName,
        email: safeEmail,
        authProvider: provider,
        lastProfileId: 'default',
        cloudSyncEnabled: true,
        migrationVersion: 0,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
        lastLoginAt: serverTimestamp(),
      };
      if (safePhoto) payload.photoUrl = safePhoto;
      await setDoc(ref, payload);
      return payload as unknown as CloudUserDoc;
    }

    const patch: Record<string, unknown> = {
      lastLoginAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (safeName && safeName !== snap.data()?.displayName) patch.displayName = safeName;
    if (safePhoto && safePhoto !== snap.data()?.photoUrl) patch.photoUrl = safePhoto;
    await updateDoc(ref, patch);
    return { ...(snap.data() as CloudUserDoc), ...patch } as CloudUserDoc;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function updateUserAccountDoc(
  uid: string,
  patch: Partial<Pick<CloudUserDoc, 'displayName' | 'photoUrl' | 'lastProfileId' | 'cloudSyncEnabled' | 'migrationVersion'>>
): Promise<void> {
  const path = `users/${uid}`;
  try {
    const clean: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (patch.displayName !== undefined) clean.displayName = patch.displayName.trim().slice(0, 80) || 'NOIR User';
    if (patch.photoUrl !== undefined) {
      const u = sanitizeHttpUrlOrEmpty(patch.photoUrl, 512);
      if (u) clean.photoUrl = u;
    }
    if (patch.lastProfileId !== undefined) clean.lastProfileId = sanitizeDocId(patch.lastProfileId, 'default');
    if (patch.cloudSyncEnabled !== undefined) clean.cloudSyncEnabled = Boolean(patch.cloudSyncEnabled);
    if (patch.migrationVersion !== undefined) clean.migrationVersion = Math.max(0, Math.round(patch.migrationVersion));
    await updateDoc(doc(db, 'users', uid), clean);
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function registerCurrentDevice(uid: string): Promise<string> {
  const deviceId = getOrCreateDeviceId();
  const path = `users/${uid}/devices/${deviceId}`;
  const ref = doc(db, 'users', uid, 'devices', deviceId);
  try {
    const snap = await getDoc(ref);
    const name = getCurrentDeviceLabel().slice(0, 100);
    const ua = (typeof navigator !== 'undefined' ? navigator.userAgent : '').slice(0, 250);
    if (!snap.exists()) {
      await setDoc(ref, {
        deviceId,
        uid,
        name,
        platform: 'web',
        userAgent: ua,
        appVersion: '1.0.0',
        revoked: false,
        lastActiveAt: serverTimestamp(),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, {
        name,
        userAgent: ua,
        appVersion: '1.0.0',
        lastActiveAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
    return deviceId;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function revokeDevice(uid: string, deviceId: string): Promise<void> {
  const safeId = sanitizeDocId(deviceId, 'device');
  const path = `users/${uid}/devices/${safeId}`;
  try {
    await updateDoc(doc(db, 'users', uid, 'devices', safeId), {
      revoked: true,
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function ensureDefaultProfile(uid: string, displayName: string): Promise<CloudProfileDoc> {
  const profileId = 'default';
  const path = `users/${uid}/profiles/${profileId}`;
  const ref = doc(db, 'users', uid, 'profiles', profileId);
  try {
    const snap = await getDoc(ref);
    if (snap.exists()) return snap.data() as CloudProfileDoc;
    const baseName = (displayName || 'Primary').trim().slice(0, 40) || 'Primary';
    const docData = {
      profileId,
      uid,
      name: baseName,
      avatarColorHex: '#FF334B',
      avatarGlyph: baseName.charAt(0).toUpperCase(),
      isKids: false,
      isDefault: true,
      preferredAudioLanguage: 'ta',
      secondaryAudioLanguage: 'en',
      preferredSubtitleLanguage: 'en',
      secondarySubtitleLanguage: 'ta',
      playbackSpeed: 1,
      aspectRatioMode: 'Fit' as const,
      autoNextEpisode: true,
      skipIntro: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    await setDoc(ref, docData);
    return docData as unknown as CloudProfileDoc;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function upsertCloudProfile(
  uid: string,
  profile: Omit<CloudProfileDoc, 'uid' | 'createdAt' | 'updatedAt'> & { isNew?: boolean }
): Promise<string> {
  const profileId = sanitizeDocId(profile.profileId, 'profile');
  const path = `users/${uid}/profiles/${profileId}`;
  const ref = doc(db, 'users', uid, 'profiles', profileId);
  try {
    const existing = await getDoc(ref);
    const common: Record<string, unknown> = {
      name: profile.name.trim().slice(0, 40) || 'Profile',
      avatarColorHex: validHex(profile.avatarColorHex),
      avatarGlyph: (profile.avatarGlyph || profile.name.charAt(0) || 'N').slice(0, 4).toUpperCase(),
      isKids: Boolean(profile.isKids),
      isDefault: Boolean(profile.isDefault),
      preferredAudioLanguage: (profile.preferredAudioLanguage || 'ta').slice(0, 12),
      secondaryAudioLanguage: (profile.secondaryAudioLanguage || 'en').slice(0, 12),
      preferredSubtitleLanguage: (profile.preferredSubtitleLanguage || 'en').slice(0, 12),
      secondarySubtitleLanguage: (profile.secondarySubtitleLanguage || 'ta').slice(0, 12),
      playbackSpeed: Math.max(0.25, Math.min(3, profile.playbackSpeed ?? 1)),
      aspectRatioMode: profile.aspectRatioMode ?? 'Fit',
      autoNextEpisode: profile.autoNextEpisode ?? true,
      skipIntro: profile.skipIntro ?? false,
      updatedAt: serverTimestamp(),
    };
    if (profile.pinHash !== undefined) common.pinHash = profile.pinHash.slice(0, 128);
    if (Array.isArray(profile.favoriteGenres)) {
      common.favoriteGenres = profile.favoriteGenres.slice(0, 12).map((g) => String(g).slice(0, 40));
    }

    if (!existing.exists()) {
      await setDoc(ref, {
        ...common,
        profileId,
        uid,
        createdAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, common);
    }
    return profileId;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function deleteCloudProfile(uid: string, profileId: string): Promise<void> {
  const safeId = sanitizeDocId(profileId, 'profile');
  const path = `users/${uid}/profiles/${safeId}`;
  try {
    await deleteDoc(doc(db, 'users', uid, 'profiles', safeId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function syncMediaListItem(
  uid: string,
  profileId: string,
  listName: 'watchlist' | 'favorites' | 'watchHistory',
  item: MediaItem,
  action: 'upsert' | 'delete',
  isCompleted?: boolean
): Promise<void> {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const contentId = sanitizeDocId(item.id, 'media');
  const path = `users/${uid}/profiles/${safeProfile}/${listName}/${contentId}`;
  const ref = doc(db, 'users', uid, 'profiles', safeProfile, listName, contentId);
  try {
    if (action === 'delete') {
      await deleteDoc(ref);
      return;
    }
    const base = cleanMediaPayload(uid, safeProfile, item, isCompleted);
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      await setDoc(ref, {
        ...base,
        addedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      const updatePayload: Record<string, unknown> = {
        title: base.title,
        updatedAt: serverTimestamp(),
      };
      if (base.posterUrl) updatePayload.posterUrl = base.posterUrl;
      if (base.backdropUrl) updatePayload.backdropUrl = base.backdropUrl;
      if (base.year) updatePayload.year = base.year;
      if (base.imdbId) updatePayload.imdbId = base.imdbId;
      if (base.tmdbId) updatePayload.tmdbId = base.tmdbId;
      if (base.sourceName) updatePayload.sourceName = base.sourceName;
      if (base.isCompleted !== undefined) updatePayload.isCompleted = base.isCompleted;
      await updateDoc(ref, updatePayload);
    }
  } catch (error) {
    handleFirestoreError(error, action === 'delete' ? OperationType.DELETE : OperationType.WRITE, path);
  }
}

export async function syncContinueWatchingEntry(
  uid: string,
  profileId: string,
  entry: WatchProgress,
  sessionId: string
): Promise<void> {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const epSuffix =
    entry.seasonNumber != null && entry.episodeNumber != null
      ? `_s${entry.seasonNumber}e${entry.episodeNumber}`
      : '';
  const contentId = sanitizeDocId(`${entry.mediaId}${epSuffix}`, 'cw');
  const path = `users/${uid}/profiles/${safeProfile}/continueWatching/${contentId}`;
  const ref = doc(db, 'users', uid, 'profiles', safeProfile, 'continueWatching', contentId);
  const safePos = Math.max(0, Math.min(86_400_000, Math.round(entry.positionMs)));
  const safeDur = Math.max(1, Math.min(86_400_000, Math.round(entry.durationMs)));
  const pct = computeProgressPercentage(safePos, safeDur);
  const payload: Record<string, unknown> = {
    contentId,
    uid,
    profileId: safeProfile,
    mediaId: entry.mediaId.slice(0, 128),
    title: (entry.title || 'Untitled').slice(0, 200),
    mediaType: entry.mediaType,
    playbackPositionMs: safePos,
    durationMs: safeDur,
    progressPercentage: pct,
    isCompleted: pct >= 92,
    deviceId: sanitizeDocId(getOrCreateDeviceId(), 'web'),
    playbackSessionId: sanitizeDocId(sessionId, 'sess'),
    lastWatchedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const poster = sanitizeHttpUrlOrEmpty(entry.posterUrl, 600);
  if (poster) payload.posterUrl = poster;
  const backdrop = sanitizeHttpUrlOrEmpty(entry.backdropUrl, 600);
  if (backdrop) payload.backdropUrl = backdrop;
  if (entry.seasonNumber != null) payload.seasonNumber = Math.max(0, Math.min(500, Math.round(entry.seasonNumber)));
  if (entry.episodeNumber != null) payload.episodeNumber = Math.max(0, Math.min(5000, Math.round(entry.episodeNumber)));
  if (entry.episodeTitle) payload.episodeTitle = entry.episodeTitle.slice(0, 200);

  try {
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      await setDoc(ref, payload);
    } else {
      const { contentId: _c, uid: _u, profileId: _p, ...updateFields } = payload;
      await updateDoc(ref, updateFields);
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function deleteContinueWatchingEntry(
  uid: string,
  profileId: string,
  mediaId: string,
  seasonNumber?: number | null,
  episodeNumber?: number | null
): Promise<void> {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const epSuffix =
    seasonNumber != null && episodeNumber != null ? `_s${seasonNumber}e${episodeNumber}` : '';
  const contentId = sanitizeDocId(`${mediaId}${epSuffix}`, 'cw');
  const path = `users/${uid}/profiles/${safeProfile}/continueWatching/${contentId}`;
  try {
    await deleteDoc(doc(db, 'users', uid, 'profiles', safeProfile, 'continueWatching', contentId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function syncAudioMappingEntry(
  uid: string,
  profileId: string,
  params: {
    contentId: string;
    seasonNumber?: number | null;
    episodeNumber?: number | null;
    source1ProviderId: string;
    source2ProviderId: string;
    selectedAudioLanguage?: string;
    selectedSubtitleLanguage?: string;
    sourceEdition?: string;
    config: AudioSyncConfig;
  }
): Promise<void> {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const mappingId = sanitizeDocId(
    `${params.contentId}_${params.seasonNumber ?? 'm'}_${params.episodeNumber ?? '0'}_${params.source1ProviderId}_${params.source2ProviderId}`,
    'map'
  );
  const path = `users/${uid}/profiles/${safeProfile}/audioMappings/${mappingId}`;
  const ref = doc(db, 'users', uid, 'profiles', safeProfile, 'audioMappings', mappingId);
  const offset = Math.max(-600_000, Math.min(600_000, Math.round(params.config.offsetMs)));
  const anchors = (params.config.anchors ?? []).slice(0, 25).map((a) => ({
    id: String(a.id).slice(0, 64),
    videoPositionMs: Math.round(a.videoPositionMs),
    audioPositionMs: Math.round(a.audioPositionMs),
    label: String(a.label || '').slice(0, 80),
  }));

  try {
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      const payload: Record<string, unknown> = {
        mappingId,
        uid,
        profileId: safeProfile,
        contentId: params.contentId.slice(0, 128),
        source1ProviderId: params.source1ProviderId.slice(0, 128),
        source2ProviderId: params.source2ProviderId.slice(0, 128),
        audioOffsetMs: offset,
        manualDelayMs: offset,
        anchors,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (params.seasonNumber != null) payload.seasonNumber = Math.round(params.seasonNumber);
      if (params.episodeNumber != null) payload.episodeNumber = Math.round(params.episodeNumber);
      if (params.selectedAudioLanguage) payload.selectedAudioLanguage = params.selectedAudioLanguage.slice(0, 16);
      if (params.selectedSubtitleLanguage) payload.selectedSubtitleLanguage = params.selectedSubtitleLanguage.slice(0, 16);
      if (params.sourceEdition) payload.sourceEdition = params.sourceEdition.slice(0, 120);
      await setDoc(ref, payload);
    } else {
      const patch: Record<string, unknown> = {
        audioOffsetMs: offset,
        manualDelayMs: offset,
        anchors,
        updatedAt: serverTimestamp(),
      };
      if (params.selectedAudioLanguage) patch.selectedAudioLanguage = params.selectedAudioLanguage.slice(0, 16);
      if (params.selectedSubtitleLanguage) patch.selectedSubtitleLanguage = params.selectedSubtitleLanguage.slice(0, 16);
      if (params.sourceEdition) patch.sourceEdition = params.sourceEdition.slice(0, 120);
      await updateDoc(ref, patch);
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function syncProfilePreferences(
  uid: string,
  profileId: string,
  settings: AppSettings,
  syncCategories: SyncCategoryToggles
): Promise<void> {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const path = `users/${uid}/profiles/${safeProfile}/settings/preferences`;
  const ref = doc(db, 'users', uid, 'profiles', safeProfile, 'settings', 'preferences');
  const payload: Record<string, unknown> = {
    uid,
    profileId: safeProfile,
    preferredAudioLanguage: (settings.preferredAudioLanguage || 'ta').slice(0, 12),
    secondaryAudioLanguage: (settings.secondaryAudioLanguage || 'en').slice(0, 12),
    preferredSubtitleLanguage: (settings.preferredSubtitleLanguage || 'en').slice(0, 12),
    secondarySubtitleLanguage: (settings.secondarySubtitleLanguage || 'ta').slice(0, 12),
    preferredResolution: (settings.preferredResolution || '1080p').slice(0, 24),
    allow4k: Boolean(settings.allow4k),
    aspectRatioMode: settings.aspectRatioMode,
    themeMode: (settings.themeMode || 'AMOLED Black').slice(0, 40),
    accentColorHex: validHex(settings.accentColorHex),
    autoNextEpisode: Boolean(settings.autoNextEpisode),
    skipWatchedEpisodes: Boolean(settings.skipWatchedEpisodes),
    skipSilenceEnabled: Boolean(settings.skipSilenceEnabled),
    autoStreamSelection: Boolean(settings.autoStreamSelection),
    seekDurationSeconds: Math.max(5, Math.min(60, Math.round(settings.seekDurationSeconds || 10))),
    subtitleFontSizeSp: Math.max(12, Math.min(48, Math.round(settings.subtitleStyle.fontSizeSp || 24))),
    subtitleColorHex: validHex(settings.subtitleStyle.textColorHex, '#FFFFFF'),
    subtitleBgOpacity: Math.max(0, Math.min(1, Number(settings.subtitleStyle.backgroundOpacity ?? 0.25))),
    posterCornersRounded: Boolean(settings.posterCornersRounded),
    blurUnwatchedEpisodeThumbnails: Boolean(settings.blurUnwatchedEpisodeThumbnails),
    reducedMotionEnabled: Boolean(settings.reducedMotionEnabled),
    syncCategories: { ...DEFAULT_SYNC_CATEGORIES, ...syncCategories },
    updatedAt: serverTimestamp(),
  };
  if (settings.preferredProviderId) {
    payload.preferredProviderId = settings.preferredProviderId.slice(0, 128);
  }
  try {
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      await setDoc(ref, payload);
    } else {
      const { uid: _u, profileId: _p, ...updateFields } = payload;
      await updateDoc(ref, updateFields);
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function syncSearchHistoryItem(
  uid: string,
  profileId: string,
  queryText: string,
  action: 'upsert' | 'delete'
): Promise<void> {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const trimmed = queryText.trim().slice(0, 160);
  if (!trimmed) return;
  const searchId = sanitizeDocId(trimmed.toLowerCase(), 'q');
  const path = `users/${uid}/profiles/${safeProfile}/searchHistory/${searchId}`;
  const ref = doc(db, 'users', uid, 'profiles', safeProfile, 'searchHistory', searchId);
  try {
    if (action === 'delete') {
      await deleteDoc(ref);
      return;
    }
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      await setDoc(ref, {
        searchId,
        uid,
        profileId: safeProfile,
        query: trimmed,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, { query: trimmed, updatedAt: serverTimestamp() });
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function syncAddonItem(
  uid: string,
  ext: ExtensionItem,
  isDefault = false
): Promise<void> {
  const safeUrl = sanitizeHttpUrlOrEmpty(ext.sourceUrl, 600);
  if (!safeUrl || safeUrl.length < 8) return;
  const addonId = sanitizeDocId(ext.id, 'addon');
  const path = `users/${uid}/addons/${addonId}`;
  const ref = doc(db, 'users', uid, 'addons', addonId);
  const payload: Record<string, unknown> = {
    id: addonId,
    uid,
    name: (ext.name || 'Provider').slice(0, 120),
    type: mapExtensionKindToCloudType(ext.kind),
    manifestUrl: safeUrl,
    enabled: Boolean(ext.enabled),
    priority: Math.max(0, Math.min(100_000, Math.round(ext.priority || 10))),
    category: (ext.supportedTypes?.[0] || '').slice(0, 60),
    version: (ext.version || '1.0.0').slice(0, 32),
    description: (ext.description || '').slice(0, 400),
    isDefault: Boolean(isDefault),
    status: (ext.status || 'Not checked').slice(0, 40),
    requiresExecutablePermission: ext.kind === 'Nuvio Plugin Repo' || ext.kind === 'CloudStream Compat',
    userApprovedExecution: false,
    updatedAt: serverTimestamp(),
  };
  const logo = sanitizeHttpUrlOrEmpty(ext.logoUrl, 512);
  if (logo) payload.logoUrl = logo;
  if (ext.responseTimeMs != null && ext.responseTimeMs >= 0) {
    payload.lastResponseTimeMs = Math.min(120_000, Math.round(ext.responseTimeMs));
  }
  if (ext.lastSuccessEpochMs != null && ext.lastSuccessEpochMs >= 0) {
    payload.lastSuccessEpochMs = Math.round(ext.lastSuccessEpochMs);
  }
  try {
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      await setDoc(ref, { ...payload, createdAt: serverTimestamp() });
    } else {
      const { id: _i, uid: _u, ...updateFields } = payload;
      await updateDoc(ref, updateFields);
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function deleteCloudAddon(uid: string, addonId: string): Promise<void> {
  const safeId = sanitizeDocId(addonId, 'addon');
  const path = `users/${uid}/addons/${safeId}`;
  try {
    await deleteDoc(doc(db, 'users', uid, 'addons', safeId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

// ---------- Chunked Versioned Cloud Backup & Restore ----------
export async function createCloudBackup(
  uid: string,
  label: string,
  categoriesData: Record<string, Record<string, unknown>[]>
): Promise<CloudBackupDoc> {
  const backupId = sanitizeDocId(`bkp_${Date.now().toString(36)}`, 'bkp');
  const backupRef = doc(db, 'users', uid, 'backups', backupId);
  const categories = Object.keys(categoriesData).slice(0, 12);

  let chunkCount = 0;
  let totalItems = 0;
  const chunkEntries: Array<{ category: string; index: number; items: Record<string, unknown>[] }> = [];

  for (const cat of categories) {
    const items = categoriesData[cat] ?? [];
    totalItems += items.length;
    const chunks = chunkItems(items, 50);
    chunks.forEach((slice, idx) => {
      chunkEntries.push({ category: cat.slice(0, 48), index: idx, items: slice });
    });
  }
  chunkCount = Math.min(200, chunkEntries.length);

  try {
    await setDoc(backupRef, {
      backupId,
      uid,
      label: label.slice(0, 100) || `Backup ${new Date().toLocaleDateString()}`,
      schemaVersion: 1,
      categories: categories.length > 0 ? categories : ['settings'],
      chunkCount,
      totalItems: Math.min(10_000, totalItems),
      deviceId: sanitizeDocId(getOrCreateDeviceId(), 'web'),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });

    // Write chunk documents in batches of 15
    for (let i = 0; i < chunkCount; i += 15) {
      const batch = writeBatch(db);
      for (const ch of chunkEntries.slice(i, i + 15)) {
        const chunkId = sanitizeDocId(`${ch.category}_${ch.index}`, 'chunk');
        const ref = doc(db, 'users', uid, 'backups', backupId, 'chunks', chunkId);
        batch.set(ref, {
          chunkId,
          uid,
          backupId,
          category: ch.category,
          index: ch.index,
          items: ch.items,
          createdAt: serverTimestamp(),
        });
      }
      await batch.commit();
    }

    return {
      backupId,
      uid,
      label,
      schemaVersion: 1,
      categories,
      chunkCount,
      totalItems,
    };
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, `users/${uid}/backups/${backupId}`);
  }
}

export async function restoreCloudBackup(
  uid: string,
  backupId: string
): Promise<Record<string, Record<string, unknown>[]>> {
  const safeId = sanitizeDocId(backupId, 'bkp');
  const path = `users/${uid}/backups/${safeId}/chunks`;
  try {
    const q = query(
      collection(db, 'users', uid, 'backups', safeId, 'chunks'),
      where('uid', '==', uid),
      limit(200)
    );
    const snap = await getDocs(q);
    const out: Record<string, Record<string, unknown>[]> = {};
    snap.docs
      .map((d) => d.data() as { category: string; index: number; items: Record<string, unknown>[] })
      .sort((a, b) => a.category.localeCompare(b.category) || a.index - b.index)
      .forEach((ch) => {
        if (!out[ch.category]) out[ch.category] = [];
        out[ch.category].push(...(ch.items ?? []));
      });
    return out;
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, path);
  }
}

export async function deleteAllUserCloudData(uid: string): Promise<void> {
  const path = `users/${uid}`;
  try {
    // Delete profiles + nested collections
    const profSnap = await getDocs(query(collection(db, 'users', uid, 'profiles'), where('uid', '==', uid), limit(25)));
    for (const pDoc of profSnap.docs) {
      const pid = pDoc.id;
      for (const sub of ['watchHistory', 'continueWatching', 'favorites', 'watchlist', 'searchHistory', 'audioMappings']) {
        const subSnap = await getDocs(
          query(collection(db, 'users', uid, 'profiles', pid, sub), where('uid', '==', uid), limit(200))
        );
        const batch = writeBatch(db);
        subSnap.docs.forEach((d) => batch.delete(d.ref));
        if (!subSnap.empty) await batch.commit();
      }
      await deleteDoc(doc(db, 'users', uid, 'profiles', pid, 'settings', 'preferences')).catch(() => {});
      await deleteDoc(pDoc.ref);
    }

    // Delete backups + chunks
    const bkpSnap = await getDocs(query(collection(db, 'users', uid, 'backups'), where('uid', '==', uid), limit(30)));
    for (const bDoc of bkpSnap.docs) {
      const cSnap = await getDocs(
        query(collection(db, 'users', uid, 'backups', bDoc.id, 'chunks'), where('uid', '==', uid), limit(200))
      );
      const batch = writeBatch(db);
      cSnap.docs.forEach((d) => batch.delete(d.ref));
      if (!cSnap.empty) await batch.commit();
      await deleteDoc(bDoc.ref);
    }

    // Delete addons & devices
    for (const top of ['addons', 'devices']) {
      const snap = await getDocs(query(collection(db, 'users', uid, top), where('uid', '==', uid), limit(200)));
      const batch = writeBatch(db);
      snap.docs.forEach((d) => batch.delete(d.ref));
      if (!snap.empty) await batch.commit();
    }

    await deleteDoc(doc(db, 'users', uid));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

// ---------- Realtime Listeners (Bounded & Scoped by uid) ----------
export function subscribeProfiles(
  uid: string,
  onData: (profiles: CloudProfileDoc[]) => void
): Unsubscribe {
  const path = `users/${uid}/profiles`;
  const q = query(collection(db, 'users', uid, 'profiles'), where('uid', '==', uid), limit(12));
  return onSnapshot(
    q,
    (snap) => {
      onData(snap.docs.map((d) => d.data() as CloudProfileDoc));
    },
    (error) => handleFirestoreError(error, OperationType.LIST, path)
  );
}

export function subscribeDevices(
  uid: string,
  onData: (devices: CloudDeviceDoc[]) => void
): Unsubscribe {
  const path = `users/${uid}/devices`;
  const q = query(collection(db, 'users', uid, 'devices'), where('uid', '==', uid), limit(30));
  return onSnapshot(
    q,
    (snap) => onData(snap.docs.map((d) => d.data() as CloudDeviceDoc)),
    (error) => handleFirestoreError(error, OperationType.LIST, path)
  );
}

export function subscribeBackups(
  uid: string,
  onData: (backups: CloudBackupDoc[]) => void
): Unsubscribe {
  const path = `users/${uid}/backups`;
  const q = query(collection(db, 'users', uid, 'backups'), where('uid', '==', uid), limit(20));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs.map((d) => d.data() as CloudBackupDoc);
      list.sort((a, b) => (b.createdAt?.toMillis() ?? 0) - (a.createdAt?.toMillis() ?? 0));
      onData(list);
    },
    (error) => handleFirestoreError(error, OperationType.LIST, path)
  );
}

export function subscribeProfileCollection<T>(
  uid: string,
  profileId: string,
  subcollection: 'watchHistory' | 'continueWatching' | 'favorites' | 'watchlist' | 'audioMappings',
  maxDocs: number,
  onData: (items: T[], hasPendingWrites: boolean) => void
): Unsubscribe {
  const safeProfile = sanitizeDocId(profileId, 'default');
  const path = `users/${uid}/profiles/${safeProfile}/${subcollection}`;
  const q = query(
    collection(db, 'users', uid, 'profiles', safeProfile, subcollection),
    where('uid', '==', uid),
    limit(maxDocs)
  );
  return onSnapshot(
    q,
    (snap) => {
      onData(
        snap.docs.map((d) => d.data() as T),
        snap.metadata.hasPendingWrites
      );
    },
    (error) => handleFirestoreError(error, OperationType.LIST, path)
  );
}

export function subscribeCloudAddons(
  uid: string,
  onData: (addons: CloudAddonRecord[], hasPendingWrites: boolean) => void
): Unsubscribe {
  const path = `users/${uid}/addons`;
  const q = query(collection(db, 'users', uid, 'addons'), where('uid', '==', uid), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      onData(
        snap.docs.map((d) => d.data() as CloudAddonRecord),
        snap.metadata.hasPendingWrites
      );
    },
    (error) => handleFirestoreError(error, OperationType.LIST, path)
  );
}

export async function fetchPublicAppConfigDocs(): Promise<Record<string, Record<string, unknown>>> {
  try {
    const q = query(
      collection(db, 'appConfig'),
      where('configId', 'in', ['general', 'maintenance', 'version']),
      limit(5)
    );
    const snap = await getDocs(q);
    const out: Record<string, Record<string, unknown>> = {};
    snap.docs.forEach((d) => {
      out[d.id] = d.data() as Record<string, unknown>;
    });
    return out;
  } catch {
    return {};
  }
}
