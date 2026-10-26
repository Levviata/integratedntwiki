<#
.SYNOPSIS
  Installs the jars into their PolyMC instances: from the latest GitHub Actions "build" run, or (-Local) from your own Gradle build.

.DESCRIPTION
  Instances are found by the display name in their instance.cfg (name=...), not by folder name.
  For every artifact: the old integratedntwiki*.jar in the instance's mods folder is removed, then the new main jar is copied
  (the -dev / -sources / -javadoc / -downgraded / -predowngrade jars are never installed). When an artifact holds several jars the newest
  one (last write time) is installed, not the largest. With -Local a warning is printed when that jar was not built from the checked-out commit.
  Needs the GitHub CLI (https://cli.github.com) signed in once: gh auth login (not needed with -Local).

  -Local installs the jars the root Gradle build collected in build\targets\<id>\ (see BUILD.md) instead of downloading anything:
  build first (gradle buildForge1710, gradle buildAll ...) or add -Build to let this script run `gradle buildAll` for the selected targets
  (through the root build, which applies tools\targets.gradle). Gradle is looked for in: -Gradle, GRADLE_HOME_9_2_0, GRADLE_HOME, PATH,
  %GRADLE_USER_HOME% / ~\.gradle\wrapper\dists, and the usual install folders; a JDK 17+ is found the same way when JAVA_HOME is not set.
  Every target also names the Gradle version it needs in tools\targets.gradle (forge-1.7.10: 9.7.1 ...). -Build finds each one the same way and passes it
  on as GRADLE_HOME_<version>; a missing one stops the build with the exact fix, or with -InstallGradle is downloaded from services.gradle.org
  (checksum verified) into C:\gradle\gradle-<version> (or ~\.gradle\manual when C:\gradle does not exist).

.EXAMPLE
  .\tools\deploy-instances.ps1                         # latest finished run on master
  .\tools\deploy-instances.ps1 -Branch fix/bugs-round-1
  .\tools\deploy-instances.ps1 -Only "NTM NEXT 26.2","ntm og 1.7.10"
  .\tools\deploy-instances.ps1 -DryRun                 # shows what would happen, changes nothing
  .\tools\deploy-instances.ps1 -Local -Only "ntm og 1.7.10"          # installs build\targets\forge-1.7.10\*.jar
  .\tools\deploy-instances.ps1 -Local -Build -Only "ntm og 1.7.10"   # builds it first (gradle buildAll -Ptargets=forge-1.7.10), then installs
  .\tools\deploy-instances.ps1 -Local -Build -Gradle C:\tools\gradle-9.2.0\bin\gradle.bat   # when gradle is not on PATH and cannot be found
#>
[CmdletBinding()]
param(
    [string]$Branch = 'master',
    [string]$Repo = 'Levviata/integratedntwiki',
    [string]$InstancesDir = (Join-Path $env:APPDATA 'PolyMC\instances'),
    [string[]]$Only = @(),
    [switch]$DryRun,
    [switch]$Local,
    [switch]$Build,
    [string]$Gradle = '',
    [switch]$InstallGradle
)

# Artifact name (from .github/workflows/build.yml)  ->  instance display name (instance.cfg). Edit here if you rename an instance.
$Targets = [ordered]@{
    'neoforge-26.2-jar'   = 'NTM NEXT 26.2'
    'fabric-26.2-jar'     = 'ntm next 26.2 fabric'
    'neoforge-26.1.2-jar' = 'ntm continuum 26.1.2 neoforge'
    'fabric-26.1.2-jar'   = 'ntm continuum 26.1.2 fabric'
    'neoforge-1.21.1-jar' = 'ntm continuum 1.21.1 neoforge'
    'fabric-1.21.1-jar'   = 'ntm continuum 1.21.1 fabric'
    'forge-1.20.1-jar'    = 'ntm continuum 1.20.1 forge'
    'fabric-1.20.1-jar'   = 'ntm continuum 1.20.1 fabric'
    'cleanroom-1.12.2-jar' = 'ntm ce 1.12.2 cleanroom'
    'forge-1.7.10-jar'    = 'ntm og 1.7.10'
}
$NotInstalled = '-(dev|sources|javadoc|downgraded|predowngrade)\.jar$'

$ErrorActionPreference = 'Stop'
if ($Build -and -not $Local) { throw '-Build only makes sense with -Local' }
if (-not $Local -and -not (Get-Command gh -ErrorAction SilentlyContinue)) { throw 'The GitHub CLI (gh) is not installed: https://cli.github.com' }
if (-not (Test-Path $InstancesDir)) { throw "Instances folder not found: $InstancesDir (use -InstancesDir)" }

# ---- finding Gradle and a JDK for -Build (the root build needs Gradle 9.2.0, see tools/targets.gradle; any JDK 17+ can run it)
function Find-Gradle {
    param([string]$Explicit)
    $exe = if ($IsWindows -or $env:OS -eq 'Windows_NT') { 'gradle.bat' } else { 'gradle' }
    if ($Explicit) {
        if (Test-Path $Explicit -PathType Container) { $Explicit = Join-Path $Explicit "bin\$exe" }
        if (-not (Test-Path $Explicit)) { throw "-Gradle '$Explicit' does not exist" }
        return (Resolve-Path $Explicit).Path
    }
    foreach ($v in 'GRADLE_HOME_9_2_0', 'GRADLE_HOME') {
        $h = [Environment]::GetEnvironmentVariable($v)
        if ($h -and (Test-Path (Join-Path $h "bin\$exe"))) { return (Join-Path $h "bin\$exe") }
    }
    $cmd = Get-Command gradle -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $found = @(Get-GradleInstalls)
    if ($found.Count -eq 0) { return $null }
    # prefer the version the root build asks for, else the newest installed
    $want = $found | Where-Object { $_ -match 'gradle-9\.2\.0[\\/]' } | Select-Object -First 1
    if ($want) { return $want }
    $pick = $found | Sort-Object { if ($_ -match 'gradle-(\d+(\.\d+)*)') { [version]($Matches[1] -replace '^(\d+)$', '$1.0') } else { [version]'0.0' } } -Descending | Select-Object -First 1
    Write-Warning "Gradle 9.2.0 was not found; using $pick"
    return $pick
}

# Every installed Gradle launcher this script can see (bin\gradle.bat), whatever the version.
function Get-GradleInstalls {
    $exe = if ($IsWindows -or $env:OS -eq 'Windows_NT') { 'gradle.bat' } else { 'gradle' }
    $found = @()
    $userHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $HOME '.gradle' }
    $dists = Join-Path $userHome 'wrapper\dists'
    if (Test-Path $dists) {
        $found += Get-ChildItem $dists -Directory -Filter 'gradle-*-bin' -ErrorAction SilentlyContinue | ForEach-Object {
            Get-ChildItem $_.FullName -Directory | ForEach-Object { Get-ChildItem $_.FullName -Directory -Filter 'gradle-*' } |
                ForEach-Object { Join-Path $_.FullName "bin\$exe" } | Where-Object { Test-Path $_ }
        }
    }
    foreach ($root in 'C:\Gradle', (Join-Path $HOME '.gradle\manual'), 'C:\Program Files\Gradle', (Join-Path $HOME 'scoop\apps\gradle\current'),
                      'C:\ProgramData\chocolatey\lib\gradle\tools', '/opt/gradle', '/usr/local/gradle') {
        if (Test-Path $root) {
            $found += Get-ChildItem $root -Directory -ErrorAction SilentlyContinue | ForEach-Object { Join-Path $_.FullName "bin\$exe" } | Where-Object { Test-Path $_ }
            if (Test-Path (Join-Path $root "bin\$exe")) { $found += (Join-Path $root "bin\$exe") }
        }
    }
    foreach ($v in (Get-ChildItem env: -ErrorAction SilentlyContinue | Where-Object { $_.Name -like 'GRADLE_HOME*' })) {
        if ($v.Value -and (Test-Path (Join-Path $v.Value "bin\$exe"))) { $found += (Join-Path $v.Value "bin\$exe") }
    }
    $found | Select-Object -Unique
}

