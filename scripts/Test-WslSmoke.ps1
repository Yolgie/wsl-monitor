[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [string] $Distribution,

    [ValidateNotNullOrEmpty()]
    [string] $ExpectedUpgradeDetail,

    [switch] $PassThru
)

$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') {
    throw 'The WSL smoke test requires Windows and a WSL2 distribution.'
}

$projectDir = Split-Path -Parent $PSScriptRoot
& (Join-Path $projectDir 'gradlew.bat') -p $projectDir installDist | Out-Host
if ($LASTEXITCODE -ne 0) {
    throw "Installing WSL Monitor failed with exit code $LASTEXITCODE."
}

$launcher = Join-Path $projectDir 'build\install\wsl-monitor\bin\wsl-monitor.bat'
$testHome = Join-Path ([System.IO.Path]::GetTempPath()) "wsl-monitor-smoke-$([guid]::NewGuid().ToString('N'))"
$previousOptions = $env:WSL_MONITOR_OPTS
New-Item -ItemType Directory -Path $testHome | Out-Null

try {
    $env:WSL_MONITOR_OPTS = "$previousOptions -Duser.home=`"$testHome`""
    & $launcher $Distribution | Out-Host
    if ($LASTEXITCODE -ne 0) {
        throw "WSL Monitor failed with exit code $LASTEXITCODE."
    }

    $reportPath = Join-Path $testHome '.wsl-monitor'
    $report = Get-Content -LiteralPath $reportPath -Raw -Encoding UTF8
    $hasHeader = $report -match '\AWSL Update Check - \d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\r?\n'
    $count = [regex]::Match($report, '(?m)^Upgradable packages: ([0-9]+)\r?$')
    if (-not ($hasHeader -and $count.Success)) {
        throw "Invalid update report at $reportPath`n$report"
    }

    if ($ExpectedUpgradeDetail) {
        $detail = [regex]::Escape($ExpectedUpgradeDetail)
        if ($count.Groups[1].Value -eq '0' -or $report -cnotmatch "(?m)^\u2022 $detail\r?$") {
            throw "Expected upgrade detail '$ExpectedUpgradeDetail' in the report at $reportPath`n$report"
        }
        Write-Host "Verified upgrade detail '$ExpectedUpgradeDetail'."
    }

    Write-Host "WSL smoke test passed for '$Distribution'."
    if ($PassThru) {
        return [int] $count.Groups[1].Value
    }
} finally {
    $env:WSL_MONITOR_OPTS = $previousOptions
    Remove-Item -LiteralPath $testHome -Recurse -Force
}
