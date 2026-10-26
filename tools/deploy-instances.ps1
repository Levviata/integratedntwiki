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
  build first (gradle buildForge1710, gradle buildAll ...) or add -Build to let this script run `gradle buildAll` for the selected targets.

.EXAMPLE
  .\tools\deploy-instances.ps1                         # latest finished run on master
  .\tools\deploy-instances.ps1 -Branch fix/bugs-round-1
  .\tools\deploy-instances.ps1 -Only "NTM NEXT 26.2","ntm og 1.7.10"
  .\tools\deploy-instances.ps1 -DryRun                 # shows what would happen, changes nothing
  .\tools\deploy-instances.ps1 -Local -Only "ntm og 1.7.10"          # installs build\targets\forge-1.7.10\*.jar
  .\tools\deploy-instances.ps1 -Local -Build -Only "ntm og 1.7.10"   # builds it first (gradle buildAll -Ptargets=forge-1.7.10), then installs
#>
[CmdletBinding()]
param(
    [string]$Branch = 'master',
    [string]$Repo = 'Levviata/integratedntwiki',
    [string]$InstancesDir = (Join-Path $env:APPDATA 'PolyMC\instances'),
    [string[]]$Only = @(),
    [switch]$DryRun,
    [switch]$Local,
    [switch]$Build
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
        Write-Host "Building: gradle buildAll -Ptargets=$($ids -join ',')"
        Push-Location $repoRoot
        try { & gradle buildAll "-Ptargets=$($ids -join ',')"; if ($LASTEXITCODE -ne 0) { throw "The Gradle build failed (exit $LASTEXITCODE); nothing was installed." } }
        finally { Pop-Location }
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
