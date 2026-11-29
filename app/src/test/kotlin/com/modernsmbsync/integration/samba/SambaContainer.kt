package com.modernsmbsync.integration.samba

import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.images.builder.ImageFromDockerfile
import java.nio.file.Paths

/** One Samba container per test JVM, built from testing/samba (passed in as `samba.dockerfile.dir`). */
object SambaContainer {
    const val USER = "smbtest"
    const val PASSWORD = "smbtest-pass"
    private const val SMB_PORT = 445

    private val container: GenericContainer<*> by lazy {
        val dir = requireNotNull(System.getProperty("samba.dockerfile.dir")) { "run via ./gradlew sambaTest" }
        GenericContainer(ImageFromDockerfile("modernsmbsync-samba-test", false).withFileFromPath(".", Paths.get(dir)))
            .withExposedPorts(SMB_PORT)
            .waitingFor(Wait.forListeningPort())
            .also { it.start() }
    }

    val host: String get() = container.host
    val port: Int get() = container.getMappedPort(SMB_PORT)
}
