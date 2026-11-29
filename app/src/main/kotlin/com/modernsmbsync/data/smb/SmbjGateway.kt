package com.modernsmbsync.data.smb

import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/** smbj-backed [SmbGateway] (research.md R1). SMB1 is not offered. */
class SmbjGateway(
    private val endpoint: SmbEndpointConfig,
    private val errorMapper: SmbErrorMapper,
    private val dispatchers: AppDispatchers,
    configFactory: () -> SmbConfig = ::defaultConfig,
) : SmbGateway {
    // Built on first connect (an IO thread): SmbConfig.builder() triggers slf4j's classpath scan.
    private val config by lazy(configFactory)

    override suspend fun testConnection(connection: SmbConnection, credential: SmbCredential): ConnectionTestResult =
        try {
            withTimeout(TEST_CONNECTION_TIMEOUT_MS) {
                when (val result = open(connection, credential)) {
                    is SmbResult.Ok -> {
                        val session = result.value
                        try {
                            ConnectionTestResult.Success(session.dialect, session.signed, session.encrypted)
                        } finally {
                            withContext(NonCancellable + dispatchers.io) { runCatching { session.close() } }
                        }
                    }

                    is SmbResult.Err -> ConnectionTestResult.Failure(result.type, result.message)
                }
            }
        } catch (_: TimeoutCancellationException) {
            ConnectionTestResult.Failure(SmbErrorType.TIMEOUT, errorMapper.messages.messageFor(SmbErrorType.TIMEOUT))
        }

    /** Consumes [credential]: its password is wiped once the authentication context holds a copy. */
    override suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession> = try {
        SmbResult.Ok(runInterruptible(dispatchers.io) { connect(connection, credential) })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        errorMapper.toErr(e)
    } finally {
        credential.wipe()
    }

    private fun connect(connection: SmbConnection, credential: SmbCredential): SmbSession {
        val client = SMBClient(config)
        try {
            val smbConnection = client.connect(connection.host, endpoint.port)
            val auth = AuthenticationContext(connection.username, credential.password, connection.domain)
            credential.wipe()
            val session = smbConnection.authenticate(auth)
            val share = session.connectShare(connection.share) as? DiskShare
                ?: error("Share ${connection.share} is not a disk share")
            return SmbjSession(
                client = client,
                share = share,
                dialect = smbConnection.connectionContext.negotiatedProtocol.dialect.name,
                signed = session.sessionContext.isSigningRequired,
                encrypted = session.shouldEncryptData(),
                errorMapper = errorMapper,
                io = dispatchers.io,
            )
        } catch (e: Throwable) {
            client.close()
            throw e
        }
    }

    companion object {
        private const val TEST_CONNECTION_TIMEOUT_MS = 10_000L
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val SOCKET_READ_TIMEOUT_S = 15L
        private const val REQUEST_TIMEOUT_S = 30L
        private const val BUFFER_SIZE = 1024 * 1024

        fun defaultConfig(): SmbConfig = SmbConfig.builder()
            .withDialects(
                SMB2Dialect.SMB_3_1_1,
                SMB2Dialect.SMB_3_0_2,
                SMB2Dialect.SMB_3_0,
                SMB2Dialect.SMB_2_1,
                SMB2Dialect.SMB_2_0_2,
            )
            .withEncryptData(true)
            .withSigningRequired(false)
            .withSocketFactory(ConnectTimeoutSocketFactory(CONNECT_TIMEOUT_MS))
            .withSoTimeout(SOCKET_READ_TIMEOUT_S, TimeUnit.SECONDS)
            .withTimeout(REQUEST_TIMEOUT_S, TimeUnit.SECONDS)
            .withReadBufferSize(BUFFER_SIZE)
            .withWriteBufferSize(BUFFER_SIZE)
            .withSecurityProvider(BCSecurityProvider())
            .build()
    }
}

/** smbj connects via `createSocket(host, port)`, which has no timeout; this bounds the TCP connect. */
internal class ConnectTimeoutSocketFactory(private val timeoutMs: Int) : SocketFactory() {
    override fun createSocket(): Socket = Socket()

    override fun createSocket(host: String, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        connected(InetSocketAddress(host, port), InetSocketAddress(localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        connected(InetSocketAddress(address, port), InetSocketAddress(localAddress, localPort))

    private fun connected(remote: InetSocketAddress, local: InetSocketAddress? = null): Socket = Socket().apply {
        try {
            local?.let(::bind)
            connect(remote, timeoutMs)
        } catch (e: Exception) {
            close()
            throw e
        }
    }
}
