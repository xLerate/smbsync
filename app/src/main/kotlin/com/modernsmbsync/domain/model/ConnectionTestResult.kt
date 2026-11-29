package com.modernsmbsync.domain.model

sealed interface ConnectionTestResult {
    data class Success(val dialect: String, val signed: Boolean, val encrypted: Boolean) : ConnectionTestResult

    data class Failure(val reason: SmbErrorType, val message: String) : ConnectionTestResult
}

enum class SmbErrorType {
    NETWORK_UNREACHABLE,
    AUTHENTICATION_FAILED,
    SHARE_NOT_FOUND,
    TIMEOUT,
    ACCESS_DENIED,
    DISK_FULL,
    PATH_NOT_FOUND,
    UNKNOWN,
}
