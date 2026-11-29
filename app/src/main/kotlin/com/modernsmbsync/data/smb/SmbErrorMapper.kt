package com.modernsmbsync.data.smb

import android.content.res.Resources
import androidx.annotation.StringRes
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.protocol.transport.TransportException
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.TimeoutCancellationException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

fun interface SmbErrorMessages {
    fun messageFor(type: SmbErrorType): String
}

@StringRes
fun SmbErrorType.messageRes(): Int = when (this) {
    SmbErrorType.NETWORK_UNREACHABLE -> R.string.smb_error_network_unreachable
    SmbErrorType.AUTHENTICATION_FAILED -> R.string.smb_error_authentication_failed
    SmbErrorType.SHARE_NOT_FOUND -> R.string.smb_error_share_not_found
    SmbErrorType.TIMEOUT -> R.string.smb_error_timeout
    SmbErrorType.ACCESS_DENIED -> R.string.smb_error_access_denied
    SmbErrorType.DISK_FULL -> R.string.smb_error_disk_full
    SmbErrorType.PATH_NOT_FOUND -> R.string.smb_error_path_not_found
    SmbErrorType.UNKNOWN -> R.string.smb_error_unknown
}

class ResourceSmbErrorMessages(private val resources: Resources) : SmbErrorMessages {
    override fun messageFor(type: SmbErrorType): String = resources.getString(type.messageRes())
}

/** Maps transport and NTSTATUS failures to [SmbErrorType]; messages never echo exception text. */
class SmbErrorMapper(val messages: SmbErrorMessages) {
    fun typeOf(error: Throwable): SmbErrorType {
        val chain = generateSequence(error) { it.cause.takeUnless { c -> c === it } }.take(MAX_CAUSE_DEPTH).toList()
        return chain.firstNotNullOfOrNull(::classify)
            // A dropped connection only counts when no more specific cause (e.g. a timeout) is in the chain.
            ?: SmbErrorType.NETWORK_UNREACHABLE.takeIf {
                chain.any { it is TransportException || it is SocketException }
            }
            ?: SmbErrorType.UNKNOWN
    }

    fun toErr(error: Throwable): SmbResult.Err {
        val type = typeOf(error)
        return SmbResult.Err(type, messages.messageFor(type))
    }

    private fun classify(error: Throwable): SmbErrorType? = when (error) {
        is UnknownHostException, is ConnectException, is NoRouteToHostException -> SmbErrorType.NETWORK_UNREACHABLE
        is SocketTimeoutException, is TimeoutCancellationException -> SmbErrorType.TIMEOUT
        is SMBApiException -> classifyStatus(error.statusCode)
        else -> null
    }

    private fun classifyStatus(code: Long): SmbErrorType = when (code) {
        STATUS_LOGON_FAILURE, STATUS_ACCOUNT_RESTRICTION, STATUS_INVALID_LOGON_HOURS, STATUS_INVALID_WORKSTATION,
        STATUS_PASSWORD_EXPIRED, STATUS_ACCOUNT_DISABLED, STATUS_ACCOUNT_EXPIRED, STATUS_PASSWORD_MUST_CHANGE,
        STATUS_ACCOUNT_LOCKED_OUT,
        -> SmbErrorType.AUTHENTICATION_FAILED

        STATUS_BAD_NETWORK_NAME -> SmbErrorType.SHARE_NOT_FOUND

        STATUS_IO_TIMEOUT -> SmbErrorType.TIMEOUT

        STATUS_ACCESS_DENIED -> SmbErrorType.ACCESS_DENIED

        STATUS_DISK_FULL, STATUS_QUOTA_EXCEEDED -> SmbErrorType.DISK_FULL

        STATUS_OBJECT_NAME_NOT_FOUND, STATUS_OBJECT_PATH_NOT_FOUND -> SmbErrorType.PATH_NOT_FOUND

        else -> SmbErrorType.UNKNOWN
    }

    private companion object {
        const val MAX_CAUSE_DEPTH = 16
        const val STATUS_ACCESS_DENIED = 0xC0000022L
        const val STATUS_OBJECT_NAME_NOT_FOUND = 0xC0000034L
        const val STATUS_OBJECT_PATH_NOT_FOUND = 0xC000003AL
        const val STATUS_QUOTA_EXCEEDED = 0xC0000044L
        const val STATUS_LOGON_FAILURE = 0xC000006DL
        const val STATUS_ACCOUNT_RESTRICTION = 0xC000006EL
        const val STATUS_INVALID_LOGON_HOURS = 0xC000006FL
        const val STATUS_INVALID_WORKSTATION = 0xC0000070L
        const val STATUS_PASSWORD_EXPIRED = 0xC0000071L
        const val STATUS_ACCOUNT_DISABLED = 0xC0000072L
        const val STATUS_DISK_FULL = 0xC000007FL
        const val STATUS_IO_TIMEOUT = 0xC00000B5L
        const val STATUS_BAD_NETWORK_NAME = 0xC00000CCL
        const val STATUS_ACCOUNT_EXPIRED = 0xC0000193L
        const val STATUS_PASSWORD_MUST_CHANGE = 0xC0000224L
        const val STATUS_ACCOUNT_LOCKED_OUT = 0xC0000234L
    }
}
