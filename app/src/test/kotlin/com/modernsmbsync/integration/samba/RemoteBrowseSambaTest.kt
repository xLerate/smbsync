package com.modernsmbsync.integration.samba

import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.data.smb.SmbEndpointConfig
import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.data.smb.SmbErrorMessages
import com.modernsmbsync.data.smb.SmbjGateway
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.remotefolder.RemoteFolderEvent
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import com.modernsmbsync.ui.remotefolder.RemoteFolderViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class RemoteBrowseSambaTest {
    @get:Rule
    val mainRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private val gateway = SmbjGateway(
        endpoint = SmbEndpointConfig(SambaContainer.port),
        errorMapper = SmbErrorMapper(SmbErrorMessages { it.name }),
        dispatchers = AppDispatchers(Dispatchers.Default, Dispatchers.IO, Dispatchers.Default),
    )
    private val connection = SmbConnection(SambaContainer.host, "public", "", SambaContainer.USER, "")
    private val root = "t-${UUID.randomUUID()}"

    private suspend fun RemoteFolderViewModel.listingAt(path: String): Listing = withTimeout(15_000) {
        uiState.first { it.path == path && it.listing != Listing.Loading }.listing
    }

    @Test
    fun browsesNestedFoldersWithTheRealGateway() = runBlocking {
        val credential = SmbCredential(SambaContainer.PASSWORD.toCharArray())
        (gateway.open(connection, credential) as SmbResult.Ok).value.use {
            assertEquals(SmbResult.Ok(Unit), it.ensureDirectories("$root/a/b/c"))
        }
        val vm = RemoteFolderViewModel(
            FakeSettingsRepository(smbConnection = connection),
            FakeCredentialRepository(SambaContainer.PASSWORD),
            gateway,
            Dispatchers.IO,
        )
        vm.open()

        vm.onEvent(RemoteFolderEvent.NavigateTo(root))
        assertEquals(Listing.Folders(listOf(RemoteFolder("$root/a", "a"))), vm.listingAt(root))

        vm.onEvent(RemoteFolderEvent.Open(RemoteFolder("$root/a", "a")))
        assertEquals(Listing.Folders(listOf(RemoteFolder("$root/a/b", "b"))), vm.listingAt("$root/a"))

        vm.onEvent(RemoteFolderEvent.Open(RemoteFolder("$root/a/b", "b")))
        assertEquals(Listing.Folders(listOf(RemoteFolder("$root/a/b/c", "c"))), vm.listingAt("$root/a/b"))

        vm.onEvent(RemoteFolderEvent.Open(RemoteFolder("$root/a/b/c", "c")))
        assertEquals(Listing.Empty, vm.listingAt("$root/a/b/c"))
    }
}
