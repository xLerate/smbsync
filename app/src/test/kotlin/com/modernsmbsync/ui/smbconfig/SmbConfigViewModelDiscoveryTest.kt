package com.modernsmbsync.ui.smbconfig

import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.discovery.DiscoveredServer
import com.modernsmbsync.data.discovery.DiscoveryProtocol
import com.modernsmbsync.data.discovery.DiscoveryUnavailableReason
import com.modernsmbsync.data.discovery.DiscoveryUpdate
import com.modernsmbsync.data.smb.RawShare
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeServerDiscovery
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SmbConfigViewModelDiscoveryTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val discovery = FakeServerDiscovery()
    private val gateway = FakeSmbGateway(password = "secret").apply {
        serverShares = listOf(RawShare("photos", 0, "Family"), RawShare("IPC$", 0x80000003.toInt(), ""))
    }

    /** Counts password reads, to prove discovery never touches credentials. */
    private class CountingCredentials(private val delegate: FakeCredentialRepository) :
        CredentialRepository by delegate {
        var loads = 0

        override suspend fun loadPassword(): SmbCredential? {
            loads++
            return delegate.loadPassword()
        }
    }

    private val credentials = CountingCredentials(FakeCredentialRepository())

    private val nas = DiscoveredServer("192.168.1.20", "NAS-Wohnzimmer", DiscoveryProtocol.DNS_SD)
    private val desktop = DiscoveredServer("192.168.1.35", "DESKTOP-RONALD", DiscoveryProtocol.WS_DISCOVERY)

    private fun TestScope.viewModel(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        credentialRepository: CredentialRepository = credentials,
    ) = SmbConfigViewModel(settings, credentialRepository, gateway, discovery).also { advanceUntilIdle() }

    private val SmbConfigViewModel.state get() = uiState.value

    private fun SmbConfigViewModel.fill(password: String = "secret") {
        onEvent(SmbConfigEvent.HostChanged("nas"))
        onEvent(SmbConfigEvent.ShareChanged("typed"))
        onEvent(SmbConfigEvent.UsernameChanged("ronald"))
        onEvent(SmbConfigEvent.PasswordChanged(password))
    }

    @Test
    fun findServersScansThenFinishes() = runTest {
        val vm = viewModel()

        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        assertEquals(DiscoveryState.Scanning(emptyList()), vm.state.discovery)

        discovery.emit(DiscoveryUpdate.Servers(listOf(nas)))
        runCurrent()
        assertEquals(DiscoveryState.Scanning(listOf(nas)), vm.state.discovery)

        discovery.emit(DiscoveryUpdate.Servers(listOf(nas, desktop)))
        discovery.finish()
        advanceUntilIdle()
        assertEquals(DiscoveryState.Finished(listOf(nas, desktop)), vm.state.discovery)
        assertEquals(listOf(10_000L), discovery.timeouts)
    }

    @Test
    fun emptyScanFinishesEmpty() = runTest {
        val vm = viewModel()

        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.finish()
        advanceUntilIdle()

        assertEquals(DiscoveryState.Finished(emptyList()), vm.state.discovery)
    }

    @Test
    fun unavailableIsShown() = runTest {
        val vm = viewModel()

        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.emit(DiscoveryUpdate.Unavailable(DiscoveryUnavailableReason.NO_LOCAL_NETWORK))
        discovery.finish()
        advanceUntilIdle()

        assertEquals(DiscoveryState.Unavailable(DiscoveryUnavailableReason.NO_LOCAL_NETWORK), vm.state.discovery)
    }

    @Test
    fun savedServerIsMarkedCurrentByAddressOrName() = runTest {
        val vm = viewModel(FakeSettingsRepository(smbConnection = SmbConnection("nas-wohnzimmer", "p", "", "u", "")))

        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.emit(DiscoveryUpdate.Servers(listOf(nas, desktop)))
        runCurrent()

        assertEquals(
            listOf(true, false),
            (vm.state.discovery as DiscoveryState.Scanning).servers.map { it.isCurrent },
        )
    }

    @Test
    fun stopKeepsTheListAndEndsTheScan() = runTest {
        val vm = viewModel()
        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.emit(DiscoveryUpdate.Servers(listOf(nas)))
        runCurrent()

        vm.onEvent(SmbConfigEvent.StopDiscovery)
        advanceUntilIdle()

        assertEquals(DiscoveryState.Finished(listOf(nas)), vm.state.discovery)
        assertFalse(discovery.scanning)
    }

    @Test
    fun rescanStartsANewScan() = runTest {
        val vm = viewModel()
        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.finish()
        advanceUntilIdle()

        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()

        assertEquals(2, discovery.scans)
        assertEquals(DiscoveryState.Scanning(emptyList()), vm.state.discovery)
    }

    @Test
    fun serverPickedFillsHostKeepsShareAndClosesTheSheet() = runTest {
        val vm = viewModel()
        vm.fill()
        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.emit(DiscoveryUpdate.Servers(listOf(nas, desktop)))
        runCurrent()

        vm.onEvent(SmbConfigEvent.ServerPicked(desktop.address))
        advanceUntilIdle()

        assertEquals("192.168.1.35", vm.state.host)
        assertEquals("typed", vm.state.share)
        assertEquals(DiscoveryState.Idle, vm.state.discovery)
        assertFalse(discovery.scanning)
    }

    @Test
    fun dismissClosesTheSheet() = runTest {
        val vm = viewModel()
        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()

        vm.onEvent(SmbConfigEvent.DismissDiscovery)
        advanceUntilIdle()

        assertEquals(DiscoveryState.Idle, vm.state.discovery)
        assertFalse(discovery.scanning)
    }

    @Test
    fun discoveryNeverReadsCredentials() = runTest {
        val vm = viewModel()
        vm.fill()

        vm.onEvent(SmbConfigEvent.FindServers)
        runCurrent()
        discovery.emit(DiscoveryUpdate.Servers(listOf(nas)))
        discovery.finish()
        advanceUntilIdle()

        assertEquals(0, credentials.loads)
    }

    @Test
    fun chooseShareNeedsHostUserAndPassword() = runTest {
        val vm = viewModel()
        assertFalse(vm.state.canChooseShare)

        vm.onEvent(SmbConfigEvent.HostChanged("nas"))
        vm.onEvent(SmbConfigEvent.UsernameChanged("ronald"))
        assertFalse(vm.state.canChooseShare)
        vm.onEvent(SmbConfigEvent.ChooseShare)
        assertEquals(ShareListState.Idle, vm.state.shareList)

        vm.onEvent(SmbConfigEvent.PasswordChanged("secret"))
        assertTrue(vm.state.canChooseShare)
    }

    @Test
    fun chooseShareWorksWithAStoredPasswordAndWithoutShare() = runTest {
        val vm = viewModel(
            FakeSettingsRepository(smbConnection = SmbConnection("nas", "", "", "ronald", "")),
            CountingCredentials(FakeCredentialRepository("secret")),
        )

        assertTrue(vm.state.canChooseShare)
        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()

        assertEquals(ShareListState.Loaded(listOf(ShareInfo("photos", "Family"))), vm.state.shareList)
    }

    @Test
    fun chooseShareLoadsThenListsShares() = runTest {
        val vm = viewModel()
        vm.fill()

        vm.onEvent(SmbConfigEvent.ChooseShare)
        assertEquals(ShareListState.Loading, vm.state.shareList)
        advanceUntilIdle()

        assertEquals(ShareListState.Loaded(listOf(ShareInfo("photos", "Family"))), vm.state.shareList)
    }

    @Test
    fun noVisibleSharesIsEmpty() = runTest {
        gateway.serverShares = listOf(RawShare("IPC$", 0x80000003.toInt(), ""))
        val vm = viewModel()
        vm.fill()

        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()

        assertEquals(ShareListState.Empty, vm.state.shareList)
    }

    @Test
    fun listingErrorsAreTyped() = runTest {
        val vm = viewModel()
        vm.fill(password = "wrong")
        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()
        assertEquals(ShareListState.Failed(SmbErrorType.AUTHENTICATION_FAILED), vm.state.shareList)

        gateway.listSharesFailure = SmbErrorType.ACCESS_DENIED
        vm.onEvent(SmbConfigEvent.PasswordChanged("secret"))
        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()
        assertEquals(ShareListState.Failed(SmbErrorType.ACCESS_DENIED), vm.state.shareList)
    }

    @Test
    fun sharePickedFillsShareAndClosesThePicker() = runTest {
        val vm = viewModel()
        vm.fill()
        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()

        vm.onEvent(SmbConfigEvent.SharePicked("photos"))

        assertEquals("photos", vm.state.share)
        assertEquals(ShareListState.Idle, vm.state.shareList)
    }

    @Test
    fun pickingAShareTestsTheConnectionSoSaveDoesNotWarn() = runTest {
        val vm = viewModel()
        vm.fill()
        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()

        vm.onEvent(SmbConfigEvent.SharePicked("photos"))
        assertEquals(ConnectionTestState.Testing, vm.state.test)
        advanceUntilIdle()
        assertEquals(ConnectionTestState.Success("SMB_3_1_1", signed = false, encrypted = true), vm.state.test)

        vm.onEvent(SmbConfigEvent.Save)
        advanceUntilIdle()
        assertFalse(vm.state.showUntestedWarning)
    }

    @Test
    fun dismissingThePickerCancelsLoading() = runTest {
        gateway.unresponsive = true
        val vm = viewModel()
        vm.fill()
        vm.onEvent(SmbConfigEvent.ChooseShare)
        runCurrent()

        vm.onEvent(SmbConfigEvent.DismissSharePicker)
        advanceUntilIdle()

        assertEquals(ShareListState.Idle, vm.state.shareList)
    }
}
