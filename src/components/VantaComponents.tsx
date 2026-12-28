import React, { useEffect, useState } from 'react';
import {
  Bookmark,
  Check,
  ChevronRight,
  Compass,
  Film,
  Home,
  Library,
  Play,
  Radio,
  Star,
  User,
  AlertCircle,
  RefreshCw,
} from 'lucide-react';
import {
  AudioVerificationState,
  MediaItem,
  audioVerificationBadgeLabel,
  getDisplayYear,
  getPrimaryRating,
  hasVerifiedTamilAudio,
} from '@/models/types';
import { AppRoute, useApp } from '@/state/AppContext';

// ---------- Badges ----------

export const MediaBadge: React.FC<{
  text: string;
  accent?: boolean;
  tone?: 'default' | 'accent' | 'success' | 'warning' | 'muted';
  className?: string;
}> = ({ text, accent = false, tone, className = '' }) => {
  const resolved = tone ?? (accent ? 'accent' : 'default');
  const styles: Record<string, string> = {
    accent:
      'bg-[var(--vanta-accent-soft)] text-[var(--vanta-accent)] border border-[var(--vanta-accent)]/40',
    success: 'bg-emerald-500/15 text-emerald-400 border border-emerald-500/35',
    warning: 'bg-amber-500/15 text-amber-400 border border-amber-500/35',
    muted: 'bg-white/5 text-zinc-400 border border-white/10',
    default: 'bg-black/70 text-white border border-white/15 backdrop-blur-sm',
  };
  return (
    <span
      className={`inline-flex items-center px-1.5 py-0.5 text-[10px] font-semibold tracking-wider uppercase rounded-[5px] leading-none whitespace-nowrap ${styles[resolved]} ${className}`}
    >
      {text}
    </span>
  );
};

export const TamilAudioBadge: React.FC<{ state: AudioVerificationState }> = ({ state }) => {
  if (state === AudioVerificationState.NOT_TAMIL) return null;
  const label = audioVerificationBadgeLabel(state);
  if (!label) return null;
  const isVerified =
    state === AudioVerificationState.VERIFIED_ORIGINAL_TAMIL ||
    state === AudioVerificationState.VERIFIED_DUBBED_TAMIL;
  return <MediaBadge text={label} tone={isVerified ? 'accent' : 'muted'} />;
};

// ---------- Section Header ----------

export const VantaSectionHeader: React.FC<{
  title: string;
  subtitle?: string;
  actionLabel?: string;
  onAction?: () => void;
}> = ({ title, subtitle, actionLabel, onAction }) => (
  <div className="flex items-end justify-between gap-3 px-4 md:px-6 mb-3">
    <div className="min-w-0">
      <h2 className="font-display text-[17px] md:text-[19px] font-semibold tracking-tight text-white truncate">
        {title}
      </h2>
      {subtitle && <p className="text-xs text-zinc-500 mt-0.5 truncate">{subtitle}</p>}
    </div>
    {actionLabel && onAction && (
      <button
        type="button"
        onClick={onAction}
        className="shrink-0 inline-flex items-center gap-0.5 text-xs font-medium text-zinc-400 hover:text-[var(--vanta-accent)] transition-colors cursor-pointer"
      >
        {actionLabel}
        <ChevronRight className="w-3.5 h-3.5" />
      </button>
    )}
  </div>
);

// ---------- Poster Image with Clean Fallback ----------

export const NoirImage: React.FC<{
  src?: string | null;
  alt: string;
  className?: string;
  fallbackLabel?: string;
}> = ({ src, alt, className = '', fallbackLabel }) => {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [src]);

  if (!src || failed) {
    return (
      <div
        className={`flex flex-col items-center justify-center bg-gradient-to-br from-[#19191f] via-[#111115] to-[#0a0a0c] text-zinc-600 p-3 text-center select-none ${className}`}
      >
        <Film className="w-6 h-6 mb-1.5 opacity-60" />
        {fallbackLabel && (
          <span className="text-[11px] font-medium text-zinc-500 line-clamp-2 leading-tight">
            {fallbackLabel}
          </span>
        )}
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={alt}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={`object-cover ${className}`}
    />
  );
};

