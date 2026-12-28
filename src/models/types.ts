export enum MediaType {
  MOVIE = 'movie',
  SERIES = 'series',
  ANIME = 'anime',
  SPORTS = 'sports',
  LIVE_TV = 'tv',
  CHANNEL = 'channel',
}

export function mediaTypeFromWire(value?: string | null): MediaType {
  switch ((value ?? '').toLowerCase()) {
    case 'movie':
      return MediaType.MOVIE;
    case 'series':
    case 'tv_show':
    case 'show':
      return MediaType.SERIES;
    case 'anime':
      return MediaType.ANIME;
    case 'sports':
    case 'sport':
      return MediaType.SPORTS;
    case 'tv':
    case 'livetv':
    case 'live_tv':
      return MediaType.LIVE_TV;
    case 'channel':
      return MediaType.CHANNEL;
    default:
      return MediaType.MOVIE;
  }
}

export enum AudioVerificationState {
  VERIFIED_ORIGINAL_TAMIL = 'VERIFIED_ORIGINAL_TAMIL',
  VERIFIED_DUBBED_TAMIL = 'VERIFIED_DUBBED_TAMIL',
  UNVERIFIED_HINT = 'UNVERIFIED_HINT',
  NOT_TAMIL = 'NOT_TAMIL',
}

export function audioVerificationBadgeLabel(state: AudioVerificationState): string {
  switch (state) {
    case AudioVerificationState.VERIFIED_ORIGINAL_TAMIL:
      return 'TAMIL';
    case AudioVerificationState.VERIFIED_DUBBED_TAMIL:
      return 'TAMIL DUB';
    case AudioVerificationState.UNVERIFIED_HINT:
      return 'TAMIL';
    default:
      return '';
  }
}

export function hasVerifiedTamilAudio(item: Pick<MediaItem, 'audioVerification'>): boolean {
  return (
    item.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL ||
    item.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL
  );
}

export enum ContentOrigin {
  ORIGINAL_TAMIL = 'ORIGINAL_TAMIL',
  TAMIL_DUBBED_HOLLYWOOD = 'TAMIL_DUBBED_HOLLYWOOD',
  TAMIL_DUBBED_SERIES = 'TAMIL_DUBBED_SERIES',
  TAMIL_DUBBED_ANIME = 'TAMIL_DUBBED_ANIME',
  TAMIL_WEB_SERIES = 'TAMIL_WEB_SERIES',
  LIVE_CRICKET = 'LIVE_CRICKET',
  LIVE_FOOTBALL = 'LIVE_FOOTBALL',
  OTHER_LIVE_SPORTS = 'OTHER_LIVE_SPORTS',
  TAMIL_LIVE_TV = 'TAMIL_LIVE_TV',
  INTERNATIONAL_MOVIE = 'INTERNATIONAL_MOVIE',
  INTERNATIONAL_SERIES = 'INTERNATIONAL_SERIES',
  JAPANESE_ANIME = 'JAPANESE_ANIME',
  KOREAN_DRAMA = 'KOREAN_DRAMA',
  REGIONAL_INDIAN = 'REGIONAL_INDIAN',
}

export interface MediaRatings {
  imdb?: number | null;
  tmdb?: number | null;
  rottenTomatoes?: number | null;
  metacritic?: number | null;
  letterboxd?: number | null;
  mal?: number | null;
  anilist?: number | null;
}

export interface CastMember {
  id: string;
  name: string;
  character?: string | null;
  role: string;
  profileUrl?: string | null;
}

export interface EpisodeItem {
  id: string;
  seriesId: string;
  seasonNumber: number;
  episodeNumber: number;
  title: string;
  overview: string;
  thumbnailUrl?: string | null;
  airDate?: string | null;
  runtimeMinutes?: number | null;
  rating?: number | null;
  isSpecial?: boolean;
  isFiller?: boolean;
  watched?: boolean;
  progressFraction?: number;
  resumePositionMs?: number;
  durationMs?: number;
}

