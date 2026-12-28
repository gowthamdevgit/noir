package com.company.noir.core

import com.company.noir.data.model.ExtensionConfigBackup
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.ExtensionStatus
import com.company.noir.data.model.LiveTvPlaylist
import com.company.noir.data.model.StremioCatalogRef

object BuiltinExtensions {

    private const val NOW = 1766741800000L

    val STREMIO_URLS: List<String> = listOf(
        "https://seetiyo.aatralabs.workers.dev/manifest.json",
        "https://mediafusion.elfhosted.com/manifest.json",
        "https://aiostreams.elfhosted.com/stremio/manifest.json",
        "https://inmax-tmv.onrender.com/manifest.json",
        "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
        "https://hd.plavio.site/manifest.json",
        "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
        "https://anime-world-stremio-addon.onrender.com/manifest.json",
        "https://opensubtitles-v3.strem.io/manifest.json",
        "https://sports.highfly.to/3e57dee3-e529-4586-b1e0-db302bdec067.957b0ecb5024b42c/manifest.json",
        "https://bingecat.com/stremio/d85d210d-1e71-47a0-829b-dc3cd49a6b96/nuvio/manifest.json?bcv=81",
        "https://torrentio.strem.fun/manifest.json",
        "https://indiastreams.rdata.in/manifest.json",
        "https://rohithselvaraj.github.io/Nuvio-Regional-Catalog/tamil/manifest.json"
    )

    val NUVIO_REPO_URLS: List<String> = listOf(
        "https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json",
        "https://raw.githubusercontent.com/D3adlyRocket/All-in-One-Nuvio/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json",
        "https://raw.githubusercontent.com/D3adlyRocket/Anime-Nuvio/refs/heads/main/manifest.json",
        "https://raw.githubusercontent.com/ArabibZ/nuvio-providers/master/manifest.json"
    )

    val M3U_URLS: List<String> = listOf(
        "https://iptv-org.github.io/iptv/languages/tam.m3u",
        "https://iptv-org.github.io/iptv/categories/sports.m3u"
    )

    val DEFAULT_BACKUP = ExtensionConfigBackup(
        schemaVersion = 1,
        exportedAtEpochMs = NOW,
        stremioUrls = STREMIO_URLS,
        nuvioRepoUrls = NUVIO_REPO_URLS,
        m3uUrls = M3U_URLS
    )

    val BUILTIN_M3U_PLAYLISTS: List<LiveTvPlaylist> = listOf(
        LiveTvPlaylist(
            id = "builtin_m3u_tamil",
            name = "Tamil Live TV (iptv-org)",
            url = "https://iptv-org.github.io/iptv/languages/tam.m3u",
            isBuiltIn = true,
            enabled = true
        ),
        LiveTvPlaylist(
            id = "builtin_m3u_sports",
            name = "Sports Live TV (iptv-org)",
            url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
            isBuiltIn = true,
            enabled = true
        )
    )

