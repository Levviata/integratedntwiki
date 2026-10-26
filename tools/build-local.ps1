<#
.SYNOPSIS
  Builds a port of the mod on this computer from any branch (no GitHub Actions needed) and can install the jar into its PolyMC instance.

.DESCRIPTION
  Steps: switch the repository to -Branch (refuses when you have uncommitted changes), fetch the submodules (java-cef and mcef), find the
  Java and Gradle versions the port needs (Gradle is downloaded once into %LOCALAPPDATA%\integratedntwiki-build), run the build, and copy
  the jar to the repository's "dist" folder. With -Install the old integratedntwiki*.jar of the instance is replaced by the new one.
  Java: set JAVA_HOME or have a matching JDK under ~\.jdks, Program Files\Java, \Eclipse Adoptium, \Microsoft or \Zulu
  (Java 25 for most ports, 21 for NeoForge 1.21.1, 17 for Forge 1.20.1). Get one from https://adoptium.net if missing.

.EXAMPLE
  .\tools\build-local.ps1 -Branch fix/startup-init                 # builds Forge 1.7.10 (the default port)
  .\tools\build-local.ps1 -Branch fix/startup-init -Install        # ...and puts it into the "ntm og 1.7.10" instance
  .\tools\build-local.ps1 -Port cleanroom-1.12.2 -Install
  .\tools\build-local.ps1 -Port neoforge-26.2 -Branch master
#>
[CmdletBinding()]
param(
    [string]$Branch = '',
    [ValidateSet('forge-1.7.10', 'cleanroom-1.12.2', 'neoforge-26.2', 'fabric-26.2', 'neoforge-26.1.2', 'fabric-26.1.2',
                 'neoforge-1.21.1', 'fabric-1.21.1', 'forge-1.20.1', 'fabric-1.20.1')]
    [string]$Port = 'forge-1.7.10',
    [switch]$Install,
    [string]$InstancesDir = (Join-Path $env:APPDATA 'PolyMC\instances'),
    [string]$InstanceName = ''
)
$ErrorActionPreference = 'Stop'
$env:GIT_TERMINAL_PROMPT = '0' # fail instead of silently waiting for a password
$Repo = Split-Path -Parent $PSScriptRoot

# port -> project folder ('.' = the repository root), Gradle version ('current' = newest), Java, instance display name (instance.cfg)
$Ports = @{
    'forge-1.7.10'     = @{ Dir = 'forge-1.7.10';     Gradle = '9.7.1';   Java = 25; Instance = 'ntm og 1.7.10' }
    'cleanroom-1.12.2' = @{ Dir = 'cleanroom-1.12.2'; Gradle = '9.8.1';   Java = 25; Instance = 'ntm ce 1.12.2 cleanroom' }
    'neoforge-26.2'    = @{ Dir = '.';                Gradle = '9.2.0';   Java = 25; Instance = 'NTM NEXT 26.2' }
    'fabric-26.2'      = @{ Dir = 'fabric-26.2';      Gradle = 'current'; Java = 25; Instance = 'ntm next 26.2 fabric' }
    'neoforge-26.1.2'  = @{ Dir = 'neoforge-26.1.2';  Gradle = '9.2.0';   Java = 25; Instance = 'ntm continuum 26.1.2 neoforge' }
    'fabric-26.1.2'    = @{ Dir = 'fabric-26.1.2';    Gradle = 'current'; Java = 25; Instance = 'ntm continuum 26.1.2 fabric' }
    'neoforge-1.21.1'  = @{ Dir = 'neoforge-1.21.1';  Gradle = '9.2.0';   Java = 21; Instance = 'ntm continuum 1.21.1 neoforge' }
    'fabric-1.21.1'    = @{ Dir = 'fabric-1.21.1';    Gradle = 'current'; Java = 25; Instance = 'ntm continuum 1.21.1 fabric' }
    'forge-1.20.1'     = @{ Dir = 'forge-1.20.1';     Gradle = 'current'; Java = 17; Instance = 'ntm continuum 1.20.1 forge' }
    'fabric-1.20.1'    = @{ Dir = 'fabric-1.20.1';    Gradle = 'current'; Java = 25; Instance = 'ntm continuum 1.20.1 fabric' }
}
$cfg = $Ports[$Port]
$project = if ($cfg.Dir -eq '.') { $Repo } else { Join-Path $Repo $cfg.Dir }

