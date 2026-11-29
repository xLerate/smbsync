package com.modernsmbsync.domain.model

sealed interface FileOutcome {
    data object Copied : FileOutcome

    data object SkippedExists : FileOutcome

    data class Failed(val reason: SmbErrorType, val message: String) : FileOutcome
}
