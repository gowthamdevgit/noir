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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.company.noir.data.model.ActorCreditItem
import com.company.noir.data.model.MediaType
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.rememberShimmerBrush
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ActorDetailsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenCredit: (ActorCreditItem) -> Unit
) {
    val person by viewModel.selectedPerson.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoadingPerson.collectAsStateWithLifecycle()
    val error by viewModel.personError.collectAsStateWithLifecycle()
    val accent = LocalNoirAccent.current
    var bioExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050608))
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Text(
                text = person?.name ?: "Cast Profile",
                style = MaterialTheme.typography.titleLarge,
                color = NoirColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (isLoading && person == null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = accent,
                trackColor = Color.Transparent
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val brush = rememberShimmerBrush()
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(brush)
                        .align(Alignment.CenterHorizontally)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush)
                )
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(brush)
                    )
                }
            }
            return@Column
        }

        if (error != null && person == null) {
            Box(Modifier.padding(16.dp)) {
                NoirErrorBanner(message = error!!)
            }
            return@Column
        }

        val current = person
        if (current == null) {
            NoirEmptyState(title = "No profile selected", subtitle = "Choose a cast member from a title page.")
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!current.profileUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = current.profileUrl,
                            contentDescription = current.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, NoirColors.BorderSubtle, RoundedCornerShape(20.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(accent.copy(alpha = 0.35f), NoirColors.Elevated)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = NoirColors.TextPrimary,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = current.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = NoirColors.TextPrimary
                        )
                        current.knownForDepartment?.let { dept ->
                            MediaBadge(
                                text = dept,
                                color = accent.copy(alpha = 0.16f),
                                textColor = accent
                            )
                        }
                        current.birthday?.let { born ->
                            val life = buildString {
                                append("Born ")
                                append(born)
                                current.deathday?.let { append(" • Died $it") }
                            }
                            Text(
                                text = life,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary
                            )
                        }
                        current.placeOfBirth?.let { place ->
                            Text(
                                text = place,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (current.biography.isNotBlank()) {
                item(key = "biography") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .noirCardSurface(shape = RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Biography",
                            style = MaterialTheme.typography.titleSmall,
                            color = NoirColors.TextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = current.biography,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NoirColors.TextSecondary,
                            maxLines = if (bioExpanded) Int.MAX_VALUE else 5,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (current.biography.length > 220) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (bioExpanded) "Show Less" else "Read More",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { bioExpanded = !bioExpanded }
                            )
                        }
                    }
                }
            }

            if (current.credits.isNotEmpty()) {
                item(key = "filmography_header") {
                    NoirSectionHeader(
                        title = "Filmography",
                        subtitle = "${current.credits.size} known credits"
                    )
                }
                items(
                    items = current.credits,
                    key = { "${it.mediaType.name}_${it.tmdbId}" }
                ) { credit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .noirCardSurface(shape = RoundedCornerShape(14.dp))
                            .clickable { onOpenCredit(credit) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!credit.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = credit.posterUrl,
                                contentDescription = credit.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(56.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NoirColors.Elevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = credit.title.take(1).uppercase(),
                                    color = NoirColors.TextTertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = credit.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = NoirColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (credit.character.isNotBlank()) {
                                Text(
                                    text = "as ${credit.character}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                credit.year?.let {
                                    MediaBadge(text = it.toString(), color = NoirColors.Elevated)
                                }
                                MediaBadge(
                                    text = if (credit.mediaType == MediaType.SERIES) "Series" else "Movie",
                                    color = NoirColors.Elevated
                                )
                                credit.rating?.let { r ->
                                    MediaBadge(
                                        text = "★ ${String.format("%.1f", r)}",
                                        color = NoirColors.Glass,
                                        textColor = NoirColors.Warning
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