export interface MediaItem {
  id: string;
  type: MediaType;
  title: string;
  originalTitle?: string | null;
  localizedTamilTitle?: string | null;
  alternativeTitles?: string[];
  year?: number | null;
  releaseDate?: string | null;
  runtimeMinutes?: number | null;
  certification?: string | null;
  overview?: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  logoUrl?: string | null;
  trailerUrl?: string | null;
  genres?: string[];
  originalLanguage?: string | null;
  verifiedAudioLanguages?: string[];
  audioVerification: AudioVerificationState;
  isHdrVerified?: boolean;
  is4kVerified?: boolean;
  isLive?: boolean;
  ratings?: MediaRatings;
  cast?: CastMember[];
  crew?: CastMember[];
  productionCompanies?: string[];
  collectionName?: string | null;
  episodes?: EpisodeItem[];
  sourceAddonId?: string | null;
  sourceName?: string | null;
  imdbId?: string | null;
  tmdbId?: number | null;
  anilistId?: number | null;
  malId?: number | null;
  isDubbedHint?: boolean;
  originCategory?: ContentOrigin;
  extraMetadata?: Record<string, string>;
}

export function getDisplayYear(item: MediaItem): string {
  if (item.year) return String(item.year);
  if (item.releaseDate && item.releaseDate.length >= 4) return item.releaseDate.slice(0, 4);
  return '';
}

export function getPrimaryRating(item: MediaItem): number | null {
  const r = item.ratings;
  if (!r) return null;
  if (r.imdb != null) return r.imdb;
  if (r.tmdb != null) return r.tmdb;
  if (r.mal != null) return r.mal;
  if (r.anilist != null) return r.anilist / 10;
  return null;
}

// ---------- Streams ----------

export enum StreamFormat {
  HLS = 'HLS',
  DASH = 'DASH',
  MP4 = 'MP4',
  MKV = 'MKV',
  WEBM = 'WEBM',
  SMOOTH_STREAMING = 'SMOOTH_STREAMING',
  UNKNOWN = 'UNKNOWN',
}

export enum StreamSortMode {
  MULTI_AUDIO_FIRST = 'Multi-Audio First',
  BEST_QUALITY = 'Best Quality',
  FASTEST_AVAILABLE = 'Fastest Available',
  TAMIL_FIRST = 'Tamil First',
  SMALLEST_FILE = 'Smallest File',
  LARGEST_FILE = 'Largest File',
  PREFERRED_PROVIDER = 'Preferred Provider',
  LOWEST_BITRATE = 'Lowest Bitrate',
}

export interface SubtitleTrackInfo {
  id: string;
  url: string;
  languageCode: string;
  label: string;
  format: string;
  sourceProvider: string;
  isEmbedded?: boolean;
  isVerifiedTamil?: boolean;
}

export interface StreamSource {
  id: string;
  providerId: string;
  providerName: string;
  title: string;
  url?: string | null;
  externalUrl?: string | null;
  infoHash?: string | null;
  fileIdx?: number | null;
  headers?: Record<string, string>;
  resolution?: string | null;
  resolutionHeight?: number | null;
  fileSizeBytes?: number | null;
  fileSizeLabel?: string | null;
  videoCodec?: string | null;
  audioCodec?: string | null;
  audioChannels?: string | null;
  hdrFormat?: string | null;
  fps?: number | null;
  estimatedBitrateBps?: number | null;
  format: StreamFormat;
  audioLanguages: string[];
  audioVerification: AudioVerificationState;
  isMultiAudio: boolean;
  isLive: boolean;
  isDirectHttps: boolean;
  hasSubtitles: boolean;
  subtitles: SubtitleTrackInfo[];
  responseTimeMs?: number | null;
  connectionStatus: string;
  stabilityScore: number;
  isPreferredProvider?: boolean;
  isDownloadAllowed?: boolean;
  rawDescription: string;
}

