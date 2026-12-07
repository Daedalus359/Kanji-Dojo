[CmdletBinding()]
param(
    [string]$InstallRoot = (Join-Path $HOME "kanji_dojo_fork"),
    [ValidateSet("17", "21")]
    [string]$JdkVersion = "17"
)

$ErrorActionPreference = "Stop"

if ([Environment]::OSVersion.Platform -ne [PlatformID]::Win32NT) {
    throw "This setup script is for Windows."
}
if (-not [Environment]::Is64BitOperatingSystem) {
    throw "A 64-bit Windows installation is required."
}

try {
    [Net.ServicePointManager]::SecurityProtocol =
        [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
} catch {
    Write-Warning "Could not explicitly enable TLS 1.2: $_"
}

$InstallRoot = [IO.Path]::GetFullPath($InstallRoot)
$destination = Join-Path $InstallRoot "Kanji-Dojo"

if (Test-Path -LiteralPath $destination) {
    if (-not (Test-Path -LiteralPath (Join-Path $destination "gradlew.bat"))) {
        throw "The destination exists but does not look like Kanji-Dojo: $destination"
    }
    Write-Host "Repository already present: $destination"
} else {
    $temporaryDirectory = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid().ToString())
    $archive = Join-Path $temporaryDirectory "kanji-dojo.zip"
    $extractDirectory = Join-Path $temporaryDirectory "extract"

    try {
        New-Item -ItemType Directory -Path $temporaryDirectory, $extractDirectory -Force | Out-Null
        $archiveUrl = "https://github.com/Daedalus359/Kanji-Dojo/archive/refs/heads/develop.zip"
        Write-Host "Downloading Kanji-Dojo (develop)..."
        Invoke-WebRequest -UseBasicParsing -Uri $archiveUrl -OutFile $archive
        Expand-Archive -LiteralPath $archive -DestinationPath $extractDirectory -Force

        $downloadedRepository = Join-Path $extractDirectory "Kanji-Dojo-develop"
        if (-not (Test-Path -LiteralPath (Join-Path $downloadedRepository "gradlew.bat"))) {
            throw "The downloaded archive did not contain the expected repository files."
        }

        New-Item -ItemType Directory -Path $InstallRoot -Force | Out-Null
        Move-Item -LiteralPath $downloadedRepository -Destination $destination
        Write-Host "Installed repository: $destination"
    } finally {
        Remove-Item -LiteralPath $temporaryDirectory -Recurse -Force -ErrorAction SilentlyContinue
    }
}

$javaMajorVersion = $null
$javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
if ($javaCommand) {
    $javaVersionOutput = (& $javaCommand.Source -version 2>&1 | Out-String)
    if ($javaVersionOutput -match 'version "(?:1\.)?(\d+)') {
        $javaMajorVersion = [int]$Matches[1]
    }
}

if ($null -ne $javaMajorVersion -and $javaMajorVersion -ge 17) {
    Write-Host "Java $javaMajorVersion found; it meets Gradle's Java 17+ requirement."
} else {
    $winget = Get-Command winget.exe -ErrorAction SilentlyContinue
    if ($winget) {
        $packageId = "EclipseAdoptium.Temurin.$JdkVersion.JDK"
        Write-Host "Installing Eclipse Temurin JDK $JdkVersion with WinGet..."
        & $winget.Source install --id $packageId --exact --accept-source-agreements --accept-package-agreements
        if ($LASTEXITCODE -ne 0) {
            throw "WinGet could not install JDK $JdkVersion. Install a 64-bit JDK 17 or 21, then rerun setup."
        }
        Write-Host "Close and reopen Windows Terminal so JAVA_HOME/PATH refreshes."
    } else {
        Write-Warning "Java 17+ and WinGet were not found. Install Temurin JDK $JdkVersion from https://adoptium.net/temurin/releases/?version=$JdkVersion, then reopen Windows Terminal."
    }
}

Write-Host ""
Write-Host "Setup complete. In a new Windows Terminal window, run:"
Write-Host "  cd `"$destination`""
Write-Host "  .\gradlew.bat desktopApp:run --stacktrace"
Write-Host "The first Gradle run downloads the Gradle distribution and project dependencies."