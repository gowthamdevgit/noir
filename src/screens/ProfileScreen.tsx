import React, { useState } from 'react';
import {
  ChevronRight,
  Cloud,
  Download,
  KeyRound,
  Plus,
  Puzzle,
  Settings,
  Trash2,
  Upload,
  UserCheck,
  Users,
} from 'lucide-react';
import { ACCENT_PRESETS, SUPPORTED_AUDIO_LANGUAGES } from '@/models/types';
import { useApp } from '@/state/AppContext';
import { useFirebase } from '@/firebase/FirebaseContext';
import { NoirModal } from '@/components/VantaComponents';

export const ProfileScreen: React.FC = () => {
  const {
    profiles,
    activeProfile,
    switchProfile,
    createProfile,
    deleteProfile,
    settings,
    updateSettings,
    navigate,
    exportFullBackupJson,
    downloadFullBackup,
    restoreFullBackupJson,
    showToast,
  } = useApp();
  const { user, syncStatus, isEmailVerified, cloudProfiles } = useFirebase();

  const [showAddProfile, setShowAddProfile] = useState(false);
  const [newName, setNewName] = useState('');
  const [newColor, setNewColor] = useState(ACCENT_PRESETS[0].hex);

  const [showExport, setShowExport] = useState(false);
  const [showImport, setShowImport] = useState(false);
  const [importText, setImportText] = useState('');

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName.trim()) return;
    createProfile(newName.trim(), newColor);
    setNewName('');
    setShowAddProfile(false);
  };

  const handleCopyBackup = async () => {
    try {
      await navigator.clipboard.writeText(exportFullBackupJson());
      showToast('Backup JSON copied to clipboard', 'success');
    } catch {
      showToast('Could not copy to clipboard', 'error');
    }
  };

  const handleRestore = () => {
    const res = restoreFullBackupJson(importText);
    if (res.ok) {
      setImportText('');
      setShowImport(false);
    } else {
      showToast(res.message, 'error');
    }
  };

  return (
    <div className="min-h-screen bg-black pb-28">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 h-16 flex items-center justify-between">
        <h1 className="font-display text-xl font-bold text-white">Profile</h1>
        <button
          type="button"
          onClick={() => navigate('settings')}
          aria-label="Settings"
          className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
        >
          <Settings className="w-5 h-5" />
        </button>
      </header>

      <main className="max-w-3xl mx-auto px-4 md:px-6 pt-5 space-y-6">
        {/* Cloud Account & Sync Summary */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3.5 min-w-0">
            {user?.photoURL ? (
              <img
                src={user.photoURL}
                alt={user.displayName || 'Account'}
                className="w-12 h-12 rounded-2xl object-cover border border-[#26262B] shrink-0"
              />
            ) : (
              <div className="w-12 h-12 rounded-2xl bg-[#131316] border border-[#26262B] flex items-center justify-center text-[var(--vanta-accent)] shrink-0">
                <Cloud className="w-5 h-5" />
              </div>
            )}
            <div className="min-w-0">
              <p className="font-display text-base font-semibold text-white truncate">
                {user ? user.displayName || user.email : 'NOIR Cloud Sync'}
              </p>
              <p className="text-xs text-zinc-400 truncate mt-0.5">
                {user
                  ? `${isEmailVerified ? 'Cloud sync ready' : 'Email verification pending'} · ${syncStatus}`
                  : 'Sign in to sync watch progress, profiles, and add-ons'}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            {user ? (
              <>
                <button
                  type="button"
                  onClick={() => navigate('profiles')}
                  className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-xs font-medium text-white hover:border-white/25 cursor-pointer"
                >
                  <Users className="w-3.5 h-3.5" />
                  {cloudProfiles.length || 1}
                </button>
                <button
                  type="button"
                  onClick={() => navigate('cloudSync')}
                  className="px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
                >
                  Cloud Sync
                </button>
              </>
            ) : (
              <button
                type="button"
                onClick={() => navigate('auth')}
                className="px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
              >
                Sign In
              </button>
            )}
          </div>
        </section>

        {/* Local Profiles Switcher */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B]">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="font-display text-base font-semibold text-white">Local Profiles</h2>
              <p className="text-xs text-zinc-500 mt-0.5">Active: {activeProfile.name}</p>
            </div>
            <button
              type="button"
              onClick={() => setShowAddProfile(true)}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#1A1A1F] border border-[#26262B] hover:border-white/25 text-xs font-medium text-white cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" />
              New
            </button>
          </div>

          <div className="flex flex-wrap gap-3">
            {profiles.map((p) => {
              const active = p.id === activeProfile.id;
              return (
                <div
                  key={p.id}
                  className={`flex items-center gap-3 px-3.5 py-2.5 rounded-xl border transition ${
                    active
                      ? 'bg-[#1A1A1F] border-[var(--vanta-accent)]/60'
                      : 'bg-[#131316] border-[#26262B] hover:border-white/20'
                  }`}
                >
                  <button
                    type="button"
                    onClick={() => switchProfile(p.id)}
                    className="flex items-center gap-2.5 cursor-pointer"
                  >
                    <div
                      className="w-9 h-9 rounded-xl flex items-center justify-center font-display font-bold text-sm text-white"
                      style={{ backgroundColor: p.avatarColorHex }}
                    >
                      {p.avatarGlyph}
                    </div>
                    <div className="text-left">
                      <p className="text-sm font-medium text-white">{p.name}</p>
                      {active && (
                        <p className="text-[10px] text-[var(--vanta-accent)] flex items-center gap-1">
                          <UserCheck className="w-3 h-3" /> Active
                        </p>
                      )}
                    </div>
                  </button>
                  {profiles.length > 1 && (
                    <button
                      type="button"
                      onClick={() => deleteProfile(p.id)}
                      aria-label={`Delete ${p.name}`}
                      className="ml-1 p-1 text-zinc-500 hover:text-rose-400 cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        </section>

        {/* Audio & Subtitle Language Preferences */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-4">
          <h2 className="font-display text-base font-semibold text-white">Language Preferences</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Primary Audio Language</label>
              <select
                value={settings.preferredAudioLanguage}
                onChange={(e) => updateSettings({ preferredAudioLanguage: e.target.value })}
                className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              >
                {SUPPORTED_AUDIO_LANGUAGES.map((l) => (
                  <option key={l.code} value={l.code}>
                    {l.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Secondary Dubbed / Audio</label>
              <select
                value={settings.secondaryAudioLanguage}
                onChange={(e) => updateSettings({ secondaryAudioLanguage: e.target.value })}
                className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              >
                {SUPPORTED_AUDIO_LANGUAGES.map((l) => (
                  <option key={l.code} value={l.code}>
                    {l.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Preferred Subtitles</label>
              <select
                value={settings.preferredSubtitleLanguage}
                onChange={(e) => updateSettings({ preferredSubtitleLanguage: e.target.value })}
                className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              >
                {SUPPORTED_AUDIO_LANGUAGES.map((l) => (
                  <option key={l.code} value={l.code}>
                    {l.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Secondary Subtitles</label>
              <select
                value={settings.secondarySubtitleLanguage}
                onChange={(e) => updateSettings({ secondarySubtitleLanguage: e.target.value })}
                className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              >
                {SUPPORTED_AUDIO_LANGUAGES.map((l) => (
                  <option key={l.code} value={l.code}>
                    {l.name}
                  </option>
                ))}
              </select>
            </div>
          </div>
        </section>

        {/* Navigation Links */}
        <section className="rounded-2xl bg-[#0B0B0D] border border-[#26262B] divide-y divide-[#1f1f24] overflow-hidden">
          {[
            { icon: Cloud, title: 'Cloud Sync & Account', desc: 'Cross-device sync, connected devices, versioned backups', route: 'cloudSync' as const },
            { icon: Puzzle, title: 'Extensions & Add-ons', desc: 'Stremio, Nuvio repos, M3U playlists, updates & logs', route: 'extensions' as const },
            { icon: KeyRound, title: 'Integrations & API Keys', desc: 'Optional TMDB, MDBList, Trakt, OpenSubtitles, Jellyfin/Emby', route: 'integrations' as const },
            { icon: Settings, title: 'Settings', desc: 'Playback, codecs, subtitles, appearance, Home sections', route: 'settings' as const },
          ].map(({ icon: Icon, title, desc, route }) => (
            <button
              key={route}
              type="button"
              onClick={() => navigate(route)}
              className="w-full flex items-center justify-between gap-4 px-5 py-4 hover:bg-[#131316] transition text-left cursor-pointer"
            >
              <div className="flex items-center gap-3.5 min-w-0">
                <div className="w-10 h-10 rounded-xl bg-[#131316] border border-[#26262B] flex items-center justify-center text-[var(--vanta-accent)] shrink-0">
                  <Icon className="w-[18px] h-[18px]" />
                </div>
                <div className="min-w-0">
                  <p className="text-sm font-semibold text-white">{title}</p>
                  <p className="text-xs text-zinc-500 truncate mt-0.5">{desc}</p>
                </div>
              </div>
              <ChevronRight className="w-4 h-4 text-zinc-500 shrink-0" />
            </button>
          ))}
        </section>

        {/* Backup & Restore */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B]">
          <h2 className="font-display text-base font-semibold text-white mb-1">Backup & Restore</h2>
          <p className="text-xs text-zinc-500 mb-4">
            Export or restore your local settings, profiles, watch progress, and extension URLs.
          </p>
          <div className="flex flex-wrap gap-2.5">
            <button
              type="button"
              onClick={downloadFullBackup}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              Download Backup
            </button>
            <button
              type="button"
              onClick={() => setShowExport(true)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium hover:border-white/25 transition cursor-pointer"
            >
              View JSON
            </button>
            <button
              type="button"
              onClick={() => setShowImport(true)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium hover:border-white/25 transition cursor-pointer"
            >
              <Upload className="w-3.5 h-3.5" />
              Restore JSON
            </button>
          </div>
        </section>
      </main>

      {showAddProfile && (
        <NoirModal title="Create Profile" onClose={() => setShowAddProfile(false)}>
          <form onSubmit={handleCreate} className="space-y-4">
            <input
              type="text"
              required
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Profile name"
              className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
            />
            <div className="flex gap-2">
              {ACCENT_PRESETS.map((p) => (
                <button
                  key={p.hex}
                  type="button"
                  onClick={() => setNewColor(p.hex)}
                  className={`w-8 h-8 rounded-full border-2 cursor-pointer ${
                    newColor === p.hex ? 'border-white scale-110' : 'border-transparent'
                  }`}
                  style={{ backgroundColor: p.hex }}
                  title={p.name}
                />
              ))}
            </div>
            <button
              type="submit"
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
            >
              Create
            </button>
          </form>
        </NoirModal>
      )}

      {showExport && (
        <NoirModal title="Export Backup JSON" onClose={() => setShowExport(false)}>
          <textarea
            readOnly
            value={exportFullBackupJson()}
            className="w-full h-64 p-3 rounded-xl bg-[#131316] border border-[#26262B] font-mono text-xs text-zinc-300 focus:outline-none"
          />
          <button
            type="button"
            onClick={handleCopyBackup}
            className="mt-3 w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
          >
            Copy to Clipboard
          </button>
        </NoirModal>
      )}

      {showImport && (
        <NoirModal title="Restore Backup JSON" onClose={() => setShowImport(false)}>
          <textarea
            value={importText}
            onChange={(e) => setImportText(e.target.value)}
            placeholder="Paste exported NOIR backup JSON…"
            className="w-full h-56 p-3 rounded-xl bg-[#131316] border border-[#26262B] font-mono text-xs text-zinc-200 focus:border-[var(--vanta-accent)] focus:outline-none"
          />
          <button
            type="button"
            onClick={handleRestore}
            className="mt-3 w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
          >
            Restore Now
          </button>
        </NoirModal>
      )}
    </div>
  );
};
