package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSegmentedTabs
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit
) {
    val watchlist by viewModel.watchlist.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.watchHistory.collectAsState()
    val accent = LocalNoirAccent.current
    var tab by remember { mutableStateOf("Watchlist") }

    Column(modifier = Modifier.fillMaxSize()) {
        NoirTopBar(
            title = "Library",
            subtitle = "Synced per profile"
        )

        NoirSegmentedTabs(
            tabs = listOf("Watchlist", "Favorites", "History"),
            selectedTab = tab,
            onSelect = { tab = it },
            badgeCounts = mapOf(
                "Watchlist" to watchlist.size,
                "Favorites" to favorites.size,
                "History" to history.size
            )
        )

        Spacer(Modifier.height(10.dp))

        when (tab) {
            "Watchlist" -> {
                if (watchlist.isEmpty()) {
                    NoirEmptyState(
                        title = "Your watchlist is empty",
                        subtitle = "Bookmark movies and series from any details screen to queue them here.",
                        icon = Icons.Default.Bookmark
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(110.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(watchlist, key = { it.id }) { item ->
                            NoirPosterCard(item = item, width = null, onClick = { onOpenDetails(item) })
                        }
                    }
                }
            }
            "Favorites" -> {
                if (favorites.isEmpty()) {
                    NoirEmptyState(
                        title = "No favorites yet",
                        subtitle = "Tap the heart icon on titles you love to keep them pinned here.",
                        icon = Icons.Default.Favorite
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(110.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(favorites, key = { it.id }) { item ->
                            NoirPosterCard(item = item, width = null, onClick = { onOpenDetails(item) })
                        }
                    }
                }
            }
            "History" -> {
                if (history.isEmpty()) {
                    NoirEmptyState(
                        title = "No watch history",
                        subtitle = "Titles you start watching will appear here with resume progress.",
                        icon = Icons.Default.History
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(history, key = { it.mediaId }) { prog ->
                            val fraction = (prog.percentage / 100.0).toFloat().coerceIn(0.02f, 1f)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .noirCardSurface(shape = RoundedCornerShape(16.dp))
                                    .clickable {
                                        onOpenDetails(
                                            MediaItem(
                                                id = prog.mediaId,
                                                title = prog.title,
                                                type = prog.type,
                                                posterUrl = prog.posterUrl,
                                                backdropUrl = prog.backdropUrl
                                            )
                                        )
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 86.dp, height = 54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(NoirColors.Elevated)
                                        .border(0.5.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumb = prog.backdropUrl ?: prog.posterUrl
                                    if (!thumb.isNullOrBlank()) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = prog.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.Movie, contentDescription = null, tint = NoirColors.TextTertiary)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = prog.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    val meta = buildString {
                                        if (prog.season != null && prog.episode != null) {
                                            append("S${prog.season} E${prog.episode} · ")
                                        }
                                        append("${prog.percentage.toInt()}% · ")
                                        append(TimeFormatters.formatRelativeTime(prog.lastWatchedEpochMs))
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirColors.TextSecondary,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .height(3.dp)
                                                .background(accent)
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.removeFromContinueWatching(prog.mediaId) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
