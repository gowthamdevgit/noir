package com.company.noir.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.CinematicHeroCard
import com.company.noir.presentation.components.ContinueWatchingCard
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.SkeletonPosterRow
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    onOpenAnime: () -> Unit,
    onOpenExplore: () -> Unit
) {
    val feed by viewModel.homeFeed.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        val hero = feed.heroItems.firstOrNull()
        if (hero != null) {
            item {
                CinematicHeroCard(
                    item = hero,
                    onPlay = { onPlayMedia(hero) },
                    onDetails = { onOpenDetails(hero) }
                )
            }
        }

        feed.error?.let { err ->
            item {
                NoirErrorBanner(message = err, onRetry = { viewModel.loadHomeFeed() })
            }
        }

        if (continueWatching.isNotEmpty()) {
            item {
                NoirSectionHeader(title = "Continue Watching")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(continueWatching, key = { it.mediaId }) { prog ->
                        ContinueWatchingCard(
                            progress = prog,
                            onResume = {
                                onPlayMedia(
                                    MediaItem(
                                        id = prog.mediaId,
                                        title = prog.title,
                                        type = prog.type,
                                        posterUrl = prog.posterUrl,
                                        backdropUrl = prog.backdropUrl
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(10.dp))
            NoirSectionHeader(
                title = "Tamil Picks",
                actionText = "See All",
                onActionClick = onOpenExplore
            )
            if (feed.isLoading && feed.tamilPicks.isEmpty()) {
                SkeletonPosterRow()
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.tamilPicks, key = { "ta_${it.id}" }) { item ->
                        NoirPosterCard(item = item, onClick = { onOpenDetails(item) })
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            NoirSectionHeader(title = "Trending Movies")
            if (feed.isLoading && feed.trendingMovies.isEmpty()) {
                SkeletonPosterRow()
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.trendingMovies, key = { "mv_${it.id}" }) { item ->
                        NoirPosterCard(item = item, onClick = { onOpenDetails(item) })
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            NoirSectionHeader(title = "Trending Series")
            if (feed.isLoading && feed.trendingSeries.isEmpty()) {
                SkeletonPosterRow()
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.trendingSeries, key = { "sr_${it.id}" }) { item ->
                        NoirPosterCard(item = item, onClick = { onOpenDetails(item) })
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            NoirSectionHeader(
                title = "Top Anime",
                actionText = "Anime Hub",
                onActionClick = onOpenAnime
            )
            if (feed.isLoading && feed.topAnime.isEmpty()) {
                SkeletonPosterRow()
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.topAnime, key = { "an_${it.id}" }) { item ->
                        NoirPosterCard(item = item, onClick = { onOpenDetails(item) })
                    }
                }
            }
        }

        if (watchlist.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                NoirSectionHeader(title = "From Your Watchlist")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(watchlist, key = { "wl_${it.id}" }) { item ->
                        NoirPosterCard(item = item, onClick = { onOpenDetails(item) })
                    }
                }
            }
        }
    }
}