    val ALL_EXTENSIONS: List<ExtensionItem> = listOf(
        ExtensionItem(
            id = "org.nuvio.regionalcatalog",
            name = "Nuvio Regional Catalog · Tamil (தமிழ்)",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://rohithselvaraj.github.io/Nuvio-Regional-Catalog/tamil/manifest.json",
            version = "1.0.0",
            description = "Tamil movies and series discovery for Nuvio, powered by TMDB.",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 260,
            types = listOf("movie", "series"),
            resources = listOf("catalog"),
            idPrefixes = listOf("tmdb:"),
            catalogs = listOf(
                StremioCatalogRef("regional.movie.ta.popular", "movie", "Tamil · Popular Movies"),
                StremioCatalogRef("regional.movie.ta.top_rated", "movie", "Tamil · Top Rated Movies"),
                StremioCatalogRef("regional.movie.ta.new", "movie", "Tamil · Recently OTT Released"),
                StremioCatalogRef("regional.series.ta.popular", "series", "Tamil · Popular Series")
            ),
            categories = listOf("tamil", "catalog")
        ),
        ExtensionItem(
            id = "community.seetiyo",
            name = "Seetiyo",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://seetiyo.aatralabs.workers.dev/manifest.json",
            version = "1.0.0-beta.1",
            description = "Tamil films, series and dubs as catalogs: new releases, classics, festivals, and streaming services.",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 250,
            types = listOf("movie", "series"),
            resources = listOf("catalog", "meta"),
            idPrefixes = listOf("tt", "tmdb:"),
            catalogs = listOf(
                StremioCatalogRef("ta_latest", "movie", "Latest Tamil Movies"),
                StremioCatalogRef("ta_mixed_trending", "movie", "Trending Tamil"),
                StremioCatalogRef("ta_mixed_dubbed", "movie", "Popular Tamil Dubbed"),
                StremioCatalogRef("ta_latest_series", "series", "Latest Tamil Series"),
                StremioCatalogRef("ta_search_movies", "movie", "Search", listOf("search")),
                StremioCatalogRef("ta_search_series", "series", "Search", listOf("search"))
            ),
            categories = listOf("tamil", "catalog", "dubbed")
        ),
        ExtensionItem(
            id = "in.rdata.indiastreams",
            name = "IndiaStreams",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://indiastreams.rdata.in/manifest.json",
            version = "1.0.2",
            description = "Catalog of Movies & TV shows popular in India, including Hindi, English and regional titles.",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 240,
            types = listOf("movie", "series"),
            resources = listOf("catalog"),
            catalogs = listOf(
                StremioCatalogRef("trendingmovies", "movie", "Trending movies in India"),
                StremioCatalogRef("trendingtv", "series", "Trending TV shows in India"),
                StremioCatalogRef("nfxprm", "movie", "Netflix & Prime Movies"),
                StremioCatalogRef("hstzee", "movie", "Hotstar, SonyLiv, Zee5")
            ),
            categories = listOf("india", "catalog")
        ),
        ExtensionItem(
            id = "org.tamilmv.recent",
            name = "InMax",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://inmax-tmv.onrender.com/manifest.json",
            version = "1.1.4",
            description = "Trending Indian Movies with multi-language streams (Tamil, Malayalam, Telugu, Kannada, Hindi).",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 230,
            types = listOf("movie"),
            resources = listOf("catalog", "stream", "meta"),
            idPrefixes = listOf("tt", "tamilmv-"),
            catalogs = listOf(StremioCatalogRef("tamilmv-now", "movie", "Tamilmv Recent")),
            categories = listOf("tamil", "streams")
        ),
        ExtensionItem(
            id = "com.linvo.cinemeta",
            name = "Cinemeta",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
            version = "3.0.14",
            description = "Official Stremio movie & series metadata and discovery catalogs (zero API key required).",
            isBuiltIn = true,
            priority = 220,
            types = listOf("movie", "series"),
            resources = listOf("catalog", "meta"),
            idPrefixes = listOf("tt"),
            catalogs = listOf(
                StremioCatalogRef("top", "movie", "Popular", listOf("search", "genre", "skip")),
                StremioCatalogRef("top", "series", "Popular", listOf("search", "genre", "skip")),
                StremioCatalogRef("year", "movie", "New", listOf("genre", "skip")),
                StremioCatalogRef("imdbRating", "movie", "Featured", listOf("genre", "skip"))
            ),
            categories = listOf("metadata", "catalog")
        ),
        ExtensionItem(
            id = "com.cncverse.stremiobridge.p0w1h8kl2m1r1eu",
            name = "CNCVerse Bridge · Main",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
            version = "2.182.4467",
            description = "Multi-provider bridge providing OTT catalogs, streams, subtitles, and live TV.",
            isBuiltIn = true,
            priority = 210,
            types = listOf("movie", "series", "other", "tv"),
            resources = listOf("catalog", "meta", "stream", "subtitles"),
            idPrefixes = listOf("cnc:", "tt", "tmdb:", "tvdb:", "mal:", "kitsu:", "anilist:"),
            catalogs = listOf(
                StremioCatalogRef("cnc_ClownIPTV_tv", "tv", "Clown IPTV"),
                StremioCatalogRef("cnc_SKTechLiveEvents_tv", "tv", "SKTech Live Events"),
                StremioCatalogRef("cnc_Netflix_other", "other", "Netflix"),
                StremioCatalogRef("cnc_PrimeVideo_other", "other", "Prime Video")
            ),
            categories = listOf("streams", "live")
        ),
        ExtensionItem(
            id = "com.bingecat.nuvio",
            name = "Bingecat Assistant",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://bingecat.com/stremio/d85d210d-1e71-47a0-829b-dc3cd49a6b96/nuvio/manifest.json?bcv=81",
            version = "1.48.0",
            description = "Curated streaming service catalogs and metadata.",
            isBuiltIn = true,
            priority = 200,
            types = listOf("movie", "series", "all"),
            resources = listOf("catalog", "meta"),
            catalogs = listOf(
                StremioCatalogRef("aicat_streamservice_18469732", "movie", "Trakt's Trending Movies"),
                StremioCatalogRef("aicat_streamservice_18469731", "series", "Trakt's Trending Shows")
            ),
            categories = listOf("catalog")
        ),
        ExtensionItem(
            id = "community.sports.fly",
            name = "Sports Streams",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://sports.highfly.to/3e57dee3-e529-4586-b1e0-db302bdec067.957b0ecb5024b42c/manifest.json",
            version = "1.3.0",
            description = "Live and upcoming sports matches — football, basketball, cricket, UFC, tennis, and more.",
            isBuiltIn = true,
            priority = 190,
            types = listOf("sport"),
            resources = listOf("catalog", "meta", "stream"),
            idPrefixes = listOf("streamed", "sf", "recap", "leaf"),
            catalogs = listOf(
                StremioCatalogRef("sports_live", "sport", "Live Now"),
                StremioCatalogRef("sports_today", "sport", "Today"),
                StremioCatalogRef("sports_football", "sport", "Football"),
                StremioCatalogRef("sports_cricket", "sport", "Cricket")
            ),
            categories = listOf("sports", "live")
        ),
        ExtensionItem(
            id = "com.plavio.hd",
            name = "PlavioHD",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://hd.plavio.site/manifest.json",
            version = "1.9.342",
            description = "HD streaming & subtitle provider for movies and series.",
            isBuiltIn = true,
            priority = 180,
            types = listOf("movie", "series"),
            resources = listOf("stream", "subtitles"),
            categories = listOf("streams", "subtitles")
        ),
        ExtensionItem(
            id = "com.hdhub.volecitor",
            name = "HdHub",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
            version = "1.0.7",
            description = "Direct & multi-quality movie/series stream provider (2160p, 1080p, 720p).",
            isBuiltIn = true,
            priority = 170,
            types = listOf("movie", "series"),
            resources = listOf("stream", "catalog"),
            categories = listOf("streams")
        ),
        ExtensionItem(
            id = "com.stremio.torrentio.addon",
            name = "Torrentio",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://torrentio.strem.fun/manifest.json",
            version = "0.0.15",
            description = "Torrent stream aggregator (P2P infoHash requires external torrent client).",
            isBuiltIn = true,
            priority = 160,
            types = listOf("movie", "series", "anime", "other"),
            resources = listOf("stream"),
            categories = listOf("streams", "torrent")
        ),
        ExtensionItem(
            id = "com.mediafusion.elfhosted",
            name = "MediaFusion | ElfHosted",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://mediafusion.elfhosted.com/manifest.json",
            version = "6.3.0",
            description = "Universal Stremio add-on for Indian, regional, global movies, series, and live events.",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 150,
            types = listOf("movie", "series", "tv", "events"),
            resources = listOf("catalog", "stream", "meta"),
            categories = listOf("tamil", "streams", "live")
        ),
        ExtensionItem(
            id = "com.aiostreams.elfhosted",
            name = "AIOStreams | ElfHosted",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://aiostreams.elfhosted.com/stremio/manifest.json",
            version = "2.39.3",
            description = "All-in-One stream aggregator (configure manifest URL to enable stream resources).",
            isBuiltIn = true,
            priority = 140,
            status = ExtensionStatus.ACTIVE,
            categories = listOf("aggregator")
        ),
        ExtensionItem(
            id = "com.animeworld.stremio",
            name = "Anime World",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://anime-world-stremio-addon.onrender.com/manifest.json",
            version = "1.0.0",
            description = "Anime Stremio catalog & stream add-on.",
            isBuiltIn = true,
            priority = 130,
            types = listOf("anime", "series", "movie"),
            resources = listOf("catalog", "stream", "meta"),
            categories = listOf("anime", "streams")
        ),
        ExtensionItem(
            id = "org.stremio.opensubtitlesv3",
            name = "OpenSubtitles v3",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
            version = "1.0.0",
            description = "Official Stremio OpenSubtitles v3 subtitle provider (Tamil, English & multi-language SRT).",
            isBuiltIn = true,
            priority = 120,
            types = listOf("movie", "series"),
            resources = listOf("subtitles"),
            categories = listOf("subtitles")
        ),
        // Nuvio Plugin Repositories
        ExtensionItem(
            id = "nuvio.abinanthankv.spidey",
            name = "Spidey's Providers",
            kind = ExtensionKind.NUVIO,
            manifestUrl = "https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json",
            version = "1.0.0",
            description = "Nuvio provider repository (10 providers).",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 90,
            types = listOf("movie", "series"),
            resources = listOf("stream"),
            categories = listOf("nuvio", "tamil")
        ),
        ExtensionItem(
            id = "nuvio.d3adlyrocket.allinone",
            name = "All-in-One-Nuvio",
            kind = ExtensionKind.NUVIO,
            manifestUrl = "https://raw.githubusercontent.com/D3adlyRocket/All-in-One-Nuvio/refs/heads/main/manifest.json",
            version = "1.0.0",
            description = "Nuvio provider repository (66 providers).",
            isBuiltIn = true,
            priority = 85,
            types = listOf("movie", "series"),
            resources = listOf("stream"),
            categories = listOf("nuvio")
        ),
        ExtensionItem(
            id = "nuvio.yoruix.providers",
            name = "Yoru's Repo",
            kind = ExtensionKind.NUVIO,
            manifestUrl = "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
            version = "1.0.0",
            description = "Nuvio provider repository (29 providers).",
            isBuiltIn = true,
            priority = 80,
            types = listOf("movie", "series"),
            resources = listOf("stream"),
            categories = listOf("nuvio")
        ),
        ExtensionItem(
            id = "nuvio.sa7ani.cbproviders",
            name = "CB Provider Repo",
            kind = ExtensionKind.NUVIO,
            manifestUrl = "https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json",
            version = "2.6.0",
            description = "Nuvio provider repository (30 providers).",
            isBuiltIn = true,
            priority = 75,
            types = listOf("movie", "series"),
            resources = listOf("stream"),
            categories = listOf("nuvio")
        ),
        ExtensionItem(
            id = "nuvio.d3adlyrocket.anime",
            name = "All-in-One-Anime",
            kind = ExtensionKind.NUVIO,
            manifestUrl = "https://raw.githubusercontent.com/D3adlyRocket/Anime-Nuvio/refs/heads/main/manifest.json",
            version = "1.0.0",
            description = "Nuvio anime provider repository (9 providers).",
            isBuiltIn = true,
            priority = 70,
            types = listOf("anime", "series", "movie"),
            resources = listOf("stream"),
            categories = listOf("nuvio", "anime")
        ),
        ExtensionItem(
            id = "nuvio.arabibz.providers",
            name = "Nuvio Providers (ArabibZ)",
            kind = ExtensionKind.NUVIO,
            manifestUrl = "https://raw.githubusercontent.com/ArabibZ/nuvio-providers/master/manifest.json",
            version = "1.1.0",
            description = "Nuvio provider repository (1 provider).",
            isBuiltIn = true,
            priority = 65,
            types = listOf("movie", "series"),
            resources = listOf("stream"),
            categories = listOf("nuvio")
        ),
        // Built-in Live TV M3U Playlists
        ExtensionItem(
            id = "builtin_m3u_tamil",
            name = "Tamil Live TV (iptv-org)",
            kind = ExtensionKind.M3U,
            manifestUrl = "https://iptv-org.github.io/iptv/languages/tam.m3u",
            version = "1.0.0",
            description = "Built-in iptv-org Tamil language live television channels playlist.",
            isBuiltIn = true,
            isRegionalTamil = true,
            priority = 60,
            types = listOf("tv"),
            resources = listOf("live"),
            categories = listOf("iptv", "tamil")
        ),
        ExtensionItem(
            id = "builtin_m3u_sports",
            name = "Sports Live TV (iptv-org)",
            kind = ExtensionKind.M3U,
            manifestUrl = "https://iptv-org.github.io/iptv/categories/sports.m3u",
            version = "1.0.0",
            description = "Built-in iptv-org international live sports television channels playlist.",
            isBuiltIn = true,
            priority = 55,
            types = listOf("tv", "sports"),
            resources = listOf("live"),
            categories = listOf("iptv", "sports")
        )
    )

    fun mergeWithBuiltinExtensions(existing: List<ExtensionItem>): List<ExtensionItem> {
        if (existing.isEmpty()) return ALL_EXTENSIONS
        val byUrl = existing.associateBy { it.manifestUrl.trim().lowercase() }
        val byId = existing.associateBy { it.id.lowercase() }

        val merged = existing.map { ext ->
            val builtin = ALL_EXTENSIONS.find {
                it.id.equals(ext.id, ignoreCase = true) ||
                    it.manifestUrl.equals(ext.manifestUrl.trim(), ignoreCase = true)
            } ?: return@map ext
            ext.copy(
                isBuiltIn = true,
                catalogs = if (ext.catalogs.size >= builtin.catalogs.size) ext.catalogs else builtin.catalogs,
                resources = ext.resources.ifEmpty { builtin.resources },
                types = ext.types.ifEmpty { builtin.types }
            )
        }.toMutableList()

        for (b in ALL_EXTENSIONS) {
            if (!byUrl.containsKey(b.manifestUrl.trim().lowercase()) &&
                !byId.containsKey(b.id.lowercase())
            ) {
                merged.add(b)
            }
        }
        return merged.sortedByDescending { it.priority }
    }
}
