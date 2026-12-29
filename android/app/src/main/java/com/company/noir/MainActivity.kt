package com.company.noir

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.company.noir.data.model.StreamSource
import com.company.noir.presentation.components.FloatingBottomNavBar
import com.company.noir.presentation.components.StreamSelectionSheet
import com.company.noir.presentation.navigation.NoirRoutes
import com.company.noir.presentation.screens.ActorDetailsScreen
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
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirTheme
import com.company.noir.presentation.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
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
    val accent = LocalNoirAccent.current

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
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                val target = targetState.destination.route
                when {
                    target == NoirRoutes.PLAYER ->
                        fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260))
                    target in NoirRoutes.PRIMARY_TABS && initialState.destination.route in NoirRoutes.PRIMARY_TABS ->
                        fadeIn(tween(190, easing = FastOutSlowInEasing))
                    else ->
                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(220))
                }
            },
            exitTransition = {
                val target = targetState.destination.route
                when {
                    target == NoirRoutes.PLAYER -> fadeOut(tween(200))
                    target in NoirRoutes.PRIMARY_TABS && initialState.destination.route in NoirRoutes.PRIMARY_TABS ->
                        fadeOut(tween(170))
                    else ->
                        slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(180))
                }
            },
            popEnterTransition = {
                if (initialState.destination.route == NoirRoutes.PLAYER) {
                    fadeIn(tween(220))
                } else {
                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 6 } + fadeIn(tween(200))
                }
            },
            popExitTransition = {
                if (initialState.destination.route == NoirRoutes.PLAYER) {
                    fadeOut(tween(200))
                } else {
                    slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(180))
                }
            }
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
                    onOpenExplore = { navController.navigate(NoirRoutes.EXPLORE) },
                    onOpenExtensions = { navController.navigate(NoirRoutes.EXTENSIONS) }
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
                    onOpenStreams = { item, epId -> viewModel.openStreamSheet(item, epId) },
                    onOpenPerson = { personId ->
                        viewModel.openPerson(personId)
                        navController.navigate(NoirRoutes.ACTOR_DETAILS)
                    }
                )
            }
            composable(NoirRoutes.ACTOR_DETAILS) {
                ActorDetailsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenCredit = { credit ->
                        viewModel.openCreditDetails(credit)
                        navController.navigate(NoirRoutes.DETAILS)
                    }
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

        AnimatedVisibility(
            visible = currentRoute in NoirRoutes.PRIMARY_TABS,
            enter = slideInVertically(tween(220)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        ) {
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
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    horizontal = 16.dp,
                    vertical = if (currentRoute in NoirRoutes.PRIMARY_TABS) 86.dp else 18.dp
                )
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(14.dp),
                containerColor = NoirColors.Elevated,
                contentColor = Color.White,
                actionColor = accent
            )
        }

        StreamSelectionSheet(
            state = streamSheetState,
            onDismiss = { viewModel.closeStreamSheet() },
            onSortChange = { viewModel.updateStreamSort(it) },
            onFilterChange = { viewModel.updateStreamFilter(it) },
            onProbeHealth = { viewModel.probeStreamHealth(it) },
            onRefreshHealth = { viewModel.refreshStreamHealth() },
            onUserInteracted = { viewModel.markUserInteractedInStreamSheet() },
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
