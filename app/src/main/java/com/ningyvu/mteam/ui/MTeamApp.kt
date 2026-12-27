package com.ningyvu.mteam.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ningyvu.mteam.AppContainer
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.ui.components.UpdateDialog
import com.ningyvu.mteam.ui.components.UpdateViewModel
import com.ningyvu.mteam.ui.screens.cards.CardsScreen
import com.ningyvu.mteam.ui.screens.cards.CardsViewModel
import com.ningyvu.mteam.ui.screens.detail.TorrentDetailScreen
import com.ningyvu.mteam.ui.screens.detail.TorrentDetailViewModel
import com.ningyvu.mteam.ui.screens.profile.ProfileScreen
import com.ningyvu.mteam.ui.screens.profile.ProfileViewModel
import com.ningyvu.mteam.ui.screens.setup.SetupScreen
import com.ningyvu.mteam.ui.screens.social.SocialScreen
import com.ningyvu.mteam.ui.screens.social.SocialViewModel
import com.ningyvu.mteam.ui.screens.torrents.TorrentListScreen
import com.ningyvu.mteam.ui.screens.torrents.TorrentListViewModel

private object Routes {
    const val SETUP = "setup"
    const val HOME = "home"
    const val SETTINGS_API = "settings_api"
    const val DETAIL = "detail/{torrentId}"

    fun detail(torrentId: String) = "detail/$torrentId"
}

private enum class HomeTab(val label: String, val icon: ImageVector) {
    TORRENTS("资源", Icons.Default.Explore),
    CARDS("集卡", Icons.Default.Style),
    MESSAGES("消息", Icons.Default.Mail),
    FAVORITES("收藏", Icons.Default.Bookmark),
    PROFILE("我的", Icons.Default.Person),
}

