package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.CinematicHeroCarousel
import com.company.noir.presentation.components.ContinueWatchingCard
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.components.SkeletonHeroCard
import com.company.noir.presentation.components.SkeletonPosterRow
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    onOpenAnime: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenExtensions: () -> Unit = {}
) {
    val feed by viewModel.homeFeed.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val accent = LocalNoirAccent.current

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = feed.isLoading && feed.heroItems.isNotEmpty(),
            onRefresh = { viewModel.loadHomeFeed() },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp)
            ) {
                item {
                    when {
                        feed.heroItems.isNotEmpty() -> {
                            CinematicHeroCarousel(
                                items = feed.heroItems,
                                onPlay = { onPlayMedia(it) },
                                onDetails = { onOpenDetails(it) }
                            )
                        }
                        feed.isLoading -> {
                            SkeletonHeroCard()
                        }
                    }
                }

                // Quick Hub strip
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickHubChip("Explore All", Icons.Default.Explore, accent, onOpenExplore)
                        QuickHubChip("Anime Hub", Icons.Default.AutoAwesome, NoirColors.ElectricBlue, onOpenAnime)
                        QuickHubChip("Tamil Picks", Icons.Default.Movie, NoirColors.Success, onOpenExplore)
                        QuickHubChip("Extensions", Icons.Default.Extension, NoirColors.Warning, onOpenExtensions)
                    }
                }

                feed.error?.let { err ->
                    item {
                        NoirErrorBanner(message = err, onRetry = { viewModel.loadHomeFeed() })
                    }
                }

                if (continueWatching.isNotEmpty()) {
                    item {
                        NoirSectionHeader(
                            title = "Continue Watching",
                            subtitle = "Pick up right where you left off"
                        )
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
                        subtitle = "Native & verified Tamil audio",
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
                    Spacer(Modifier.height(14.dp))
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
                    Spacer(Modifier.height(14.dp))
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
                    Spacer(Modifier.height(14.dp))
                    NoirSectionHeader(
                        title = "Top Anime",
                        subtitle = "Live rankings from AniList",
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
                        Spacer(Modifier.height(14.dp))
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

        // Translucent floating top bar over the hero
        NoirTopAppBar(
            isLoading = feed.isLoading,
            onOpenExtensions = onOpenExtensions,
            onRefresh = { viewModel.loadHomeFeed() },
            onOpenSearch = onOpenExplore,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun QuickHubChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(NoirColors.Card)
            .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1
        )
    }
}
