package com.modernsmbsync.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.modernsmbsync.data.model.SmbConnection
import com.modernsmbsync.viewmodel.SmbConfigViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmbConfigScreen(
    navController: NavController,
    viewModel: SmbConfigViewModel
) {
    val server by viewModel.server.observeAsState("")
    val share by viewModel.share.observeAsState("")
    val username by viewModel.username.observeAsState("")
    val password by viewModel.password.observeAsState("")
    val domain by viewModel.domain.observeAsState("")
    val isLoading by viewModel.isLoading.observeAsState(false)
    val errorMessage by viewModel.errorMessage.observeAsState()
    val connectionState by viewModel.connectionState.observeAsState(SmbConnection.ConnectionState.UNTESTED)
    
    var showPassword by remember { mutableStateOf(false) }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SMB Configuration") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Error,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            
            OutlinedTextField(
                value = server,
                onValueChange = { viewModel.updateServer(it) },
                label = { Text("Server") },
                placeholder = { Text("192.168.1.100") },
                leadingIcon = { Icon(Icons.Filled.Cloud, "Server") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isLoading
            )
            
            OutlinedTextField(
                value = share,
                onValueChange = { viewModel.updateShare(it) },
                label = { Text("Share") },
                placeholder = { Text("share-name") },
                leadingIcon = { Icon(Icons.Filled.Folder, "Share") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isLoading
            )
            
            OutlinedTextField(
                value = username,
                onValueChange = { viewModel.updateUsername(it) },
                label = { Text("Username") },
                leadingIcon = { Icon(Icons.Filled.Person, "Username") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isLoading
            )
            
            OutlinedTextField(
                value = password,
                onValueChange = { viewModel.updatePassword(it) },
                label = { Text("Password") },
                leadingIcon = { Icon(Icons.Filled.Lock, "Password") },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            if (showPassword) "Hide password" else "Show password"
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isLoading
            )
            
            OutlinedTextField(
                value = domain,
                onValueChange = { viewModel.updateDomain(it) },
                label = { Text("Domain (Optional)") },
                leadingIcon = { Icon(Icons.Filled.Domain, "Domain") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isLoading
            )
            
            val isFormValid = server.isNotBlank() && share.isNotBlank()
            
            Button(
                onClick = { viewModel.testConnection() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading && isFormValid
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing...")
                } else {
                    Icon(Icons.Filled.CloudDone, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Connection")
                }
            }
            
            if (connectionState != SmbConnection.ConnectionState.UNTESTED) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = when (connectionState) {
                            SmbConnection.ConnectionState.CONNECTED -> 
                                MaterialTheme.colorScheme.primaryContainer
                            SmbConnection.ConnectionState.FAILED -> 
                                MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (connectionState) {
                                SmbConnection.ConnectionState.CONNECTED -> Icons.Filled.CheckCircle
                                SmbConnection.ConnectionState.FAILED -> Icons.Filled.Error
                                else -> Icons.Filled.Info
                            },
                            contentDescription = null,
                            tint = when (connectionState) {
                                SmbConnection.ConnectionState.CONNECTED -> 
                                    MaterialTheme.colorScheme.primary
                                SmbConnection.ConnectionState.FAILED -> 
                                    MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = when (connectionState) {
                                SmbConnection.ConnectionState.CONNECTED -> "Connection successful!"
                                SmbConnection.ConnectionState.FAILED -> "Connection failed"
                                else -> "Connection not tested"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            
            if (connectionState == SmbConnection.ConnectionState.CONNECTED) {
                Button(
                    onClick = {
                        viewModel.saveConfiguration()
                        navController.popBackStack()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Configuration")
                }
            }
        }
    }
}
