import React, { useState } from 'react';
import {
  Bookmark,
  Clock,
  Download,
  ExternalLink,
  Heart,
  History,
  Trash2,
  X,
} from 'lucide-react';
import { DownloadState, MediaItem } from '@/models/types';
import { TimeFormatters } from '@/core/timeFormatters';
import { useApp } from '@/state/AppContext';
import { MediaBadge, NoirImage, VantaEmptyState, VantaPosterCard } from '@/components/VantaComponents';

type LibTab = 'watchlist' | 'continue' | 'favorites' | 'history' | 'downloads';

const TABS: Array<{ id: LibTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { id: 'watchlist', label: 'Watchlist', icon: Bookmark },
  { id: 'continue', label: 'Continue', icon: Clock },
  { id: 'favorites', label: 'Favorites', icon: Heart },
  { id: 'history', label: 'History', icon: History },
  { id: 'downloads', label: 'Downloads', icon: Download },
];

export const LibraryScreen: React.FC = () => {
  const {
    watchlist,
    favorites,
    watchProgress,
    history,
    downloads,
    settings,
    openDetails,
    removeProgress,
    clearHistory,
    updateDownloadState,
    removeDownload,
    clearCompletedDownloads,
  } = useApp();

  const [tab, setTab] = useState<LibTab>('watchlist');
  const continueList = watchProgress.filter((p) => p.profileId === settings.activeProfileId);

  return (
    <div className="min-h-screen bg-black pb-28">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 pt-4 pb-3 space-y-3">
        <div className="flex items-center justify-between">
          <h1 className="font-display text-xl font-bold text-white">Library</h1>
          {tab === 'history' && history.length > 0 && (
            <button
              type="button"
              onClick={clearHistory}
              className="inline-flex items-center gap-1.5 text-xs text-zinc-400 hover:text-rose-400 transition cursor-pointer"
            >
              <Trash2 className="w-3.5 h-3.5" />
              Clear History
            </button>
          )}
          {tab === 'downloads' && downloads.some((d) => d.state === DownloadState.COMPLETED) && (
            <button
              type="button"
              onClick={clearCompletedDownloads}
              className="inline-flex items-center gap-1.5 text-xs text-zinc-400 hover:text-white transition cursor-pointer"
            >
              Clear Completed
            </button>
          )}
        </div>

        <div className="flex gap-1.5 overflow-x-auto no-scrollbar pb-0.5">
          {TABS.map(({ id, label, icon: Icon }) => (
            <button
              key={id}
              type="button"
              onClick={() => setTab(id)}
              className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-medium border shrink-0 transition cursor-pointer ${
                tab === id
                  ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                  : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
              }`}
            >
              <Icon className="w-3.5 h-3.5" />
              {label}
            </button>
          ))}
        </div>
      </header>

      <main className="px-4 md:px-6 pt-5">
        {tab === 'watchlist' &&
          (watchlist.length === 0 ? (
            <VantaEmptyState
              icon={<Bookmark className="w-5 h-5" />}
              title="Watchlist is Empty"
              description="Tap the bookmark icon on any movie, series, or anime to save it for later."
            />
          ) : (
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
              {watchlist.map((item) => (
                <VantaPosterCard key={item.id} item={item} onClick={openDetails} className="!w-full" />
              ))}
            </div>
          ))}

        {tab === 'continue' &&
          (continueList.length === 0 ? (
            <VantaEmptyState
              icon={<Clock className="w-5 h-5" />}
              title="Nothing In Progress"
              description="Resume timestamps are saved automatically while you watch."
            />
          ) : (
            <div className="space-y-2.5">
              {continueList.map((prog) => {
                const pct = Math.min(100, Math.round((prog.positionMs / Math.max(1, prog.durationMs)) * 100));
                const mediaObj: MediaItem = {
                  id: prog.mediaId,
                  type: prog.mediaType,
                  title: prog.title,
                  posterUrl: prog.posterUrl,
                  backdropUrl: prog.backdropUrl,
                  audioVerification: 'NOT_TAMIL' as MediaItem['audioVerification'],
                };
                return (
                  <div
                    key={`${prog.mediaId}_${prog.seasonNumber ?? 0}_${prog.episodeNumber ?? 0}`}
                    className="flex items-center gap-3.5 p-3 rounded-xl bg-[#131316] border border-[#26262B]"
                  >
                    <button
                      type="button"
                      onClick={() => openDetails(mediaObj)}
                      className="w-12 h-16 rounded-lg overflow-hidden shrink-0 cursor-pointer"
                    >
                      <NoirImage src={prog.posterUrl} alt={prog.title} className="w-full h-full" />
                    </button>
                    <button
                      type="button"
                      onClick={() => openDetails(mediaObj)}
                      className="flex-1 min-w-0 text-left cursor-pointer"
                    >
                      <p className="text-sm font-semibold text-white truncate">{prog.title}</p>
                      <p className="text-xs text-zinc-400 mt-0.5">
                        {prog.seasonNumber != null ? `S${prog.seasonNumber} E${prog.episodeNumber} · ` : ''}
                        {TimeFormatters.formatPlayerTimestamp(prog.positionMs)} /{' '}
                        {TimeFormatters.formatPlayerTimestamp(prog.durationMs)}
                      </p>
                      <div className="mt-2 h-1.5 w-full max-w-xs rounded-full bg-white/10 overflow-hidden">
                        <div className="h-full bg-[var(--vanta-accent)]" style={{ width: `${pct}%` }} />
                      </div>
                    </button>
                    <button
                      type="button"
                      onClick={() => removeProgress(prog.mediaId)}
                      aria-label="Remove progress"
                      className="p-2 rounded-lg text-zinc-500 hover:text-white cursor-pointer"
                    >
                      <X className="w-4 h-4" />
                    </button>
                  </div>
                );
              })}
            </div>
          ))}

        {tab === 'favorites' &&
          (favorites.length === 0 ? (
            <VantaEmptyState
              icon={<Heart className="w-5 h-5" />}
              title="No Favorites Yet"
              description="Mark your top films, shows, and anime as favorites from their details page."
            />
          ) : (
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
              {favorites.map((item) => (
                <VantaPosterCard key={item.id} item={item} onClick={openDetails} className="!w-full" />
              ))}
            </div>
          ))}

        {tab === 'history' &&
          (history.length === 0 ? (
            <VantaEmptyState
              icon={<History className="w-5 h-5" />}
              title="No Watch History"
              description="Titles you mark as watched will appear here."
            />
          ) : (
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
              {history.map((item) => (
                <VantaPosterCard key={item.id} item={item} onClick={openDetails} className="!w-full" />
              ))}
            </div>
          ))}

        {tab === 'downloads' &&
          (downloads.length === 0 ? (
            <VantaEmptyState
              icon={<Download className="w-5 h-5" />}
              title="Download Queue is Empty"
              description="Queue direct HTTP/MP4 stream links from the stream selector to save them directly with your browser. Background encrypted native downloads are Android-only."
            />
          ) : (
            <div className="space-y-2.5">
              {downloads.map((d) => (
                <div
                  key={d.id}
                  className="flex flex-wrap items-center justify-between gap-3 p-3.5 rounded-xl bg-[#131316] border border-[#26262B]"
                >
                  <div className="flex items-center gap-3 min-w-0 flex-1">
                    <div className="w-11 h-14 rounded-lg overflow-hidden shrink-0 bg-[#1A1A1F]">
                      <NoirImage src={d.posterUrl} alt={d.title} className="w-full h-full" />
                    </div>
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-white truncate">{d.title}</p>
                      <p className="text-xs text-zinc-400 truncate mt-0.5">{d.subtitle}</p>
                      <div className="flex items-center gap-1.5 mt-1.5">
                        <MediaBadge text={d.quality} tone="muted" />
                        <MediaBadge text={d.state} tone={d.state === DownloadState.COMPLETED ? 'success' : 'accent'} />
                        {d.totalBytes > 0 && (
                          <span className="text-[10px] text-zinc-500">
                            {TimeFormatters.formatBytes(d.totalBytes)}
                          </span>
                        )}
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <a
                      href={d.url}
                      target="_blank"
                      rel="noopener noreferrer"
                      download
                      onClick={() => updateDownloadState(d.id, DownloadState.COMPLETED)}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition"
                    >
                      <ExternalLink className="w-3.5 h-3.5" />
                      Download
                    </a>
                    <button
                      type="button"
                      onClick={() => removeDownload(d.id)}
                      aria-label="Remove download"
                      className="p-2 rounded-lg text-zinc-500 hover:text-rose-400 transition cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          ))}
      </main>
    </div>
  );
};