export function buildStreamBadges(stream: StreamSource): string[] {
  const out = new Set<string>();
  const upperRes = stream.resolution?.toUpperCase();
  if (upperRes === '2160P' || upperRes === '4K' || upperRes === 'UHD') out.add('4K');
  else if (upperRes === '1080P' || upperRes === 'FHD') out.add('1080P');
  else if (upperRes === '720P' || upperRes === 'HD') out.add('720P');
  else if (upperRes === '480P' || upperRes === 'SD') out.add('480P');
  else if (stream.resolutionHeight != null) {
    if (stream.resolutionHeight >= 2160) out.add('4K');
    else if (stream.resolutionHeight >= 1080) out.add('1080P');
    else if (stream.resolutionHeight >= 720) out.add('720P');
  }

  if (stream.hdrFormat?.trim()) out.add(stream.hdrFormat.toUpperCase());
  if (stream.videoCodec?.trim()) out.add(stream.videoCodec.toUpperCase());
  if (stream.audioCodec?.trim()) out.add(stream.audioCodec.toUpperCase());
  if (stream.audioChannels?.trim()) out.add(stream.audioChannels);
  if (
    stream.audioVerification === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL ||
    stream.audioVerification === AudioVerificationState.VERIFIED_DUBBED_TAMIL
  ) {
    out.add('TAMIL');
  }
  if (stream.isMultiAudio) out.add('MULTI AUDIO');
  if (stream.isLive) out.add('LIVE');
  if (stream.fps != null && stream.fps >= 50) out.add(`${stream.fps} FPS`);
  return Array.from(out);
}

// ---------- Extensions ----------

export enum ExtensionKind {
  STREMIO_ADDON = 'Stremio Add-on',
  NUVIO_REPO = 'Nuvio Plugin Repo',
  NUVIO_PROVIDER = 'Nuvio Provider',
  SKYS_REPO = 'SkyStream Repo',
  CLOUDSTREAM_COMPAT = 'CloudStream Compat',
  M3U_PLAYLIST = 'Live TV M3U',
  XMLTV_EPG = 'XMLTV EPG',
  SUBTITLE_ADDON = 'Subtitles',
  SPORTS_ADDON = 'Sports',
}

export enum ExtensionTab {
  INSTALLED = 'Installed',
  NUVIO_PLUGINS = 'Nuvio Plugins',
  STREMIO_ADDONS = 'Stremio Add-ons',
  CLOUDSTREAM = 'CloudStream Compatibility',
  SPORTS = 'Sports',
  LIVE_TV = 'Live TV',
  SUBTITLES = 'Subtitles',
  DISCOVER = 'Discover',
  UPDATES = 'Updates',
}

export enum ExtensionStatus {
  HEALTHY = 'Healthy',
  DEGRADED = 'Degraded',
  UNAVAILABLE = 'Unavailable',
  DISABLED = 'Disabled',
  UPDATE_AVAILABLE = 'Update Available',
  UNSUPPORTED = 'Unsupported API',
  AUTH_REQUIRED = 'Auth Required',
  UNKNOWN = 'Not checked',
}

export interface StremioCatalogRef {
  type: string;
  id: string;
  name?: string;
  extra?: Array<{ name: string; isRequired?: boolean; options?: string[] }>;
}

export interface ExtensionItem {
  id: string;
  name: string;
  version: string;
  kind: ExtensionKind;
  description: string;
  logoUrl?: string | null;
  sourceUrl: string;
  configureUrl?: string | null;
  enabled: boolean;
  priority: number;
  providerCount: number;
  supportedTypes: string[];
  supportedResources: string[];
  idPrefixes?: string[];
  catalogs?: StremioCatalogRef[];
  requiredPermissions?: string[];
  configurable: boolean;
  configurationRequired: boolean;
  status: ExtensionStatus;
  lastUpdatedEpochMs?: number | null;
  lastSuccessEpochMs?: number | null;
  lastCheckedEpochMs?: number | null;
  responseTimeMs?: number | null;
  availableUpdateVersion?: string | null;
  lastError?: string | null;
  contentLanguages?: string[];
}

