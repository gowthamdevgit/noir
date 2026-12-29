package com.company.noir

import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaRatings
import com.company.noir.data.model.MediaType
import com.company.noir.data.remote.NoirHttpClient
import com.company.noir.data.remote.TmdbClient
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbClientTest {

    @Test
    fun convertsImdbIdAndEnrichesMovieCastCrewVideosReviewsAndRecommendations() = runTest {
        val http = mockk<NoirHttpClient>()
        coEvery {
            http.getStringWithStatus(match { it.contains("/find/tt1234567") }, any(), any(), any())
        } returns NoirHttpClient.HttpTextResult(
            statusCode = 200,
            body = """{"movie_results":[{"id":550}],"tv_results":[]}""",
            finalUrl = "redacted",
            contentType = "application/json"
        )

        val moviePayload = """
            {
              "id": 550,
              "imdb_id": "tt1234567",
              "title": "Vikram",
              "original_title": "விக்ரம்",
              "tagline": "Once upon a time there lived a ghost",
              "release_date": "2022-06-03",
              "runtime": 175,
              "overview": "A special agent investigates masked vigilante killings.",
              "vote_average": 8.4,
              "vote_count": 3200,
              "original_language": "ta",
              "status": "Released",
              "poster_path": "/vikram_poster.jpg",
              "backdrop_path": "/vikram_backdrop.jpg",
              "genres": [{"id": 28, "name": "Action"}],
              "production_countries": [{"name": "India"}],
              "production_companies": [{"name": "Raaj Kamal Films International"}],
              "spoken_languages": [{"iso_639_1": "ta", "english_name": "Tamil"}],
              "images": {
                "logos": [{"iso_639_1": "en", "file_path": "/vikram_logo.png", "vote_average": 5.5}]
              },
              "release_dates": {
                "results": [{"iso_3166_1": "IN", "release_dates": [{"certification": "UA"}]}]
              },
              "credits": {
                "cast": [
                  {"id": 9001, "name": "Kamal Haasan", "character": "Vikram", "profile_path": "/kamal.jpg"},
                  {"id": 9002, "name": "Unknown Actor", "character": "Officer", "profile_path": null}
                ],
                "crew": [
                  {"id": 9101, "name": "Lokesh Kanagaraj", "job": "Director", "department": "Directing", "profile_path": "/lokesh.jpg"},
                  {"id": 9102, "name": "Rathna Kumar", "job": "Writer", "department": "Writing"},
                  {"id": 9103, "name": "R. Mahendran", "job": "Producer", "department": "Production"}
                ]
              },
              "videos": {
                "results": [{"id": "v1", "key": "OKBMCL-frPU", "name": "Official Trailer", "site": "YouTube", "type": "Trailer", "official": true}]
              },
              "similar": {
                "results": [{"id": 601, "title": "Kaithi", "release_date": "2019-10-25", "vote_average": 8.1, "poster_path": "/kaithi.jpg", "original_language": "ta"}]
              },
              "recommendations": {
                "results": [{"id": 602, "title": "Leo", "release_date": "2023-10-19", "vote_average": 7.4, "poster_path": "/leo.jpg", "original_language": "ta"}]
              },
              "reviews": {
                "results": [{"id": "r1", "author": "Arun", "content": "Superb action choreography.", "created_at": "2022-06-05", "author_details": {"rating": 9.0}}]
              }
            }
        """.trimIndent()

        coEvery {
            http.getStringWithStatus(match { it.contains("/movie/550") }, any(), any(), any())
        } returns NoirHttpClient.HttpTextResult(200, moviePayload, "redacted", "application/json")

        val client = TmdbClient(http)
        val input = MediaItem(
            id = "tt1234567",
            imdbId = "tt1234567",
            title = "Vikram",
            type = MediaType.MOVIE,
            ratings = MediaRatings(imdb = 8.3)
        )
        val enriched = client.enrichMedia(input, apiKey = "test-key")

        assertEquals(550, enriched.tmdbId)
        assertEquals("விக்ரம்", enriched.originalTitle)
        assertEquals("UA", enriched.certification)
        assertEquals(8.4, enriched.ratings.tmdb!!, 0.01)
        assertEquals(8.3, enriched.ratings.imdb!!, 0.01) // preserved real IMDb rating
        assertEquals(3200, enriched.ratings.voteCount)
        assertEquals("https://image.tmdb.org/t/p/w500/vikram_logo.png", enriched.logoUrl)
        assertEquals("Lokesh Kanagaraj", enriched.director)
        assertEquals(listOf("Rathna Kumar"), enriched.writers)
        assertEquals(listOf("R. Mahendran"), enriched.producers)
        assertEquals(2, enriched.cast.size)
        assertEquals("https://image.tmdb.org/t/p/w185/kamal.jpg", enriched.cast[0].profileUrl)
        assertNull(enriched.cast[1].profileUrl) // graceful null when actor has no photo
        assertEquals(1, enriched.videos.size)
        assertEquals("https://www.youtube.com/watch?v=OKBMCL-frPU", enriched.trailerUrl)
        assertEquals("Kaithi", enriched.similar.first().title)
        assertEquals("Leo", enriched.recommendations.first().title)
        assertEquals("Arun", enriched.reviews.first().author)
    }

    @Test
    fun tvSeriesExtractsAggregateCreditsCreatorsContentRatingsAndSeasonEpisodes() = runTest {
        val http = mockk<NoirHttpClient>()
        val tvPayload = """
            {
              "id": 1399,
              "name": "Dark Matter",
              "first_air_date": "2024-05-08",
              "number_of_seasons": 1,
              "number_of_episodes": 9,
              "episode_run_time": [52],
              "overview": "A physicist is abducted into an alternate version of his life.",
              "vote_average": 7.9,
              "vote_count": 900,
              "original_language": "en",
              "created_by": [{"id": 1, "name": "Blake Crouch"}],
              "content_ratings": {"results": [{"iso_3166_1": "US", "rating": "TV-MA"}]},
              "aggregate_credits": {
                "cast": [
                  {"id": 77, "name": "Joel Edgerton", "profile_path": "/joel.jpg", "roles": [{"character": "Jason Dessen"}, {"character": "Jason 2"}]}
                ],
                "crew": [
                  {"id": 88, "name": "Jakob Verbruggen", "department": "Directing", "jobs": [{"job": "Director"}]}
                ]
              }
            }
        """.trimIndent()
        val season1Payload = """
            {
              "episodes": [
                {
                  "season_number": 1,
                  "episode_number": 1,
                  "name": "Are You Happy in Your Life?",
                  "overview": "Jason Dessen celebrates a friend's milestone.",
                  "still_path": "/ep1.jpg",
                  "runtime": 49,
                  "air_date": "2024-05-08",
                  "vote_average": 7.8
                }
              ]
            }
        """.trimIndent()

        coEvery { http.getStringWithStatus(match { it.contains("/tv/1399?") }, any(), any(), any()) } returns
            NoirHttpClient.HttpTextResult(200, tvPayload, "redacted", "application/json")
        coEvery { http.getStringWithStatus(match { it.contains("/tv/1399/season/1") }, any(), any(), any()) } returns
            NoirHttpClient.HttpTextResult(200, season1Payload, "redacted", "application/json")

        val client = TmdbClient(http)
        val enriched = client.enrichMedia(
            MediaItem(id = "tmdb:tv:1399", title = "Dark Matter", type = MediaType.SERIES, tmdbId = 1399),
            apiKey = "test-key"
        )

        assertEquals(listOf("Blake Crouch"), enriched.creators)
        assertEquals("TV-MA", enriched.certification)
        assertEquals("Joel Edgerton", enriched.cast.first().name)
        assertEquals("Jason Dessen / Jason 2", enriched.cast.first().character)
        assertEquals(1, enriched.episodes.size)
        assertEquals("https://image.tmdb.org/t/p/w500/ep1.jpg", enriched.episodes.first().thumbnailUrl)
        assertEquals(49, enriched.episodes.first().runtimeMinutes)
        assertEquals(7.8, enriched.episodes.first().rating!!, 0.01)
    }

    @Test
    fun personDetailsAndHttp404And429HandlingWorkGracefully() = runTest {
        val http = mockk<NoirHttpClient>()
        val personPayload = """
            {
              "id": 9001,
              "name": "Kamal Haasan",
              "biography": "Indian actor, filmmaker and musician.",
              "birthday": "1954-11-07",
              "place_of_birth": "Paramakudi, India",
              "known_for_department": "Acting",
              "profile_path": "/kamal.jpg",
              "combined_credits": {
                "cast": [
                  {"id": 550, "media_type": "movie", "title": "Vikram", "character": "Vikram", "release_date": "2022-06-03", "poster_path": "/v.jpg", "vote_average": 8.4, "popularity": 95.0}
                ]
              }
            }
        """.trimIndent()
        coEvery { http.getStringWithStatus(match { it.contains("/person/9001") }, any(), any(), any()) } returns
            NoirHttpClient.HttpTextResult(200, personPayload, "redacted", "application/json")
        coEvery { http.getStringWithStatus(match { it.contains("/person/999999") }, any(), any(), any()) } returns
            NoirHttpClient.HttpTextResult(404, """{"status_message":"Not found"}""", "redacted", "application/json")

        var rateCalls = 0
        coEvery { http.getStringWithStatus(match { it.contains("/find/tt7654321") }, any(), any(), any()) } answers {
            rateCalls++
            if (rateCalls == 1) {
                NoirHttpClient.HttpTextResult(429, "{}", "redacted", "application/json", retryAfterSeconds = 1L)
            } else {
                NoirHttpClient.HttpTextResult(200, """{"movie_results":[{"id":777}],"tv_results":[]}""", "redacted", "application/json")
            }
        }

        val client = TmdbClient(http)
        val person = client.fetchPersonDetails(9001, "test-key")
        assertNotNull(person)
        assertEquals("Kamal Haasan", person!!.name)
        assertEquals("https://image.tmdb.org/t/p/w342/kamal.jpg", person.profileUrl)
        assertEquals(1, person.credits.size)

        assertNull(client.fetchPersonDetails(999999, "test-key"))

        val found = client.findByImdbId("tt7654321", MediaType.MOVIE, "test-key")
        assertEquals(777 to MediaType.MOVIE, found)
        assertTrue(rateCalls == 2)
    }
}
