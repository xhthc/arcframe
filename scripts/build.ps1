[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$GameJar,
    [Parameter(Mandatory)][string]$ZombieBuddyJar,
    [Parameter(Mandatory)][string]$ViewpointJar,
    [string[]]$LookPackDirs = @()
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$src = Join-Path $root 'mod'
$deps = @($GameJar, $ZombieBuddyJar, $ViewpointJar) | ForEach-Object {
    if (-not (Test-Path -LiteralPath $_ -PathType Leaf)) { throw "Missing dependency: $_" }
    (Resolve-Path -LiteralPath $_).Path
}
$cp = $deps -join [IO.Path]::PathSeparator
$work = Join-Path $root ('build/work-' + [guid]::NewGuid().ToString('N'))
$hookClasses = Join-Path $work 'hooks'
$addonClasses = Join-Path $work 'addon'
$testClasses = Join-Path $work 'test'
$mod = Join-Path $work 'package/Viewpoint_ArcB580_017'
New-Item -ItemType Directory -Force -Path $hookClasses, $addonClasses, $testClasses, $mod | Out-Null
$version = '42.23'
Copy-Item -LiteralPath (Join-Path $src $version),(Join-Path $src 'common') -Destination $mod -Recurse
$hookDir = Join-Path $mod "$version/media/java/client"
$addonDir = Join-Path $mod "$version/media/viewpoint/addons/intel-arc-fix"
New-Item -ItemType Directory -Force -Path $hookDir | Out-Null
$hookJar = Join-Path $hookDir 'Viewpoint_ArcB580_017.jar'
$addonJar = Join-Path $addonDir 'ArcFixAddon.jar'

function Run([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable exited $LASTEXITCODE" }
}

$hookSources = @(Get-ChildItem (Join-Path $src 'src') -Filter '*.java' -File -Recurse | Sort-Object FullName | ForEach-Object FullName)
$addonSources = @(Get-ChildItem (Join-Path $src 'src_addon') -Filter '*.java' -File -Recurse | Sort-Object FullName | ForEach-Object FullName)
if ((Select-String -LiteralPath $addonSources -Pattern '@(viewpoint\.api\.lua\.)?LuaExport\b' -Quiet) -and
    (Get-Content -LiteralPath (Join-Path $addonDir 'addon.properties')) -cnotcontains 'permissions=lua') {
    throw 'Lua exports require permissions=lua in addon.properties.'
}
Run javac (@('--release','21','-encoding','UTF-8','-cp',$cp,'-d',$hookClasses) + $hookSources)
Run javac (@('--release','21','-encoding','UTF-8','-cp',($deps[2] + [IO.Path]::PathSeparator + $hookClasses),'-d',$addonClasses) + $addonSources)
# Preserve the ZIP entry timestamps of the two JARs used in the B580 run.
Run jar @('--create','--file',$hookJar,'--date=2026-12-17T18:13:30Z','--manifest',(Join-Path $PSScriptRoot 'hooks.mf'),'-C',$hookClasses,'.')
Run jar @('--create','--file',$addonJar,'--date=2026-12-16T04:41:10Z','--manifest',(Join-Path $PSScriptRoot 'addon.mf'),'-C',$addonClasses,'.')
$panelCp = @($hookJar, $addonJar, $deps[2]) -join [IO.Path]::PathSeparator
$testSources = @(Get-ChildItem (Join-Path $root 'tests') -Filter '*Smoke.java' -File | Sort-Object FullName | ForEach-Object FullName)
$abiCp = @($testClasses,$hookJar,$addonJar,$cp) -join [IO.Path]::PathSeparator
Run javac (@('--release','21','-encoding','UTF-8','-cp',$abiCp,'-d',$testClasses) + $testSources)
Run java @("-Duser.home=$work",'-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.FrameIntervalsSmoke')
Run java @("-Duser.home=$work",'-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.FrameStreamFallbackSmoke')
Run java @('-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.CompatibilitySmoke')
Run java @("-Duser.home=$work",'-cp',(@($testClasses,$hookJar,$deps[0]) -join [IO.Path]::PathSeparator),'viewpoint_arc017.GpuDiagnosticsSmoke')
Run java @("-Duser.home=$work",'-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.PatchStatusSmoke')
$panelHome = New-Item -ItemType Directory -Path (Join-Path $work 'panel-home')
# A host without SettingsPage.button needs a declared toggle. Current HostPage auto-publishes
# every declared key, so keep this compatibility schema outside the 0.1.7.2 package.
$schema = Join-Path $addonDir 'settings.properties'
$legacy = Join-Path (New-Item -ItemType Directory -Force -Path (Join-Path $root 'build/legacy')) 'settings.properties'
[IO.File]::WriteAllText($legacy, [IO.File]::ReadAllText($schema) + @'

dumpReport.type=toggle
dumpReport.label=Queue a new viewpoint-arc-report-*.txt (toggle ON to dump)
dumpReport.default=false
dumpReport.apply=live
dumpReport.lua=true
'@)
Run java @("-Duser.home=$($panelHome.FullName)",'-cp',($testClasses + [IO.Path]::PathSeparator + $panelCp),'viewpoint_arc017.PanelSmoke',$schema,$legacy)
Run java @('-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.StatusToastSmoke')
$fixtures = Join-Path $work 'fixtures'
Run javac (@('--release','21','-encoding','UTF-8','-d',$fixtures) + @(Get-ChildItem (Join-Path $root 'tests/fixtures') -Filter '*.java' -File | ForEach-Object FullName))
$poses = Join-Path $work 'poses'
Run javac (@('--release','21','-encoding','UTF-8','-cp',$hookJar,'-d',$poses) + @(Get-ChildItem (Join-Path $root 'tests/poses') -Filter '*.java' -File | ForEach-Object FullName))
Run java @("-Duser.home=$work",'-cp',(@($poses,$fixtures,$hookJar,$deps[2]) -join [IO.Path]::PathSeparator),'viewpoint_arc017.BakedPoseCacheSmoke')
Run java @("-Duser.home=$work",'-cp',(@($testClasses,$hookJar,$fixtures) -join [IO.Path]::PathSeparator),'viewpoint_arc017.LoadOrderSmoke',$fixtures,$deps[2])
# LampShadows declares JOML fields supplied by the game JAR.
Run java @("-Duser.home=$work",'-cp',(@($testClasses,$hookJar,$deps[2],$deps[0]) -join [IO.Path]::PathSeparator),'viewpoint_arc017.ViewpointProfilerBridgeSmoke')
$reportCp = @($fixtures, $testClasses, $hookJar, $work) -join [IO.Path]::PathSeparator
Run java @("-Duser.home=$work",'-cp',$reportCp,'viewpoint_arc017.ReportSmoke','Viewpoint not on classpath')
Run java @("-Duser.home=$work",'-cp',($reportCp + [IO.Path]::PathSeparator + $deps[2]),'viewpoint_arc017.ReportSmoke')
$capture = Join-Path $work 'capture'
Run javac (@('--release','21','-encoding','UTF-8','-cp',(@($fixtures,$hookJar) -join [IO.Path]::PathSeparator),'-d',$capture) + @(Get-ChildItem (Join-Path $root 'tests/capture') -Filter '*.java' -File | ForEach-Object FullName))
Run java @("-Duser.home=$capture",'-cp',(@($capture,$fixtures,$hookJar,$deps[2]) -join [IO.Path]::PathSeparator),'viewpoint_arc017.OneFrameCaptureSmoke')
$abiJar = Join-Path $work 'abi-test.jar'
Run jar @('--create','--file',$abiJar,'--manifest',(Join-Path $root 'tests/abi.mf'),'-C',$testClasses,'.')
Run java @("-Duser.home=$work","-javaagent:$abiJar",'-cp',(@($testClasses,$hookJar,$cp) -join [IO.Path]::PathSeparator),'viewpoint_arc017.HookAbiSmoke',$addonJar)
Run java @("-Duser.home=$work",'-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.AlchemistIndirectSmoke',$capture)
$alchemist = Join-Path $work 'alchemist'
# Load Viewpoint's real FrameStream and LiveSettings before the capture doubles.
$alchemistCp = @($alchemist,$fixtures,$testClasses,$hookJar,$deps[1],$deps[2],$capture) -join [IO.Path]::PathSeparator
Run javac (@('--release','21','-encoding','UTF-8','-cp',$alchemistCp,'-d',$alchemist) + @(Get-ChildItem (Join-Path $root 'tests/alchemist') -Filter '*.java' -File | ForEach-Object FullName))
$vehicle = @("-javaagent:$abiJar",'-cp',$alchemistCp,'viewpoint_arc017.VehicleShaderFixSmoke')
Run java (@("-Duser.home=$work/vehicle") + $vehicle)
Run java (@("-Duser.home=$work/vehicle-saved") + $vehicle + 'saved')
$look = @("-javaagent:$abiJar",'-cp',$alchemistCp,'viewpoint_arc017.LookShaderFixSmoke')
Run java (@("-Duser.home=$work/look-default") + $look)
Run java (@("-Duser.home=$work/look-on") + $look + 'on' + $LookPackDirs)
if ($LookPackDirs) {
    # Explicit offline hardware check. Keep recording GL doubles off this classpath.
    $glCp = @($testClasses,$deps[2],$deps[0]) -join [IO.Path]::PathSeparator
    Run javac @('--release','21','-encoding','UTF-8','-cp',$glCp,'-d',$testClasses,(Join-Path $root 'tests/gl/LookPixels.java'))
    Run java @('--enable-native-access=ALL-UNNAMED',"-Duser.home=$work/look-on","-Djava.io.tmpdir=$work",'-cp',$glCp,
        'viewpoint_arc017.LookPixels',"$work/look-on/rewritten.glsl")
}
Run java (@("-Duser.home=$work/vehicle-off",'-Darcframe.alchemistVehicleShader=off') + $vehicle + 'off')
foreach ($mode in 'early_z','full') {
    Run java (@("-Duser.home=$work/vehicle-$mode",'-Darcframe.forceAlchemist=true',"-Darcframe.alchemistVehicleShader=$mode") + $vehicle + $mode)
}
$smoke = @("-Duser.home=$alchemist","-javaagent:$abiJar",'-cp',$alchemistCp,'viewpoint_arc017.AlchemistFrameStreamSmoke')
Run java $smoke
Run java ($smoke + 'faults')
Run java (@('-Darcframe.forceAlchemist=true','-Darcframe.alchemistSlotMiB=1','-Darcframe.alchemistIndirect=dedicated_bo') + $smoke + 'oom')
Run java (@('-Darcframe.forceAlchemist=true','-Darcframe.alchemistPingPong=false','-Darcframe.alchemistGlassWater=false','-Darcframe.alchemistIndirect=stock') + $smoke + 'off')
# The vehicle probe uses the recording world and the pinned ModelBatches implementation.
Run java @("-Duser.home=$work/capture-direct",'-Darcframe.forceAlchemist=true','-Darcframe.alchemistIndirect=direct',
    "-javaagent:$abiJar",'-cp',($capture + [IO.Path]::PathSeparator + $alchemistCp),'viewpoint_arc017.AlchemistFrameStreamSmoke','capture')

foreach ($path in @("$version/icon.png","$version/poster.png",'common/icon.png','common/poster.png',"$version/media/viewpoint/addons/intel-arc-fix/icon.png")) {
    $asset = if ($path.EndsWith('/poster.png')) { 'assets/poster.png' } else { 'assets/logo.png' }
    Copy-Item -LiteralPath (Join-Path $root $asset) -Destination (Join-Path $mod $path)
}
$zip = Join-Path $root 'build/ArcFrame-1.1.7-42.23.0.zip'
# Use fixed entry times for the outer ZIP as well as the two JARs.
Run jar @('--create','--file',$zip,'--no-manifest','--date=2026-12-23T00:00:00Z','-C',(Split-Path $mod),'Viewpoint_ArcB580_017')
Get-FileHash -LiteralPath $zip
