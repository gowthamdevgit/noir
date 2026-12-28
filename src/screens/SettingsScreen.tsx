import React, { useMemo } from 'react';
import { ArrowDown, ArrowLeft, ArrowUp, ChevronRight, Cloud, Cpu } from 'lucide-react';
import {
  ACCENT_PRESETS,
  BUFFER_PROFILES,
  BufferProfile,
  HOME_SECTION_TITLES,
  HomeSectionType,
} from '@/models/types';
import { useApp } from '@/state/AppContext';
import { useFirebase } from '@/firebase/FirebaseContext';
import { MediaBadge, NoirSwitch } from '@/components/VantaComponents';

function detectBrowserCodecs(): Array<{ label: string; supported: boolean }> {
  const v = document.createElement('video');
  const check = (mime: string) => Boolean(v.canPlayType(mime));
  return [
    { label: 'H.264 / AVC', supported: check('video/mp4; codecs="avc1.42E01E"') },
    { label: 'HEVC / H.265', supported: check('video/mp4; codecs="hvc1.1.6.L93.B0"') || check('video/mp4; codecs="hev1.1.6.L93.B0"') },
    { label: 'AV1', supported: check('video/mp4; codecs="av01.0.05M.08"') },
    { label: 'VP9', supported: check('video/webm; codecs="vp9"') },
    { label: 'AAC', supported: check('audio/mp4; codecs="mp4a.40.2"') },
    { label: 'Opus', supported: check('audio/webm; codecs="opus"') },
    { label: 'AC3 / Dolby Digital', supported: check('audio/mp4; codecs="ac-3"') },
    { label: 'EAC3 / DD+', supported: check('audio/mp4; codecs="ec-3"') },
  ];
}