export interface ExtensionInstallPreview {
  url: string;
  detectedKind: ExtensionKind;
  id: string;
  name: string;
  version: string;
  description: string;
  logoUrl?: string | null;
  supportedTypes: string[];
  supportedResources: string[];
  idPrefixes?: string[];
  catalogs?: StremioCatalogRef[];
  requiredPermissions: string[];
  providerNames?: string[];
  configurable?: boolean;
  configurationRequired?: boolean;
  isDuplicate?: boolean;
  warning?: string | null;
}

export interface ExtensionErrorLog {
  id: number;
  extensionId: string;
  extensionName: string;
  errorCode: string;
  message: string;
  timestampEpochMs: number;
}

export interface ExtensionConfigBackup {
  schemaVersion: number;
  exportedAtEpochMs: number;
  stremioUrls: string[];
  nuvioRepoUrls: string[];
  m3uUrls: string[];
}

// ---------- Sports & Live TV ----------

export enum SportCategory {
  CRICKET = 'Cricket',
  FOOTBALL = 'Football',
  FORMULA_1 = 'Formula 1',
  UFC = 'UFC',
  WWE = 'WWE',
  TENNIS = 'Tennis',
  BASKETBALL = 'Basketball',
  BADMINTON = 'Badminton',
  KABADDI = 'Kabaddi',
  OTHER = 'Other Sports',
}

export enum MatchStatus {
  LIVE = 'LIVE',
  UPCOMING = 'UPCOMING',
  COMPLETED = 'COMPLETED',
  UNKNOWN = 'SCHEDULED',
}

export interface SportsMatch {
  id: string;
  category: SportCategory;
  tournament: string;
  title: string;
  homeTeam: string;
  awayTeam: string;
  homeLogoUrl?: string | null;
  awayLogoUrl?: string | null;
  scoreSummary?: string | null;
  startTimeEpochMs: number;
  status: MatchStatus;
  statusVerified: boolean;
  availableLanguages: string[];
  hasTamilCommentary: boolean;
  sourceAddonId?: string | null;
  streamType: string;
  streams: StreamSource[];
  highlightUrl?: string | null;
  reminderEnabled?: boolean;
}

export enum LiveTvCategory {
  TAMIL_ENTERTAINMENT = 'Tamil Entertainment',
  TAMIL_MOVIES = 'Tamil Movies',
  TAMIL_NEWS = 'Tamil News',
  TAMIL_MUSIC = 'Tamil Music',
  TAMIL_COMEDY = 'Tamil Comedy',
  KIDS = 'Kids',
  SPORTS = 'Sports',
  ENGLISH = 'English',
  REGIONAL = 'Regional',
  INTERNATIONAL = 'International',
}

export interface EpgProgram {
  channelId: string;
  title: string;
  description: string;
  startEpochMs: number;
  endEpochMs: number;
  category?: string | null;
}

export interface LiveTvChannel {
  id: string;
  name: string;
  groupTitle: string;
  category: LiveTvCategory;
  logoUrl?: string | null;
  streamUrl: string;
  headers: Record<string, string>;
  language?: string | null;
  isFavorite: boolean;
  playlistId: string;
  nowPlaying?: EpgProgram | null;
  nextProgram?: EpgProgram | null;
  epgChannelId?: string | null;
}

export interface LiveTvPlaylist {
  id: string;
  name: string;
  url: string;
  epgUrl?: string | null;
  channelCount: number;
  addedAtEpochMs: number;
}

// ---------- Settings & Library ----------

export enum BufferProfile {
  AUTO = 'AUTO',
  LOW_DATA = 'LOW_DATA',
  BALANCED = 'BALANCED',
  UHD_4K = 'UHD_4K',
  HIGH_PERFORMANCE = 'HIGH_PERFORMANCE',
  LIVE_SPORTS = 'LIVE_SPORTS',
  CUSTOM = 'CUSTOM',
}

