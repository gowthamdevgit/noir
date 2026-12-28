# NOIR Cloud Sync Architecture (`CLOUD_SYNC_ARCHITECTURE.md`)

## Core Design Principles
1. **Offline-First & Guest-Friendly**: Every screen works immediately using local storage (`localStorage` on web; Room + DataStore on Android) with zero mandatory sign-in.
2. **Firestore Persistent Local Cache**: `initializeFirestore` enables `persistentLocalCache` with multi-tab management so reads stay instant offline and SDK writes queue automatically until reconnection.
3. **Strict Cost Discipline**:
   - Playback progress persists **locally every ~8 seconds**.
   - Cloud progress writes throttle to **~60 seconds** during steady playback.
   - Important events (**pause**, **exit player**) trigger an immediate flush.
   - Settings changes debounce by **1.5 seconds** so slider adjustments never spam writes.
4. **Loop & Leak Prevention**:
   - Real-time `onSnapshot` listeners never write back to Firestore.
   - All listeners attach only when `authReady && user && cloudSyncEnabled` and unsubscribe on logout, account switch, or profile switch.
5. **Cross-Source Audio Mapping Safety**:
   - `audioMappings` sync only `contentId`, episode coordinates, `source1ProviderId`, `source2ProviderId`, language codes, `audioOffsetMs`, `manualDelayMs`, and up to 25 timeline anchors.
   - Signed/temporary stream URLs, headers, and tokens are **strictly stripped** before writing and **rejected** by `firestore.rules`.
6. **Chunked Versioned Backups**:
   - Snapshots write a metadata doc under `users/{uid}/backups/{backupId}` and immutable payload slices (`<= 50` items each) under `chunks/{chunkId}` in batches of 15, avoiding the 1 MiB document cap.

## Web Implementation Map
| Layer | File | Responsibility |
|---|---|---|
| SDK Init | `src/firebase/config.ts` | Explicit `firestoreDatabaseId`, persistent cache, optional App Check, Remote Config gate, `testConnection()` |
| Errors | `src/firebase/errors.ts` | `OperationType`, `FirestoreErrorInfo`, `handleFirestoreError`, `formatAuthError` |
| Auth | `src/firebase/authManager.ts` | Google popup Sign-In, Email/Password register/login/verify/reset, profile edit, delete account |
| Pure Logic | `src/firebase/syncHelpers.ts` | ID sanitization, conflict resolution, URL stripping, deduping, PIN hashing, chunking, quota estimator |
| Data Access | `src/firebase/cloudSyncService.ts` | CRUD, chunked backups, device registry, bounded `onSnapshot` listeners |
| State Gate | `src/firebase/FirebaseContext.tsx` | Auth readiness, sync status machine, active profile, migration flag |
| UI Screens | `src/screens/AuthScreen.tsx`, `ProfileSelectionScreen.tsx`, `CloudSyncScreen.tsx` | Login/Guest, Multi-Profile + PIN, Sync Dashboard + Devices + Backups |

## Equivalent Kotlin / Android Mapping (`D:\NOIR`)
When implementing inside the native Android project, mirror the same Firestore paths and rules 1:1:
- `data/firebase/FirebaseAuthManager.kt` → Credential Manager Google Sign-In + Email/Password
- `data/firebase/FirestoreManager.kt` → `Firebase.firestore` with `persistentCacheSettings`
- `data/firebase/CloudSyncManager.kt` → `callbackFlow` listeners scoped by `uid` & `profileId`
- `data/firebase/PlaybackSyncManager.kt` → Media3 ExoPlayer listener (5–10s Room write, 60s Firestore throttle, flush on `STATE_READY -> pause`, `onStop`, `onCleared`)
- `data/firebase/AudioMappingSyncManager.kt` → Maps `DualSourceMediaSupport` provider IDs + offset/anchors (never stream URLs)
- `data/firebase/CloudBackupManager.kt` → Chunked `WriteBatch` snapshots (<= 50 items/chunk)
- `data/firebase/RemoteConfigManager.kt` → `Firebase.remoteConfig` with local XML defaults
- `data/worker/CloudSyncWorker.kt` & `BackupWorker.kt` → `WorkManager` with `NetworkType.CONNECTED` and `BackoffPolicy.EXPONENTIAL`

## Data Migration Safety
- Existing local guest data is detected automatically after verified sign-in.
- Users choose **Migrate Now** or **Skip** in the Cloud Sync screen.
- Migration merges local and cloud entries using deduplication and `resolvePlaybackConflict()`, records `migrationVersion: 1` on `users/{uid}`, and **never deletes local data**.
