import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  ArrowLeft,
  Cloud,
  CloudOff,
  Download,
  Laptop,
  LogOut,
  MailWarning,
  RefreshCw,
  ShieldCheck,
  Smartphone,
  Trash2,
  Tv,
  Upload,
  Users,
} from 'lucide-react';
import { useApp } from '@/state/AppContext';
import { useFirebase } from '@/firebase/FirebaseContext';
import { loadAllAudioSyncConfigs } from '@/core/storage';
import {
  SyncCategoryToggles,
  estimateDailyFirestoreUsage,
  hasMigratableGuestData,
} from '@/firebase/syncHelpers';
import { NoirModal, NoirSwitch } from '@/components/VantaComponents';

const CATEGORY_LABELS: Array<{ key: keyof SyncCategoryToggles; label: string }> = [
  { key: 'watchHistory', label: 'Watch History' },
  { key: 'continueWatching', label: 'Continue Watching' },
  { key: 'favorites', label: 'Favorites' },
  { key: 'watchlist', label: 'Watchlist' },
  { key: 'addons', label: 'Add-ons' },
  { key: 'playerSettings', label: 'Player Settings' },
  { key: 'audioMapping', label: 'Audio Mapping' },
  { key: 'searchHistory', label: 'Search History' },
];

function formatRelativeTime(ms: number | null): string {
  if (!ms) return 'Never';
  const diffSec = Math.floor((Date.now() - ms) / 1000);
  if (diffSec < 15) return 'Just now';
  if (diffSec < 60) return `${diffSec}s ago`;
  const min = Math.floor(diffSec / 60);
  if (min < 60) return `${min}m ago`;
  const hr = Math.floor(min / 60);
  if (hr < 24) return `${hr}h ago`;
  return new Date(ms).toLocaleDateString();
}