export const BUFFER_PROFILES: Record<
  BufferProfile,
  { label: string; minBufferMs: number; maxBufferMs: number; playbackStartMs: number; rebufferStartMs: number }
> = {
  [BufferProfile.AUTO]: { label: 'Auto', minBufferMs: 20_000, maxBufferMs: 60_000, playbackStartMs: 1_250, rebufferStartMs: 3_000 },
  [BufferProfile.LOW_DATA]: { label: 'Low Data', minBufferMs: 10_000, maxBufferMs: 30_000, playbackStartMs: 1_000, rebufferStartMs: 2_500 },
  [BufferProfile.BALANCED]: { label: 'Balanced', minBufferMs: 20_000, maxBufferMs: 60_000, playbackStartMs: 1_250, rebufferStartMs: 3_000 },
  [BufferProfile.UHD_4K]: { label: '4K High Bitrate', minBufferMs: 25_000, maxBufferMs: 90_000, playbackStartMs: 1_500, rebufferStartMs: 4_000 },
  [BufferProfile.HIGH_PERFORMANCE]: { label: 'High Performance', minBufferMs: 30_000, maxBufferMs: 120_000, playbackStartMs: 1_500, rebufferStartMs: 4_000 },
  [BufferProfile.LIVE_SPORTS]: { label: 'Live Sports (Low Latency)', minBufferMs: 3_000, maxBufferMs: 12_000, playbackStartMs: 750, rebufferStartMs: 1_500 },
  [BufferProfile.CUSTOM]: { label: 'Custom', minBufferMs: 20_000, maxBufferMs: 60_000, playbackStartMs: 1_250, rebufferStartMs: 3_000 },
};

export enum AspectRatioMode {
  FIT = 'Fit',
  FILL = 'Fill',
  ZOOM = 'Zoom',
}

export enum VideoColorPreset {
  ORIGINAL = 'ORIGINAL',
  VIVID = 'VIVID',
  ENHANCED = 'ENHANCED',
  CINEMA = 'CINEMA',
  NIGHT = 'NIGHT',
  ANIME_POP = 'ANIME_POP',
  NOIR = 'NOIR',
  CUSTOM = 'CUSTOM',
}

export const VIDEO_COLOR_PRESETS: Record<
  VideoColorPreset,
  { label: string; description: string; brightness: number; contrast: number; saturation: number; warmth: number }
> = {
  [VideoColorPreset.ORIGINAL]: { label: 'Original', description: 'Native untouched video', brightness: 0, contrast: 0, saturation: 0, warmth: 0 },
  [VideoColorPreset.VIVID]: { label: 'Vivid', description: 'AMOLED pop, natural skin', brightness: 0.03, contrast: 0.16, saturation: 0.24, warmth: 0.01 },
  [VideoColorPreset.ENHANCED]: { label: 'Enhanced', description: 'Filmic depth & crisp HDR look', brightness: 0.02, contrast: 0.22, saturation: 0.14, warmth: 0 },
  [VideoColorPreset.CINEMA]: { label: 'Cinema', description: 'Warm theatrical film grade', brightness: -0.01, contrast: 0.18, saturation: -0.05, warmth: 0.09 },
  [VideoColorPreset.NIGHT]: { label: 'Night', description: 'Low-glare warm eye comfort', brightness: -0.08, contrast: -0.06, saturation: -0.08, warmth: 0.18 },
  [VideoColorPreset.ANIME_POP]: { label: 'Anime Pop', description: 'Clean vibrant cel colors', brightness: 0.03, contrast: 0.14, saturation: 0.3, warmth: -0.01 },
  [VideoColorPreset.NOIR]: { label: 'B&W', description: 'Rich filmic monochrome', brightness: 0, contrast: 0.28, saturation: -1.0, warmth: 0 },
  [VideoColorPreset.CUSTOM]: { label: 'Custom', description: 'Personal calibration', brightness: 0, contrast: 0, saturation: 0, warmth: 0 },
};

