import { ExtensionKind } from '@/models/types';
import { UrlValidator } from './urlValidator';

export const ExtensionClassifier = {
  classifyUrl(rawUrl: string): ExtensionKind {
    const lower = rawUrl.trim().toLowerCase();
    if (lower.startsWith('stremio://')) return ExtensionKind.STREMIO_ADDON;
    if (lower.endsWith('.m3u') || lower.endsWith('.m3u8') || lower.includes('playlist')) {
      return ExtensionKind.M3U_PLAYLIST;
    }
    if (lower.endsWith('.xml') || lower.includes('xmltv') || lower.includes('epg')) {
      return ExtensionKind.XMLTV_EPG;
    }
    if (lower.endsWith('/repo.json')) return ExtensionKind.SKYS_REPO;
    if (lower.includes('cloudstream') || lower.endsWith('plugins.json')) {
      return ExtensionKind.CLOUDSTREAM_COMPAT;
    }
    if (lower.includes('opensubtitles') || lower.includes('subtitles')) {
      return ExtensionKind.SUBTITLE_ADDON;
    }
    if (lower.includes('nuvio')) return ExtensionKind.NUVIO_REPO;
    return ExtensionKind.STREMIO_ADDON;
  },

  classifyPayload(rawText: string, sourceUrl: string): ExtensionKind {
    const trimmed = rawText.trimStart();
    if (/^#EXTM3U/i.test(trimmed)) return ExtensionKind.M3U_PLAYLIST;
    if (trimmed.startsWith('<tv') || trimmed.includes('<programme')) return ExtensionKind.XMLTV_EPG;
    try {
      const obj = JSON.parse(trimmed) as Record<string, unknown>;
      if ('scrapers' in obj) return ExtensionKind.NUVIO_REPO;
      if ('plugins' in obj && 'manifestVersion' in obj) return ExtensionKind.SKYS_REPO;
      if ('pluginLists' in obj) return ExtensionKind.CLOUDSTREAM_COMPAT;
      if ('resources' in obj || 'catalogs' in obj) {
        const res = Array.isArray(obj.resources)
          ? obj.resources.map((r) => (typeof r === 'string' ? r : (r as { name?: string })?.name ?? ''))
          : [];
        if (res.length === 1 && res[0].toLowerCase() === 'subtitles') {
          return ExtensionKind.SUBTITLE_ADDON;
        }
        return ExtensionKind.STREMIO_ADDON;
      }
      if ('plugins' in obj) return ExtensionKind.SKYS_REPO;
    } catch {
      // fall through
    }
    return this.classifyUrl(sourceUrl);
  },

  canonicalizeForDuplicateCheck(rawUrl: string): string {
    return UrlValidator.normalizeExtensionUrl(rawUrl).trim().replace(/\/+$/, '').toLowerCase();
  },

  isDuplicate(
    candidateUrl: string,
    candidateId: string | null | undefined,
    existingUrls: string[],
    existingIds: string[]
  ): boolean {
    const norm = this.canonicalizeForDuplicateCheck(candidateUrl);
    if (existingUrls.some((u) => this.canonicalizeForDuplicateCheck(u) === norm)) return true;
    if (candidateId && existingIds.some((id) => id.toLowerCase() === candidateId.toLowerCase())) return true;
    return false;
  },
};
