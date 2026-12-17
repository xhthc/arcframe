[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$GameJar,
    [Parameter(Mandatory)][string]$ZombieBuddyJar,
    [Parameter(Mandatory)][string]$ViewpointJar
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
Run javac (@('--release','21','-encoding','UTF-8','-cp',$cp,'-d',$hookClasses) + $hookSources)
Run javac (@('--release','21','-encoding','UTF-8','-cp',$cp,'-d',$addonClasses) + $addonSources)
# Preserve the ZIP entry timestamps of the two JARs used in the B580 run.
Run jar @('--create','--file',$hookJar,'--date=2026-12-17T18:13:30Z','--manifest',(Join-Path $PSScriptRoot 'hooks.mf'),'-C',$hookClasses,'.')
Run jar @('--create','--file',$addonJar,'--date=2026-12-16T04:41:10Z','--manifest',(Join-Path $PSScriptRoot 'addon.mf'),'-C',$addonClasses,'.')
Run javac @('--release','21','-encoding','UTF-8','-cp',$hookJar,'-d',$testClasses,(Join-Path $root 'tests/FrameIntervalsSmoke.java'),(Join-Path $root 'tests/CompatibilitySmoke.java'))
Run java @('-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.FrameIntervalsSmoke')
Run java @('-cp',($testClasses + [IO.Path]::PathSeparator + $hookJar),'viewpoint_arc017.CompatibilitySmoke')

foreach ($path in @("$version/icon.png","$version/poster.png",'common/icon.png','common/poster.png',"$version/media/viewpoint/addons/intel-arc-fix/icon.png")) {
    $asset = if ($path.EndsWith('/poster.png')) { 'assets/poster.png' } else { 'assets/logo.png' }
    Copy-Item -LiteralPath (Join-Path $root $asset) -Destination (Join-Path $mod $path)
}
$zip = Join-Path $root 'build/ArcFrame-42.23.0-preview.zip'
Compress-Archive -LiteralPath $mod -DestinationPath $zip -Force
Get-FileHash -LiteralPath $zip