export interface VideoEnhancementSettings {
  preset: VideoColorPreset;
  brightness: number;
  contrast: number;
  saturation: number;
  warmth: number;
  sharpenEnabled: boolean;
  autoBypassOnNativeHdr: boolean;
}

export enum HomeSectionType {
  CONTINUE_WATCHING = 'CONTINUE_WATCHING',
  LIVE_SPORTS_NOW = 'LIVE_SPORTS_NOW',
  TRENDING_TAMIL_NADU = 'TRENDING_TAMIL_NADU',
  LATEST_TAMIL_MOVIES = 'LATEST_TAMIL_MOVIES',
  TAMIL_OTT_RELEASES = 'TAMIL_OTT_RELEASES',
  TAMIL_DUBBED_HOLLYWOOD = 'TAMIL_DUBBED_HOLLYWOOD',
  POPULAR_TAMIL_WEB_SERIES = 'POPULAR_TAMIL_WEB_SERIES',
  TAMIL_DUBBED_SERIES = 'TAMIL_DUBBED_SERIES',
  TAMIL_DUBBED_ANIME = 'TAMIL_DUBBED_ANIME',
  TRENDING_ANIME = 'TRENDING_ANIME',
  NEW_RELEASES = 'NEW_RELEASES',
  TOP_RATED_IMDB = 'TOP_RATED_IMDB',
  ACTION_ADVENTURE = 'ACTION_ADVENTURE',
  MARVEL_SUPERHERO = 'MARVEL_SUPERHERO',
  SCIENCE_FICTION = 'SCIENCE_FICTION',
  HORROR_THRILLER = 'HORROR_THRILLER',
  KOREAN_DRAMAS = 'KOREAN_DRAMAS',
  RECENTLY_ADDED = 'RECENTLY_ADDED',
  UPCOMING_MOVIES = 'UPCOMING_MOVIES',
  BECAUSE_YOU_WATCHED = 'BECAUSE_YOU_WATCHED',
  RECOMMENDED_FOR_YOU = 'RECOMMENDED_FOR_YOU',
}

export const HOME_SECTION_TITLES: Record<HomeSectionType, string> = {
  [HomeSectionType.CONTINUE_WATCHING]: 'Continue Watching',
  [HomeSectionType.LIVE_SPORTS_NOW]: 'Live Sports Now',
  [HomeSectionType.TRENDING_TAMIL_NADU]: 'Trending in Tamil Nadu',
  [HomeSectionType.LATEST_TAMIL_MOVIES]: 'Latest Tamil Movies',
  [HomeSectionType.TAMIL_OTT_RELEASES]: 'Tamil OTT Releases',
  [HomeSectionType.TAMIL_DUBBED_HOLLYWOOD]: 'Tamil Dubbed Hollywood',
  [HomeSectionType.POPULAR_TAMIL_WEB_SERIES]: 'Popular Tamil Web Series',
  [HomeSectionType.TAMIL_DUBBED_SERIES]: 'Tamil Dubbed Series',
  [HomeSectionType.TAMIL_DUBBED_ANIME]: 'Tamil Dubbed Anime',
  [HomeSectionType.TRENDING_ANIME]: 'Trending Anime',
  [HomeSectionType.NEW_RELEASES]: 'New Releases',
  [HomeSectionType.TOP_RATED_IMDB]: 'Top Rated IMDb Movies',
  [HomeSectionType.ACTION_ADVENTURE]: 'Action and Adventure',
  [HomeSectionType.MARVEL_SUPERHERO]: 'Marvel and Superhero Movies',
  [HomeSectionType.SCIENCE_FICTION]: 'Science Fiction',
  [HomeSectionType.HORROR_THRILLER]: 'Horror and Thriller',
  [HomeSectionType.KOREAN_DRAMAS]: 'Korean Dramas',
  [HomeSectionType.RECENTLY_ADDED]: 'Recently Added',
  [HomeSectionType.UPCOMING_MOVIES]: 'Upcoming Movies',
  [HomeSectionType.BECAUSE_YOU_WATCHED]: 'Because You Watched',
  [HomeSectionType.RECOMMENDED_FOR_YOU]: 'Recommended For You',
};

