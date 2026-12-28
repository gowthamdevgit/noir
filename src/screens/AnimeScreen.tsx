import React, { useEffect, useState } from 'react';
import { ArrowLeft, RefreshCw, Sparkles } from 'lucide-react';
import { MediaItem } from '@/models/types';
import { fetchAniList } from '@/core/apiClients';
import { useApp } from '@/state/AppContext';
import {
  SkeletonPosterRow,
  VantaErrorBanner,
  VantaPosterCard,
  VantaSectionHeader,
} from '@/components/VantaComponents';

interface AnimeSectionState {
  id: string;
  title: string;
  subtitle: string;
  items: MediaItem[];
}

export const AnimeScreen: React.FC = () => {
  const { goBack, openDetails } = useApp();
  const [sections, setSections] = useState<AnimeSectionState[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    setLoading(true);
    setError(null);
    const defs = [
      { id: 'trending', title: 'Trending Now', subtitle: 'Most watched anime on AniList', params: { sort: 'TRENDING_DESC' } },
      { id: 'airing', title: 'Currently Airing', subtitle: 'Ongoing seasonal simulcasts', params: { sort: 'POPULARITY_DESC', status: 'RELEASING' } },
      { id: 'popular', title: 'All-Time Popular', subtitle: 'Fan favorites', params: { sort: 'POPULARITY_DESC' } },
      { id: 'top', title: 'Top Rated Anime', subtitle: 'Highest community scores', params: { sort: 'SCORE_DESC' } },
      { id: 'upcoming', title: 'Upcoming Releases', subtitle: 'Announced & not yet released', params: { sort: 'POPULARITY_DESC', status: 'NOT_YET_RELEASED' } },
      { id: 'movies', title: 'Anime Movies', subtitle: 'Feature-length films', params: { sort: 'SCORE_DESC', format: 'MOVIE' } },
      { id: 'completed', title: 'Completed Series', subtitle: 'Ready to binge start-to-finish', params: { sort: 'SCORE_DESC', status: 'FINISHED', format: 'TV' } },
    ];
    try {
      const results = await Promise.all(
        defs.map(async (d) => {
          const items = await fetchAniList({ ...d.params, perPage: 16 }).catch(() => []);
          return { id: d.id, title: d.title, subtitle: d.subtitle, items };
        })
      );
      const nonEmpty = results.filter((r) => r.items.length > 0);
      setSections(nonEmpty);
      if (nonEmpty.length === 0) {
        setError('Could not reach AniList GraphQL right now.');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load Anime Hub');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  return (
    <div className="min-h-screen bg-black pb-16">
      <header className="sticky top-0 z-30 flex items-center justify-between px-4 md:px-6 h-16 bg-black/90 backdrop-blur-xl border-b border-white/5">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={goBack}
            aria-label="Back"
            className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div>
            <h1 className="font-display text-lg font-bold text-white flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-[var(--vanta-accent)]" />
              Anime Hub
            </h1>
            <p className="text-[11px] text-zinc-500">Powered live by AniList · Zero API key needed</p>
          </div>
        </div>
        <button
          type="button"
          onClick={load}
          aria-label="Refresh anime"
          className="p-2.5 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
        >
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin text-[var(--vanta-accent)]' : ''}`} />
        </button>
      </header>

      <main className="pt-5 space-y-8">
        {error && (
          <div className="px-4 md:px-6">
            <VantaErrorBanner message={error} onRetry={load} />
          </div>
        )}

        {loading && sections.length === 0 && (
          <div className="space-y-6">
            <SkeletonPosterRow title="Trending Now" />
            <SkeletonPosterRow title="Currently Airing" />
            <SkeletonPosterRow title="Top Rated Anime" />
          </div>
        )}

        {sections.map((sec) => (
          <section key={sec.id}>
            <VantaSectionHeader title={sec.title} subtitle={sec.subtitle} />
            <div className="flex gap-3.5 overflow-x-auto no-scrollbar px-4 md:px-6 pb-1">
              {sec.items.map((item) => (
                <VantaPosterCard key={item.id} item={item} onClick={openDetails} />
              ))}
            </div>
          </section>
        ))}
      </main>
    </div>
  );
};
