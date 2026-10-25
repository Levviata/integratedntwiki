<#
.SYNOPSIS
  Removes the installed integratedntwiki*.jar builds from every PolyMC instance that deploy-instances.ps1 targets, and its temp downloads.

.DESCRIPTION
  Instances are found by the display name in their instance.cfg, like deploy-instances.ps1 (keep the two lists in step).
  Only integratedntwiki*.jar files in each instance's mods folder are deleted; nothing else is touched.

.EXAMPLE
  .\tools\clean-instances.ps1 -DryRun     # lists what would be deleted
  .\tools\clean-instances.ps1
  .\tools\clean-instances.ps1 -Only "ntm og 1.7.10"
#>
[CmdletBinding()]
param(
    [string]$InstancesDir = (Join-Path $env:APPDATA 'PolyMC\instances'),
    [string[]]$Only = @(),
    [switch]$DryRun
)

$Names = @(
    'NTM NEXT 26.2', 'ntm next 26.2 fabric', 'ntm continuum 26.1.2 neoforge', 'ntm continuum 26.1.2 fabric',
    'ntm continuum 1.21.1 neoforge', 'ntm continuum 1.21.1 fabric', 'ntm continuum 1.20.1 forge', 'ntm continuum 1.20.1 fabric',
    'ntm ce 1.12.2 cleanroom', 'ntm og 1.7.10'
)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path $InstancesDir)) { throw "Instances folder not found: $InstancesDir (use -InstancesDir)" }

$removed = 0
foreach ($dir in Get-ChildItem $InstancesDir -Directory) {
    $cfg = Join-Path $dir.FullName 'instance.cfg'
    if (-not (Test-Path $cfg)) { continue }
    $line = Get-Content $cfg | Where-Object { $_ -match '^name=' } | Select-Object -First 1
    if (-not $line) { continue }
    $name = ($line -replace '^name=', '').Trim()
    if ($Names -notcontains $name) { continue }
    if ($Only.Count -gt 0 -and $Only -notcontains $name) { continue }

    foreach ($game in '.minecraft', 'minecraft') {
        $mods = Join-Path (Join-Path $dir.FullName $game) 'mods'
        foreach ($jar in @(Get-ChildItem $mods -Filter 'integratedntwiki*.jar' -ErrorAction SilentlyContinue)) {
            if ($DryRun) { Write-Host "[dry run] $name : would delete $($jar.Name)" }
            else { Remove-Item $jar.FullName -Force; Write-Host "$name : deleted $($jar.Name)" }
            $removed++
        }
    }
}

if (-not $DryRun) {
    Get-ChildItem ([IO.Path]::GetTempPath()) -Directory -Filter 'integratedntwiki-deploy-*' -ErrorAction SilentlyContinue |
        Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
}
Write-Host "$removed jar(s) $(if ($DryRun) { 'would be deleted' } else { 'deleted' })."
