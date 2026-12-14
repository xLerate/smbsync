package com.modernsmbsync.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.modernsmbsync.AppContainer
import com.modernsmbsync.ui.about.AboutRoute
import com.modernsmbsync.ui.destination.DestinationEvent
import com.modernsmbsync.ui.destination.DestinationRoute
import com.modernsmbsync.ui.destination.DestinationViewModel
import com.modernsmbsync.ui.destination.FilterEditorRoute
import com.modernsmbsync.ui.destination.PatternEditorRoute
import com.modernsmbsync.ui.home.HomeRoute
import com.modernsmbsync.ui.home.HomeViewModel
import com.modernsmbsync.ui.localfolder.LocalFolderRoute
import com.modernsmbsync.ui.localfolder.LocalFolderViewModel
import com.modernsmbsync.ui.logs.LogViewerRoute
import com.modernsmbsync.ui.logs.LogViewerViewModel
import com.modernsmbsync.ui.progress.CopyProgressRoute
import com.modernsmbsync.ui.progress.CopyProgressViewModel
import com.modernsmbsync.ui.remotefolder.FolderPickerRoute
import com.modernsmbsync.ui.remotefolder.RemoteFolderViewModel
import com.modernsmbsync.ui.smbconfig.SmbConfigRoute
import com.modernsmbsync.ui.smbconfig.SmbConfigViewModel
import com.modernsmbsync.ui.summary.SummaryRoute
import com.modernsmbsync.ui.summary.SummaryViewModel

@Composable
fun AppNavHost(
    navController: NavHostController,
    container: AppContainer,
    modifier: Modifier = Modifier,
    externalRoute: String? = null,
) {
    LaunchedEffect(externalRoute) {
        externalRoute?.takeIf(::isExternallyReachable)?.let { route ->
            navController.navigate(route) {
                popUpTo(Routes.HOME)
                launchSingleTop = true
            }
        }
    }
    NavHost(navController = navController, startDestination = Routes.HOME, modifier = modifier) {
        composable(Routes.HOME) {
            HomeRoute(
                viewModel = viewModel {
                    HomeViewModel(
                        container.settingsRepository,
                        container.localFileRepository,
                        container.credentialRepository,
                        container.smbGateway,
                        container.networkMonitor,
                        container.copyStateHolder,
                        container.operationRepository,
                        container.dispatchers.io,
                    )
                },
                onNavigate = { navController.navigate(it) },
            )
        }
        composable(Routes.ABOUT) {
            AboutRoute(onBack = { navController.popBackStack() })
        }
        composable(Routes.LOCAL_FOLDER) {
            LocalFolderRoute(
                viewModel = viewModel {
                    LocalFolderViewModel(container.settingsRepository, container.localFileRepository)
                },
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Routes.SMB_CONFIG) {
            SmbConfigRoute(
                viewModel = viewModel {
                    SmbConfigViewModel(
                        container.settingsRepository,
                        container.credentialRepository,
                        container.smbGateway,
                        container.serverDiscovery,
                    )
                },
                onNavigateUp = { navController.navigateUp() },
                onSaved = { folderReset ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(DestinationViewModel.KEY_SAVED, true)
                    if (folderReset) {
                        // A new server or share needs its root folder chosen again (FR-047).
                        navController.navigate(Routes.REMOTE_FOLDER) { popUpTo(Routes.DESTINATION) }
                    } else {
                        navController.navigateUp()
                    }
                },
            )
        }
        composable(Routes.DESTINATION) { entry ->
            DestinationRoute(
                viewModel = destinationViewModel(entry, container),
                onNavigate = { event ->
                    when (event) {
                        DestinationEvent.OpenShare -> navController.navigate(Routes.SMB_CONFIG)
                        DestinationEvent.OpenFolder -> navController.navigate(Routes.REMOTE_FOLDER)
                        DestinationEvent.OpenPattern -> navController.navigate(Routes.PATTERN)
                        DestinationEvent.OpenFilter -> navController.navigate(Routes.FILTER)
                        else -> Unit
                    }
                },
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Routes.REMOTE_FOLDER) { entry ->
            val destination = destinationViewModel(hubEntry(navController, entry), container)
            FolderPickerRoute(
                viewModel = viewModel {
                    RemoteFolderViewModel(
                        container.settingsRepository,
                        container.credentialRepository,
                        container.smbGateway,
                        container.dispatchers.io,
                        onSelected = { destination.onEvent(DestinationEvent.FolderSelected(it)) },
                    )
                },
                onNavigateUp = { navController.navigateUp() },
                onSelected = { navController.navigateUp() },
            )
        }
        composable(Routes.PATTERN) { entry ->
            PatternEditorRoute(
                viewModel = destinationViewModel(hubEntry(navController, entry), container),
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Routes.FILTER) { entry ->
            FilterEditorRoute(
                viewModel = destinationViewModel(hubEntry(navController, entry), container),
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Routes.COPY_PROGRESS) {
            CopyProgressRoute(
                viewModel = viewModel { CopyProgressViewModel(container.copyStateHolder, container.runControl) },
                onNavigateUp = { navController.navigateUp() },
                onFinished = { id -> navController.navigate(Routes.summary(id)) { popUpTo(Routes.HOME) } },
            )
        }
        composable(Routes.SUMMARY, arguments = operationIdArgument) { entry ->
            val operationId = entry.operationId()
            SummaryRoute(
                viewModel = viewModel(key = operationId) {
                    SummaryViewModel(operationId, container.operationRepository)
                },
                onNavigate = { navController.navigate(it) },
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Routes.LOGS, arguments = operationIdArgument) { entry ->
            val operationId = entry.operationId()
            val resolver = LocalContext.current.applicationContext.contentResolver
            LogViewerRoute(
                viewModel = viewModel(key = operationId) {
                    LogViewerViewModel(
                        operationId,
                        container.logRepository,
                        container.clock,
                        openOutput = { resolver.openOutputStream(it.toUri(), "wt") },
                        ioDispatcher = container.dispatchers.io,
                    )
                },
                onNavigateUp = { navController.navigateUp() },
            )
        }
    }
}

/** The hub's ViewModel; its editors and the folder picker share it through the hub's back stack entry. */
@Composable
private fun destinationViewModel(entry: NavBackStackEntry, container: AppContainer): DestinationViewModel =
    viewModel(viewModelStoreOwner = entry) {
        DestinationViewModel(
            container.settingsRepository,
            entry.savedStateHandle,
            localFileRepository = container.localFileRepository,
            mediaDateReader = container.mediaDateReader,
            operationRepository = container.operationRepository,
        )
    }

@Composable
private fun hubEntry(navController: NavHostController, entry: NavBackStackEntry): NavBackStackEntry =
    remember(entry) { navController.getBackStackEntry(Routes.DESTINATION) }

private val operationIdArgument = listOf(navArgument(Routes.ARG_OPERATION_ID) { type = NavType.StringType })

private fun NavBackStackEntry.operationId(): String = arguments?.getString(Routes.ARG_OPERATION_ID).orEmpty()

/** Only screens a notification may open; anything else from an intent is ignored. */
private fun isExternallyReachable(route: String) = route == Routes.COPY_PROGRESS ||
    route.startsWith("summary/") ||
    route.startsWith("logs/")
