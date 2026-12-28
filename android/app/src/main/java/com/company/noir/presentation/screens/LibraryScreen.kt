package com.company.noir.presentation.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit
) {
    val watchlist by viewModel.watchlist.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.watchHistory.collectAsState()
    var tab by remember { mutableStateOf("Watchlist") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Watchlist", "Favorites", "History").forEach { label ->
                FilterChip(
                    selected = tab == label,
                    onClick = { tab = label },
                    label = { Text(label) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (tab) {
            "Watchlist" -> {
                if (watchlist.isEmpty()) {
                    NoirEmptyState("Watchlist is empty", "Save movies and series to watch later.")
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(112.dp),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(watchlist, key = { it.id }) { item ->
                            NoirPosterCard(item = item, width = 140.dp, onClick = { onOpenDetails(item) })
                        }
                    }
                }
            }
            "Favorites" -> {
                if (favorites.isEmpty()) {
                    NoirEmptyState("No favorites yet", "Mark your favorite titles from any details page.")
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(112.dp),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(favorites, key = { it.id }) { item ->
                            NoirPosterCard(item = item, width = 140.dp, onClick = { onOpenDetails(item) })
                        }
                    }
                }
            }
            "History" -> {
                if (history.isEmpty()) {
                    NoirEmptyState("No watch history", "Your recently watched titles will appear here.", Icons.Default.History)
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(history, key = { it.mediaId }) { prog ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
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
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(prog.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${prog.percentage.toInt()}% · ${TimeFormatters.formatRelativeTime(prog.lastWatchedEpochMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirColors.TextTertiary
                                    )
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
