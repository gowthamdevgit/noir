# NOIR — React Web App

NOIR is a Pure AMOLED (`#000000`) & Crimson (`#FF334B`) media discovery, Stremio/Nuvio add-on manager, Live TV player, and streaming web application rewritten from the original Android (Kotlin + Jetpack Compose) project into **React (Vite + TypeScript + Tailwind CSS v4) + Express**.

## Quick Start

```bash
npm install
npm run dev      # Starts Express + Vite dev server on http://0.0.0.0:3000
npm run build    # Builds the production frontend into dist/
npm run start    # Runs the production server (node server.ts)
npm run lint     # Type-checks with tsc --noEmit
```

## Features Ported

- **Discovery & Search**:
  - **Home**: Hero carousel, shimmering `NOIR` wordmark, live **Cinemeta** & **AniList** feeds (zero API key required), user-ordered & toggleable sections, and Continue Watching resume row.
  - **Explore**: Debounced search with Tanglish alias expansion, optional voice search, recent search history, Language/Type/Quality filters, and quick category strip.
  - **Anime Hub**: Live AniList GraphQL rows (Trending, Currently Airing, Popular, Top Rated, Upcoming, Movies, Completed Series).
  - **Details**: Enriched metadata, multi-source ratings (IMDb, TMDB, Rotten Tomatoes, Metacritic, Letterboxd, MAL, AniList), seasons/episodes selector with unwatched spoiler blur, cast & crew, watchlist/favorites/watched actions, and trailer links.
- **Smart Stream Selector & Player**:
  - Multi-provider querying across enabled Stremio stream add-ons with progressive status indicators.
  - Real server-side stream health probing (`POST /api/probe`) and 0–100 `SmartSourceRanker` scoring with filter chips.
  - Fullscreen HTML5 + `hls.js` player with Fit/Fill/Zoom aspect modes, video color enhancement presets & calibration sliders, playback speed (0.25x–3x), sleep timer, lock mode, Picture-in-Picture, keyboard shortcuts, local `.srt`/`.vtt` subtitle loading, stats overlay, and automatic progress saving.
- **Live Hub**:
  - **Tamil Live TV**: M3U/M3U8 playlist importer with optional XMLTV EPG parsing, 10 channel categories, favorites, and direct HLS playback.
  - **Live Sports**: IST-formatted hub with category filters, Tamil commentary toggle, and match reminders (populated only by user-configured sports add-ons).
- **Library, Profiles & Customization**:
  - Watchlist, Continue Watching, Favorites, History, and browser Downloads queue.
  - Local profile switching/creation, primary/secondary audio & subtitle languages, JSON Backup & Restore.
  - **Extensions Manager**: Stremio add-ons, Nuvio/SkyStream repo manifest inspection, CloudStream compatibility notice, Discover directory, priority ordering, health checks, and redacted error logs.
  - **Integrations**: Optional user-supplied keys for TMDB, MDBList, Trakt, AniList, OpenSubtitles, plus personal Jellyfin/Emby server connections.
  - **Settings**: Browser media codec detection, accent color presets, playback/buffer profiles, network LAN toggle & timeout, and Home section ordering.

## Security & Server Proxy

- `server.ts` provides SSRF-protected `POST /api/proxy` and `POST /api/probe` endpoints that block private/local hosts by default (unless LAN access is explicitly enabled in Settings) and redact sensitive tokens in logs.

## Browser Limitations (vs Original Android App)

- **P2P Torrents**: `libtorrent4j` infoHash streaming is native-only; torrent-only sources are labeled `P2P (Native Only)`.
- **JavaScript / DEX Plugins**: QuickJS sandbox execution and CloudStream `.cs3` Android DEX bytecode plugins cannot run in the browser (manifest inspection only; `.cs3` execution is blocked for security).
- **Storage & Downloads**: Encrypted Android Keystore is replaced with browser `localStorage`, and background encrypted downloads are replaced with direct browser download links in the Downloads queue.
- **Codec & CORS**: Browser playback depends on codec support (e.g., MKV/HEVC/AC3 may vary by browser) and remote server CORS headers.