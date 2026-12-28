import { EpgProgram, LiveTvCategory, LiveTvChannel } from '@/models/types';
import { TamilLanguageDetector } from './tamilLanguageDetector';

const ATTR_REGEX = /([a-zA-Z0-9\-_]+)="([^"]*)"/g;

function quickHash(input: string): string {
  let hash = 2166136261;
  for (let i = 0; i < input.length; i++) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0).toString(16).padStart(8, '0');
}

export function classifyLiveTvCategory(name: string, group: string, language?: string | null): LiveTvCategory {
  const blob = `${name} ${group} ${language ?? ''}`.toLowerCase();
  const isTamil =
    blob.includes('tamil') ||
    TamilLanguageDetector.isTamilCode(language) ||
    TamilLanguageDetector.containsTamilUnicode(name);

  if (isTamil && blob.includes('news')) return LiveTvCategory.TAMIL_NEWS;
  if (isTamil && (blob.includes('movie') || blob.includes('cinema'))) return LiveTvCategory.TAMIL_MOVIES;
  if (isTamil && blob.includes('music')) return LiveTvCategory.TAMIL_MUSIC;
  if (isTamil && blob.includes('comedy')) return LiveTvCategory.TAMIL_COMEDY;
  if (isTamil) return LiveTvCategory.TAMIL_ENTERTAINMENT;
  if (blob.includes('kid') || blob.includes('cartoon')) return LiveTvCategory.KIDS;
  if (blob.includes('sport') || blob.includes('cricket') || blob.includes('football')) return LiveTvCategory.SPORTS;
  if (blob.includes('english')) return LiveTvCategory.ENGLISH;
  if (
    blob.includes('telugu') ||
    blob.includes('malayalam') ||
    blob.includes('kannada') ||
    blob.includes('hindi')
  ) {
    return LiveTvCategory.REGIONAL;
  }
  return LiveTvCategory.INTERNATIONAL;
}

export function parseM3uPlaylist(playlistId: string, rawText: string): LiveTvChannel[] {
  const lines = rawText
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);

  const channels: LiveTvChannel[] = [];
  let currentName = '';
  let currentGroup = '';
  let currentLogo: string | null = null;
  let currentEpgId: string | null = null;
  let currentLang: string | null = null;
  let currentHeaders: Record<string, string> = {};

  for (const line of lines) {
    if (/^#EXTINF:/i.test(line)) {
      currentHeaders = {};
      const attrs: Record<string, string> = {};
      let match: RegExpExecArray | null;
      ATTR_REGEX.lastIndex = 0;
      while ((match = ATTR_REGEX.exec(line)) !== null) {
        attrs[match[1].toLowerCase()] = match[2];
      }
      currentGroup = attrs['group-title'] ?? '';
      currentLogo = attrs['tvg-logo'] && /^https?:\/\//i.test(attrs['tvg-logo']) ? attrs['tvg-logo'] : null;
      currentEpgId = attrs['tvg-id']?.trim() || null;
      currentLang = attrs['tvg-language']?.trim() || null;
      const commaIdx = line.lastIndexOf(',');
      const afterComma = commaIdx >= 0 ? line.slice(commaIdx + 1).trim() : '';
      currentName = afterComma || attrs['tvg-name'] || '';
    } else if (/^#EXTVLCOPT:/i.test(line)) {
      const opt = line.slice(line.indexOf(':') + 1).trim();
      if (/^http-user-agent=/i.test(opt)) {
        currentHeaders['User-Agent'] = opt.slice(opt.indexOf('=') + 1);
      } else if (/^http-referrer=/i.test(opt)) {
        currentHeaders['Referer'] = opt.slice(opt.indexOf('=') + 1);
      }
    } else if (line.startsWith('#')) {
      continue;
    } else if (/^https?:\/\//i.test(line)) {
      if (currentName) {
        const category = classifyLiveTvCategory(currentName, currentGroup, currentLang);
        const langCode =
          TamilLanguageDetector.normalizeLanguageCode(currentLang) ??
          (category.startsWith('Tamil') ? 'ta' : null);
        channels.push({
          id: `ch_${quickHash(`${playlistId}:${currentName}:${line}`)}`,
          name: currentName,
          groupTitle: currentGroup || category,
          category,
          logoUrl: currentLogo,
          streamUrl: line,
          headers: { ...currentHeaders },
          language: langCode,
          isFavorite: false,
          playlistId,
          epgChannelId: currentEpgId,
        });
      }
      currentName = '';
      currentGroup = '';
      currentLogo = null;
      currentEpgId = null;
      currentLang = null;
      currentHeaders = {};
    }
  }
  return channels;
}

function decodeXml(s: string): string {
  return s
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'");
}

function parseXmlTvTime(raw: string): number | null {
  const m = /^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})(?:\s*([+-]\d{4}))?/.exec(raw.trim());
  if (!m) return null;
  const [, yr, mo, dy, hr, mi, sc, tz = '+0000'] = m;
  const tzIso = `${tz.slice(0, 3)}:${tz.slice(3, 5)}`;
  const ms = Date.parse(`${yr}-${mo}-${dy}T${hr}:${mi}:${sc}${tzIso}`);
  return Number.isNaN(ms) ? null : ms;
}

export function parseXmlTvEpg(xml: string, maxPrograms = 4000): EpgProgram[] {
  const progRegex = /<programme\s+[^>]*start="([^"]+)"\s+stop="([^"]+)"\s+channel="([^"]+)"[^>]*>([\s\S]*?)<\/programme>/gi;
  const titleRegex = /<title[^>]*>([\s\S]*?)<\/title>/i;
  const descRegex = /<desc[^>]*>([\s\S]*?)<\/desc>/i;
  const catRegex = /<category[^>]*>([\s\S]*?)<\/category>/i;

  const results: EpgProgram[] = [];
  let match: RegExpExecArray | null;
  while ((match = progRegex.exec(xml)) !== null) {
    if (results.length >= maxPrograms) break;
    const startEpochMs = parseXmlTvTime(match[1]);
    const endEpochMs = parseXmlTvTime(match[2]);
    if (startEpochMs == null || endEpochMs == null) continue;
    const inner = match[4];
    const title = decodeXml(titleRegex.exec(inner)?.[1] ?? '').trim();
    if (!title) continue;
    const description = decodeXml(descRegex.exec(inner)?.[1] ?? '').trim();
    const category = decodeXml(catRegex.exec(inner)?.[1] ?? '').trim() || null;
    results.push({
      channelId: match[3],
      title,
      description,
      startEpochMs,
      endEpochMs,
      category,
    });
  }
  return results;
}
