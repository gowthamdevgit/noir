# NOIR Native Android API & Data Integration Reference

## 1. Built-in Providers (23 URLs)
Seeded automatically by `BuiltinExtensions.kt` on first launch and merged non-destructively with custom user extensions.

### Stremio Add-ons (15 incl. Cinemeta)
- `https://rohithselvaraj.github.io/Nuvio-Regional-Catalog/tamil/manifest.json` (Tamil discovery)
- `https://seetiyo.aatralabs.workers.dev/manifest.json` (Tamil catalogs, OTT & dubbed)
- `https://indiastreams.rdata.in/manifest.json` (India trending catalogs)
- `https://inmax-tmv.onrender.com/manifest.json` (Tamil/South Indian catalog & streams)
- `https://v3-cinemeta.strem.io/manifest.json` (Official metadata & catalogs)
- `https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json` (OTT bridge & live TV)
- `https://bingecat.com/stremio/d85d210d-1e71-47a0-829b-dc3cd49a6b96/nuvio/manifest.json?bcv=81`
- `https://sports.highfly.to/3e57dee3-e529-4586-b1e0-db302bdec067.957b0ecb5024b42c/manifest.json`
- `https://hd.plavio.site/manifest.json`
- `https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json`
- `https://torrentio.strem.fun/manifest.json` (P2P infoHash links)
- `https://mediafusion.elfhosted.com/manifest.json`
- `https://aiostreams.elfhosted.com/stremio/manifest.json`
- `https://anime-world-stremio-addon.onrender.com/manifest.json`
- `https://opensubtitles-v3.strem.io/manifest.json` (Subtitles)

### Nuvio Repositories (6)
- `https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json`
- `https://raw.githubusercontent.com/D3adlyRocket/All-in-One-Nuvio/refs/heads/main/manifest.json`
- `https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json`
- `https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json`
- `https://raw.githubusercontent.com/D3adlyRocket/Anime-Nuvio/refs/heads/main/manifest.json`
- `https://raw.githubusercontent.com/ArabibZ/nuvio-providers/master/manifest.json`

### Live TV M3U Playlists (2)
- `https://iptv-org.github.io/iptv/languages/tam.m3u`
- `https://iptv-org.github.io/iptv/categories/sports.m3u`

*Note: CloudStream `.cs3` executable packages are explicitly blocked by `UrlValidator` and `ExtensionClassifier` for device safety.*

## 2. External Metadata & Media Server APIs
| Service | Endpoint | Auth |
| --- | --- | --- |
| AniList GraphQL | `https://graphql.anilist.co` | Public (no key) |
| TMDB v3 | `https://api.themoviedb.org/3/...` | Local user key (`IntegrationsScreen`) |
| MDBList | `https://mdblist.com/api/` | Local user key (`IntegrationsScreen`) |
| Jellyfin / Emby | `{baseUrl}/Users/{userId}/Items` | Local access token (`X-Emby-Token`) |
| M3U / XMLTV EPG | User or built-in playlist URL | HTTP/HTTPS (`allowLanHosts` toggle for local LAN) |

All external requests pass through `NoirHttpClient` + `UrlValidator` (blocking non-HTTP schemes, cloud metadata addresses, and local/private ranges unless the user explicitly enables LAN access).

## 3. Cloud Firestore Schema (Parity with Web App)
- `/users/{uid}`
- `/users/{uid}/profiles/{profileId}`
- `/users/{uid}/profiles/{profileId}/watchHistory/{docId}`
- `/users/{uid}/profiles/{profileId}/continueWatching/{docId}`
- `/users/{uid}/profiles/{profileId}/favorites/{docId}`
- `/users/{uid}/profiles/{profileId}/watchlist/{docId}`
- `/users/{uid}/profiles/{profileId}/searchHistory/{docId}`
- `/users/{uid}/profiles/{profileId}/audioMappings/{docId}` *(stream URLs, headers, and tokens stripped before upload)*
- `/users/{uid}/profiles/{profileId}/settings/preferences` *(local API keys and LAN toggle stripped before upload)*
- `/users/{uid}/addons/{addonId}`
- `/users/{uid}/devices/{deviceId}`
- `/users/{uid}/backups/{backupId}/chunks/{chunkId}` *(max 50 items per chunk)*
- Read-only: `/appConfig/{general|maintenance|version}`, `/publicAddons/{addonId}`
