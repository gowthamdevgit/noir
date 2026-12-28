package com.company.noir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.company.noir.data.model.StreamSource
import com.company.noir.presentation.components.FloatingBottomNavBar
import com.company.noir.presentation.components.StreamSelectionSheet
import com.company.noir.presentation.navigation.NoirRoutes
import com.company.noir.presentation.screens.AnimeScreen
import com.company.noir.presentation.screens.AuthScreen
import com.company.noir.presentation.screens.CloudSyncScreen
import com.company.noir.presentation.screens.DetailsScreen
import com.company.noir.presentation.screens.ExploreScreen
import com.company.noir.presentation.screens.ExtensionsScreen
import com.company.noir.presentation.screens.HomeScreen
import com.company.noir.presentation.screens.IntegrationsScreen
import com.company.noir.presentation.screens.LibraryScreen
import com.company.noir.presentation.screens.LiveHubScreen
import com.company.noir.presentation.screens.PlayerScreen
import com.company.noir.presentation.screens.ProfileScreen
import com.company.noir.presentation.screens.ProfileSelectionScreen
import com.company.noir.presentation.screens.SettingsScreen
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirTheme
import com.company.noir.presentation.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsState()
            NoirTheme(accentHex = settings.accentHex) {
                NoirAppRoot(viewModel)
            }
        }
    }
}

@Composable
private fun NoirAppRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: NoirRoutes.HOME
    val streamSheetState by viewModel.streamSheet.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingExternalAudio by remember { mutableStateOf<StreamSource?>(null) }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NavHost(
            navController = navController,
            startDestination = NoirRoutes.HOME,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(NoirRoutes.HOME) {
                HomeScreen(
                    viewModel = viewModel,
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    },
                    onPlayMedia = { item ->
                        viewModel.openStreamSheet(item)
                    },
                    onOpenAnime = { navController.navigate(NoirRoutes.ANIME) },
                    onOpenExplore = { navController.navigate(NoirRoutes.EXPLORE) }
                )
            }
            composable(NoirRoutes.EXPLORE) {
                ExploreScreen(
                    viewModel = viewModel,
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    }
                )
            }
            composable(NoirRoutes.ANIME) {
                AnimeScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    }
                )
            }
            composable(NoirRoutes.LIVE) {
                LiveHubScreen(
                    viewModel = viewModel,
                    onPlayChannel = { channel ->
                        viewModel.playLiveChannel(channel)
                        navController.navigate(NoirRoutes.PLAYER)
                    }
                )
            }
            composable(NoirRoutes.LIBRARY) {
                LibraryScreen(
                    viewModel = viewModel,
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    }
                )
            }
            composable(NoirRoutes.DETAILS) {
                DetailsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenStreams = { item, epId -> viewModel.openStreamSheet(item, epId) }
                )
            }
            composable(NoirRoutes.PLAYER) {
                PlayerScreen(
                    viewModel = viewModel,
                    onClose = {
                        viewModel.closePlayer()
                        navController.popBackStack()
                    },
                    onSwitchSource = {
                        viewModel.playerSession.value?.media?.let { m ->
                            viewModel.openStreamSheet(m, viewModel.playerSession.value?.episodeId)
                        }
                    }
                )
            }
            composable(NoirRoutes.EXTENSIONS) {
                ExtensionsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(NoirRoutes.INTEGRATIONS) {
                IntegrationsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(NoirRoutes.SETTINGS) {
                SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(NoirRoutes.PROFILE) {
                ProfileScreen(
                    viewModel = viewModel,
                    onOpenAuth = { navController.navigate(NoirRoutes.AUTH) },
                    onOpenProfiles = { navController.navigate(NoirRoutes.PROFILE_SELECTION) },
                    onOpenCloudSync = { navController.navigate(NoirRoutes.CLOUD_SYNC) },
                    onOpenExtensions = { navController.navigate(NoirRoutes.EXTENSIONS) },
                    onOpenIntegrations = { navController.navigate(NoirRoutes.INTEGRATIONS) },
                    onOpenSettings = { navController.navigate(NoirRoutes.SETTINGS) }
                )
            }
            composable(NoirRoutes.AUTH) {
                AuthScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAuthenticated = { navController.popBackStack() }
                )
            }
            composable(NoirRoutes.PROFILE_SELECTION) {
                ProfileSelectionScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onSelected = { navController.popBackStack() }
                )
            }
            composable(NoirRoutes.CLOUD_SYNC) {
                CloudSyncScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAuth = { navController.navigate(NoirRoutes.AUTH) }
                )
            }
        }

        if (currentRoute in NoirRoutes.PRIMARY_TABS) {
            FloatingBottomNavBar(
                currentRoute = currentRoute,
                onSelectRoute = { route ->
                    if (route != currentRoute) {
                        navController.navigate(route) {
                            popUpTo(NoirRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (currentRoute in NoirRoutes.PRIMARY_TABS) 82.dp else 16.dp)
        )

        StreamSelectionSheet(
            state = streamSheetState,
            onDismiss = { viewModel.closeStreamSheet() },
            onSortChange = { viewModel.updateStreamSort(it) },
            onFilterChange = { viewModel.updateStreamFilter(it) },
            onProbeHealth = { viewModel.probeStreamHealth(it) },
            onPlayStream = { stream ->
                val media = streamSheetState.media ?: return@StreamSelectionSheet
                viewModel.startPlayback(
                    media = media,
                    primaryStream = stream,
                    externalAudioStream = pendingExternalAudio,
                    episodeId = streamSheetState.episodeId
                )
                pendingExternalAudio = null
                if (currentRoute != NoirRoutes.PLAYER) {
                    navController.navigate(NoirRoutes.PLAYER)
                }
            },
            onUseAsExternalAudio = { audioStream ->
                pendingExternalAudio = audioStream
                viewModel.showMessage("Selected Audio 2: ${audioStream.providerName}. Now pick a video stream.")
            }
        )
    }
}
