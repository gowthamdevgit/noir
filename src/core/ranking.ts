import { AudioVerificationState, MediaItem, MediaType } from '@/models/types';
import { TamilLanguageDetector } from './tamilLanguageDetector';

export function rankSearchResults(query: string, items: MediaItem[], activeFilters: string[]): MediaItem[] {
  const variants = TamilLanguageDetector.expandSearchQuery(query).map((v) => v.toLowerCase());
  const filterSet = new Set(activeFilters);
  const tamilOnly = filterSet.has('Tamil') && !filterSet.has('Tamil Dubbed');
  const tamilDubOnly = filterSet.has('Tamil Dubbed');

  const filtered = items.filter((item) => {
    if (filterSet.size === 0 || (filterSet.size === 1 && filterSet.has('All'))) return true;
    const isTamilVerified =
      item.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL ||
      item.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL;
    if (tamilOnly && !isTamilVerified) return false;
    if (tamilDubOnly && item.audioVerification !== AudioVerificationState.VERIFIED_DUBBED_TAMIL) return false;
    if (filterSet.has('Movies') && item.type !== MediaType.MOVIE) return false;
    if (filterSet.has('Series') && item.type !== MediaType.SERIES) return false;
    if (filterSet.has('Anime') && item.type !== MediaType.ANIME) return false;
    if (filterSet.has('4K') && !item.is4kVerified) return false;
    if (filterSet.has('HDR') && !item.isHdrVerified) return false;
    return true;
  });

  return filtered.sort((a, b) => scoreItem(b, variants) - scoreItem(a, variants));
}

function scoreItem(item: MediaItem, variants: string[]): number {
  let score = 0;
  const titleLower = item.title.toLowerCase();
  const origLower = (item.originalTitle ?? '').toLowerCase();
  const altLower = (item.alternativeTitles ?? []).map((t) => t.toLowerCase());

  if (variants.some((v) => titleLower === v || origLower === v)) score += 100;
  else if (variants.some((v) => titleLower.startsWith(v) || origLower.startsWith(v))) score += 70;
  else if (variants.some((v) => titleLower.includes(v) || origLower.includes(v))) score += 45;
  else if (variants.some((v) => altLower.some((t) => t.includes(v)))) score += 40;
  else if (variants.some((v) => (item.cast ?? []).some((c) => c.name.toLowerCase().includes(v)))) score += 30;
  else if (variants.some((v) => (item.crew ?? []).some((c) => c.name.toLowerCase().includes(v)))) score += 25;

  if (item.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL) score += 35;
  else if (item.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL) score += 28;
  else if (item.audioVerification === AudioVerificationState.UNVERIFIED_HINT) score += 5;

  const primary = item.ratings?.imdb ?? item.ratings?.tmdb ?? item.ratings?.mal ?? (item.ratings?.anilist ? item.ratings.anilist / 10 : 0);
  score += Math.round((primary ?? 0) * 2);
  return score;
}
