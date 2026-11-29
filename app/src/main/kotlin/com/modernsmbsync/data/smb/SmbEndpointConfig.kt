package com.modernsmbsync.data.smb

import com.modernsmbsync.BuildConfig

/** Transport endpoint details not stored per connection; debug builds may point at a test server port. */
data class SmbEndpointConfig(val port: Int = DEFAULT_PORT) {
    companion object {
        const val DEFAULT_PORT = 445

        fun fromBuildConfig() = SmbEndpointConfig(BuildConfig.SMB_TEST_PORT)
    }
}
