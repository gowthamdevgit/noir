import {
  AudioVerificationState,
  ContentOrigin,
  EpisodeItem,
  ExtensionInstallPreview,
  ExtensionItem,
  ExtensionKind,
  ExtensionStatus,
  MediaItem,
  MediaRatings,
  MediaType,
  PersonalServerConfig,
  StreamFormat,
  StreamSource,
  StremioCatalogRef,
  SubtitleTrackInfo,
  mediaTypeFromWire,
} from '@/models/types';
import { TamilLanguageDetector } from './tamilLanguageDetector';
import { TimeFormatters } from './timeFormatters';
import { UrlValidator } from './urlValidator';
import { ExtensionClassifier } from './extensionClassifier';
import { SourceHealthMetrics, SourceHealthState } from './smartSourceRanker';

export const OPENSUBTITLES_V3_MANIFEST = 'https://opensubtitles-v3.strem.io/manifest.json';
export const CINEMETA_MANIFEST = 'https://v3-cinemeta.strem.io/manifest.json';

interface ProxyResponse {
  ok: boolean;
  status: number;
  contentType: string;
  latencyMs: number;
  text: string;
  error?: string;
}

export async function proxyFetch(
  url: string,
  options: {
    method?: 'GET' | 'POST';
    headers?: Record<string, string>;
    body?: unknown;
    allowLan?: boolean;
    timeoutMs?: number;
  } = {}
): Promise<ProxyResponse> {
  const res = await fetch('/api/proxy', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ url, ...options }),
  });
  const data = (await res.json()) as ProxyResponse;
  if (!res.ok) {
    throw new Error(data.error || `HTTP ${res.status}`);
  }
  return data;
}

export async function probeStreamHealth(
  stream: StreamSource,
  allowLan = false
): Promise<SourceHealthMetrics> {
  if (!stream.url && stream.infoHash) {
    return {
      state: SourceHealthState.UNVERIFIED,
      detail: 'P2P Torrent (desktop/native only)',
      verifiedAtEpochMs: Date.now(),
    };
  }
  if (!stream.url) {
    return {
      state: SourceHealthState.UNAVAILABLE,
      detail: 'No direct URL',
      verifiedAtEpochMs: Date.now(),
    };
  }
  try {
    const res = await fetch('/api/probe', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ url: stream.url, headers: stream.headers ?? {}, allowLan }),
    });
    const data = await res.json();
    const stateMap: Record<string, SourceHealthState> = {
      Ready: SourceHealthState.READY,
      Slow: SourceHealthState.SLOW,
      Unavailable: SourceHealthState.UNAVAILABLE,
      Unverified: SourceHealthState.UNVERIFIED,
    };
    return {
      state: stateMap[data.state] ?? SourceHealthState.UNVERIFIED,
      detail: data.detail ?? '',
      responseTimeMs: data.responseTimeMs ?? null,
      verifiedAtEpochMs: Date.now(),
      isHtmlError: Boolean(data.isHtmlError),
      isExpiredUrl: Boolean(data.isExpiredUrl),
    };
  } catch {
    return {
      state: SourceHealthState.UNVERIFIED,
      detail: 'Unchecked',
      verifiedAtEpochMs: Date.now(),
    };
  }
}

// ---------- AniList Public GraphQL (zero API key required!) ----------

interface AniListMediaDto {
  id: number;
  idMal?: number | null;
  title?: { romaji?: string | null; english?: string | null; native?: string | null };
  description?: string | null;
  format?: string | null;
  status?: string | null;
  seasonYear?: number | null;
  episodes?: number | null;
  duration?: number | null;
  averageScore?: number | null;
  genres?: string[];
  coverImage?: { large?: string | null; extraLarge?: string | null };
  bannerImage?: string | null;
  nextAiringEpisode?: { episode?: number | null; airingAt?: number | null; timeUntilAiring?: number | null };
}

export async function fetchAniList(params: {
  sort?: string;
  status?: string;
  format?: string;
  search?: string;
  perPage?: number;
}): Promise<MediaItem[]> {
  const { sort = 'TRENDING_DESC', status, format, search, perPage = 20 } = params;
  const args = ['type: ANIME', `sort: [${sort}]`, 'isAdult: false'];
  if (status) args.push(`status: ${status}`);
  if (format) args.push(`format: ${format}`);
  if (search?.trim()) {
    const safe = search.trim().replace(/"/g, '\\"');
    args.push(`search: "${safe}"`);
  }

  const query = `
    query {
      Page(page: 1, perPage: ${perPage}) {
        media(${args.join(', ')}) {
          id
          idMal
          title { romaji english native }
          description(asHtml: false)
          format
          status
          seasonYear
          episodes
          duration
          averageScore
          genres
          coverImage { large extraLarge }
          bannerImage
          nextAiringEpisode { episode airingAt timeUntilAiring }
        }
      }
    }
  `;

  const resp = await proxyFetch('https://graphql.anilist.co', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: { query },
  });
  if (!resp.ok) throw new Error(`AniList HTTP ${resp.status}`);
  const parsed = JSON.parse(resp.text) as { data?: { Page?: { media?: AniListMediaDto[] } } };
  const media = parsed.data?.Page?.media ?? [];
  return media.map((dto): MediaItem => {
    const displayTitle =
      dto.title?.english?.trim() || dto.title?.romaji?.trim() || `Anime #${dto.id}`;
    const extraMetadata: Record<string, string> = {};
    if (dto.status) extraMetadata.anilist_status = dto.status;
    if (dto.format) extraMetadata.anime_format = dto.format;
    if (dto.episodes) extraMetadata.total_episodes = String(dto.episodes);
    if (dto.nextAiringEpisode?.episode) extraMetadata.next_episode = String(dto.nextAiringEpisode.episode);
    if (dto.nextAiringEpisode?.airingAt) {
      extraMetadata.next_airing_epoch = String(dto.nextAiringEpisode.airingAt * 1000);
    }

    return {
      id: `anilist:${dto.id}`,
      type: dto.format === 'MOVIE' ? MediaType.MOVIE : MediaType.ANIME,
      title: displayTitle,
      originalTitle: dto.title?.native || dto.title?.romaji || null,
      alternativeTitles: Array.from(
        new Set([dto.title?.romaji, dto.title?.english, dto.title?.native].filter(Boolean) as string[])
      ),
      year: dto.seasonYear ?? null,
      runtimeMinutes: dto.duration ?? null,
      overview: (dto.description ?? '').replace(/<[^>]+>/g, ''),
      posterUrl: dto.coverImage?.extraLarge || dto.coverImage?.large || null,
      backdropUrl: dto.bannerImage || dto.coverImage?.extraLarge || dto.coverImage?.large || null,
      genres: dto.genres ?? [],
      originalLanguage: 'ja',
      audioVerification: AudioVerificationState.NOT_TAMIL,
      ratings: {
        anilist: dto.averageScore ?? null,
        mal: dto.averageScore != null ? dto.averageScore / 10 : null,
      },
      sourceName: 'AniList',
      anilistId: dto.id,
      malId: dto.idMal ?? null,
      originCategory: ContentOrigin.JAPANESE_ANIME,
      extraMetadata,
    };
  });
}

