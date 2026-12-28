# NOIR — Full Platform & Native Android Implementation Plan

## Workspace & Environment Status
- **React Web App**: Intact and running at the workspace root (`src/`, `server.ts`, `package.json`).
- **Native Kotlin Android App**: Implemented under `android/` (`com.company.noir`, Jetpack Compose, Material 3, Media3 ExoPlayer, Room, DataStore, WorkManager, Retrofit/OkHttp, Firebase).
- **Git Status in Container**: This workspace has no `.git` repository or remote credentials configured, so branch creation (`feature/noir-native-android`) and pushing to `https://github.com/gowthamdevgit/noir.git` must be performed on a machine with the cloned repository and Git credentials (exact commands documented in `ANDROID_SETUP.md`).
- **Android Toolchain in Container**: JDK, Gradle, Android SDK, and `adb` are not installed in this container; APK compilation and instrumentation tests must be run locally in Android Studio or CLI with the Android SDK.
- **Firebase Project Alignment**:
  - React web app (`firebase-applet-config.json`): `forward-signer-zdrm3` (database `ai-studio-noir-4251d860-0ecc-441c-8cb5-5a31fdaee99a`).
  - Attached Android `google-services.json` (`com.company.noir`): `noir-614f2` (note: `oauth_client` is currently empty `[]`; add SHA-1/SHA-256 fingerprints in Firebase Console for Google Sign-In).

## 15-Phase Native Android Checklist
1. **Phase 1 — Git Inspection & Branch Strategy**: Verified container has no `.git` repo; preserved React web app intact and documented exact `feature/noir-native-android` commands for local push.
2. **Phase 2 — React Web App Full Audit**: Audited all 14 screens, models, 23 built-in extensions, API clients, ranking/language detectors, `AudioSyncController`, and Firestore blueprint/rules.
3. **Phase 3 — Android Project Scaffold (`android/`)**: Gradle wrapper config, version catalog (`libs.versions.toml`), Kotlin DSL build files, ProGuard rules, Manifest, adaptive resources, and `.gitignore` (excluding `google-services.json`, `local.properties`, keystores).
4. **Phase 4 — Core Models & Pure Logic**: Kotlin ports of `MediaModels`, `ExtensionModels`, `LiveTvModels`, `SettingsModels`, `TimeFormatters`, `UrlValidator`, `LogRedactor`, `TamilLanguageDetector`, `ExtensionClassifier`, `SmartSourceRanker`, `Ranking`, and `AudioSyncController`.
5. **Phase 5 — Local Persistence Layer**: Room database (`NoirDatabase`) with entities & DAOs for Watchlist, Favorites, WatchProgress, History, SearchHistory, Extensions, LiveTvChannels, LiveTvPlaylists, and AudioSyncConfigs + DataStore preferences (`NoirPreferencesDataStore`).
6. **Phase 6 — Remote API Clients**: OkHttp/Retrofit + coroutines clients for Stremio Add-on Protocol (catalog/meta/stream/subtitles), AniList GraphQL, TMDB v3/v4, MDBList, Personal Servers (Jellyfin/Emby), M3U/XMLTV parsers, and built-in 23 extensions seed.
7. **Phase 7 — Firebase Integration Layer**: Firebase BoM, Auth (`AuthManager` — Google Credential Manager + Email/Password + verification + reset), Firestore (`CloudSyncService` matching `firebase-blueprint.json` exactly with conflict resolution, chunked backups `<= 50`, and no stream URLs in `audioMappings`), Remote Config, App Check, and Crashlytics hooks.
8. **Phase 8 — Background Sync Workers**: WorkManager `CloudSyncWorker` & `BackupWorker` with network constraints and exponential backoff.
9. **Phase 9 — Repositories & State Management**: Offline-first `NoirRepository` + `MainViewModel` exposing reactive `StateFlow` UI state with 8s local / 60s cloud playback sync throttling and immediate flush on pause/stop/exit.
10. **Phase 10 — AMOLED Theme & Design System**: Exact `#000000` / `#0B0B0D` / `#131316` / `#1A1A1F` / `#26262B` palette, 5 accent presets (`#FF334B`, `#F59E0B`, `#22C55E`, `#38BDF8`, `#E4E4E7`), rounded cards, badges, switches, shimmer wordmark, and `FloatingBottomNavBar`.
11. **Phase 11 — Navigation Graph & Stream Sheet**: Navigation Compose graph wiring all 14 screens + `StreamSelectionSheet` modal bottom sheet with health probing, filters, sorting, and provider status tray.
12. **Phase 12 — All 14 Jetpack Compose Screens**: `HomeScreen`, `ExploreScreen`, `AnimeScreen`, `LiveHubScreen`, `LibraryScreen`, `DetailsScreen`, `PlayerScreen` (Media3 ExoPlayer + dual-source audio sync), `ExtensionsScreen`, `IntegrationsScreen`, `ProfileScreen`, `SettingsScreen`, `AuthScreen`, `ProfileSelectionScreen`, `CloudSyncScreen`.
13. **Phase 13 — Unit Tests (`android/app/src/test/`)**: JUnit tests for `AudioSyncController`, `TamilLanguageDetector`, `UrlValidator`, `SyncHelpers`, `SmartSourceRanker`, and `LiveTvParsers`.
14. **Phase 14 — Parity & Setup Documentation**: `FEATURE_COMPARISON.md`, `ANDROID_SETUP.md`, `API_INTEGRATION.md`, and `TEST_REPORT.md`.
15. **Phase 15 — Verification & Final Report**: Re-verify React web app builds cleanly (`compile_applet` + `lint_applet`); honestly report Android SDK and Git remote limitations and exact commands for local build & push.
