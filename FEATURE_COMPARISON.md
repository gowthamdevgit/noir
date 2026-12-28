# NOIR — React Web vs. Native Kotlin Android Feature Comparison

Package name: `com.company.noir`  
Source location: `android/` (React web app remains intact at repository root)

| Area / Feature | React Web App (`src/`) | Native Kotlin Android (`android/`) | Notes / Platform Difference |
| --- | --- | --- | --- |
| **UI Framework & Theme** | React 19 + Tailwind CSS v4 AMOLED (`#000000`, `#0B0B0D`, `#131316`, `#1A1A1F`, `#26262B`), 5 accents | Jetpack Compose + Material 3 (`NoirTheme.kt`), exact hex tokens & 5 accents | Native dynamic animations, edge-to-edge system bars, no WebView |
| **Bottom Navigation** | Floating rounded bar (Home, Explore, Live, Library, Profile) | `FloatingBottomNavBar` Compose component | Identical 5 routes & icons |
| **Home Screen** | Hero carousel, 21 configurable Home sections, Continue Watching progress, quick actions | `HomeScreen.kt` with auto-advancing hero pager, ordered sections, Continue Watching | Reads live data from enabled catalog addons, AniList & optional TMDB |
| **Explore & Search** | Tanglish alias expansion, multi-source parallel search (Cinemeta, Seetiyo, AniList, TMDB), filters, history, Web Speech voice | `ExploreScreen.kt` with debounced multi-source search, filters, history, Android `RecognizerIntent` hook | Uses `TamilLanguageDetector` & `Ranking` Kotlin ports |
| **Anime Hub** | Live AniList GraphQL (7 sections, zero API key) | `AnimeScreen.kt` calling `https://graphql.anilist.co` directly via OkHttp | Same 7 sections & airing countdown metadata |
| **Live Hub (TV & Sports)** | M3U/M3U8 + XMLTV EPG parser, 2 built-in iptv-org playlists, category filters, favorites, sports fixtures & reminders | `LiveHubScreen.kt` + `LiveTvParsers.kt` | Exact `#EXTINF`, `#EXTVLCOPT`, and XMLTV parsing |
| **Library Screen** | Watchlist, Continue, Favorites, History, Downloads tabs | `LibraryScreen.kt` | Room-backed offline-first lists; Android DownloadManager/queue hook |
| **Details Screen** | Backdrop/poster hero, multi-source ratings, seasons & episodes with blur-unwatched option, cast/crew, share | `DetailsScreen.kt` | Native Android `Intent.ACTION_SEND` share & external trailer intent |
| **Video Player** | HTML5 `<video>` + hls.js + 3-tier proxy/FFmpeg fallback + color presets + subtitles + sleep + stats + PiP | `PlayerScreen.kt` using **Media3 ExoPlayer** (dual `ExoPlayer` instances for Source 1 master video + Source 2 audio-only track) | Native codec decoding (HEVC/AC3/EAC3/HLS/DASH/MKV), hardware acceleration, native PiP hook |
| **Cross-Source Audio Sync** | `AudioSyncController` (master video clock, seek generations, anchors, soft speed drift ±6%, hard resync cooldown, duration mismatch warning) | `AudioSyncController.kt` exact Kotlin port + dual-ExoPlayer adapter | Source 1 muted & Source 2 video track disabled when external audio active |
| **Select Stream Sheet** | Modal sheet, 8 filter modes, Smart Source Ranker score, provider status tray, health probing | `StreamSelectionSheet.kt` (`ModalBottomSheet`) | Direct OkHttp HEAD/Range health probes from device (no web CORS proxy needed) |
| **Extensions Manager** | 23 built-in Stremio/Nuvio/M3U providers, manifest inspect/preview, priority reorder, import/export JSON, logs | `ExtensionsScreen.kt` + `BuiltinExtensions.kt` | `.cs3` CloudStream DEX execution explicitly blocked for security |
| **Integrations** | Optional TMDB, MDBList, Trakt, AniList, OpenSubtitles keys + Jellyfin/Emby servers | `IntegrationsScreen.kt` | Stored locally via Encrypted DataStore/Preferences; never hardcoded |
| **Settings** | Accent presets, appearance toggles, buffer profiles, seek duration, LAN toggle, provider timeout, Home section ordering, codec check | `SettingsScreen.kt` | Uses Android `MediaCodecList` for real device codec capability badges |
| **Authentication** | Firebase Auth (Google popup + Email/Password + verify + reset + delete) | `AuthScreen.kt` + `AuthManager.kt` (Credential Manager + Email/Password) | Requires SHA-1/SHA-256 added to Firebase Console (`oauth_client: []` in attached JSON) |
| **Multi-Profile Selection** | Cloud profiles, Kids badge, salted PIN hash, audio/sub prefs, aspect ratio, auto-next | `ProfileSelectionScreen.kt` | Exact Firestore path & salted hash parity |
| **Cloud Sync Dashboard** | Sync toggles, conflict resolution, device registry/revoke, chunked backup/restore (`<= 50`), quota estimate, delete cloud data/account | `CloudSyncScreen.kt` + `CloudSyncService.kt` + `WorkManager` workers | Same Firestore paths (`users/{uid}/...`) & 60s playback throttle |
| **Firebase Project Alignment** | `forward-signer-zdrm3` (`firebase-applet-config.json`) | `noir-614f2` (attached `google-services.json`, `com.company.noir`) | **Manual alignment required** if web and Android must share one cloud library |
| **Background Work** | Browser tab visibility flush + `localStorage` | `CloudSyncWorker.kt` & `BackupWorker.kt` (WorkManager) | Runs safely on network reconnect |