@Composable
fun MTeamApp(container: AppContainer) {
    val navController = rememberNavController()
    val startDestination = remember {
        if (container.configStorage.currentConfig().isConfigured) Routes.HOME else Routes.SETUP
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
    ) {
        composable(Routes.SETUP) {
            SetupScreen(
                configStore = container.configStorage,
                repository = container.repository,
                isEditMode = false,
                onBack = null,
                onSaved = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.SETUP) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.HOME) {
            HomeScaffold(
                container = container,
                onOpenDetail = { item ->
                    container.torrentPreviewCache[item.id] = item
                    navController.navigate(Routes.detail(item.id))
                },
                onEditApiConfig = {
                    navController.navigate(Routes.SETTINGS_API)
                },
                onLoggedOut = {
                    navController.navigate(Routes.SETUP) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.SETTINGS_API) {
            SetupScreen(
                configStore = container.configStorage,
                repository = container.repository,
                isEditMode = true,
                onBack = { navController.popBackStack() },
                onSaved = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("torrentId") { type = NavType.StringType }),
        ) { entry ->
            val torrentId = entry.arguments?.getString("torrentId").orEmpty()
            val preview = container.torrentPreviewCache[torrentId]
            val detailViewModel: TorrentDetailViewModel = viewModel(
                key = "detail_$torrentId",
                factory = TorrentDetailViewModel.factory(
                    torrentId = torrentId,
                    previewItem = preview,
                    repository = container.repository,
                    networkClient = container.networkClient,
                ),
            )

            val webDetailUrl = remember(torrentId) {
                buildWebDetailUrl(container.configStorage.currentConfig().baseUrl, torrentId)
            }

            TorrentDetailScreen(
                viewModel = detailViewModel,
                webDetailUrl = webDetailUrl,
                onBack = { navController.popBackStack() },
                onFavoriteChanged = { id, collected ->
                    container.torrentPreviewCache[id]?.let { cached ->
                        container.torrentPreviewCache[id] = cached.copy(isCollected = collected)
                    }
                },
            )
        }
    }
}

private fun buildWebBaseUrl(apiBaseUrl: String): String {
    val uri = android.net.Uri.parse(apiBaseUrl)
    val scheme = uri.scheme?.takeIf { it.isNotBlank() } ?: "https"
    val rawHost = uri.host?.takeIf { it.isNotBlank() } ?: "api.m-team.cc"
    val webHost = if (rawHost.startsWith("api.", ignoreCase = true)) {
        "kp." + rawHost.substring(4)
    } else {
        rawHost
    }
    return "$scheme://$webHost"
}

private fun buildWebDetailUrl(apiBaseUrl: String, torrentId: String): String {
    return "${buildWebBaseUrl(apiBaseUrl)}/detail/$torrentId"
}

@Composable
private fun HomeScaffold(
    container: AppContainer,
    onOpenDetail: (TorrentItem) -> Unit,
    onEditApiConfig: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    // Continuous 0f (shown) .. 1f (hidden) scroll-linked progress for top & bottom bars
    val barHideProgress = remember { Animatable(0f) }
    var bottomBarHeightPx by remember { mutableFloatStateOf(0f) }
    var torrentsScrollTopTrigger by remember { mutableIntStateOf(0) }
    var socialScrollTopTrigger by remember { mutableIntStateOf(0) }
    var favoritesScrollTopTrigger by remember { mutableIntStateOf(0) }
    val config by container.configStorage.configFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }

    val torrentsViewModel: TorrentListViewModel = viewModel(
        key = "tab_torrents",
        factory = TorrentListViewModel.factory(container.repository, onlyFav = false),
    )
    val cardsViewModel: CardsViewModel = viewModel(
        key = "tab_cards",
        factory = CardsViewModel.factory(container.cardRepository),
    )
    val socialViewModel: SocialViewModel = viewModel(
        key = "tab_social",
        factory = SocialViewModel.factory(container.socialRepository),
    )
    val favoritesViewModel: TorrentListViewModel = viewModel(
        key = "tab_favorites",
        factory = TorrentListViewModel.factory(container.repository, onlyFav = true),
    )
    val profileViewModel: ProfileViewModel = viewModel(
        key = "tab_profile",
        factory = ProfileViewModel.factory(container.repository),
    )
    val updateViewModel: UpdateViewModel = viewModel(
        key = "app_updater",
        factory = UpdateViewModel.factory(container.updateService, container.configStorage),
    )
    val socialState by socialViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        updateViewModel.autoCheckOnce()
        socialViewModel.refreshStats()
    }

    LaunchedEffect(updateState.toastMessage) {
        updateState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            updateViewModel.consumeToast()
        }
    }

    UpdateDialog(
        state = updateState,
        onStartUpdate = { updateViewModel.startDownloadAndInstall(context) },
        onRetryInstall = { updateViewModel.retryInstall(context) },
        onOpenPermissionSettings = { updateViewModel.openInstallPermissionSettings(context) },
        onDismiss = updateViewModel::dismissDialog,
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomBarHeightDp * (1f - barHideProgress.value)),
            )
        },
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (HomeTab.entries[selectedTabIndex]) {
                HomeTab.TORRENTS -> TorrentListScreen(
                    viewModel = torrentsViewModel,
                    showAdultCategory = config.showAdult,
                    barHideProgress = barHideProgress,
                    bottomBarHeightDp = bottomBarHeightDp,
                    scrollToTopTrigger = torrentsScrollTopTrigger,
                    onTorrentClick = onOpenDetail,
                )
                HomeTab.CARDS -> CardsScreen(
                    viewModel = cardsViewModel,
                    modifier = Modifier.padding(bottom = bottomBarHeightDp),
                )
                HomeTab.MESSAGES -> SocialScreen(
                    viewModel = socialViewModel,
                    webBaseUrl = remember(config.baseUrl) { buildWebBaseUrl(config.baseUrl) },
                    scrollToTopTrigger = socialScrollTopTrigger,
                    modifier = Modifier.padding(bottom = bottomBarHeightDp),
                )
                HomeTab.FAVORITES -> TorrentListScreen(
                    viewModel = favoritesViewModel,
                    showAdultCategory = config.showAdult,
                    barHideProgress = barHideProgress,
                    bottomBarHeightDp = bottomBarHeightDp,
                    scrollToTopTrigger = favoritesScrollTopTrigger,
                    onTorrentClick = onOpenDetail,
                )
                HomeTab.PROFILE -> ProfileScreen(
                    viewModel = profileViewModel,
                    configStore = container.configStorage,
                    imageLoader = container.imageLoader,
                    isCheckingUpdate = updateState.isChecking,
                    onCheckUpdate = { updateViewModel.checkForUpdates(manual = true) },
                    onEditApiConfig = onEditApiConfig,
                    onLoggedOut = onLoggedOut,
                    modifier = Modifier.padding(bottom = bottomBarHeightDp),
                )
            }

            // Bottom NavigationBar continuously linked 1:1 with scroll progress
            NavigationBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { bottomBarHeightPx = it.height.toFloat() }
                    .graphicsLayer {
                        translationY = bottomBarHeightPx * barHideProgress.value
                    },
            ) {
                HomeTab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTabIndex == index,
                        onClick = {
                            scope.launch {
                                barHideProgress.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                            }
                            if (selectedTabIndex == index) {
                                when (tab) {
                                    HomeTab.TORRENTS -> torrentsScrollTopTrigger++
                                    HomeTab.MESSAGES -> socialScrollTopTrigger++
                                    HomeTab.FAVORITES -> favoritesScrollTopTrigger++
                                    else -> Unit
                                }
                            } else {
                                when (tab) {
                                    HomeTab.FAVORITES -> favoritesViewModel.refresh()
                                    HomeTab.MESSAGES -> socialViewModel.refreshStats()
                                    else -> Unit
                                }
                                selectedTabIndex = index
                            }
                        },
                        icon = {
                            if (tab == HomeTab.MESSAGES && socialState.stats.totalUnread > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge {
                                            val count = socialState.stats.totalUnread
                                            Text(if (count > 99) "99+" else count.toString())
                                        }
                                    },
                                ) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
        }
    }
}
