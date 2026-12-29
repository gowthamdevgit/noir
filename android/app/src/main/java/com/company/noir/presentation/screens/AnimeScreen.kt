package com.company.noir.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSegmentedTabs
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun AnimeScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetails: (MediaItem) -> Unit
) {
    val feed by viewModel.homeFeed.collectAsState()
    val accent = LocalNoirAccent.current
    var selectedFilter by remember { mutableStateOf("All") }

    val displayed = remember(feed.topAnime, selectedFilter) {
        when (selectedFilter) {
            "Top Rated" -> feed.topAnime.sortedByDescending { it.primaryRating ?: 0.0 }
            "Tamil" -> feed.topAnime.filter { it.isTamilNative || it.isTamilDubbed }
            else -> feed.topAnime
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NoirTopBar(
            title = "Anime Hub",
            subtitle = "Trending & top picks from AniList",
            onBack = onBack,
            actions = {
                MediaBadge(
                    text = "${displayed.size} titles",
                    color = accent.copy(alpha = 0.16f),
                    textColor = accent,
                    borderColor = accent.copy(alpha = 0.35f)
                )
            }
        )

        NoirSegmentedTabs(
            tabs = listOf("All", "Top Rated", "Tamil"),
            selectedTab = selectedFilter,
            onSelect = { selectedFilter = it }
        )
        Spacer(Modifier.height(8.dp))

        if (displayed.isEmpty()) {
            NoirEmptyState(
                title = "No anime titles available",
                subtitle = if (selectedFilter == "Tamil") {
                    "No Tamil-dubbed anime detected in the current feed."
                } else {
                    "Check your connection and retry loading from AniList."
                },
                icon = Icons.Default.AutoAwesome,
                actionLabel = "Refresh",
                onAction = { viewModel.loadHomeFeed() }
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(displayed, key = { it.id }) { anime ->
                    NoirPosterCard(item = anime, width = null, onClick = { onOpenDetails(anime) })
                }
            }
        }
    }
}