export const CloudSyncScreen: React.FC = () => {
  const {
    goBack,
    navigate,
    settings,
    profiles,
    watchlist,
    favorites,
    history,
    searchHistory,
    watchProgress,
    extensions,
    showToast,
  } = useApp();

  const {
    user,
    isEmailVerified,
    cloudSyncEnabled,
    setCloudSyncEnabled,
    syncCategories,
    toggleSyncCategory,
    syncStatus,
    syncError,
    lastSyncedAtMs,
    pendingCount,
    deviceId,
    devices,
    backups,
    cloudProfiles,
    migrationCompleted,
    markMigrationCompleted,
    syncNow,
    createBackupSnapshot,
    fetchBackupData,
    deleteAllCloudData,
    deleteAccountAndCloudData,
    revokeConnectedDevice,
    resendVerification,
    recheckVerification,
    updateDisplayName,
    signOut,
  } = useFirebase();

  const [busyAction, setBusyAction] = useState<'none' | 'sync' | 'backup' | 'restore'>('none');
  const [showRestoreModal, setShowRestoreModal] = useState(false);
  const [showDeleteCloudModal, setShowDeleteCloudModal] = useState(false);
  const [showDeleteAccountModal, setShowDeleteAccountModal] = useState(false);
  const [editNameOpen, setEditNameOpen] = useState(false);
  const [nameInput, setNameInput] = useState('');

  const audioConfigs = useMemo(() => loadAllAudioSyncConfigs(), []);
  const showMigrationBanner = useMemo(
    () =>
      Boolean(
        user &&
          isEmailVerified &&
          !migrationCompleted &&
          hasMigratableGuestData({
            profiles: profiles.length,
            watchlist: watchlist.length,
            favorites: favorites.length,
            watchProgress: watchProgress.length,
            history: history.length,
            searchHistory: searchHistory.length,
            extensions: extensions.length,
            audioMappings: Object.keys(audioConfigs).length,
          })
      ),
    [user, isEmailVerified, migrationCompleted, profiles.length, watchlist.length, favorites.length, watchProgress.length, history.length, searchHistory.length, extensions.length, audioConfigs]
  );

  const quotaEstimate = useMemo(
    () =>
      estimateDailyFirestoreUsage({
        hoursWatchedPerDay: 2,
        favoriteActionsPerDay: 8,
        deviceSwitchesPerDay: 2,
      }),
    []
  );

  const localState = {
    settings,
    watchlist,
    favorites,
    history,
    watchProgress,
    extensions,
    audioSyncConfigs: audioConfigs,
  };

  const handleSyncNow = async () => {
    setBusyAction('sync');
    const res = await syncNow(localState);
    setBusyAction('none');
    showToast(res.message, res.ok ? 'success' : 'error');
  };

  const handleBackupNow = async () => {
    setBusyAction('backup');
    const res = await createBackupSnapshot(`NOIR Backup ${new Date().toLocaleDateString()}`, localState);
    setBusyAction('none');
    showToast(res.message, res.ok ? 'success' : 'error');
  };

  const handleRestoreBackup = async (backupId: string) => {
    setBusyAction('restore');
    const data = await fetchBackupData(backupId);
    setBusyAction('none');
    setShowRestoreModal(false);
    if (!data) {
      showToast('Could not read backup chunks', 'error');
      return;
    }
    const count = Object.values(data).reduce((acc, arr) => acc + arr.length, 0);
    showToast(`Loaded backup (${count} records verified).`, 'success');
  };

  const statusLabel =
    syncStatus === 'syncing'
      ? 'Syncing…'
      : syncStatus === 'synced'
      ? 'Up to date'
      : syncStatus === 'offline'
      ? 'Offline (queued locally)'
      : syncStatus === 'unverified'
      ? 'Verify email to sync'
      : syncStatus === 'disabled'
      ? 'Paused'
      : syncStatus === 'error'
      ? 'Attention needed'
      : 'Guest mode (local only)';

  const statusColor =
    syncStatus === 'synced'
      ? 'text-emerald-400'
      : syncStatus === 'syncing'
      ? 'text-sky-400'
      : syncStatus === 'error' || syncStatus === 'unverified'
      ? 'text-amber-400'
      : 'text-zinc-400';

  const DeviceIcon = (platform: string) => {
    if (platform === 'android_tv') return Tv;
    if (platform === 'android' || platform === 'ios') return Smartphone;
    return Laptop;
  };

  return (
    <div className="min-h-screen bg-black pb-24">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 h-16 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={goBack}
            aria-label="Back"
            className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <h1 className="font-display text-lg font-bold text-white">Cloud Sync & Account</h1>
        </div>
        {user && (
          <button
            type="button"
            onClick={() => navigate('profiles')}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-xs font-medium text-white hover:border-white/25 cursor-pointer"
          >
            <Users className="w-3.5 h-3.5 text-[var(--vanta-accent)]" />
            Profiles ({cloudProfiles.length || 1})
          </button>
        )}
      </header>

      <main className="max-w-3xl mx-auto px-4 md:px-6 pt-5 space-y-5">
        {/* Account Card */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B]">
          {!user ? (
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div className="flex items-center gap-3.5">
                <div className="w-14 h-14 rounded-2xl bg-[#131316] border border-[#26262B] flex items-center justify-center text-zinc-400">
                  <CloudOff className="w-6 h-6" />
                </div>
                <div>
                  <h2 className="font-display text-base font-semibold text-white">Guest Mode Active</h2>
                  <p className="text-xs text-zinc-400 mt-0.5">
                    Sign in to synchronize your library, profiles, and playback across devices.
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => navigate('auth')}
                className="px-5 py-2.5 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer shrink-0"
              >
                Sign In / Register
              </button>
            </div>
          ) : (
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div className="flex items-center gap-3.5 min-w-0">
                {user.photoURL ? (
                  <img
                    src={user.photoURL}
                    alt={user.displayName || 'User'}
                    className="w-14 h-14 rounded-2xl object-cover border border-[#26262B] shrink-0"
                  />
                ) : (
                  <div className="w-14 h-14 rounded-2xl bg-[var(--vanta-accent)] flex items-center justify-center font-display text-xl font-bold text-white shrink-0">
                    {(user.displayName || user.email || 'N').charAt(0).toUpperCase()}
                  </div>
                )}
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <h2 className="font-display text-base font-bold text-white truncate">
                      {user.displayName || 'NOIR User'}
                    </h2>
                    <button
                      type="button"
                      onClick={() => {
                        setNameInput(user.displayName || '');
                        setEditNameOpen(true);
                      }}
                      className="text-[11px] text-zinc-400 hover:text-white underline cursor-pointer"
                    >
                      Edit
                    </button>
                  </div>
                  <p className="text-xs text-zinc-400 truncate">{user.email}</p>
                  <p className="text-[11px] text-zinc-500 mt-0.5">
                    {user.providerData.some((p) => p.providerId === 'google.com')
                      ? 'Connected Google Account'
                      : 'Email & Password Account'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={async () => {
                  await signOut();
                  showToast('Signed out. Local guest library retained.', 'info');
                }}
                className="inline-flex items-center justify-center gap-1.5 px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-zinc-200 text-xs font-medium hover:border-white/25 cursor-pointer shrink-0"
              >
                <LogOut className="w-3.5 h-3.5" />
                Sign Out
              </button>
            </div>
          )}
        </section>

        {/* Email verification notice for unverified password signups */}
        {user && !isEmailVerified && (
          <section className="p-4 rounded-2xl bg-amber-500/10 border border-amber-500/30 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-3">
              <MailWarning className="w-5 h-5 text-amber-400 shrink-0 mt-0.5" />
              <div>
                <p className="text-sm font-semibold text-amber-200">Verify your email to enable cloud writes</p>
                <p className="text-xs text-amber-200/80 mt-0.5">
                  Security rules require a verified email before syncing private data.
                </p>
              </div>
            </div>
            <div className="flex gap-2 shrink-0">
              <button
                type="button"
                onClick={async () => {
                  const res = await resendVerification();
                  showToast(res.message || 'Verification sent', res.ok ? 'success' : 'error');
                }}
                className="px-3 py-1.5 rounded-lg bg-amber-500/20 text-amber-100 text-xs font-semibold cursor-pointer"
              >
                Resend
              </button>
              <button
                type="button"
                onClick={async () => {
                  const verified = await recheckVerification();
                  showToast(verified ? 'Email verified! Sync enabled.' : 'Still awaiting verification.', verified ? 'success' : 'info');
                }}
                className="px-3 py-1.5 rounded-lg bg-white/10 text-white text-xs font-semibold cursor-pointer"
              >
                I Verified
              </button>
            </div>
          </section>
        )}

        {/* Guest Data Migration Offer */}
        {showMigrationBanner && (
          <section className="p-4 rounded-2xl bg-[#111319] border border-[var(--vanta-accent)]/40 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <p className="text-sm font-semibold text-white">Migrate existing local NOIR data?</p>
              <p className="text-xs text-zinc-400 mt-0.5">
                Merge your local watchlist ({watchlist.length}), favorites ({favorites.length}), and progress ({watchProgress.length}) into your cloud account without deleting local copies.
              </p>
            </div>
            <div className="flex gap-2 shrink-0">
              <button
                type="button"
                onClick={handleSyncNow}
                className="px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
              >
                Migrate Now
              </button>
              <button
                type="button"
                onClick={() => markMigrationCompleted()}
                className="px-3 py-2 rounded-xl bg-[#1A1A1F] text-zinc-300 text-xs font-medium cursor-pointer"
              >
                Skip
              </button>
            </div>
          </section>
        )}

        {/* Sync Status Panel */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Cloud className={`w-5 h-5 ${syncStatus === 'syncing' ? 'animate-pulse text-sky-400' : 'text-[var(--vanta-accent)]'}`} />
              <h2 className="font-display text-base font-semibold text-white">Cloud Sync</h2>
            </div>
            <NoirSwitch checked={cloudSyncEnabled} onChange={setCloudSyncEnabled} label="Enable cloud sync" />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs">
            <div className="p-3 rounded-xl bg-[#131316] border border-[#26262B]">
              <p className="text-zinc-500">Sync Status</p>
              <p className={`font-semibold mt-0.5 ${statusColor}`}>{statusLabel}</p>
            </div>
            <div className="p-3 rounded-xl bg-[#131316] border border-[#26262B]">
              <p className="text-zinc-500">Last Synced</p>
              <p className="font-semibold text-white mt-0.5">{formatRelativeTime(lastSyncedAtMs)}</p>
            </div>
            <div className="p-3 rounded-xl bg-[#131316] border border-[#26262B]">
              <p className="text-zinc-500">Pending Changes</p>
              <p className="font-semibold text-white mt-0.5">{pendingCount}</p>
            </div>
          </div>

          {syncError && (
            <p className="text-xs text-rose-300 bg-rose-500/10 border border-rose-500/30 rounded-xl px-3 py-2">
              {syncError}
            </p>
          )}

          {/* Category Toggles */}
          <div className="divide-y divide-[#1f1f24] pt-1">
            {CATEGORY_LABELS.map(({ key, label }) => (
              <div key={key} className="flex items-center justify-between py-2.5">
                <span className="text-sm text-zinc-200">{label}</span>
                <NoirSwitch
                  checked={syncCategories[key]}
                  onChange={() => toggleSyncCategory(key)}
                  label={label}
                />
              </div>
            ))}
          </div>

          {/* Primary Sync Actions */}
          <div className="flex flex-wrap gap-2.5 pt-2">
            <button
              type="button"
              disabled={!user || !isEmailVerified || busyAction !== 'none'}
              onClick={handleSyncNow}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition disabled:opacity-40 cursor-pointer"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${busyAction === 'sync' ? 'animate-spin' : ''}`} />
              Sync Now
            </button>
            <button
              type="button"
              disabled={!user || !isEmailVerified || busyAction !== 'none'}
              onClick={handleBackupNow}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium hover:border-white/25 transition disabled:opacity-40 cursor-pointer"
            >
              <Upload className="w-3.5 h-3.5" />
              Backup Now
            </button>
            <button
              type="button"
              disabled={!user || backups.length === 0 || busyAction !== 'none'}
              onClick={() => setShowRestoreModal(true)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium hover:border-white/25 transition disabled:opacity-40 cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              Restore Backup ({backups.length})
            </button>
          </div>
        </section>

        {/* Connected Devices */}
        {user && (
          <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-3">
            <h2 className="font-display text-base font-semibold text-white">Connected Devices</h2>
            {devices.length === 0 ? (
              <p className="text-xs text-zinc-500">This device will appear after your first verified sync.</p>
            ) : (
              <div className="space-y-2">
                {devices.map((d) => {
                  const Icon = DeviceIcon(d.platform);
                  const isCurrent = d.deviceId === deviceId;
                  return (
                    <div
                      key={d.deviceId}
                      className="flex items-center justify-between gap-3 p-3 rounded-xl bg-[#131316] border border-[#26262B]"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <Icon className="w-4 h-4 text-[var(--vanta-accent)] shrink-0" />
                        <div className="min-w-0">
                          <p className="text-xs font-semibold text-white truncate">
                            {d.name}{' '}
                            {isCurrent && <span className="text-emerald-400 font-normal">(This device)</span>}
                          </p>
                          <p className="text-[11px] text-zinc-500">
                            {d.revoked ? 'Revoked' : `Active · ${formatRelativeTime(d.lastActiveAt?.toMillis() ?? null)}`}
                          </p>
                        </div>
                      </div>
                      {!isCurrent && !d.revoked && (
                        <button
                          type="button"
                          onClick={async () => {
                            await revokeConnectedDevice(d.deviceId);
                            showToast(`Revoked ${d.name}`, 'info');
                          }}
                          className="text-[11px] text-rose-400 hover:text-rose-300 cursor-pointer shrink-0"
                        >
                          Revoke
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {/* Free-Tier Cost Estimate */}
        <section className="p-4 rounded-2xl bg-[#0B0B0D] border border-[#26262B] flex items-start gap-3">
          <ShieldCheck className="w-5 h-5 text-emerald-400 shrink-0 mt-0.5" />
          <div className="text-xs text-zinc-400 leading-relaxed">
            <p className="font-semibold text-zinc-200">Free-Tier Usage Estimate</p>
            <p className="mt-0.5">
              Typical use (2h/day watching, 60s cloud progress throttling) uses ~{quotaEstimate.estimatedReads} reads ({quotaEstimate.readBudgetPercent}%) and ~{quotaEstimate.estimatedWrites} writes ({quotaEstimate.writeBudgetPercent}%) of the daily Spark free-tier budget. Only metadata and URLs are synced—never video or audio files.
            </p>
          </div>
        </section>

        {/* Destructive Actions */}
        {user && (
          <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-rose-500/20 flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-sm font-semibold text-white">Danger Zone</p>
              <p className="text-xs text-zinc-500">Local device copies remain safe when deleting cloud data.</p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setShowDeleteCloudModal(true)}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-300 text-xs font-medium hover:bg-rose-500/20 cursor-pointer"
              >
                <Trash2 className="w-3.5 h-3.5" />
                Delete Cloud Data
              </button>
              <button
                type="button"
                onClick={() => setShowDeleteAccountModal(true)}
                className="px-3.5 py-2 rounded-xl bg-rose-600 text-white text-xs font-semibold hover:bg-rose-500 cursor-pointer"
              >
                Delete Account
              </button>
            </div>
          </section>
        )}
      </main>

      {showRestoreModal && (
        <NoirModal title="Restore Cloud Backup" onClose={() => setShowRestoreModal(false)}>
          <div className="space-y-2.5 max-h-72 overflow-y-auto">
            {backups.map((b) => (
              <div
                key={b.backupId}
                className="flex items-center justify-between gap-3 p-3 rounded-xl bg-[#131316] border border-[#26262B]"
              >
                <div className="min-w-0">
                  <p className="text-xs font-semibold text-white truncate">{b.label}</p>
                  <p className="text-[11px] text-zinc-500">
                    {b.totalItems} items · {b.chunkCount} chunks · v{b.schemaVersion}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => handleRestoreBackup(b.backupId)}
                  className="px-3 py-1.5 rounded-lg bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer shrink-0"
                >
                  Restore
                </button>
              </div>
            ))}
          </div>
        </NoirModal>
      )}

      {showDeleteCloudModal && (
        <NoirModal title="Delete All Cloud Data?" onClose={() => setShowDeleteCloudModal(false)}>
          <div className="space-y-4">
            <div className="flex items-start gap-2.5 text-xs text-zinc-300">
              <AlertTriangle className="w-4 h-4 text-rose-400 shrink-0 mt-0.5" />
              <p>
                This permanently removes your profiles, cloud history, favorites, watchlist, add-ons, devices, and backups from Firestore. Your local device data stays untouched.
              </p>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowDeleteCloudModal(false)}
                className="px-4 py-2 rounded-xl bg-[#1A1A1F] text-zinc-200 text-xs font-medium cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={async () => {
                  setShowDeleteCloudModal(false);
                  const res = await deleteAllCloudData();
                  showToast(res.message, res.ok ? 'success' : 'error');
                }}
                className="px-4 py-2 rounded-xl bg-rose-600 text-white text-xs font-semibold cursor-pointer"
              >
                Confirm Delete
              </button>
            </div>
          </div>
        </NoirModal>
      )}

      {showDeleteAccountModal && (
        <NoirModal title="Delete NOIR Account?" onClose={() => setShowDeleteAccountModal(false)}>
          <div className="space-y-4">
            <p className="text-xs text-zinc-300">
              This removes your cloud data and permanently deletes your authentication account.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowDeleteAccountModal(false)}
                className="px-4 py-2 rounded-xl bg-[#1A1A1F] text-zinc-200 text-xs font-medium cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={async () => {
                  setShowDeleteAccountModal(false);
                  const res = await deleteAccountAndCloudData();
                  showToast(res.message || 'Deleted', res.ok ? 'success' : 'error');
                  if (res.ok) navigate('home', { resetStack: true });
                }}
                className="px-4 py-2 rounded-xl bg-rose-600 text-white text-xs font-semibold cursor-pointer"
              >
                Delete Permanently
              </button>
            </div>
          </div>
        </NoirModal>
      )}

      {editNameOpen && (
        <NoirModal title="Edit Display Name" onClose={() => setEditNameOpen(false)}>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              const res = await updateDisplayName(nameInput);
              setEditNameOpen(false);
              showToast(res.message || 'Updated', res.ok ? 'success' : 'error');
            }}
            className="space-y-3"
          >
            <input
              type="text"
              required
              maxLength={80}
              value={nameInput}
              onChange={(e) => setNameInput(e.target.value)}
              className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white"
            />
            <button
              type="submit"
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
            >
              Save
            </button>
          </form>
        </NoirModal>
      )}
    </div>
  );
};
