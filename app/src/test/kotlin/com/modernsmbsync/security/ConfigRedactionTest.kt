package com.modernsmbsync.security

import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.smbconfig.ConnectionTestState
import com.modernsmbsync.ui.smbconfig.SmbConfigEvent
import com.modernsmbsync.ui.smbconfig.SmbConfigUiState
import com.modernsmbsync.ui.smbconfig.SmbConfigViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import java.net.ConnectException

/** FR-008, SC-013: the password never appears in UI state, events or error messages. */
class ConfigRedactionTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val canary = "CANARY-pw-7f3a"

    private fun assertNoCanary(text: String) = assertFalse("leaked: $text", text.contains(canary))

    @Test
    fun uiStateAndEventsRedactThePassword() {
        assertNoCanary(SmbConfigUiState(password = canary, passwordEdited = true).toString())
        assertNoCanary(SmbConfigEvent.PasswordChanged(canary).toString())
    }

    @Test
    fun viewModelNeverEmitsThePassword() = runTest {
        val vm = SmbConfigViewModel(FakeSettingsRepository(), FakeCredentialRepository(), FakeSmbGateway("right"))
        advanceUntilIdle()
        val emitted = mutableListOf<String>()
        backgroundScope.launch { vm.uiState.collect { emitted += it.toString() } }
        backgroundScope.launch { vm.effects.collect { emitted += it.toString() } }

        listOf(
            SmbConfigEvent.HostChanged("nas"),
            SmbConfigEvent.ShareChanged("photos"),
            SmbConfigEvent.UsernameChanged("ronald"),
            SmbConfigEvent.PasswordChanged(canary),
            SmbConfigEvent.TestConnection,
        ).forEach {
            vm.onEvent(it)
            advanceUntilIdle()
        }

        assertEquals(ConnectionTestState.Failed(SmbErrorType.AUTHENTICATION_FAILED), vm.uiState.value.test)
        emitted.forEach(::assertNoCanary)
    }

    @Test
    fun gatewayFailureMessagesDoNotEchoThePassword() = runTest {
        val connection = SmbConnection("nas", "photos", "", "ronald", "")
        val result = FakeSmbGateway("right").testConnection(connection, SmbCredential(canary.toCharArray()))
        assertNoCanary((result as ConnectionTestResult.Failure).message)

        val mapped = SmbErrorMapper {
            "message for $it"
        }.toErr(RuntimeException("login $canary", ConnectException(canary)))
        assertNoCanary(mapped.toString())
    }
}
