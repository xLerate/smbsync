package com.modernsmbsync.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.modernsmbsync.AppContainer
import com.modernsmbsync.ui.home.HomeRoute
import com.modernsmbsync.ui.home.HomeViewModel
import com.modernsmbsync.ui.localfolder.LocalFolderRoute
import com.modernsmbsync.ui.localfolder.LocalFolderViewModel
import com.modernsmbsync.ui.screens.RemoteFolderScreen
import com.modernsmbsync.ui.smbconfig.SmbConfigRoute
import com.modernsmbsync.ui.smbconfig.SmbConfigViewModel
import com.modernsmbsync.viewmodel.RemoteFolderViewModel

@Composable
fun AppNavHost(navController: NavHostController, container: AppContainer, modifier: Modifier = Modifier) {
    NavHost(navController = navController, startDestination = Routes.HOME, modifier = modifier) {
        composable(Routes.HOME) {
            HomeRoute(
                viewModel = viewModel { HomeViewModel(container.settingsRepository, container.localFileRepository) },
                onNavigate = { navController.navigate(it) },
            )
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
                    )
                },
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Routes.REMOTE_FOLDER) {
            RemoteFolderScreen(
                navController = navController,
                viewModel = viewModel {
                    RemoteFolderViewModel(
                        container.smbGateway,
                        container.settingsRepository,
                        container.credentialRepository,
                    )
                },
            )
        }
    }
}
