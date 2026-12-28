import React, { useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  Bookmark,
  Check,
  CheckCircle2,
  ExternalLink,
  Heart,
  Layers,
  Loader2,
  Play,
  Share2,
  Star,
} from 'lucide-react';
import { EpisodeItem, MediaItem, MediaType, getDisplayYear } from '@/models/types';
import { TimeFormatters } from '@/core/timeFormatters';
import { useApp } from '@/state/AppContext';
import { MediaBadge, NoirImage, TamilAudioBadge } from '@/components/VantaComponents';

export const DetailsScreen: React.FC = () => {
  const {
    detailsItem,
    goBack,
    enrichMediaDetails,
    openStreamSheet,
    isInWatchlist,
    toggleWatchlist,
    isFavorite,
    toggleFavorite,
    markWatched,
    getMediaProgress,
    settings,
    showToast,
  } = useApp();

  const [item, setItem] = useState<MediaItem | null>(detailsItem);
  const [enriching, setEnriching] = useState(false);
  const [selectedSeason, setSelectedSeason] = useState<number | null>(null);

  useEffect(() => {
    setItem(detailsItem);
    if (!detailsItem) return;
    let active = true;
    setEnriching(true);
    enrichMediaDetails(detailsItem)
      .then((fresh) => {
        if (active) setItem(fresh);
      })
      .finally(() => {
        if (active) setEnriching(false);
      });
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [detailsItem?.id]);

  const seasons = useMemo(() => {
    const eps = item?.episodes ?? [];
    const nums = Array.from(new Set(eps.map((e) => e.seasonNumber))).sort((a, b) => a - b);
    return nums;
  }, [item?.episodes]);

  useEffect(() => {
    if (seasons.length > 0 && (selectedSeason == null || !seasons.includes(selectedSeason))) {
      setSelectedSeason(seasons.includes(1) ? 1 : seasons[0]);
    }
  }, [seasons, selectedSeason]);

  const seasonEpisodes = useMemo(() => {
    if (!item?.episodes?.length || selectedSeason == null) return [];
    return item.episodes
      .filter((e) => e.seasonNumber === selectedSeason)
      .sort((a, b) => a.episodeNumber - b.episodeNumber);
  }, [item?.episodes, selectedSeason]);

  if (!item) {
    return (
      <div className="min-h-screen bg-black flex items-center justify-center p-6">
        <button
          type="button"
          onClick={goBack}
          className="px-4 py-2 rounded-xl bg-[#131316] border border-[#26262B] text-white text-sm cursor-pointer"
        >
          Go Back
        </button>
      </div>
    );
  }

  const saved = isInWatchlist(item.id);
  const fav = isFavorite(item.id);
  const progress = getMediaProgress(item.id);
  const year = getDisplayYear(item);
  const duration = TimeFormatters.formatDurationMinutes(item.runtimeMinutes);
  const r = item.ratings;

  const ratingEntries: Array<{ label: string; value: string }> = [];
  if (r?.imdb != null) ratingEntries.push({ label: 'IMDb', value: r.imdb.toFixed(1) });
  if (r?.tmdb != null) ratingEntries.push({ label: 'TMDB', value: r.tmdb.toFixed(1) });
  if (r?.rottenTomatoes != null) ratingEntries.push({ label: 'RT', value: `${r.rottenTomatoes}%` });
  if (r?.metacritic != null) ratingEntries.push({ label: 'Metacritic', value: String(r.metacritic) });
  if (r?.letterboxd != null) ratingEntries.push({ label: 'Letterboxd', value: r.letterboxd.toFixed(1) });
  if (r?.mal != null) ratingEntries.push({ label: 'MAL', value: r.mal.toFixed(1) });
  if (r?.anilist != null) ratingEntries.push({ label: 'AniList', value: `${r.anilist}%` });

  const handleShare = async () => {
    const shareText = `${item.title}${year ? ` (${year})` : ''} — NOIR`;
    try {
      if (navigator.share) {
        await navigator.share({ title: item.title, text: shareText });
      } else if (navigator.clipboard) {
        await navigator.clipboard.writeText(shareText);
        showToast('Copied title to clipboard', 'success');
      }
    } catch {
      // dismissed
    }
  };

  const handlePlayEpisode = (ep: EpisodeItem) => {
    openStreamSheet(item, ep);
  };

  return (
    <div className="min-h-screen bg-black pb-20">
      {/* Hero Backdrop */}
      <div className="relative h-[320px] sm:h-[400px] w-full bg-[#0B0B0D]">
        <NoirImage
          src={item.backdropUrl || item.posterUrl}
          alt={item.title}
          fallbackLabel={item.title}
          className="w-full h-full object-cover"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-black via-black/55 to-black/25" />

        <button
          type="button"
          onClick={goBack}
          aria-label="Go back"
          className="absolute top-4 left-4 z-10 inline-flex items-center justify-center w-10 h-10 rounded-xl bg-black/65 border border-white/15 text-white backdrop-blur-md hover:bg-black/85 transition cursor-pointer"
        >
          <ArrowLeft className="w-5 h-5" />
        </button>

        {enriching && (
          <div className="absolute top-4 right-4 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-black/65 border border-white/15 text-xs text-zinc-300 backdrop-blur-md">
            <Loader2 className="w-3.5 h-3.5 animate-spin text-[var(--vanta-accent)]" />
            Enriching…
          </div>
        )}
      </div>

      {/* Main Content */}
      <div className="max-w-5xl mx-auto px-4 md:px-6 -mt-28 relative z-10">
        <div className="flex flex-col sm:flex-row gap-5 sm:gap-7 items-start">
          {/* Poster */}
          <div className="w-[126px] sm:w-[168px] aspect-[2/3] shrink-0 rounded-2xl overflow-hidden border border-[#26262B] bg-[#131316] shadow-2xl">
            <NoirImage
              src={item.posterUrl || item.backdropUrl}
              alt={item.title}
              fallbackLabel={item.title}
              className="w-full h-full"
            />
          </div>

          <div className="flex-1 min-w-0 pt-1">
            <div className="flex flex-wrap items-center gap-1.5 mb-2.5">
              <TamilAudioBadge state={item.audioVerification} />
              {item.is4kVerified && <MediaBadge text="4K" />}
              {item.isHdrVerified && <MediaBadge text="HDR" />}
              {year && <MediaBadge text={year} />}
              {duration && <MediaBadge text={duration} tone="muted" />}
              {item.certification && <MediaBadge text={item.certification} tone="muted" />}
              {item.sourceName && <MediaBadge text={item.sourceName} tone="muted" />}
            </div>

            <h1 className="font-display text-2xl sm:text-4xl font-bold tracking-tight text-white leading-tight">
              {item.title}
            </h1>
            {item.originalTitle && item.originalTitle !== item.title && (
              <p className="text-sm text-zinc-400 mt-1">{item.originalTitle}</p>
            )}

            {item.genres && item.genres.length > 0 && (
              <p className="text-xs text-zinc-300 mt-3 font-medium">
                {item.genres.join('  ·  ')}
              </p>
            )}

            {/* Primary Actions */}
            <div className="flex flex-wrap items-center gap-2.5 mt-5">
              <button
                type="button"
                onClick={() => openStreamSheet(item, seasonEpisodes[0] ?? null)}
                className="inline-flex items-center gap-2 px-6 py-3 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold hover:brightness-110 transition cursor-pointer shadow-lg"
              >
                <Play className="w-4 h-4 fill-white" />
                {progress && progress.positionMs > 10_000 ? 'Resume' : 'Watch Now'}
              </button>

              <button
                type="button"
                onClick={() => openStreamSheet(item, seasonEpisodes[0] ?? null)}
                className="inline-flex items-center gap-2 px-4 py-3 rounded-xl bg-[#131316] border border-[#26262B] hover:border-white/25 text-white text-sm font-medium transition cursor-pointer"
              >
                <Layers className="w-4 h-4" />
                Sources
              </button>

              {item.trailerUrl && (
                <a
                  href={item.trailerUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-2 px-4 py-3 rounded-xl bg-[#131316] border border-[#26262B] hover:border-white/25 text-white text-sm font-medium transition"
                >
                  <ExternalLink className="w-4 h-4" />
                  Trailer
                </a>
              )}
            </div>

            {/* Secondary icon actions */}
            <div className="flex flex-wrap items-center gap-2 mt-3.5">
              <button
                type="button"
                onClick={() => toggleWatchlist(item)}
                className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium transition cursor-pointer ${
                  saved
                    ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/40 text-[var(--vanta-accent)]'
                    : 'bg-[#0B0B0D] border-[#26262B] text-zinc-300 hover:text-white'
                }`}
              >
                {saved ? <Check className="w-3.5 h-3.5" /> : <Bookmark className="w-3.5 h-3.5" />}
                {saved ? 'In Watchlist' : 'Watchlist'}
              </button>
              <button
                type="button"
                onClick={() => toggleFavorite(item)}
                className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium transition cursor-pointer ${
                  fav
                    ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/40 text-[var(--vanta-accent)]'
                    : 'bg-[#0B0B0D] border-[#26262B] text-zinc-300 hover:text-white'
                }`}
              >
                <Heart className={`w-3.5 h-3.5 ${fav ? 'fill-[var(--vanta-accent)]' : ''}`} />
                {fav ? 'Favorited' : 'Favorite'}
              </button>
              <button
                type="button"
                onClick={() => markWatched(item)}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#0B0B0D] border border-[#26262B] text-xs font-medium text-zinc-300 hover:text-white transition cursor-pointer"
              >
                <CheckCircle2 className="w-3.5 h-3.5" />
                Watched
              </button>
              <button
                type="button"
                onClick={handleShare}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#0B0B0D] border border-[#26262B] text-xs font-medium text-zinc-300 hover:text-white transition cursor-pointer"
              >
                <Share2 className="w-3.5 h-3.5" />
                Share
              </button>
            </div>
          </div>
        </div>

        {/* Multi-source Ratings Strip */}
        {ratingEntries.length > 0 && (
          <div className="flex flex-wrap gap-2.5 mt-7">
            {ratingEntries.map((entry) => (
              <div
                key={entry.label}
                className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#131316] border border-[#26262B]"
              >
                <Star className="w-3.5 h-3.5 fill-amber-400 text-amber-400" />
                <span className="text-[11px] uppercase tracking-wider text-zinc-400 font-medium">
                  {entry.label}
                </span>
                <span className="text-sm font-mono font-bold text-white">{entry.value}</span>
              </div>
            ))}
          </div>
        )}

        {/* Overview */}
        {item.overview && (
          <section className="mt-7">
            <h2 className="font-display text-sm font-semibold uppercase tracking-wider text-zinc-400 mb-2">
              Overview
            </h2>
            <p className="text-sm sm:text-[15px] text-zinc-200 leading-relaxed max-w-3xl">
              {item.overview}
            </p>
          </section>
        )}

        {/* Seasons & Episodes */}
        {seasons.length > 0 && (
          <section className="mt-9">
            <div className="flex items-center justify-between gap-3 mb-3.5">
              <h2 className="font-display text-lg font-semibold text-white">Episodes</h2>
              <div className="flex gap-1.5 overflow-x-auto no-scrollbar">
                {seasons.map((s) => (
                  <button
                    key={s}
                    type="button"
                    onClick={() => setSelectedSeason(s)}
                    className={`px-3 py-1 rounded-lg text-xs font-medium border shrink-0 transition cursor-pointer ${
                      selectedSeason === s
                        ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                        : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                    }`}
                  >
                    {s === 0 ? 'Specials' : `Season ${s}`}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-2.5">
              {seasonEpisodes.map((ep) => {
                const epProg = getMediaProgress(item.id, ep.seasonNumber, ep.episodeNumber);
                const blurThumb =
                  settings.blurUnwatchedEpisodeThumbnails && !(epProg && epProg.positionMs / Math.max(1, epProg.durationMs) > 0.85);
                return (
                  <button
                    key={ep.id}
                    type="button"
                    onClick={() => handlePlayEpisode(ep)}
                    className="w-full text-left flex gap-3.5 p-3 rounded-xl bg-[#131316] border border-[#26262B] hover:border-white/25 transition cursor-pointer group"
                  >
                    <div className="relative w-32 sm:w-40 aspect-video shrink-0 rounded-lg overflow-hidden bg-[#1A1A1F]">
                      <NoirImage
                        src={ep.thumbnailUrl || item.backdropUrl}
                        alt={ep.title}
                        fallbackLabel={`E${ep.episodeNumber}`}
                        className={`w-full h-full ${blurThumb ? 'blur-[6px] scale-105' : ''}`}
                      />
                      <div className="absolute inset-0 flex items-center justify-center bg-black/25 group-hover:bg-black/45 transition">
                        <Play className="w-6 h-6 text-white fill-white/90" />
                      </div>
                      {epProg && epProg.durationMs > 0 && (
                        <div className="absolute inset-x-0 bottom-0 h-1 bg-white/20">
                          <div
                            className="h-full bg-[var(--vanta-accent)]"
                            style={{ width: `${Math.min(100, (epProg.positionMs / epProg.durationMs) * 100)}%` }}
                          />
                        </div>
                      )}
                    </div>
                    <div className="flex-1 min-w-0 py-0.5">
                      <div className="flex items-center gap-2">
                        <span className="text-[11px] font-mono text-[var(--vanta-accent)] font-semibold">
                          E{String(ep.episodeNumber).padStart(2, '0')}
                        </span>
                        <h3 className="text-sm font-semibold text-white truncate group-hover:text-[var(--vanta-accent)] transition">
                          {ep.title}
                        </h3>
                      </div>
                      <p className="text-xs text-zinc-400 line-clamp-2 mt-1 leading-relaxed">
                        {ep.overview || (ep.airDate ? `Aired ${ep.airDate}` : 'Tap to choose a playback stream.')}
                      </p>
                      <div className="flex items-center gap-2 mt-2 text-[11px] text-zinc-500">
                        {ep.airDate && <span>{ep.airDate}</span>}
                        {ep.runtimeMinutes && <span>· {ep.runtimeMinutes}m</span>}
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>
          </section>
        )}

        {/* Anime info banner when AniList item */}
        {item.type === MediaType.ANIME && item.extraMetadata?.next_episode && (
          <div className="mt-7 p-4 rounded-xl bg-[#131316] border border-[#26262B] text-xs text-zinc-300">
            Next episode: <strong className="text-white">EP {item.extraMetadata.next_episode}</strong>
            {item.extraMetadata.next_airing_epoch && (
              <span> · {TimeFormatters.formatIstDateTime(Number(item.extraMetadata.next_airing_epoch))}</span>
            )}
          </div>
        )}

        {/* Cast & Crew */}
        {((item.cast?.length ?? 0) > 0 || (item.crew?.length ?? 0) > 0) && (
          <section className="mt-9">
            <h2 className="font-display text-lg font-semibold text-white mb-3.5">Cast & Crew</h2>
            <div className="flex gap-3 overflow-x-auto no-scrollbar pb-2">
              {[...(item.crew ?? []), ...(item.cast ?? [])].slice(0, 20).map((person) => (
                <div
                  key={`${person.role}_${person.id}`}
                  className="shrink-0 w-24 text-center"
                >
                  <div className="w-20 h-20 mx-auto rounded-2xl overflow-hidden bg-[#131316] border border-[#26262B]">
                    {person.profileUrl ? (
                      <NoirImage src={person.profileUrl} alt={person.name} className="w-full h-full object-cover" />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-lg font-display font-bold text-zinc-600">
                        {person.name.charAt(0)}
                      </div>
                    )}
                  </div>
                  <p className="text-xs font-medium text-white truncate mt-2">{person.name}</p>
                  <p className="text-[10px] text-zinc-500 truncate">{person.character || person.role}</p>
                </div>
              ))}
            </div>
          </section>
        )}
      </div>
    </div>
  );
};
