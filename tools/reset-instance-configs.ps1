<#
.SYNOPSIS
  Deletes the Integrated NT Wiki client config (integratedntwiki-client.toml) from every PolyMC instance.

.DESCRIPTION
  Searches <InstancesDir>\*\.minecraft\config (and the older minecraft\config folder) for integratedntwiki-client.toml.
  With -IncludeBackups the integratedntwiki-client-*.toml.bak files next to it go too.
  Nothing is deleted unless -Force is given: without it the script only lists what it would delete (dry run).
  Close the game first; the mod re-creates the file with its defaults on the next start.

.EXAMPLE
  .\tools\reset-instance-configs.ps1                    # lists the files, deletes nothing
  .\tools\reset-instance-configs.ps1 -Force             # deletes them
  .\tools\reset-instance-configs.ps1 -Force -IncludeBackups
#>
[CmdletBinding()]
param(
    [string]$InstancesDir = (Join-Path $env:APPDATA 'PolyMC\instances'),
    [switch]$Force,
    [switch]$IncludeBackups
)
$ErrorActionPreference = 'Stop'
if (-not (Test-Path $InstancesDir)) { throw "Instances folder '$InstancesDir' does not exist" }

$patterns = @('integratedntwiki-client.toml')
if ($IncludeBackups) { $patterns += 'integratedntwiki-client-*.toml.bak' }

$files = foreach ($inst in Get-ChildItem $InstancesDir -Directory) {
    foreach ($mc in '.minecraft', 'minecraft') {
        $cfgDir = Join-Path $inst.FullName "$mc\config"
        if (Test-Path $cfgDir) {
            foreach ($p in $patterns) { Get-ChildItem $cfgDir -Filter $p -File -ErrorAction SilentlyContinue }
        }
    }
}
$files = @($files)
if ($files.Count -eq 0) { Write-Host 'No integratedntwiki-client.toml found.'; return }

foreach ($f in $files) {
    $instance = Split-Path (Split-Path (Split-Path $f.DirectoryName -Parent) -Parent) -Leaf
    if ($Force) { Remove-Item -LiteralPath $f.FullName; Write-Host "Deleted  [$instance] $($f.Name)" }
    else { Write-Host "Would delete  [$instance] $($f.FullName)" }
}
if ($Force) { Write-Host "$($files.Count) file(s) deleted." }
else { Write-Host "$($files.Count) file(s) found. Run again with -Force to delete them." }
