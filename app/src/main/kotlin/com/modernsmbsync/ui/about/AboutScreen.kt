package com.modernsmbsync.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.modernsmbsync.BuildConfig
import com.modernsmbsync.R
import com.modernsmbsync.ui.components.AppSnackbarHost
import com.modernsmbsync.ui.components.BackTopBar
import com.modernsmbsync.ui.components.readableWidth
import com.modernsmbsync.ui.components.rememberSnackbarHost
import kotlinx.coroutines.launch

const val SOURCE_URL = "https://github.com/xLerate/smbsync"
const val PRIVACY_URL = "https://github.com/xLerate/smbsync/blob/main/PRIVACY.md"

@Composable
fun AboutRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = BuildConfig.VERSION_NAME + if (BuildConfig.DEBUG) " (debug)" else ""
    AboutScreen(versionName = versionName, openUrl = { context.openUrl(it) }, onBack = onBack)
}

/** Opens [url] in a browser; false if no app can handle it. */
private fun Context.openUrl(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}

@Composable
fun AboutScreen(versionName: String, openUrl: (String) -> Boolean, onBack: () -> Unit) {
    val snackbar = rememberSnackbarHost()
    val scope = rememberCoroutineScope()
    val noBrowser = stringResource(R.string.about_no_browser)
    val open: (String) -> Unit = { url ->
        if (!openUrl(url)) scope.launch { snackbar.showSnackbar(noBrowser) }
    }

    Scaffold(
        topBar = { BackTopBar(stringResource(R.string.about_title), onBack) },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .readableWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.ic_app_logo), contentDescription = null, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.about_version, versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("about_version"),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.about_description),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
            Spacer(Modifier.height(24.dp))
            AboutRow(
                title = stringResource(R.string.about_source),
                value = stringResource(R.string.about_source_value),
                tag = "about_source",
                onClick = { open(SOURCE_URL) },
            )
            HorizontalDivider()
            AboutRow(title = stringResource(R.string.about_privacy), tag = "about_privacy", onClick = {
                open(PRIVACY_URL)
            })
            HorizontalDivider()
            AboutRow(
                title = stringResource(R.string.about_license),
                value = stringResource(R.string.about_license_value),
            )
        }
    }
}

@Composable
private fun AboutRow(title: String, value: String? = null, tag: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (value != null) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
    }
}
