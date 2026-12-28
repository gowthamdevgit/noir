export const TimeFormatters = {
  formatIstDateTime(epochMs: number): string {
    try {
      const fmt = new Intl.DateTimeFormat('en-IN', {
        timeZone: 'Asia/Kolkata',
        day: '2-digit',
        month: 'short',
        hour: '2-digit',
        minute: '2-digit',
        hour12: true,
      });
      return `${fmt.format(new Date(epochMs))} IST`;
    } catch {
      return new Date(epochMs).toLocaleString();
    }
  },

  formatIstTime(epochMs: number): string {
    try {
      const fmt = new Intl.DateTimeFormat('en-IN', {
        timeZone: 'Asia/Kolkata',
        hour: '2-digit',
        minute: '2-digit',
        hour12: true,
      });
      return `${fmt.format(new Date(epochMs))} IST`;
    } catch {
      return new Date(epochMs).toLocaleTimeString();
    }
  },

  formatDurationMinutes(minutes?: number | null): string {
    if (!minutes || minutes <= 0) return '';
    const h = Math.floor(minutes / 60);
    const m = minutes % 60;
    if (h > 0 && m > 0) return `${h}h ${m}m`;
    if (h > 0) return `${h}h`;
    return `${m}m`;
  },

  formatPlayerTimestamp(ms: number): string {
    const totalSeconds = Math.max(0, Math.floor(ms / 1000));
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;
    const pad = (n: number) => String(n).padStart(2, '0');
    return hours > 0 ? `${hours}:${pad(minutes)}:${pad(seconds)}` : `${pad(minutes)}:${pad(seconds)}`;
  },

  formatRelativeTime(epochMs?: number | null, nowMs = Date.now()): string {
    if (!epochMs || epochMs <= 0) return 'Never';
    const diffSec = Math.max(0, Math.floor((nowMs - epochMs) / 1000));
    if (diffSec < 60) return 'Just now';
    if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
    if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
    return `${Math.floor(diffSec / 86400)}d ago`;
  },

  formatBytes(bytes?: number | null): string {
    if (!bytes || bytes <= 0) return '';
    const kb = 1024;
    const mb = kb * 1024;
    const gb = mb * 1024;
    if (bytes >= gb) return `${(bytes / gb).toFixed(2)} GB`;
    if (bytes >= mb) return `${(bytes / mb).toFixed(1)} MB`;
    if (bytes >= kb) return `${Math.round(bytes / kb)} KB`;
    return `${bytes} B`;
  },
};
