package com.modernsmbsync.data.discovery

import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import org.w3c.dom.Element
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.UUID
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

/** Holds the Wi-Fi multicast lock while open; replies to the probe may be filtered without it (research R2). */
fun interface MulticastLockFactory {
    fun acquire(): AutoCloseable
}

class WifiMulticastLockFactory(private val wifiManager: WifiManager?) : MulticastLockFactory {
    override fun acquire(): AutoCloseable {
        val lock = wifiManager?.createMulticastLock(LOCK_TAG)?.apply {
            setReferenceCounted(false)
            acquire()
        }
        return AutoCloseable { lock?.takeIf { it.isHeld }?.release() }
    }

    private companion object {
        const val LOCK_TAG = "smbsync-discovery"
    }
}

/**
 * WS-Discovery `Probe` for `wsdp:Device` (Windows, Samba with wsdd). Sends the probe twice, 1 s apart, then
 * collects unicast `ProbeMatches` until cancelled. Never connects to a server (FR-006).
 */
class WsDiscoveryProbe(
    private val multicastLock: MulticastLockFactory,
    private val io: CoroutineDispatcher,
    private val reverseDns: suspend (String) -> String? = { lookUpHostName(it, io) },
) : DiscoverySource {
    class Probe(val messageId: String, val bytes: ByteArray)

    override fun servers(): Flow<DiscoveredServer> = channelFlow {
        val probe = newProbe()
        multicastLock.acquire().use {
            DatagramSocket().use { socket ->
                socket.soTimeout = RECEIVE_POLL_MS
                launch {
                    val target = InetSocketAddress(InetAddress.getByName(MULTICAST_GROUP), PORT)
                    repeat(SEND_COUNT) { attempt ->
                        if (attempt > 0) delay(SEND_INTERVAL_MS)
                        runInterruptible { socket.send(DatagramPacket(probe.bytes, probe.bytes.size, target)) }
                    }
                }
                val seen = HashSet<String>()
                val buffer = ByteArray(MAX_REPLY_BYTES + 1)
                while (isActive) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    val received = runInterruptible {
                        try {
                            socket.receive(packet)
                            true
                        } catch (_: SocketTimeoutException) {
                            false
                        }
                    }
                    if (!received) continue
                    for (address in parseReply(packet.data, packet.length, probe.messageId)) {
                        if (!seen.add(address)) continue
                        send(DiscoveredServer(address, address, DiscoveryProtocol.WS_DISCOVERY))
                        launch {
                            reverseDns(address)?.let {
                                send(DiscoveredServer(address, it, DiscoveryProtocol.WS_DISCOVERY))
                            }
                        }
                    }
                }
            }
        }
    }.flowOn(io)

    companion object {
        const val MULTICAST_GROUP = "239.255.255.250"
        const val PORT = 3702
        const val MAX_REPLY_BYTES = 64 * 1024
        private const val SEND_COUNT = 2
        private const val SEND_INTERVAL_MS = 1_000L
        private const val RECEIVE_POLL_MS = 250
        private const val REVERSE_DNS_TIMEOUT_MS = 2_000L

        private const val NS_SOAP = "http://www.w3.org/2003/05/soap-envelope"
        private const val NS_WSA = "http://schemas.xmlsoap.org/ws/2004/08/addressing"
        private const val NS_WSD = "http://schemas.xmlsoap.org/ws/2005/04/discovery"
        private const val NS_WSDP = "http://schemas.xmlsoap.org/ws/2006/02/devprof"

        /** A probe with a fresh random `MessageID`. */
        fun newProbe(): Probe {
            val messageId = "urn:uuid:${UUID.randomUUID()}"
            val xml = """<?xml version="1.0" encoding="utf-8"?>""" +
                """<soap:Envelope xmlns:soap="$NS_SOAP" xmlns:wsa="$NS_WSA" xmlns:wsd="$NS_WSD" """ +
                """xmlns:wsdp="$NS_WSDP">""" +
                "<soap:Header>" +
                "<wsa:To>urn:schemas-xmlsoap-org:ws:2005:04:discovery</wsa:To>" +
                "<wsa:Action>$NS_WSD/Probe</wsa:Action>" +
                "<wsa:MessageID>$messageId</wsa:MessageID>" +
                "</soap:Header>" +
                "<soap:Body><wsd:Probe><wsd:Types>wsdp:Device</wsd:Types></wsd:Probe></soap:Body>" +
                "</soap:Envelope>"
            return Probe(messageId, xml.toByteArray(Charsets.UTF_8))
        }

        /**
         * IPv4 addresses from the `XAddrs` of a `ProbeMatches` reply to [expectedMessageId]. Untrusted input:
         * oversized replies, DTDs/entities and anything malformed yield an empty list.
         */
        fun parseReply(data: ByteArray, length: Int, expectedMessageId: String): List<String> {
            if (length <= 0 || length > MAX_REPLY_BYTES || length > data.size) return emptyList()
            val text = String(data, 0, length, Charsets.UTF_8)
            if (text.contains("<!DOCTYPE", ignoreCase = true) || text.contains("<!ENTITY", ignoreCase = true)) {
                return emptyList()
            }
            val document = try {
                secureBuilder().parse(InputSource(StringReader(text)))
            } catch (_: Exception) {
                return emptyList()
            }
            val relatesTo = document.elements("RelatesTo").firstOrNull()?.textContent?.trim()
            if (relatesTo != expectedMessageId) return emptyList()
            return document.elements("ProbeMatch")
                .flatMap { match -> (match as Element).elements("XAddrs") }
                .flatMap { it.textContent.trim().split(Regex("\\s+")) }
                .mapNotNull(::ipv4Host)
                .distinct()
        }

        private fun ipv4Host(url: String): String? {
            if (url.isEmpty()) return null
            val host = try {
                URI(url).host
            } catch (_: Exception) {
                null
            } ?: return null
            return host.takeIf { parseIpv4(it) != null }
        }

        private fun org.w3c.dom.Document.elements(localName: String) =
            getElementsByTagNameNS("*", localName).let { list -> (0 until list.length).map { list.item(it) } }

        private fun Element.elements(localName: String) =
            getElementsByTagNameNS("*", localName).let { list -> (0 until list.length).map { list.item(it) } }

        private fun secureBuilder(): DocumentBuilder {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
                isValidating = false
            }
            // Android's parser rejects unknown features; DTDs are already refused above.
            listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
                XMLConstants.FEATURE_SECURE_PROCESSING to true,
            ).forEach { (feature, value) -> runCatching { factory.setFeature(feature, value) } }
            return factory.newDocumentBuilder().apply { setErrorHandler(SilentErrors) }
        }

        private object SilentErrors : ErrorHandler {
            override fun warning(exception: SAXParseException) = Unit

            override fun error(exception: SAXParseException) = throw exception

            override fun fatalError(exception: SAXParseException) = throw exception
        }

        /** Reverse DNS name (first label) or `null`; bounded because resolvers may hang. */
        private suspend fun lookUpHostName(address: String, io: CoroutineDispatcher): String? {
            val lookup = CoroutineScope(io).async { InetAddress.getByName(address).canonicalHostName }
            val name = withTimeoutOrNull(REVERSE_DNS_TIMEOUT_MS) { runCatching { lookup.await() }.getOrNull() }
            if (name == null) lookup.cancel()
            return name?.takeIf { it != address && parseIpv4(it) == null }?.substringBefore('.')?.ifEmpty { null }
        }
    }
}
