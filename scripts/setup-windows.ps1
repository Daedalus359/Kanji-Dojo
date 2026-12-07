[CmdletBinding()]
param(
    [string]$InstallRoot = (Join-Path $HOME "kanji_dojo_fork")
)

$ErrorActionPreference = "Stop"

if ([Environment]::OSVersion.Platform -ne [PlatformID]::Win32NT) {
    throw "This setup script is for Windows."
}
if (-not [Environment]::Is64BitOperatingSystem) {
    throw "A 64-bit Windows installation is required for the JDK used by this build."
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
    Write-Host "Java $javaMajorVersion found; Gradle requires Java 17 or newer."
} else {
    $winget = Get-Command winget.exe -ErrorAction SilentlyContinue
    if ($winget) {
        Write-Host "Installing Eclipse Temurin JDK 17 with WinGet..."
        & $winget.Source install --id EclipseAdoptium.Temurin.17.JDK --exact --accept-source-agreements --accept-package-agreements
        if ($LASTEXITCODE -ne 0) {
            throw "WinGet could not install JDK 17. Install a 64-bit JDK 17 or newer, then rerun this setup."
        }
        Write-Host "JDK installation finished. Close and reopen Windows Terminal so JAVA_HOME/PATH refreshes."
    } else {
        Write-Warning "Java 17+ was not found and WinGet is unavailable. Install a 64-bit JDK 17 or newer from https://adoptium.net/temurin/releases/?version=17, then reopen Windows Terminal."
    }
}

Write-Host ""
Write-Host "Setup complete. In a new Windows Terminal window, run:"
Write-Host "  cd `"$destination`""
Write-Host "  .\gradlew.bat desktopApp:run --stacktrace"
Write-Host "The first Gradle run downloads the required Gradle distribution and dependencies."
