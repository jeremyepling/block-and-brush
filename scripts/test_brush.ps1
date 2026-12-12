#Requires -Version 7.0
[CmdletBinding()]
param(
    [switch]$Offline,
    [ValidateNotNullOrEmpty()][string]$SodiumJar
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
if ($env:MINECRAFT_PLAYTEST_INPUT -ne 'hidden' -or $env:JAVA_TOOL_OPTIONS -notmatch 'mouse\.jar=hidden') {
    throw 'Run through workspace/Invoke-MinecraftCheck.ps1 -Kind ScriptedClient with the hidden mouse guard.'
}

$checkout = Split-Path $PSScriptRoot -Parent
$id = [guid]::NewGuid().ToString('N')
$game = Join-Path $checkout ".tmp/brush-studio/$id"
$log = Join-Path $game 'brush-studio.log'
$result = Join-Path $game 'brush-studio.result'
Write-Host "Disposable save, screenshots and log in $game"
New-Item -ItemType Directory -Path $game | Out-Null
if ($SodiumJar) {
    $jar = Get-Item -LiteralPath $SodiumJar
    if ($jar.PSIsContainer -or $jar.Extension -ne '.jar') { throw "Expected a 26.1.2 NeoForge Sodium jar: $SodiumJar" }
    $mods = New-Item -ItemType Directory -Path (Join-Path $game 'mods')
    Copy-Item -LiteralPath $jar.FullName -Destination $mods.FullName
    Write-Host "Testing with $($jar.FullName)"
}
@('version:4790', 'pauseOnLostFocus:false', 'onboardAccessibility:false', 'tutorialStep:none',
  'autoJump:false', 'renderDistance:4', 'simulationDistance:5', 'guiScale:2') |
    Set-Content -LiteralPath (Join-Path $game 'options.txt')
$options = @('--console=plain', '-PskipPlaytestSync', "-PbrushPlaytest=$id", ':26.1.2-neoforge:runBrushStudio')
if ($Offline) { $options += '--offline' }
Push-Location -LiteralPath $checkout
try {
    & .\gradlew.bat @options *> $log
    $status = if (Test-Path -LiteralPath $result) { (Get-Content -LiteralPath $result -Raw).Trim() } else { 'Missing result' }
    if ($LASTEXITCODE -ne 0 -or $status -ne 'PASS') { throw "Brush Studio failed ($status). See $log" }
    if (!(Select-String -LiteralPath $log -SimpleMatch 'Minecraft playtest: mouse capture blocked, window hidden' -Quiet)) {
        throw "Missing hidden window guard confirmation in $log"
    }
    if ($SodiumJar) {
        # Match the NeoForge mod list, never the optional Sodium mixin warning.
        $loaded = Select-String -LiteralPath $log -Pattern '^\s*Sodium\s+\d\S*\s+\(sodium\)\s*$' | Select-Object -First 1
        if (!$loaded) { throw "NeoForge did not report a loaded Sodium version in $log" }
        Write-Host "Loaded $($loaded.Line.Trim()) from $($jar.Name)"
    }
    Write-Host "Brush Studio passed. See $game/screenshots"
} finally { Pop-Location }
