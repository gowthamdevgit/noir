import React, { useState } from 'react';
import { ArrowLeft, CheckCircle2, KeyRound, Plus, Server, Trash2 } from 'lucide-react';
import { fetchPersonalServerLibrary } from '@/core/apiClients';
import { useApp } from '@/state/AppContext';
import { MediaBadge, NoirModal } from '@/components/VantaComponents';

const INTEGRATION_ITEMS = [
  { key: 'tmdb', name: 'TMDB API Key / Bearer Token', desc: 'Unlocks Tamil Nadu, Latest Tamil, K-Drama, Upcoming, cast/crew & season episode metadata.' },
  { key: 'mdblist', name: 'MDBList API Key', desc: 'Enriches details pages with IMDb, Rotten Tomatoes, Metacritic, Letterboxd & MAL scores.' },
  { key: 'trakt', name: 'Trakt Client ID', desc: 'Optional Trakt metadata integration.' },
  { key: 'anilist', name: 'AniList Token (Optional)', desc: 'Public anime discovery works without a key; add a token only for personal account sync.' },
  { key: 'opensubtitles', name: 'OpenSubtitles API Key', desc: 'Optional API key if using authenticated OpenSubtitles REST endpoints.' },
];

export const IntegrationsScreen: React.FC = () => {
  const {
    goBack,
    apiSecrets,
    setApiSecret,
    clearApiSecret,
    personalServers,
    addPersonalServer,
    removePersonalServer,
    settings,
    showToast,
  } = useApp();

  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [showAddServer, setShowAddServer] = useState(false);
  const [srvName, setSrvName] = useState('');
  const [srvType, setSrvType] = useState<'jellyfin' | 'emby'>('jellyfin');
  const [srvUrl, setSrvUrl] = useState('');
  const [srvToken, setSrvToken] = useState('');
  const [testingId, setTestingId] = useState<string | null>(null);

  const handleSaveServer = (e: React.FormEvent) => {
    e.preventDefault();
    if (!srvName.trim() || !srvUrl.trim()) return;
    addPersonalServer(
      { name: srvName.trim(), type: srvType, baseUrl: srvUrl.trim(), enabled: true },
      srvToken.trim()
    );
    setSrvName('');
    setSrvUrl('');
    setSrvToken('');
    setShowAddServer(false);
  };

  const handleTestServer = async (id: string) => {
    const srv = personalServers.find((s) => s.id === id);
    const token = apiSecrets[`server_${id}`] ?? '';
    if (!srv) return;
    setTestingId(id);
    try {
      const items = await fetchPersonalServerLibrary(srv, token, settings.allowLocalNetworkServers);
      showToast(`Connected to ${srv.name}: ${items.length} items found`, 'success');
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Connection failed', 'error');
    } finally {
      setTestingId(null);
    }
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
        <div>
          <h1 className="font-display text-lg font-bold text-white">Integrations</h1>
          <p className="text-[11px] text-zinc-500">Keys are stored locally in browser localStorage</p>
        </div>
      </header>

      <main className="max-w-3xl mx-auto px-4 md:px-6 pt-5 space-y-6">
        {/* Optional API keys */}
        <section className="space-y-3">
          {INTEGRATION_ITEMS.map(({ key, name, desc }) => {
            const isSaved = Boolean(apiSecrets[key]);
            return (
              <div key={key} className="p-4 rounded-2xl bg-[#131316] border border-[#26262B] space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-2">
                      <KeyRound className="w-4 h-4 text-[var(--vanta-accent)]" />
                      <h2 className="text-sm font-semibold text-white">{name}</h2>
                    </div>
                    <p className="text-xs text-zinc-400 mt-1">{desc}</p>
                  </div>
                  <MediaBadge text={isSaved ? 'Saved' : 'Not set'} tone={isSaved ? 'success' : 'muted'} />
                </div>

                <div className="flex gap-2">
                  <input
                    type="password"
                    value={drafts[key] ?? ''}
                    onChange={(e) => setDrafts((prev) => ({ ...prev, [key]: e.target.value }))}
                    placeholder={isSaved ? '•••••••••••••••• (enter new to replace)' : 'Paste key…'}
                    className="flex-1 h-10 px-3.5 rounded-xl bg-[#0B0B0D] border border-[#26262B] text-xs text-white focus:border-[var(--vanta-accent)] focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => {
                      if (drafts[key]?.trim()) {
                        setApiSecret(key, drafts[key]);
                        setDrafts((prev) => ({ ...prev, [key]: '' }));
                      }
                    }}
                    className="px-4 h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
                  >
                    Save
                  </button>
                  {isSaved && (
                    <button
                      type="button"
                      onClick={() => clearApiSecret(key)}
                      className="px-3 h-10 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-zinc-300 hover:text-rose-400 text-xs cursor-pointer"
                    >
                      Clear
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </section>

        {/* Personal Jellyfin / Emby Servers */}
        <section className="p-5 rounded-2xl bg-[#0B0B0D] border border-[#26262B] space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="font-display text-base font-semibold text-white flex items-center gap-2">
                <Server className="w-4 h-4 text-[var(--vanta-accent)]" />
                Personal Servers
              </h2>
              <p className="text-xs text-zinc-500 mt-0.5">
                Connect your own Jellyfin or Emby library (enable LAN access in Settings for local IPs).
              </p>
            </div>
            <button
              type="button"
              onClick={() => setShowAddServer(true)}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" />
              Add
            </button>
          </div>

          {personalServers.length === 0 ? (
            <p className="text-xs text-zinc-500">No Jellyfin or Emby servers connected.</p>
          ) : (
            <div className="space-y-2.5">
              {personalServers.map((srv) => (
                <div
                  key={srv.id}
                  className="flex flex-wrap items-center justify-between gap-3 p-3.5 rounded-xl bg-[#131316] border border-[#26262B]"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <p className="text-sm font-semibold text-white">{srv.name}</p>
                      <MediaBadge text={srv.type.toUpperCase()} tone="muted" />
                    </div>
                    <p className="text-xs font-mono text-zinc-500 truncate mt-0.5">{srv.baseUrl}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      disabled={testingId === srv.id}
                      onClick={() => handleTestServer(srv.id)}
                      className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-[#1A1A1F] border border-[#26262B] text-xs text-white cursor-pointer"
                    >
                      <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" />
                      {testingId === srv.id ? 'Testing…' : 'Test'}
                    </button>
                    <button
                      type="button"
                      onClick={() => removePersonalServer(srv.id)}
                      className="p-2 rounded-lg text-zinc-500 hover:text-rose-400 cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
      </main>

      {showAddServer && (
        <NoirModal title="Add Personal Server" onClose={() => setShowAddServer(false)}>
          <form onSubmit={handleSaveServer} className="space-y-3.5">
            <input
              type="text"
              required
              value={srvName}
              onChange={(e) => setSrvName(e.target.value)}
              placeholder="Home Jellyfin"
              className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:outline-none"
            />
            <select
              value={srvType}
              onChange={(e) => setSrvType(e.target.value as 'jellyfin' | 'emby')}
              className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white"
            >
              <option value="jellyfin">Jellyfin</option>
              <option value="emby">Emby</option>
            </select>
            <input
              type="url"
              required
              value={srvUrl}
              onChange={(e) => setSrvUrl(e.target.value)}
              placeholder="https://jellyfin.example.com"
              className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:outline-none"
            />
            <input
              type="password"
              value={srvToken}
              onChange={(e) => setSrvToken(e.target.value)}
              placeholder="API Token (X-Emby-Token)"
              className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:outline-none"
            />
            <button
              type="submit"
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
            >
              Save Server
            </button>
          </form>
        </NoirModal>
      )}
    </div>
  );
};
