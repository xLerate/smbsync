package com.modernsmbsync.security

import com.modernsmbsync.data.smb.RawShare
import com.modernsmbsync.data.smb.visibleShares
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeServerDiscovery
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.smbconfig.SmbConfigEvent
import com.modernsmbsync.ui.smbconfig.SmbConfigViewModel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** 002 T070: listing shares never exposes the password; untrusted share data is length-limited. */
class ShareListRedactionTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val canary = "CANARY-pw-7f3a"

    private fun assertNoCanaryAfterChooseShare(gateway: FakeSmbGateway) = runTest {
        val vm =
            SmbConfigViewModel(FakeSettingsRepository(), FakeCredentialRepository(), gateway, FakeServerDiscovery())
        vm.onEvent(SmbConfigEvent.HostChanged("nas"))
        vm.onEvent(SmbConfigEvent.UsernameChanged("ronald"))
        vm.onEvent(SmbConfigEvent.PasswordChanged(canary))

        vm.onEvent(SmbConfigEvent.ChooseShare)
        advanceUntilIdle()

        val state = vm.uiState.value
        listOf(state.toString(), state.shareList.toString(), gateway.calls.toString()).forEach {
            assertFalse(it, it.contains(canary))
        }
    }

    @Test
    fun successfulListing() = assertNoCanaryAfterChooseShare(
        FakeSmbGateway(password = canary).apply { serverShares = listOf(RawShare("photos", 0, "")) },
    )

    @Test
    fun wrongPassword() = assertNoCanaryAfterChooseShare(FakeSmbGateway(password = "other"))

    @Test
    fun listingDenied() = assertNoCanaryAfterChooseShare(
        FakeSmbGateway(password = canary).apply { listSharesFailure = SmbErrorType.ACCESS_DENIED },
    )

    @Test
    fun shareRemarksFromTheServerAreLimitedTo120Chars() {
        val shares = listOf(RawShare("photos", 0, "r".repeat(10_000))).visibleShares()

        assertEquals(120, shares.single().remark.length)
    }
}