// ---------- Stream Metadata Parser (Zero Fabricated Values) ----------

function quickHash(input: string): string {
  let h = 2166136261;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return (h >>> 0).toString(16).padStart(8, '0');
}

export function parseStreamMetadata(text: string, url?: string | null) {
  let resolution: string | null = null;
  let height: number | null = null;
  if (/\b(2160p|4k|uhd)\b/i.test(text)) {
    resolution = '4K';
    height = 2160;
  } else if (/\b(1080p|fhd)\b/i.test(text)) {
    resolution = '1080p';
    height = 1080;
  } else if (/\b(720p|hd)\b/i.test(text)) {
    resolution = '720p';
    height = 720;
  } else if (/\b(480p|sd)\b/i.test(text)) {
    resolution = '480p';
    height = 480;
  }

  let videoCodec: string | null = null;
  if (/\bav1\b/i.test(text)) videoCodec = 'AV1';
  else if (/\b(hevc|x265|h\.?265)\b/i.test(text)) videoCodec = 'HEVC';
  else if (/\b(h\.?264|x264|avc)\b/i.test(text)) videoCodec = 'H.264';

  let hdrFormat: string | null = null;
  if (/\b(dolby[\s._-]*vision|dovi|dv)\b/i.test(text)) hdrFormat = 'Dolby Vision';
  else if (/\bhdr10\+\b/i.test(text)) hdrFormat = 'HDR10+';
  else if (/\b(hdr10|hdr)\b/i.test(text)) hdrFormat = 'HDR10';

  let audioCodec: string | null = null;
  if (/\b(dd\+|ddp|eac3|e-ac-3|atmos)\b/i.test(text)) audioCodec = 'DD+';
  else if (/\b(ac3|dd5\.1|dolby[\s._-]*digital)\b/i.test(text)) audioCodec = 'AC3';
  else if (/\bopus\b/i.test(text)) audioCodec = 'Opus';
  else if (/\baac\b/i.test(text)) audioCodec = 'AAC';

  let audioChannels: string | null = null;
  if (/\b7\.1\b/.test(text)) audioChannels = '7.1';
  else if (/\b5\.1\b/.test(text)) audioChannels = '5.1';
  else if (/\b2\.0\b/.test(text)) audioChannels = '2.0';

  const fpsMatch = /\b(60|50|120)\s?fps\b/i.exec(text);
  const fps = fpsMatch ? Number(fpsMatch[1]) : null;

  let sizeBytes: number | null = null;
  let sizeLabel: string | null = null;
  const sizeMatch = /\b(\d+(?:\.\d+)?)\s*(gb|mb|gib|mib)\b/i.exec(text);
  if (sizeMatch) {
    const val = Number(sizeMatch[1]);
    const unit = sizeMatch[2].toUpperCase();
    const mult = unit.startsWith('G') ? 1024 ** 3 : 1024 ** 2;
    sizeBytes = Math.round(val * mult);
    sizeLabel = `${sizeMatch[1]} ${unit.startsWith('G') ? 'GB' : 'MB'}`;
  }

  const lowerUrl = (url ?? '').toLowerCase();
  let format = StreamFormat.UNKNOWN;
  if (lowerUrl.includes('.m3u8')) format = StreamFormat.HLS;
  else if (lowerUrl.includes('.mpd')) format = StreamFormat.DASH;
  else if (lowerUrl.includes('.ism')) format = StreamFormat.SMOOTH_STREAMING;
  else if (lowerUrl.includes('.mkv')) format = StreamFormat.MKV;
  else if (lowerUrl.includes('.webm')) format = StreamFormat.WEBM;
  else if (lowerUrl.includes('.mp4')) format = StreamFormat.MP4;

  return { resolution, height, videoCodec, audioCodec, audioChannels, hdrFormat, fps, sizeBytes, sizeLabel, format };
}

function detectSubtitleFormat(url: string): string {
  const l = url.toLowerCase();
  if (l.includes('.vtt')) return 'vtt';
  if (l.includes('.ass')) return 'ass';
  if (l.includes('.ssa')) return 'ssa';
  return 'srt';
}

// ---------- Stremio Add-on Protocol Engine ----------

interface StremioManifestDto {
  id?: string;
  version?: string;
  name?: string;
  description?: string;
  logo?: string;
  types?: string[];
  resources?: Array<string | { name: string; types?: string[]; idPrefixes?: string[] }>;
  idPrefixes?: string[];
  catalogs?: StremioCatalogRef[];
  behaviorHints?: { configurable?: boolean; configurationRequired?: boolean };
}