// ---------- Poster Card ----------

export const VantaPosterCard: React.FC<{
  item: MediaItem;
  onClick: (item: MediaItem) => void;
  progressFraction?: number;
  subtitle?: string;
  compact?: boolean;
  landscape?: boolean;
  className?: string;
}> = ({ item, onClick, progressFraction, subtitle, compact = false, landscape = false, className = '' }) => {
  const { settings } = useApp();
  const rating = getPrimaryRating(item);
  const year = getDisplayYear(item);
  const radius = settings.posterCornersRounded ? 'rounded-xl' : 'rounded-sm';
  const motion =
    settings.posterAnimationEnabled && !settings.reducedMotionEnabled
      ? 'transition-transform duration-200 hover:-translate-y-1 hover:border-white/25'
      : '';

  return (
    <button
      type="button"
      onClick={() => onClick(item)}
      className={`group text-left shrink-0 cursor-pointer focus:outline-none focus-visible:ring-2 focus-visible:ring-[var(--vanta-accent)] ${
        landscape
          ? 'w-[228px] sm:w-[252px] md:w-[268px]'
          : compact
          ? 'w-[128px] sm:w-[140px]'
          : 'w-[142px] sm:w-[158px] md:w-[168px]'
      } ${className}`}
    >
      <div
        className={`relative ${landscape ? 'aspect-video' : 'aspect-[2/3]'} w-full overflow-hidden bg-[#131316] border border-[#26262B] ${radius} ${motion}`}
      >
        <NoirImage
          src={item.posterUrl || item.backdropUrl}
          alt={item.title}
          fallbackLabel={item.title}
          className="w-full h-full"
        />

        {/* Top gradient scrim for legibility */}
        <div className="pointer-events-none absolute inset-x-0 top-0 h-14 bg-gradient-to-b from-black/75 to-transparent" />

        {/* Top-left badges */}
        <div className="absolute top-2 left-2 flex flex-wrap gap-1 max-w-[82%]">
          {item.isLive && (
            <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded-[5px] bg-[var(--vanta-accent)] text-white text-[9px] font-bold tracking-wider uppercase leading-none">
              <span className="w-1.5 h-1.5 rounded-full bg-white noir-dot-pulse" />
              LIVE
            </span>
          )}
          {hasVerifiedTamilAudio(item) && <TamilAudioBadge state={item.audioVerification} />}
          {item.is4kVerified && <MediaBadge text="4K" />}
          {item.isHdrVerified && <MediaBadge text="HDR" />}
        </div>

        {/* Top-right rating */}
        {rating != null && rating > 0 && (
          <div className="absolute top-2 right-2 inline-flex items-center gap-0.5 px-1.5 py-0.5 rounded-[5px] bg-black/75 border border-white/15 backdrop-blur-sm">
            <Star className="w-2.5 h-2.5 fill-amber-400 text-amber-400" />
            <span className="text-[10px] font-mono font-semibold text-white leading-none">
              {rating.toFixed(1)}
            </span>
          </div>
        )}

        {/* Resume progress bar */}
        {progressFraction != null && progressFraction > 0 && (
          <div className="absolute inset-x-0 bottom-0 h-1 bg-white/15">
            <div
              className="h-full bg-[var(--vanta-accent)] transition-all"
              style={{ width: `${Math.min(100, Math.max(4, progressFraction * 100))}%` }}
            />
          </div>
        )}

        {/* Subtle play hover affordance */}
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-black/0 group-hover:bg-black/30 transition-colors">
          <div className="w-10 h-10 rounded-full bg-[var(--vanta-accent)] text-white flex items-center justify-center opacity-0 scale-90 group-hover:opacity-100 group-hover:scale-100 transition-all shadow-lg">
            <Play className="w-4 h-4 fill-white ml-0.5" />
          </div>
        </div>
      </div>

      <div className="mt-2 px-0.5">
        <p className="text-[13px] font-medium text-white truncate leading-snug group-hover:text-[var(--vanta-accent)] transition-colors">
          {item.title}
        </p>
        <p className="text-[11px] text-zinc-500 truncate mt-0.5">
          {subtitle || [year, item.sourceName].filter(Boolean).join(' · ') || item.type.toUpperCase()}
        </p>
      </div>
    </button>
  );
};

