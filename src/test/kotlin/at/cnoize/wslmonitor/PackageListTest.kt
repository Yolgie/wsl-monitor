package at.cnoize.wslmonitor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class PackageListTest {
    @Test
    fun `extracts installed versions from apt output and ignores other lines`() {
        val output = """
            WARNING: apt does not have a stable CLI interface. Use with caution in scripts.

            Listing... Done
            curl/stable 8.14.1 amd64 [upgradable from: 8.14.0]
            zlib1g/bookworm-security 1:1.2.13.dfsg-1+deb12u2 amd64 [upgradable from: 1:1.2.13.dfsg-1+deb12u1]
            bash/stable,now 5.2.15 amd64 [installed]
        """.trimIndent().replace("\n", "\r\n")

        assertEquals(
            listOf("curl" to "8.14.0", "zlib1g" to "1:1.2.13.dfsg-1+deb12u1"),
            extractUpgradablePackages(output)
        )
    }

    @Test
    fun `listing with no upgrades yields an empty package list`() {
        assertEquals(emptyList<UpgradablePackage>(), extractUpgradablePackages("Listing... Done\n"))
    }

    @Test
    fun `formats one detail per package`() {
        assertEquals("• curl: 8.14.0\n• bash: 5.2", formatPackageList(listOf("curl" to "8.14.0", "bash" to "5.2")))
    }
}