function extractResourceNames(manifest: StremioManifestDto): string[] {
  const list = (manifest.resources ?? [])
    .map((r) => (typeof r === 'string' ? r : r?.name))
    .filter(Boolean) as string[];
  return Array.from(new Set(list));
}

function extractIdPrefixes(manifest: StremioManifestDto): string[] {
  const top = manifest.idPrefixes ?? [];
  const nested = (manifest.resources ?? []).flatMap((r) => (typeof r === 'object' && r.idPrefixes ? r.idPrefixes : []));
  return Array.from(new Set([...top, ...nested]));
}

export async function inspectExtensionUrl(
  rawUrl: string,
  existingUrls: string[],
  existingIds: string[],
  allowLan = false
): Promise<ExtensionInstallPreview> {
  const normalized = UrlValidator.normalizeExtensionUrl(rawUrl).trim();
  const guessed = ExtensionClassifier.classifyUrl(normalized);
  const tryUrl =
    guessed === ExtensionKind.NUVIO_REPO || guessed === ExtensionKind.SKYS_REPO || guessed === ExtensionKind.CLOUDSTREAM_COMPAT
      ? normalized
      : UrlValidator.normalizeManifestUrl(normalized);

  const resp = await proxyFetch(tryUrl, { allowLan });
  if (!resp.ok) throw new Error(`HTTP ${resp.status} from extension URL`);
  const detectedKind = ExtensionClassifier.classifyPayload(resp.text, tryUrl);

  if (detectedKind === ExtensionKind.NUVIO_REPO || detectedKind === ExtensionKind.SKYS_REPO || detectedKind === ExtensionKind.CLOUDSTREAM_COMPAT) {
    const obj = JSON.parse(resp.text) as Record<string, unknown>;
    const providers = Array.isArray(obj.scrapers)
      ? obj.scrapers
      : Array.isArray(obj.plugins)
      ? obj.plugins
      : [];
    const name = String(obj.name ?? 'Plugin Repository');
    const id = String(obj.id ?? `repo_${quickHash(tryUrl)}`);
    const isCloudStream = detectedKind === ExtensionKind.CLOUDSTREAM_COMPAT;
    return {
      url: tryUrl,
      detectedKind,
      id,
      name,
      version: String(obj.version ?? '1.0.0'),
      description: String(obj.description ?? ''),
      supportedTypes: ['movie', 'series'],
      supportedResources: isCloudStream ? ['inspect-only'] : ['stream'],
      providerNames: providers.map((p) => String((p as Record<string, unknown>).name ?? (p as Record<string, unknown>).id ?? 'Provider')),
      requiredPermissions: isCloudStream
        ? ['Manifest inspection only (.cs3 DEX bytecode is never executed)']
        : ['Sandboxed JavaScript repository manifest'],
      isDuplicate: ExtensionClassifier.isDuplicate(tryUrl, id, existingUrls, existingIds),
      warning: isCloudStream
        ? 'CloudStream .cs3 plugins use Android DEX bytecode and are NOT executed for security.'
        : 'JavaScript repository inspection is supported; remote script execution runs in native QuickJS sandbox.',
    };
  }

  const manifest = JSON.parse(resp.text) as StremioManifestDto;
  if (!manifest.id || !manifest.name || !manifest.version) {
    throw new Error('Manifest missing required id, name, or version fields.');
  }
  const resources = extractResourceNames(manifest);
  const prefixes = extractIdPrefixes(manifest);
  const kind =
    resources.length === 1 && resources[0].toLowerCase() === 'subtitles'
      ? ExtensionKind.SUBTITLE_ADDON
      : ExtensionKind.STREMIO_ADDON;

  return {
    url: tryUrl,
    detectedKind: kind,
    id: manifest.id,
    name: manifest.name,
    version: manifest.version,
    description: manifest.description ?? '',
    logoUrl: manifest.logo ?? null,
    supportedTypes: manifest.types ?? [],
    supportedResources: resources,
    idPrefixes: prefixes,
    catalogs: manifest.catalogs ?? [],
    requiredPermissions: [
      'Network requests to addon host',
      ...(resources.includes('stream') ? ['Return media stream URLs'] : []),
      ...(resources.includes('subtitles') ? ['Fetch subtitle tracks'] : []),
    ],
    configurable: Boolean(manifest.behaviorHints?.configurable),
    configurationRequired: Boolean(manifest.behaviorHints?.configurationRequired),
    isDuplicate: ExtensionClassifier.isDuplicate(tryUrl, manifest.id, existingUrls, existingIds),
  };
}

export function addonSupportsResource(addon: ExtensionItem, resource: string, type: string, id: string): boolean {
  if (!addon.enabled) return false;
  if (!addon.supportedResources.some((r) => r.toLowerCase() === resource.toLowerCase())) return false;
  if (addon.supportedTypes.length > 0 && !addon.supportedTypes.some((t) => t.toLowerCase() === type.toLowerCase())) {
    return false;
  }
  const prefixes = addon.idPrefixes ?? [];
  if (prefixes.length > 0 && !prefixes.some((p) => id.toLowerCase().startsWith(p.toLowerCase()))) {
    return false;
  }
  return true;
}

interface StremioMetaDto {
  id: string;
  imdb_id?: string;
  type: string;
  name: string;
  poster?: string;
  background?: string;
  logo?: string;
  description?: string;
  releaseInfo?: string;
  released?: string;
  runtime?: string;
  certification?: string;
  imdbRating?: string;
  genres?: string[];
  genre?: string[];
  language?: string;
  cast?: string[];
  director?: string[];
  trailerStreams?: Array<{ ytId?: string }>;
  videos?: Array<{
    id: string;
    title?: string;
    name?: string;
    season?: number;
    episode?: number;
    number?: number;
    overview?: string;
    thumbnail?: string;
    released?: string;
  }>;
}

export interface StremioCatalogHints {
  audioVerification?: AudioVerificationState;
  originCategory?: ContentOrigin;
}

