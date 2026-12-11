# RBI Archive installer for Windows (PowerShell 5.1+).
#   irm https://edx-x11.github.io/Project-Files/install.ps1 | iex
# Installs the latest rbi.jar (checked against its SHA-256) and the rbi.cmd launcher into
# %LOCALAPPDATA%\RBI\bin and adds that folder to your user PATH. Set $env:RBI_INSTALL to use another folder.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$repo = 'Edx-X11/Project-Files'
$dest = if ($env:RBI_INSTALL) { $env:RBI_INSTALL } else { Join-Path $env:LOCALAPPDATA 'RBI\bin' }
$base = "https://github.com/$repo/releases/latest/download"

Write-Host 'RBINDUSTRIES  ·  installing RBI Archive into ' -ForegroundColor DarkYellow -NoNewline
Write-Host $dest
New-Item -ItemType Directory -Force -Path $dest | Out-Null
$tmp = Join-Path ([IO.Path]::GetTempPath()) ("rbi-" + [Guid]::NewGuid())
New-Item -ItemType Directory -Path $tmp | Out-Null
try {
    Invoke-WebRequest "$base/rbi.jar" -OutFile "$tmp\rbi.jar" -UseBasicParsing
    Invoke-WebRequest "$base/rbi.jar.sha256" -OutFile "$tmp\rbi.jar.sha256" -UseBasicParsing
    Invoke-WebRequest "$base/rbi.cmd" -OutFile "$tmp\rbi.cmd" -UseBasicParsing

    $expected = ((Get-Content "$tmp\rbi.jar.sha256" -Raw).Trim() -split '\s+')[0].ToLowerInvariant()
    $actual = (Get-FileHash "$tmp\rbi.jar" -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($expected -ne $actual) { throw 'Checksum mismatch: the download was damaged or changed. Nothing was installed.' }

    Move-Item -Force "$tmp\rbi.jar" (Join-Path $dest 'rbi.jar')
    Move-Item -Force "$tmp\rbi.cmd" (Join-Path $dest 'rbi.cmd')
} finally {
    Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue
}

$userPath = [Environment]::GetEnvironmentVariable('Path', 'User')
if (-not (($userPath -split ';') -contains $dest)) {
    [Environment]::SetEnvironmentVariable('Path', ($userPath.TrimEnd(';') + ';' + $dest).TrimStart(';'), 'User')
    Write-Host "Added $dest to your PATH. Open a new terminal, then run: rbi help"
} else {
    Write-Host 'Installed. Checksum OK. Run: rbi help'
}
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    Write-Host 'Next: install Java 21 or newer:  winget install EclipseAdoptium.Temurin.21.JDK'
}