// ---------- Hero Carousel ----------

export const CinematicHeroCard: React.FC<{
  items: MediaItem[];
  onOpenDetails: (item: MediaItem) => void;
  onPlayNow: (item: MediaItem) => void;
}> = ({ items, onOpenDetails, onPlayNow }) => {
  const { isInWatchlist, toggleWatchlist } = useApp();
  const [index, setIndex] = useState(0);

  useEffect(() => {
    if (items.length <= 1) return;
    const id = window.setInterval(() => {
      setIndex((prev) => (prev + 1) % items.length);
    }, 7000);
    return () => window.clearInterval(id);
  }, [items.length]);

  if (items.length === 0) return null;
  const safeIndex = index % items.length;
  const active = items[safeIndex];
  const rating = getPrimaryRating(active);
  const year = getDisplayYear(active);
  const saved = isInWatchlist(active.id);

  return (
    <div className="relative mx-4 md:mx-6 mt-2 rounded-2xl overflow-hidden border border-[#26262B] bg-[#0B0B0D]">
      <div className="relative h-[380px] sm:h-[430px] md:h-[470px] w-full">
        <NoirImage
          src={active.backdropUrl || active.posterUrl}
          alt={active.title}
          fallbackLabel={active.title}
          className="w-full h-full object-cover object-center"
        />

        {/* Editorial AMOLED scrims */}
        <div className="absolute inset-0 bg-gradient-to-t from-black via-black/45 to-black/15" />
        <div className="absolute inset-0 bg-gradient-to-r from-black/90 via-black/35 to-transparent" />

        {/* Content */}
        <div className="absolute inset-x-0 bottom-0 p-5 sm:p-7 md:p-9 max-w-2xl">
          <div className="flex flex-wrap items-center gap-1.5 mb-2.5">
            {active.isLive && (
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-[5px] bg-[var(--vanta-accent)] text-white text-[10px] font-bold tracking-wider uppercase">
                <span className="w-1.5 h-1.5 rounded-full bg-white noir-dot-pulse" />
                LIVE
              </span>
            )}
            <TamilAudioBadge state={active.audioVerification} />
            {rating != null && rating > 0 && (
              <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded-[5px] bg-black/75 border border-white/15 text-[11px] font-mono font-semibold text-white">
                <Star className="w-3 h-3 fill-amber-400 text-amber-400" />
                {rating.toFixed(1)}
              </span>
            )}
            {year && <MediaBadge text={year} />}
            {active.sourceName && <MediaBadge text={active.sourceName} tone="muted" />}
          </div>

          <button
            type="button"
            onClick={() => onOpenDetails(active)}
            className="text-left cursor-pointer group"
          >
            <h1 className="font-display text-2xl sm:text-3xl md:text-4xl font-bold tracking-tight text-white leading-[1.08] group-hover:text-[var(--vanta-accent)] transition-colors line-clamp-2">
              {active.title}
            </h1>
          </button>

          {active.genres && active.genres.length > 0 && (
            <p className="text-xs text-zinc-300 mt-2 font-medium tracking-wide">
              {active.genres.slice(0, 4).join('  ·  ')}
            </p>
          )}

          {active.overview && (
            <p className="text-[13px] sm:text-sm text-zinc-300/90 mt-2.5 line-clamp-2 max-w-xl leading-relaxed">
              {active.overview}
            </p>
          )}

          <div className="flex flex-wrap items-center gap-2.5 mt-5">
            <button
              type="button"
              onClick={() => onPlayNow(active)}
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold hover:brightness-110 active:scale-[0.98] transition-all cursor-pointer shadow-lg"
            >
              <Play className="w-4 h-4 fill-white" />
              Watch Now
            </button>
            <button
              type="button"
              onClick={() => onOpenDetails(active)}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-white/10 hover:bg-white/15 border border-white/15 text-white text-sm font-medium backdrop-blur-sm transition-colors cursor-pointer"
            >
              Details
            </button>
            <button
              type="button"
              onClick={() => toggleWatchlist(active)}
              aria-label={saved ? 'Remove from watchlist' : 'Add to watchlist'}
              className={`inline-flex items-center justify-center w-10 h-10 rounded-xl border transition-colors cursor-pointer backdrop-blur-sm ${
                saved
                  ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-[var(--vanta-accent)]'
                  : 'bg-white/10 border-white/15 text-white hover:bg-white/15'
              }`}
            >
              {saved ? <Check className="w-4 h-4" /> : <Bookmark className="w-4 h-4" />}
            </button>
          </div>
        </div>

        {/* Dot indicators */}
        {items.length > 1 && (
          <div className="absolute bottom-5 right-5 flex items-center gap-1.5">
            {items.map((it, idx) => (
              <button
                key={it.id}
                type="button"
                aria-label={`Slide ${idx + 1}`}
                onClick={() => setIndex(idx)}
                className={`h-1.5 rounded-full transition-all cursor-pointer ${
                  idx === safeIndex
                    ? 'w-6 bg-[var(--vanta-accent)]'
                    : 'w-1.5 bg-white/35 hover:bg-white/60'
                }`}
              />
            ))}
          </div>
        )}
      </div>
    </div>
  );
};

