package com.modernsmbsync.domain.model

sealed interface SmbResult<out T> {
    data class Ok<T>(val value: T) : SmbResult<T>

    data class Err(val type: SmbErrorType, val message: String) : SmbResult<Nothing>
}
