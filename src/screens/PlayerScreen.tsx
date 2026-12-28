import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  Activity,
  AlertTriangle,
  Anchor,
  ArrowLeft,
  AudioWaveform,
  Captions,
  ExternalLink,
  Layers,
  Lock,
  Maximize,
  Minimize,
  Pause,
  PictureInPicture2,
  Play,
  RotateCcw,
  RotateCw,
  Sliders,
  Timer,
  Trash2,
  Unlock,
  Volume2,
  VolumeX,
} from 'lucide-react';
import {
  AspectRatioMode,
  AudioVerificationState,
  BUFFER_PROFILES,
  StreamFormat,
  StreamSource,
  VIDEO_COLOR_PRESETS,
  VideoColorPreset,
} from '@/models/types';
import { TimeFormatters } from '@/core/timeFormatters';
import {
  AudioSyncCoordinator,
  AudioSyncSnapshot,
  DEFAULT_AUDIO_SYNC_CONFIG,
  MANUAL_OFFSET_STEPS_MS,
  SyncAnchorPoint,
  buildAudioSyncKey,
  clampOffsetMs,
  formatAudioOffsetLabel,
  formatCompactOffsetStep,
} from '@/core/audioSyncController';
import {
  deleteAudioSyncConfig,
  loadAudioSyncConfig,
  saveAudioSyncConfig,
} from '@/core/storage';
import { UrlValidator } from '@/core/urlValidator';
import { useApp } from '@/state/AppContext';
import { useFirebase } from '@/firebase/FirebaseContext';

const SPEEDS = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 2, 2.5, 3];
const SLEEP_OPTIONS = [0, 15, 30, 45, 60, 90];

type PlaybackMode = 'direct' | 'proxy' | 'transcode';

interface ProbedAudioTrack {
  audioIndex: number;
  streamIndex: number;
  codec: string;
  channels: number;
  language: string;
  title: string;
}

function convertSrtToVtt(raw: string): string {
  if (raw.trimStart().startsWith('WEBVTT')) return raw;
  const converted = raw
    .replace(/\r+/g, '')
    .replace(/(\d{2}:\d{2}:\d{2}),(\d{3})/g, '$1.$2');
  return `WEBVTT\n\n${converted}`;
}

function buildProxyUrl(rawUrl: string, allowLan: boolean): string {
  const params = new URLSearchParams({ url: rawUrl });
  if (allowLan) params.set('allowLan', '1');
  return `/api/media?${params.toString()}`;
}

function buildTranscodeUrl(
  rawUrl: string,
  allowLan: boolean,
  startSec: number,
  audioIndex: number,
  copyVideo = false
): string {
  const params = new URLSearchParams({
    url: rawUrl,
    ss: String(Math.max(0, Math.floor(startSec))),
    audioIndex: String(Math.max(0, audioIndex)),
  });
  if (copyVideo) params.set('mode', 'copy');
  if (allowLan) params.set('allowLan', '1');
  return `/api/transcode?${params.toString()}`;
}