// ---------- Skeleton Poster Row ----------

export const SkeletonPosterRow: React.FC<{ title?: string }> = ({ title }) => (
  <div className="px-4 md:px-6 py-2">
    {title ? (
      <p className="font-display text-[17px] font-semibold text-zinc-700 mb-3">{title}</p>
    ) : (
      <div className="h-5 w-44 rounded noir-skeleton mb-3" />
    )}
    <div className="flex gap-3 overflow-hidden">
      {Array.from({ length: 7 }).map((_, i) => (
        <div key={i} className="shrink-0 w-[142px] sm:w-[158px]">
          <div className="aspect-[2/3] w-full rounded-xl noir-skeleton border border-[#1a1a1f]" />
          <div className="h-3.5 w-4/5 rounded noir-skeleton mt-2" />
          <div className="h-2.5 w-1/2 rounded noir-skeleton mt-1.5" />
        </div>
      ))}
    </div>
  </div>
);

// ---------- Empty & Error States ----------

export const VantaEmptyState: React.FC<{
  icon?: React.ReactNode;
  title: string;
  description: string;
  actionLabel?: string;
  onAction?: () => void;
}> = ({ icon, title, description, actionLabel, onAction }) => (
  <div className="flex flex-col items-center justify-center text-center px-6 py-16 border border-dashed border-[#26262B] rounded-2xl bg-[#0B0B0D]/60">
    {icon && (
      <div className="w-12 h-12 rounded-2xl bg-[#131316] border border-[#26262B] flex items-center justify-center text-zinc-400 mb-4">
        {icon}
      </div>
    )}
    <h3 className="font-display text-base font-semibold text-white">{title}</h3>
    <p className="text-sm text-zinc-400 mt-1.5 max-w-md leading-relaxed">{description}</p>
    {actionLabel && onAction && (
      <button
        type="button"
        onClick={onAction}
        className="mt-5 px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold hover:brightness-110 transition cursor-pointer"
      >
        {actionLabel}
      </button>
    )}
  </div>
);