export const SettingsScreen: React.FC = () => {
  const { goBack, navigate, settings, updateSettings } = useApp();
  const { user, syncStatus } = useFirebase();
  const codecs = useMemo(() => detectBrowserCodecs(), []);

  const moveHomeSection = (type: HomeSectionType, dir: 'up' | 'down') => {
    updateSettings((prev) => {
      const sorted = [...prev.homeSections].sort((a, b) => a.order - b.order);
      const idx = sorted.findIndex((s) => s.type === type);
      const target = dir === 'up' ? idx - 1 : idx + 1;
      if (idx < 0 || target < 0 || target >= sorted.length) return prev;
      const tmp = sorted[idx];
      sorted[idx] = sorted[target];
      sorted[target] = tmp;
      return {
        ...prev,
        homeSections: sorted.map((s, i) => ({ ...s, order: i })),
      };
    });
  };

  const toggleHomeSection = (type: HomeSectionType) => {
    updateSettings((prev) => ({
      ...prev,
      homeSections: prev.homeSections.map((s) => (s.type === type ? { ...s, enabled: !s.enabled } : s)),
    }));
  };

  return (
    <div className="min-h-screen bg-black pb-20">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 h-16 flex items-center gap-3">
        <button
          type="button"
          onClick={goBack}
          aria-label="Back"
          className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
        >
          <ArrowLeft className="w-5 h-5" />
        </button>
        <h1 className="font-display text-lg font-bold text-white">Settings</h1>
      </header>

      <main className="max-w-3xl mx-auto px-4 md:px-6 pt-5 space-y-6">
        {/* Cloud Sync Entry */}
        <button
          type="button"
          onClick={() => navigate('cloudSync')}
          className="w-full p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] hover:border-[var(--vanta-accent)]/50 transition flex items-center justify-between gap-4 text-left cursor-pointer"
        >
          <div className="flex items-center gap-3.5 min-w-0">
            <div className="w-10 h-10 rounded-xl bg-[#131316] border border-[#26262B] flex items-center justify-center text-[var(--vanta-accent)] shrink-0">
              <Cloud className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <p className="font-display text-sm font-semibold text-white">Cloud Sync & Account</p>
              <p className="text-xs text-zinc-400 truncate mt-0.5">
                {user ? `${user.displayName || user.email} · ${syncStatus}` : 'Guest mode · Sign in to sync across devices'}
              </p>
            </div>
          </div>
          <ChevronRight className="w-4 h-4 text-zinc-500 shrink-0" />
        </button>

        {/* Codec Capabilities */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B]">
          <h2 className="font-display text-base font-semibold text-white flex items-center gap-2 mb-3">
            <Cpu className="w-4 h-4 text-[var(--vanta-accent)]" />
            Browser Media Codec Support
          </h2>
          <div className="flex flex-wrap gap-2">
            {codecs.map((c) => (
              <MediaBadge
                key={c.label}
                text={`${c.label}${c.supported ? '' : ' (No)'}`}
                tone={c.supported ? 'success' : 'muted'}
              />
            ))}
          </div>
        </section>

        {/* Accent & Appearance */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-4">
          <h2 className="font-display text-base font-semibold text-white">Appearance & Motion</h2>
          <div>
            <p className="text-xs text-zinc-400 mb-2">Accent Color</p>
            <div className="flex flex-wrap gap-2.5">
              {ACCENT_PRESETS.map((preset) => {
                const active = settings.accentColorHex.toLowerCase() === preset.hex.toLowerCase();
                return (
                  <button
                    key={preset.hex}
                    type="button"
                    onClick={() => updateSettings({ accentColorHex: preset.hex })}
                    className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-xl border text-xs font-medium cursor-pointer transition ${
                      active
                        ? 'bg-[#1A1A1F] border-white text-white'
                        : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                    }`}
                  >
                    <span className="w-3 h-3 rounded-full" style={{ backgroundColor: preset.hex }} />
                    {preset.name}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="space-y-3 pt-1">
            {(
              [
                ['posterCornersRounded', 'Rounded Poster Corners'],
                ['posterAnimationEnabled', 'Poster Hover Animation'],
                ['fileSizeBadgesEnabled', 'Show File Size Badges'],
                ['reducedMotionEnabled', 'Reduced Motion'],
                ['blurUnwatchedEpisodeThumbnails', 'Blur Unwatched Episode Thumbnails'],
              ] as const
            ).map(([key, label]) => (
              <div key={key} className="flex items-center justify-between">
                <span className="text-sm text-zinc-200">{label}</span>
                <NoirSwitch
                  checked={settings[key]}
                  onChange={(v) => updateSettings({ [key]: v })}
                  label={label}
                />
              </div>
            ))}
          </div>
        </section>

        {/* Playback & Buffering */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-4">
          <h2 className="font-display text-base font-semibold text-white">Playback & Buffering</h2>
          <div>
            <label className="block text-xs text-zinc-400 mb-1.5">HLS Buffer Profile</label>
            <select
              value={settings.bufferProfile}
              onChange={(e) => updateSettings({ bufferProfile: e.target.value as BufferProfile })}
              className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white"
            >
              {Object.values(BufferProfile).map((bp) => (
                <option key={bp} value={bp}>
                  {BUFFER_PROFILES[bp].label}
                </option>
              ))}
            </select>
          </div>
          <div>
            <div className="flex justify-between text-xs text-zinc-400 mb-1">
              <span>Skip Forward / Back Duration</span>
              <span className="font-mono text-white">{settings.seekDurationSeconds}s</span>
            </div>
            <input
              type="range"
              min={5}
              max={60}
              step={5}
              value={settings.seekDurationSeconds}
              onChange={(e) => updateSettings({ seekDurationSeconds: Number(e.target.value) })}
              className="w-full accent-[var(--vanta-accent)]"
            />
          </div>
          <div className="space-y-3">
            {(
              [
                ['allow4k', 'Allow 4K Stream Ranking'],
                ['autoNextEpisode', 'Auto-play Next Episode'],
                ['pipEnabled', 'Enable Picture-in-Picture'],
              ] as const
            ).map(([key, label]) => (
              <div key={key} className="flex items-center justify-between">
                <span className="text-sm text-zinc-200">{label}</span>
                <NoirSwitch
                  checked={settings[key]}
                  onChange={(v) => updateSettings({ [key]: v })}
                  label={label}
                />
              </div>
            ))}
          </div>
        </section>

        {/* Network & Security */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-4">
          <h2 className="font-display text-base font-semibold text-white">Network & Security</h2>
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-zinc-200">Allow Local Network Servers (LAN)</p>
              <p className="text-xs text-zinc-500">Required for local Jellyfin/Emby IPs</p>
            </div>
            <NoirSwitch
              checked={settings.allowLocalNetworkServers}
              onChange={(v) => updateSettings({ allowLocalNetworkServers: v })}
              label="Allow LAN"
            />
          </div>
          <div>
            <div className="flex justify-between text-xs text-zinc-400 mb-1">
              <span>Provider Timeout</span>
              <span className="font-mono text-white">{settings.providerTimeoutSeconds}s</span>
            </div>
            <input
              type="range"
              min={5}
              max={30}
              step={1}
              value={settings.providerTimeoutSeconds}
              onChange={(e) => updateSettings({ providerTimeoutSeconds: Number(e.target.value) })}
              className="w-full accent-[var(--vanta-accent)]"
            />
          </div>
        </section>

        {/* Home Sections Reorder & Toggle */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-3">
          <h2 className="font-display text-base font-semibold text-white">Home Sections Order</h2>
          <div className="divide-y divide-[#1f1f24]">
            {[...settings.homeSections]
              .sort((a, b) => a.order - b.order)
              .map((sec, idx, arr) => (
                <div key={sec.type} className="flex items-center justify-between py-2.5 gap-2">
                  <span className="text-sm text-zinc-200 truncate">{HOME_SECTION_TITLES[sec.type]}</span>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      type="button"
                      disabled={idx === 0}
                      onClick={() => moveHomeSection(sec.type, 'up')}
                      aria-label="Move up"
                      className="p-1.5 rounded-lg text-zinc-400 hover:text-white hover:bg-white/10 disabled:opacity-25 cursor-pointer"
                    >
                      <ArrowUp className="w-3.5 h-3.5" />
                    </button>
                    <button
                      type="button"
                      disabled={idx === arr.length - 1}
                      onClick={() => moveHomeSection(sec.type, 'down')}
                      aria-label="Move down"
                      className="p-1.5 rounded-lg text-zinc-400 hover:text-white hover:bg-white/10 disabled:opacity-25 cursor-pointer"
                    >
                      <ArrowDown className="w-3.5 h-3.5" />
                    </button>
                    <NoirSwitch
                      checked={sec.enabled}
                      onChange={() => toggleHomeSection(sec.type)}
                      label={HOME_SECTION_TITLES[sec.type]}
                    />
                  </div>
                </div>
              ))}
          </div>
        </section>
      </main>
    </div>
  );
};
