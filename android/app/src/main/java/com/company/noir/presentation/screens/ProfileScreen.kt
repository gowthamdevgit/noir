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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.SUPPORTED_AUDIO_LANGUAGES
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirCardDivider
import com.company.noir.presentation.components.NoirGroupedCard
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.theme.parseHexColor
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onOpenAuth: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenIntegrations: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val user by viewModel.currentUser.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeProfileId by viewModel.activeProfileId.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val activeProfile = profiles.find { it.id == activeProfileId } ?: profiles.firstOrNull()
    val activeLanguage = (activeProfile?.preferredLanguage?.takeIf { it.isNotBlank() }
        ?: settings.preferredAudioLanguage).ifBlank { "Tamil" }
    val accent = LocalNoirAccent.current
    val avatarColor = parseHexColor(activeProfile?.avatarColorHex ?: "#FF334B")
    var showAudioLangDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 114.dp)
    ) {
        NoirTopBar(
            title = "Profile",
            subtitle = "Account, profiles & app configuration"
        )

        // Hero identity card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .noirCardSurface(shape = RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(avatarColor, avatarColor.copy(alpha = 0.65f))
                            )
                        )
                        .border(2.dp, accent.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeProfile?.avatarInitials ?: "N",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = user?.displayName?.takeIf { it.isNotBlank() } ?: activeProfile?.name ?: "Guest",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = user?.email ?: "Local guest mode · Sign in to sync across devices",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MediaBadge(
                            text = when {
                                user == null -> "Guest Mode"
                                user?.isEmailVerified == true -> "Cloud Sync Ready"
                                else -> "Verify Email"
                            },
                            color = when {
                                user?.isEmailVerified == true -> Color(0x3322C55E)
                                user != null -> Color(0x33F59E0B)
                                else -> NoirColors.Elevated
                            },
                            textColor = when {
                                user?.isEmailVerified == true -> NoirColors.Success
                                user != null -> NoirColors.Warning
                                else -> NoirColors.TextSecondary
                            }
                        )
                        MediaBadge(
                            text = "Audio: $activeLanguage",
                            color = accent.copy(alpha = 0.16f),
                            textColor = accent,
                            borderColor = accent.copy(alpha = 0.35f)
                        )
                    }
                }
            }

            if (user == null) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onOpenAuth,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign In or Create Account", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        NoirGroupedCard(title = "Account & Sync") {
            ProfileRowItem(
                icon = Icons.Default.Groups,
                iconTint = accent,
                title = "Switch Profile",
                subtitle = "Active: ${activeProfile?.name ?: "Guest"} (${profiles.size} total)",
                onClick = onOpenProfiles
            )
            NoirCardDivider()
            ProfileRowItem(
                icon = Icons.Default.GraphicEq,
                iconTint = NoirColors.Success,
                title = "Preferred Audio Language",
                subtitle = "Initial player selection: $activeLanguage",
                onClick = { showAudioLangDialog = true }
            )
            NoirCardDivider()
            ProfileRowItem(
                icon = Icons.Default.CloudSync,
                iconTint = NoirColors.ElectricBlue,
                title = "Cloud Sync & Devices",
                subtitle = "Firestore backup & multi-device sync",
                onClick = onOpenCloudSync
            )
        }

        Spacer(Modifier.height(14.dp))

        NoirGroupedCard(title = "Sources & Preferences") {
            ProfileRowItem(
                icon = Icons.Default.Extension,
                iconTint = NoirColors.Warning,
                title = "Extensions",
                subtitle = "Stremio, Nuvio repos & M3U playlists",
                onClick = onOpenExtensions
            )
            NoirCardDivider()
            ProfileRowItem(
                icon = Icons.Default.Key,
                iconTint = NoirColors.ElectricBlue,
                title = "Integrations",
                subtitle = "TMDB, MDBList, OpenSubtitles, Jellyfin & Emby",
                onClick = onOpenIntegrations
            )
            NoirCardDivider()
            ProfileRowItem(
                icon = Icons.Default.Settings,
                iconTint = NoirColors.TextPrimary,
                title = "Settings",
                subtitle = "Accent theme, playback, codecs & privacy",
                onClick = onOpenSettings
            )
        }

        if (user != null) {
            Spacer(Modifier.height(14.dp))
            NoirGroupedCard {
                ProfileRowItem(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    iconTint = NoirColors.Error,
                    title = "Sign Out",
                    subtitle = "Return to local guest mode (keeps local library)",
                    onClick = { viewModel.signOut() }
                )
            }
        }
    }

    if (showAudioLangDialog) {
        AlertDialog(
            onDismissRequest = { showAudioLangDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text("Preferred Audio Language") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Used as the initial audio track on multi-audio streams for ${activeProfile?.name ?: "this profile"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    SUPPORTED_AUDIO_LANGUAGES.forEach { lang ->
                        val selected = lang.equals(activeLanguage, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) accent.copy(alpha = 0.16f) else NoirColors.Card)
                                .border(
                                    0.75.dp,
                                    if (selected) accent.copy(alpha = 0.6f) else NoirColors.BorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    viewModel.updateActiveProfileLanguage(lang)
                                    showAudioLangDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lang,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) Color.White else NoirColors.TextSecondary
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioLangDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ProfileRowItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconTint.copy(alpha = 0.14f))
                    .border(0.6.dp, iconTint.copy(alpha = 0.3f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(13.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = NoirColors.TextTertiary)
    }
}
