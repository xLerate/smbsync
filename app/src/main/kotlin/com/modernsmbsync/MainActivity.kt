package com.modernsmbsync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.modernsmbsync.ui.navigation.AppNavigation
import com.modernsmbsync.ui.screens.HomeScreen
import com.modernsmbsync.ui.screens.LocalFolderScreen
import com.modernsmbsync.ui.screens.RemoteFolderScreen
import com.modernsmbsync.ui.screens.SmbConfigScreen
import com.modernsmbsync.ui.theme.ModernSMBSyncTheme
import com.modernsmbsync.viewmodel.HomeViewModel
import com.modernsmbsync.viewmodel.LocalFolderViewModel
import com.modernsmbsync.viewmodel.RemoteFolderViewModel
import com.modernsmbsync.viewmodel.SmbConfigViewModel

class MainActivity : ComponentActivity() {
    lateinit var container: AppContainer
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        container = (application as ModernSmbSyncApp).container
        val settingsRepository = container.settingsRepository
        val credentialRepository = container.credentialRepository
        val smbGateway = container.smbGateway

        setContent {
            ModernSMBSyncTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val navController = rememberNavController()

                    NavHost(
                        navController = navController,
                        startDestination = AppNavigation.ROUTE_HOME,
                    ) {
                        composable(AppNavigation.ROUTE_HOME) {
                            HomeScreen(
                                navController = navController,
                                viewModel = HomeViewModel(settingsRepository),
                            )
                        }

                        composable(AppNavigation.ROUTE_LOCAL_FOLDER) {
                            LocalFolderScreen(
                                navController = navController,
                                viewModel = LocalFolderViewModel(settingsRepository),
                            )
                        }

                        composable(AppNavigation.ROUTE_SMB_CONFIG) {
                            SmbConfigScreen(
                                navController = navController,
                                viewModel = SmbConfigViewModel(settingsRepository, credentialRepository, smbGateway),
                            )
                        }

                        composable(AppNavigation.ROUTE_REMOTE_FOLDER) {
                            RemoteFolderScreen(
                                navController = navController,
                                viewModel = RemoteFolderViewModel(smbGateway, settingsRepository, credentialRepository),
                            )
                        }
                    }
                }
            }
        }
    }
}
