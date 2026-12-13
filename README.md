# WSL Monitor

A small Windows application that monitors updates in WSL2 Debian/Ubuntu distributions.

## Features

- Checks for available updates in WSL2 Debian/Ubuntu
- Runs `apt update` before checking for upgradable packages
- Counts and lists all upgradable packages
- Writes results to a file (`.wsl-monitor`) in the user's home directory
- Can be scheduled using Windows Task Scheduler

## Requirements

- Windows 10/11 with WSL2 installed
- Debian or Ubuntu distribution installed in WSL2
- Java 21 or higher to run the application
- JDK 21 to build with the included Gradle wrapper
- Passwordless sudo configured in your WSL distribution (see below)

### Configuring Passwordless Sudo in WSL

The application uses sudo to run apt commands without requiring a password prompt. To configure passwordless sudo add this to your sudoers file in your WSL distro:
   ```
   yourusername ALL=(ALL) NOPASSWD: /usr/bin/apt update, /usr/bin/apt list --upgradable
   ```

## Building the Application

Build the application and install its launcher with the runtime dependencies.

```powershell
.\gradlew.bat installDist
```

The installed application is in `build\install\wsl-monitor`. Keep the `bin` and `lib` directories together if you move it.

## Running the Application

Pass the name shown by `wsl --list --quiet` to select a distribution. With no argument, the monitor uses your default WSL distribution.

```powershell
# Use default WSL distribution
.\build\install\wsl-monitor\bin\wsl-monitor.bat

# Specify Ubuntu distribution
.\build\install\wsl-monitor\bin\wsl-monitor.bat Ubuntu
```

The application runs once and exits. A failed WSL command produces a diagnostic on stderr and a nonzero exit status. The previous report stays in place if `apt update` or `apt list --upgradable` fails.

## Output

The application writes its output to a file named `.wsl-monitor` in your Windows user home directory. The file contains:
- Timestamp of the check
- Number of upgradable packages
- Details of upgradable packages (if any)

## Setting Up Scheduled Execution

### Using Windows Task Scheduler

1. Open Windows Task Scheduler
2. Create a new Basic Task
3. Name it "WSL Update Monitor" (or any name you prefer)
4. Set the trigger (e.g., Daily)
5. For the action, select "Start a program"
6. Enter `cmd.exe` in **Program/script**.
7. Enter `/d /s /c ""C:\path\to\wsl-monitor\bin\wsl-monitor.bat" Ubuntu"` in **Add arguments**.
   - Use the actual path to your installed launcher.
   - Replace `Ubuntu` with your distribution name or omit it to use the default distribution.
   - Run the task as the Windows user who owns the WSL distribution and has Java available on `PATH` or through `JAVA_HOME`.
8. Finish the wizard

## Customization

To modify the application:

- Specify your WSL distribution name as a command-line argument (as shown in the "Running the Application" section)
- Modify the output filename by changing `OUTPUT_FILE_NAME` in `WslMonitor.kt`

## Development

The Kotlin entry point, WSL command execution, and report formatting are in `WslMonitor.kt`.

### Tests

On Linux, `bash ./gradlew test` runs the JUnit parser tests and launches the installed CLI against a fake `wsl` with a temporary home. GitHub Actions runs this suite as part of `build`. On Windows, `.\gradlew.bat test` runs the parser tests.

GitHub Actions also runs a WSL2 smoke test on Windows for pull requests and pushes to `main`. CI takes a baseline with an empty local APT repository, then installs version 1.0 of a test package and publishes 2.0. It runs the monitor again and checks that the package appears and the reported count increases by exactly one.

To run the smoke test locally, use a disposable WSL2 Debian or Ubuntu distribution with passwordless sudo configured as described above. The smoke test runs `apt update` in that distribution and checks the report in a temporary directory. The local run below accepts any package count, including zero.

```powershell
.\scripts\Test-WslSmoke.ps1 -Distribution Ubuntu-Test
```

### Future Improvements

See the [tasks.md](docs/tasks.md) file for a detailed list of planned improvements to the project.

## License

This project is licensed under the MIT License - see the LICENSE file for details.

## Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

## Disclaimer

This project was mostly created with AI-assisted coding using Junie, Jetbrains AI and ChatGPT. The AI tools were used to help with code generation, problem-solving, commit messages, and documentation.