# The Gradle versions the selected targets need (numeric ones only; 'wrapper' and 'current' need nothing installed), read from tools\targets.gradle.
function Get-RequiredGradleVersions {
    param([string]$TargetsFile, [string[]]$Ids)
    $text = Get-Content $TargetsFile -Raw
    $versions = @()
    foreach ($id in $Ids) {
        if ($text -match "id:\s*'$([regex]::Escape($id))'[^\]]*?gradle:\s*'(\d+(\.\d+)+)'") { $versions += $Matches[1] }
    }
    $versions | Select-Object -Unique
}

# Download one Gradle distribution (official, checksum verified) next to the others. Returns the folder that holds bin\.
function Install-GradleVersion {
    param([string]$Version)
    $dest = if (Test-Path 'C:\Gradle') { 'C:\Gradle' } else { Join-Path $HOME '.gradle\manual' }
    $name = "gradle-$Version-bin.zip"
    $url = "https://services.gradle.org/distributions/$name"
    $zip = Join-Path ([IO.Path]::GetTempPath()) $name
    Write-Host "Downloading Gradle $Version from $url"
    $ProgressPreference = 'SilentlyContinue'
    Invoke-WebRequest $url -OutFile $zip -UseBasicParsing
    $want = ((Invoke-WebRequest "$url.sha256" -UseBasicParsing).Content | Out-String).Trim().Split()[0].ToLowerInvariant()
    $have = (Get-FileHash $zip -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($want -ne $have) { Remove-Item $zip -Force; throw "Checksum of $name does not match ($have, expected $want); nothing was installed." }
    New-Item $dest -ItemType Directory -Force | Out-Null
    Expand-Archive $zip -DestinationPath $dest -Force
    Remove-Item $zip -Force
    Write-Host "Installed Gradle $Version -> $(Join-Path $dest "gradle-$Version")"
    Join-Path $dest "gradle-$Version"
}

function Find-Jdk {
    # JAVA_HOME when it is a JDK 17+, else a JDK from the usual folders (newest first); $null when none
    function Major($dir) {
        $rel = Join-Path $dir 'release'
        $hasJava = (Test-Path (Join-Path $dir 'bin\java.exe')) -or (Test-Path (Join-Path $dir 'bin/java'))
        if (-not (Test-Path $rel) -or -not $hasJava) { return 0 }
        $l = Get-Content $rel | Where-Object { $_ -match '^JAVA_VERSION=' } | Select-Object -First 1
        if ($l -match '"?(\d+)(\.(\d+))?') { if ($Matches[1] -eq '1' -and $Matches[3]) { return [int]$Matches[3] } else { return [int]$Matches[1] } }
        return 0
    }
    if ($env:JAVA_HOME -and (Major $env:JAVA_HOME) -ge 17) { return $env:JAVA_HOME }
    $roots = @((Join-Path $HOME '.jdks'), (Join-Path $HOME '.gradle\jdks'), 'C:\Program Files\Java', 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Microsoft',
        'C:\Program Files\Zulu', 'C:\Program Files\Amazon Corretto', 'C:\Program Files\BellSoft', '/usr/lib/jvm')
    $jdks = foreach ($r in $roots) { if (Test-Path $r) { Get-ChildItem $r -Directory -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName } } }
    $jdks | Where-Object { (Major $_) -ge 17 } | Sort-Object { Major $_ } -Descending | Select-Object -First 1
}

