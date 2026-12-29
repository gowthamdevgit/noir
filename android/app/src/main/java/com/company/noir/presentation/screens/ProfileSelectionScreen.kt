package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.ACCENT_PRESETS
import com.company.noir.data.model.SUPPORTED_AUDIO_LANGUAGES
import com.company.noir.data.model.UserProfile
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.theme.parseHexColor
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ProfileSelectionScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onSelected: () -> Unit
) {
    val profiles by viewModel.profiles.collectAsState()
    val activeId by viewModel.activeProfileId.collectAsState()
    val accent = LocalNoirAccent.current

    var showEditor by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf(ACCENT_PRESETS.first().hex) }
    var newLang by remember { mutableStateOf("Tamil") }
    var isKids by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }

    fun openNewDialog() {
        editingProfile = null
        newName = ""
        newColor = ACCENT_PRESETS.first().hex
        newLang = "Tamil"
        isKids = false
        pin = ""
        showEditor = true
    }

    fun openEditDialog(prof: UserProfile) {
        editingProfile = prof
        newName = prof.name
        newColor = prof.avatarColorHex
        newLang = prof.preferredLanguage.ifBlank { "Tamil" }
        isKids = prof.isKids
        pin = ""
        showEditor = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NoirTopBar(
            title = "Who's Watching?",
            subtitle = "Each profile keeps its own watchlist & audio preference",
            onBack = onBack,
            actions = {
                GlassIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add profile",
                    tint = accent,
                    onClick = { openNewDialog() }
                )
            }
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(profiles, key = { it.id }) { prof ->
                val isActive = prof.id == activeId
                val profColor = parseHexColor(prof.avatarColorHex)
                Box(
                    modifier = Modifier
                        .noirCardSurface(
                            shape = RoundedCornerShape(20.dp),
                            borderColor = if (isActive) accent else NoirColors.BorderSubtle,
                            borderWidth = if (isActive) 1.5.dp else 0.75.dp
                        )
                        .clickable {
                            viewModel.selectProfile(prof)
                            onSelected()
                        }
                ) {
                    IconButton(
                        onClick = { openEditDialog(prof) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit profile",
                            tint = NoirColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(profColor, profColor.copy(alpha = 0.65f))
                                    )
                                )
                                .border(
                                    width = if (isActive) 2.5.dp else 1.dp,
                                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.2f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(prof.avatarInitials, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(prof.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (prof.isKids) MediaBadge("KIDS", color = Color(0x3338BDF8), textColor = NoirColors.ElectricBlue)
                            if (isActive) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                    Text(prof.preferredLanguage.ifBlank { "Tamil" }, style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                            } else {
                                Text(prof.preferredLanguage.ifBlank { "Tamil" }, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .noirCardSurface(shape = RoundedCornerShape(20.dp))
                        .clickable { openNewDialog() }
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(NoirColors.Elevated)
                            .border(1.dp, NoirColors.Border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add profile", tint = accent, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Add Profile", style = MaterialTheme.typography.titleMedium, color = NoirColors.TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text("Adult or Kids", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (showEditor) {
        val editing = editingProfile
        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text(if (editing == null) "Create Profile" else "Edit ${editing.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Profile Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Avatar Color", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ACCENT_PRESETS.forEach { preset ->
                            val selected = newColor.equals(preset.hex, true)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(preset.hex))
                                    .border(if (selected) 2.dp else 0.dp, Color.White, CircleShape)
                                    .clickable { newColor = preset.hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = if (preset.hex.equals("#E4E4E7", true)) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    Text("Preferred Audio Language", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SUPPORTED_AUDIO_LANGUAGES.forEach { lang ->
                            val selected = newLang.equals(lang, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent else NoirColors.Card)
                                    .border(
                                        0.75.dp,
                                        if (selected) accent else NoirColors.BorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { newLang = lang }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = lang,
                                    fontSize = 11.sp,
                                    color = if (selected) Color.White else NoirColors.TextSecondary
                                )
                            }
                        }
                    }
                    if (editing == null) {
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it },
                            label = { Text("Optional PIN (4 digits)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isKids, onCheckedChange = { isKids = it })
                        Text("Kids profile")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editing == null) {
                            viewModel.addProfile(newName, newColor, isKids, pin, newLang)
                        } else {
                            viewModel.updateProfile(editing.id, newName, newColor, isKids, newLang)
                        }
                        showEditor = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(10.dp)
                ) { Text(if (editing == null) "Create" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }
}
