package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.entity.CloudFileEntity
import com.example.domain.model.FileCategory
import com.example.ui.navigation.BottomNavTab
import com.example.ui.navigation.SnhRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ActivityHistoryScreen
import com.example.ui.screens.AppLockOverlay
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PhotoViewerScreen
import com.example.ui.screens.PrivateVaultScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StorageAnalyticsScreen
import com.example.ui.screens.TelegramLoginScreen
import com.example.ui.screens.TransferQueueScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.SnhStorageTheme
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val appContainer by lazy { (application as SnhStorageApplication).container }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModel.Factory(appContainer)
            )
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            SnhStorageTheme(themeMode = prefs.themeMode) {
                SnhStorageAppRoot(
                    viewModel = viewModel,
                    onOpenExternalIntent = { intent, title ->
                        runCatching {
                            startActivity(Intent.createChooser(intent, title))
                        }.onFailure {
                            viewModel.emitMessage("No compatible app found to open this file.")
                        }
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            appContainer.appLockManager.onAppForegrounded()
        }
    }

    override fun onStop() {
        super.onStop()
        appContainer.appLockManager.onAppBackgrounded()
    }
}

@Composable
fun SnhStorageAppRoot(
    viewModel: MainViewModel,
    onOpenExternalIntent: (Intent, String) -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val isPrimaryTab = currentDestination?.let { dest ->
        dest.hasRoute<SnhRoute.Home>() ||
            dest.hasRoute<SnhRoute.Files>() ||
            dest.hasRoute<SnhRoute.Gallery>() ||
            dest.hasRoute<SnhRoute.Backup>() ||
            dest.hasRoute<SnhRoute.Settings>()
    } ?: false

    val openFile: (CloudFileEntity) -> Unit = { file ->
        when (file.fileCategory) {
            FileCategory.PHOTO.name -> {
                navController.navigate(SnhRoute.PhotoViewer(file.appFileId, fromVault = file.isPrivateVault))
            }
            FileCategory.VIDEO.name -> {
                navController.navigate(SnhRoute.VideoPlayer(file.appFileId))
            }
            else -> {
                val intent = viewModel.buildShareOrOpenIntent(file, isShare = false)
                if (intent != null) {
                    onOpenExternalIntent(intent, "Open ${file.fileName}")
                } else {
                    viewModel.downloadFile(file)
                }
            }
        }
    }

    val navigateToPrimaryTab: (BottomNavTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (isPrimaryTab && !useNavRail) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 6.dp
                        ) {
                            Box {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp
                                ) {
                                    BottomNavTab.entries.forEach { tab ->
                                        val selected = isTabSelected(currentDestination, tab)
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateToPrimaryTab(tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = tabIcon(tab, selected),
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = tab.label,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isPrimaryTab && useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            BottomNavTab.entries.forEach { tab ->
                                val selected = isTabSelected(currentDestination, tab)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToPrimaryTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SnhRoute.Splash,
                        enterTransition = { fadeIn(tween(200)) },
                        exitTransition = { fadeOut(tween(180)) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        composable<SnhRoute.Splash> {
                            SplashScreen(
                                viewModel = viewModel,
                                onNavigateToOnboarding = {
                                    navController.navigate(SnhRoute.Onboarding) {
                                        popUpTo(SnhRoute.Splash) { inclusive = true }
                                    }
                                },
                                onNavigateToHome = {
                                    navController.navigate(SnhRoute.Home) {
                                        popUpTo(SnhRoute.Splash) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<SnhRoute.Onboarding> {
                            OnboardingScreen(
                                viewModel = viewModel,
                                onOpenTelegramLogin = { navController.navigate(SnhRoute.TelegramLogin) },
                                onFinishOnboarding = {
                                    navController.navigate(SnhRoute.Home) {
                                        popUpTo(SnhRoute.Onboarding) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<SnhRoute.TelegramLogin> {
                            TelegramLoginScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenDiagnostics = { navController.navigate(SnhRoute.Diagnostics) },
                                onConnectedContinue = {
                                    if (!navController.popBackStack()) {
                                        navController.navigate(SnhRoute.Home)
                                    }
                                }
                            )
                        }

                        composable<SnhRoute.Home> {
                            HomeScreen(
                                viewModel = viewModel,
                                onOpenLogin = { navController.navigate(SnhRoute.TelegramLogin) },
                                onOpenSearch = { navController.navigate(SnhRoute.Search) },
                                onOpenTransfers = { navController.navigate(SnhRoute.TransferQueue) },
                                onOpenGallery = { navigateToPrimaryTab(BottomNavTab.GALLERY) },
                                onOpenAnalytics = { navController.navigate(SnhRoute.StorageAnalytics) },
                                onOpenHistory = { navController.navigate(SnhRoute.ActivityHistory) },
                                onOpenVault = { navController.navigate(SnhRoute.PrivateVault) },
                                onOpenFile = openFile,
                                onOpenCategory = { cat ->
                                    navController.navigate(SnhRoute.Files(initialCategory = cat.name)) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                    }
                                },
                                onOpenFolder = { folderId ->
                                    navController.navigate(SnhRoute.FolderDetail(folderId = folderId))
                                },
                                onOpenTrash = { navController.navigate(SnhRoute.Trash) }
                            )
                        }

                        composable<SnhRoute.Files> { entry ->
                            val args = entry.toRoute<SnhRoute.Files>()
                            FilesScreen(
                                viewModel = viewModel,
                                onOpenSearch = { navController.navigate(SnhRoute.Search) },
                                onOpenTrash = { navController.navigate(SnhRoute.Trash) },
                                onOpenFile = openFile,
                                initialCategory = args.initialCategory,
                                initialCollection = args.initialCollection,
                                initialFolderId = args.initialFolderId
                            )
                        }

                        composable<SnhRoute.FolderDetail> { entry ->
                            val args = entry.toRoute<SnhRoute.FolderDetail>()
                            FilesScreen(
                                viewModel = viewModel,
                                onOpenSearch = { navController.navigate(SnhRoute.Search) },
                                onOpenTrash = { navController.navigate(SnhRoute.Trash) },
                                onOpenFile = openFile,
                                initialCollection = args.autoCollection,
                                initialFolderId = args.folderId
                            )
                        }

                        composable<SnhRoute.Gallery> {
                            GalleryScreen(
                                viewModel = viewModel,
                                onOpenPhoto = { fileId ->
                                    navController.navigate(SnhRoute.PhotoViewer(fileId, fromVault = false))
                                },
                                onOpenVideo = { fileId ->
                                    navController.navigate(SnhRoute.VideoPlayer(fileId))
                                }
                            )
                        }

                        composable<SnhRoute.Backup> {
                            BackupScreen(
                                viewModel = viewModel,
                                onOpenQueue = { navController.navigate(SnhRoute.TransferQueue) }
                            )
                        }

                        composable<SnhRoute.Settings> {
                            SettingsScreen(
                                viewModel = viewModel,
                                onOpenLogin = { navController.navigate(SnhRoute.TelegramLogin) },
                                onOpenBackup = { navigateToPrimaryTab(BottomNavTab.BACKUP) },
                                onOpenVault = { navController.navigate(SnhRoute.PrivateVault) },
                                onOpenAnalytics = { navController.navigate(SnhRoute.StorageAnalytics) },
                                onOpenHistory = { navController.navigate(SnhRoute.ActivityHistory) },
                                onOpenTrash = { navController.navigate(SnhRoute.Trash) },
                                onOpenDiagnostics = { navController.navigate(SnhRoute.Diagnostics) },
                                onOpenAbout = { navController.navigate(SnhRoute.About) }
                            )
                        }

                        composable<SnhRoute.PhotoViewer> { entry ->
                            val args = entry.toRoute<SnhRoute.PhotoViewer>()
                            PhotoViewerScreen(
                                viewModel = viewModel,
                                initialFileId = args.fileId,
                                fromVault = args.fromVault,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.VideoPlayer> { entry ->
                            val args = entry.toRoute<SnhRoute.VideoPlayer>()
                            VideoPlayerScreen(
                                viewModel = viewModel,
                                fileId = args.fileId,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.Search> {
                            SearchScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenFile = openFile
                            )
                        }

                        composable<SnhRoute.TransferQueue> {
                            TransferQueueScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.StorageAnalytics> {
                            StorageAnalyticsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.ActivityHistory> {
                            ActivityHistoryScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.Trash> {
                            TrashScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.PrivateVault> {
                            PrivateVaultScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenFile = openFile
                            )
                        }

                        composable<SnhRoute.Diagnostics> {
                            DiagnosticsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SnhRoute.About> {
                            AboutScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }

        if (isAppLocked) {
            AppLockOverlay(viewModel = viewModel)
        }
    }
}

private fun isTabSelected(
    destination: androidx.navigation.NavDestination?,
    tab: BottomNavTab
): Boolean {
    if (destination == null) return false
    return when (tab) {
        BottomNavTab.HOME -> destination.hasRoute<SnhRoute.Home>()
        BottomNavTab.FILES -> destination.hasRoute<SnhRoute.Files>()
        BottomNavTab.GALLERY -> destination.hasRoute<SnhRoute.Gallery>()
        BottomNavTab.BACKUP -> destination.hasRoute<SnhRoute.Backup>()
        BottomNavTab.SETTINGS -> destination.hasRoute<SnhRoute.Settings>()
    }
}

private fun tabIcon(tab: BottomNavTab, selected: Boolean) = when (tab) {
    BottomNavTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    BottomNavTab.FILES -> if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder
    BottomNavTab.GALLERY -> if (selected) Icons.Rounded.PhotoLibrary else Icons.Outlined.PhotoLibrary
    BottomNavTab.BACKUP -> if (selected) Icons.Rounded.Backup else Icons.Outlined.Backup
    BottomNavTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
