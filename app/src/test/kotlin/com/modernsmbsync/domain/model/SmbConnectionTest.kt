package com.modernsmbsync.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SmbConnectionTest {
    private val saved = SmbConnection("nas", "photos", "WG", "ronald", "Handy/2025", remoteFolderSelected = true)

    @Test
    fun changedHostResetsTheRemoteFolder() {
        val changed = saved.withServer(host = "pc", share = "photos", domain = "WG", username = "ronald")

        assertEquals(SmbConnection("pc", "photos", "WG", "ronald", "", remoteFolderSelected = false), changed)
    }

    @Test
    fun changedShareResetsTheRemoteFolder() {
        val changed = saved.withServer(host = "nas", share = "media", domain = "WG", username = "ronald")

        assertEquals("", changed.remotePath)
        assertEquals(false, changed.remoteFolderSelected)
    }

    @Test
    fun hostAndShareAreComparedCaseInsensitively() {
        val changed = saved.withServer(host = "NAS", share = "Photos", domain = "WG", username = "ronald")

        assertEquals(SmbConnection("NAS", "Photos", "WG", "ronald", "Handy/2025", remoteFolderSelected = true), changed)
    }

    @Test
    fun domainAndUserChangesKeepTheRemoteFolder() {
        val changed = saved.withServer(host = "nas", share = "photos", domain = "", username = "anna")

        assertEquals(SmbConnection("nas", "photos", "", "anna", "Handy/2025", remoteFolderSelected = true), changed)
    }

    @Test
    fun anUnselectedFolderStaysUnselectedOnTheSameServer() {
        val reset = saved.copy(remotePath = "", remoteFolderSelected = false)

        val changed = reset.withServer(host = "nas", share = "photos", domain = "WG", username = "ronald")

        assertEquals(false, changed.remoteFolderSelected)
    }
}
