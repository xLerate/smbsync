package com.modernsmbsync.ui.smbconfig

import com.modernsmbsync.data.discovery.DiscoveredServer
import com.modernsmbsync.data.discovery.DiscoveryUnavailableReason
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbConnectionValidator
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbValidationError

/** [password] holds only what the user typed; a stored password stays in the CredentialRepository (FR-008). */
data class SmbConfigUiState(
    val host: String = "",
    val share: String = "",
    val domain: String = "",
    val username: String = "",
    val password: String = "",
    val hasStoredPassword: Boolean = false,
    val passwordEdited: Boolean = false,
    val touched: Set<SmbValidationError.Field> = emptySet(),
    val test: ConnectionTestState = ConnectionTestState.NotTested,
    val showUntestedWarning: Boolean = false,
    val isLoading: Boolean = true,
    val discovery: DiscoveryState = DiscoveryState.Idle,
    val shareList: ShareListState = ShareListState.Idle,
    /** The saved connection the editor started from; null for a new setup. */
    val original: SmbConnection? = null,
) {
    private val validationErrors: List<SmbValidationError> get() = SmbConnectionValidator.validate(toConnection())

    /** Inline errors, only for fields the user has edited (FR-005). */
    val fieldErrors: Map<SmbValidationError.Field, String>
        get() = validationErrors.filter { it.field in touched }.associate { it.field to it.message }

    val preview: String get() = "\\\\${host.trim()}\\${share.trim()}"

    val showsStoredPasswordPlaceholder: Boolean get() = hasStoredPassword && !passwordEdited

    val canTest: Boolean get() = !isLoading && test != ConnectionTestState.Testing && validationErrors.isEmpty()

    /** Unsaved changes: a field differs from [original], or a password was typed (R4). */
    val isDirty: Boolean
        get() {
            val edited = toConnection()
            val saved = original ?: SmbConnection("", "", "", "", "")
            return passwordEdited ||
                edited.host != saved.host ||
                edited.share != saved.share ||
                edited.domain != saved.domain ||
                edited.username != saved.username
        }

    val canSave: Boolean get() = canTest && isDirty

    /** Listing shares needs host, user name and a typed or stored password; the share itself may be empty. */
    val canChooseShare: Boolean
        get() = !isLoading && host.isNotBlank() && username.isNotBlank() &&
            (password.isNotEmpty() || showsStoredPasswordPlaceholder) && shareList != ShareListState.Loading

    fun toConnection(remotePath: String = ""): SmbConnection =
        SmbConnection(host.trim(), share.trim(), domain.trim(), username.trim(), remotePath)

    override fun toString(): String =
        "SmbConfigUiState(host=$host, share=$share, domain=$domain, username=$username, password=****, " +
            "hasStoredPassword=$hasStoredPassword, passwordEdited=$passwordEdited, touched=$touched, test=$test, " +
            "showUntestedWarning=$showUntestedWarning, isLoading=$isLoading, discovery=$discovery, " +
            "shareList=$shareList, original=$original)"
}

sealed interface ConnectionTestState {
    data object NotTested : ConnectionTestState

    data object Testing : ConnectionTestState

    data class Success(val dialect: String, val signed: Boolean, val encrypted: Boolean) : ConnectionTestState

    /** The screen resolves the localized message from [type] (FR-009). */
    data class Failed(val type: SmbErrorType) : ConnectionTestState
}

/** The server picker (FR-001–FR-003); [Idle] means the picker is closed. */
sealed interface DiscoveryState {
    data object Idle : DiscoveryState

    data class Scanning(val servers: List<DiscoveredServer>) : DiscoveryState

    data class Finished(val servers: List<DiscoveredServer>) : DiscoveryState

    data class Unavailable(val reason: DiscoveryUnavailableReason) : DiscoveryState
}

/** The share picker (FR-004); [Idle] means the picker is closed. */
sealed interface ShareListState {
    data object Idle : ShareListState

    data object Loading : ShareListState

    data class Loaded(val shares: List<ShareInfo>) : ShareListState

    data object Empty : ShareListState

    data class Failed(val type: SmbErrorType) : ShareListState
}

sealed interface SmbConfigEvent {
    data class HostChanged(val value: String) : SmbConfigEvent

    data class ShareChanged(val value: String) : SmbConfigEvent

    data class DomainChanged(val value: String) : SmbConfigEvent

    data class UsernameChanged(val value: String) : SmbConfigEvent

    class PasswordChanged(val value: String) : SmbConfigEvent {
        override fun equals(other: Any?) = other is PasswordChanged && other.value == value

        override fun hashCode() = value.hashCode()

        override fun toString() = "PasswordChanged(****)"
    }

    data object TestConnection : SmbConfigEvent

    data object Save : SmbConfigEvent

    data object ConfirmSave : SmbConfigEvent

    data object DismissWarning : SmbConfigEvent

    data object FindServers : SmbConfigEvent

    data object StopDiscovery : SmbConfigEvent

    data object DismissDiscovery : SmbConfigEvent

    data class ServerPicked(val address: String) : SmbConfigEvent

    data object ChooseShare : SmbConfigEvent

    data class SharePicked(val name: String) : SmbConfigEvent

    data object DismissSharePicker : SmbConfigEvent
}

sealed interface SmbConfigEffect {
    /** [folderReset]: a new server or another share, so the root folder must be chosen again (FR-030). */
    data class Saved(val folderReset: Boolean) : SmbConfigEffect
}
