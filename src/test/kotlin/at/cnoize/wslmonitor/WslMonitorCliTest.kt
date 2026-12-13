package at.cnoize.wslmonitor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@EnabledOnOs(OS.LINUX)
internal class WslMonitorCliTest {
    @TempDir
    private lateinit var tempDir: Path

    private val report get() = tempDir.resolve(".wsl-monitor")
    private val commandLog get() = tempDir.resolve("wsl-calls")
    private val update = listOf("-e", "sudo", "-n", "apt", "update")
    private val listUpgradable = listOf("-e", "sudo", "-n", "apt", "list", "--upgradable")

    @BeforeEach
    fun installWslFixture() {
        val fakeWsl = tempDir.resolve("wsl")
        requireNotNull(javaClass.getResourceAsStream("/wsl-fixture.sh")).use { Files.copy(it, fakeWsl) }
        check(fakeWsl.toFile().setExecutable(true)) { "Could not make the WSL fixture executable" }
    }

    @Test
    fun `runs both commands in order and reports all available updates`() {
        val result = runMonitor(listOutput = """
            Listing... Done
            curl/stable 8.14.1 amd64 [upgradable from: 8.14.0]
            zlib1g/stable 1.3.2 amd64 [upgradable from: 1.3.1]
        """.trimIndent())

        assertEquals(0, result.exitCode, result.stderr)
        assertEquals(listOf(update, listUpgradable), recordedCommands())
        assertTrue(result.stdout.contains("WSL update check completed. Found 2 upgradable packages."))
        val lines = Files.readAllLines(report)
        val header = "WSL Update Check - "
        assertTrue(lines.first().startsWith(header))
        LocalDateTime.parse(lines.first().removePrefix(header), DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"))
        assertEquals(
            listOf("----------------------------------------", "Upgradable packages: 2", "", "Details:", "• curl: 8.14.0", "• zlib1g: 1.3.1"),
            lines.drop(1)
        )
    }

    @Test
    fun `uses a named distribution for both commands and reports no updates`() {
        val result = runMonitor("Ubuntu Test")
        val distributionSelection = listOf("-d", "Ubuntu Test")

        assertEquals(0, result.exitCode, result.stderr)
        assertEquals(listOf(distributionSelection + update, distributionSelection + listUpgradable), recordedCommands())
        assertEquals(listOf("Upgradable packages: 0", "", "Your system is up to date."), Files.readAllLines(report).drop(2))
    }

    @Test
    fun `a second successful run replaces the previous report`() {
        val firstRun = runMonitor(listOutput = """
            Listing... Done
            curl/stable 8.14.1 amd64 [upgradable from: 8.14.0]
            zlib1g/stable 1.3.2 amd64 [upgradable from: 1.3.1]
        """.trimIndent())
        assertEquals(0, firstRun.exitCode, firstRun.stderr)
        assertEquals(
            listOf("Upgradable packages: 2", "", "Details:", "• curl: 8.14.0", "• zlib1g: 1.3.1"),
            Files.readAllLines(report).drop(2)
        )

        val secondRun = runMonitor(listOutput = "bash/stable 5.2.16 amd64 [upgradable from: 5.2.15]")
        assertEquals(0, secondRun.exitCode, secondRun.stderr)
        assertEquals(
            listOf("Upgradable packages: 1", "", "Details:", "• bash: 5.2.15"),
            Files.readAllLines(report).drop(2)
        )
    }

    @Test
    fun `refresh failure stops the check and preserves the previous report`() {
        val previousReport = "Report from the previous successful run\n"
        Files.writeString(report, previousReport)

        val result = runMonitor(updateExit = 100, updateError = "E: Failed to fetch")

        assertEquals(1, result.exitCode)
        assertEquals(listOf(update), recordedCommands())
        assertTrue(result.stderr.contains("Command 'apt update' exited with code 100."))
        assertTrue(result.stderr.contains("E: Failed to fetch"))
        assertFalse(result.stdout.contains("WSL update check completed."))
        assertEquals(previousReport, Files.readString(report))
    }

    @Test
    fun `missing passwordless sudo gives a diagnostic and creates no report`() {
        val result = runMonitor(updateExit = 1, updateError = "sudo: a password is required")

        assertEquals(1, result.exitCode)
        assertEquals(listOf(update), recordedCommands())
        assertTrue(result.stderr.contains("Passwordless sudo is not configured."))
        assertFalse(Files.exists(report))
    }

    @Test
    fun `listing failure creates no report even if apt printed package data`() {
        val result = runMonitor(listOutput = "curl/stable 8.14.1 amd64 [upgradable from: 8.14.0]", listExit = 100)

        assertEquals(1, result.exitCode)
        assertEquals(listOf(update, listUpgradable), recordedCommands())
        assertTrue(result.stderr.contains("Command 'apt list --upgradable' exited with code 100."))
        assertFalse(Files.exists(report))
    }

    @Test
    fun `an unknown distribution gives a diagnostic and creates no report`() {
        val result = runMonitor("MissingDistro", updateExit = 1, updateError = "Wsl/Service/WSL_E_DISTRO_NOT_FOUND")

        assertEquals(1, result.exitCode)
        assertEquals(listOf(listOf("-d", "MissingDistro") + update), recordedCommands())
        assertTrue(result.stderr.contains("WSL distribution not found."))
        assertFalse(Files.exists(report))
    }

    @Test
    fun `extra arguments print usage without calling WSL`() {
        val result = runMonitor("Ubuntu", "Debian")

        assertEquals(2, result.exitCode)
        assertTrue(result.stderr.contains("Usage: wsl-monitor [distribution-name]"))
        assertFalse(Files.exists(commandLog))
        assertFalse(Files.exists(report))
    }

    private fun recordedCommands(): List<List<String>> =
        Files.readAllLines(commandLog).map { it.removeSuffix("\t").split('\t') }

    private fun runMonitor(
        vararg arguments: String,
        updateExit: Int = 0,
        updateError: String = "",
        listExit: Int = 0,
        listOutput: String = "Listing... Done"
    ): RunResult {
        val stdout = tempDir.resolve("stdout")
        val stderr = tempDir.resolve("stderr")
        val launcher = Path.of(System.getProperty("wslMonitor.installDir"), "bin", "wsl-monitor")
        val builder = ProcessBuilder(listOf(launcher.toString(), *arguments))
            .redirectOutput(stdout.toFile())
            .redirectError(stderr.toFile())
        builder.environment().apply {
            put("PATH", "$tempDir:${get("PATH")}")
            put("JAVA_HOME", System.getProperty("java.home"))
            put("JAVA_OPTS", "-Duser.home=\"$tempDir\"")
            put("WSL_FIXTURE_CALLS", commandLog.toString())
            put("WSL_FIXTURE_UPDATE_EXIT", updateExit.toString())
            put("WSL_FIXTURE_UPDATE_ERROR", updateError)
            put("WSL_FIXTURE_LIST_EXIT", listExit.toString())
            put("WSL_FIXTURE_LIST_OUTPUT", listOutput)
        }

        val process = builder.start()
        if (!process.waitFor(15, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("WSL Monitor did not finish in 15 seconds.\n${Files.readString(stderr)}")
        }
        return RunResult(process.exitValue(), Files.readString(stdout), Files.readString(stderr))
    }

    private data class RunResult(val exitCode: Int, val stdout: String, val stderr: String)
}