# instance display name -> instance folder
$instances = @{}
foreach ($dir in Get-ChildItem $InstancesDir -Directory) {
    $cfg = Join-Path $dir.FullName 'instance.cfg'
    if (-not (Test-Path $cfg)) { continue }
    $line = Get-Content $cfg | Where-Object { $_ -match '^name=' } | Select-Object -First 1
    if ($line) { $instances[($line -replace '^name=', '').Trim().ToLowerInvariant()] = $dir.FullName }
}

$repoRoot = Split-Path -Parent $PSScriptRoot
$headShort = $null; $headBranch = $null
if ($Local -and (Get-Command git -ErrorAction SilentlyContinue)) {
    $headShort = (& git -C $repoRoot rev-parse --short HEAD 2>$null)
    $headBranch = (& git -C $repoRoot rev-parse --abbrev-ref HEAD 2>$null)
    if ($LASTEXITCODE -ne 0) { $headShort = $null }
}
$runId = 'local'
if ($Local) {
    if ($Build) {
        # artifact name 'forge-1.7.10-jar' -> target id 'forge-1.7.10'
        $ids = @($Targets.Keys | Where-Object { $Only.Count -eq 0 -or ($Only -contains $Targets[$_]) -or ($Only -contains $_) } | ForEach-Object { $_ -replace '-jar$', '' })
        if ($ids.Count -eq 0) { throw 'No target matches -Only' }
        $gradleCmd = Find-Gradle $Gradle
        if (-not $gradleCmd) {
            throw "Gradle was not found (not on PATH, no GRADLE_HOME, nothing in ~\.gradle\wrapper\dists). Pass it explicitly: -Gradle C:\path\to\gradle-9.2.0\bin\gradle.bat"
        }
        $jdk = Find-Jdk
        if (-not $jdk -and -not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) {
            throw 'No JDK found for Gradle: set JAVA_HOME to a JDK 17 or newer.'
        }
        Write-Host "Building: $gradleCmd buildAll -Ptargets=$($ids -join ',')  (root build -> tools\targets.gradle)"
        # the Gradle version every selected target needs (child builds use GRADLE_HOME_<version>, see tools\targets.gradle)
        $savedHomes = @{}
        $installs = @(Get-GradleInstalls)
        foreach ($v in @(Get-RequiredGradleVersions (Join-Path $repoRoot 'tools\targets.gradle') $ids)) {
            $envName = 'GRADLE_HOME_' + ($v -replace '\.', '_')
            $launcher = $installs | Where-Object { $_ -match ('gradle-' + [regex]::Escape($v) + '[\\/]') } | Select-Object -First 1
            if (-not $launcher -and [Environment]::GetEnvironmentVariable($envName)) { $launcher = Join-Path ([Environment]::GetEnvironmentVariable($envName)) 'bin\gradle.bat' }
            if (-not $launcher) {
                if (-not $InstallGradle) {
                    throw "Gradle $v is needed by $(@($ids | Where-Object { (Get-RequiredGradleVersions (Join-Path $repoRoot 'tools\targets.gradle') @($_)) -contains $v }) -join ', ') and is not installed. Re-run with -InstallGradle to download it into C:\gradle, or unpack gradle-$v-bin.zip (https://services.gradle.org/distributions/gradle-$v-bin.zip) there yourself."
                }
                $homeDir = Install-GradleVersion $v
            } else {
                $homeDir = Split-Path -Parent (Split-Path -Parent $launcher)
            }
            $savedHomes[$envName] = [Environment]::GetEnvironmentVariable($envName)
            [Environment]::SetEnvironmentVariable($envName, $homeDir)
            Write-Host "$envName = $homeDir"
        }
        $oldJavaHome = $env:JAVA_HOME
        if ($jdk) { $env:JAVA_HOME = $jdk; Write-Host "JAVA_HOME for Gradle: $jdk" }
        Push-Location $repoRoot
        try { & $gradleCmd buildAll "-Ptargets=$($ids -join ',')"; if ($LASTEXITCODE -ne 0) { throw "The Gradle build failed (exit $LASTEXITCODE); nothing was installed." } }
        finally { Pop-Location; $env:JAVA_HOME = $oldJavaHome; foreach ($k in $savedHomes.Keys) { [Environment]::SetEnvironmentVariable($k, $savedHomes[$k]) } }
    }
    Write-Host "Using the local build in $(Join-Path $repoRoot 'build\targets')"
} else {
    $runId = gh run list -R $Repo -b $Branch -w build --status completed -L 1 --json databaseId --jq '.[0].databaseId'
    if (-not $runId) { throw "No finished 'build' run found on branch '$Branch' of $Repo" }
    Write-Host "Using run $runId on '$Branch'  (https://github.com/$Repo/actions/runs/$runId)"
}