function Step($text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Git { & git -C $Repo @args; if ($LASTEXITCODE -ne 0) { throw "git $($args -join ' ') failed" } }

# ---- 1. branch + submodules
Step 'Branch and submodules'
Write-Host 'Checking for uncommitted changes ...'
if (& git -C $Repo status --porcelain --untracked-files=no --ignore-submodules=all) { # tracked files only: much faster than scanning every untracked file
    throw 'You have uncommitted changes in the repository: commit or stash them first.'
}
if ($Branch) {
    Write-Host "Fetching $Branch ..."
    Git fetch --progress origin $Branch
    Git switch -C $Branch "origin/$Branch"
}
Write-Host 'Fetching the submodules (java-cef is large: the first time can take several minutes, progress is shown) ...'
Git submodule update --init --recursive --progress
Write-Host ("Building {0} from {1}" -f $Port, (& git -C $Repo rev-parse --abbrev-ref HEAD))

# ---- 2. Java
Step "Java $($cfg.Java)"
function Find-Jdk($major) {
    $candidates = @()
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    foreach ($root in @((Join-Path $HOME '.jdks'), 'C:\Program Files\Java', 'C:\Program Files\Eclipse Adoptium',
                        'C:\Program Files\Microsoft', 'C:\Program Files\Zulu', 'C:\Program Files\Amazon Corretto')) {
        if (Test-Path $root) { $candidates += (Get-ChildItem $root -Directory | ForEach-Object FullName) }
    }
    foreach ($c in $candidates) {
        $java = Join-Path $c 'bin\java.exe'
        if (-not (Test-Path $java)) { continue }
        $v = (& $java -version 2>&1 | Select-Object -First 1) -replace '.*"(\d+)[^"]*".*', '$1'
        if ([int]$v -eq $major) { return $c }
    }
    return $null
}
$jdk = Find-Jdk $cfg.Java
if (-not $jdk) { throw "No JDK $($cfg.Java) found. Install one from https://adoptium.net (or set JAVA_HOME to it) and run again." }
$env:JAVA_HOME = $jdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $env:PATH
Write-Host "Using $jdk"

# ---- 3. Gradle
Step 'Gradle'
$gradleHome = Join-Path $env:LOCALAPPDATA 'integratedntwiki-build'
$wrapper = Join-Path $project 'gradlew.bat'
if ($cfg.Gradle -eq 'current' -and (Test-Path $wrapper) -and (Test-Path (Join-Path $project 'gradle\wrapper\gradle-wrapper.jar'))) {
    $gradle = $wrapper
} else {
    $version = $cfg.Gradle
    if ($version -eq 'current') { $version = (Invoke-RestMethod 'https://services.gradle.org/versions/current').version }
    $dist = Join-Path $gradleHome "gradle-$version"
    if (-not (Test-Path (Join-Path $dist 'bin\gradle.bat'))) {
        New-Item -ItemType Directory -Force $gradleHome | Out-Null
        $zip = Join-Path $gradleHome "gradle-$version-bin.zip"
        Write-Host "Downloading Gradle $version ..."
        Invoke-WebRequest "https://services.gradle.org/distributions/gradle-$version-bin.zip" -OutFile $zip
        Expand-Archive $zip -DestinationPath $gradleHome -Force
        Remove-Item $zip
    }
    $gradle = Join-Path $dist 'bin\gradle.bat'
}
Write-Host "Using $gradle"

# ---- 4. build
Step 'Build (the first time this downloads a lot: Minecraft, the mappings, the toolchains)'
Push-Location $project
try {
    & $gradle build --stacktrace
    if ($LASTEXITCODE -ne 0) { throw "The Gradle build failed (exit $LASTEXITCODE). The messages above say why." }
} finally { Pop-Location }

# ---- 5. collect the jar
$libs = Join-Path $project 'build\libs'
$jar = Get-ChildItem $libs -Filter '*.jar' | Where-Object { $_.Name -notmatch '-(dev|sources|javadoc|downgraded|predowngrade)\.jar$' } |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $jar) { throw "No jar found in $libs" }
$dist = Join-Path $Repo 'dist'
New-Item -ItemType Directory -Force $dist | Out-Null
$out = Join-Path $dist $jar.Name
Copy-Item $jar.FullName $out -Force
Write-Host "Jar: $out" -ForegroundColor Green

# ---- 6. optional install
if ($Install) {
    Step 'Install into the PolyMC instance'
    $name = if ($InstanceName) { $InstanceName } else { $cfg.Instance }
    $instance = Get-ChildItem $InstancesDir -Directory | Where-Object {
        $f = Join-Path $_.FullName 'instance.cfg'
        (Test-Path $f) -and ((Get-Content $f | Where-Object { $_ -match '^name=' } | Select-Object -First 1) -eq "name=$name")
    } | Select-Object -First 1
    if (-not $instance) { throw "No instance named '$name' in $InstancesDir (use -InstanceName)." }
    $mods = Join-Path $instance.FullName '.minecraft\mods'
    if (-not (Test-Path $mods)) { $mods = Join-Path $instance.FullName 'minecraft\mods' }
    New-Item -ItemType Directory -Force $mods | Out-Null
    Get-ChildItem $mods -Filter 'integratedntwiki*.jar' | Remove-Item -Force
    Copy-Item $out $mods
    Write-Host "Installed into $mods" -ForegroundColor Green
}
