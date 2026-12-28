# NOIR Cloud Firestore Database Schema (`FIREBASE_DATABASE.md`)

## Database Instance
- **Database ID**: `ai-studio-noir-4251d860-0ecc-441c-8cb5-5a31fdaee99a`
- **Edition**: Firestore Enterprise (free-tier Spark compatible)
- **Rules**: `/firestore.rules` (default deny catch-all, strict allowlists, server timestamps)
- **Indexes**: `/firestore.indexes.json`

## Collection Hierarchy
```
admins/{uid}                                               (console-managed only)
publicAddons/{addonId}                                     (read-only for users; admin writes)
appConfig/{general | maintenance | version}                (read-only for users; admin writes)

users/{uid}                                                (strict owner isolation, no list)
├── profiles/{profileId}                                   (default + custom/kids profiles)
│   ├── watchHistory/{contentId}                           (watched media metadata)
│   ├── continueWatching/{contentId}                       (playback sync state)
│   ├── favorites/{contentId}                              (favorites list)
│   ├── watchlist/{contentId}                              (watchlist)
│   ├── searchHistory/{searchId}                           (recent queries)
│   ├── audioMappings/{mappingId}                          (NO stream URLs allowed)
│   └── settings/preferences                               (synced prefs; no HW-specific keys)
├── addons/{addonId}                                       (Stremio, Nuvio, M3U, Subtitle, Custom)
├── devices/{deviceId}                                     (connected device registry + revoke)
└── backups/{backupId}                                     (metadata doc)
    └── chunks/{chunkId}                                   (<= 50 items per chunk, immutable)
```

## Key Document Fields & Constraints
- All document IDs match `^[a-zA-Z0-9_\-]+$` (1–128 characters).
- All `createdAt`, `updatedAt`, `lastLoginAt`, `lastWatchedAt` fields require `request.time` server timestamps.
- `users/{uid}` forbids RBAC fields (`role`, `isAdmin`).
- `audioMappings` strictly forbids `streamUrl`, `url`, `signedUrl`, `headers`, `token`, `apiKey`, `secret`.
- `addons` strictly forbids credentials, API keys, and access tokens.
- `backups/{backupId}/chunks/{chunkId}` caps `items` at **50 items** so no document approaches the 1 MiB limit.
- Profile PINs are stored only as salted hashes (`pinHash`), never plaintext.

## Composite Indexes (`firestore.indexes.json`)
1. `continueWatching`: `(isCompleted ASC, lastWatchedAt DESC)`
2. `watchHistory`: `(mediaType ASC, updatedAt DESC)`
3. `addons`: `(enabled DESC, priority DESC)`
4. `backups`: `(uid ASC, createdAt DESC)`
5. `chunks`: `(category ASC, index ASC)`
6. `publicAddons`: `(enabled DESC, priority DESC)`

## Conflict Resolution Strategy
- `continueWatching`: `resolvePlaybackConflict()` compares `updatedAtMs` first (newest server timestamp wins). Ties prefer `isCompleted == true`, then greater `playbackPositionMs`.
- `favorites`, `watchlist`, `addons`: document-keyed idempotent upserts using sanitized IDs and normalized manifest URLs to prevent duplicates.
- `settings/preferences`: debounced 1.5s updates using targeted field patches.

## Estimated Free-Tier Usage (Per Active User / Day)
Spark / Enterprise free-tier caps (reset midnight Pacific): **50,000 reads**, **40,000 writes**, **50,000 real-time pushes**.

| Workload | Reads/day | Writes/day | % of Free Tier |
|---|---|---|---|
| Light (1h/day, 1 device) | ~140 | ~68 | 0.28% R / 0.17% W |
| Typical (2h/day, 2 devices) | ~264 | ~144 | 0.53% R / 0.36% W |
| Heavy (5h/day, 3 devices) | ~360 | ~350 | 0.72% R / 0.88% W |

Why usage stays tiny:
- Local progress saves every ~8s; cloud writes throttle to **~60s** (+ immediate flush on pause/exit).
- No video, audio, or image binaries are uploaded—metadata and URLs only.
- All real-time listeners are strictly bounded with `limit(...)` and scoped by `where('uid', '==', uid)`.
- Backups are chunked on demand rather than continuously rewritten.
