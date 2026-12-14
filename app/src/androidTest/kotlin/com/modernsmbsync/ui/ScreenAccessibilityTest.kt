package com.modernsmbsync.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import com.modernsmbsync.data.discovery.DiscoveredServer
import com.modernsmbsync.data.discovery.DiscoveryProtocol
import com.modernsmbsync.domain.copy.RunCommand
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.ui.about.AboutScreen
import com.modernsmbsync.ui.destination.DestinationScreen
import com.modernsmbsync.ui.destination.DestinationUiState
import com.modernsmbsync.ui.destination.FilterEditorScreen
import com.modernsmbsync.ui.destination.FilterUi
import com.modernsmbsync.ui.destination.FolderUi
import com.modernsmbsync.ui.destination.PatternEditorScreen
import com.modernsmbsync.ui.destination.PatternPreview
import com.modernsmbsync.ui.destination.PatternUiState
import com.modernsmbsync.ui.destination.ShareUi
import com.modernsmbsync.ui.home.CopyStep
import com.modernsmbsync.ui.home.HomeScreen
import com.modernsmbsync.ui.home.HomeUiState
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.logs.LogRow
import com.modernsmbsync.ui.logs.LogViewerScreen
import com.modernsmbsync.ui.logs.LogViewerUiState
import com.modernsmbsync.ui.progress.CopyProgressScreen
import com.modernsmbsync.ui.progress.CopyProgressUiState
import com.modernsmbsync.ui.remotefolder.FolderPicker
import com.modernsmbsync.ui.remotefolder.NewFolderUi
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import com.modernsmbsync.ui.smbconfig.DiscoveryState
import com.modernsmbsync.ui.smbconfig.ShareListState
import com.modernsmbsync.ui.smbconfig.SmbConfigScreen
import com.modernsmbsync.ui.smbconfig.SmbConfigUiState
import com.modernsmbsync.ui.summary.SummaryScreen
import com.modernsmbsync.ui.summary.SummaryUiState
import com.modernsmbsync.ui.theme.SimpleSmbSyncTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the Accessibility Test Framework (touch targets, labels, contrast) on every screen and
 * dialog with representative content (T054). On-device only: under Robolectric ATF skips
 * composable content. Every result is logged with tag "A11Y"; errors fail the test.
 */
@RunWith(AndroidJUnit4::class)
class ScreenAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private fun check(screen: String, before: () -> Unit = {}, content: @Composable () -> Unit) {
        val validator = AccessibilityValidator()
            .setRunChecksFromRootView(true)
            .setThrowExceptionFor(AccessibilityCheckResultType.ERROR)
            .addCheckListener { _, results ->
                results.filter { it.type != AccessibilityCheckResultType.NOT_RUN }.forEach {
                    Log.i(
                        "A11Y",
                        "$screen | ${it.type} | ${it.getSourceCheckClass().simpleName} | " +
                            "${it.element?.text ?: it.element?.contentDescription} @ ${it.element?.boundsInScreen} | " +
                            "${it.getMessage(java.util.Locale.ENGLISH)}",
                    )
                }
            }
        compose.enableAccessibilityChecks(validator)
        compose.setContent { SimpleSmbSyncTheme { content() } }
        before()
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    private val connection = SmbConnection("nas", "photos", "", "ronald", "Handy")
    private val home = HomeUiState(
        local = LocalFolderUiState.Selected("Internal storage/Pictures", 2, 6),
        smbConnection = connection,
        hasPassword = true,
        lastOperation = null,
        pathPattern = "Photos/{year}",
        fileFilter = FileFilter.NEW_SETUP_DEFAULT,
    )
    private val destination = DestinationUiState(
        share = ShareUi("\\\\NAS\\photos", "ronald"),
        folder = FolderUi.Selected("Handy"),
        savedPattern = "Photos/{year}/{month}",
        savedFilter = FileFilter.NEW_SETUP_DEFAULT,
        pattern = PatternUiState(
            text = "Photos/{year}/{month}",
            selectionStart = 21,
            selectionEnd = 21,
            preview = PatternPreview.Ready("\\\\NAS\\photos\\Handy\\Photos\\2025\\03\\IMG_4711.jpg"),
        ),
        filter = FilterUi(),
    )
    private val smb =
        SmbConfigUiState(host = "nas", share = "photos", username = "ronald", password = "x", isLoading = false)
    private val progress = CopyProgress(
        operationId = "op",
        phase = CopyPhase.COPYING,
        currentFile = "2024/b.jpg",
        processedFiles = 3,
        totalFiles = 10,
        bytesTransferred = 1_048_576,
        totalBytes = 10_485_760,
        bytesPerSecond = 524_288,
        etaSeconds = 240,
        retryAttempt = 0,
    )
    private val operation = CopyOperation(
        id = "op-1",
        startedAtEpochMs = 1_000,
        finishedAtEpochMs = 181_000,
        status = OperationStatus.COMPLETED_WITH_ERRORS,
        sourceDisplayPath = "Internal storage/Pictures",
        targetDisplayPath = "\\\\nas\\photos",
        totalFiles = 10,
        totalBytes = 3_145_728,
        copiedFiles = 7,
        skippedFiles = 2,
        failedFiles = 1,
        bytesTransferred = 2_097_152,
    )

