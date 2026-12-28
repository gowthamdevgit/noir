import React, { useMemo, useState } from 'react';
import {
  Bell,
  Heart,
  Loader2,
  Play,
  Plus,
  Puzzle,
  Radio,
  Trash2,
  Tv,
} from 'lucide-react';
import {
  AudioVerificationState,
  LiveTvCategory,
  LiveTvChannel,
  MediaType,
  SportCategory,
  StreamFormat,
} from '@/models/types';
import { TimeFormatters } from '@/core/timeFormatters';
import { useApp } from '@/state/AppContext';
import { MediaBadge, NoirImage, NoirModal, VantaEmptyState } from '@/components/VantaComponents';

const SPORT_CATEGORIES: Array<'All' | SportCategory> = ['All', ...Object.values(SportCategory)];
const LIVE_TV_CATEGORIES: Array<'All' | 'Favorites' | LiveTvCategory> = [
  'All',
  'Favorites',
  ...Object.values(LiveTvCategory),
];

export const LiveHubScreen: React.FC = () => {
  const {
    liveTvPlaylists,
    liveTvChannels,
    liveFavIds,
    addM3uPlaylist,
    removeM3uPlaylist,
    toggleLiveFav,
    sportsMatches,
    matchReminders,
    toggleMatchReminder,
    startPlayback,
    openStreamSheet,
    navigate,
  } = useApp();

  const [activeTab, setActiveTab] = useState<'sports' | 'tv'>('tv');
  const [sportCat, setSportCat] = useState<'All' | SportCategory>('All');
  const [tamilCommentaryOnly, setTamilCommentaryOnly] = useState(false);
  const [tvCat, setTvCat] = useState<'All' | 'Favorites' | LiveTvCategory>('All');
  const [showAddM3u, setShowAddM3u] = useState(false);
  const [plName, setPlName] = useState('');
  const [plUrl, setPlUrl] = useState('');
  const [epgUrl, setEpgUrl] = useState('');
  const [importing, setImporting] = useState(false);
  const [importErr, setImportErr] = useState<string | null>(null);

  const filteredChannels = useMemo(() => {
    return liveTvChannels.filter((ch) => {
      if (tvCat === 'Favorites') return liveFavIds.includes(ch.id);
      if (tvCat === 'All') return true;
      return ch.category === tvCat;
    });
  }, [liveTvChannels, tvCat, liveFavIds]);

  const filteredMatches = useMemo(() => {
    return sportsMatches.filter((m) => {
      if (sportCat !== 'All' && m.category !== sportCat) return false;
      if (tamilCommentaryOnly && !m.hasTamilCommentary) return false;
      return true;
    });
  }, [sportsMatches, sportCat, tamilCommentaryOnly]);

  const handlePlayChannel = (ch: LiveTvChannel) => {
    const stream = {
      id: `live_${ch.id}`,
      providerId: ch.playlistId,
      providerName: ch.groupTitle || 'Live TV',
      title: ch.name,
      url: ch.streamUrl,
      headers: ch.headers,
      format: ch.streamUrl.toLowerCase().includes('.m3u8') ? StreamFormat.HLS : StreamFormat.UNKNOWN,
      audioLanguages: ch.language ? [ch.language] : [],
      audioVerification:
        ch.language === 'ta' ? AudioVerificationState.VERIFIED_ORIGINAL_TAMIL : AudioVerificationState.NOT_TAMIL,
      isMultiAudio: false,
      isLive: true,
      isDirectHttps: ch.streamUrl.toLowerCase().startsWith('https://'),
      hasSubtitles: false,
      subtitles: [],
      connectionStatus: 'Live',
      stabilityScore: 0.85,
      rawDescription: ch.groupTitle,
    };
    startPlayback({
      media: {
        id: `channel:${ch.id}`,
        type: MediaType.LIVE_TV,
        title: ch.name,
        posterUrl: ch.logoUrl,
        backdropUrl: ch.logoUrl,
        isLive: true,
        audioVerification: stream.audioVerification,
        sourceName: ch.groupTitle,
      },
      stream,
      availableStreams: [stream],
      isLive: true,
    });
  };

  const handleImportM3u = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!plUrl.trim()) return;
    setImporting(true);
    setImportErr(null);
    try {
      await addM3uPlaylist(plName.trim() || 'M3U Playlist', plUrl.trim(), epgUrl.trim() || undefined);
      setPlName('');
      setPlUrl('');
      setEpgUrl('');
      setShowAddM3u(false);
    } catch (err) {
      setImportErr(err instanceof Error ? err.message : 'Failed to import playlist');
    } finally {
      setImporting(false);
    }
  };

  return (
    <div className="min-h-screen bg-black pb-28">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 pt-4 pb-3 space-y-3">
        <div className="flex items-center justify-between gap-3">
          <div>
            <h1 className="font-display text-xl font-bold text-white flex items-center gap-2">
              <Radio className="w-5 h-5 text-[var(--vanta-accent)]" />
              Live Hub
            </h1>
            <p className="text-[11px] text-zinc-500 font-mono">
              {TimeFormatters.formatIstDateTime(Date.now())}
            </p>
          </div>
          {activeTab === 'tv' && (
            <button
              type="button"
              onClick={() => setShowAddM3u(true)}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" />
              Add M3U
            </button>
          )}
        </div>

        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setActiveTab('tv')}
            className={`flex-1 py-2 rounded-xl text-xs font-semibold border transition cursor-pointer ${
              activeTab === 'tv'
                ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
            }`}
          >
            Tamil Live TV ({liveTvChannels.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('sports')}
            className={`flex-1 py-2 rounded-xl text-xs font-semibold border transition cursor-pointer ${
              activeTab === 'sports'
                ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
            }`}
          >
            Live Sports ({sportsMatches.length})
          </button>
        </div>
      </header>

      <main className="px-4 md:px-6 pt-4 space-y-5">
        {activeTab === 'tv' ? (
          <>
            {/* Playlists summary */}
            {liveTvPlaylists.length > 0 && (
              <div className="flex gap-2.5 overflow-x-auto no-scrollbar pb-1">
                {liveTvPlaylists.map((pl) => (
                  <div
                    key={pl.id}
                    className="inline-flex items-center gap-2.5 px-3 py-2 rounded-xl bg-[#131316] border border-[#26262B] shrink-0"
                  >
                    <div>
                      <p className="text-xs font-semibold text-white">{pl.name}</p>
                      <p className="text-[10px] text-zinc-500">{pl.channelCount} channels</p>
                    </div>
                    <button
                      type="button"
                      onClick={() => removeM3uPlaylist(pl.id)}
                      aria-label={`Remove ${pl.name}`}
                      className="p-1 rounded-lg text-zinc-500 hover:text-rose-400 transition cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}

            {/* Category filter strip */}
            <div className="flex gap-1.5 overflow-x-auto no-scrollbar pb-1">
              {LIVE_TV_CATEGORIES.map((cat) => (
                <button
                  key={cat}
                  type="button"
                  onClick={() => setTvCat(cat)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium border shrink-0 transition cursor-pointer ${
                    tvCat === cat
                      ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-[var(--vanta-accent)]'
                      : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                  }`}
                >
                  {cat}
                </button>
              ))}
            </div>

            {filteredChannels.length === 0 ? (
              <VantaEmptyState
                icon={<Tv className="w-5 h-5" />}
                title={liveTvChannels.length === 0 ? 'No M3U Playlists Added' : 'No Channels in This Category'}
                description="Import your own M3U or M3U8 Live TV playlist (with optional XMLTV EPG guide URL) to browse and play Tamil, regional, and international channels."
                actionLabel="Add M3U Playlist"
                onAction={() => setShowAddM3u(true)}
              />
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
                {filteredChannels.map((ch) => {
                  const isFav = liveFavIds.includes(ch.id);
                  return (
                    <div
                      key={ch.id}
                      className="flex items-center gap-3 p-3 rounded-xl bg-[#131316] border border-[#26262B] hover:border-white/25 transition"
                    >
                      <button
                        type="button"
                        onClick={() => handlePlayChannel(ch)}
                        className="w-14 h-14 rounded-xl overflow-hidden bg-[#0B0B0D] border border-[#26262B] shrink-0 cursor-pointer relative group"
                      >
                        <NoirImage src={ch.logoUrl} alt={ch.name} fallbackLabel={ch.name.slice(0, 3)} className="w-full h-full object-contain p-1" />
                        <div className="absolute inset-0 bg-black/50 opacity-0 group-hover:opacity-100 flex items-center justify-center transition">
                          <Play className="w-4 h-4 fill-white text-white" />
                        </div>
                      </button>

                      <button
                        type="button"
                        onClick={() => handlePlayChannel(ch)}
                        className="flex-1 min-w-0 text-left cursor-pointer"
                      >
                        <p className="text-sm font-semibold text-white truncate">{ch.name}</p>
                        <p className="text-[11px] text-zinc-500 truncate mt-0.5">{ch.category}</p>
                        {ch.nowPlaying && (
                          <p className="text-[11px] text-[var(--vanta-accent)] truncate mt-0.5">
                            Now: {ch.nowPlaying.title}
                          </p>
                        )}
                        {ch.nextProgram && (
                          <p className="text-[10px] text-zinc-500 truncate">
                            Next: {ch.nextProgram.title}
                          </p>
                        )}
                      </button>

                      <button
                        type="button"
                        onClick={() => toggleLiveFav(ch.id)}
                        aria-label="Favorite channel"
                        className={`p-2 rounded-lg transition cursor-pointer ${
                          isFav ? 'text-[var(--vanta-accent)]' : 'text-zinc-500 hover:text-white'
                        }`}
                      >
                        <Heart className={`w-4 h-4 ${isFav ? 'fill-[var(--vanta-accent)]' : ''}`} />
                      </button>
                    </div>
                  );
                })}
              </div>
            )}
          </>
        ) : (
          <>
            <div className="flex items-center justify-between gap-2 overflow-x-auto no-scrollbar pb-1">
              <div className="flex gap-1.5">
                {SPORT_CATEGORIES.map((c) => (
                  <button
                    key={c}
                    type="button"
                    onClick={() => setSportCat(c)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-medium border shrink-0 transition cursor-pointer ${
                      sportCat === c
                        ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-[var(--vanta-accent)]'
                        : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                    }`}
                  >
                    {c}
                  </button>
                ))}
              </div>
              <button
                type="button"
                onClick={() => setTamilCommentaryOnly((v) => !v)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium border shrink-0 transition cursor-pointer ${
                  tamilCommentaryOnly
                    ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                    : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                }`}
              >
                Tamil Commentary
              </button>
            </div>

            {filteredMatches.length === 0 ? (
              <VantaEmptyState
                icon={<Puzzle className="w-5 h-5" />}
                title="No Live Sports Feed Configured"
                description="NOIR never displays fabricated match scores or schedules. Configure a compatible sports add-on in Extensions to view verified live fixtures and streams."
                actionLabel="Open Extensions"
                onAction={() => navigate('extensions')}
              />
            ) : (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
                {filteredMatches.map((m) => {
                  const reminded = matchReminders.includes(m.id);
                  return (
                    <div key={m.id} className="p-4 rounded-2xl bg-[#131316] border border-[#26262B]">
                      <div className="flex items-center justify-between gap-2 mb-2">
                        <MediaBadge text={m.status} accent={m.status === 'LIVE'} />
                        <span className="text-[11px] font-mono text-zinc-400">
                          {TimeFormatters.formatIstDateTime(m.startTimeEpochMs)}
                        </span>
                      </div>
                      <h3 className="text-base font-semibold text-white">{m.title}</h3>
                      <p className="text-xs text-zinc-400 mt-0.5">{m.tournament}</p>
                      <div className="flex items-center gap-2 mt-4">
                        <button
                          type="button"
                          onClick={() =>
                            openStreamSheet(
                              {
                                id: m.id,
                                type: MediaType.SPORTS,
                                title: m.title,
                                isLive: m.status === 'LIVE',
                                audioVerification: m.hasTamilCommentary
                                  ? AudioVerificationState.VERIFIED_ORIGINAL_TAMIL
                                  : AudioVerificationState.NOT_TAMIL,
                              },
                              null,
                              m.streams
                            )
                          }
                          className="px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
                        >
                          Watch
                        </button>
                        <button
                          type="button"
                          onClick={() => toggleMatchReminder(m.id)}
                          className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border text-xs font-medium cursor-pointer ${
                            reminded
                              ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/40 text-[var(--vanta-accent)]'
                              : 'bg-[#1A1A1F] border-[#26262B] text-zinc-300'
                          }`}
                        >
                          <Bell className="w-3.5 h-3.5" />
                          {reminded ? 'Reminded' : 'Remind'}
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </>
        )}
      </main>

      {showAddM3u && (
        <NoirModal
          title="Import Live TV Playlist"
          subtitle="Supports standard #EXTM3U / #EXTINF playlists and optional XMLTV EPG."
          onClose={() => setShowAddM3u(false)}
        >
          <form onSubmit={handleImportM3u} className="space-y-4">
            <div>
              <label className="block text-xs font-medium text-zinc-400 mb-1.5">Playlist Name</label>
              <input
                type="text"
                value={plName}
                onChange={(e) => setPlName(e.target.value)}
                placeholder="Tamil Live TV"
                className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-zinc-400 mb-1.5">M3U / M3U8 URL *</label>
              <input
                type="url"
                required
                value={plUrl}
                onChange={(e) => setPlUrl(e.target.value)}
                placeholder="https://example.com/playlist.m3u"
                className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-zinc-400 mb-1.5">XMLTV EPG URL (Optional)</label>
              <input
                type="url"
                value={epgUrl}
                onChange={(e) => setEpgUrl(e.target.value)}
                placeholder="https://example.com/epg.xml"
                className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
              />
            </div>
            {importErr && <p className="text-xs text-rose-400">{importErr}</p>}
            <button
              type="submit"
              disabled={importing}
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 hover:brightness-110 transition cursor-pointer disabled:opacity-50"
            >
              {importing && <Loader2 className="w-4 h-4 animate-spin" />}
              Import Channels
            </button>
          </form>
        </NoirModal>
      )}
    </div>
  );
};
