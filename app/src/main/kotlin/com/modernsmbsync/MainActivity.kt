package com.modernsmbsync

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.modernsmbsync.service.CopyNotifications
import com.modernsmbsync.ui.navigation.AppNavHost
import com.modernsmbsync.ui.theme.SimpleSmbSyncTheme

class MainActivity : ComponentActivity() {
    lateinit var container: AppContainer
        private set

    /** Set when a copy notification opens the app; AppNavHost navigates to it. */
    private var pendingRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as ModernSmbSyncApp).container
        pendingRoute = intent?.getStringExtra(CopyNotifications.EXTRA_ROUTE)

        setContent {
            SimpleSmbSyncTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavHost(rememberNavController(), container, externalRoute = pendingRoute)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingRoute = intent.getStringExtra(CopyNotifications.EXTRA_ROUTE)
    }
}