$tmp = Join-Path ([IO.Path]::GetTempPath()) "integratedntwiki-deploy-$runId"
if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
New-Item $tmp -ItemType Directory | Out-Null

$ok = 0; $skipped = @()
foreach ($artifact in $Targets.Keys) {
    $name = $Targets[$artifact]
    if ($Only.Count -gt 0 -and ($Only -notcontains $name) -and ($Only -notcontains $artifact)) { continue }

    $folder = $instances[$name.ToLowerInvariant()]
    if (-not $folder) { $skipped += "$artifact -> no instance named '$name'"; continue }
    # PolyMC keeps the game folder as .minecraft (older instances: minecraft)
    $game = @('.minecraft', 'minecraft') | ForEach-Object { Join-Path $folder $_ } | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $game) { $game = Join-Path $folder '.minecraft' }
    $mods = Join-Path $game 'mods'

    if ($Local) {
        $dest = Join-Path $repoRoot ('build\targets\' + ($artifact -replace '-jar$', ''))
        if (-not (Test-Path $dest)) { $skipped += "$artifact -> not built yet (no $dest; run gradle build$(($artifact -replace '-jar$','')) or use -Build)"; continue }
    } else {
        $dest = Join-Path $tmp $artifact
        gh run download $runId -R $Repo -n $artifact -D $dest 2>$null
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path $dest)) { $skipped += "$artifact -> not in this run (that job failed or was skipped)"; continue }
    }

    $jars = @(Get-ChildItem $dest -Filter *.jar -Recurse | Where-Object { $_.Name -notmatch $NotInstalled })
    if ($jars.Count -eq 0) { $skipped += "$artifact -> no installable jar in the artifact"; continue }
    # The newest build wins (last write time), never the largest: an older jar left in build\targets or an artifact must not be installed.
    $jars = @($jars | Sort-Object LastWriteTime, Name -Descending)
    $jar = $jars[0]
    if ($jars.Count -gt 1) { Write-Warning "$artifact has $($jars.Count) candidate jars, installing the newest: $($jar.Name) ($($jar.LastWriteTime))" }
    if ($Local -and $headShort -and $jar.Name -notmatch [regex]::Escape($headShort)) {
        Write-Warning "$($jar.Name) was not built from the checked-out commit $headShort (branch '$headBranch'): rebuild (-Build) to get the current code."
    }

    if ($DryRun) {
        Write-Host "[dry run] $name : remove integratedntwiki*.jar, copy $($jar.Name) -> $mods"
    } else {
        New-Item $mods -ItemType Directory -Force | Out-Null
        Get-ChildItem $mods -Filter 'integratedntwiki*.jar' -ErrorAction SilentlyContinue | Remove-Item -Force
        Copy-Item $jar.FullName (Join-Path $mods $jar.Name) -Force
        Write-Host "installed $($jar.Name) -> $name"
    }
    $ok++
}

Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
Write-Host ""
Write-Host "$ok instance(s) $(if ($DryRun) { 'would be updated' } else { 'updated' })."
foreach ($s in $skipped) { Write-Warning "skipped: $s" }
