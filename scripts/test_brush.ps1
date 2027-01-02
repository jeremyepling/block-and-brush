#Requires -Version 7.0
[CmdletBinding()]
param(
    [switch]$Offline,
    [ValidateSet('1.21.1', '26.1.2', '26.3', '26.4.1')][string]$Target = '1.21.1',
    [ValidateSet('NeoForge','Fabric')][string]$Loader = 'NeoForge',
    [switch]$Ecosystem,
    [switch]$AirOnly,
    [switch]$CreativeAirOnly,
    [switch]$CreativeCameraOnly,
    [switch]$TravelOnly,
    [switch]$ControlsOnly,
    [switch]$BoxOnly,
    [switch]$ShapesOnly,
    [switch]$SketchbookOnly,
    [switch]$CameraOnly,
    [switch]$PaletteOnly,
    [switch]$PaletteShapesOnly,
    [switch]$WallSampleOnly,
    [switch]$PaletteBenchOnly,
    [switch]$SurfaceWalls,
    [switch]$SurfaceRecallOnly,
    [switch]$LogGrainOnly,
    [switch]$WeatherWalls,
    [Alias('WashOnly')][switch]$MaterialPreviewOnly,
    [Alias('Wash4K')][switch]$MaterialPreview4K,
    [switch]$Shaders,
    [string]$ModsDir = "$env:APPDATA/ModrinthApp/profiles/$Target $Loader/mods",
    [hashtable]$ModJars = @{},
    [ValidateNotNullOrEmpty()][string]$SodiumJar
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
if ($env:MINECRAFT_PLAYTEST_INPUT -ne 'hidden' -or $env:JAVA_TOOL_OPTIONS -notmatch 'mouse\.jar=hidden') {
    throw 'Run through workspace/Invoke-MinecraftCheck.ps1 -Kind ScriptedClient with the hidden mouse guard.'
}
if ([int]$AirOnly.IsPresent + [int]$CreativeAirOnly.IsPresent + [int]$CreativeCameraOnly.IsPresent + [int]$TravelOnly.IsPresent + [int]$ControlsOnly.IsPresent + [int]$BoxOnly.IsPresent + [int]$ShapesOnly.IsPresent + [int]$SketchbookOnly.IsPresent + [int]$CameraOnly.IsPresent + [int]$Ecosystem.IsPresent + [int]$MaterialPreviewOnly.IsPresent + [int]$PaletteOnly.IsPresent + [int]$PaletteShapesOnly.IsPresent + [int]$WallSampleOnly.IsPresent + [int]$PaletteBenchOnly.IsPresent + [int]$SurfaceWalls.IsPresent + [int]$SurfaceRecallOnly.IsPresent + [int]$LogGrainOnly.IsPresent + [int]$WeatherWalls.IsPresent -gt 1) {
    throw 'Choose only one of -AirOnly, -CreativeAirOnly, -CreativeCameraOnly, -TravelOnly, -ControlsOnly, -BoxOnly, -ShapesOnly, -SketchbookOnly, -CameraOnly, -PaletteOnly, -PaletteShapesOnly, -WallSampleOnly, -PaletteBenchOnly, -SurfaceWalls, -SurfaceRecallOnly, -LogGrainOnly, -WeatherWalls, -MaterialPreviewOnly or -Ecosystem.'
}
if ($Shaders -and $SodiumJar) { throw '-Shaders supplies its own Sodium jar.' }
if ($MaterialPreview4K -and !$MaterialPreviewOnly) { throw '-MaterialPreview4K requires -MaterialPreviewOnly.' }
if ($SodiumJar -and $Loader -ne 'NeoForge') { throw '-SodiumJar requires NeoForge.' }
if ($ModJars.Count -and !$Ecosystem -and !$LogGrainOnly) { throw '-ModJars requires -Ecosystem or -LogGrainOnly.' }
if ($LogGrainOnly -and @($ModJars.Keys | Where-Object { $_ -ne 'florafauna' }).Count) { throw '-LogGrainOnly accepts only a florafauna jar override.' }

$checkout = Split-Path $PSScriptRoot -Parent
$id = [guid]::NewGuid().ToString('N')
$game = Join-Path $checkout ".tmp/brush-studio/$id"
$log = Join-Path $game 'brush-studio.log'
$result = Join-Path $game 'brush-studio.result'
Write-Host "Disposable save, screenshots and log in $game"
New-Item -ItemType Directory -Path $game | Out-Null
if ($CreativeAirOnly) { New-Item -ItemType File -Path (Join-Path $game 'creative-air-only') | Out-Null }
if ($CreativeCameraOnly) { New-Item -ItemType File -Path (Join-Path $game 'creative-camera-only') | Out-Null }
if ($AirOnly) { New-Item -ItemType File -Path (Join-Path $game 'air-only') | Out-Null }
if ($ControlsOnly) { New-Item -ItemType File -Path (Join-Path $game 'controls-only') | Out-Null }
if ($CameraOnly) { New-Item -ItemType File -Path (Join-Path $game 'camera-only') | Out-Null }
if ($PaletteOnly) { New-Item -ItemType File -Path (Join-Path $game 'palette-only') | Out-Null }
if ($PaletteShapesOnly) { New-Item -ItemType File -Path (Join-Path $game 'palette-shapes-only') | Out-Null }
if ($WallSampleOnly) { New-Item -ItemType File -Path (Join-Path $game 'wall-sample-only') | Out-Null }
if ($PaletteBenchOnly) { New-Item -ItemType File -Path (Join-Path $game 'palette-bench-only') | Out-Null }
if ($SurfaceWalls) { New-Item -ItemType File -Path (Join-Path $game 'surface-walls') | Out-Null }
if ($SurfaceRecallOnly) { New-Item -ItemType File -Path (Join-Path $game 'surface-recall-only') | Out-Null }
if ($LogGrainOnly) { New-Item -ItemType File -Path (Join-Path $game 'log-grain-only') | Out-Null }
if ($WeatherWalls) { New-Item -ItemType File -Path (Join-Path $game 'weather-walls') | Out-Null }
if ($BoxOnly) { New-Item -ItemType File -Path (Join-Path $game 'box-only') | Out-Null }
if ($ShapesOnly) { New-Item -ItemType File -Path (Join-Path $game 'shapes-only') | Out-Null }
if ($SketchbookOnly) { New-Item -ItemType File -Path (Join-Path $game 'sketchbook-only') | Out-Null }
if ($MaterialPreviewOnly) { New-Item -ItemType File -Path (Join-Path $game 'material-preview-only') | Out-Null }
if ($MaterialPreview4K) { New-Item -ItemType File -Path (Join-Path $game 'material-preview-4k') | Out-Null }
if ($SodiumJar -or $Ecosystem -or $Shaders -or $LogGrainOnly) { $mods = New-Item -ItemType Directory -Path (Join-Path $game 'mods') }
if ($LogGrainOnly) {
    $jars = if ($ModJars.ContainsKey('florafauna')) {
        Get-Item -LiteralPath $ModJars['florafauna']
    } elseif (Test-Path -LiteralPath $ModsDir) {
        Get-ChildItem -LiteralPath $ModsDir -File -Filter "florafauna-$Target-$Loader-*.jar"
    }
    if (@($jars).Count -gt 1 -or ($jars -and ($jars.PSIsContainer -or $jars.Extension -ne '.jar'))) {
        throw 'Expected one FloraFauna jar. Check -ModsDir or pass -ModJars @{ florafauna = <path> }.'
    }
    if ($jars) {
        $copy = Copy-Item -LiteralPath $jars.FullName -Destination $mods.FullName -PassThru
        $hash = (Get-FileHash -LiteralPath $copy.FullName -Algorithm SHA512).Hash
        "$hash  $($copy.Name)" | Set-Content -LiteralPath (Join-Path $game 'mods.sha512')
        New-Item -ItemType File -Path (Join-Path $game 'log-grain-florafauna') | Out-Null
        Write-Host "Testing log grain with $($jars.FullName)"
    } else {
        Write-Host 'No local FloraFauna jar found. Testing log grain with vanilla stripped birch.'
    }
}
if ($Shaders) {
    $profileRoot = Split-Path -Parent $ModsDir
    $irisConfig = Join-Path $profileRoot 'config/iris.properties'
    $settings = Get-Content -LiteralPath $irisConfig
    $configuredPacks = @($settings -cmatch '^shaderPack=ComplementaryReimagined_r[0-9.]+\.zip$')
    if ($configuredPacks.Count -ne 1) {
        throw "Expected one configured Complementary Reimagined shader pack in $irisConfig"
    }
    $pack = $configuredPacks[0].Substring('shaderPack='.Length)
    $config = New-Item -ItemType Directory -Path (Join-Path $game 'config')
    $packs = New-Item -ItemType Directory -Path (Join-Path $game 'shaderpacks')
    # Enable only in this disposable client, even if shaders are off in the personal profile.
    @($settings -notmatch '^enableShaders=') + 'enableShaders=true' |
        Set-Content -LiteralPath (Join-Path $config.FullName 'iris.properties') -Encoding utf8NoBOM
    Copy-Item -LiteralPath (Join-Path $profileRoot "shaderpacks/$pack") -Destination $packs.FullName
    $platform = $Loader.ToLowerInvariant()
    foreach ($provider in 'iris', 'sodium') {
        $jars = @(Get-ChildItem -LiteralPath $ModsDir -File -Filter "$provider-$platform-*.jar")
        if ($jars.Count -ne 1) { throw "Expected one $Target $Loader $provider jar in $ModsDir" }
        Copy-Item -LiteralPath $jars[0].FullName -Destination $mods.FullName
        Write-Host "Testing with $($jars[0].FullName)"
    }
    Write-Host "Testing $pack with Iris and Sodium copied from $profileRoot"
}
if ($Ecosystem) {
    $patterns = [ordered]@{
        hammer = "hammer-$Target-$Loader-*.jar"
        frenchies = "frenchies-$Target-$Loader-*.jar"
        florafauna = "florafauna-$Target-$Loader-*.jar"
    }
    # Keep Wands mandatory for the original 26.1.2 fixture. Exercise it on other targets when supplied.
    $wands = "BuildingWands_*_${Loader}_$Target.jar"
    if ($Target -eq '26.1.2' -or $ModJars.ContainsKey('wands') -or
        ((Test-Path -LiteralPath $ModsDir) -and (Get-ChildItem -LiteralPath $ModsDir -File -Filter $wands))) {
        $patterns['wands'] = $wands
        $patterns['cloth-config'] = 'cloth-config-*.jar'
        New-Item -ItemType File -Path (Join-Path $game 'ecosystem-wands') | Out-Null
    }
    foreach ($key in $ModJars.Keys) {
        if (!$patterns.Contains($key)) { throw "Unknown companion override: $key" }
    }
    foreach ($key in $patterns.Keys) {
        $jars = if ($ModJars.ContainsKey($key)) {
            @(Get-Item -LiteralPath $ModJars[$key])
        } else {
            @(Get-ChildItem -LiteralPath $ModsDir -File -Filter $patterns[$key])
        }
        if ($jars.Count -ne 1 -or $jars.PSIsContainer -or $jars.Extension -ne '.jar') {
            throw "Expected one $Loader $key jar. Check $ModsDir or pass -ModJars @{ '$key' = <path> }."
        }
        $copy = Copy-Item -LiteralPath $jars.FullName -Destination $mods.FullName -PassThru
        $hash = (Get-FileHash -LiteralPath $copy.FullName -Algorithm SHA512).Hash
        "$hash  $($copy.Name)" | Add-Content -LiteralPath (Join-Path $game 'mods.sha512')
        Write-Host "Testing with $($jars.FullName)"
    }
}
if ($SodiumJar) {
    $jar = Get-Item -LiteralPath $SodiumJar
    if ($jar.PSIsContainer -or $jar.Extension -ne '.jar') { throw "Expected a $Target NeoForge Sodium jar: $SodiumJar" }
    Copy-Item -LiteralPath $jar.FullName -Destination $mods.FullName
    Write-Host "Testing with $($jar.FullName)"
}
# Options schema for the selected client, from Minecraft's version.json.
$optionsVersion = @{
    '1.21.1' = 3955
    '26.1.2' = 4790
    '26.3' = 5023
    '26.4.1' = 5141
}[$Target]
# Keep the preview edge against clear sky. The 26.x Fancy preset overrides individual video options.
$clientOptions = @("version:$optionsVersion", 'pauseOnLostFocus:false', 'onboardAccessibility:false', 'tutorialStep:none',
  'autoJump:false', 'renderDistance:4', 'simulationDistance:5', 'guiScale:2', 'renderClouds:"false"')
if ($Target -ne '1.21.1') { $clientOptions += 'graphicsPreset:"custom"' }
$clientOptions | Set-Content -LiteralPath (Join-Path $game 'options.txt')
$options = @('--console=plain', '-PskipPlaytestSync', "-PbrushPlaytest=$id", ":$Target-$($Loader.ToLowerInvariant()):runBrushStudio")
if ($TravelOnly) { $options += '-PbrushTravelOnly=true' }
if ($Ecosystem) { $options += '-PbrushEcosystem=true' }
if ($Offline) { $options += '--offline' }
Push-Location -LiteralPath $checkout
try {
    & .\gradlew.bat @options *> $log
    $status = if (Test-Path -LiteralPath $result) { (Get-Content -LiteralPath $result -Raw).Trim() } else { 'Missing result' }
    if ($LASTEXITCODE -ne 0 -or $status -ne 'PASS') { throw "Brush Studio failed ($status). See $log" }
    if (!(Select-String -LiteralPath $log -SimpleMatch 'Minecraft playtest: mouse capture blocked, window hidden' -Quiet)) {
        throw "Missing hidden window guard confirmation in $log"
    }
    if ((Select-String -LiteralPath $log -SimpleMatch 'Created window using SDL' -Quiet) -and
        !(Select-String -LiteralPath $log -SimpleMatch 'SDL mouse capture and warping blocked' -Quiet)) {
        throw "Missing SDL mouse guard confirmation in $log"
    }
    if ($CreativeAirOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Creative Air placement complete' -Quiet)) {
        throw "Missing Creative Air assertions in $log"
    }
    if ($CreativeCameraOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Creative camera complete' -Quiet)) {
        throw "Missing Creative camera assertions in $log"
    }
    if ($CreativeCameraOnly) {
        foreach ($frame in 'camera-clear', 'camera-grayscale', 'camera-restored') {
            if (!(Select-String -LiteralPath $log -SimpleMatch "Brush Studio OK: capture $frame" -Quiet) -or
                !(Test-Path -LiteralPath (Join-Path $game "screenshots/$frame.png") -PathType Leaf)) {
                throw "Missing verified $frame framebuffer in $game"
            }
        }
    }
    if ($AirOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Air placement complete' -Quiet)) {
        throw "Missing Air placement assertions in $log"
    }
    if ($Ecosystem -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: ecosystem complete' -Quiet)) {
        throw "Missing ecosystem assertions in $log"
    }
    if ($MaterialPreviewOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Mallet material preview complete' -Quiet)) {
        throw "Missing Mallet material preview assertions in $log"
    }
    if ($Shaders -and !(Select-String -LiteralPath $log -SimpleMatch "Using shaderpack: $pack" -Quiet)) {
        throw "Iris did not report loading $pack in $log"
    }
    if ($PaletteOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Palette Builder complete' -Quiet)) {
        throw "Missing Palette Builder assertions in $log"
    }
    if ($PaletteShapesOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Palette shapes complete' -Quiet)) {
        throw "Missing Palette shapes assertions in $log"
    }
    if ($WallSampleOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Wall sampling complete' -Quiet)) {
        throw "Missing wall sampling assertions in $log"
    }
    if ($PaletteBenchOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Palette Bench complete' -Quiet)) {
        throw "Missing Palette Bench assertions in $log"
    }
    if ($PaletteBenchOnly -and $Target -eq '26.3' -and $Loader -eq 'Fabric') {
        if (!(Select-String -LiteralPath $log -SimpleMatch "PaletteBench`tEND`t61`t0`t15677`t0`t0" -Quiet)) {
            throw "Expected all 15,677 Palette Bench rolls over 61 cases in $log"
        }
        $probePattern = 'PaletteAnchor\t(?<style>SUBTLE|NATURAL)\t(?<anchor>[^\t]+)\t[^\t]+\t(?<seed>\d+)\t\S+$'
        $probes = @(Select-String -LiteralPath $log -Pattern $probePattern)
        $groups = @($probes | Group-Object {
            $parts = $_.Matches[0].Groups
            "$($parts['style'].Value)`t$($parts['anchor'].Value)"
        })
        $incomplete = @($groups | Where-Object {
            $seeds = @($_.Group | ForEach-Object { [int]$_.Matches[0].Groups['seed'].Value } | Sort-Object -Unique)
            $_.Count -ne 257 -or $seeds.Count -ne 257 -or $seeds[0] -ne 0 -or $seeds[-1] -ne 256
        })
        if ($probes.Count -ne 7710 -or $groups.Count -ne 30 -or $incomplete.Count) {
            throw "Expected all 7,710 PaletteAnchor probes over 15 anchors and two styles in $log (found $($probes.Count) probes, $($groups.Count) groups and $($incomplete.Count) incomplete groups)"
        }
    }
    if ($SurfaceWalls -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Surface walls complete' -Quiet)) {
        throw "Missing Surface walls assertions in $log"
    }
    if ($SurfaceRecallOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Surface recall complete' -Quiet)) {
        throw "Missing Surface recall assertions in $log"
    }
    if ($LogGrainOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Log grain complete' -Quiet)) {
        throw "Missing log grain assertions in $log"
    }
    if (!(Select-String -LiteralPath $log -SimpleMatch 'Minecraft playtest: all sound muted' -Quiet)) {
        throw "Missing muted audio confirmation in $log"
    }
    if ($WeatherWalls -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Weather walls complete' -Quiet)) {
        throw "Missing Weather walls assertions in $log"
    }
    $full = !$CreativeAirOnly -and !$CreativeCameraOnly -and !$AirOnly -and !$PaletteOnly -and !$PaletteShapesOnly -and !$WallSampleOnly -and !$PaletteBenchOnly -and !$SurfaceWalls -and !$SurfaceRecallOnly -and !$LogGrainOnly -and !$WeatherWalls -and !$MaterialPreviewOnly -and !$Ecosystem -and !$TravelOnly -and !$ControlsOnly -and !$BoxOnly -and !$ShapesOnly -and !$SketchbookOnly -and !$CameraOnly
    if ($ShapesOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Mallet Rectangle and Cube complete' -Quiet)) {
        throw "Missing Mallet Rectangle and Cube assertions in $log"
    }
    if ($ShapesOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Mallet Extrude drag complete' -Quiet)) {
        throw "Missing Mallet Extrude drag assertions in $log"
    }
    if ($SketchbookOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Sketchbook scenario restored every block and Survival material' -Quiet)) {
        throw "Missing Sketchbook block and Survival material assertions in $log"
    }
    if ($SketchbookOnly -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Personal Library loaded and pasted Tower in a second world' -Quiet)) {
        throw "Missing Sketchbook Library cross-world assertions in $log"
    }
    if (($full -or $CameraOnly) -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Block & Brush camera complete' -Quiet)) {
        throw "Missing Block & Brush camera assertions in $log"
    }
    if (($full -or $BoxOnly) -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Block & Brush Box complete' -Quiet)) {
        throw "Missing Block & Brush Box assertions in $log"
    }
    if (($full -or $ControlsOnly) -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Block & Brush controls complete' -Quiet)) {
        throw "Missing Block & Brush controls assertions in $log"
    }
    if ($full -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: Block & Brush reach complete' -Quiet)) {
        throw "Missing Block & Brush reach assertions in $log"
    }
    if (($full -or $TravelOnly) -and !(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: dimension travel complete with both histories undone and all 64 wool restored' -Quiet)) {
        throw "Missing dimension transfer and refund assertions in $log"
    }
    if ($SodiumJar) {
        # Match the NeoForge mod list, never the optional Sodium mixin warning.
        $loaded = Select-String -LiteralPath $log -Pattern '^\s*Sodium\s+\d\S*\s+\(sodium\)\s*$' | Select-Object -First 1
        if (!$loaded) { throw "NeoForge did not report a loaded Sodium version in $log" }
        Write-Host "Loaded $($loaded.Line.Trim()) from $($jar.Name)"
    }
    $cases = @(Select-String -LiteralPath $log -SimpleMatch 'Brush Studio OK: ')
    $scenario = if ($CreativeAirOnly) { 'Creative Air' } elseif ($CreativeCameraOnly) { 'Creative camera' } elseif ($AirOnly) { 'air placement' } elseif ($PaletteOnly) { 'Palette Builder' } elseif ($PaletteShapesOnly) { 'Palette shapes' } elseif ($WallSampleOnly) { 'wall sampling' } elseif ($PaletteBenchOnly) { 'Palette Bench' } elseif ($SurfaceWalls) { 'Surface walls' } elseif ($SurfaceRecallOnly) { 'Surface recall' } elseif ($LogGrainOnly) { 'log grain' } elseif ($WeatherWalls) { 'Weather walls' } elseif ($MaterialPreviewOnly) { 'material preview' } elseif ($TravelOnly) { 'travel' } elseif ($ControlsOnly) { 'controls' } elseif ($CameraOnly) { 'camera' } elseif ($BoxOnly) { 'box' } elseif ($ShapesOnly) { 'Mallet Rectangle and Cube' } elseif ($SketchbookOnly) { 'sketchbook' } elseif ($Ecosystem) { 'ecosystem' } else { 'studio' }
    Write-Host "Brush Studio passed $scenario ($Target $Loader, $($cases.Count) checkpoints). See $log"
} finally { Pop-Location }
