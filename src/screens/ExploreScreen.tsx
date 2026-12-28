import React, { useEffect, useMemo, useState } from 'react';
import {
  Clock,
  Loader2,
  Mic,
  Search,
  SlidersHorizontal,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import { AudioVerificationState, ContentOrigin, MediaItem } from '@/models/types';
import { fetchAniList, fetchStremioCatalog, fetchTmdbList } from '@/core/apiClients';
import { rankSearchResults } from '@/core/ranking';
import { TamilLanguageDetector } from '@/core/tamilLanguageDetector';
import { useApp } from '@/state/AppContext';
import { VantaEmptyState, VantaPosterCard } from '@/components/VantaComponents';

const LANGUAGE_FILTERS = ['All', 'Tamil', 'Tamil Dubbed'];
const TYPE_FILTERS = ['All', 'Movies', 'Series', 'Anime', '4K', 'HDR'];

const GLOBAL_EXPLORE_CATEGORIES = [
  { label: 'Tamil', filter: 'Tamil', query: 'tamil' },
  { label: 'Hollywood', filter: 'Movies', query: 'action' },
  { label: 'Anime', filter: 'Anime', query: 'anime' },
  { label: 'K-Drama', filter: 'Series', query: 'korean' },
  { label: 'Sci-Fi', filter: 'Movies', query: 'sci-fi' },
  { label: 'Thriller', filter: 'Movies', query: 'thriller' },
  { label: 'Horror', filter: 'Movies', query: 'horror' },
  { label: 'Comedy', filter: 'Movies', query: 'comedy' },
];

export const ExploreScreen: React.FC = () => {
  const {
    catalogCache,
    extensions,
    apiSecrets,
    settings,
    searchHistory,
    addSearchHistory,
    removeSearchHistory,
    clearSearchHistory,
    openDetails,
    navigate,
    showToast,
  } = useApp();

  const [query, setQuery] = useState('');
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [langFilter, setLangFilter] = useState('All');
  const [typeFilter, setTypeFilter] = useState('All');
  const [results, setResults] = useState<MediaItem[]>([]);
  const [searching, setSearching] = useState(false);
  const [listening, setListening] = useState(false);

  const supportsVoice = useMemo(() => {
    const w = window as unknown as { SpeechRecognition?: unknown; webkitSpeechRecognition?: unknown };
    return Boolean(w.SpeechRecognition || w.webkitSpeechRecognition);
  }, []);

  const handleVoiceSearch = () => {
    const w = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        onresult: (e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        onresult: (e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
      };
    };
    const Rec = w.SpeechRecognition || w.webkitSpeechRecognition;
    if (!Rec) return;
    try {
      const rec = new Rec();
      rec.lang = 'en-IN';
      setListening(true);
      rec.onresult = (e) => {
        const text = e.results?.[0]?.[0]?.transcript ?? '';
        if (text) setQuery(text);
      };
      rec.onerror = () => {
        setListening(false);
        showToast('Voice recognition unavailable', 'error');
      };
      rec.onend = () => setListening(false);
      rec.start();
    } catch {
      setListening(false);
    }
  };

  useEffect(() => {
    const trimmed = query.trim();
    if (!trimmed) {
      setResults([]);
      setSearching(false);
      return;
    }

    const timer = window.setTimeout(async () => {
      setSearching(true);
      addSearchHistory(trimmed);
      const variants = TamilLanguageDetector.expandSearchQuery(trimmed);
      const primaryQuery = variants[0] ?? trimmed;
      const pool: MediaItem[] = [];

      const tasks: Array<Promise<void>> = [];

      // AniList search (live, zero API key)
      tasks.push(
        fetchAniList({ search: primaryQuery, sort: 'POPULARITY_DESC', perPage: 16 })
          .then((items) => {
            pool.push(...items);
          })
          .catch(() => {})
      );

      // Search all enabled Stremio addons that expose search-capable catalogs (Seetiyo, Cinemeta, etc.)
      const catalogAddons = extensions
        .filter((e) => e.enabled && e.supportedResources.some((r) => r.toLowerCase() === 'catalog'))
        .sort((a, b) => b.priority - a.priority);

      const cinemeta = catalogAddons.find((e) => e.id === 'com.linvo.cinemeta');
      if (cinemeta) {
        tasks.push(
          fetchStremioCatalog(cinemeta, 'movie', 'top', {
            search: primaryQuery,
            allowLan: settings.allowLocalNetworkServers,
          })
            .then((items) => {
              pool.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(cinemeta, 'series', 'top', {
            search: primaryQuery,
            allowLan: settings.allowLocalNetworkServers,
          })
            .then((items) => {
              pool.push(...items);
            })
            .catch(() => {})
        );
      }

      const seetiyo = catalogAddons.find((e) => e.id === 'community.seetiyo');
      if (seetiyo) {
        const taHints = { audioVerification: AudioVerificationState.VERIFIED_ORIGINAL_TAMIL, originCategory: ContentOrigin.ORIGINAL_TAMIL };
        tasks.push(
          fetchStremioCatalog(seetiyo, 'movie', 'ta_search_movies', {
            search: primaryQuery,
            allowLan: settings.allowLocalNetworkServers,
            hints: taHints,
          })
            .then((items) => {
              pool.push(...items);
            })
            .catch(() => {})
        );
        tasks.push(
          fetchStremioCatalog(seetiyo, 'series', 'ta_search_series', {
            search: primaryQuery,
            allowLan: settings.allowLocalNetworkServers,
            hints: taHints,
          })
            .then((items) => {
              pool.push(...items);
            })
            .catch(() => {})
        );
      }

      // Include instant local matches from loaded provider catalogs (Nuvio Tamil, InMax, IndiaStreams, etc.)
      const lowerVariants = variants.map((v) => v.toLowerCase());
      for (const cached of catalogCache) {
        const titleL = cached.title.toLowerCase();
        const origL = (cached.originalTitle ?? '').toLowerCase();
        if (lowerVariants.some((v) => titleL.includes(v) || origL.includes(v))) {
          pool.push(cached);
        }
      }

      // Optional TMDB multi-search
      if (apiSecrets.tmdb?.trim()) {
        tasks.push(
          fetchTmdbList(
            `/search/multi?query=${encodeURIComponent(primaryQuery)}&include_adult=false`,
            apiSecrets.tmdb.trim(),
            null,
            ContentOrigin.INTERNATIONAL_MOVIE
          )
            .then((items) => {
              pool.push(...items);
            })
            .catch(() => {})
        );
      }

      await Promise.all(tasks);

      const seen = new Set<string>();
      const deduped = pool.filter((i) => {
        if (seen.has(i.id)) return false;
        seen.add(i.id);
        return true;
      });
      setResults(deduped);
      setSearching(false);
    }, 360);

    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query, apiSecrets.tmdb]);

  const activeFilters = useMemo(
    () => [langFilter, typeFilter].filter((f) => f && f !== 'All'),
    [langFilter, typeFilter]
  );

  const displayedItems = useMemo(() => {
    const source = query.trim() ? results : catalogCache;
    if (!query.trim() && activeFilters.length === 0) return source;
    return rankSearchResults(query, source, activeFilters);
  }, [query, results, catalogCache, activeFilters]);

  return (
    <div className="min-h-screen bg-black pb-28">
      {/* Header + Search Bar */}
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 pt-4 pb-3 space-y-3">
        <div className="flex items-center justify-between">
          <h1 className="font-display text-xl font-bold tracking-tight text-white">Explore</h1>
          <button
            type="button"
            onClick={() => navigate('anime')}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#131316] border border-[#26262B] hover:border-[var(--vanta-accent)]/50 text-xs font-medium text-zinc-200 transition cursor-pointer"
          >
            <Sparkles className="w-3.5 h-3.5 text-[var(--vanta-accent)]" />
            Anime Hub
          </button>
        </div>

        <div className="flex items-center gap-2">
          <div className="relative flex-1">
            <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-zinc-500" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search movies, series, anime, Tamil or Tanglish…"
              className="w-full h-11 pl-10 pr-20 rounded-xl bg-[#131316] border border-[#26262B] focus:border-[var(--vanta-accent)] focus:outline-none text-sm text-white placeholder:text-zinc-500 transition"
            />
            <div className="absolute right-2 top-1/2 -translate-y-1/2 flex items-center gap-1">
              {query && (
                <button
                  type="button"
                  onClick={() => setQuery('')}
                  aria-label="Clear search"
                  className="p-1.5 rounded-lg text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              )}
              {supportsVoice && (
                <button
                  type="button"
                  onClick={handleVoiceSearch}
                  aria-label="Voice search"
                  className={`p-1.5 rounded-lg transition cursor-pointer ${
                    listening
                      ? 'bg-[var(--vanta-accent)] text-white'
                      : 'text-zinc-400 hover:text-white hover:bg-white/10'
                  }`}
                >
                  <Mic className="w-4 h-4" />
                </button>
              )}
            </div>
          </div>

          <button
            type="button"
            onClick={() => setFiltersOpen((v) => !v)}
            aria-label="Toggle filters"
            className={`h-11 px-3.5 rounded-xl border inline-flex items-center gap-1.5 text-xs font-medium transition cursor-pointer ${
              filtersOpen || activeFilters.length > 0
                ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-[var(--vanta-accent)]'
                : 'bg-[#131316] border-[#26262B] text-zinc-300 hover:border-white/25'
            }`}
          >
            <SlidersHorizontal className="w-4 h-4" />
            <span className="hidden sm:inline">Filters</span>
            {activeFilters.length > 0 && (
              <span className="px-1.5 py-0.5 rounded bg-[var(--vanta-accent)] text-white text-[10px] font-bold">
                {activeFilters.length}
              </span>
            )}
          </button>
        </div>

        {/* Expandable Filters */}
        {filtersOpen && (
          <div className="p-3.5 rounded-xl bg-[#0B0B0D] border border-[#26262B] space-y-3">
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500 mb-2">
                Language
              </p>
              <div className="flex flex-wrap gap-1.5">
                {LANGUAGE_FILTERS.map((f) => (
                  <button
                    key={f}
                    type="button"
                    onClick={() => setLangFilter(f)}
                    className={`px-3 py-1 rounded-lg text-xs font-medium border transition cursor-pointer ${
                      langFilter === f
                        ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                        : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                    }`}
                  >
                    {f}
                  </button>
                ))}
              </div>
            </div>
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500 mb-2">
                Type & Quality
              </p>
              <div className="flex flex-wrap gap-1.5">
                {TYPE_FILTERS.map((f) => (
                  <button
                    key={f}
                    type="button"
                    onClick={() => setTypeFilter(f)}
                    className={`px-3 py-1 rounded-lg text-xs font-medium border transition cursor-pointer ${
                      typeFilter === f
                        ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                        : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
                    }`}
                  >
                    {f}
                  </button>
                ))}
              </div>
            </div>
          </div>
        )}
      </header>

      <main className="px-4 md:px-6 pt-4 space-y-6">
        {/* Category quick strip */}
        <div className="flex gap-2 overflow-x-auto no-scrollbar pb-1">
          {GLOBAL_EXPLORE_CATEGORIES.map((cat) => (
            <button
              key={cat.label}
              type="button"
              onClick={() => {
                if (cat.label === 'Anime') {
                  navigate('anime');
                } else {
                  setQuery(cat.query);
                }
              }}
              className="px-3.5 py-2 rounded-xl bg-[#131316] border border-[#26262B] hover:border-[var(--vanta-accent)]/50 text-xs font-medium text-zinc-200 shrink-0 transition cursor-pointer"
            >
              {cat.label}
            </button>
          ))}
        </div>

        {/* Search history */}
        {!query.trim() && searchHistory.length > 0 && (
          <section className="space-y-2.5">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-zinc-500 flex items-center gap-1.5">
                <Clock className="w-3.5 h-3.5" />
                Recent Searches
              </p>
              <button
                type="button"
                onClick={clearSearchHistory}
                className="text-xs text-zinc-500 hover:text-zinc-300 inline-flex items-center gap-1 cursor-pointer"
              >
                <Trash2 className="w-3 h-3" />
                Clear
              </button>
            </div>
            <div className="flex flex-wrap gap-2">
              {searchHistory.map((h) => (
                <div
                  key={h}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#131316] border border-[#26262B] text-xs text-zinc-200"
                >
                  <button
                    type="button"
                    onClick={() => setQuery(h)}
                    className="hover:text-[var(--vanta-accent)] cursor-pointer"
                  >
                    {h}
                  </button>
                  <button
                    type="button"
                    onClick={() => removeSearchHistory(h)}
                    aria-label={`Remove ${h}`}
                    className="text-zinc-500 hover:text-white cursor-pointer"
                  >
                    <X className="w-3 h-3" />
                  </button>
                </div>
              ))}
            </div>
          </section>
        )}

        {/* Loading indicator */}
        {searching && (
          <div className="flex items-center gap-2 text-xs text-zinc-400">
            <Loader2 className="w-4 h-4 animate-spin text-[var(--vanta-accent)]" />
            Searching Seetiyo, Cinemeta, AniList{apiSecrets.tmdb ? ', and TMDB' : ''}…
          </div>
        )}

        {/* Results / Catalog Grid */}
        {displayedItems.length > 0 ? (
          <section>
            <p className="text-xs font-semibold uppercase tracking-wider text-zinc-500 mb-3">
              {query.trim()
                ? `${displayedItems.length} results for "${query.trim()}"`
                : `Browse Catalog (${displayedItems.length})`}
            </p>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
              {displayedItems.map((item) => (
                <VantaPosterCard
                  key={`${item.id}_${item.type}`}
                  item={item}
                  onClick={openDetails}
                  className="!w-full"
                />
              ))}
            </div>
          </section>
        ) : (
          !searching && (
            <VantaEmptyState
              icon={<Search className="w-5 h-5" />}
              title={query.trim() ? 'No matching titles' : 'Discover Something New'}
              description={
                query.trim()
                  ? 'Try another spelling, Tanglish alias (e.g. "padam", "peyi"), or relax your active filters.'
                  : 'Search across movies, web series, and anime using Cinemeta, AniList, or your optional TMDB key.'
              }
            />
          )
        )}
      </main>
    </div>
  );
};
