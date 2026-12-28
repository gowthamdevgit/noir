const BLOCKED_SCHEMES = new Set(['file:', 'content:', 'javascript:', 'data:', 'intent:', 'android-app:']);

export const UrlValidator = {
  normalizeExtensionUrl(raw: string): string {
    const trimmed = raw.trim();
    if (/^stremio:\/\//i.test(trimmed)) {
      return `https://${trimmed.replace(/^stremio:\/\//i, '')}`;
    }
    if (/^nuvio:\/\//i.test(trimmed)) {
      return `https://${trimmed.replace(/^nuvio:\/\//i, '')}`;
    }
    return trimmed;
  },

  isValidHttpUrl(raw: string, requireHttps = false): boolean {
    try {
      const normalized = this.normalizeExtensionUrl(raw);
      const u = new URL(normalized);
      if (BLOCKED_SCHEMES.has(u.protocol)) return false;
      if (requireHttps && u.protocol !== 'https:') return false;
      if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
      return !!u.hostname;
    } catch {
      return false;
    }
  },

  isPrivateOrLocalHost(host: string): boolean {
    const lower = host.toLowerCase().replace(/^\[|\]$/g, '');
    if (lower === 'localhost' || lower.endsWith('.local') || lower.endsWith('.internal')) return true;
    if (lower === '127.0.0.1' || lower === '::1' || lower === '0.0.0.0') return true;
    if (lower.startsWith('10.') || lower.startsWith('192.168.') || lower.startsWith('169.254.')) return true;
    const match172 = /^172\.(\d{1,3})\./.exec(lower);
    if (match172) {
      const second = Number(match172[1]);
      if (second >= 16 && second <= 31) return true;
    }
    return false;
  },

  baseUrlWithoutManifest(raw: string): string {
    const normalized = this.normalizeExtensionUrl(raw).trim();
    try {
      const u = new URL(normalized);
      const cleanPath = u.pathname
        .replace(/\/+$/, '')
        .replace(/\/manifest\.json$/i, '')
        .replace(/\/repo\.json$/i, '')
        .replace(/\/+$/, '');
      return `${u.origin}${cleanPath}`;
    } catch {
      return normalized
        .replace(/[?#].*$/, '')
        .replace(/\/+$/, '')
        .replace(/\/manifest\.json$/i, '')
        .replace(/\/repo\.json$/i, '')
        .replace(/\/+$/, '');
    }
  },

  normalizeManifestUrl(raw: string): string {
    const http = this.normalizeExtensionUrl(raw).trim();
    if (/\/manifest\.json(?:[?#]|$)/i.test(http)) return http;
    return `${http.replace(/\/+$/, '')}/manifest.json`;
  },
};
