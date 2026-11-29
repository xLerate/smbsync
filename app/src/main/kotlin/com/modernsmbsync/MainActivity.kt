package com.modernsmbsync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.modernsmbsync.ui.navigation.AppNavHost
import com.modernsmbsync.ui.theme.ModernSMBSyncTheme

class MainActivity : ComponentActivity() {
    lateinit var container: AppContainer
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as ModernSmbSyncApp).container

        setContent {
            ModernSMBSyncTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavHost(rememberNavController(), container)
                }
            }
        }
    }
}