export interface HomeSectionConfig {
  type: HomeSectionType;
  enabled: boolean;
  order: number;
}

export interface SubtitleStyle {
  fontFamily: string;
  fontSizeSp: number;
  textColorHex: string;
  bold: boolean;
  outlineEnabled: boolean;
  outlineWidth: number;
  backgroundOpacity: number;
  verticalOffsetPercent: number;
}

export interface AppSettings {
  themeMode: string;
  accentColorHex: string;
  posterCornersRounded: boolean;
  cardDepthEnabled: boolean;
  posterAnimationEnabled: boolean;
  fileSizeBadgesEnabled: boolean;
  reducedMotionEnabled: boolean;
  blurUnwatchedEpisodeThumbnails: boolean;
  skipWatchedEpisodes: boolean;
  hardwareDecodingEnabled: boolean;
  preferredResolution: string;
  allow4k: boolean;
  aspectRatioMode: AspectRatioMode;
  preferredAudioLanguage: string;
  secondaryAudioLanguage: string;
  preferredSubtitleLanguage: string;
  secondarySubtitleLanguage: string;
  subtitleStyle: SubtitleStyle;
  skipSilenceEnabled: boolean;
  autoStreamSelection: boolean;
  autoNextEpisode: boolean;
  seekDurationSeconds: number;
  bufferProfile: BufferProfile;
  pipEnabled: boolean;
  videoEnhancement: VideoEnhancementSettings;
  wifiOnlyDownloads: boolean;
  autoUpdateExtensionsOnLaunch: boolean;
  providerTimeoutSeconds: number;
  allowLocalNetworkServers: boolean;
  activeProfileId: number;
  preferredProviderId?: string | null;
  homeSections: HomeSectionConfig[];
}

export interface UserProfile {
  id: number;
  name: string;
  avatarColorHex: string;
  avatarGlyph: string;
  isActive: boolean;
  createdAtEpochMs: number;
}

export interface WatchProgress {
  mediaId: string;
  mediaType: MediaType;
  title: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  seasonNumber?: number | null;
  episodeNumber?: number | null;
  episodeTitle?: string | null;
  positionMs: number;
  durationMs: number;
  updatedAtEpochMs: number;
  profileId: number;
}

export enum DownloadState {
  QUEUED = 'QUEUED',
  DOWNLOADING = 'DOWNLOADING',
  PAUSED = 'PAUSED',
  COMPLETED = 'COMPLETED',
  FAILED = 'FAILED',
  REMOVED = 'REMOVED',
}

export interface DownloadItem {
  id: string;
  mediaId: string;
  title: string;
  subtitle: string;
  posterUrl?: string | null;
  url: string;
  quality: string;
  state: DownloadState;
  progressPercent: number;
  bytesDownloaded: number;
  totalBytes: number;
  speedBytesPerSec: number;
  subtitleUrl?: string | null;
  errorMessage?: string | null;
  createdAtEpochMs: number;
}

export interface PersonalServerConfig {
  id: string;
  name: string;
  type: 'jellyfin' | 'emby';
  baseUrl: string;
  username?: string;
  enabled: boolean;
}

export interface BackupPayload {
  schemaVersion: number;
  exportedAtEpochMs: number;
  settings: AppSettings;
  profiles: UserProfile[];
  watchlistIds: string[];
  favoriteIds: string[];
  watchProgress: WatchProgress[];
  extensionConfig?: ExtensionConfigBackup;
}

export interface HomeFeedData {
  heroItems: MediaItem[];
  sections: Partial<Record<HomeSectionType, MediaItem[]>>;
  hasConfiguredCatalogSources: boolean;
  statusNotice?: string | null;
}

