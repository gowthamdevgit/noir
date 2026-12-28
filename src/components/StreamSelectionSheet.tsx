import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Activity,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Download,
  ExternalLink,
  Loader2,
  Play,
  Puzzle,
  RefreshCw,
  ShieldAlert,
  X,
} from 'lucide-react';
import { AudioVerificationState, StreamSource, buildStreamBadges } from '@/models/types';
import { probeStreamHealth } from '@/core/apiClients';
import { SmartSourceRanker, SourceHealthMetrics, SourceHealthState } from '@/core/smartSourceRanker';
import { useApp } from '@/state/AppContext';
import { MediaBadge } from './VantaComponents';

type FilterMode =
  | 'Recommended'
  | 'Fastest'
  | 'Highest Quality'
  | 'Tamil Audio'
  | 'Multi-Audio'
  | 'HTTP Only'
  | 'Torrent Only'
  | 'Working Only';

const FILTERS: FilterMode[] = [
  'Recommended',
  'Fastest',
  'Highest Quality',
  'Tamil Audio',
  'Multi-Audio',
  'HTTP Only',
  'Torrent Only',
  'Working Only',
];

const HEALTH_CACHE_MS = 120_000;
const globalHealthCache = new Map<string, SourceHealthMetrics>();

export const StreamSelectionSheet: React.FC = () => {
  const {
    streamSheetTarget,
    closeStreamSheet,
    fetchStreamsForTarget,
    extensions,
    settings,
    startPlayback,
    queueDownload,
    navigate,
    getMediaProgress,
  } = useApp();

  const [streams, setStreams] = useState<StreamSource[]>([]);
  const [providerStatuses, setProviderStatuses] = useState<
    Record<string, { status: 'loading' | 'done' | 'error'; count: number; error?: string }>
  >({});
  const [healthMap, setHealthMap] = useState<Record<string, SourceHealthMetrics>>({});
  const [loading, setLoading] = useState(false);
  const [checkingHealth, setCheckingHealth] = useState(false);
  const [filter, setFilter] = useState<FilterMode>('Recommended');
  const [showProviders, setShowProviders] = useState(false);
  const mountedRef = useRef(true);
  const listRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  // Lock background page scroll and allow Escape to close
  useEffect(() => {
    if (!streamSheetTarget) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        closeStreamSheet();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [streamSheetTarget, closeStreamSheet]);

  const streamAddons = useMemo(
    () =>
      extensions.filter(
        (e) => e.enabled && e.supportedResources.some((r) => r.toLowerCase() === 'stream')
      ),
    [extensions]
  );

  const runFetch = async () => {
    if (!streamSheetTarget) return;
    if (streamSheetTarget.preloadedStreams?.length) {
      setStreams(streamSheetTarget.preloadedStreams);
      setLoading(false);
      return;
    }
    setStreams([]);
    setProviderStatuses({});
    setLoading(true);
    try {
      await fetchStreamsForTarget(
        streamSheetTarget.media,
        streamSheetTarget.episode,
        (providerId, status, count, error) => {
          if (!mountedRef.current) return;
          setProviderStatuses((prev) => ({
            ...prev,
            [providerId]: { status, count, error },
          }));
        },
        (next) => {
          if (!mountedRef.current) return;
          setStreams(next);
        }
      );
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  };

  useEffect(() => {
    if (!streamSheetTarget) return;
    setFilter('Recommended');
    setHealthMap({});
    setShowProviders(false);
    if (listRef.current) listRef.current.scrollTop = 0;
    runFetch();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [streamSheetTarget?.media.id, streamSheetTarget?.episode?.id]);

  // Reset scroll to top when switching filter
  useEffect(() => {
    if (listRef.current) listRef.current.scrollTop = 0;
  }, [filter]);

  // Smart Source Health Checker (bounded concurrency = 3, 120s cache)
  const checkAllHealth = async (list: StreamSource[], force = false) => {
    const httpTargets = list.filter((s) => s.url).slice(0, 12);
    if (httpTargets.length === 0) return;
    setCheckingHealth(true);
    const now = Date.now();
    const initial: Record<string, SourceHealthMetrics> = {};
    const toProbe: StreamSource[] = [];

    for (const s of httpTargets) {
      const cached = globalHealthCache.get(s.id);
      if (!force && cached && now - cached.verifiedAtEpochMs < HEALTH_CACHE_MS) {
        initial[s.id] = cached;
      } else {
        initial[s.id] = { state: SourceHealthState.CHECKING, detail: 'Checking...', verifiedAtEpochMs: now };
        toProbe.push(s);
      }
    }
    setHealthMap((prev) => ({ ...prev, ...initial }));

    let cursor = 0;
    const worker = async () => {
      while (cursor < toProbe.length && mountedRef.current) {
        const s = toProbe[cursor++];
        const metric = await probeStreamHealth(s, settings.allowLocalNetworkServers);
        globalHealthCache.set(s.id, metric);
        if (mountedRef.current) {
          setHealthMap((prev) => ({ ...prev, [s.id]: metric }));
        }
      }
    };
    await Promise.all([worker(), worker(), worker()]);
    if (mountedRef.current) setCheckingHealth(false);
  };

  const ranked = useMemo(() => {
    const base = SmartSourceRanker.rankAll(
      streams,
      healthMap,
      settings.preferredAudioLanguage,
      settings.preferredProviderId,
      settings.allow4k
    );
    const filtered = base.filter((r) => {
      switch (filter) {
        case 'Tamil Audio':
          return (
            r.stream.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL ||
            r.stream.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL ||
            r.stream.audioLanguages.includes('ta')
          );
        case 'Multi-Audio':
          return r.stream.isMultiAudio;
        case 'HTTP Only':
          return Boolean(r.stream.url);
        case 'Torrent Only':
          return Boolean(r.stream.infoHash && !r.stream.url);
        case 'Working Only':
          return r.health.state === SourceHealthState.READY || r.health.state === SourceHealthState.SLOW;
        default:
          return true;
      }
    });

    if (filter === 'Fastest') {
      return [...filtered].sort(
        (a, b) =>
          (a.health.responseTimeMs ?? a.stream.responseTimeMs ?? 99999) -
          (b.health.responseTimeMs ?? b.stream.responseTimeMs ?? 99999)
      );
    }
    if (filter === 'Highest Quality') {
      return [...filtered].sort(
        (a, b) => (b.stream.resolutionHeight ?? 0) - (a.stream.resolutionHeight ?? 0)
      );
    }
    return filtered;
  }, [streams, healthMap, settings.preferredAudioLanguage, settings.preferredProviderId, settings.allow4k, filter]);

  if (!streamSheetTarget) return null;

  const { media, episode } = streamSheetTarget;
  const savedProgress = getMediaProgress(media.id, episode?.seasonNumber ?? null, episode?.episodeNumber ?? null);

  const providerEntries = Object.entries(providerStatuses);
  const doneCount = providerEntries.filter(([, p]) => p.status === 'done').length;
  const loadingCount = providerEntries.filter(([, p]) => p.status === 'loading').length;
  const errorCount = providerEntries.filter(([, p]) => p.status === 'error').length;

  const handlePlay = (stream: StreamSource) => {
    if (!stream.url) return;
    startPlayback({
      media,
      episode,
      stream,
      availableStreams: ranked.map((r) => r.stream).filter((s) => Boolean(s.url)),
      resumePositionMs: savedProgress?.positionMs ?? 0,
      isLive: stream.isLive || media.isLive,
    });
  };

  const healthColor = (state: SourceHealthState) => {
    switch (state) {
      case SourceHealthState.READY:
        return 'text-emerald-400 border-emerald-500/30 bg-emerald-500/10';
      case SourceHealthState.SLOW:
        return 'text-amber-400 border-amber-500/30 bg-amber-500/10';
      case SourceHealthState.UNAVAILABLE:
        return 'text-rose-400 border-rose-500/30 bg-rose-500/10';
      case SourceHealthState.CHECKING:
        return 'text-sky-400 border-sky-500/30 bg-sky-500/10';
      default:
        return 'text-zinc-400 border-zinc-700/80 bg-zinc-800/50';
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-end md:items-center justify-center bg-black/85 md:p-5"
      role="dialog"
      aria-modal="true"
      aria-label={`Select stream for ${media.title}`}
      onClick={(e) => {
        if (e.target === e.currentTarget) closeStreamSheet();
      }}
    >
      <div className="w-full md:max-w-3xl lg:max-w-4xl h-[92dvh] md:h-[88vh] md:max-h-[860px] flex flex-col rounded-t-3xl md:rounded-2xl bg-[#0B0B0D] border border-[#26262B] shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="shrink-0 px-5 sm:px-6 pt-3 pb-4 md:py-4 border-b border-[#222227]">
          <div className="w-10 h-1 rounded-full bg-white/15 mx-auto mb-3 md:hidden" />
          <div className="flex items-start justify-between gap-4">
            <div className="min-w-0">
              <p className="text-[11px] font-semibold uppercase tracking-widest text-[var(--vanta-accent)]">
                Select Stream
              </p>
              <h3 className="font-display text-lg sm:text-xl font-semibold text-white truncate mt-0.5">
                {media.title}
              </h3>
              {episode && (
                <p className="text-xs sm:text-[13px] text-zinc-400 truncate mt-0.5">
                  S{episode.seasonNumber} E{episode.episodeNumber} · {episode.title}
                </p>
              )}
            </div>

            <div className="flex items-center gap-2 shrink-0">
              {streams.some((s) => s.url) && (
                <button
                  type="button"
                  disabled={checkingHealth}
                  onClick={() => checkAllHealth(streams, true)}
                  className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[#16161A] border border-[#26262B] text-xs font-medium text-zinc-200 hover:border-white/25 hover:text-white transition cursor-pointer disabled:opacity-50"
                >
                  {checkingHealth ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin text-[var(--vanta-accent)]" />
                  ) : (
                    <Activity className="w-3.5 h-3.5 text-[var(--vanta-accent)]" />
                  )}
                  <span className="hidden sm:inline">Check Health</span>
                </button>
              )}
              <button
                type="button"
                onClick={runFetch}
                aria-label="Refresh streams"
                className="p-2 rounded-xl bg-[#16161A] border border-[#26262B] text-zinc-300 hover:text-white hover:border-white/25 transition cursor-pointer"
              >
                <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
              </button>
              <button
                type="button"
                onClick={closeStreamSheet}
                aria-label="Close stream sheet"
                className="p-2 rounded-xl bg-[#16161A] border border-[#26262B] text-zinc-300 hover:text-white hover:border-white/25 transition cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          </div>
        </div>

        {/* Filter strip */}
        <div className="shrink-0 px-5 sm:px-6 py-3 border-b border-[#1c1c21] bg-[#0B0B0D] space-y-2.5">
          <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar">
            {FILTERS.map((f) => (
              <button
                key={f}
                type="button"
                onClick={() => setFilter(f)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium shrink-0 transition cursor-pointer border ${
                  filter === f
                    ? 'bg-[var(--vanta-accent)] text-white border-[var(--vanta-accent)]'
                    : 'bg-[#131316] text-zinc-400 border-[#26262B] hover:text-white hover:border-white/20'
                }`}
              >
                {f}
              </button>
            ))}
          </div>

          {/* Compact summary + collapsible providers row */}
          <div className="flex items-center justify-between gap-3 text-xs">
            <div className="flex items-center gap-2 text-zinc-400 min-w-0">
              {loading && (
                <Loader2 className="w-3.5 h-3.5 animate-spin text-[var(--vanta-accent)] shrink-0" />
              )}
              <span className="truncate">
                {loading && streams.length === 0
                  ? 'Querying providers…'
                  : ranked.length === streams.length
                  ? `${streams.length} ${streams.length === 1 ? 'source' : 'sources'} available`
                  : `Showing ${ranked.length} of ${streams.length} sources`}
              </span>
            </div>

            {providerEntries.length > 0 && (
              <button
                type="button"
                onClick={() => setShowProviders((v) => !v)}
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-[#131316] border border-[#26262B] text-[11px] font-medium text-zinc-300 hover:text-white hover:border-white/20 transition cursor-pointer shrink-0"
              >
                <span>
                  Providers: {doneCount}/{providerEntries.length}
                  {loadingCount > 0 ? ` · ${loadingCount} loading` : ''}
                  {errorCount > 0 ? ` · ${errorCount} err` : ''}
                </span>
                {showProviders ? (
                  <ChevronUp className="w-3.5 h-3.5 text-zinc-400" />
                ) : (
                  <ChevronDown className="w-3.5 h-3.5 text-zinc-400" />
                )}
              </button>
            )}
          </div>

          {/* Expanded provider status tray */}
          {showProviders && providerEntries.length > 0 && (
            <div className="flex flex-wrap gap-1.5 pt-1 max-h-28 overflow-y-auto pr-1">
              {providerEntries.map(([id, info]) => {
                const name = extensions.find((e) => e.id === id)?.name ?? id;
                return (
                  <span
                    key={id}
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md text-[11px] border ${
                      info.status === 'loading'
                        ? 'border-sky-500/30 text-sky-300 bg-sky-500/10'
                        : info.status === 'error'
                        ? 'border-rose-500/30 text-rose-300 bg-rose-500/10'
                        : 'border-emerald-500/30 text-emerald-300 bg-emerald-500/10'
                    }`}
                  >
                    {info.status === 'loading' ? (
                      <Loader2 className="w-3 h-3 animate-spin shrink-0" />
                    ) : info.status === 'error' ? (
                      <ShieldAlert className="w-3 h-3 shrink-0" />
                    ) : (
                      <CheckCircle2 className="w-3 h-3 shrink-0" />
                    )}
                    <span className="truncate max-w-[180px]">{name}</span>
                    {info.status === 'done' ? `(${info.count})` : info.status === 'error' ? '(err)' : ''}
                  </span>
                );
              })}
            </div>
          )}
        </div>

        {/* Scrollable source list */}
        <div
          ref={listRef}
          className="min-h-0 flex-1 overflow-y-auto overscroll-contain px-4 sm:px-6 py-4 sm:py-5 pb-10 space-y-3"
        >
          {loading && streams.length === 0 && (
            <div className="flex flex-col items-center justify-center py-20 text-center">
              <Loader2 className="w-7 h-7 animate-spin text-[var(--vanta-accent)] mb-3" />
              <p className="text-sm font-medium text-white">Querying configured providers…</p>
              <p className="text-xs text-zinc-500 mt-1">Only live results from your add-ons are listed.</p>
            </div>
          )}

          {!loading && ranked.length === 0 && (
            <div className="flex flex-col items-center justify-center py-16 text-center px-4">
              <div className="w-12 h-12 rounded-2xl bg-[#131316] border border-[#26262B] flex items-center justify-center text-zinc-400 mb-3">
                <Puzzle className="w-5 h-5" />
              </div>
              <p className="font-display text-base font-semibold text-white">
                {streamAddons.length === 0 ? 'No Stream Add-ons Installed' : 'No Matching Streams Found'}
              </p>
              <p className="text-xs text-zinc-400 mt-1.5 max-w-sm leading-relaxed">
                {streamAddons.length === 0
                  ? 'NOIR uses user-configured Stremio add-ons for playback streams. Add a compatible stream add-on manifest URL in Extensions.'
                  : 'Try another filter or verify your installed stream add-ons in Extensions.'}
              </p>
              <button
                type="button"
                onClick={() => {
                  closeStreamSheet();
                  navigate('extensions');
                }}
                className="mt-5 inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
              >
                <Puzzle className="w-3.5 h-3.5" />
                Open Extensions
              </button>
            </div>
          )}

          {ranked.map(({ stream, score, health, badges }) => {
            const specBadges = buildStreamBadges(stream);
            const isTorrentOnly = Boolean(stream.infoHash && !stream.url);
            const isExternalOnly = Boolean(stream.externalUrl && !stream.url && !stream.infoHash);
            return (
              <div
                key={stream.id}
                className="rounded-2xl bg-[#131316] border border-[#26262B] hover:border-white/25 hover:bg-[#17171B] p-4 sm:p-5 transition-colors"
              >
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  {/* Source details */}
                  <div className="min-w-0 flex-1 space-y-2.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-xs font-semibold text-zinc-200">{stream.providerName}</span>
                      <span className={`px-2 py-0.5 text-[10px] font-medium rounded border ${healthColor(health.state)}`}>
                        {health.state}
                        {health.responseTimeMs != null ? ` · ${health.responseTimeMs}ms` : ''}
                      </span>
                      {score >= 50 && (
                        <span className="px-2 py-0.5 text-[10px] font-mono font-semibold rounded bg-white/5 text-zinc-300 border border-white/10">
                          {score}/100
                        </span>
                      )}
                      {badges.includes('Recommended') && <MediaBadge text="Recommended" accent />}
                      {isTorrentOnly && <MediaBadge text="P2P (Native Only)" tone="warning" />}
                    </div>

                    <p
                      title={stream.title}
                      className="text-sm sm:text-[15px] font-medium text-white leading-relaxed break-words line-clamp-2"
                    >
                      {stream.title.replace(/\s+/g, ' ').trim()}
                    </p>

                    {(specBadges.length > 0 || (settings.fileSizeBadgesEnabled && stream.fileSizeLabel) || stream.hasSubtitles) && (
                      <div className="flex flex-wrap items-center gap-1.5 pt-0.5">
                        {specBadges.map((b) => (
                          <MediaBadge key={b} text={b} tone={b === 'TAMIL' ? 'accent' : 'muted'} />
                        ))}
                        {settings.fileSizeBadgesEnabled && stream.fileSizeLabel && (
                          <MediaBadge text={stream.fileSizeLabel} tone="muted" />
                        )}
                        {stream.hasSubtitles && <MediaBadge text="SUBS" tone="muted" />}
                      </div>
                    )}
                  </div>

                  {/* Action rail */}
                  <div className="flex sm:flex-col items-center sm:items-end justify-end gap-2 shrink-0 sm:min-w-[96px]">
                    {stream.url ? (
                      <button
                        type="button"
                        onClick={() => handlePlay(stream)}
                        className="inline-flex items-center justify-center gap-1.5 px-4 py-2.5 sm:w-full rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
                      >
                        <Play className="w-3.5 h-3.5 fill-white" />
                        Play
                      </button>
                    ) : isExternalOnly && stream.externalUrl ? (
                      <a
                        href={stream.externalUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2.5 sm:w-full rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium hover:border-white/25 transition"
                      >
                        <ExternalLink className="w-3.5 h-3.5" />
                        Open
                      </a>
                    ) : (
                      <span className="px-2.5 py-1.5 rounded-lg bg-[#1A1A1F] border border-[#26262B] text-zinc-500 text-[11px] text-center whitespace-nowrap">
                        Native only
                      </span>
                    )}

                    {stream.url && !stream.isLive && (
                      <button
                        type="button"
                        onClick={() => queueDownload(media, stream, episode)}
                        className="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] font-medium text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
                      >
                        <Download className="w-3 h-3" />
                        Queue
                      </button>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
};