export const VantaErrorBanner: React.FC<{
  message: string;
  onRetry?: () => void;
  compact?: boolean;
}> = ({ message, onRetry, compact = false }) => (
  <div
    className={`flex items-center justify-between gap-3 rounded-xl bg-[#1A1013] border border-[var(--vanta-accent)]/35 text-zinc-200 ${
      compact ? 'px-3.5 py-2.5 text-xs' : 'px-4 py-3.5 text-sm'
    }`}
  >
    <div className="flex items-center gap-2.5 min-w-0">
      <AlertCircle className="w-4 h-4 text-[var(--vanta-accent)] shrink-0" />
      <span className="truncate">{message}</span>
    </div>
    {onRetry && (
      <button
        type="button"
        onClick={onRetry}
        className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-white/10 hover:bg-white/15 text-xs font-medium text-white transition cursor-pointer"
      >
        <RefreshCw className="w-3 h-3" />
        Retry
      </button>
    )}
  </div>
);

// ---------- Floating Bottom Navigation ----------

const NAV_ITEMS: Array<{ route: AppRoute; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { route: 'home', label: 'Home', icon: Home },
  { route: 'explore', label: 'Explore', icon: Compass },
  { route: 'live', label: 'Live', icon: Radio },
  { route: 'library', label: 'Library', icon: Library },
  { route: 'profile', label: 'Profile', icon: User },
];

export const FloatingBottomNavBar: React.FC<{
  activeRoute: AppRoute;
  onSelect: (route: AppRoute) => void;
}> = ({ activeRoute, onSelect }) => (
  <nav
    aria-label="Primary navigation"
    className="fixed bottom-4 left-1/2 -translate-x-1/2 z-40 w-[calc(100%-24px)] max-w-[440px]"
  >
    <div className="flex items-center justify-between px-2 py-1.5 rounded-2xl bg-[#0B0B0D]/92 backdrop-blur-xl border border-[#26262B] shadow-[0_12px_40px_rgba(0,0,0,0.85)]">
      {NAV_ITEMS.map(({ route, label, icon: Icon }) => {
        const active = activeRoute === route;
        return (
          <button
            key={route}
            type="button"
            onClick={() => onSelect(route)}
            className={`relative flex flex-col items-center justify-center flex-1 py-2 px-1 rounded-xl transition-all cursor-pointer ${
              active ? 'text-[var(--vanta-accent)] bg-[var(--vanta-accent-soft)]' : 'text-zinc-500 hover:text-zinc-200'
            }`}
          >
            <Icon className="w-[19px] h-[19px]" />
            <span className="text-[10px] font-medium mt-1 leading-none">{label}</span>
          </button>
        );
      })}
    </div>
  </nav>
);

// ---------- Toggle Switch ----------

export const NoirSwitch: React.FC<{
  checked: boolean;
  onChange: (next: boolean) => void;
  label?: string;
}> = ({ checked, onChange, label }) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    aria-label={label}
    onClick={() => onChange(!checked)}
    className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors cursor-pointer ${
      checked
        ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)]'
        : 'bg-[#1A1A1F] border-[#303038]'
    }`}
  >
    <span
      className={`inline-block h-4 w-4 rounded-full bg-white transition-transform ${
        checked ? 'translate-x-6' : 'translate-x-1'
      }`}
    />
  </button>
);

// ---------- Modal Wrapper ----------

export const NoirModal: React.FC<{
  title: string;
  subtitle?: string;
  onClose: () => void;
  children: React.ReactNode;
  maxWidthClass?: string;
}> = ({ title, subtitle, onClose, children, maxWidthClass = 'max-w-lg' }) => (
  <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm">
    <div
      className={`w-full ${maxWidthClass} max-h-[88vh] flex flex-col rounded-2xl bg-[#0B0B0D] border border-[#26262B] shadow-2xl overflow-hidden`}
    >
      <div className="flex items-start justify-between gap-4 px-5 py-4 border-b border-[#26262B]">
        <div>
          <h3 className="font-display text-base font-semibold text-white">{title}</h3>
          {subtitle && <p className="text-xs text-zinc-400 mt-0.5">{subtitle}</p>}
        </div>
        <button
          type="button"
          onClick={onClose}
          className="text-zinc-400 hover:text-white text-sm px-2 py-1 rounded-lg hover:bg-white/10 transition cursor-pointer"
        >
          Close
        </button>
      </div>
      <div className="p-5 overflow-y-auto">{children}</div>
    </div>
  </div>
);
