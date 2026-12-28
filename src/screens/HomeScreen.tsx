import React from 'react';
import { Puzzle, RefreshCw, Search, KeyRound, Play } from 'lucide-react';
import { HOME_SECTION_TITLES, HomeSectionType, MediaItem } from '@/models/types';
import { useApp } from '@/state/AppContext';
import {
  CinematicHeroCard,
  SkeletonPosterRow,
  VantaEmptyState,
  VantaErrorBanner,
  VantaPosterCard,
  VantaSectionHeader,
} from '@/components/VantaComponents';

export const HomeScreen: React.FC = () => {
  const {
    homeFeed,
    homeLoading,
    homeError,
    refreshHomeFeed,
    settings,
    watchProgress,
    openDetails,
    openStreamSheet,
    navigate,
    apiSecrets,
  } = useApp();

  const orderedSections = [...settings.homeSections]
    .filter((s) => s.enabled)
    .sort((a, b) => a.order - b.order);

  const continueItems = watchProgress
    .filter((p) => p.profileId === settings.activeProfileId && p.durationMs > 0)
    .slice(0, 12);

  const handlePlayNow = (item: MediaItem) => {
    openStreamSheet(item);
  };

  return (
    <div className="min-h-screen bg-black pb-28">
      {/* Top App Bar */}
      <header className="sticky top-0 z-30 flex items-center justify-between px-4 md:px-6 h-16 bg-black/85 backdrop-blur-xl border-b border-white/5">
        <div className="flex items-center gap-2.5">
          <img
            src="/ic_noir_logo.png"
            alt="NOIR"
            className="w-7 h-7 rounded-lg object-contain"
            onError={(e) => {
              (e.currentTarget as HTMLImageElement).style.display = 'none';
            }}
          />
          <span className="font-display text-xl font-bold tracking-[0.22em] noir-wordmark-shimmer select-none">
            NOIR
          </span>
        </div>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => navigate('extensions')}
            aria-label="Extensions"
            title="Extensions"
            className="p-2.5 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
          >
            <Puzzle className="w-[19px] h-[19px]" />
          </button>
          <button
            type="button"
            onClick={() => refreshHomeFeed()}
            aria-label="Refresh feed"
            title="Refresh"
            className="p-2.5 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
          >
            <RefreshCw className={`w-[18px] h-[18px] ${homeLoading ? 'animate-spin text-[var(--vanta-accent)]' : ''}`} />
          </button>
          <button
            type="button"
            onClick={() => navigate('explore')}
            aria-label="Search"
            title="Search"
            className="p-2.5 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
          >
            <Search className="w-[19px] h-[19px]" />
          </button>
        </div>
      </header>

      <main className="space-y-7 pt-2">
        {/* Hero */}
        {homeLoading && homeFeed.heroItems.length === 0 ? (
          <div className="mx-4 md:mx-6 mt-2 h-[380px] sm:h-[430px] rounded-2xl noir-skeleton border border-[#1a1a1f]" />
        ) : (
          <CinematicHeroCard
            items={homeFeed.heroItems}
            onOpenDetails={openDetails}
            onPlayNow={handlePlayNow}
          />
        )}

        {/* Non-blocking notice when TMDB key isn't configured */}
        {!apiSecrets.tmdb && homeFeed.statusNotice && (
          <div className="mx-4 md:mx-6">
            <button
              type="button"
              onClick={() => navigate('integrations')}
              className="w-full flex items-center justify-between gap-3 px-4 py-3 rounded-xl bg-[#0B0B0D] border border-[#26262B] hover:border-[var(--vanta-accent)]/40 text-left transition cursor-pointer"
            >
              <div className="flex items-center gap-3 min-w-0">
                <KeyRound className="w-4 h-4 text-[var(--vanta-accent)] shrink-0" />
                <p className="text-xs text-zinc-300 leading-snug">{homeFeed.statusNotice}</p>
              </div>
              <span className="shrink-0 text-xs font-semibold text-[var(--vanta-accent)]">
                Integrations
              </span>
            </button>
          </div>
        )}

        {homeError && (
          <div className="mx-4 md:mx-6">
            <VantaErrorBanner message={homeError} onRetry={() => refreshHomeFeed()} />
          </div>
        )}

        {/* Loading skeletons */}
        {homeLoading && Object.keys(homeFeed.sections).length === 0 && (
          <div className="space-y-6">
            <SkeletonPosterRow title="New Releases" />
            <SkeletonPosterRow title="Trending Anime" />
            <SkeletonPosterRow title="Top Rated IMDb Movies" />
          </div>
        )}

        {/* Dynamic user-ordered Home sections */}
        {orderedSections.map((sec) => {
          if (sec.type === HomeSectionType.CONTINUE_WATCHING) {
            if (continueItems.length === 0) return null;
            return (
              <section key={sec.type}>
                <VantaSectionHeader
                  title={HOME_SECTION_TITLES[sec.type]}
                  actionLabel="Library"
                  onAction={() => navigate('library')}
                />
                <div className="flex gap-3.5 overflow-x-auto no-scrollbar px-4 md:px-6 pb-1">
                  {continueItems.map((prog) => {
                    const fraction = Math.min(1, prog.positionMs / Math.max(1, prog.durationMs));
                    const fakeItem: MediaItem = {
                      id: prog.mediaId,
                      type: prog.mediaType,
                      title: prog.title,
                      posterUrl: prog.posterUrl,
                      backdropUrl: prog.backdropUrl,
                      audioVerification: 'NOT_TAMIL' as MediaItem['audioVerification'],
                    };
                    return (
                      <VantaPosterCard
                        key={`${prog.mediaId}_${prog.seasonNumber ?? 0}_${prog.episodeNumber ?? 0}`}
                        item={fakeItem}
                        progressFraction={fraction}
                        subtitle={
                          prog.seasonNumber != null && prog.episodeNumber != null
                            ? `S${prog.seasonNumber} E${prog.episodeNumber} · ${Math.round(fraction * 100)}%`
                            : `${Math.round(fraction * 100)}% watched`
                        }
                        onClick={openDetails}
                      />
                    );
                  })}
                </div>
              </section>
            );
          }

          const items = homeFeed.sections[sec.type];
          if (!items || items.length === 0) return null;

          const isAnime = sec.type === HomeSectionType.TRENDING_ANIME;
          const isSports = sec.type === HomeSectionType.LIVE_SPORTS_NOW;
          return (
            <section key={sec.type}>
              <VantaSectionHeader
                title={HOME_SECTION_TITLES[sec.type]}
                actionLabel={isAnime ? 'Anime Hub' : isSports ? 'Live Hub' : 'Explore'}
                onAction={() => navigate(isAnime ? 'anime' : isSports ? 'live' : 'explore')}
              />
              <div className="flex gap-3.5 overflow-x-auto no-scrollbar px-4 md:px-6 pb-1">
                {items.map((item) => (
                  <VantaPosterCard key={item.id} item={item} landscape={isSports} onClick={openDetails} />
                ))}
              </div>
            </section>
          );
        })}

        {!homeLoading && !homeError && Object.keys(homeFeed.sections).length === 0 && (
          <div className="px-4 md:px-6">
            <VantaEmptyState
              icon={<Play className="w-5 h-5" />}
              title="No Catalog Content Yet"
              description="Install a catalog add-on in Extensions or add your optional TMDB API key in Integrations to load movies, series, and regional collections."
              actionLabel="Manage Extensions"
              onAction={() => navigate('extensions')}
            />
          </div>
        )}
      </main>
    </div>
  );
};