function mapStremioMetaToMedia(
  dto: StremioMetaDto,
  addon: ExtensionItem,
  hints?: StremioCatalogHints
): MediaItem {
  const type = mediaTypeFromWire(dto.type);
  const origLang = TamilLanguageDetector.normalizeLanguageCode(dto.language);
  const isOriginalTamil =
    TamilLanguageDetector.isTamilCode(dto.language) ||
    hints?.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL;
  const isDubbedTamil =
    !isOriginalTamil &&
    hints?.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL;
  const resolvedAudio = isOriginalTamil
    ? AudioVerificationState.VERIFIED_ORIGINAL_TAMIL
    : isDubbedTamil
    ? AudioVerificationState.VERIFIED_DUBBED_TAMIL
    : AudioVerificationState.NOT_TAMIL;

  const year =
    dto.releaseInfo ? parseInt(dto.releaseInfo.slice(0, 4), 10) || null : dto.released ? parseInt(dto.released.slice(0, 4), 10) || null : null;
  const runtimeMinutes = dto.runtime ? parseInt(dto.runtime.replace(/\D/g, ''), 10) || null : null;
  const episodes: EpisodeItem[] = (dto.videos ?? []).map((v, idx) => {
    const season = v.season ?? 1;
    const ep = v.episode ?? v.number ?? idx + 1;
    return {
      id: v.id,
      seriesId: dto.id,
      seasonNumber: season,
      episodeNumber: ep,
      title: v.title || v.name || `Episode ${ep}`,
      overview: v.overview ?? '',
      thumbnailUrl: v.thumbnail ?? null,
      airDate: v.released?.slice(0, 10) ?? null,
      isSpecial: season === 0,
    };
  });
  const ytId = dto.trailerStreams?.[0]?.ytId;
  const imdbId = dto.imdb_id?.startsWith('tt')
    ? dto.imdb_id
    : dto.id.startsWith('tt')
    ? dto.id
    : null;
  const tmdbMatch = /^tmdb:(\d+)/i.exec(dto.id);
  const tmdbId = tmdbMatch ? Number(tmdbMatch[1]) : null;
  const genres = dto.genres && dto.genres.length > 0 ? dto.genres : dto.genre ?? [];

  return {
    id: dto.id,
    type,
    title: dto.name,
    year,
    releaseDate: dto.released?.slice(0, 10) ?? null,
    runtimeMinutes,
    certification: dto.certification ?? null,
    overview: dto.description ?? '',
    posterUrl: dto.poster ?? null,
    backdropUrl: dto.background || dto.poster || null,
    logoUrl: dto.logo ?? null,
    trailerUrl: ytId ? `https://www.youtube.com/watch?v=${ytId}` : null,
    genres,
    originalLanguage: origLang ?? (isOriginalTamil ? 'ta' : null),
    verifiedAudioLanguages: isOriginalTamil || isDubbedTamil ? ['ta'] : [],
    audioVerification: resolvedAudio,
    isLive:
      dto.releaseInfo?.toUpperCase() === 'LIVE' ||
      dto.type.toLowerCase() === 'sport' ||
      dto.type.toLowerCase() === 'tv' ||
      dto.type.toLowerCase() === 'channel',
    ratings: { imdb: dto.imdbRating ? parseFloat(dto.imdbRating) || null : null },
    cast: (dto.cast ?? []).map((n, i) => ({ id: `cast_${i}`, name: n, role: 'Cast' })),
    crew: (dto.director ?? []).map((n, i) => ({ id: `dir_${i}`, name: n, role: 'Director' })),
    episodes,
    sourceAddonId: addon.id,
    sourceName: addon.name,
    imdbId,
    tmdbId,
    extraMetadata: { stremio_raw_type: dto.type },
    originCategory:
      hints?.originCategory ??
      (isOriginalTamil
        ? type === MediaType.SERIES
          ? ContentOrigin.TAMIL_WEB_SERIES
          : ContentOrigin.ORIGINAL_TAMIL
        : isDubbedTamil
        ? type === MediaType.SERIES
          ? ContentOrigin.TAMIL_DUBBED_SERIES
          : ContentOrigin.TAMIL_DUBBED_HOLLYWOOD
        : type === MediaType.SERIES
        ? ContentOrigin.INTERNATIONAL_SERIES
        : ContentOrigin.INTERNATIONAL_MOVIE),
  };
}

export async function fetchStremioCatalog(
  addon: ExtensionItem,
  type: string,
  catalogId: string,
  options: {
    search?: string;
    genre?: string;
    skip?: number;
    allowLan?: boolean;
    hints?: StremioCatalogHints;
    timeoutMs?: number;
  } = {}
): Promise<MediaItem[]> {
  const base = UrlValidator.baseUrlWithoutManifest(addon.sourceUrl);
  const extraParts: string[] = [];
  if (options.search?.trim()) extraParts.push(`search=${encodeURIComponent(options.search.trim())}`);
  if (options.genre?.trim()) extraParts.push(`genre=${encodeURIComponent(options.genre.trim())}`);
  if (options.skip && options.skip > 0) extraParts.push(`skip=${options.skip}`);
  const path =
    extraParts.length === 0
      ? `/catalog/${type}/${catalogId}.json`
      : `/catalog/${type}/${catalogId}/${extraParts.join('&')}.json`;

  const resp = await proxyFetch(base + path, { allowLan: options.allowLan, timeoutMs: options.timeoutMs });
  if (!resp.ok) throw new Error(`Catalog HTTP ${resp.status}`);
  const parsed = JSON.parse(resp.text) as { metas?: StremioMetaDto[] };
  return (parsed.metas ?? []).map((m) => mapStremioMetaToMedia(m, addon, options.hints));
}