    @Test fun home() = check("Home") {
        HomeScreen(state = home.copy(lastOperation = operation), onNavigate = {}, onEvent = {})
    }

    @Test fun homeEmpty() = check("Home empty") {
        HomeScreen(state = HomeUiState(local = LocalFolderUiState.NotSelected()), onNavigate = {}, onEvent = {})
    }

    @Test fun confirmCopyDialog() = check("Confirm copy dialog") {
        HomeScreen(state = home.copy(copyStep = CopyStep.Confirm), onNavigate = {}, onEvent = {})
    }

    @Test fun destinationHub() = check("Destination hub") { DestinationScreen(state = destination, onEvent = {}) }

    @Test fun patternEditor() = check("Pattern editor") {
        PatternEditorScreen(state = destination, onEvent = {}, onNavigateUp = {})
    }

    @Test fun filterEditor() = check("Filter editor") {
        FilterEditorScreen(state = destination, onEvent = {}, onNavigateUp = {})
    }

    @Test fun discardDialog() = check("Discard dialog", before = { compose.onNodeWithTag("nav_back").performClick() }) {
        PatternEditorScreen(state = destination.copy(pattern = PatternUiState(text = "Other")), onEvent = {
        }, onNavigateUp = {})
    }

    @Test fun shareEditor() = check("Share editor") { SmbConfigScreen(state = smb, onEvent = {}) }

    @Test fun serverPicker() = check("Server picker") {
        SmbConfigScreen(
            state = smb.copy(
                discovery = DiscoveryState.Finished(
                    listOf(
                        DiscoveredServer("192.168.1.20", "NAS-Wohnzimmer", DiscoveryProtocol.DNS_SD, isCurrent = true),
                        DiscoveredServer("192.168.1.35", "DESKTOP-RONALD", DiscoveryProtocol.WS_DISCOVERY),
                    ),
                ),
            ),
            onEvent = {},
        )
    }

    @Test fun sharePicker() = check("Share picker") {
        SmbConfigScreen(
            state = smb.copy(
                shareList = ShareListState.Loaded(listOf(ShareInfo("media", ""), ShareInfo("photos", "Family pics"))),
            ),
            onEvent = {},
        )
    }

    @Test fun remoteFolderPicker() = check("Remote folder picker") {
        FolderPicker(
            state = RemoteFolderUiState(
                "photos",
                "a/b",
                Listing.Folders(listOf(RemoteFolder("a/b/c", "c"))),
                host = "nas",
            ),
            onEvent = {},
            onBack = {},
        )
    }

    @Test fun newFolderDialog() = check("New folder dialog") {
        FolderPicker(
            state = RemoteFolderUiState(
                "photos",
                "a/b",
                Listing.Folders(emptyList()),
                host = "nas",
                newFolder = NewFolderUi("2025"),
            ),
            onEvent = {},
            onBack = {},
        )
    }

    @Test fun progress() = check("Progress") {
        CopyProgressScreen(CopyProgressUiState(progress), onEvent = {}, onNavigateUp = {})
    }

    @Test fun stopDialog() = check("Stop dialog") {
        CopyProgressScreen(CopyProgressUiState(progress, confirmStop = true), onEvent = {}, onNavigateUp = {})
    }

    @Test fun summary() = check("Summary") {
        SummaryScreen(SummaryUiState.Loaded(operation.copy(filteredFiles = 37)), onNavigate = {}, onNavigateUp = {})
    }

    @Test fun logs() = check("Logs") {
        LogViewerScreen(
            LogViewerUiState(
                entries = listOf(
                    LogRow(1, LogSeverity.WARNING, "22:13:20", "2024/b.jpg", "Retrying upload"),
                    LogRow(2, LogSeverity.CRITICAL, "22:13:21", null, "Server disk full"),
                ),
            ),
            onEvent = {},
            onNavigateUp = {},
        )
    }

    @Test fun about() = check("About") { AboutScreen(versionName = "0.9.0", openUrl = { true }, onBack = {}) }
}
