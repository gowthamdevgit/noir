package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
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
    val activeProfile = profiles.find { it.id == activeProfileId } ?: profiles.firstOrNull()
    val accent = LocalNoirAccent.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 110.dp)
    ) {
        Text(
            text = "Profile",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(parseHexColor(activeProfile?.avatarColorHex ?: "#FF334B")),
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
                    text = user?.displayName ?: activeProfile?.name ?: "Guest",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = user?.email ?: "Local guest mode · Sign in to sync across devices",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (user == null) {
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenAuth,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text("Sign In or Create Account", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(16.dp))
        ) {
            ProfileRowItem(Icons.Default.Groups, "Switch Profile", "Active: ${activeProfile?.name ?: "Guest"}", onOpenProfiles)
            ProfileRowItem(Icons.Default.CloudSync, "Cloud Sync & Devices", "Firestore backup & multi-device sync", onOpenCloudSync)
            ProfileRowItem(Icons.Default.Extension, "Extensions", "Stremio, Nuvio repos & M3U playlists", onOpenExtensions)
            ProfileRowItem(Icons.Default.Key, "Integrations", "TMDB, MDBList, Jellyfin & Emby", onOpenIntegrations)
            ProfileRowItem(Icons.Default.Settings, "Settings", "Theme, playback, codecs & privacy", onOpenSettings)
            if (user != null) {
                ProfileRowItem(Icons.Default.Logout, "Sign Out", "Return to local guest mode", { viewModel.signOut() })
            }
        }
    }
}

@Composable
private fun ProfileRowItem(
    icon: ImageVector,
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
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = NoirColors.TextTertiary)
    }
}
