#Requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Destination,
    [ValidateSet('1.21.1', '26.1.2', '26.3', '26.4', '26.4.1')][string]$Target = '26.3',
    [ValidateSet('neoforge', 'fabric')][string]$Loader = 'fabric',
    [switch]$AllFirstParty,
    [string]$SourceArchive
)

$ErrorActionPreference = 'Stop'
$checkout = Split-Path $PSScriptRoot -Parent
$resolver = $null
for ($directory = Get-Item -LiteralPath $checkout; $directory; $directory = $directory.Parent) {
    $candidate = Join-Path $directory.FullName 'workspace/Resolve-FieldDay.ps1'
    if (Test-Path -LiteralPath $candidate -PathType Leaf) {
        $resolver = $candidate
        break
    }
}
if (!$resolver) { throw 'Install minecraft-workspace to prepare a Field Day save.' }
$mods = @('builders_workshop')
if ($AllFirstParty) { $mods += 'florafauna', 'frenchies', 'hammer' }
if ($SourceArchive -and [IO.Path]::GetExtension($SourceArchive) -ne '.zip') {
    throw 'Pass a Field Day baseline archive to -SourceArchive.'
}
$world = & $resolver -Target $Target -Loader $Loader -Mods $mods -SourceWorld $SourceArchive -Destination $Destination
if (!$world) { throw "Build a Field Day baseline for $Target $Loader with $($mods -join ', ')." }
$world