function isLikelyBrowserIncompatible(stream: StreamSource): boolean {
  if (stream.isLive) return false;
  if (stream.format === StreamFormat.MKV) return true;
  const url = (stream.url ?? '').toLowerCase();
  const text = `${stream.title} ${stream.videoCodec ?? ''} ${stream.audioCodec ?? ''} ${stream.rawDescription ?? ''}`.toLowerCase();
  if (/\.mkv(?:[?#]|$)/.test(url)) return true;
  if (/\b(hevc|x265|h\.?265|10bit|ddp|eac3|e-ac3|ac3|truehd|dts)\b/.test(text)) return true;
  return false;
}

function getSafeDurationMs(el: HTMLMediaElement | null, overrideSec = 0): number | null {
  if (overrideSec > 0 && Number.isFinite(overrideSec)) return Math.round(overrideSec * 1000);
  if (!el || !Number.isFinite(el.duration) || el.duration <= 0) return null;
  return Math.round(el.duration * 1000);
}

function isMediaReady(el: HTMLMediaElement | null): boolean {
  if (!el) return false;
  return el.readyState >= HTMLMediaElement.HAVE_CURRENT_DATA && !el.seeking;
}

function statusBadgeTone(status: AudioSyncSnapshot['status']): string {
  switch (status) {
    case 'SYNCHRONIZED':
      return 'text-emerald-400 bg-emerald-500/15 border-emerald-500/30';
    case 'SOFT_CORRECTING':
      return 'text-amber-300 bg-amber-500/15 border-amber-500/30';
    case 'HARD_RESYNCING':
    case 'BUFFERING_VIDEO':
    case 'BUFFERING_AUDIO':
    case 'INITIALIZING':
      return 'text-sky-300 bg-sky-500/15 border-sky-500/30';
    case 'OUT_OF_RANGE':
    case 'ERROR':
      return 'text-rose-300 bg-rose-500/15 border-rose-500/30';
    default:
      return 'text-zinc-300 bg-white/5 border-white/15';
  }
}

export const PlayerScreen: React.FC = () => {
  const {
    activePlayback,
    closePlayback,
    settings,
    updateSettings,
    savePlaybackProgress,
    fetchSubtitlesForTarget,
    showToast,
  } = useApp();
  const { pushAudioMapping } = useFirebase();

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const audioSourceRef = useRef<HTMLVideoElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const externalHlsRef = useRef<Hls | null>(null);
  const coordinatorRef = useRef<AudioSyncCoordinator | null>(null);
  const hideTimerRef = useRef<number | null>(null);
  const subObjectUrlRef = useRef<string | null>(null);
  const userMutedRef = useRef(false);
  const externalAudioActiveRef = useRef(false);
  const lastTapRef = useRef<{ time: number; side: 'left' | 'right' } | null>(null);
  const scrubbingRef = useRef(false);
  const playbackModeRef = useRef<PlaybackMode>('direct');
  const transcodeBaseSecRef = useRef(0);
  const probedDurationSecRef = useRef(0);
  const resumeAppliedRef = useRef(false);

  const [currentStream, setCurrentStream] = useState<StreamSource | null>(activePlayback?.stream ?? null);
  const [externalAudioStream, setExternalAudioStream] = useState<StreamSource | null>(
    activePlayback?.externalAudioStream ?? null
  );
  const [playbackMode, setPlaybackMode] = useState<PlaybackMode>('direct');
  const [transcodeBaseSec, setTranscodeBaseSec] = useState(0);
  const [transcodeSeekNonce, setTranscodeSeekNonce] = useState(0);
  const [embeddedAudioIndex, setEmbeddedAudioIndex] = useState(0);
  const [probedTracks, setProbedTracks] = useState<ProbedAudioTrack[]>([]);
  const [probedVideoCodec, setProbedVideoCodec] = useState('');
  const [probedDurationSec, setProbedDurationSec] = useState(0);
  const [playing, setPlaying] = useState(true);
  const [muted, setMuted] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [scrubPreviewTime, setScrubPreviewTime] = useState<number | null>(null);
  const [duration, setDuration] = useState(0);
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [externalAudioError, setExternalAudioError] = useState<string | null>(null);
  const [controlsVisible, setControlsVisible] = useState(true);
  const [locked, setLocked] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [speed, setSpeed] = useState(1);
  const [aspectMode, setAspectMode] = useState<AspectRatioMode>(settings.aspectRatioMode);
  const [sleepMinutes, setSleepMinutes] = useState(0);
  const [showStats, setShowStats] = useState(false);
  const [drawer, setDrawer] = useState<
    'none' | 'sources' | 'audioSync' | 'color' | 'subtitles' | 'speed' | 'sleep'
  >('none');
  const [externalSubs, setExternalSubs] = useState<Array<{ id: string; label: string; url: string }>>([]);
  const [activeSubUrl, setActiveSubUrl] = useState<string | null>(null);

  const [audioOffsetMs, setAudioOffsetMs] = useState(0);
  const [syncAnchors, setSyncAnchors] = useState<SyncAnchorPoint[]>([]);
  const [customAudioUrl, setCustomAudioUrl] = useState('');
  const [anchorLabel, setAnchorLabel] = useState('');
  const [syncSnapshot, setSyncSnapshot] = useState<AudioSyncSnapshot>({
    videoPositionMs: 0,
    audioPositionMs: 0,
    expectedAudioPositionMs: 0,
    driftMs: 0,
    offsetMs: 0,
    appliedOffsetMs: 0,
    seekGenerationId: 0,
    bufferingState: 'none',
    correctionMethod: 'none',
    playbackSpeed: 1,
    appliedAudioSpeed: 1,
    status: 'SINGLE_SOURCE',
    durationDiffMs: 0,
    durationMismatchWarning: null,
    outOfRange: 'none',
    isExternalAudioActive: false,
    userPaused: false,
  });

  const isExternalAudioActive = Boolean(externalAudioStream?.url);
  externalAudioActiveRef.current = isExternalAudioActive;
  playbackModeRef.current = playbackMode;
  transcodeBaseSecRef.current = transcodeBaseSec;
  probedDurationSecRef.current = probedDurationSec;

  const getMasterVideoTimeSec = useCallback(() => {
    const raw = videoRef.current?.currentTime ?? 0;
    return playbackModeRef.current === 'transcode' ? transcodeBaseSecRef.current + raw : raw;
  }, []);

  const syncStorageKey = useMemo(() => {
    if (!activePlayback || !currentStream) return '';
    return buildAudioSyncKey(
      activePlayback.media.id,
      activePlayback.episode?.seasonNumber ?? null,
      activePlayback.episode?.episodeNumber ?? null,
      currentStream.url || currentStream.id,
      externalAudioStream?.url || externalAudioStream?.id || 'source1_audio'
    );
  }, [activePlayback, currentStream, externalAudioStream]);

  // Reset mode & probe state when switching to a new stream
  useEffect(() => {
    const nextStream = activePlayback?.stream ?? null;
    setCurrentStream(nextStream);
    setExternalAudioStream(activePlayback?.externalAudioStream ?? null);
    setExternalAudioError(null);
    resumeAppliedRef.current = false;
    setProbedTracks([]);
    setProbedVideoCodec('');
    setProbedDurationSec(0);
    setEmbeddedAudioIndex(0);
    const resumeSec = Math.floor((activePlayback?.resumePositionMs ?? 0) / 1000);
    if (nextStream && isLikelyBrowserIncompatible(nextStream)) {
      setPlaybackMode('transcode');
      setTranscodeBaseSec(!activePlayback?.isLive && resumeSec > 5 ? resumeSec : 0);
    } else {
      setPlaybackMode('direct');
      setTranscodeBaseSec(0);
    }
    setCurrentTime(!activePlayback?.isLive && resumeSec > 5 ? resumeSec : 0);
    setDuration(0);
  }, [activePlayback?.stream?.id, activePlayback?.externalAudioStream?.id]);

  // Helper to change Source 1 stream manually inside player
  const switchSourceStream = useCallback((s: StreamSource) => {
    resumeAppliedRef.current = false;
    setProbedTracks([]);
    setProbedVideoCodec('');
    setProbedDurationSec(0);
    setEmbeddedAudioIndex(0);
    setTranscodeBaseSec(0);
    setCurrentTime(0);
    setDuration(0);
    setErrorMsg(null);
    setPlaybackMode(isLikelyBrowserIncompatible(s) ? 'transcode' : 'direct');
    setCurrentStream(s);
    setDrawer('none');
  }, []);

  // Create & manage AudioSyncCoordinator lifecycle
  useEffect(() => {
    const coordinator = new AudioSyncCoordinator(
      {
        getVideoPositionMs: () => Math.round(getMasterVideoTimeSec() * 1000),
        getAudioPositionMs: () => Math.round((audioSourceRef.current?.currentTime ?? 0) * 1000),
        getVideoDurationMs: () => getSafeDurationMs(videoRef.current, probedDurationSecRef.current),
        getAudioDurationMs: () => getSafeDurationMs(audioSourceRef.current),
        isVideoReady: () => isMediaReady(videoRef.current),
        isAudioReady: () => isMediaReady(audioSourceRef.current),
        isExternalAudioActive: () => externalAudioActiveRef.current,
        pauseVideo: () => {
          videoRef.current?.pause();
        },
        pauseAudio: () => {
          audioSourceRef.current?.pause();
        },
        playVideo: () => {
          const v = videoRef.current;
          if (!v) return;
          return v.play().catch(() => {});
        },
        playAudio: () => {
          const a = audioSourceRef.current;
          if (!a || !externalAudioActiveRef.current) return;
          return a.play().catch(() => {});
        },
        seekVideo: (posMs: number) => {
          const v = videoRef.current;
          if (!v) return;
          if (playbackModeRef.current === 'transcode') {
            const targetSec = Math.max(0, Math.floor(posMs / 1000));
            setTranscodeBaseSec(targetSec);
            transcodeBaseSecRef.current = targetSec;
            setCurrentTime(targetSec);
            setTranscodeSeekNonce((n) => n + 1);
            return;
          }
          const maxSec = Number.isFinite(v.duration) && v.duration > 0 ? v.duration : Number.POSITIVE_INFINITY;
          v.currentTime = Math.max(0, Math.min(maxSec, posMs / 1000));
        },
        seekAudio: (posMs: number) => {
          const a = audioSourceRef.current;
          if (!a || !externalAudioActiveRef.current) return;
          const maxSec = Number.isFinite(a.duration) && a.duration > 0 ? a.duration : Number.POSITIVE_INFINITY;
          a.currentTime = Math.max(0, Math.min(maxSec, posMs / 1000));
        },
        setVideoRate: (rate: number) => {
          if (videoRef.current) videoRef.current.playbackRate = rate;
        },
        setAudioRate: (rate: number) => {
          if (audioSourceRef.current) audioSourceRef.current.playbackRate = rate;
        },
        onSnapshot: (snap) => setSyncSnapshot(snap),
        onDebugLog: (msg) => {
          if (import.meta.env.DEV) {
            console.debug(msg);
          }
        },
      },
      {
        debugEnabled: Boolean(import.meta.env.DEV),
      }
    );

    coordinatorRef.current = coordinator;
    coordinator.start();

    return () => {
      coordinator.dispose();
      coordinatorRef.current = null;
    };
  }, [getMasterVideoTimeSec]);

  // Load saved per-content/episode/source audio sync config
  useEffect(() => {
    if (!syncStorageKey) {
      setAudioOffsetMs(DEFAULT_AUDIO_SYNC_CONFIG.offsetMs);
      setSyncAnchors([]);
      coordinatorRef.current?.setConfig(0, []);
      return;
    }
    const saved = loadAudioSyncConfig(syncStorageKey);
    const nextOffset = saved ? clampOffsetMs(saved.offsetMs) : 0;
    const nextAnchors = saved?.anchors ?? [];
    setAudioOffsetMs(nextOffset);
    setSyncAnchors(nextAnchors);
    coordinatorRef.current?.setConfig(nextOffset, nextAnchors);
  }, [syncStorageKey]);

  const applyAndPersistSyncConfig = useCallback(
    (nextOffsetMs: number, nextAnchors: SyncAnchorPoint[]) => {
      const clamped = clampOffsetMs(nextOffsetMs);
      setAudioOffsetMs(clamped);
      setSyncAnchors(nextAnchors);
      coordinatorRef.current?.setConfig(clamped, nextAnchors);
      if (syncStorageKey) {
        if (clamped === 0 && nextAnchors.length === 0) {
          deleteAudioSyncConfig(syncStorageKey);
        } else {
          saveAudioSyncConfig(syncStorageKey, {
            offsetMs: clamped,
            anchors: nextAnchors,
            updatedAtEpochMs: Date.now(),
          });
          if (activePlayback && currentStream && externalAudioStream) {
            pushAudioMapping({
              contentId: activePlayback.media.id,
              seasonNumber: activePlayback.episode?.seasonNumber ?? null,
              episodeNumber: activePlayback.episode?.episodeNumber ?? null,
              source1ProviderId: currentStream.providerId || 'source1',
              source2ProviderId: externalAudioStream.providerId || 'source2',
              selectedAudioLanguage: settings.preferredAudioLanguage,
              selectedSubtitleLanguage: settings.preferredSubtitleLanguage,
              config: {
                offsetMs: clamped,
                anchors: nextAnchors,
                updatedAtEpochMs: Date.now(),
              },
            });
          }
        }
      }
    },
    [syncStorageKey, activePlayback, currentStream, externalAudioStream, settings.preferredAudioLanguage, settings.preferredSubtitleLanguage, pushAudioMapping]
  );

  // Enforce strict single-audio-track discipline: mute Source 1 when Source 2 is active
  useEffect(() => {
    const video = videoRef.current;
    const audio = audioSourceRef.current;
    if (video) {
      video.muted = isExternalAudioActive ? true : userMutedRef.current;
    }
    if (audio) {
      audio.muted = userMutedRef.current;
    }
  }, [isExternalAudioActive]);

  // Probe media duration & embedded audio tracks when entering transcode mode
  useEffect(() => {
    if (playbackMode !== 'transcode' || !currentStream?.url) return;
    let cancelled = false;
    const params = new URLSearchParams({ url: currentStream.url });
    if (settings.allowLocalNetworkServers) params.set('allowLan', '1');

    fetch(`/api/probe-media?${params.toString()}`)
      .then((r) => (r.ok ? r.json() : null))
      .then(
        (
          info: {
            durationSec?: number;
            videoCodec?: string;
            audioTracks?: ProbedAudioTrack[];
          } | null
        ) => {
          if (cancelled || !info) return;
          if (info.durationSec && info.durationSec > 0) {
            setProbedDurationSec(info.durationSec);
            setDuration(info.durationSec);
          }
          if (info.videoCodec) {
            setProbedVideoCodec(info.videoCodec.toUpperCase());
          }
          if (Array.isArray(info.audioTracks)) {
            setProbedTracks(info.audioTracks);
          }
        }
      )
      .catch(() => {});

    return () => {
      cancelled = true;
    };
  }, [playbackMode, currentStream?.url, settings.allowLocalNetworkServers]);

  // Fetch optional subtitle addon tracks
  useEffect(() => {
    if (!activePlayback || activePlayback.isLive) return;
    fetchSubtitlesForTarget(activePlayback.media, activePlayback.episode)
      .then((list) => {
        const merged = [...(activePlayback.stream.subtitles ?? []), ...list];
        setExternalSubs(merged.map((s) => ({ id: s.id, label: `${s.label} (${s.sourceProvider})`, url: s.url })));
      })
      .catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activePlayback?.media.id, activePlayback?.episode?.id]);

  // Escalate playback mode on source failure (direct -> proxy -> transcode -> error)
  const handleSource1Failure = useCallback(
    (detail?: string) => {
      if (!currentStream?.url) {
        setErrorMsg(detail || 'No playable stream URL available.');
        setBuffering(false);
        return;
      }
      if (playbackModeRef.current === 'direct') {
        setPlaybackMode('proxy');
        setBuffering(true);
        setErrorMsg(null);
        showToast('Retrying via server media proxy…');
        return;
      }
      if (playbackModeRef.current === 'proxy' && !currentStream.isLive) {
        setPlaybackMode('transcode');
        setBuffering(true);
        setErrorMsg(null);
        showToast('Converting stream for browser playback…');
        return;
      }
      setErrorMsg(
        detail ||
          'This browser could not play this source even after proxy/transcode fallback. Try another source.'
      );
      setBuffering(false);
      coordinatorRef.current?.setInitializing(false);
    },
    [currentStream, showToast]
  );

  // Load Source 1 (master video) via Direct -> Proxy -> Live Server Transcode
  useEffect(() => {
    const video = videoRef.current;
    if (!video || !currentStream?.url) return;

    setErrorMsg(null);
    setBuffering(true);
    coordinatorRef.current?.setInitializing(true);
    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }

    const rawUrl = currentStream.url;
    const isHls =
      playbackMode !== 'transcode' &&
      (currentStream.format === StreamFormat.HLS || rawUrl.toLowerCase().includes('.m3u8'));

    const targetUrl =
      playbackMode === 'transcode'
        ? buildTranscodeUrl(rawUrl, settings.allowLocalNetworkServers, transcodeBaseSec, embeddedAudioIndex)
        : playbackMode === 'proxy'
        ? buildProxyUrl(rawUrl, settings.allowLocalNetworkServers)
        : rawUrl;

    const applyResumeAndPlay = () => {
      video.muted = externalAudioActiveRef.current ? true : userMutedRef.current;
      video.playbackRate = speed;
      const resumeMs = activePlayback?.resumePositionMs ?? 0;
      const resumeSec = resumeMs / 1000;
      if (
        !resumeAppliedRef.current &&
        playbackMode !== 'transcode' &&
        !activePlayback?.isLive &&
        resumeSec > 5 &&
        video.duration > resumeSec + 10
      ) {
        resumeAppliedRef.current = true;
        coordinatorRef.current?.setInitializing(false);
        coordinatorRef.current?.requestImmediateSeek(resumeMs);
      } else {
        resumeAppliedRef.current = true;
        coordinatorRef.current?.setInitializing(false);
        coordinatorRef.current?.playBoth();
      }
    };

    if (isHls && Hls.isSupported()) {
      const prof = BUFFER_PROFILES[settings.bufferProfile] ?? BUFFER_PROFILES.BALANCED;
      const hls = new Hls({
        enableWorker: true,
        maxBufferLength: Math.max(10, Math.round(prof.maxBufferMs / 1000)),
        maxMaxBufferLength: Math.max(20, Math.round((prof.maxBufferMs * 1.5) / 1000)),
      });
      hlsRef.current = hls;
      hls.loadSource(targetUrl);
      hls.attachMedia(video);
      hls.on(Hls.Events.MANIFEST_PARSED, applyResumeAndPlay);
      hls.on(Hls.Events.ERROR, (_e, data) => {
        if (data.fatal) {
          handleSource1Failure(`Playback error (${data.details || data.type}).`);
        }
      });
    } else {
      video.src = targetUrl;
      video.onloadedmetadata = applyResumeAndPlay;
      video.load();
    }

    return () => {
      video.onloadedmetadata = null;
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [
    currentStream?.url,
    playbackMode,
    transcodeSeekNonce,
    embeddedAudioIndex,
    settings.bufferProfile,
    settings.allowLocalNetworkServers,
  ]);

  // Load Source 2 (external audio) via dedicated HLS.js or native hidden media element
  useEffect(() => {
    const audio = audioSourceRef.current;
    if (!audio) return;

    if (externalHlsRef.current) {
      externalHlsRef.current.destroy();
      externalHlsRef.current = null;
    }
    setExternalAudioError(null);
    coordinatorRef.current?.setError(false);

    if (!externalAudioStream?.url) {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
      if (videoRef.current) {
        videoRef.current.muted = userMutedRef.current;
      }
      coordinatorRef.current?.setInitializing(false);
      return;
    }

    if (videoRef.current) {
      videoRef.current.muted = true;
    }
    audio.muted = userMutedRef.current;
    audio.playbackRate = speed;
    coordinatorRef.current?.setInitializing(true);

    const url = externalAudioStream.url;
    const isHls =
      externalAudioStream.format === StreamFormat.HLS ||
      url.toLowerCase().includes('.m3u8');

    const alignAndStart = () => {
      coordinatorRef.current?.setInitializing(false);
      coordinatorRef.current?.resyncAudioImmediately(true);
    };

    if (isHls && Hls.isSupported()) {
      const prof = BUFFER_PROFILES[settings.bufferProfile] ?? BUFFER_PROFILES.BALANCED;
      const hls = new Hls({
        enableWorker: true,
        maxBufferLength: Math.max(10, Math.round(prof.maxBufferMs / 1000)),
        maxMaxBufferLength: Math.max(20, Math.round((prof.maxBufferMs * 1.5) / 1000)),
        startLevel: 0,
      });
      externalHlsRef.current = hls;
      hls.loadSource(url);
      hls.attachMedia(audio);
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        if (hls.levels.length > 1) {
          hls.currentLevel = 0;
          hls.loadLevel = 0;
        }
        alignAndStart();
      });
      hls.on(Hls.Events.ERROR, (_e, data) => {
        if (data.fatal) {
          setExternalAudioError(`External audio failed (${data.details || data.type}).`);
          coordinatorRef.current?.setInitializing(false);
          coordinatorRef.current?.setError(true);
        }
      });
    } else {
      audio.src = url;
      audio.onloadedmetadata = alignAndStart;
    }

    return () => {
      audio.onloadedmetadata = null;
      if (externalHlsRef.current) {
        externalHlsRef.current.destroy();
        externalHlsRef.current = null;
      }
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [externalAudioStream?.url, settings.bufferProfile]);

  // Foreground/background lifecycle handling
  useEffect(() => {
    const onVisibility = () => {
      if (document.hidden) return;
      if (externalAudioActiveRef.current && !coordinatorRef.current?.isUserPaused()) {
        coordinatorRef.current?.resyncAudioImmediately(false);
      }
    };
    document.addEventListener('visibilitychange', onVisibility);
    return () => document.removeEventListener('visibilitychange', onVisibility);
  }, []);

  // Cleanup subtitle blob URL on unmount
  useEffect(() => {
    return () => {
      if (subObjectUrlRef.current) {
        URL.revokeObjectURL(subObjectUrlRef.current);
        subObjectUrlRef.current = null;
      }
    };
  }, []);

  // Save watch progress every 8s
  useEffect(() => {
    if (!activePlayback || activePlayback.isLive) return;
    const id = window.setInterval(() => {
      const totalDurSec = probedDurationSecRef.current || videoRef.current?.duration || 0;
      const effectiveSec = getMasterVideoTimeSec();
      if (!totalDurSec || Number.isNaN(totalDurSec) || effectiveSec < 3) return;
      savePlaybackProgress({
        mediaId: activePlayback.media.id,
        mediaType: activePlayback.media.type,
        title: activePlayback.media.title,
        posterUrl: activePlayback.media.posterUrl,
        backdropUrl: activePlayback.media.backdropUrl,
        seasonNumber: activePlayback.episode?.seasonNumber ?? null,
        episodeNumber: activePlayback.episode?.episodeNumber ?? null,
        episodeTitle: activePlayback.episode?.title ?? null,
        positionMs: Math.round(effectiveSec * 1000),
        durationMs: Math.round(totalDurSec * 1000),
      });
    }, 8000);
    return () => window.clearInterval(id);
  }, [activePlayback, savePlaybackProgress, getMasterVideoTimeSec]);

  // Sleep timer
  useEffect(() => {
    if (sleepMinutes <= 0) return;
    const id = window.setTimeout(() => {
      coordinatorRef.current?.pauseBoth();
      setSleepMinutes(0);
      showToast('Sleep timer paused playback');
    }, sleepMinutes * 60_000);
    return () => window.clearTimeout(id);
  }, [sleepMinutes, showToast]);

  const flushCurrentProgress = useCallback(() => {
    if (!activePlayback || activePlayback.isLive) return;
    const totalDurSec = probedDurationSecRef.current || videoRef.current?.duration || 0;
    const effectiveSec = getMasterVideoTimeSec();
    if (!totalDurSec || Number.isNaN(totalDurSec) || effectiveSec < 2) return;
    savePlaybackProgress(
      {
        mediaId: activePlayback.media.id,
        mediaType: activePlayback.media.type,
        title: activePlayback.media.title,
        posterUrl: activePlayback.media.posterUrl,
        backdropUrl: activePlayback.media.backdropUrl,
        seasonNumber: activePlayback.episode?.seasonNumber ?? null,
        episodeNumber: activePlayback.episode?.episodeNumber ?? null,
        episodeTitle: activePlayback.episode?.title ?? null,
        positionMs: Math.round(effectiveSec * 1000),
        durationMs: Math.round(totalDurSec * 1000),
      },
      true
    );
  }, [activePlayback, savePlaybackProgress, getMasterVideoTimeSec]);

  const togglePlayPause = useCallback(() => {
    const v = videoRef.current;
    if (!v || errorMsg) return;
    if (v.paused) {
      coordinatorRef.current?.playBoth();
    } else {
      coordinatorRef.current?.pauseBoth();
      flushCurrentProgress();
    }
  }, [errorMsg, flushCurrentProgress]);

  const toggleMute = useCallback(() => {
    const nextMuted = !userMutedRef.current;
    userMutedRef.current = nextMuted;
    setMuted(nextMuted);
    if (videoRef.current) {
      videoRef.current.muted = externalAudioActiveRef.current ? true : nextMuted;
    }
    if (audioSourceRef.current) {
      audioSourceRef.current.muted = nextMuted;
    }
  }, []);

  const seekBy = useCallback(
    (sec: number) => {
      if (!videoRef.current) return;
      const baseMs = Math.round(getMasterVideoTimeSec() * 1000);
      const effectiveDurSec =
        playbackModeRef.current === 'transcode' && probedDurationSecRef.current > 0
          ? probedDurationSecRef.current
          : duration;
      const maxMs = effectiveDurSec > 0 ? Math.round(effectiveDurSec * 1000) : Number.POSITIVE_INFINITY;
      const targetMs = Math.max(0, Math.min(maxMs, baseMs + Math.round(sec * 1000)));
      coordinatorRef.current?.requestImmediateSeek(targetMs);
      setCurrentTime(targetMs / 1000);
    },
    [duration, getMasterVideoTimeSec]
  );

  // Keyboard shortcuts
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA') return;
      if (!videoRef.current) return;
      if (e.key === ' ' || e.key === 'k') {
        e.preventDefault();
        togglePlayPause();
      } else if (e.key === 'ArrowRight') {
        seekBy(settings.seekDurationSeconds);
      } else if (e.key === 'ArrowLeft') {
        seekBy(-settings.seekDurationSeconds);
      } else if (e.key === 'm') {
        toggleMute();
      } else if (e.key === 'f') {
        toggleFullscreen();
      } else if (e.key === 'Escape' && drawer !== 'none') {
        setDrawer('none');
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [settings.seekDurationSeconds, drawer, togglePlayPause, seekBy, toggleMute]);

  // Auto-hide controls
  const bumpControls = () => {
    setControlsVisible(true);
    if (hideTimerRef.current) window.clearTimeout(hideTimerRef.current);
    hideTimerRef.current = window.setTimeout(() => {
      if (drawer === 'none' && playing && !errorMsg) setControlsVisible(false);
    }, 3600);
  };

  useEffect(() => {
    bumpControls();
    return () => {
      if (hideTimerRef.current) window.clearTimeout(hideTimerRef.current);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [playing, drawer, errorMsg]);

  const toggleFullscreen = () => {
    const el = containerRef.current;
    if (!el) return;
    if (!document.fullscreenElement) {
      el.requestFullscreen?.().then(() => setIsFullscreen(true)).catch(() => {});
    } else {
      document.exitFullscreen?.().then(() => setIsFullscreen(false)).catch(() => {});
    }
  };

  const togglePip = async () => {
    const video = videoRef.current;
    if (!video || !document.pictureInPictureEnabled) return;
    try {
      if (document.pictureInPictureElement) {
        await document.exitPictureInPicture();
      } else {
        await video.requestPictureInPicture();
      }
    } catch {
      showToast('Picture-in-Picture unavailable', 'error');
    }
  };

  const handleLoadLocalSubtitle = async (file: File) => {
    const text = await file.text();
    const vtt = convertSrtToVtt(text);
    if (subObjectUrlRef.current) URL.revokeObjectURL(subObjectUrlRef.current);
    const url = URL.createObjectURL(new Blob([vtt], { type: 'text/vtt' }));
    subObjectUrlRef.current = url;
    setActiveSubUrl(url);
    showToast(`Loaded subtitle: ${file.name}`, 'success');
  };

  const handleApplyCustomAudioUrl = () => {
    const trimmed = customAudioUrl.trim();
    if (!UrlValidator.isValidHttpUrl(trimmed)) {
      showToast('Enter a valid http:// or https:// audio stream URL', 'error');
      return;
    }
    const lower = trimmed.toLowerCase();
    const format = lower.includes('.m3u8')
      ? StreamFormat.HLS
      : lower.includes('.webm')
      ? StreamFormat.WEBM
      : StreamFormat.MP4;
    const customStream: StreamSource = {
      id: `custom_audio_${Date.now()}`,
      providerId: 'custom_external_audio',
      providerName: 'Custom External Audio',
      title: 'External Audio Track',
      url: trimmed,
      format,
      audioLanguages: [],
      audioVerification: AudioVerificationState.UNVERIFIED_HINT,
      isMultiAudio: false,
      isLive: Boolean(activePlayback?.isLive),
      isDirectHttps: trimmed.startsWith('https://'),
      hasSubtitles: false,
      subtitles: [],
      connectionStatus: 'Configured',
      stabilityScore: 0.7,
      rawDescription: 'Custom external audio source',
    };
    setExternalAudioStream(customStream);
    setCustomAudioUrl('');
    showToast('External audio source attached', 'success');
  };

  const handlePinAnchor = () => {
    if (!isExternalAudioActive) return;
    const videoMs = Math.round(getMasterVideoTimeSec() * 1000);
    const audioMs = Math.round((audioSourceRef.current?.currentTime ?? 0) * 1000);
    const newAnchor: SyncAnchorPoint = {
      id: `anchor_${Date.now()}`,
      videoPositionMs: videoMs,
      audioPositionMs: audioMs,
      label: anchorLabel.trim() || `Cut @ ${TimeFormatters.formatPlayerTimestamp(videoMs)}`,
    };
    const next = [...syncAnchors, newAnchor].sort((a, b) => a.videoPositionMs - b.videoPositionMs);
    applyAndPersistSyncConfig(audioOffsetMs, next);
    setAnchorLabel('');
    showToast('Sync anchor pinned', 'success');
  };

  const videoFilterCss = useMemo(() => {
    const ve = settings.videoEnhancement;
    const b = 1 + ve.brightness;
    const c = 1 + ve.contrast;
    const s = Math.max(0, 1 + ve.saturation);
    const sep = Math.max(0, ve.warmth * 0.6);
    return `brightness(${b.toFixed(2)}) contrast(${c.toFixed(2)}) saturate(${s.toFixed(2)}) sepia(${sep.toFixed(2)})`;
  }, [settings.videoEnhancement]);

  const objectFitClass =
    aspectMode === AspectRatioMode.FILL
      ? 'object-fill'
      : aspectMode === AspectRatioMode.ZOOM
      ? 'object-cover'
      : 'object-contain';

  if (!activePlayback || !currentStream) return null;

  const displayedTime = scrubPreviewTime ?? currentTime;
  const effectiveDuration =
    playbackMode === 'transcode' && probedDurationSec > 0 ? probedDurationSec : duration;
  const candidateAudioStreams = activePlayback.availableStreams.filter(
    (s) => s.id !== currentStream.id && Boolean(s.url)
  );
  const modeLabel =
    playbackMode === 'transcode'
      ? `Transcode${probedVideoCodec ? ` (${probedVideoCodec} → H.264)` : ' (H.264/AAC)'}`
      : playbackMode === 'proxy'
      ? 'Proxy Stream'
      : 'Direct';

  return (
    <div
      ref={containerRef}
      onMouseMove={bumpControls}
      className="fixed inset-0 z-50 bg-black select-none overflow-hidden"
    >
      {/* Source 1: Master Video Element (no forced crossOrigin so non-CORS servers play natively) */}
      <video
        ref={videoRef}
        className={`w-full h-full bg-black transition-[filter] duration-200 ${objectFitClass}`}
        style={{ filter: videoFilterCss }}
        playsInline
        onPlay={() => {
          setPlaying(true);
          if (!coordinatorRef.current?.isPerformingInternalSync()) {
            coordinatorRef.current?.setUserPaused(false);
            if (externalAudioActiveRef.current) {
              coordinatorRef.current?.playBoth();
            }
          }
        }}
        onPause={() => {
          setPlaying(false);
          if (!coordinatorRef.current?.isPerformingInternalSync()) {
            coordinatorRef.current?.setUserPaused(true);
            if (externalAudioActiveRef.current) {
              audioSourceRef.current?.pause();
            }
          }
        }}
        onWaiting={() => {
          setBuffering(true);
          coordinatorRef.current?.onVideoBufferingChange(true);
        }}
        onPlaying={() => {
          setBuffering(false);
          setErrorMsg(null);
          coordinatorRef.current?.notifyVideoReady();
        }}
        onCanPlay={() => {
          setBuffering(false);
          coordinatorRef.current?.notifyVideoReady();
        }}
        onSeeked={() => {
          if (playbackModeRef.current !== 'transcode') {
            coordinatorRef.current?.notifyVideoSeeked();
          }
        }}
        onVolumeChange={(e) => {
          if (!externalAudioActiveRef.current) {
            const m = (e.currentTarget as HTMLVideoElement).muted;
            userMutedRef.current = m;
            setMuted(m);
          }
        }}
        onTimeUpdate={(e) => {
          if (!scrubbingRef.current) {
            const raw = (e.currentTarget as HTMLVideoElement).currentTime;
            setCurrentTime(playbackModeRef.current === 'transcode' ? transcodeBaseSecRef.current + raw : raw);
          }
        }}
        onLoadedMetadata={(e) => {
          // Fragmented MP4 live transcodes report only buffered chunk length as video.duration.
          if (playbackModeRef.current === 'transcode') {
            if (probedDurationSecRef.current > 0) {
              setDuration(probedDurationSecRef.current);
            }
            return;
          }
          const d = (e.currentTarget as HTMLVideoElement).duration;
          if (Number.isFinite(d) && d > 0) {
            setDuration(d);
          }
        }}
        onError={() => {
          // Ignore spurious empty-src errors during teardown
          if (!videoRef.current?.getAttribute('src') && !hlsRef.current) return;
          handleSource1Failure();
        }}
        onClick={(e) => {
          if (locked || errorMsg) {
            bumpControls();
            return;
          }
          bumpControls();
          const rect = e.currentTarget.getBoundingClientRect();
          const side: 'left' | 'right' =
            e.clientX - rect.left < rect.width / 2 ? 'left' : 'right';
          const now = Date.now();
          if (
            lastTapRef.current &&
            lastTapRef.current.side === side &&
            now - lastTapRef.current.time < 280
          ) {
            lastTapRef.current = null;
            seekBy(side === 'left' ? -settings.seekDurationSeconds : settings.seekDurationSeconds);
            return;
          }
          lastTapRef.current = { time: now, side };
          togglePlayPause();
        }}
      >
        {activeSubUrl && <track kind="subtitles" src={activeSubUrl} default label="Subtitle" />}
      </video>

      {/* Source 2: Hidden External Audio Element */}
      <video
        ref={audioSourceRef}
        className="hidden"
        aria-hidden="true"
        playsInline
        preload="auto"
        onWaiting={() => coordinatorRef.current?.onAudioBufferingChange(true)}
        onPlaying={() => coordinatorRef.current?.notifyAudioReady()}
        onCanPlay={() => coordinatorRef.current?.notifyAudioReady()}
        onSeeked={() => coordinatorRef.current?.notifyAudioReady()}
        onError={() => {
          if (externalAudioActiveRef.current) {
            setExternalAudioError('External audio stream could not be loaded or decoded.');
            coordinatorRef.current?.setError(true);
          }
        }}
      />

      {/* Buffering indicator */}
      {buffering && !errorMsg && (
        <div className="pointer-events-none absolute inset-0 z-10 flex flex-col items-center justify-center gap-3">
          <div className="w-12 h-12 rounded-full border-2 border-white/15 border-t-[var(--vanta-accent)] animate-spin" />
          {playbackMode === 'transcode' && (
            <span className="px-3 py-1 rounded-full bg-black/75 border border-white/10 text-[11px] text-zinc-300">
              Converting stream for browser playback…
            </span>
          )}
        </div>
      )}

      {/* Playback error overlay (z-40 sits cleanly above all player controls) */}
      {errorMsg && (
        <div className="absolute inset-0 z-40 flex items-center justify-center bg-black/90 p-6">
          <div className="max-w-md w-full text-center p-6 rounded-2xl bg-[#131316] border border-[#26262B] shadow-2xl">
            <p className="font-display text-base font-semibold text-white">Playback Failed</p>
            <p className="text-xs text-zinc-400 mt-2 leading-relaxed">{errorMsg}</p>
            <div className="flex flex-wrap items-center justify-center gap-2 mt-5">
              {currentStream.url && !currentStream.isLive && playbackMode !== 'transcode' && (
                <button
                  type="button"
                  onClick={() => {
                    setErrorMsg(null);
                    setPlaybackMode('transcode');
                  }}
                  className="px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
                >
                  Try Transcode
                </button>
              )}
              {activePlayback.availableStreams.length > 1 && (
                <button
                  type="button"
                  onClick={() => {
                    setErrorMsg(null);
                    setDrawer('sources');
                  }}
                  className="px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-semibold hover:border-white/25 cursor-pointer"
                >
                  Switch Source
                </button>
              )}
              {currentStream.url && (
                <a
                  href={currentStream.url}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-zinc-200 text-xs font-medium hover:border-white/25"
                >
                  <ExternalLink className="w-3.5 h-3.5" />
                  External
                </a>
              )}
              <button
                type="button"
                onClick={closePlayback}
                className="px-4 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-zinc-300 text-xs font-medium hover:text-white cursor-pointer"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Stats overlay */}
      {showStats && (
        <div className="absolute top-16 left-4 z-20 p-3 rounded-xl bg-black/80 border border-white/15 backdrop-blur-md font-mono text-[11px] text-zinc-200 space-y-1">
          <p>Source 1: {currentStream.providerName}</p>
          <p>Mode: {modeLabel}</p>
          <p>Format: {currentStream.format} · {currentStream.resolution || 'Unknown'}</p>
          <p>Speed: {speed}x · Aspect: {aspectMode}</p>
          <p>Time: {TimeFormatters.formatPlayerTimestamp(currentTime * 1000)}</p>
          {isExternalAudioActive && (
            <>
              <div className="border-t border-white/10 my-1" />
              <p>Audio: {externalAudioStream?.providerName}</p>
              <p>Sync: {syncSnapshot.status}</p>
              <p>Offset: {syncSnapshot.appliedOffsetMs} ms · Drift: {syncSnapshot.driftMs} ms</p>
              <p>Audio Rate: {syncSnapshot.appliedAudioSpeed.toFixed(3)}x · Seek #{syncSnapshot.seekGenerationId}</p>
            </>
          )}
        </div>
      )}

      {/* Controls Overlay */}
      <div
        className={`absolute inset-0 z-10 flex flex-col justify-between transition-opacity duration-300 ${
          controlsVisible && !errorMsg ? 'opacity-100' : 'opacity-0 pointer-events-none'
        }`}
      >
        {/* Top bar */}
        <div className="flex items-center justify-between gap-3 px-4 md:px-6 pt-4 pb-10 bg-gradient-to-b from-black/90 to-transparent">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => {
                flushCurrentProgress();
                closePlayback();
              }}
              aria-label="Exit player"
              className="p-2 rounded-xl bg-black/40 border border-white/10 text-white hover:bg-white/15 transition cursor-pointer"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <div className="min-w-0">
              <p className="text-sm sm:text-base font-semibold text-white truncate">
                {activePlayback.media.title}
              </p>
              <p className="text-[11px] text-zinc-300 truncate">
                {activePlayback.episode
                  ? `S${activePlayback.episode.seasonNumber} E${activePlayback.episode.episodeNumber} · ${activePlayback.episode.title}`
                  : currentStream.providerName}
                {playbackMode !== 'direct' && ` · ${modeLabel}`}
                {isExternalAudioActive && ` · Ext Audio (${syncSnapshot.status})`}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-1.5">
            {activePlayback.isLive && (
              <span className="inline-flex items-center gap-1 px-2 py-1 rounded-md bg-[var(--vanta-accent)] text-white text-[10px] font-bold uppercase">
                <span className="w-1.5 h-1.5 rounded-full bg-white noir-dot-pulse" />
                LIVE
              </span>
            )}
            <button
              type="button"
              onClick={() => setShowStats((v) => !v)}
              aria-label="Toggle stats"
              className="p-2 rounded-xl bg-black/40 text-zinc-200 hover:bg-white/15 cursor-pointer"
            >
              <Activity className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={() => setLocked((v) => !v)}
              aria-label={locked ? 'Unlock controls' : 'Lock controls'}
              className="p-2 rounded-xl bg-black/40 text-zinc-200 hover:bg-white/15 cursor-pointer"
            >
              {locked ? <Lock className="w-4 h-4 text-[var(--vanta-accent)]" /> : <Unlock className="w-4 h-4" />}
            </button>
          </div>
        </div>

        {/* Center controls (hidden whenever error overlay is displayed) */}
        {!locked && !errorMsg && (
          <div className="flex items-center justify-center gap-8">
            <button
              type="button"
              onClick={() => {
                seekBy(-settings.seekDurationSeconds);
                bumpControls();
              }}
              aria-label="Rewind"
              className="p-3 rounded-full bg-black/50 text-white hover:bg-white/20 transition cursor-pointer"
            >
              <RotateCcw className="w-6 h-6" />
            </button>
            <button
              type="button"
              onClick={togglePlayPause}
              aria-label={playing ? 'Pause' : 'Play'}
              className="w-16 h-16 rounded-full bg-[var(--vanta-accent)] text-white flex items-center justify-center hover:brightness-110 transition cursor-pointer shadow-2xl"
            >
              {playing ? <Pause className="w-7 h-7 fill-white" /> : <Play className="w-7 h-7 fill-white ml-0.5" />}
            </button>
            <button
              type="button"
              onClick={() => {
                seekBy(settings.seekDurationSeconds);
                bumpControls();
              }}
              aria-label="Forward"
              className="p-3 rounded-full bg-black/50 text-white hover:bg-white/20 transition cursor-pointer"
            >
              <RotateCw className="w-6 h-6" />
            </button>
          </div>
        )}

        {/* Bottom bar */}
        <div className="px-4 md:px-6 pb-5 pt-10 bg-gradient-to-t from-black/95 to-transparent space-y-3">
          {!locked && !activePlayback.isLive && (
            <div className="flex items-center gap-3">
              <span className="text-[11px] font-mono text-zinc-200 w-12 text-right">
                {TimeFormatters.formatPlayerTimestamp(displayedTime * 1000)}
              </span>
              <input
                type="range"
                min={0}
                max={Math.max(1, effectiveDuration)}
                step={0.5}
                value={Math.min(displayedTime, effectiveDuration || 1)}
                aria-label="Seek timeline"
                onPointerDown={() => {
                  scrubbingRef.current = true;
                }}
                onChange={(e) => {
                  const val = Number(e.target.value);
                  setScrubPreviewTime(val);
                  setCurrentTime(val);
                  if (playbackModeRef.current !== 'transcode') {
                    coordinatorRef.current?.requestDebouncedSeek(val * 1000);
                  }
                }}
                onPointerUp={(e) => {
                  const val = Number((e.target as HTMLInputElement).value);
                  scrubbingRef.current = false;
                  setScrubPreviewTime(null);
                  coordinatorRef.current?.requestImmediateSeek(val * 1000);
                }}
                onKeyUp={(e) => {
                  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
                    const val = Number((e.target as HTMLInputElement).value);
                    scrubbingRef.current = false;
                    setScrubPreviewTime(null);
                    coordinatorRef.current?.requestImmediateSeek(val * 1000);
                  }
                }}
                className="flex-1 accent-[var(--vanta-accent)] h-1.5 cursor-pointer"
              />
              <span className="text-[11px] font-mono text-zinc-400 w-14 shrink-0 tabular-nums">
                {TimeFormatters.formatPlayerTimestamp(effectiveDuration * 1000)}
              </span>
            </div>
          )}

          {!locked && (
            <div className="flex items-center justify-between gap-2 overflow-x-auto no-scrollbar">
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={toggleMute}
                  aria-label="Toggle mute"
                  className="p-2 rounded-lg text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  {muted ? <VolumeX className="w-4 h-4" /> : <Volume2 className="w-4 h-4" />}
                </button>
                <button
                  type="button"
                  onClick={() =>
                    setAspectMode((m) =>
                      m === AspectRatioMode.FIT
                        ? AspectRatioMode.FILL
                        : m === AspectRatioMode.FILL
                        ? AspectRatioMode.ZOOM
                        : AspectRatioMode.FIT
                    )
                  }
                  className="px-2.5 py-1.5 rounded-lg text-[11px] font-medium text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  {aspectMode}
                </button>
                <button
                  type="button"
                  onClick={() => setDrawer(drawer === 'speed' ? 'none' : 'speed')}
                  className="px-2.5 py-1.5 rounded-lg text-[11px] font-mono font-medium text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  {speed}x
                </button>
              </div>

              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={() => setDrawer(drawer === 'audioSync' ? 'none' : 'audioSync')}
                  aria-label="Audio Synchronization"
                  className={`inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] cursor-pointer ${
                    drawer === 'audioSync' || isExternalAudioActive || audioOffsetMs !== 0 || probedTracks.length > 1
                      ? 'bg-[var(--vanta-accent-soft)] text-white border border-[var(--vanta-accent)]/40'
                      : 'text-zinc-200 hover:bg-white/15'
                  }`}
                >
                  <AudioWaveform className="w-4 h-4" />
                  <span className="hidden sm:inline">Sync</span>
                </button>
                <button
                  type="button"
                  onClick={() => setDrawer(drawer === 'subtitles' ? 'none' : 'subtitles')}
                  className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  <Captions className="w-4 h-4" />
                  <span className="hidden sm:inline">Subs</span>
                </button>
                <button
                  type="button"
                  onClick={() => setDrawer(drawer === 'color' ? 'none' : 'color')}
                  className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  <Sliders className="w-4 h-4" />
                  <span className="hidden sm:inline">Color</span>
                </button>
                <button
                  type="button"
                  onClick={() => setDrawer(drawer === 'sleep' ? 'none' : 'sleep')}
                  className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  <Timer className="w-4 h-4" />
                  {sleepMinutes > 0 && <span>{sleepMinutes}m</span>}
                </button>
                {activePlayback.availableStreams.length > 1 && (
                  <button
                    type="button"
                    onClick={() => setDrawer(drawer === 'sources' ? 'none' : 'sources')}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] text-zinc-200 hover:bg-white/15 cursor-pointer"
                  >
                    <Layers className="w-4 h-4" />
                    <span className="hidden sm:inline">Sources</span>
                  </button>
                )}
                {settings.pipEnabled && (
                  <button
                    type="button"
                    onClick={togglePip}
                    aria-label="Picture in Picture"
                    className="p-2 rounded-lg text-zinc-200 hover:bg-white/15 cursor-pointer"
                  >
                    <PictureInPicture2 className="w-4 h-4" />
                  </button>
                )}
                <button
                  type="button"
                  onClick={toggleFullscreen}
                  aria-label="Fullscreen"
                  className="p-2 rounded-lg text-zinc-200 hover:bg-white/15 cursor-pointer"
                >
                  {isFullscreen ? <Minimize className="w-4 h-4" /> : <Maximize className="w-4 h-4" />}
                </button>
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Drawers */}
      {drawer !== 'none' && (
        <div
          className={`absolute right-4 bottom-20 z-50 max-w-[calc(100vw-32px)] max-h-[68vh] overflow-y-auto rounded-2xl bg-[#0B0B0D]/95 backdrop-blur-xl border border-[#26262B] p-4 shadow-2xl ${
            drawer === 'audioSync' ? 'w-[360px]' : 'w-[320px]'
          }`}
        >
          <div className="flex items-center justify-between mb-3">
            <h3 className="font-display text-sm font-semibold text-white">
              {drawer === 'audioSync' ? 'Audio Synchronization' : drawer.charAt(0).toUpperCase() + drawer.slice(1)}
            </h3>
            <button
              type="button"
              onClick={() => setDrawer('none')}
              className="text-xs text-zinc-400 hover:text-white cursor-pointer"
            >
              Done
            </button>
          </div>

          {drawer === 'speed' && (
            <div className="grid grid-cols-3 gap-1.5">
              {SPEEDS.map((s) => (
                <button
                  key={s}
                  type="button"
                  onClick={() => {
                    setSpeed(s);
                    coordinatorRef.current?.setPlaybackSpeed(s);
                  }}
                  className={`py-2 rounded-lg text-xs font-mono border cursor-pointer ${
                    speed === s
                      ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                      : 'bg-[#131316] border-[#26262B] text-zinc-300'
                  }`}
                >
                  {s}x
                </button>
              ))}
            </div>
          )}

          {drawer === 'audioSync' && (
            <div className="space-y-4">
              {/* Embedded audio track switcher when transcoding multi-audio MKV */}
              {playbackMode === 'transcode' && probedTracks.length > 1 && (
                <div className="space-y-1.5">
                  <p className="text-[11px] font-medium text-zinc-300">Embedded Audio Track (Source 1)</p>
                  <div className="grid grid-cols-2 gap-1.5">
                    {probedTracks.map((t) => (
                      <button
                        key={t.audioIndex}
                        type="button"
                        onClick={() => {
                          const resumeSec = Math.floor(getMasterVideoTimeSec());
                          setTranscodeBaseSec(resumeSec);
                          transcodeBaseSecRef.current = resumeSec;
                          setEmbeddedAudioIndex(t.audioIndex);
                          showToast(`Switched to Audio Track ${t.audioIndex + 1}`);
                        }}
                        className={`px-2.5 py-2 rounded-lg text-left text-[11px] border cursor-pointer ${
                          embeddedAudioIndex === t.audioIndex
                            ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-white'
                            : 'bg-[#131316] border-[#26262B] text-zinc-300 hover:border-white/25'
                        }`}
                      >
                        <p className="font-medium truncate">
                          {t.language !== 'und' ? t.language.toUpperCase() : `Track ${t.audioIndex + 1}`}
                        </p>
                        <p className="text-[10px] text-zinc-400 truncate">
                          {t.codec.toUpperCase()} · {t.channels}ch
                        </p>
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {/* Live status header */}
              <div className="p-2.5 rounded-xl bg-[#131316] border border-[#26262B] space-y-1.5">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-[11px] text-zinc-400">Sync Status</span>
                  <span
                    className={`px-2 py-0.5 rounded border text-[10px] font-mono ${statusBadgeTone(
                      syncSnapshot.status
                    )}`}
                  >
                    {syncSnapshot.status}
                  </span>
                </div>
                <p className="text-xs font-mono font-semibold text-white">
                  {formatAudioOffsetLabel(audioOffsetMs)}
                </p>
                {isExternalAudioActive && (
                  <div className="grid grid-cols-2 gap-x-2 gap-y-0.5 pt-1 border-t border-[#26262B] text-[10px] font-mono text-zinc-400">
                    <span>Video: {TimeFormatters.formatPlayerTimestamp(syncSnapshot.videoPositionMs)}</span>
                    <span>Audio: {TimeFormatters.formatPlayerTimestamp(syncSnapshot.audioPositionMs)}</span>
                    <span>Drift: {syncSnapshot.driftMs} ms</span>
                    <span>Audio Rate: {syncSnapshot.appliedAudioSpeed.toFixed(3)}x</span>
                    <span>Seek #: {syncSnapshot.seekGenerationId}</span>
                    <span>Buffer: {syncSnapshot.bufferingState}</span>
                  </div>
                )}
              </div>

              {/* Warnings */}
              {syncSnapshot.durationMismatchWarning && (
                <div className="flex items-start gap-2 p-2.5 rounded-xl bg-amber-500/10 border border-amber-500/30 text-[11px] text-amber-200 leading-snug">
                  <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{syncSnapshot.durationMismatchWarning}</span>
                </div>
              )}

              {syncSnapshot.outOfRange !== 'none' && (
                <div className="flex items-start gap-2 p-2.5 rounded-xl bg-rose-500/10 border border-rose-500/30 text-[11px] text-rose-200 leading-snug">
                  <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>
                    Mapped audio position is {syncSnapshot.outOfRange === 'before_start' ? 'before start (clamped to 0ms)' : 'past audio end'}.
                  </span>
                </div>
              )}

              {externalAudioError && (
                <div className="p-2.5 rounded-xl bg-rose-500/10 border border-rose-500/30 text-[11px] text-rose-200">
                  {externalAudioError}
                </div>
              )}

              {/* Source 2 picker */}
              <div className="space-y-2">
                <p className="text-[11px] font-medium text-zinc-300">Source 2 · External Audio</p>
                <div className="space-y-1.5 max-h-32 overflow-y-auto pr-1">
                  <button
                    type="button"
                    onClick={() => {
                      setExternalAudioStream(null);
                      setExternalAudioError(null);
                    }}
                    className={`w-full text-left px-2.5 py-2 rounded-lg text-[11px] border cursor-pointer ${
                      !isExternalAudioActive
                        ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-white'
                        : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:border-white/25'
                    }`}
                  >
                    Off · Use Source 1 Audio
                  </button>
                  {candidateAudioStreams.map((s) => (
                    <button
                      key={s.id}
                      type="button"
                      onClick={() => {
                        setExternalAudioStream(s);
                        showToast(`External audio: ${s.providerName}`);
                      }}
                      className={`w-full text-left px-2.5 py-2 rounded-lg text-[11px] border cursor-pointer ${
                        externalAudioStream?.id === s.id
                          ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-white'
                          : 'bg-[#131316] border-[#26262B] text-zinc-300 hover:border-white/25'
                      }`}
                    >
                      <p className="font-semibold truncate">{s.providerName}</p>
                      <p className="text-[10px] text-zinc-400 truncate">{s.title}</p>
                    </button>
                  ))}
                </div>

                {/* Custom external audio URL */}
                <div className="flex gap-1.5">
                  <input
                    type="url"
                    value={customAudioUrl}
                    onChange={(e) => setCustomAudioUrl(e.target.value)}
                    placeholder="https://... (.m3u8 / .mp4 / .mp3)"
                    className="flex-1 min-w-0 px-2.5 py-1.5 rounded-lg bg-[#131316] border border-[#26262B] text-[11px] text-white placeholder:text-zinc-500 focus:outline-none focus:border-[var(--vanta-accent)]"
                  />
                  <button
                    type="button"
                    onClick={handleApplyCustomAudioUrl}
                    className="px-2.5 py-1.5 rounded-lg bg-[#1A1A1F] border border-[#26262B] text-[11px] font-medium text-white hover:border-white/25 cursor-pointer"
                  >
                    Attach
                  </button>
                </div>
              </div>

              {/* Manual Offset Controls */}
              <div className="space-y-2">
                <div className="flex items-center justify-between">
                  <p className="text-[11px] font-medium text-zinc-300">Manual Audio Offset</p>
                  <div className="flex items-center gap-2">
                    {isExternalAudioActive && (
                      <button
                        type="button"
                        onClick={() => coordinatorRef.current?.resyncAudioImmediately(true)}
                        className="text-[10px] text-zinc-300 hover:text-white cursor-pointer"
                      >
                        Resync Now
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => applyAndPersistSyncConfig(0, syncAnchors)}
                      className="text-[10px] text-[var(--vanta-accent)] hover:underline cursor-pointer"
                    >
                      Reset
                    </button>
                  </div>
                </div>
                <div className="grid grid-cols-5 gap-1">
                  {MANUAL_OFFSET_STEPS_MS.map((stepMs) => (
                    <button
                      key={stepMs}
                      type="button"
                      onClick={() => applyAndPersistSyncConfig(audioOffsetMs + stepMs, syncAnchors)}
                      className="py-1.5 rounded-lg bg-[#131316] border border-[#26262B] text-[10px] font-mono text-zinc-200 hover:border-white/30 hover:text-white cursor-pointer"
                    >
                      {formatCompactOffsetStep(stepMs)}
                    </button>
                  ))}
                </div>
                <p className="text-[10px] text-zinc-500">
                  Saved separately for this title, episode, and source pair. Positive advances audio ahead of video.
                </p>
              </div>

              {/* Multi-Cut Sync Anchor Points */}
              <div className="space-y-2 pt-2 border-t border-[#26262B]">
                <div className="flex items-center gap-1.5 text-[11px] font-medium text-zinc-300">
                  <Anchor className="w-3.5 h-3.5" />
                  <span>Sync Anchor Points (Different Cuts)</span>
                </div>
                <div className="flex gap-1.5">
                  <input
                    type="text"
                    value={anchorLabel}
                    onChange={(e) => setAnchorLabel(e.target.value)}
                    placeholder="Label (e.g. Post-intro)"
                    className="flex-1 min-w-0 px-2.5 py-1.5 rounded-lg bg-[#131316] border border-[#26262B] text-[11px] text-white placeholder:text-zinc-500 focus:outline-none focus:border-[var(--vanta-accent)]"
                  />
                  <button
                    type="button"
                    disabled={!isExternalAudioActive}
                    onClick={handlePinAnchor}
                    className="px-2.5 py-1.5 rounded-lg bg-[var(--vanta-accent)] disabled:opacity-40 text-[11px] font-medium text-white cursor-pointer"
                  >
                    Pin
                  </button>
                </div>
                {syncAnchors.length > 0 && (
                  <div className="space-y-1 max-h-28 overflow-y-auto">
                    {syncAnchors.map((a) => (
                      <div
                        key={a.id}
                        className="flex items-center justify-between gap-2 px-2 py-1.5 rounded-lg bg-[#131316] border border-[#26262B] text-[10px]"
                      >
                        <button
                          type="button"
                          onClick={() => coordinatorRef.current?.requestImmediateSeek(a.videoPositionMs)}
                          className="text-left min-w-0 flex-1 text-zinc-200 hover:text-white cursor-pointer"
                        >
                          <p className="truncate font-medium">{a.label || 'Anchor'}</p>
                          <p className="font-mono text-zinc-500">
                            V {TimeFormatters.formatPlayerTimestamp(a.videoPositionMs)} → A{' '}
                            {TimeFormatters.formatPlayerTimestamp(a.audioPositionMs)}
                          </p>
                        </button>
                        <button
                          type="button"
                          aria-label="Remove anchor"
                          onClick={() =>
                            applyAndPersistSyncConfig(
                              audioOffsetMs,
                              syncAnchors.filter((x) => x.id !== a.id)
                            )
                          }
                          className="p-1 text-zinc-500 hover:text-rose-400 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          )}

          {drawer === 'sleep' && (
            <div className="grid grid-cols-3 gap-1.5">
              {SLEEP_OPTIONS.map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setSleepMinutes(m)}
                  className={`py-2 rounded-lg text-xs border cursor-pointer ${
                    sleepMinutes === m
                      ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                      : 'bg-[#131316] border-[#26262B] text-zinc-300'
                  }`}
                >
                  {m === 0 ? 'Off' : `${m}m`}
                </button>
              ))}
            </div>
          )}

          {drawer === 'sources' && (
            <div className="space-y-2">
              {activePlayback.availableStreams.map((s) => (
                <button
                  key={s.id}
                  type="button"
                  onClick={() => switchSourceStream(s)}
                  className={`w-full text-left p-2.5 rounded-xl border text-xs cursor-pointer ${
                    s.id === currentStream.id
                      ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-white'
                      : 'bg-[#131316] border-[#26262B] text-zinc-300 hover:border-white/25'
                  }`}
                >
                  <p className="font-semibold truncate">{s.providerName}</p>
                  <p className="text-[11px] text-zinc-400 truncate mt-0.5">{s.title.replace(/\s+/g, ' ').trim()}</p>
                </button>
              ))}
            </div>
          )}

          {drawer === 'subtitles' && (
            <div className="space-y-2.5">
              <label className="block w-full py-2 text-center rounded-xl bg-[#1A1A1F] border border-[#26262B] text-xs font-medium text-white cursor-pointer hover:border-white/25">
                Load Local .SRT / .VTT File
                <input
                  type="file"
                  accept=".srt,.vtt"
                  className="hidden"
                  onChange={(e) => {
                    const f = e.target.files?.[0];
                    if (f) handleLoadLocalSubtitle(f);
                  }}
                />
              </label>
              <button
                type="button"
                onClick={() => setActiveSubUrl(null)}
                className={`w-full text-left px-3 py-2 rounded-lg text-xs border cursor-pointer ${
                  !activeSubUrl
                    ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-white'
                    : 'bg-[#131316] border-[#26262B] text-zinc-400'
                }`}
              >
                Subtitles Off
              </button>
              {externalSubs.map((sub) => (
                <button
                  key={sub.id}
                  type="button"
                  onClick={() => setActiveSubUrl(sub.url)}
                  className={`w-full text-left px-3 py-2 rounded-lg text-xs border truncate cursor-pointer ${
                    activeSubUrl === sub.url
                      ? 'bg-[var(--vanta-accent-soft)] border-[var(--vanta-accent)]/50 text-white'
                      : 'bg-[#131316] border-[#26262B] text-zinc-300'
                  }`}
                >
                  {sub.label}
                </button>
              ))}
            </div>
          )}

          {drawer === 'color' && (
            <div className="space-y-3">
              <div className="grid grid-cols-2 gap-1.5">
                {Object.values(VideoColorPreset).map((presetKey) => {
                  const p = VIDEO_COLOR_PRESETS[presetKey];
                  const active = settings.videoEnhancement.preset === presetKey;
                  return (
                    <button
                      key={presetKey}
                      type="button"
                      onClick={() =>
                        updateSettings((prev) => ({
                          ...prev,
                          videoEnhancement: {
                            ...prev.videoEnhancement,
                            preset: presetKey,
                            brightness: p.brightness,
                            contrast: p.contrast,
                            saturation: p.saturation,
                            warmth: p.warmth,
                          },
                        }))
                      }
                      className={`px-2 py-1.5 rounded-lg text-[11px] font-medium border cursor-pointer ${
                        active
                          ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                          : 'bg-[#131316] border-[#26262B] text-zinc-300'
                      }`}
                    >
                      {p.label}
                    </button>
                  );
                })}
              </div>

              {(
                [
                  ['brightness', 'Brightness', -0.4, 0.4],
                  ['contrast', 'Contrast', -0.4, 0.6],
                  ['saturation', 'Saturation', -1, 0.8],
                  ['warmth', 'Warmth', 0, 0.5],
                ] as const
              ).map(([field, label, min, max]) => (
                <div key={field}>
                  <div className="flex justify-between text-[11px] text-zinc-400 mb-1">
                    <span>{label}</span>
                    <span className="font-mono">{settings.videoEnhancement[field].toFixed(2)}</span>
                  </div>
                  <input
                    type="range"
                    min={min}
                    max={max}
                    step={0.02}
                    value={settings.videoEnhancement[field]}
                    onChange={(e) => {
                      const val = Number(e.target.value);
                      updateSettings((prev) => ({
                        ...prev,
                        videoEnhancement: {
                          ...prev.videoEnhancement,
                          preset: VideoColorPreset.CUSTOM,
                          [field]: val,
                        },
                      }));
                    }}
                    className="w-full accent-[var(--vanta-accent)] cursor-pointer"
                  />
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
