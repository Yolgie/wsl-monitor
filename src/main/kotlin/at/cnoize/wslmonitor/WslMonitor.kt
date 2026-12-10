package at.cnoize.wslmonitor

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.system.exitProcess

typealias UpgradablePackage = Pair<String, String>

private const val OUTPUT_FILE_NAME = ".wsl-monitor"
private val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/**
 * Main entry point for the application.
 * Executes WSL commands to check for updates and writes the results to a file.
 */
fun main(args: Array<String>) {
    if (args.size > 1 || args.firstOrNull()?.isBlank() == true) {
        System.err.println("Usage: wsl-monitor [distribution-name]")
        exitProcess(2)
    }
    val distribution = args.singleOrNull()
    val outputFile = Path.of(System.getProperty("user.home"), OUTPUT_FILE_NAME)
    println("Starting WSL Monitor")
    println("Results will be written to: $outputFile")

    try {
        executeWslCommand(distribution, listOf("apt", "update"))
        val upgradeOutput = executeWslCommand(distribution, listOf("apt", "list", "--upgradable"))
        val upgradablePackages = extractUpgradablePackages(upgradeOutput)
        writeResults(outputFile, upgradablePackages)
        println("WSL update check completed. Found ${upgradablePackages.size} upgradable packages.")
    } catch (e: IOException) {
        System.err.println("Error checking for updates: ${e.message}")
        exitProcess(1)
    }
}

/**
 * Executes a command in WSL and returns the output.
 * Uses ProcessBuilder to run the command in WSL with sudo privileges.
 *
 * @param distribution the WSL distribution to use, or null for the default
 * @param command The command to execute
 * @return The command output as a string
 */
private fun executeWslCommand(distribution: String?, command: List<String>): String {
    val commandList = buildList {
        add("wsl")
        if (distribution != null) {
            add("-d")
            add(distribution)
        }
        addAll(listOf("-e", "sudo", "-n"))
        addAll(command)
    }
    println("Executing: ${commandList.joinToString(" ")}")
    val processBuilder = ProcessBuilder(commandList)
    processBuilder.redirectErrorStream(true)
    val process = processBuilder.start()
    val output = captureProcessOutput(process)
    val exitCode = try {
        process.waitFor()
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        throw IOException("Command execution was interrupted", e)
    }
    if (exitCode != 0) {
        val message = when {
            output.contains("sudo: a password is required") ->
                "Passwordless sudo is not configured. Please follow the instructions in the README."
            output.contains("WSL distribution name not found") || output.contains("WSL_E_DISTRO_NOT_FOUND") ->
                "WSL distribution not found. Check the distribution name and WSL installation."
            else -> "Command '${command.joinToString(" ")}' exited with code $exitCode."
        }
        throw IOException("$message\n$output".trimEnd())
    }
    return output
}

/**
 * Captures the output from a process.
 *
 * @param process The process to capture output from
 * @return The captured output as a string
 */
private fun captureProcessOutput(process: Process): String {
    val output = StringBuilder()
    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
        var line: String?
        while (reader.readLine().also { line = it } != null) {
            output.append(line).append("\n")
        }
    }
    return output.toString()
}

/**
 * Writes the update check results to the output file.
 * Creates the output file if it doesn't exist and writes a formatted report
 * containing the number of upgradable packages and their details.
 *
 * @param outputPath the report file to write
 * @param upgradablePackages List of upgradable packages with their version information
 */
private fun writeResults(outputPath: Path, upgradablePackages: List<UpgradablePackage>) {
    val upgradableCount = upgradablePackages.size

    outputPath.parent?.let { parent ->
        if (!Files.exists(parent)) {
            Files.createDirectories(parent)
        }
    }

    Files.newBufferedWriter(outputPath).use { writer ->
        val now = LocalDateTime.now()
        writer.write("WSL Update Check - ${now.format(FORMATTER)}\n")
        writer.write("----------------------------------------\n")
        writer.write("Upgradable packages: $upgradableCount\n\n")
        if (upgradableCount > 0) {
            writer.write("Details:\n")
            writer.write(formatPackageList(upgradablePackages))
        } else {
            writer.write("Your system is up to date.\n")
        }
    }
}

/**
 * Extracts upgradable packages from apt output.
 * Parses the output of 'apt list --upgradable' command to identify packages
 * that can be upgraded and their version information.
 *
 * @param packageList The raw package list from apt list --upgradable command
 * @return A list of upgradable packages with their version information
 */
fun extractUpgradablePackages(packageList: String): List<UpgradablePackage> {
    return packageList.split("\n")
        .filter { it.contains("/") && it.contains("[upgradable from") }
        .map { line ->
            val packageName = line.split("/")[0].trim()
            val versionInfo = line.substringAfter("[upgradable from").removePrefix(":").substringBefore("]").trim()
            packageName to versionInfo
        }
}

/**
 * Formats a package list for better readability.
 * Converts the list of upgradable packages into a human-readable string format
 * with bullet points for each package.
 *
 * @param upgradablePackages List of upgradable packages with their version information
 * @return A formatted string with package information, one package per line with bullet points
 */
fun formatPackageList(upgradablePackages: List<UpgradablePackage>): String {
    return if (upgradablePackages.isEmpty()) {
        "No packages found."
    } else {
        upgradablePackages.joinToString("\n") { (name, version) ->
            "• $name: $version"
        }
    }
}
