package com.modernsmbsync.testing

import org.junit.Assume.assumeTrue

/** Samba-dependent tests skip when the server is unreachable, unless the build requires it (-PrequireSamba). */
object SambaAvailability {
    fun requireOrSkip(reachable: Boolean, required: Boolean) {
        if (reachable) return
        if (required) throw AssertionError("Samba required but not reachable")
        assumeTrue("Samba not reachable", false)
    }
}
