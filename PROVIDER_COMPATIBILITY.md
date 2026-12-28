# Provider & Extension Compatibility Matrix

## Tested / Implemented Capabilities

| Ecosystem | Format / API | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Stremio Add-ons** | `/manifest.json`, `/catalog`, `/meta`, `/stream`, `/subtitles`, `stremio://` | **Implemented & Supported** | Supports `search`, `genre`, `skip`, `idPrefixes`, custom request headers, parallel progressive fan-out, stream deduplication. |
| **OpenSubtitles v3** | Stremio Subtitle Protocol | **Implemented & Supported** | One-tap install from Extensions → Discover. |
| **Nuvio Repositories** | `manifest.json` with `scrapers[]`, `module.exports.getStreams()` | **Implemented (JS Sandbox)** | Runs inside QuickJS with 16 MB heap, 10s timeout, restricted HTTPS `fetch()`, and minimal Cheerio-like selector helper. |
| **SkyStream Repositories** | `repo.json` with `plugins[]`, `globalThis.loadStreams()` | **Implemented (JS Sandbox)** | Manifest parsing, duplicate check, script caching, sandboxed execution. |
| **AniList** | Public GraphQL API (`graphql.anilist.co`) | **Implemented (No key needed)** | Trending, Airing, Popular, Top Rated, Upcoming, Movies, Completed, Search. |
| **TMDB v3 / v4** | REST API | **Implemented (Optional key)** | Tamil movies, latest releases, Tamil series, regional Indian, K-Dramas, genres, seasons/episodes, cast, trailers. |
| **MDBList** | REST API | **Implemented (Optional key)** | Enriches IMDb, TMDB, Rotten Tomatoes, Metacritic, Letterboxd, MAL ratings. |
| **Jellyfin / Emby** | `/Items` REST API | **Implemented (User server)** | Requires user server URL & API token stored in Keystore. |
| **M3U / M3U8 & XMLTV** | IPTV playlists & EPG guides | **Implemented & Supported** | Full `#EXTINF` attribute parsing, `#EXTVLCOPT` headers, Tamil category mapping, Now/Next EPG. |

## Explicitly Unsupported / Honest Limitations

| Feature | Status | Reason |
| :--- | :--- | :--- |
| **CloudStream `.cs3` plugins** | **Manifest Inspection Only (Not Executed)** | `.cs3` files contain compiled Android DEX bytecode; VANTA refuses to load untrusted native/DEX code for device security. |
| **LibMPV Native Engine** | **Adapter Ready (`HAS_LIBMPV_NATIVE = false`)** | No prebuilt LibMPV JNI `.so` binary is bundled on Maven Central; playback runs on Media3 ExoPlayer with full hardware acceleration. |
| **P2P BitTorrent `infoHash` streams** | **Detected & Labeled Only** | Stremio `infoHash` links are parsed and labeled *P2P (Requires external torrent engine)* because no libtorrent engine is embedded. |
| **Node.js built-ins inside JS plugins (`fs`, `crypto`, `path`)** | **Blocked in Sandbox** | Plugins relying on Node built-ins or unbundled `crypto-js` npm modules will return `UnsupportedPluginApi` safely without crashing the app. |
| **DRM / Widevine-restricted Offline Downloads** | **Respected & Blocked** | Only non-DRM permitted direct HTTP/HTTPS MP4/MKV streams are downloaded. |
| **Unverified Tamil Audio Claims** | **Flagged as Unverified** | Filename/title matches never grant a verified `TAMIL` badge until confirmed by provider metadata or ExoPlayer track tables. |
| **Live Sports Scores without Add-on/API** | **Honest Empty State** | VANTA never fabricates live match scores or schedules when no authorized sports source is configured. |
