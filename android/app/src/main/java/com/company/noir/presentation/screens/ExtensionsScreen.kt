package com.company.noir.presentation.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.ExtensionKind
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirPulsingDot
import com.company.noir.presentation.components.NoirSegmentedTabs
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ExtensionsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val extensions by viewModel.extensions.collectAsState()
    val preview by viewModel.installPreview.collectAsState()
    val isInspecting by viewModel.isInspecting.collectAsState()
    val accent = LocalNoirAccent.current
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf("All") }
    var installUrl by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJson by remember { mutableStateOf("") }

    val filtered = remember(extensions, selectedTab) {
        extensions.filter { ext ->
            when (selectedTab) {
                "Stremio" -> ext.kind == ExtensionKind.STREMIO
                "Nuvio" -> ext.kind == ExtensionKind.NUVIO
                "IPTV" -> ext.kind == ExtensionKind.M3U
                else -> true
            }
        }
    }

    fun kindLabel(kind: ExtensionKind): String = when (kind) {
        ExtensionKind.STREMIO -> "Stremio Add-on"
        ExtensionKind.NUVIO -> "Nuvio Repo"
        ExtensionKind.M3U -> "IPTV M3U"
        ExtensionKind.CLOUDSTREAM_UNSUPPORTED -> "Unsupported"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NoirTopBar(
            title = "Extensions",
            subtitle = "${extensions.count { it.enabled }}/${extensions.size} enabled",
            onBack = onBack,
            actions = {
                GlassIconButton(
                    icon = Icons.Default.Upload,
                    contentDescription = "Import JSON",
                    onClick = { showImportDialog = true }
                )
                GlassIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Export JSON",
                    onClick = {
                        viewModel.exportExtensionsJson { backupJson ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("NOIR Extensions Backup", backupJson))
                            viewModel.showMessage("Copied backup JSON to clipboard")
                        }
                    }
                )
            }
        )

        // Add manifest / playlist bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = installUrl,
                onValueChange = { installUrl = it },
                placeholder = { Text("Paste manifest.json or .m3u URL", color = NoirColors.TextTertiary, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = NoirColors.BorderSubtle,
                    focusedContainerColor = NoirColors.Card,
                    unfocusedContainerColor = NoirColors.Card,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { if (installUrl.isNotBlank()) viewModel.inspectExtensionUrl(installUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.height(54.dp)
            ) {
                if (isInspecting) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Default.Add, contentDescription = "Inspect")
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        NoirSegmentedTabs(
            tabs = listOf("All", "Stremio", "Nuvio", "IPTV", "Discover"),
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
            badgeCounts = mapOf("All" to extensions.size)
        )

        Spacer(Modifier.height(8.dp))

        if (selectedTab == "Discover") {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(viewModel.repository.api.discoverExtensions, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .noirCardSurface(shape = RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                MediaBadge(
                                    text = item.badge,
                                    color = accent.copy(alpha = 0.14f),
                                    textColor = accent
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                        }
                        Spacer(Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { viewModel.inspectExtensionUrl(item.manifestUrl) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.5f))
                        ) {
                            Text("Install", color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { ext ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .noirCardSurface(shape = RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NoirPulsingDot(
                                        color = if (ext.enabled) NoirColors.Success else NoirColors.TextTertiary,
                                        size = 7.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = ext.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MediaBadge(kindLabel(ext.kind))
                                    if (ext.isBuiltIn) MediaBadge("Built-in")
                                    if (ext.isRegionalTamil) TamilAudioBadge()
                                }
                            }
                            Switch(
                                checked = ext.enabled,
                                onCheckedChange = { viewModel.toggleExtension(ext, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = accent,
                                    uncheckedThumbColor = NoirColors.TextSecondary,
                                    uncheckedTrackColor = NoirColors.Elevated
                                )
                            )
                            if (!ext.isBuiltIn) {
                                IconButton(onClick = { viewModel.deleteExtension(ext.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary)
                                }
                            }
                        }
                        if (ext.description.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = ext.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    preview?.let { p ->
        AlertDialog(
            onDismissRequest = { viewModel.clearInstallPreview() },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text(p.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MediaBadge(kindLabel(p.kind))
                    Text(p.description, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    p.warning?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = NoirColors.Warning)
                    }
                }
            },
            confirmButton = {
                if (p.isSupported) {
                    Button(
                        onClick = { viewModel.confirmInstallPreview(); installUrl = "" },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Install") }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearInstallPreview() }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text("Import Extension Backup JSON") },
            text = {
                OutlinedTextField(
                    value = importJson,
                    onValueChange = { importJson = it },
                    placeholder = { Text("{\"schemaVersion\":1,\"stremioUrls\":[...]}") },
                    minLines = 5,
                    maxLines = 8
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importExtensionsJson(importJson)
                        importJson = ""
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}
