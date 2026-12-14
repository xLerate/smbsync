package com.modernsmbsync.ui.smbconfig

import app.cash.turbine.test
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.model.SmbValidationError.Field
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SmbConfigViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val credentials = FakeCredentialRepository()

    private fun TestScope.viewModel(
        gateway: SmbGateway = FakeSmbGateway(),
        settings: FakeSettingsRepository = this@SmbConfigViewModelTest.settings,
        credentials: FakeCredentialRepository = this@SmbConfigViewModelTest.credentials,
    ) = SmbConfigViewModel(settings, credentials, gateway).also { advanceUntilIdle() }

    private val SmbConfigViewModel.state get() = uiState.value

    private fun SmbConfigViewModel.fill(password: String = "secret") {
        onEvent(SmbConfigEvent.HostChanged("nas"))
        onEvent(SmbConfigEvent.ShareChanged("photos"))
        onEvent(SmbConfigEvent.UsernameChanged("ronald"))
        onEvent(SmbConfigEvent.PasswordChanged(password))
    }

    @Test
    fun fieldEditsShowInlineValidationErrors() = runTest {
        val vm = viewModel()

        vm.onEvent(SmbConfigEvent.HostChanged("smb://nas"))
        vm.onEvent(SmbConfigEvent.ShareChanged(""))

        assertEquals(
            mapOf(Field.HOST to "Enter only the server name, e.g. \"nas\"", Field.SHARE to "Enter a share name"),
            vm.state.fieldErrors,
        )
    }

    @Test
    fun previewIsTheUncPath() = runTest {
        val vm = viewModel()

        vm.fill()

        assertEquals("\\\\nas\\photos", vm.state.preview)
    }

    @Test
    fun testConnectionReportsTestingThenSuccess() = runTest {
        val vm = viewModel()
        vm.fill()

        vm.uiState.test {
            skipItems(1)
            vm.onEvent(SmbConfigEvent.TestConnection)
            assertEquals(ConnectionTestState.Testing, awaitItem().test)
            assertEquals(ConnectionTestState.Success("SMB_3_1_1", signed = false, encrypted = true), awaitItem().test)
        }
    }

    @Test
    fun testConnectionReportsEveryErrorType() = runTest {
        SmbErrorType.entries.forEach { type ->
            val vm = viewModel(gateway = FailingGateway(type))
            vm.fill()

            vm.onEvent(SmbConfigEvent.TestConnection)
            advanceUntilIdle()

            assertEquals(ConnectionTestState.Failed(type), vm.state.test)
        }
    }

    @Test
    fun unresponsiveServerTimesOutAfterExactlyTenSeconds() = runTest {
        val vm = viewModel(gateway = FakeSmbGateway().apply { unresponsive = true })
        vm.fill()
        val start = currentTime

        vm.onEvent(SmbConfigEvent.TestConnection)
        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(ConnectionTestState.Testing, vm.state.test)

        advanceUntilIdle()
        assertEquals(ConnectionTestState.Failed(SmbErrorType.TIMEOUT), vm.state.test)
        assertEquals(10_000, currentTime - start)
    }

    @Test
    fun testUsesTheStoredPasswordUntilEdited() = runTest {
        val vm = viewModel(
            gateway = FakeSmbGateway(password = "stored"),
            settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "")),
            credentials = FakeCredentialRepository("stored"),
        )

        vm.onEvent(SmbConfigEvent.TestConnection)
        advanceUntilIdle()

        assertEquals(ConnectionTestState.Success("SMB_3_1_1", signed = false, encrypted = true), vm.state.test)
    }

    @Test
    fun saveIsEnabledOnlyWhenFieldsAreValid() = runTest {
        val vm = viewModel()
        assertFalse(vm.state.canSave)

        vm.fill()

        assertTrue(vm.state.canSave)
    }

    @Test
    fun savingUntestedWarnsThenPersistsConnectionAndPassword() = runTest {
        val vm = viewModel()
        vm.fill()

        vm.effects.test {
            vm.onEvent(SmbConfigEvent.Save)
            advanceUntilIdle()
            assertTrue(vm.state.showUntestedWarning)
            assertNull(settings.smbConnection.value)

            vm.onEvent(SmbConfigEvent.ConfirmSave)
            assertEquals(SmbConfigEffect.Saved(folderReset = true), awaitItem())
        }
        assertFalse(vm.state.showUntestedWarning)
        assertEquals(
            SmbConnection("nas", "photos", "", "ronald", "", remoteFolderSelected = false),
            settings.smbConnection.value,
        )
        assertEquals("secret", credentials.loadPassword()?.password?.concatToString())
    }

    @Test
    fun savingAfterASuccessfulTestDoesNotWarn() = runTest {
        val vm = viewModel()
        vm.fill()
        vm.onEvent(SmbConfigEvent.TestConnection)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(SmbConfigEvent.Save)
            assertEquals(SmbConfigEffect.Saved(folderReset = true), awaitItem())
        }
        assertFalse(vm.state.showUntestedWarning)
    }

    @Test
    fun reopeningShowsThePlaceholderAndKeepsTheStoredPassword() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "WG", "ronald", "Backup"))
        val credentials = FakeCredentialRepository("stored")
        val vm = viewModel(settings = settings, credentials = credentials)

        with(vm.state) {
            assertEquals(listOf("nas", "photos", "WG", "ronald", ""), listOf(host, share, domain, username, password))
            assertTrue(showsStoredPasswordPlaceholder)
            assertFalse(passwordEdited)
            assertFalse(canSave)
        }
        vm.onEvent(SmbConfigEvent.DomainChanged("HOME"))
        assertTrue(vm.state.canSave)

        vm.effects.test {
            vm.onEvent(SmbConfigEvent.Save)
            vm.onEvent(SmbConfigEvent.ConfirmSave)
            assertEquals(SmbConfigEffect.Saved(folderReset = false), awaitItem())
        }
        assertEquals("stored", credentials.loadPassword()?.password?.concatToString())
        assertEquals("Backup", settings.smbConnection.value?.remotePath)
    }

    @Test
    fun changingTheShareResetsTheFolderWithoutAsking() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "Handy"))
        val vm = viewModel(settings = settings, credentials = FakeCredentialRepository("stored"))
        vm.onEvent(SmbConfigEvent.ShareChanged("media"))

        vm.effects.test {
            vm.onEvent(SmbConfigEvent.Save)
            vm.onEvent(SmbConfigEvent.ConfirmSave)
            assertEquals(SmbConfigEffect.Saved(folderReset = true), awaitItem())
        }
        assertEquals(
            SmbConnection("nas", "media", "", "ronald", "", remoteFolderSelected = false),
            settings.smbConnection.value,
        )
    }

    @Test
    fun changingOnlyTheUserKeepsTheSelectedFolder() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "Handy"))
        val vm = viewModel(settings = settings, credentials = FakeCredentialRepository("stored"))
        vm.onEvent(SmbConfigEvent.UsernameChanged("anna"))

        vm.effects.test {
            vm.onEvent(SmbConfigEvent.Save)
            vm.onEvent(SmbConfigEvent.ConfirmSave)
            assertEquals(SmbConfigEffect.Saved(folderReset = false), awaitItem())
        }
        assertEquals(SmbConnection("nas", "photos", "", "anna", "Handy"), settings.smbConnection.value)
    }

    private class FailingGateway(private val type: SmbErrorType) : SmbGateway {
        override suspend fun testConnection(connection: SmbConnection, credential: SmbCredential) =
            ConnectionTestResult.Failure(type, "failed: $type")

        override suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession> =
            SmbResult.Err(type, "failed: $type")

        override suspend fun listShares(host: String, domain: String, username: String, credential: SmbCredential) =
            SmbResult.Err(type, "failed: $type")
    }
}
