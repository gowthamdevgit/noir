package com.company.noir.data.remote

import com.company.noir.core.ExtensionClassifier
import com.company.noir.core.LiveTvParsers
import com.company.noir.core.Ranking
import com.company.noir.core.TamilLanguageDetector
import com.company.noir.core.TimeFormatters
import com.company.noir.core.UrlValidator
import com.company.noir.data.model.CastMember
import com.company.noir.data.model.ContentOrigin
import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.ExtensionInstallPreview
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaRatings
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.StremioCatalogRef
import com.company.noir.data.model.SubtitleTrackInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class DiscoverAddonItem(
    val id: String,
    val name: String,
    val description: String,
    val manifestUrl: String,
    val kind: ExtensionKind,
    val badge: String
)

class ApiClients(
    private val http: NoirHttpClient = NoirHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true }

    val discoverExtensions: List<DiscoverAddonItem> = listOf(
        DiscoverAddonItem(
            id = "com.linvo.cinemeta",
            name = "Cinemeta",
            description = "Official Stremio movies & series metadata and discovery catalogs.",
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
            kind = ExtensionKind.STREMIO,
            badge = "Catalog"
        ),
        DiscoverAddonItem(
            id = "community.seetiyo",
            name = "Seetiyo Tamil",
            description = "Tamil movies, series, OTT releases, and Tamil dubbed picks.",
            manifestUrl = "https://seetiyo.aatralabs.workers.dev/manifest.json",
            kind = ExtensionKind.STREMIO,
            badge = "Tamil"
        ),
        DiscoverAddonItem(
            id = "org.nuvio.regionalcatalog",
            name = "Nuvio Regional Tamil",
            description = "Curated Tamil discovery rows backed by TMDB.",
            manifestUrl = "https://rohithselvaraj.github.io/Nuvio-Regional-Catalog/tamil/manifest.json",
            kind = ExtensionKind.STREMIO,
            badge = "Tamil"
        ),
        DiscoverAddonItem(
            id = "in.rdata.indiastreams",
            name = "IndiaStreams",
            description = "Trending Indian movies & series across streaming services.",
            manifestUrl = "https://indiastreams.rdata.in/manifest.json",
            kind = ExtensionKind.STREMIO,
            badge = "India"
        ),
        DiscoverAddonItem(
            id = "org.stremio.opensubtitlesv3",
            name = "OpenSubtitles v3",
            description = "Official Stremio subtitle catalog supporting Tamil & English.",
            manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
            kind = ExtensionKind.STREMIO,
            badge = "Subtitles"
        ),
        DiscoverAddonItem(
            id = "builtin_m3u_tamil",
            name = "iptv-org Tamil TV",
            description = "Publicly listed Tamil live television streams.",
            manifestUrl = "https://iptv-org.github.io/iptv/languages/tam.m3u",
            kind = ExtensionKind.M3U,
            badge = "Live TV"
        ),
        DiscoverAddonItem(
            id = "builtin_m3u_sports",
            name = "iptv-org Sports",
            description = "Publicly listed global sports live channels.",
            manifestUrl = "https://iptv-org.github.io/iptv/categories/sports.m3u",
            kind = ExtensionKind.M3U,
            badge = "Sports"
        )
    )

    private fun baseUrlFromManifest(manifestUrl: String): String {
        val clean = manifestUrl.substringBefore('?')
        return clean.removeSuffix("/manifest.json").removeSuffix("/")
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    suspend fun inspectExtensionUrl(rawUrl: String, allowLan: Boolean = false): ExtensionInstallPreview {
        if (UrlValidator.isCloudStreamPackage(rawUrl)) {
            return ExtensionInstallPreview(
                name = rawUrl.substringAfterLast('/'),
                version = "unsupported",
                description = "CloudStream (.cs3) bytecode packages are blocked for security.",
                kind = ExtensionKind.CLOUDSTREAM_UNSUPPORTED,
                manifestUrl = rawUrl,
                warning = "Executable .cs3 plugins cannot be loaded safely. Use Stremio manifests, Nuvio repos, or M3U playlists.",
                isSupported = false
            )
        }
        val kind = ExtensionClassifier.classifyUrl(rawUrl)
        if (kind == ExtensionKind.M3U) {
            val content = http.getString(rawUrl, allowLan = allowLan)
            val parsed = LiveTvParsers.parseM3uPlaylist(content)
            return ExtensionInstallPreview(
                name = rawUrl.substringAfterLast('/').substringBefore('?').ifBlank { "IPTV Playlist" },
                version = "1.0.0",
                description = "M3U playlist containing ${parsed.size} live channels.",
                kind = ExtensionKind.M3U,
                manifestUrl = rawUrl,
                types = listOf("tv"),
                resources = listOf("live"),
                isSupported = parsed.isNotEmpty()
            )
        }

        val body = http.getString(rawUrl, allowLan = allowLan)
        val obj = json.parseToJsonElement(body).jsonObject
        val hasProviders = obj.containsKey("providers") && obj["providers"] is JsonArray
        val resolvedKind = ExtensionClassifier.classifyFromManifestJson(rawUrl, hasProviders)
        val name = obj.str("name") ?: obj.str("id") ?: "Unnamed Extension"
        val version = obj.str("version") ?: "1.0.0"
        val description = obj.str("description").orEmpty()
        val logo = obj.str("logo")
        val types = obj["types"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        val resources = obj["resources"]?.jsonArray?.mapNotNull { elem ->
            when (elem) {
                is JsonPrimitive -> elem.contentOrNull
                is JsonObject -> elem.str("name")
                else -> null
            }
        }.orEmpty()
        val catalogs = obj["catalogs"]?.jsonArray?.mapNotNull { elem ->
            val c = elem as? JsonObject ?: return@mapNotNull null
            val cid = c.str("id") ?: return@mapNotNull null
            val ctype = c.str("type") ?: "movie"
            val cname = c.str("name") ?: cid
            val extra = c["extra"]?.jsonArray?.mapNotNull { e ->
                (e as? JsonObject)?.str("name")
            }.orEmpty()
            StremioCatalogRef(cid, ctype, cname, extra)
        }.orEmpty()

        return ExtensionInstallPreview(
            name = name,
            version = version,
            description = if (hasProviders) {
                val count = obj["providers"]?.jsonArray?.size ?: 0
                "$description ($count providers in repo manifest)".trim()
            } else {
                description
            },
            kind = resolvedKind,
            manifestUrl = rawUrl,
            iconUrl = logo,
            types = types,
            resources = resources,
            catalogs = catalogs,
            isSupported = true
        )
    }

    suspend fun fetchStremioCatalog(
        extension: ExtensionItem,
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genre: String? = null,
        skip: Int = 0
    ): List<MediaItem> {
        val base = baseUrlFromManifest(extension.manifestUrl)
        val extraParts = buildList {
            if (!searchQuery.isNullOrBlank()) add("search=${encode(searchQuery)}")
            if (!genre.isNullOrBlank()) add("genre=${encode(genre)}")
            if (skip > 0) add("skip=$skip")
        }
        val url = if (extraParts.isEmpty()) {
            "$base/catalog/$type/$catalogId.json"
        } else {
            "$base/catalog/$type/$catalogId/${extraParts.joinToString("&")}.json"
        }

        val body = http.getString(url)
        val root = json.parseToJsonElement(body).jsonObject
        val metas = root["metas"]?.jsonArray ?: return emptyList()
        return metas.mapNotNull { elem ->
            val meta = elem as? JsonObject ?: return@mapNotNull null
            parseStremioMeta(meta, extension)
        }
    }

    suspend fun fetchStremioMeta(
        extension: ExtensionItem,
        type: String,
        mediaId: String
    ): MediaItem? {
        val base = baseUrlFromManifest(extension.manifestUrl)
        val url = "$base/meta/$type/${encode(mediaId)}.json"
        val body = http.getString(url)
        val meta = json.parseToJsonElement(body).jsonObject["meta"]?.jsonObject ?: return null
        return parseStremioMeta(meta, extension)
    }

    suspend fun fetchStremioStreams(
        extension: ExtensionItem,
        type: String,
        mediaId: String
    ): List<StreamSource> {
        val base = baseUrlFromManifest(extension.manifestUrl)
        val url = "$base/stream/$type/${encode(mediaId)}.json"
        val body = http.getString(url)
        val root = json.parseToJsonElement(body).jsonObject
        val arr = root["streams"]?.jsonArray ?: return emptyList()
        return arr.mapIndexedNotNull { idx, elem ->
            val s = elem as? JsonObject ?: return@mapIndexedNotNull null
            parseStremioStream(s, extension, idx)
        }
    }

    suspend fun fetchStremioSubtitles(
        extension: ExtensionItem,
        type: String,
        mediaId: String
    ): List<SubtitleTrackInfo> {
        val base = baseUrlFromManifest(extension.manifestUrl)
        val url = "$base/subtitles/$type/${encode(mediaId)}.json"
        val body = http.getString(url)
        val arr = json.parseToJsonElement(body).jsonObject["subtitles"]?.jsonArray ?: return emptyList()
        return arr.mapIndexedNotNull { idx, elem ->
            val o = elem as? JsonObject ?: return@mapIndexedNotNull null
            val subUrl = o.str("url") ?: return@mapIndexedNotNull null
            val lang = o.str("lang") ?: "und"
            SubtitleTrackInfo(
                id = o.str("id") ?: "${extension.id}_sub_$idx",
                url = subUrl,
                lang = lang,
                label = "${lang.uppercase(Locale.US)} · ${extension.name}",
                provider = extension.name
            )
        }
    }

    suspend fun fetchAniListTrending(limit: Int = 20): List<MediaItem> {
        val query = """
            {"query":"query(${"$"}perPage:Int){Page(page:1,perPage:${"$"}perPage){media(type:ANIME,sort:TRENDING_DESC){id idMal title{english romaji native} description coverImage{large extraLarge} bannerImage averageScore episodes seasonYear genres format status}}}","variables":{"perPage":$limit}}
        """.trimIndent()
        val body = http.postJson("https://graphql.anilist.co", query)
        val arr = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject
            ?.get("Page")?.jsonObject?.get("media")?.jsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            parseAniListItem(o)
        }
    }

    suspend fun searchAniList(queryText: String, limit: Int = 20): List<MediaItem> {
        val escaped = queryText.replace("\\", "\\\\").replace("\"", "\\\"")
        val query = """
            {"query":"query(${"$"}search:String,${"$"}perPage:Int){Page(page:1,perPage:${"$"}perPage){media(type:ANIME,search:${"$"}search,sort:POPULARITY_DESC){id idMal title{english romaji native} description coverImage{large extraLarge} bannerImage averageScore episodes seasonYear genres format status}}}","variables":{"search":"$escaped","perPage":$limit}}
        """.trimIndent()
        val body = http.postJson("https://graphql.anilist.co", query)
        val arr = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject
            ?.get("Page")?.jsonObject?.get("media")?.jsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            parseAniListItem(o)
        }
    }

    suspend fun fetchM3uPlaylist(
        url: String,
        playlistId: String,
        defaultLanguage: String? = null,
        allowLan: Boolean = false
    ): List<LiveTvChannel> {
        val body = http.getString(url, allowLan = allowLan)
        return LiveTvParsers.parseM3uPlaylist(body, playlistId, defaultLanguage)
    }

    suspend fun fetchTmdbTrending(apiKey: String, mediaType: String = "movie"): List<MediaItem> {
        if (apiKey.isBlank()) return emptyList()
        val url = "https://api.themoviedb.org/3/trending/$mediaType/week?api_key=${encode(apiKey)}"
        val body = http.getString(url)
        val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
        return results.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = o.str("title") ?: o.str("name") ?: return@mapNotNull null
            val posterPath = o.str("poster_path")
            val backdropPath = o.str("backdrop_path")
            val year = (o.str("release_date") ?: o.str("first_air_date"))?.take(4)?.toIntOrNull()
            val origLang = o.str("original_language")
            MediaItem(
                id = "tmdb:$id",
                tmdbId = id,
                title = title,
                type = if (mediaType == "tv") MediaType.SERIES else MediaType.MOVIE,
                year = year,
                posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/original$it" },
                overview = o.str("overview").orEmpty(),
                ratings = MediaRatings(tmdb = o["vote_average"]?.jsonPrimitive?.doubleOrNull),
                originalLanguage = origLang,
                isTamilNative = origLang == "ta",
                origin = ContentOrigin("tmdb", "TMDB", false),
                popularity = o["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            )
        }
    }

    suspend fun fetchMdbListRatings(apiKey: String, imdbId: String): MediaRatings? {
        if (apiKey.isBlank() || imdbId.isBlank()) return null
        val url = "https://mdblist.com/api/?apikey=${encode(apiKey)}&i=${encode(imdbId)}"
        val body = http.getString(url)
        val obj = json.parseToJsonElement(body).jsonObject
        val ratingsArr = obj["ratings"]?.jsonArray.orEmpty()
        var imdb: Double? = null
        var rt: Int? = null
        var meta: Int? = null
        var tmdb: Double? = null
        ratingsArr.forEach { elem ->
            val r = elem as? JsonObject ?: return@forEach
            val src = r.str("source")?.lowercase(Locale.US)
            val valNum = r["value"]?.jsonPrimitive?.doubleOrNull
            when (src) {
                "imdb" -> imdb = valNum
                "tomatoes" -> rt = valNum?.toInt()
                "metacritic" -> meta = valNum?.toInt()
                "tmdb" -> tmdb = valNum?.div(10.0)
            }
        }
        return MediaRatings(imdb = imdb, tmdb = tmdb, rottenTomatoes = rt, metacritic = meta)
    }

    suspend fun fetchPersonalServerItems(
        server: PersonalServerConfig,
        allowLan: Boolean = true
    ): List<MediaItem> {
        val base = server.baseUrl.trimEnd('/')
        val url = "$base/Users/${server.userId}/Items?IncludeItemTypes=Movie,Series&Recursive=true&Limit=40"
        val headers = buildMap {
            if (server.accessToken.isNotBlank()) {
                put("X-Emby-Token", server.accessToken)
            }
        }
        val body = http.getString(url, headers = headers, allowLan = allowLan)
        val items = json.parseToJsonElement(body).jsonObject["Items"]?.jsonArray ?: return emptyList()
        return items.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o.str("Id") ?: return@mapNotNull null
            val name = o.str("Name") ?: return@mapNotNull null
            val isSeries = o.str("Type").equals("Series", ignoreCase = true)
            MediaItem(
                id = "${server.serverType.lowercase(Locale.US)}:${server.id}:$id",
                title = name,
                type = if (isSeries) MediaType.SERIES else MediaType.MOVIE,
                year = o["ProductionYear"]?.jsonPrimitive?.intOrNull,
                posterUrl = "$base/Items/$id/Images/Primary?maxWidth=400",
                backdropUrl = "$base/Items/$id/Images/Backdrop?maxWidth=1280",
                overview = o.str("Overview").orEmpty(),
                ratings = MediaRatings(imdb = o["CommunityRating"]?.jsonPrimitive?.doubleOrNull),
                origin = ContentOrigin(server.id, server.name, false)
            )
        }
    }

    suspend fun probeStreamHealth(url: String, headers: Map<String, String> = emptyMap(), allowLan: Boolean = false): Pair<String, Long> {
        return http.probeStreamHealth(url, headers, allowLan)
    }

    private fun parseStremioMeta(obj: JsonObject, extension: ExtensionItem): MediaItem? {
        val id = obj.str("id") ?: return null
        val name = obj.str("name") ?: return null
        val rawType = obj.str("type")?.lowercase(Locale.US) ?: "movie"
        val type = when {
            rawType == "series" -> MediaType.SERIES
            rawType == "anime" -> MediaType.ANIME
            rawType == "tv" || rawType == "channel" -> MediaType.LIVE
            else -> MediaType.MOVIE
        }
        val year = obj.str("year")?.take(4)?.toIntOrNull()
            ?: obj.str("releaseInfo")?.take(4)?.toIntOrNull()
        val genres = obj["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        val description = obj.str("description").orEmpty()
        val runtime = obj.str("runtime")?.let { Regex("""(\d+)""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        val imdbRating = obj.str("imdbRating")?.toDoubleOrNull()
        val cast = obj["cast"]?.jsonArray?.mapIndexedNotNull { idx, elem ->
            elem.jsonPrimitive.contentOrNull?.let { CastMember(id = "cast_$idx", name = it) }
        }.orEmpty()
        val episodes = obj["videos"]?.jsonArray?.mapNotNull { elem ->
            val v = elem as? JsonObject ?: return@mapNotNull null
            val vid = v.str("id") ?: return@mapNotNull null
            EpisodeItem(
                id = vid,
                season = v["season"]?.jsonPrimitive?.intOrNull ?: 1,
                episode = v["episode"]?.jsonPrimitive?.intOrNull ?: v["number"]?.jsonPrimitive?.intOrNull ?: 1,
                title = v.str("title") ?: v.str("name") ?: "Episode",
                overview = v.str("overview").orEmpty(),
                thumbnailUrl = v.str("thumbnail"),
                released = v.str("released")
            )
        }.orEmpty()
        val isTamil = extension.isRegionalTamil ||
            TamilLanguageDetector.isTamilText("$name $description ${obj.str("language").orEmpty()}")

        return MediaItem(
            id = id,
            imdbId = if (id.startsWith("tt")) id else obj.str("imdb_id"),
            tmdbId = if (id.startsWith("tmdb:")) id.removePrefix("tmdb:").toIntOrNull() else null,
            title = name,
            type = type,
            year = year,
            releaseDate = obj.str("releaseInfo"),
            posterUrl = obj.str("poster"),
            backdropUrl = obj.str("background") ?: obj.str("poster"),
            logoUrl = obj.str("logo"),
            overview = description,
            genres = genres,
            runtimeMinutes = runtime,
            ratings = MediaRatings(imdb = imdbRating),
            cast = cast,
            director = obj["director"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull,
            country = obj.str("country"),
            originalLanguage = obj.str("language"),
            isTamilNative = isTamil,
            episodes = episodes,
            origin = ContentOrigin(extension.id, extension.name, extension.isBuiltIn)
        )
    }

    private fun parseStremioStream(obj: JsonObject, extension: ExtensionItem, index: Int): StreamSource? {
        val url = obj.str("url")?.takeIf { it.isNotBlank() }
        val infoHash = obj.str("infoHash")?.takeIf { it.isNotBlank() }
        val externalUrl = obj.str("externalUrl")?.takeIf { it.isNotBlank() }
        if (url == null && infoHash == null && externalUrl == null) return null

        val rawName = obj.str("name").orEmpty()
        val rawTitle = obj.str("title") ?: obj.str("description").orEmpty()
        val combined = "$rawName $rawTitle"
        val detection = TamilLanguageDetector.detect(rawName, rawTitle)
        val height = Ranking.parseResolutionHeight(combined)
        val sizeBytes = Ranking.parseSizeBytes(combined)
        val seeders = Ranking.parseSeeders(combined)
        val isTorrent = infoHash != null || UrlValidator.isMagnetOrTorrent(url)
        val isExternalOnly = externalUrl != null && url == null && infoHash == null
        val format = when {
            isTorrent -> StreamFormat.MAGNET
            url?.contains(".m3u8", ignoreCase = true) == true -> StreamFormat.HLS
            url?.contains(".mpd", ignoreCase = true) == true -> StreamFormat.DASH
            url?.contains(".mp4", ignoreCase = true) == true -> StreamFormat.MP4
            url?.contains(".mkv", ignoreCase = true) == true -> StreamFormat.MKV
            url?.contains(".webm", ignoreCase = true) == true -> StreamFormat.WEBM
            url != null -> StreamFormat.DIRECT
            else -> StreamFormat.UNKNOWN
        }
        val headers = obj["behaviorHints"]?.jsonObject
            ?.get("proxyHeaders")?.jsonObject
            ?.get("request")?.jsonObject
            ?.entries?.mapNotNull { (k, v) -> v.jsonPrimitive.contentOrNull?.let { k to it } }
            ?.toMap().orEmpty()
        val isCached = rawName.contains("⚡") || rawName.contains("[RD+]", true) ||
            rawName.contains("[TB+]", true) || rawName.contains("[AD+]", true) ||
            rawName.contains("[PM+]", true) || rawName.contains("cached", true)
        val trackers = obj["sources"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.removePrefix("tracker:")?.trim() }
            .filter {
                it.startsWith("udp://", true) || it.startsWith("http://", true) || it.startsWith("https://", true)
            }
            .distinct()
        val inlineSubs = obj["subtitles"]?.jsonArray.orEmpty().mapIndexedNotNull { subIdx, subElem ->
            val subObj = subElem as? JsonObject ?: return@mapIndexedNotNull null
            val subUrl = subObj.str("url")?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val subLang = subObj.str("lang") ?: "en"
            SubtitleTrackInfo(
                id = subObj.str("id") ?: "${extension.id}_sub_${index}_$subIdx",
                url = subUrl,
                lang = subLang,
                label = subObj.str("label") ?: subLang.uppercase(),
                provider = extension.name,
                isEmbedded = false
            )
        }
        val parsedLanguages = extractStreamLanguages(combined, detection.hasTamil)
        val isMultiAudio = detection.reasons.any { it.contains("Multi", ignoreCase = true) } ||
            parsedLanguages.size >= 2 ||
            Regex("""\b(multi[- ]?audio|dual[- ]?audio|multi[- ]?lang|hin[- ._]?tam|tam[- ._]?tel|tam[- ._]?eng)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(combined)
        val audioChannels = Regex("""\b(7\.1|5\.1|2\.0)\b""").find(combined)?.groupValues?.get(1)

        return StreamSource(
            id = "${extension.id}_s_${index}_${(url ?: infoHash ?: externalUrl).hashCode()}",
            providerId = extension.id,
            providerName = rawName.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: extension.name,
            providerLogoUrl = extension.iconUrl,
            title = rawTitle.ifBlank { rawName.ifBlank { extension.name } },
            description = rawName,
            url = url ?: externalUrl,
            infoHash = infoHash,
            fileIdx = obj["fileIdx"]?.jsonPrimitive?.intOrNull,
            trackers = trackers,
            format = format,
            resolution = when {
                height >= 2160 -> "4K"
                height >= 1080 -> "1080p"
                height >= 720 -> "720p"
                height >= 480 -> "480p"
                else -> null
            },
            resolutionHeight = height,
            codec = Ranking.parseCodec(combined),
            hdrTag = Ranking.parseHdrTag(combined),
            audioCodec = Ranking.parseAudioCodec(combined),
            audioChannels = audioChannels,
            languages = parsedLanguages,
            isMultiAudio = isMultiAudio,
            hasTamilAudio = detection.hasTamil,
            tamilConfidence = detection.confidence,
            audioState = detection.state,
            sizeBytes = sizeBytes,
            sizeLabel = TimeFormatters.formatBytes(sizeBytes).takeIf { it.isNotBlank() },
            seeders = seeders,
            isCached = isCached,
            isDirectPlayable = url != null && !isTorrent && !isExternalOnly,
            isExternalOnly = isExternalOnly,
            isTorrent = isTorrent,
            headers = headers,
            subtitles = inlineSubs
        )
    }

    private fun extractStreamLanguages(text: String, hasTamil: Boolean): List<String> {
        val known = listOf(
            "Tamil" to Regex("""\b(tamil|tam|தமிழ்)\b""", RegexOption.IGNORE_CASE),
            "English" to Regex("""\b(english|eng)\b""", RegexOption.IGNORE_CASE),
            "Hindi" to Regex("""\b(hindi|hin)\b""", RegexOption.IGNORE_CASE),
            "Telugu" to Regex("""\b(telugu|tel)\b""", RegexOption.IGNORE_CASE),
            "Malayalam" to Regex("""\b(malayalam|mal)\b""", RegexOption.IGNORE_CASE),
            "Kannada" to Regex("""\b(kannada|kan)\b""", RegexOption.IGNORE_CASE),
            "Japanese" to Regex("""\b(japanese|jpn|jap)\b""", RegexOption.IGNORE_CASE),
            "Korean" to Regex("""\b(korean|kor)\b""", RegexOption.IGNORE_CASE),
            "Spanish" to Regex("""\b(spanish|esp|spa)\b""", RegexOption.IGNORE_CASE),
            "French" to Regex("""\b(french|fre|fra)\b""", RegexOption.IGNORE_CASE)
        )
        val found = mutableListOf<String>()
        if (hasTamil) found.add("Tamil")
        for ((label, regex) in known) {
            if (regex.containsMatchIn(text) && !found.contains(label)) {
                found.add(label)
            }
        }
        return found
    }

    private fun parseAniListItem(obj: JsonObject): MediaItem? {
        val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
        val titleObj = obj["title"]?.jsonObject
        val title = titleObj?.str("english") ?: titleObj?.str("romaji") ?: titleObj?.str("native") ?: return null
        val cover = obj["coverImage"]?.jsonObject
        val desc = obj.str("description").orEmpty().replace(Regex("<[^>]+>"), "")
        val genres = obj["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        return MediaItem(
            id = "anilist:$id",
            anilistId = id,
            malId = obj["idMal"]?.jsonPrimitive?.intOrNull,
            title = title,
            type = MediaType.ANIME,
            year = obj["seasonYear"]?.jsonPrimitive?.intOrNull,
            posterUrl = cover?.str("extraLarge") ?: cover?.str("large"),
            backdropUrl = obj.str("bannerImage") ?: cover?.str("extraLarge"),
            overview = desc,
            genres = genres,
            ratings = MediaRatings(anilist = obj["averageScore"]?.jsonPrimitive?.intOrNull),
            totalEpisodes = obj["episodes"]?.jsonPrimitive?.intOrNull,
            status = obj.str("status"),
            origin = ContentOrigin("anilist", "AniList", true)
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
