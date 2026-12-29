package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirCardDivider
import com.company.noir.presentation.components.NoirGroupedCard
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun IntegrationsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val servers by viewModel.personalServers.collectAsState()
    val accent = LocalNoirAccent.current

    var tmdbKey by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
    var mdblistKey by remember(settings.mdblistApiKey) { mutableStateOf(settings.mdblistApiKey) }
    var openSubKey by remember(settings.openSubtitlesApiKey) { mutableStateOf(settings.openSubtitlesApiKey) }
    var showKeys by remember { mutableStateOf(false) }

    var serverName by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var serverToken by remember { mutableStateOf("") }

    val configuredCount = listOf(tmdbKey, mdblistKey, openSubKey).count { it.isNotBlank() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 100.dp)
    ) {
        NoirTopBar(
            title = "Integrations",
            subtitle = "API keys & self-hosted media servers",
            onBack = onBack,
            actions = {
                MediaBadge(
                    text = "$configuredCount/3 keys",
                    color = if (configuredCount > 0) Color(0x3322C55E) else NoirColors.Elevated,
                    textColor = if (configuredCount > 0) NoirColors.Success else NoirColors.TextSecondary
                )
            }
        )

        NoirGroupedCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Metadata API Keys", style = MaterialTheme.typography.titleMedium)
                        Text("Stored encrypted locally, never synced", style = MaterialTheme.typography.bodySmall)
                    }
                }
                IconButton(onClick = { showKeys = !showKeys }) {
                    Icon(
                        imageVector = if (showKeys) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle visibility",
                        tint = NoirColors.TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = NoirColors.BorderSubtle,
                focusedContainerColor = NoirColors.SurfaceSecondary,
                unfocusedContainerColor = NoirColors.SurfaceSecondary,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            )
            OutlinedTextField(
                value = tmdbKey,
                onValueChange = { tmdbKey = it },
                label = { Text("TMDB API Key") },
                visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = mdblistKey,
                onValueChange = { mdblistKey = it },
                label = { Text("MDBList API Key") },
                visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = openSubKey,
                onValueChange = { openSubKey = it },
                label = { Text("OpenSubtitles API Key") },
                visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    viewModel.updateSettings {
                        it.copy(
                            tmdbApiKey = tmdbKey.trim(),
                            mdblistApiKey = mdblistKey.trim(),
                            openSubtitlesApiKey = openSubKey.trim()
                        )
                    }
                    viewModel.showMessage("Integration keys saved locally")
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Local Keys", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(14.dp))

        NoirGroupedCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Dns, contentDescription = null, tint = NoirColors.ElectricBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Personal Media Server", style = MaterialTheme.typography.titleMedium)
                    Text("Connect Jellyfin or Emby libraries", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(12.dp))
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = NoirColors.BorderSubtle,
                focusedContainerColor = NoirColors.SurfaceSecondary,
                unfocusedContainerColor = NoirColors.SurfaceSecondary,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            )
            OutlinedTextField(
                value = serverName,
                onValueChange = { serverName = it },
                label = { Text("Server Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("Base URL (e.g. https://media.example.com)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = serverToken,
                onValueChange = { serverToken = it },
                label = { Text("Access Token") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (serverUrl.isNotBlank()) {
                        viewModel.addPersonalServer(
                            PersonalServerConfig(
                                id = "srv_${System.currentTimeMillis()}",
                                name = serverName.ifBlank { "My Media Server" },
                                serverType = "JELLYFIN",
                                baseUrl = serverUrl.trim(),
                                accessToken = serverToken.trim()
                            )
                        )
                        serverName = ""
                        serverUrl = ""
                        serverToken = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add Server", fontWeight = FontWeight.SemiBold)
            }

            if (servers.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                NoirCardDivider()
                servers.forEachIndexed { idx, srv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NoirColors.Elevated)
                                .border(0.5.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Dns, contentDescription = null, tint = NoirColors.ElectricBlue, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(srv.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                MediaBadge(srv.serverType)
                            }
                            Text(
                                text = srv.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { viewModel.removePersonalServer(srv.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary)
                        }
                    }
                    if (idx < servers.lastIndex) {
                        Spacer(Modifier.height(8.dp))
                        NoirCardDivider()
                    }
                }
            }
        }
    }
}
