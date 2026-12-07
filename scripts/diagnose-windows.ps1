[CmdletBinding()]
param(
    [string]$RepositoryPath = (Join-Path (Join-Path $HOME "kanji_dojo_fork") "Kanji-Dojo"),
    [string]$ReportPath = (Join-Path $PWD "kanji-dojo-windows-diagnostics.txt")
)

$ErrorActionPreference = "Continue"
$lines = New-Object 'System.Collections.Generic.List[string]'

function Add-ReportLine([string]$Text) {
    [void]$lines.Add($Text)
}

function Add-CommandResult([string]$Label, [string]$Command, [string[]]$Arguments = @()) {
    Add-ReportLine "--- $Label ---"
    $resolved = Get-Command $Command -ErrorAction SilentlyContinue
    if (-not $resolved) {
        Add-ReportLine "$Command is not available on PATH."
        return
    }

    Add-ReportLine "Executable: $($resolved.Source)"
    try {
        $output = & $resolved.Source @Arguments 2>&1 | Out-String
        Add-ReportLine ($output.TrimEnd())
        Add-ReportLine "Exit code: $LASTEXITCODE"
    } catch {
        Add-ReportLine "Failed: $_"
    }
}

Add-ReportLine "Kanji-Dojo Windows diagnostics"
Add-ReportLine "Generated: $(Get-Date -Format o)"
Add-ReportLine "Computer: $env:COMPUTERNAME"
Add-ReportLine "User: $env:USERNAME"
Add-ReportLine "PowerShell: $($PSVersionTable.PSVersion) ($($PSVersionTable.PSEdition))"
Add-ReportLine "OS version: $([Environment]::OSVersion.Version)"
Add-ReportLine "64-bit OS: $([Environment]::Is64BitOperatingSystem)"
Add-ReportLine "64-bit PowerShell process: $([Environment]::Is64BitProcess)"
Add-ReportLine "Current directory: $PWD"
Add-ReportLine "Repository path: $RepositoryPath"
Add-ReportLine "JAVA_HOME: $env:JAVA_HOME"
Add-ReportLine ""

Add-CommandResult -Label "Java version" -Command "java.exe" -Arguments @("-version")
Add-CommandResult -Label "WinGet version" -Command "winget.exe" -Arguments @("--version")
Add-CommandResult -Label "Git version" -Command "git.exe" -Arguments @("--version")

Add-ReportLine "--- Repository and Gradle wrapper ---"
$wrapper = Join-Path $RepositoryPath "gradlew.bat"
if (Test-Path -LiteralPath $wrapper) {
    Add-ReportLine "gradlew.bat found: $wrapper"
    Push-Location -LiteralPath $RepositoryPath
    try {
        $gradleOutput = & $wrapper --version --stacktrace 2>&1 | Out-String
        Add-ReportLine ($gradleOutput.TrimEnd())
        Add-ReportLine "Wrapper exit code: $LASTEXITCODE"
    } catch {
        Add-ReportLine "Wrapper failed: $_"
    } finally {
        Pop-Location
    }
} else {
    Add-ReportLine "gradlew.bat not found at expected path."
}

Add-ReportLine ""
Add-ReportLine "--- Basic HTTPS reachability ---"
foreach ($url in @(
    "https://github.com",
    "https://services.gradle.org",
    "https://repo.maven.apache.org"
)) {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri $url -Method Head -TimeoutSec 15
        Add-ReportLine "$url : HTTP $([int]$response.StatusCode)"
    } catch {
        Add-ReportLine "$url : FAILED - $($_.Exception.Message)"
    }
}

$fullReportPath = [IO.Path]::GetFullPath($ReportPath)
$reportDirectory = Split-Path -Parent $fullReportPath
if ($reportDirectory -and -not (Test-Path -LiteralPath $reportDirectory)) {
    New-Item -ItemType Directory -Path $reportDirectory -Force | Out-Null
}
$lines | Set-Content -LiteralPath $fullReportPath -Encoding UTF8

Write-Host "Diagnostics saved to: $fullReportPath"
Get-Content -LiteralPath $fullReportPath