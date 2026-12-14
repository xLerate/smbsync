package com.modernsmbsync.data.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WsDiscoveryProbeTest {
    private val messageId = "urn:uuid:11111111-2222-3333-4444-555555555555"

    private fun probeMatch(
        xAddrs: String = "http://192.168.1.35:5357/6a1f0c2e-0000-0000-0000-000000000000",
        relatesTo: String = messageId,
        prolog: String = "",
        padding: String = "",
    ) = """
        <?xml version="1.0" encoding="utf-8"?>
        $prolog
        <soap:Envelope xmlns:soap="http://www.w3.org/2003/05/soap-envelope"
            xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing"
            xmlns:wsd="http://schemas.xmlsoap.org/ws/2005/04/discovery"
            xmlns:wsdp="http://schemas.xmlsoap.org/ws/2006/02/devprof">
          <soap:Header>
            <wsa:To>http://schemas.xmlsoap.org/ws/2004/08/addressing/role/anonymous</wsa:To>
            <wsa:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/ProbeMatches</wsa:Action>
            <wsa:MessageID>urn:uuid:99999999-0000-0000-0000-000000000000</wsa:MessageID>
            <wsa:RelatesTo>$relatesTo</wsa:RelatesTo>
          </soap:Header>
          <soap:Body>
            <wsd:ProbeMatches>
              <wsd:ProbeMatch>
                <wsa:EndpointReference><wsa:Address>urn:uuid:6a1f0c2e</wsa:Address></wsa:EndpointReference>
                <wsd:Types>wsdp:Device pub:Computer</wsd:Types>
                <wsd:XAddrs>$xAddrs</wsd:XAddrs>
                <wsd:MetadataVersion>1</wsd:MetadataVersion>
              </wsd:ProbeMatch>
            </wsd:ProbeMatches>
            $padding
          </soap:Body>
        </soap:Envelope>
    """.trimIndent().toByteArray()

    private fun parse(bytes: ByteArray) = WsDiscoveryProbe.parseReply(bytes, bytes.size, messageId)

    @Test
    fun validProbeMatchYieldsTheIpv4FromXAddrs() {
        assertEquals(listOf("192.168.1.35"), parse(probeMatch()))
    }

    @Test
    fun multipleXAddrsKeepOnlyValidIpv4() {
        val xAddrs = "http://[fe80::1]:5357/x http://nas.local:5357/x http://192.168.1.20:5357/x"

        assertEquals(listOf("192.168.1.20"), parse(probeMatch(xAddrs = xAddrs)))
    }

    @Test
    fun replyWithoutValidIpv4IsDropped() {
        assertEquals(emptyList<String>(), parse(probeMatch(xAddrs = "http://nas.local:5357/x")))
        assertEquals(emptyList<String>(), parse(probeMatch(xAddrs = "http://300.1.1.1:5357/x")))
        assertEquals(emptyList<String>(), parse(probeMatch(xAddrs = "")))
    }

    @Test
    fun replyLargerThan64KbIsDropped() {
        val padding = "<!--" + "x".repeat(64 * 1024) + "-->"

        assertEquals(emptyList<String>(), parse(probeMatch(padding = padding)))
    }

    @Test
    fun doctypeAndExternalEntitiesAreRejected() {
        val xxe = """<!DOCTYPE soap:Envelope [<!ENTITY ip SYSTEM "file:///etc/hosts">]>"""
        assertEquals(emptyList<String>(), parse(probeMatch(prolog = xxe, xAddrs = "http://192.168.1.35:5357/&ip;")))

        val plainDoctype = """<!DOCTYPE soap:Envelope>"""
        assertEquals(emptyList<String>(), parse(probeMatch(prolog = plainDoctype)))
    }

    @Test
    fun replyToAnotherProbeIsIgnored() {
        assertEquals(emptyList<String>(), parse(probeMatch(relatesTo = "urn:uuid:other")))
    }

    @Test
    fun malformedXmlIsDropped() {
        assertEquals(emptyList<String>(), parse("<soap:Envelope><unclosed>".toByteArray()))
        assertEquals(emptyList<String>(), parse(ByteArray(0)))
    }

    @Test
    fun eachProbeGetsARandomMessageId() {
        val first = WsDiscoveryProbe.newProbe()
        val second = WsDiscoveryProbe.newProbe()

        assertNotEquals(first.messageId, second.messageId)
        assertTrue(first.messageId.startsWith("urn:uuid:"))
        val text = first.bytes.decodeToString()
        assertTrue(text, "<wsa:MessageID>${first.messageId}</wsa:MessageID>" in text)
        assertTrue(text, "wsdp:Device" in text)
        assertTrue(text, "http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe<" in text)
    }
}