export async function fetchStremioMeta(
  addon: ExtensionItem,
  type: string,
  id: string,
  allowLan = false
): Promise<MediaItem | null> {
  if (!addonSupportsResource(addon, 'meta', type, id)) return null;
  const base = UrlValidator.baseUrlWithoutManifest(addon.sourceUrl);
  const resp = await proxyFetch(`${base}/meta/${type}/${encodeURIComponent(id)}.json`, { allowLan });
  if (!resp.ok) return null;
  const parsed = JSON.parse(resp.text) as { meta?: StremioMetaDto | null };
  return parsed.meta ? mapStremioMetaToMedia(parsed.meta, addon) : null;
}

interface StremioStreamDto {
  name?: string;
  title?: string;
  description?: string;
  url?: string;
  externalUrl?: string;
  infoHash?: string;
  fileIdx?: number;
  subtitles?: Array<{ id?: string; url?: string; lang?: string }>;
  behaviorHints?: {
    filename?: string;
    videoSize?: number;
    proxyHeaders?: { request?: Record<string, string> };
  };
}

export async function fetchStremioStreams(
  addon: ExtensionItem,
  type: string,
  videoId: string,
  allowLan = false,
  timeoutMs = 12000
): Promise<StreamSource[]> {
  if (!addonSupportsResource(addon, 'stream', type, videoId)) return [];
  const base = UrlValidator.baseUrlWithoutManifest(addon.sourceUrl);
  const resp = await proxyFetch(`${base}/stream/${type}/${encodeURIComponent(videoId)}.json`, {
    allowLan,
    timeoutMs,
  });
  if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
  const parsed = JSON.parse(resp.text) as { streams?: StremioStreamDto[] };
  const streams: StreamSource[] = [];
  for (const dto of parsed.streams ?? []) {
    const playableUrl = dto.url && UrlValidator.isValidHttpUrl(dto.url) ? dto.url : null;
    const extUrl = dto.externalUrl && UrlValidator.isValidHttpUrl(dto.externalUrl) ? dto.externalUrl : null;
    const infoHash = dto.infoHash?.trim() || null;
    if (!playableUrl && !extUrl && !infoHash) continue;

    const combinedText = [dto.name, dto.title, dto.description, dto.behaviorHints?.filename]
      .filter(Boolean)
      .join(' | ');
    const meta = parseStreamMetadata(combinedText, playableUrl);
    const sizeBytes = dto.behaviorHints?.videoSize && dto.behaviorHints.videoSize > 0 ? dto.behaviorHints.videoSize : meta.sizeBytes;
    const sizeLabel = sizeBytes ? TimeFormatters.formatBytes(sizeBytes) : meta.sizeLabel;
    const detectedLangs = TamilLanguageDetector.extractLanguagesFromLabel(combinedText);
    const verification =
      detectedLangs.includes('ta') && TamilLanguageDetector.hasTamilDubHint(combinedText)
        ? AudioVerificationState.VERIFIED_DUBBED_TAMIL
        : detectedLangs.includes('ta')
        ? AudioVerificationState.UNVERIFIED_HINT
        : AudioVerificationState.NOT_TAMIL;

    const subs: SubtitleTrackInfo[] = (dto.subtitles ?? [])
      .filter((s) => s.url && UrlValidator.isValidHttpUrl(s.url))
      .map((s) => {
        const rawLang = s.lang ?? 'und';
        const norm = TamilLanguageDetector.normalizeLanguageCode(rawLang) ?? rawLang;
        return {
          id: s.id ?? quickHash(s.url!),
          url: s.url!,
          languageCode: norm,
          label: TamilLanguageDetector.displayLanguageName(norm),
          format: detectSubtitleFormat(s.url!),
          sourceProvider: addon.name,
          isVerifiedTamil: TamilLanguageDetector.isTamilCode(rawLang),
        };
      });

    streams.push({
      id: quickHash(`${addon.id}:${playableUrl ?? infoHash ?? extUrl}:${dto.fileIdx ?? 0}`),
      providerId: addon.id,
      providerName: addon.name,
      title: dto.title?.trim() || dto.name?.trim() || addon.name,
      url: playableUrl,
      externalUrl: extUrl,
      infoHash,
      fileIdx: dto.fileIdx ?? null,
      headers: dto.behaviorHints?.proxyHeaders?.request ?? {},
      resolution: meta.resolution,
      resolutionHeight: meta.height,
      fileSizeBytes: sizeBytes,
      fileSizeLabel: sizeLabel,
      videoCodec: meta.videoCodec,
      audioCodec: meta.audioCodec,
      audioChannels: meta.audioChannels,
      hdrFormat: meta.hdrFormat,
      fps: meta.fps,
      format: meta.format,
      audioLanguages: detectedLangs,
      audioVerification: verification,
      isMultiAudio:
        TamilLanguageDetector.isMultiAudioLabel(combinedText) ||
        TamilLanguageDetector.isDualAudioLabel(combinedText) ||
        detectedLangs.length >= 2,
      isLive:
        meta.format === StreamFormat.HLS &&
        /(\[live\]|\blive\s*(tv|stream|channel|cricket|sports?|match|news|now)\b|\b24\/7\b)/i.test(combinedText),
      isDirectHttps: Boolean(playableUrl && /^https:\/\//i.test(playableUrl)),
      hasSubtitles: subs.length > 0,
      subtitles: subs,
      responseTimeMs: resp.latencyMs,
      connectionStatus: playableUrl ? 'Direct' : infoHash ? 'P2P (Torrent)' : 'External',
      stabilityScore: playableUrl ? 0.8 : 0.4,
      rawDescription: combinedText.slice(0, 280),
    });
  }
  return streams;
}

export async function fetchStremioSubtitles(
  addon: ExtensionItem,
  type: string,
  videoId: string,
  allowLan = false
): Promise<SubtitleTrackInfo[]> {
  if (!addonSupportsResource(addon, 'subtitles', type, videoId)) return [];
  const base = UrlValidator.baseUrlWithoutManifest(addon.sourceUrl);
  const resp = await proxyFetch(`${base}/subtitles/${type}/${encodeURIComponent(videoId)}.json`, { allowLan });
  if (!resp.ok) return [];
  const parsed = JSON.parse(resp.text) as { subtitles?: Array<{ id?: string; url?: string; lang?: string }> };
  return (parsed.subtitles ?? [])
    .filter((s) => s.url && UrlValidator.isValidHttpUrl(s.url))
    .map((s) => {
      const rawLang = s.lang ?? 'und';
      const norm = TamilLanguageDetector.normalizeLanguageCode(rawLang) ?? rawLang;
      return {
        id: s.id ?? quickHash(s.url!),
        url: s.url!,
        languageCode: norm,
        label: TamilLanguageDetector.displayLanguageName(norm),
        format: detectSubtitleFormat(s.url!),
        sourceProvider: addon.name,
        isVerifiedTamil: TamilLanguageDetector.isTamilCode(rawLang),
      };
    });
}

// ---------- TMDB v3 / v4 Optional Client ----------

const TMDB_BASE = 'https://api.themoviedb.org/3';
const TMDB_IMG = 'https://image.tmdb.org/t/p';

async function tmdbGet<T>(pathWithQuery: string, secret: string): Promise<T> {
  const trimmed = secret.trim();
  const isBearer = trimmed.length > 40 && trimmed.includes('.');
  const sep = pathWithQuery.includes('?') ? '&' : '?';
  const url = isBearer
    ? `${TMDB_BASE}${pathWithQuery}`
    : `${TMDB_BASE}${pathWithQuery}${sep}api_key=${encodeURIComponent(trimmed)}`;
  const resp = await proxyFetch(url, {
    headers: isBearer ? { Authorization: `Bearer ${trimmed}` } : {},
  });
  if (resp.status === 401) throw new Error('Invalid TMDB API key (HTTP 401)');
  if (!resp.ok) throw new Error(`TMDB HTTP ${resp.status}`);
  return JSON.parse(resp.text) as T;
}

interface TmdbItemDto {
  id: number;
  media_type?: string;
  title?: string;
  name?: string;
  original_title?: string;
  original_name?: string;
  overview?: string;
  poster_path?: string | null;
  backdrop_path?: string | null;
  release_date?: string | null;
  first_air_date?: string | null;
  vote_average?: number | null;
  original_language?: string | null;
}

function mapTmdbItem(dto: TmdbItemDto, forcedType: MediaType | null, defaultOrigin: ContentOrigin): MediaItem {
  const resolvedType = forcedType ?? (dto.media_type === 'tv' ? MediaType.SERIES : MediaType.MOVIE);
  const isOrigTamil = TamilLanguageDetector.isTamilCode(dto.original_language);
  const date = dto.release_date || dto.first_air_date || null;
  return {
    id: `tmdb:${resolvedType}:${dto.id}`,
    type: resolvedType,
    title: dto.title || dto.name || 'Untitled',
    originalTitle: dto.original_title || dto.original_name || null,
    year: date ? parseInt(date.slice(0, 4), 10) || null : null,
    releaseDate: date,
    overview: dto.overview ?? '',
    posterUrl: dto.poster_path ? `${TMDB_IMG}/w500${dto.poster_path}` : null,
    backdropUrl: dto.backdrop_path
      ? `${TMDB_IMG}/w1280${dto.backdrop_path}`
      : dto.poster_path
      ? `${TMDB_IMG}/w780${dto.poster_path}`
      : null,
    originalLanguage: dto.original_language ?? null,
    verifiedAudioLanguages: isOrigTamil ? ['ta'] : [],
    audioVerification: isOrigTamil ? AudioVerificationState.VERIFIED_ORIGINAL_TAMIL : AudioVerificationState.NOT_TAMIL,
    ratings: { tmdb: dto.vote_average && dto.vote_average > 0 ? dto.vote_average : null },
    sourceName: 'TMDB',
    tmdbId: dto.id,
    originCategory: isOrigTamil
      ? resolvedType === MediaType.SERIES
        ? ContentOrigin.TAMIL_WEB_SERIES
        : ContentOrigin.ORIGINAL_TAMIL
      : defaultOrigin,
  };
}

export async function fetchTmdbList(
  pathWithQuery: string,
  secret: string,
  forcedType: MediaType | null,
  defaultOrigin: ContentOrigin
): Promise<MediaItem[]> {
  const data = await tmdbGet<{ results?: TmdbItemDto[] }>(pathWithQuery, secret);
  return (data.results ?? [])
    .filter((i) => i.media_type !== 'person')
    .map((dto) => mapTmdbItem(dto, forcedType, defaultOrigin));
}

export async function fetchTmdbDetails(tmdbId: number, isSeries: boolean, secret: string): Promise<MediaItem> {
  const segment = isSeries ? 'tv' : 'movie';
  interface TmdbDetail {
    id: number;
    title?: string;
    name?: string;
    original_title?: string;
    original_name?: string;
    overview?: string;
    poster_path?: string | null;
    backdrop_path?: string | null;
    release_date?: string | null;
    first_air_date?: string | null;
    runtime?: number | null;
    episode_run_time?: number[];
    vote_average?: number | null;
    original_language?: string | null;
    genres?: Array<{ id: number; name: string }>;
    production_companies?: Array<{ id: number; name: string }>;
    belongs_to_collection?: { id: number; name: string } | null;
    external_ids?: { imdb_id?: string | null };
    credits?: {
      cast?: Array<{ id: number; name: string; character?: string; profile_path?: string | null }>;
      crew?: Array<{ id: number; name: string; job?: string; profile_path?: string | null }>;
    };
    videos?: { results?: Array<{ key: string; site: string; type: string }> };
    seasons?: Array<{ season_number: number }>;
  }
  const dto = await tmdbGet<TmdbDetail>(
    `/${segment}/${tmdbId}?append_to_response=credits,videos,external_ids&language=en-US`,
    secret
  );
  const isOrigTamil = TamilLanguageDetector.isTamilCode(dto.original_language);
  const trailer = dto.videos?.results?.find(
    (v) => v.site === 'YouTube' && (v.type === 'Trailer' || v.type === 'Teaser')
  );
  const episodes: EpisodeItem[] = [];
  if (isSeries && dto.seasons?.length) {
    for (const s of dto.seasons.filter((x) => x.season_number >= 0).slice(0, 4)) {
      try {
        const sData = await tmdbGet<{
          episodes?: Array<{
            id: number;
            season_number: number;
            episode_number: number;
            name?: string;
            overview?: string;
            still_path?: string | null;
            air_date?: string | null;
            runtime?: number | null;
            vote_average?: number | null;
          }>;
        }>(`/tv/${tmdbId}/season/${s.season_number}?language=en-US`, secret);
        for (const ep of sData.episodes ?? []) {
          episodes.push({
            id: `${dto.external_ids?.imdb_id ?? `tmdb:${tmdbId}`}:${ep.season_number}:${ep.episode_number}`,
            seriesId: `tmdb:${tmdbId}`,
            seasonNumber: ep.season_number,
            episodeNumber: ep.episode_number,
            title: ep.name || `Episode ${ep.episode_number}`,
            overview: ep.overview ?? '',
            thumbnailUrl: ep.still_path ? `${TMDB_IMG}/w500${ep.still_path}` : null,
            airDate: ep.air_date ?? null,
            runtimeMinutes: ep.runtime ?? null,
            rating: ep.vote_average && ep.vote_average > 0 ? ep.vote_average : null,
            isSpecial: ep.season_number === 0,
          });
        }
      } catch {
        // skip season failure
      }
    }
  }
  const date = dto.release_date || dto.first_air_date || null;
  const imdbId = dto.external_ids?.imdb_id ?? null;
  return {
    id: imdbId ?? `tmdb:${tmdbId}`,
    type: isSeries ? MediaType.SERIES : MediaType.MOVIE,
    title: dto.title || dto.name || 'Untitled',
    originalTitle: dto.original_title || dto.original_name || null,
    releaseDate: date,
    year: date ? parseInt(date.slice(0, 4), 10) || null : null,
    runtimeMinutes: dto.runtime ?? dto.episode_run_time?.[0] ?? null,
    overview: dto.overview ?? '',
    posterUrl: dto.poster_path ? `${TMDB_IMG}/w500${dto.poster_path}` : null,
    backdropUrl: dto.backdrop_path
      ? `${TMDB_IMG}/w1280${dto.backdrop_path}`
      : dto.poster_path
      ? `${TMDB_IMG}/w780${dto.poster_path}`
      : null,
    trailerUrl: trailer ? `https://www.youtube.com/watch?v=${trailer.key}` : null,
    genres: (dto.genres ?? []).map((g) => g.name),
    originalLanguage: dto.original_language ?? null,
    verifiedAudioLanguages: isOrigTamil ? ['ta'] : [],
    audioVerification: isOrigTamil ? AudioVerificationState.VERIFIED_ORIGINAL_TAMIL : AudioVerificationState.NOT_TAMIL,
    ratings: { tmdb: dto.vote_average && dto.vote_average > 0 ? dto.vote_average : null },
    cast: (dto.credits?.cast ?? []).slice(0, 20).map((c) => ({
      id: `tmdb_c_${c.id}`,
      name: c.name,
      character: c.character ?? null,
      role: 'Cast',
      profileUrl: c.profile_path ? `${TMDB_IMG}/w185${c.profile_path}` : null,
    })),
    crew: (dto.credits?.crew ?? [])
      .filter((c) => ['Director', 'Writer', 'Producer', 'Music', 'Original Music Composer'].includes(c.job ?? ''))
      .slice(0, 10)
      .map((c) => ({
        id: `tmdb_cr_${c.id}`,
        name: c.name,
        role: c.job ?? 'Crew',
        profileUrl: c.profile_path ? `${TMDB_IMG}/w185${c.profile_path}` : null,
      })),
    productionCompanies: (dto.production_companies ?? []).map((p) => p.name),
    collectionName: dto.belongs_to_collection?.name ?? null,
    episodes,
    sourceName: 'TMDB',
    imdbId,
    tmdbId,
    originCategory: isOrigTamil
      ? isSeries
        ? ContentOrigin.TAMIL_WEB_SERIES
        : ContentOrigin.ORIGINAL_TAMIL
      : isSeries
      ? ContentOrigin.INTERNATIONAL_SERIES
      : ContentOrigin.INTERNATIONAL_MOVIE,
  };
}

// ---------- MDBList Optional Multi-Rating Enrichment ----------

export async function fetchMdbListRatings(imdbId: string, apiKey: string): Promise<MediaRatings | null> {
  try {
    const resp = await proxyFetch(`https://api.mdblist.com/imdb/${imdbId}?apikey=${encodeURIComponent(apiKey)}`);
    if (!resp.ok) return null;
    const data = JSON.parse(resp.text) as { ratings?: Array<{ source?: string; value?: number }> };
    const out: MediaRatings = {};
    for (const r of data.ratings ?? []) {
      const s = (r.source ?? '').toLowerCase();
      if (s === 'imdb') out.imdb = r.value ?? null;
      if (s === 'tmdb') out.tmdb = r.value ?? null;
      if (s === 'tomatoes') out.rottenTomatoes = r.value != null ? Math.round(r.value) : null;
      if (s === 'metacritic') out.metacritic = r.value != null ? Math.round(r.value) : null;
      if (s === 'letterboxd') out.letterboxd = r.value ?? null;
      if (s === 'myanimelist') out.mal = r.value ?? null;
    }
    return out;
  } catch {
    return null;
  }
}

// ---------- Personal Server (Jellyfin / Emby) ----------

export async function fetchPersonalServerLibrary(
  server: PersonalServerConfig,
  token: string,
  allowLan = false
): Promise<MediaItem[]> {
  const base = server.baseUrl.replace(/\/+$/, '');
  const resp = await proxyFetch(
    `${base}/Items?Recursive=true&IncludeItemTypes=Movie,Series&Fields=Overview,CommunityRating,RunTimeTicks&Limit=40`,
    { headers: { 'X-Emby-Token': token }, allowLan }
  );
  if (!resp.ok) throw new Error(`${server.name} HTTP ${resp.status}`);
  const parsed = JSON.parse(resp.text) as {
    Items?: Array<{
      Id: string;
      Name?: string;
      Type?: string;
      ProductionYear?: number;
      Overview?: string;
      CommunityRating?: number;
      RunTimeTicks?: number;
    }>;
  };
  return (parsed.Items ?? []).map((item) => ({
    id: `${server.type}:${item.Id}`,
    type: item.Type?.toLowerCase() === 'series' ? MediaType.SERIES : MediaType.MOVIE,
    title: item.Name ?? 'Untitled',
    year: item.ProductionYear ?? null,
    runtimeMinutes: item.RunTimeTicks ? Math.floor(item.RunTimeTicks / 600_000_000) : null,
    overview: item.Overview ?? '',
    posterUrl: `${base}/Items/${item.Id}/Images/Primary?api_key=${encodeURIComponent(token)}`,
    backdropUrl: `${base}/Items/${item.Id}/Images/Backdrop/0?api_key=${encodeURIComponent(token)}`,
    ratings: { imdb: item.CommunityRating ?? null },
    audioVerification: AudioVerificationState.NOT_TAMIL,
    sourceName: server.name,
  }));
}

// ---------- Discover Directory (exact list from ExtensionRepositoryImpl.kt) ----------

export const DISCOVER_EXTENSIONS: ExtensionInstallPreview[] = [
  {
    url: CINEMETA_MANIFEST,
    detectedKind: ExtensionKind.STREMIO_ADDON,
    id: 'com.linvo.cinemeta',
    name: 'Cinemeta',
    version: '3.0.13',
    description: 'Official Stremio movie & series metadata and discovery catalogs (zero API key required).',
    supportedTypes: ['movie', 'series'],
    supportedResources: ['catalog', 'meta'],
    requiredPermissions: ['Read-only metadata & poster URLs'],
  },
  {
    url: OPENSUBTITLES_V3_MANIFEST,
    detectedKind: ExtensionKind.SUBTITLE_ADDON,
    id: 'org.stremio.opensubtitlesv3',
    name: 'OpenSubtitles v3',
    version: '1.0.0',
    description: 'Official Stremio OpenSubtitles v3 subtitle provider (supports Tamil, English & multi-language SRT).',
    supportedTypes: ['movie', 'series'],
    supportedResources: ['subtitles'],
    requiredPermissions: ['Fetch subtitle tracks'],
  },
  {
    url: 'https://sports.highfly.to/configure',
    detectedKind: ExtensionKind.SPORTS_ADDON,
    id: 'web.highfly.configure',
    name: 'Highfly Sports (Web Config)',
    version: 'web',
    description: 'Configure sports categories in browser, then copy your generated manifest.json URL into NOIR.',
    supportedTypes: ['sports', 'tv'],
    supportedResources: ['configure'],
    requiredPermissions: [],
  },
  {
    url: 'https://nuviosports.xyz/configure',
    detectedKind: ExtensionKind.SPORTS_ADDON,
    id: 'web.nuviosports.configure',
    name: 'NuvioSports (Web Config)',
    version: 'web',
    description: 'Web configuration page — open in browser to generate your manifest URL.',
    supportedTypes: ['sports'],
    supportedResources: ['configure'],
    requiredPermissions: [],
  },
  {
    url: 'https://sportshub-hosted-beta.sportshub-live.workers.dev/',
    detectedKind: ExtensionKind.SPORTS_ADDON,
    id: 'web.sportshub',
    name: 'SportsHub Beta (Web Portal)',
    version: 'web',
    description: 'No direct /manifest.json found at root URL (HTTP 404). Open in browser to configure.',
    supportedTypes: ['sports'],
    supportedResources: ['configure'],
    requiredPermissions: [],
  },
  {
    url: 'https://discover-discover-plus.elfhosted.com/',
    detectedKind: ExtensionKind.STREMIO_ADDON,
    id: 'web.discoverplus',
    name: 'Discover+ ElfHosted (Web Portal)',
    version: 'web',
    description: 'No direct /manifest.json found at root URL (HTTP 404). Open in browser to configure.',
    supportedTypes: ['movie', 'series'],
    supportedResources: ['configure'],
    requiredPermissions: [],
  },
];

// Default Cinemeta pre-seeded addon entry so Discover/Home feels rich immediately with real movie/series data
export const DEFAULT_CINEMETA_EXTENSION: ExtensionItem = {
  id: 'com.linvo.cinemeta',
  name: 'Cinemeta',
  version: '3.0.13',
  kind: ExtensionKind.STREMIO_ADDON,
  description: 'Official Stremio movie & series metadata and discovery catalogs (zero API key required).',
  sourceUrl: CINEMETA_MANIFEST,
  enabled: true,
  priority: 100,
  providerCount: 1,
  supportedTypes: ['movie', 'series'],
  supportedResources: ['catalog', 'meta'],
  idPrefixes: ['tt'],
  catalogs: [
    { type: 'movie', id: 'top', name: 'Popular Movies', extra: [{ name: 'search', isRequired: false }, { name: 'genre', isRequired: false }, { name: 'skip', isRequired: false }] },
    { type: 'series', id: 'top', name: 'Popular Series', extra: [{ name: 'search', isRequired: false }, { name: 'genre', isRequired: false }, { name: 'skip', isRequired: false }] },
  ],
  configurable: false,
  configurationRequired: false,
  status: ExtensionStatus.UNKNOWN,
  lastUpdatedEpochMs: Date.now(),
};
