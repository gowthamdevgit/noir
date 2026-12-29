package com.company.noir.data.remote

import com.company.noir.data.model.ActorCreditItem
import com.company.noir.data.model.CastMember
import com.company.noir.data.model.ContentOrigin
import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaRatings
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.PersonDetails
import com.company.noir.data.model.ReviewItem
import com.company.noir.data.model.VideoTrailerItem
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class TmdbClient(
    private val http: NoirHttpClient,
    private val baseUrl: String = "https://api.themoviedb.org/3",
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class CacheEntry<T>(
        val value: T,
        val expiresAtMs: Long
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val mediaCache = ConcurrentHashMap<String, CacheEntry<MediaItem>>()
    private val seasonCache = ConcurrentHashMap<String, CacheEntry<List<EpisodeItem>>>()
    private val personCache = ConcurrentHashMap<Int, CacheEntry<PersonDetails>>()
    private val findCache = ConcurrentHashMap<String, CacheEntry<Pair<Int, MediaType>?>>()

    private val inFlightJson = ConcurrentHashMap<String, Deferred<JsonObject?>>()

    suspend fun enrichMedia(
        item: MediaItem,
        apiKey: String
    ): MediaItem {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return item

        val resolved = resolveTmdbIdentity(item, cleanKey) ?: return item
        val (tmdbId, tmdbType) = resolved
        val details = fetchFullDetails(tmdbId, tmdbType, cleanKey) ?: return item.copy(tmdbId = tmdbId)

        val mergedRatings = details.ratings.copy(
            imdb = item.ratings.imdb ?: details.ratings.imdb,
            rottenTomatoes = item.ratings.rottenTomatoes ?: details.ratings.rottenTomatoes,
            metacritic = item.ratings.metacritic ?: details.ratings.metacritic,
            anilist = item.ratings.anilist ?: details.ratings.anilist
        )

        var mergedEpisodes = details.episodes
        if ((tmdbType == MediaType.SERIES || tmdbType == MediaType.ANIME) && (details.totalSeasons ?: 0) > 0) {
            val existingSeasons = details.episodes.groupBy { it.season }
            val season1Episodes = fetchSeasonEpisodes(tmdbId, 1, cleanKey)
            if (season1Episodes.isNotEmpty()) {
                val otherSeasons = details.episodes.filter { it.season != 1 }
                mergedEpisodes = (season1Episodes + otherSeasons).sortedWith(compareBy({ it.season }, { it.episode }))
            } else if (existingSeasons.isEmpty() && item.episodes.isNotEmpty()) {
                mergedEpisodes = item.episodes
            }
        } else if (mergedEpisodes.isEmpty()) {
            mergedEpisodes = item.episodes
        }

        // Preserve original Stremio episode metadata if TMDB returned sparse data for a season
        if (item.episodes.isNotEmpty() && mergedEpisodes.isNotEmpty()) {
            val existingMap = item.episodes.associateBy { it.season to it.episode }
            mergedEpisodes = mergedEpisodes.map { ep ->
                val prev = existingMap[ep.season to ep.episode]
                if (prev == null) ep
                else ep.copy(
                    id = prev.id,
                    thumbnailUrl = ep.thumbnailUrl ?: prev.thumbnailUrl,
                    overview = ep.overview.ifBlank { prev.overview },
                    runtimeMinutes = ep.runtimeMinutes ?: prev.runtimeMinutes,
                    released = ep.released ?: prev.released
                )
            }
        }

        return details.copy(
            id = item.id,
            title = details.title.ifBlank { item.title },
            type = item.type,
            posterUrl = details.posterUrl ?: item.posterUrl,
            backdropUrl = details.backdropUrl ?: item.backdropUrl,
            logoUrl = details.logoUrl ?: item.logoUrl,
            overview = details.overview.ifBlank { item.overview },
            genres = details.genres.ifEmpty { item.genres },
            runtimeMinutes = details.runtimeMinutes ?: item.runtimeMinutes,
            certification = details.certification ?: item.certification,
            ratings = mergedRatings,
            imdbId = details.imdbId ?: item.imdbId,
            tmdbId = tmdbId,
            anilistId = item.anilistId,
            malId = item.malId,
            audioLanguages = item.audioLanguages.ifEmpty { details.audioLanguages },
            subtitleLanguages = item.subtitleLanguages.ifEmpty { details.subtitleLanguages },
            episodes = mergedEpisodes,
            origin = item.origin ?: details.origin,
            popularity = maxOf(item.popularity, details.popularity),
            isTamilNative = item.isTamilNative || details.isTamilNative,
            isTamilDubbed = item.isTamilDubbed || details.isTamilDubbed
        )
    }

    suspend fun resolveTmdbIdentity(
        item: MediaItem,
        apiKey: String
    ): Pair<Int, MediaType>? {
        val preferredType = if (item.type == MediaType.SERIES || item.type == MediaType.ANIME) {
            MediaType.SERIES
        } else {
            MediaType.MOVIE
        }

        item.tmdbId?.takeIf { it > 0 }?.let { return it to preferredType }

        if (item.id.startsWith("tmdb:", ignoreCase = true)) {
            val parts = item.id.split(':')
            val parsedId = parts.lastOrNull()?.toIntOrNull()
            if (parsedId != null && parsedId > 0) {
                val parsedType = when {
                    parts.any { it.equals("tv", true) || it.equals("series", true) } -> MediaType.SERIES
                    parts.any { it.equals("movie", true) } -> MediaType.MOVIE
                    else -> preferredType
                }
                return parsedId to parsedType
            }
        }

        val imdbCandidate = item.imdbId?.takeIf { it.startsWith("tt") }
            ?: item.id.takeIf { it.startsWith("tt") }?.substringBefore(':')
        if (imdbCandidate != null) {
            findByImdbId(imdbCandidate, preferredType, apiKey)?.let { return it }
        }

        if (item.title.isNotBlank()) {
            return searchMultiByTitle(item.title, item.year, preferredType, apiKey)
        }
        return null
    }

    suspend fun findByImdbId(
        imdbId: String,
        preferredType: MediaType = MediaType.MOVIE,
        apiKey: String
    ): Pair<Int, MediaType>? {
        val cacheKey = "$imdbId:${preferredType.name}"
        val now = clockMs()
        findCache[cacheKey]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.value
        }

        val path = "/find/${URLEncoder.encode(imdbId, "UTF-8")}?external_source=imdb_id"
        val obj = requestJson(path, apiKey) ?: return null
        val movieHit = obj["movie_results"]?.jsonArray?.firstOrNull()?.jsonObject?.let {
            it["id"]?.jsonPrimitive?.intOrNull?.let { id -> id to MediaType.MOVIE }
        }
        val tvHit = obj["tv_results"]?.jsonArray?.firstOrNull()?.jsonObject?.let {
            it["id"]?.jsonPrimitive?.intOrNull?.let { id -> id to MediaType.SERIES }
        }
        val result = if (preferredType == MediaType.SERIES || preferredType == MediaType.ANIME) {
            tvHit ?: movieHit
        } else {
            movieHit ?: tvHit
        }
        findCache[cacheKey] = CacheEntry(result, now + 10 * 60_000L)
        return result
    }

    suspend fun searchMultiByTitle(
        title: String,
        year: Int?,
        preferredType: MediaType,
        apiKey: String
    ): Pair<Int, MediaType>? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val encoded = URLEncoder.encode(cleanTitle, "UTF-8")
        val obj = requestJson("/search/multi?query=$encoded&include_adult=false", apiKey) ?: return null
        val results = obj["results"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val candidates = results.filter { res ->
            val mediaType = res.str("media_type")
            mediaType == "movie" || mediaType == "tv"
        }
        if (candidates.isEmpty()) return null

        val best = candidates.maxByOrNull { res ->
            val mediaType = if (res.str("media_type") == "tv") MediaType.SERIES else MediaType.MOVIE
            val resTitle = res.str("title") ?: res.str("name").orEmpty()
            val resOrig = res.str("original_title") ?: res.str("original_name").orEmpty()
            val resYear = (res.str("release_date") ?: res.str("first_air_date"))?.take(4)?.toIntOrNull()
            var score = res.dbl("popularity") ?: 0.0
            if (mediaType == preferredType) score += 200.0
            if (resTitle.equals(cleanTitle, ignoreCase = true) || resOrig.equals(cleanTitle, ignoreCase = true)) {
                score += 500.0
            }
            if (year != null && resYear != null && kotlin.math.abs(year - resYear) <= 1) {
                score += 150.0
            }
            score
        } ?: return null

        val id = best["id"]?.jsonPrimitive?.intOrNull ?: return null
        val type = if (best.str("media_type") == "tv") MediaType.SERIES else MediaType.MOVIE
        return id to type
    }

    suspend fun fetchFullDetails(
        tmdbId: Int,
        mediaType: MediaType,
        apiKey: String
    ): MediaItem? {
        val isTv = mediaType == MediaType.SERIES || mediaType == MediaType.ANIME
        val cacheKey = "${if (isTv) "tv" else "movie"}:$tmdbId"
        val now = clockMs()
        mediaCache[cacheKey]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.value
        }

        val append = if (isTv) {
            "aggregate_credits,videos,images,similar,recommendations,reviews,content_ratings,external_ids"
        } else {
            "credits,videos,images,similar,recommendations,reviews,release_dates,external_ids"
        }
        val endpoint = if (isTv) "/tv/$tmdbId" else "/movie/$tmdbId"
        val path = "$endpoint?append_to_response=$append&include_image_language=en,ta,hi,ml,te,null"
        val obj = requestJson(path, apiKey) ?: return null

        val parsed = if (isTv) parseTvDetails(obj, tmdbId) else parseMovieDetails(obj, tmdbId)
        mediaCache[cacheKey] = CacheEntry(parsed, now + 15 * 60_000L)
        return parsed
    }

    suspend fun fetchSeasonEpisodes(
        tmdbTvId: Int,
        seasonNumber: Int,
        apiKey: String
    ): List<EpisodeItem> {
        val cacheKey = "$tmdbTvId:s$seasonNumber"
        val now = clockMs()
        seasonCache[cacheKey]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.value
        }

        val obj = requestJson("/tv/$tmdbTvId/season/$seasonNumber", apiKey) ?: return emptyList()
        val episodes = obj["episodes"]?.jsonArray.orEmpty().mapNotNull { elem ->
            val ep = elem as? JsonObject ?: return@mapNotNull null
            val epNum = ep["episode_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val sNum = ep["season_number"]?.jsonPrimitive?.intOrNull ?: seasonNumber
            EpisodeItem(
                id = "tmdb:$tmdbTvId:$sNum:$epNum",
                season = sNum,
                episode = epNum,
                title = ep.str("name")?.ifBlank { "Episode $epNum" } ?: "Episode $epNum",
                overview = ep.str("overview").orEmpty(),
                thumbnailUrl = tmdbImage(ep.str("still_path"), "w500"),
                released = ep.str("air_date"),
                runtimeMinutes = ep["runtime"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 },
                rating = ep.dbl("vote_average")?.takeIf { it > 0.0 }
            )
        }
        seasonCache[cacheKey] = CacheEntry(episodes, now + 15 * 60_000L)
        return episodes
    }

    suspend fun fetchPersonDetails(
        personId: Int,
        apiKey: String
    ): PersonDetails? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank() || personId <= 0) return null
        val now = clockMs()
        personCache[personId]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.value
        }

        val obj = requestJson("/person/$personId?append_to_response=combined_credits", cleanKey)
            ?: return null
        val combinedCast = obj["combined_credits"]?.jsonObject?.get("cast")?.jsonArray.orEmpty()
        val credits = combinedCast.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            val id = item["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val mType = item.str("media_type")
            if (mType != "movie" && mType != "tv") return@mapNotNull null
            val type = if (mType == "tv") MediaType.SERIES else MediaType.MOVIE
            val title = item.str("title") ?: item.str("name") ?: return@mapNotNull null
            val date = item.str("release_date") ?: item.str("first_air_date")
            ActorCreditItem(
                tmdbId = id,
                title = title,
                character = item.str("character").orEmpty(),
                mediaType = type,
                year = date?.take(4)?.toIntOrNull(),
                posterUrl = tmdbImage(item.str("poster_path"), "w342"),
                backdropUrl = tmdbImage(item.str("backdrop_path"), "w780"),
                rating = item.dbl("vote_average")?.takeIf { it > 0.0 },
                popularity = item.dbl("popularity") ?: 0.0
            )
        }
            .distinctBy { "${it.mediaType.name}:${it.tmdbId}" }
            .sortedWith(compareByDescending<ActorCreditItem> { it.popularity }.thenByDescending { it.year ?: 0 })
            .take(40)

        val person = PersonDetails(
            id = obj["id"]?.jsonPrimitive?.intOrNull ?: personId,
            name = obj.str("name").orEmpty(),
            biography = obj.str("biography").orEmpty(),
            birthday = obj.str("birthday")?.takeIf { it.isNotBlank() },
            deathday = obj.str("deathday")?.takeIf { it.isNotBlank() },
            placeOfBirth = obj.str("place_of_birth")?.takeIf { it.isNotBlank() },
            knownForDepartment = obj.str("known_for_department")?.takeIf { it.isNotBlank() },
            profileUrl = tmdbImage(obj.str("profile_path"), "w342"),
            credits = credits
        )
        personCache[personId] = CacheEntry(person, now + 20 * 60_000L)
        return person
    }

    private suspend fun requestJson(pathAndQuery: String, apiKey: String): JsonObject? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return null

        val isBearer = cleanKey.startsWith("eyJ")
        val fullUrl = buildString {
            append(baseUrl.trimEnd('/'))
            append(if (pathAndQuery.startsWith("/")) pathAndQuery else "/$pathAndQuery")
            if (!isBearer) {
                append(if (pathAndQuery.contains('?')) "&" else "?")
                append("api_key=")
                append(URLEncoder.encode(cleanKey, "UTF-8"))
            }
        }
        val headers = if (isBearer) {
            mapOf("Authorization" to "Bearer $cleanKey", "Accept" to "application/json")
        } else {
            mapOf("Accept" to "application/json")
        }

        val cacheKey = pathAndQuery
        return coroutineScope {
            val active = inFlightJson[cacheKey]
            if (active != null && active.isActive) {
                return@coroutineScope active.await()
            }
            val deferred = async {
                var result = http.getStringWithStatus(fullUrl, headers = headers)
                if (result.statusCode == 429) {
                    val waitMs = ((result.retryAfterSeconds ?: 1L).coerceIn(1L, 3L)) * 1000L
                    delay(waitMs)
                    result = http.getStringWithStatus(fullUrl, headers = headers)
                }
                when (result.statusCode) {
                    in 200..299 -> runCatching {
                        json.parseToJsonElement(result.body).jsonObject
                    }.getOrNull()
                    404 -> null
                    401, 403 -> throw IOException("TMDB request unauthorized (HTTP ${result.statusCode})")
                    429 -> throw IOException("TMDB rate limit exceeded (HTTP 429)")
                    0 -> throw IOException(result.errorMessage ?: "TMDB network failure")
                    else -> throw IOException("TMDB error (HTTP ${result.statusCode})")
                }
            }
            val raced = inFlightJson.putIfAbsent(cacheKey, deferred)
            if (raced != null && raced.isActive) {
                deferred.cancel()
                raced.await()
            } else {
                inFlightJson[cacheKey] = deferred
                try {
                    deferred.await()
                } finally {
                    inFlightJson.remove(cacheKey, deferred)
                }
            }
        }
    }

    private fun parseMovieDetails(obj: JsonObject, tmdbId: Int): MediaItem {
        val creditsObj = obj["credits"]?.jsonObject
        val cast = parseStandardCast(creditsObj)
        val (director, writers, producers, crewList) = parseStandardCrew(creditsObj)
        val videos = parseVideos(obj["videos"]?.jsonObject)
        val logoUrl = pickBestLogo(obj["images"]?.jsonObject)
        val certification = extractMovieCertification(obj["release_dates"]?.jsonObject)
        val releaseDate = obj.str("release_date")?.takeIf { it.isNotBlank() }
        val origLang = obj.str("original_language")
        val countries = obj["production_countries"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
        val companies = obj["production_companies"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
        val imdbId = obj.str("imdb_id")?.takeIf { it.startsWith("tt") }
            ?: obj["external_ids"]?.jsonObject?.str("imdb_id")?.takeIf { it.startsWith("tt") }
        val spokenLanguages = obj["spoken_languages"]?.jsonArray.orEmpty()
            .mapNotNull { elem ->
                val o = elem as? JsonObject ?: return@mapNotNull null
                o.str("english_name")?.takeIf { it.isNotBlank() } ?: mapIsoLanguage(o.str("iso_639_1"))
            }
            .distinct()

        return MediaItem(
            id = imdbId ?: "tmdb:movie:$tmdbId",
            title = obj.str("title").orEmpty(),
            originalTitle = obj.str("original_title")?.takeIf { it.isNotBlank() },
            tagline = obj.str("tagline")?.takeIf { it.isNotBlank() },
            type = MediaType.MOVIE,
            year = releaseDate?.take(4)?.toIntOrNull(),
            releaseDate = releaseDate,
            posterUrl = tmdbImage(obj.str("poster_path"), "w500"),
            backdropUrl = tmdbImage(obj.str("backdrop_path"), "w1280"),
            logoUrl = logoUrl,
            overview = obj.str("overview").orEmpty(),
            genres = parseGenres(obj),
            runtimeMinutes = obj["runtime"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 },
            certification = certification,
            ratings = MediaRatings(
                tmdb = obj.dbl("vote_average")?.takeIf { it > 0.0 },
                voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
            ),
            cast = cast,
            crew = crewList,
            director = director,
            writers = writers,
            producers = producers,
            productionCompanies = companies,
            country = countries.firstOrNull(),
            countries = countries,
            originalLanguage = mapIsoLanguage(origLang) ?: origLang,
            isTamilNative = origLang.equals("ta", ignoreCase = true),
            audioLanguages = spokenLanguages,
            videos = videos,
            similar = parseMediaList(obj["similar"]?.jsonObject, MediaType.MOVIE),
            recommendations = parseMediaList(obj["recommendations"]?.jsonObject, MediaType.MOVIE),
            reviews = parseReviews(obj["reviews"]?.jsonObject),
            imdbId = imdbId,
            tmdbId = tmdbId,
            status = obj.str("status"),
            trailerUrl = videos.firstOrNull()?.youtubeUrl,
            origin = ContentOrigin("tmdb", "TMDB", isBuiltIn = true),
            popularity = obj.dbl("popularity") ?: 0.0
        )
    }

    private fun parseTvDetails(obj: JsonObject, tmdbId: Int): MediaItem {
        val aggObj = obj["aggregate_credits"]?.jsonObject
        val cast = parseTvAggregateCast(aggObj)
        val (director, writers, producers, crewList) = parseTvAggregateCrew(aggObj)
        val creators = obj["created_by"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
        val videos = parseVideos(obj["videos"]?.jsonObject)
        val logoUrl = pickBestLogo(obj["images"]?.jsonObject)
        val certification = extractTvCertification(obj["content_ratings"]?.jsonObject)
        val firstAir = obj.str("first_air_date")?.takeIf { it.isNotBlank() }
        val origLang = obj.str("original_language")
        val countries = obj["production_countries"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
            .ifEmpty { obj["origin_country"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull } }
        val companies = obj["production_companies"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
        val imdbId = obj["external_ids"]?.jsonObject?.str("imdb_id")?.takeIf { it.startsWith("tt") }
        val epRuntime = obj["episode_run_time"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        val spokenLanguages = obj["spoken_languages"]?.jsonArray.orEmpty()
            .mapNotNull { elem ->
                val o = elem as? JsonObject ?: return@mapNotNull null
                o.str("english_name")?.takeIf { it.isNotBlank() } ?: mapIsoLanguage(o.str("iso_639_1"))
            }
            .distinct()

        // Create placeholder season episode entries only from real TMDB seasons array metadata (filled on season fetch)
        return MediaItem(
            id = imdbId ?: "tmdb:tv:$tmdbId",
            title = obj.str("name").orEmpty(),
            originalTitle = obj.str("original_name")?.takeIf { it.isNotBlank() },
            tagline = obj.str("tagline")?.takeIf { it.isNotBlank() },
            type = MediaType.SERIES,
            year = firstAir?.take(4)?.toIntOrNull(),
            releaseDate = firstAir,
            posterUrl = tmdbImage(obj.str("poster_path"), "w500"),
            backdropUrl = tmdbImage(obj.str("backdrop_path"), "w1280"),
            logoUrl = logoUrl,
            overview = obj.str("overview").orEmpty(),
            genres = parseGenres(obj),
            runtimeMinutes = epRuntime,
            certification = certification,
            ratings = MediaRatings(
                tmdb = obj.dbl("vote_average")?.takeIf { it > 0.0 },
                voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
            ),
            cast = cast,
            crew = crewList,
            director = director ?: creators.firstOrNull(),
            writers = writers,
            producers = producers,
            creators = creators,
            productionCompanies = companies,
            country = countries.firstOrNull(),
            countries = countries,
            originalLanguage = mapIsoLanguage(origLang) ?: origLang,
            isTamilNative = origLang.equals("ta", ignoreCase = true),
            audioLanguages = spokenLanguages,
            videos = videos,
            similar = parseMediaList(obj["similar"]?.jsonObject, MediaType.SERIES),
            recommendations = parseMediaList(obj["recommendations"]?.jsonObject, MediaType.SERIES),
            reviews = parseReviews(obj["reviews"]?.jsonObject),
            imdbId = imdbId,
            tmdbId = tmdbId,
            totalSeasons = obj["number_of_seasons"]?.jsonPrimitive?.intOrNull,
            totalEpisodes = obj["number_of_episodes"]?.jsonPrimitive?.intOrNull,
            status = obj.str("status"),
            trailerUrl = videos.firstOrNull()?.youtubeUrl,
            origin = ContentOrigin("tmdb", "TMDB", isBuiltIn = true),
            popularity = obj.dbl("popularity") ?: 0.0
        )
    }

    private fun parseStandardCast(credits: JsonObject?): List<CastMember> =
        credits?.get("cast")?.jsonArray.orEmpty().take(30).mapNotNull { elem ->
            val c = elem as? JsonObject ?: return@mapNotNull null
            val personId = c["id"]?.jsonPrimitive?.intOrNull
            val name = c.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CastMember(
                id = "tmdb-person-${personId ?: name.hashCode()}",
                tmdbPersonId = personId,
                name = name,
                character = c.str("character").orEmpty(),
                role = "Cast",
                department = "Acting",
                profileUrl = tmdbImage(c.str("profile_path"), "w185")
            )
        }

    private fun parseTvAggregateCast(aggCredits: JsonObject?): List<CastMember> =
        aggCredits?.get("cast")?.jsonArray.orEmpty().take(30).mapNotNull { elem ->
            val c = elem as? JsonObject ?: return@mapNotNull null
            val personId = c["id"]?.jsonPrimitive?.intOrNull
            val name = c.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val character = c["roles"]?.jsonArray.orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("character")?.takeIf { ch -> ch.isNotBlank() } }
                .distinct()
                .take(2)
                .joinToString(" / ")
            CastMember(
                id = "tmdb-person-${personId ?: name.hashCode()}",
                tmdbPersonId = personId,
                name = name,
                character = character,
                role = "Cast",
                department = "Acting",
                profileUrl = tmdbImage(c.str("profile_path"), "w185")
            )
        }

    private data class CrewExtraction(
        val director: String?,
        val writers: List<String>,
        val producers: List<String>,
        val crewList: List<CastMember>
    )

    private fun parseStandardCrew(credits: JsonObject?): CrewExtraction {
        val crewRaw = credits?.get("crew")?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val directors = mutableListOf<String>()
        val writers = mutableListOf<String>()
        val producers = mutableListOf<String>()
        val keyCrew = mutableListOf<CastMember>()

        for (member in crewRaw) {
            val name = member.str("name")?.takeIf { it.isNotBlank() } ?: continue
            val job = member.str("job").orEmpty()
            val dept = member.str("department").orEmpty()
            val personId = member["id"]?.jsonPrimitive?.intOrNull
            when {
                job.equals("Director", ignoreCase = true) -> directors.add(name)
                job.contains("Writer", true) || job.equals("Screenplay", true) || job.equals("Story", true) ->
                    writers.add(name)
                job.equals("Producer", true) || job.equals("Executive Producer", true) ->
                    producers.add(name)
            }
            if (job in setOf("Director", "Writer", "Screenplay", "Story", "Producer", "Director of Photography", "Original Music Composer")) {
                keyCrew.add(
                    CastMember(
                        id = "tmdb-crew-${personId ?: name.hashCode()}-$job",
                        tmdbPersonId = personId,
                        name = name,
                        character = "",
                        role = job,
                        department = dept.ifBlank { "Crew" },
                        profileUrl = tmdbImage(member.str("profile_path"), "w185")
                    )
                )
            }
        }
        return CrewExtraction(
            director = directors.distinct().take(2).joinToString(", ").ifBlank { null },
            writers = writers.distinct().take(5),
            producers = producers.distinct().take(5),
            crewList = keyCrew.distinctBy { "${it.tmdbPersonId}:${it.role}" }.take(15)
        )
    }

    private fun parseTvAggregateCrew(aggCredits: JsonObject?): CrewExtraction {
        val crewRaw = aggCredits?.get("crew")?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val directors = mutableListOf<String>()
        val writers = mutableListOf<String>()
        val producers = mutableListOf<String>()
        val keyCrew = mutableListOf<CastMember>()

        for (member in crewRaw) {
            val name = member.str("name")?.takeIf { it.isNotBlank() } ?: continue
            val personId = member["id"]?.jsonPrimitive?.intOrNull
            val dept = member.str("department").orEmpty()
            val jobs = member["jobs"]?.jsonArray.orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("job")?.takeIf { j -> j.isNotBlank() } }
            for (job in jobs) {
                when {
                    job.contains("Director", true) && dept.equals("Directing", true) -> directors.add(name)
                    job.contains("Writer", true) || job.equals("Screenplay", true) || dept.equals("Writing", true) ->
                        writers.add(name)
                    job.equals("Producer", true) || job.equals("Executive Producer", true) ->
                        producers.add(name)
                }
                if (job in setOf("Director", "Series Director", "Writer", "Screenplay", "Executive Producer", "Producer")) {
                    keyCrew.add(
                        CastMember(
                            id = "tmdb-crew-${personId ?: name.hashCode()}-$job",
                            tmdbPersonId = personId,
                            name = name,
                            character = "",
                            role = job,
                            department = dept.ifBlank { "Crew" },
                            profileUrl = tmdbImage(member.str("profile_path"), "w185")
                        )
                    )
                }
            }
        }
        return CrewExtraction(
            director = directors.distinct().take(2).joinToString(", ").ifBlank { null },
            writers = writers.distinct().take(5),
            producers = producers.distinct().take(5),
            crewList = keyCrew.distinctBy { "${it.tmdbPersonId}:${it.role}" }.take(15)
        )
    }

    private fun parseVideos(videosObj: JsonObject?): List<VideoTrailerItem> {
        val raw = videosObj?.get("results")?.jsonArray.orEmpty().mapNotNull { elem ->
            val v = elem as? JsonObject ?: return@mapNotNull null
            val key = v.str("key")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val site = v.str("site") ?: "YouTube"
            VideoTrailerItem(
                id = v.str("id") ?: key,
                name = v.str("name") ?: "Trailer",
                key = key,
                site = site,
                type = v.str("type") ?: "Trailer",
                official = v["official"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            )
        }
        return raw.filter { it.site.equals("YouTube", ignoreCase = true) }
            .sortedWith(
                compareByDescending<VideoTrailerItem> { it.type.equals("Trailer", true) }
                    .thenByDescending { it.official }
                    .thenByDescending { it.type.equals("Teaser", true) }
            )
            .take(10)
    }

    private fun pickBestLogo(imagesObj: JsonObject?): String? {
        val logos = imagesObj?.get("logos")?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
            .filter {
                val path = it.str("file_path").orEmpty()
                path.isNotBlank() && !path.endsWith(".svg", ignoreCase = true)
            }
        val best = logos.sortedWith(
            compareByDescending<JsonObject> { it.str("iso_639_1") == "en" }
                .thenByDescending { it.dbl("vote_average") ?: 0.0 }
        ).firstOrNull()
        return tmdbImage(best?.str("file_path"), "w500")
    }

    private fun extractMovieCertification(releaseDatesObj: JsonObject?): String? {
        val results = releaseDatesObj?.get("results")?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        fun findForCountry(iso: String): String? = results
            .firstOrNull { it.str("iso_3166_1").equals(iso, ignoreCase = true) }
            ?.get("release_dates")?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("certification")?.trim()?.takeIf { c -> c.isNotBlank() } }
            .firstOrNull()

        return findForCountry("IN") ?: findForCountry("US") ?: results.firstNotNullOfOrNull { country ->
            country["release_dates"]?.jsonArray.orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("certification")?.trim()?.takeIf { c -> c.isNotBlank() } }
                .firstOrNull()
        }
    }

    private fun extractTvCertification(contentRatingsObj: JsonObject?): String? {
        val results = contentRatingsObj?.get("results")?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        fun findForCountry(iso: String): String? = results
            .firstOrNull { it.str("iso_3166_1").equals(iso, ignoreCase = true) }
            ?.str("rating")?.trim()?.takeIf { it.isNotBlank() }

        return findForCountry("IN") ?: findForCountry("US") ?: results.firstNotNullOfOrNull {
            it.str("rating")?.trim()?.takeIf { r -> r.isNotBlank() }
        }
    }

    private fun parseMediaList(listObj: JsonObject?, defaultType: MediaType): List<MediaItem> =
        listObj?.get("results")?.jsonArray.orEmpty().take(16).mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = o.str("title") ?: o.str("name") ?: return@mapNotNull null
            val isTv = defaultType == MediaType.SERIES || defaultType == MediaType.ANIME || o.str("name") != null
            val date = o.str("release_date") ?: o.str("first_air_date")
            val lang = o.str("original_language")
            MediaItem(
                id = if (isTv) "tmdb:tv:$id" else "tmdb:movie:$id",
                title = title,
                type = if (isTv) MediaType.SERIES else MediaType.MOVIE,
                year = date?.take(4)?.toIntOrNull(),
                releaseDate = date,
                posterUrl = tmdbImage(o.str("poster_path"), "w342"),
                backdropUrl = tmdbImage(o.str("backdrop_path"), "w780"),
                overview = o.str("overview").orEmpty(),
                ratings = MediaRatings(
                    tmdb = o.dbl("vote_average")?.takeIf { it > 0.0 },
                    voteCount = o["vote_count"]?.jsonPrimitive?.intOrNull
                ),
                originalLanguage = mapIsoLanguage(lang) ?: lang,
                isTamilNative = lang.equals("ta", ignoreCase = true),
                tmdbId = id,
                popularity = o.dbl("popularity") ?: 0.0
            )
        }

    private fun parseReviews(reviewsObj: JsonObject?): List<ReviewItem> =
        reviewsObj?.get("results")?.jsonArray.orEmpty().take(8).mapNotNull { elem ->
            val r = elem as? JsonObject ?: return@mapNotNull null
            val content = r.str("content")?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val authorDetails = r["author_details"]?.jsonObject
            ReviewItem(
                id = r.str("id") ?: content.hashCode().toString(),
                author = r.str("author")?.ifBlank { "TMDB Reviewer" } ?: "TMDB Reviewer",
                content = content,
                rating = authorDetails?.dbl("rating")?.takeIf { it > 0.0 },
                createdAt = r.str("created_at")?.take(10)
            )
        }

    private fun parseGenres(obj: JsonObject): List<String> =
        obj["genres"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }

    private fun tmdbImage(path: String?, size: String): String? {
        val clean = path?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        return if (clean.startsWith("http")) clean
        else "https://image.tmdb.org/t/p/$size${if (clean.startsWith("/")) clean else "/$clean"}"
    }

    private fun mapIsoLanguage(iso: String?): String? = when (iso?.lowercase(Locale.US)) {
        "ta" -> "Tamil"
        "en" -> "English"
        "hi" -> "Hindi"
        "ml" -> "Malayalam"
        "te" -> "Telugu"
        "kn" -> "Kannada"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        "es" -> "Spanish"
        "fr" -> "French"
        "de" -> "German"
        "it" -> "Italian"
        "zh" -> "Chinese"
        else -> iso?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonElement)?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull

    private fun JsonObject.dbl(key: String): Double? =
        (this[key] as? JsonElement)?.takeIf { it !is JsonNull }?.jsonPrimitive?.doubleOrNull
}
