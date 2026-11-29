package com.modernsmbsync.ui.home

import app.cash.turbine.test
import com.modernsmbsync.R
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelCopyTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val treeUri = "content://com.android.externalstorage.documents/tree/primary%3APictures"
    private val localFiles = FakeLocalFileRepository().apply {
        addTree(treeUri, mapOf("a.jpg" to "aaaa", "sub/b.jpg" to "bb"))
        grant(treeUri)
    }
    private val connection = SmbConnection("nas", "share", "", "user", "backup")
    private val settings = FakeSettingsRepository(
        localFolder = LocalFolder(treeUri, "Internal storage/Pictures"),
        smbConnection = connection,
    )
    private val gateway = FakeSmbGateway().apply {
        runBlocking {
            val session = (open(connection, SmbCredential("pw".toCharArray())) as SmbResult.Ok).value
            session.ensureDirectories("backup")
            session.close()
        }
    }
    private val network = FakeNetworkMonitor()
    private val copyState = CopyStateHolder()
    private val operations = FakeOperationRepository()

    private fun TestScope.ready(
        settings: FakeSettingsRepository = this@HomeViewModelCopyTest.settings,
        credentials: FakeCredentialRepository = FakeCredentialRepository("pw"),
        gateway: FakeSmbGateway = this@HomeViewModelCopyTest.gateway,
        localFiles: FakeLocalFileRepository = this@HomeViewModelCopyTest.localFiles,
    ): HomeViewModel {
        val vm = homeViewModel(
            settings = settings,
            localFiles = localFiles,
            credentials = credentials,
            gateway = gateway,
            network = network,
            copyState = copyState,
            operations = operations,
            io = mainRule.dispatcher,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    private fun TestScope.copyNow(vm: HomeViewModel) {
        vm.onEvent(HomeEvent.CopyNow)
        advanceUntilIdle()
    }

    private val HomeViewModel.state get() = uiState.value

    @Test
    fun aCompleteSetupCanCopy() = runTest {
        val vm = ready()

        assertTrue(vm.state.canCopy)
        assertEquals(emptyList<CopyBlocker>(), vm.state.copyBlockers)
    }

    @Test
    fun missingFolderPermissionBlocksTheCopy() = runTest {
        localFiles.revoke(treeUri)

        val vm = ready()

        assertFalse(vm.state.canCopy)
        assertEquals(listOf(CopyBlocker.FOLDER), vm.state.copyBlockers)
    }

    @Test
    fun missingConfigurationBlocksTheCopy() = runTest {
        val vm = ready(settings = FakeSettingsRepository(localFolder = LocalFolder(treeUri, "Pictures")))

        assertFalse(vm.state.canCopy)
        assertEquals(listOf(CopyBlocker.CONFIG), vm.state.copyBlockers)
    }

    @Test
    fun missingPasswordBlocksTheCopy() = runTest {
        val vm = ready(credentials = FakeCredentialRepository())

        assertFalse(vm.state.canCopy)
        assertEquals(listOf(CopyBlocker.PASSWORD), vm.state.copyBlockers)
    }

    @Test
    fun beingOfflineBlocksTheCopyUntilTheNetworkReturns() = runTest {
        network.isOnline.value = false
        val vm = ready()

        assertEquals(listOf(CopyBlocker.OFFLINE), vm.state.copyBlockers)

        network.isOnline.value = true
        advanceUntilIdle()

        assertTrue(vm.state.canCopy)
    }

    @Test
    fun aReachableServerLeadsToTheConfirmationWithCountAndSize() = runTest {
        val vm = ready()

        copyNow(vm)

        assertEquals(CopyStep.Confirm(fileCount = 2, totalSizeBytes = 6), vm.state.copyStep)
        assertTrue("listFolders:backup" in gateway.calls)
        assertEquals(0, gateway.openSessions)
    }

    @Test
    fun serverErrorsShowTheirMessageAndDoNotStart() = runTest {
        val cases = listOf(
            SmbErrorType.AUTHENTICATION_FAILED,
            SmbErrorType.SHARE_NOT_FOUND,
            SmbErrorType.NETWORK_UNREACHABLE,
            SmbErrorType.TIMEOUT,
        )
        for (type in cases) {
            gateway.failNextOpen(type)
            val vm = ready()

            vm.effects.test {
                copyNow(vm)

                assertEquals(type.name, CopyStep.Failed(type.messageRes()), vm.state.copyStep)
                expectNoEvents()
            }
        }
        assertNull(copyState.requestedId.value)
    }

    @Test
    fun aMissingRemoteFolderShowsItsMessageAndClosesTheSession() = runTest {
        val vm =
            ready(settings = FakeSettingsRepository(settings.localFolder.value, connection.copy(remotePath = "gone")))

        copyNow(vm)

        assertEquals(CopyStep.Failed(R.string.smb_error_path_not_found), vm.state.copyStep)
        assertEquals(0, gateway.openSessions)
        assertNull(copyState.requestedId.value)
    }

    @Test
    fun anUnresponsiveServerTimesOutAfterExactlyTenSeconds() = runTest {
        val vm = ready()
        gateway.unresponsive = true

        vm.onEvent(HomeEvent.CopyNow)
        runCurrent()
        assertEquals(CopyStep.Checking, vm.state.copyStep)
        assertFalse(vm.state.canCopy)

        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(CopyStep.Checking, vm.state.copyStep)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(CopyStep.Failed(R.string.smb_error_timeout), vm.state.copyStep)
    }

    @Test
    fun anEmptyFolderShowsTheNoFilesMessageWithoutContactingTheServer() = runTest {
        localFiles.addTree(treeUri, emptyMap(), emptyDirs = listOf("empty"))
        val vm = ready()

        copyNow(vm)

        assertEquals(CopyStep.Failed(R.string.home_copy_empty), vm.state.copyStep)
        assertEquals(emptyList<String>(), gateway.calls.filter { it.startsWith("listFolders") })
    }

    @Test
    fun confirmingRequestsTheRunAndStartsIt() = runTest {
        val vm = ready()
        copyNow(vm)

        vm.effects.test {
            vm.onEvent(HomeEvent.Confirm)
            advanceUntilIdle()

            assertEquals(HomeEffect.StartCopy("op-1"), awaitItem())
        }
        assertEquals("op-1", copyState.requestedId.value)
        assertEquals(CopyStep.Idle, vm.state.copyStep)
    }

    @Test
    fun dismissingReturnsToIdle() = runTest {
        val vm = ready()
        copyNow(vm)

        vm.onEvent(HomeEvent.Dismiss)
        advanceUntilIdle()

        assertEquals(CopyStep.Idle, vm.state.copyStep)
    }

    @Test
    fun exposesTheRunningStateAndTheLastOperation() = runTest {
        val interrupted = CopyOperation(
            "old", 1, 2, OperationStatus.INTERRUPTED, "src", "dst", 2, 6, 1, 0, 0, 4,
        )
        operations.start(interrupted)
        val vm = ready()

        assertEquals(interrupted, vm.state.lastOperation)

        copyState.tryStart()
        advanceUntilIdle()

        assertTrue(vm.state.isRunning)
        assertFalse(vm.state.canCopy)
    }
}