export const DEFAULT_APP_SETTINGS: AppSettings = {
  themeMode: 'AMOLED Black',
  accentColorHex: '#FF334B',
  posterCornersRounded: true,
  cardDepthEnabled: true,
  posterAnimationEnabled: true,
  fileSizeBadgesEnabled: true,
  reducedMotionEnabled: false,
  blurUnwatchedEpisodeThumbnails: true,
  skipWatchedEpisodes: false,
  hardwareDecodingEnabled: true,
  preferredResolution: '1080p',
  allow4k: true,
  aspectRatioMode: AspectRatioMode.FIT,
  preferredAudioLanguage: 'ta',
  secondaryAudioLanguage: 'en',
  preferredSubtitleLanguage: 'en',
  secondarySubtitleLanguage: 'ta',
  subtitleStyle: {
    fontFamily: 'Sans',
    fontSizeSp: 24,
    textColorHex: '#FFFFFF',
    bold: false,
    outlineEnabled: true,
    outlineWidth: 2,
    backgroundOpacity: 0.25,
    verticalOffsetPercent: 8,
  },
  skipSilenceEnabled: false,
  autoStreamSelection: false,
  autoNextEpisode: true,
  seekDurationSeconds: 10,
  bufferProfile: BufferProfile.BALANCED,
  pipEnabled: true,
  videoEnhancement: {
    preset: VideoColorPreset.ORIGINAL,
    brightness: 0,
    contrast: 0,
    saturation: 0,
    warmth: 0,
    sharpenEnabled: false,
    autoBypassOnNativeHdr: true,
  },
  wifiOnlyDownloads: true,
  autoUpdateExtensionsOnLaunch: true,
  providerTimeoutSeconds: 12,
  allowLocalNetworkServers: false,
  activeProfileId: 1,
  preferredProviderId: null,
  homeSections: Object.values(HomeSectionType).map((type, idx) => ({
    type,
    enabled: true,
    order: idx,
  })),
};

export const SUPPORTED_AUDIO_LANGUAGES: Array<{ code: string; name: string }> = [
  { code: 'en', name: 'English' },
  { code: 'ta', name: 'Tamil (தமிழ்)' },
  { code: 'hi', name: 'Hindi (हिन्दी)' },
  { code: 'te', name: 'Telugu (తెలుగు)' },
  { code: 'ml', name: 'Malayalam (മലയാളം)' },
  { code: 'kn', name: 'Kannada (ಕನ್ನಡ)' },
  { code: 'ja', name: 'Japanese (日本語)' },
  { code: 'ko', name: 'Korean (한국어)' },
  { code: 'es', name: 'Spanish (Español)' },
  { code: 'fr', name: 'French (Français)' },
  { code: 'de', name: 'German (Deutsch)' },
  { code: 'zh', name: 'Mandarin (中文)' },
  { code: 'pt', name: 'Portuguese (Português)' },
  { code: 'it', name: 'Italian (Italiano)' },
  { code: 'ar', name: 'Arabic (العربية)' },
  { code: 'ru', name: 'Russian (Русский)' },
  { code: 'tr', name: 'Turkish (Türkçe)' },
  { code: 'th', name: 'Thai (ไทย)' },
  { code: 'id', name: 'Indonesian (Bahasa)' },
  { code: 'bn', name: 'Bengali (বাংলা)' },
  { code: 'mr', name: 'Marathi (मराठी)' },
  { code: 'pa', name: 'Punjabi (ਪੰਜਾਬੀ)' },
  { code: 'ur', name: 'Urdu (اردو)' },
  { code: 'nl', name: 'Dutch (Nederlands)' },
  { code: 'pl', name: 'Polish (Polski)' },
];

export const ACCENT_PRESETS: Array<{ name: string; hex: string }> = [
  { name: 'Crimson', hex: '#FF334B' },
  { name: 'Signal Amber', hex: '#F59E0B' },
  { name: 'Emerald', hex: '#22C55E' },
  { name: 'Electric Blue', hex: '#38BDF8' },
  { name: 'Monochrome', hex: '#E4E4E7' },
];
