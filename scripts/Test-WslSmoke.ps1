[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [string] $Distribution
)

$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') {
    throw 'The WSL smoke test requires Windows and a WSL2 distribution.'
}

$projectDir = Split-Path -Parent $PSScriptRoot
& (Join-Path $projectDir 'gradlew.bat') -p $projectDir installDist
if ($LASTEXITCODE -ne 0) {
    throw "Installing WSL Monitor failed with exit code $LASTEXITCODE."
}

$launcher = Join-Path $projectDir 'build\install\wsl-monitor\bin\wsl-monitor.bat'
$testHome = Join-Path ([System.IO.Path]::GetTempPath()) "wsl-monitor-smoke-$([guid]::NewGuid().ToString('N'))"
$previousOptions = $env:WSL_MONITOR_OPTS
New-Item -ItemType Directory -Path $testHome | Out-Null

try {
    $env:WSL_MONITOR_OPTS = "$previousOptions -Duser.home=`"$testHome`""
    & $launcher $Distribution
    if ($LASTEXITCODE -ne 0) {
        throw "WSL Monitor failed with exit code $LASTEXITCODE."
    }

    $reportPath = Join-Path $testHome '.wsl-monitor'
    $report = Get-Content -LiteralPath $reportPath -Raw -Encoding UTF8
    $hasHeader = $report -match '\AWSL Update Check - \d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\r?\n'
    $hasCount = $report -match '(?m)^Upgradable packages: [0-9]+\r?$'
    if (-not ($hasHeader -and $hasCount)) {
        throw "Invalid update report at $reportPath`n$report"
    }

    Write-Output "WSL smoke test passed for '$Distribution'."
} finally {
    $env:WSL_MONITOR_OPTS = $previousOptions
    Remove-Item -LiteralPath $testHome -Recurse -Force
}
