import React, { useState } from 'react';
import {
  ArrowLeft,
  Baby,
  Check,
  Edit3,
  Lock,
  Plus,
  Trash2,
} from 'lucide-react';
import { ACCENT_PRESETS, AspectRatioMode, SUPPORTED_AUDIO_LANGUAGES } from '@/models/types';
import { useApp } from '@/state/AppContext';
import { useFirebase } from '@/firebase/FirebaseContext';
import type { CloudProfileDoc } from '@/firebase/cloudSyncService';
import { NoirModal, NoirSwitch } from '@/components/VantaComponents';

export const ProfileSelectionScreen: React.FC = () => {
  const { goBack, showToast, updateSettings } = useApp();
  const {
    user,
    isEmailVerified,
    cloudProfiles,
    activeCloudProfileId,
    selectCloudProfile,
    saveCloudProfile,
    removeCloudProfile,
    verifyProfilePin,
  } = useFirebase();

  const [editing, setEditing] = useState<CloudProfileDoc | 'new' | null>(null);
  const [name, setName] = useState('');
  const [color, setColor] = useState(ACCENT_PRESETS[0].hex);
  const [isKids, setIsKids] = useState(false);
  const [pin, setPin] = useState('');
  const [audioLang, setAudioLang] = useState('ta');
  const [subLang, setSubLang] = useState('en');
  const [aspectMode, setAspectMode] = useState<AspectRatioMode>(AspectRatioMode.FIT);
  const [autoNext, setAutoNext] = useState(true);
  const [saving, setSaving] = useState(false);

  const [pinChallenge, setPinChallenge] = useState<CloudProfileDoc | null>(null);
  const [pinAttempt, setPinAttempt] = useState('');
  const [pinError, setPinError] = useState('');

  const openEditor = (target: CloudProfileDoc | 'new') => {
    setEditing(target);
    if (target === 'new') {
      setName('');
      setColor(ACCENT_PRESETS[0].hex);
      setIsKids(false);
      setPin('');
      setAudioLang('ta');
      setSubLang('en');
      setAspectMode(AspectRatioMode.FIT);
      setAutoNext(true);
    } else {
      setName(target.name);
      setColor(target.avatarColorHex);
      setIsKids(target.isKids);
      setPin('');
      setAudioLang(target.preferredAudioLanguage);
      setSubLang(target.preferredSubtitleLanguage);
      setAspectMode((target.aspectRatioMode as AspectRatioMode) || AspectRatioMode.FIT);
      setAutoNext(target.autoNextEpisode ?? true);
    }
  };

  const applyProfile = (profile: CloudProfileDoc) => {
    selectCloudProfile(profile.profileId);
    updateSettings({
      preferredAudioLanguage: profile.preferredAudioLanguage,
      preferredSubtitleLanguage: profile.preferredSubtitleLanguage,
      aspectRatioMode: (profile.aspectRatioMode as AspectRatioMode) || AspectRatioMode.FIT,
      autoNextEpisode: profile.autoNextEpisode ?? true,
    });
    showToast(`Switched to ${profile.name}`, 'success');
  };

  const handleSelectProfile = (profile: CloudProfileDoc) => {
    if (profile.pinHash && profile.profileId !== activeCloudProfileId) {
      setPinAttempt('');
      setPinError('');
      setPinChallenge(profile);
      return;
    }
    applyProfile(profile);
  };

  const handlePinUnlock = (e: React.FormEvent) => {
    e.preventDefault();
    if (!pinChallenge) return;
    if (verifyProfilePin(pinChallenge, pinAttempt)) {
      const target = pinChallenge;
      setPinChallenge(null);
      applyProfile(target);
    } else {
      setPinError('Incorrect PIN.');
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    setSaving(true);
    try {
      const id = await saveCloudProfile({
        profileId: editing && editing !== 'new' ? editing.profileId : undefined,
        name: name.trim(),
        avatarColorHex: color,
        isKids,
        pin: pin.trim() || undefined,
        preferredAudioLanguage: audioLang,
        preferredSubtitleLanguage: subLang,
        aspectRatioMode: aspectMode,
        autoNextEpisode: autoNext,
      });
      selectCloudProfile(id);
      setEditing(null);
      showToast(editing === 'new' ? 'Cloud profile created' : 'Profile updated', 'success');
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Could not save profile', 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="min-h-screen bg-black pb-20">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 h-16 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={goBack}
            aria-label="Back"
            className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 cursor-pointer"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <h1 className="font-display text-lg font-bold text-white">Cloud Profiles</h1>
        </div>
        {user && isEmailVerified && (
          <button
            type="button"
            onClick={() => openEditor('new')}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
          >
            <Plus className="w-3.5 h-3.5" />
            New Profile
          </button>
        )}
      </header>

      <main className="max-w-3xl mx-auto px-4 md:px-6 pt-8 space-y-6">
        {!user || !isEmailVerified ? (
          <div className="p-6 rounded-2xl bg-[#0B0B0D] border border-[#26262B] text-center space-y-2">
            <p className="text-sm font-semibold text-white">Sign in with a verified account</p>
            <p className="text-xs text-zinc-400">
              Multi-profile cloud isolation requires a verified account. Local profiles remain available on the Profile tab.
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            {cloudProfiles.map((p) => {
              const active = p.profileId === activeCloudProfileId;
              return (
                <div
                  key={p.profileId}
                  className={`p-5 rounded-2xl bg-[#0B0B0D] border transition ${
                    active ? 'border-[var(--vanta-accent)]/70' : 'border-[#26262B] hover:border-white/20'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <button
                      type="button"
                      onClick={() => handleSelectProfile(p)}
                      className="flex items-center gap-3.5 text-left cursor-pointer min-w-0 flex-1"
                    >
                      <div
                        className="w-14 h-14 rounded-2xl flex items-center justify-center font-display font-bold text-xl text-white shrink-0"
                        style={{ backgroundColor: p.avatarColorHex }}
                      >
                        {p.avatarGlyph}
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <p className="text-base font-semibold text-white truncate">{p.name}</p>
                          {p.isKids && (
                            <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded bg-sky-500/20 text-sky-300 text-[10px] font-semibold">
                              <Baby className="w-3 h-3" /> Kids
                            </span>
                          )}
                          {p.pinHash && <Lock className="w-3.5 h-3.5 text-amber-400 shrink-0" />}
                        </div>
                        <p className="text-xs text-zinc-500 mt-1">
                          Audio: {p.preferredAudioLanguage.toUpperCase()} · Subs:{' '}
                          {p.preferredSubtitleLanguage.toUpperCase()}
                        </p>
                        {active && (
                          <p className="text-[11px] text-[var(--vanta-accent)] mt-1 inline-flex items-center gap-1 font-medium">
                            <Check className="w-3 h-3" /> Active profile
                          </p>
                        )}
                      </div>
                    </button>
                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={() => openEditor(p)}
                        aria-label={`Edit ${p.name}`}
                        className="p-2 rounded-lg text-zinc-400 hover:text-white hover:bg-white/10 cursor-pointer"
                      >
                        <Edit3 className="w-4 h-4" />
                      </button>
                      {!p.isDefault && cloudProfiles.length > 1 && (
                        <button
                          type="button"
                          onClick={async () => {
                            await removeCloudProfile(p.profileId);
                            showToast(`Deleted "${p.name}"`, 'info');
                          }}
                          aria-label={`Delete ${p.name}`}
                          className="p-2 rounded-lg text-zinc-500 hover:text-rose-400 hover:bg-rose-500/10 cursor-pointer"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </main>

      {editing && (
        <NoirModal
          title={editing === 'new' ? 'Create Cloud Profile' : 'Edit Profile'}
          onClose={() => setEditing(null)}
        >
          <form onSubmit={handleSave} className="space-y-4">
            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Profile Name</label>
              <input
                type="text"
                required
                maxLength={40}
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g., Gowtham, Living Room, Kids"
                className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Avatar Color</label>
              <div className="flex gap-2">
                {ACCENT_PRESETS.map((p) => (
                  <button
                    key={p.hex}
                    type="button"
                    onClick={() => setColor(p.hex)}
                    className={`w-8 h-8 rounded-full border-2 cursor-pointer ${
                      color === p.hex ? 'border-white scale-110' : 'border-transparent'
                    }`}
                    style={{ backgroundColor: p.hex }}
                  />
                ))}
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="block text-xs text-zinc-400 mb-1">Audio Language</label>
                <select
                  value={audioLang}
                  onChange={(e) => setAudioLang(e.target.value)}
                  className="w-full h-9 px-2.5 rounded-xl bg-[#131316] border border-[#26262B] text-xs text-white"
                >
                  {SUPPORTED_AUDIO_LANGUAGES.map((l) => (
                    <option key={l.code} value={l.code}>
                      {l.name}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-xs text-zinc-400 mb-1">Subtitle Language</label>
                <select
                  value={subLang}
                  onChange={(e) => setSubLang(e.target.value)}
                  className="w-full h-9 px-2.5 rounded-xl bg-[#131316] border border-[#26262B] text-xs text-white"
                >
                  {SUPPORTED_AUDIO_LANGUAGES.map((l) => (
                    <option key={l.code} value={l.code}>
                      {l.name}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div>
              <label className="block text-xs text-zinc-400 mb-1">Optional 4-Digit PIN</label>
              <input
                type="password"
                inputMode="numeric"
                maxLength={8}
                value={pin}
                onChange={(e) => setPin(e.target.value.replace(/\D/g, ''))}
                placeholder="Stored as salted hash (leave blank to keep)"
                className="w-full h-9 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-xs text-white"
              />
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs text-zinc-200">Kids Profile</span>
              <NoirSwitch checked={isKids} onChange={setIsKids} label="Kids profile" />
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs text-zinc-200">Auto-play Next Episode</span>
              <NoirSwitch checked={autoNext} onChange={setAutoNext} label="Auto-play next" />
            </div>

            <button
              type="submit"
              disabled={saving}
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer disabled:opacity-50"
            >
              {saving ? 'Saving…' : 'Save Profile'}
            </button>
          </form>
        </NoirModal>
      )}

      {pinChallenge && (
        <NoirModal title={`Unlock ${pinChallenge.name}`} onClose={() => setPinChallenge(null)}>
          <form onSubmit={handlePinUnlock} className="space-y-3">
            <p className="text-xs text-zinc-400">Enter the PIN to switch to this profile.</p>
            <input
              type="password"
              inputMode="numeric"
              autoFocus
              value={pinAttempt}
              onChange={(e) => setPinAttempt(e.target.value.replace(/\D/g, ''))}
              placeholder="PIN"
              className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-center tracking-[0.4em] font-mono text-white"
            />
            {pinError && <p className="text-xs text-rose-400">{pinError}</p>}
            <button
              type="submit"
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
            >
              Unlock
            </button>
          </form>
        </NoirModal>
      )}
    </div>
  );
};
