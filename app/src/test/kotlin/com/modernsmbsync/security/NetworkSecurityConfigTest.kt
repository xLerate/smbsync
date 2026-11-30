package com.modernsmbsync.security

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** SMB does not go through the platform's TLS/HTTP stack, so the app permits no cleartext and trusts system CAs only. */
class NetworkSecurityConfigTest {
    private val config = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/res/xml/network_security_config.xml")).documentElement

    private fun elements(tag: String) = config.getElementsByTagName(tag).let { list ->
        (0 until list.length).map { list.item(it) as Element }
    }

    @Test
    fun noCleartextAnywhere() {
        assertEquals(
            emptyList<String>(),
            elements("domain-config").map {
                it.getAttribute("cleartextTrafficPermitted")
            },
        )
        assertEquals("false", elements("base-config").single().getAttribute("cleartextTrafficPermitted"))
    }

    @Test
    fun onlySystemCertificatesAreTrusted() {
        assertEquals(listOf("system"), elements("certificates").map { it.getAttribute("src") })
    }
}
