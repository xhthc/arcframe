# Installs a release ZIP as a local client mod. Does not launch Project Zomboid.
[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)]
    [string]$ZipPath,

    [string]$ZomboidDir = (Join-Path $env:USERPROFILE 'Zomboid'),

    [ValidatePattern('\A[0-9A-Fa-f]{64}\z')]
    [string]$Sha256
)

$ErrorActionPreference = 'Stop'
$modId = 'Viewpoint_ArcB580_017'
$zip = Get-Item -LiteralPath $ZipPath
if ($zip.PSIsContainer -or $zip.Extension -ne '.zip') {
    throw 'Choose the ArcFrame release ZIP, not the standalone JAR or a source archive.'
}
if ($Sha256 -and (Get-FileHash -LiteralPath $zip.FullName -Algorithm SHA256).Hash -ne $Sha256) {
    throw 'ZIP checksum mismatch. Nothing was installed.'
}

$root = Get-Item -LiteralPath $ZomboidDir
if (-not $root.PSIsContainer -or $root.PSProvider.Name -ne 'FileSystem') {
    throw 'ZomboidDir must be an existing Zomboid data folder.'
}

$mods = Join-Path $root.FullName 'mods'
$target = Join-Path $mods $modId
$localWorkshop = Join-Path $root.FullName ('Workshop\' + $modId)
$localArcFrame = Join-Path $root.FullName 'Workshop\ArcFrame'
if ((Test-Path -LiteralPath $target) -or
    (Test-Path -LiteralPath $localWorkshop) -or
    (Test-Path -LiteralPath (Join-Path $localArcFrame ('Contents\mods\' + $modId)))) {
    throw "An ArcFrame copy already exists in this profile. Move it out of mods/Workshop before installing. Nothing was replaced."
}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($zip.FullName)
try {
    $paths = [Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
    $expandedBytes = 0L
    foreach ($entry in $archive.Entries) {
        $path = $entry.FullName.Replace('\', '/').TrimEnd('/')
        $parts = $path.Split('/')
        $badParts = @($parts | Where-Object {
                $_ -notmatch '\A[A-Za-z0-9_.-]+\z' -or
                $_.EndsWith('.') -or
                $_ -match '\A(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\.|\z)'
        })
        if ($parts[0] -cne $modId -or $badParts.Count -ne 0) {
            throw "Unexpected ZIP path: $($entry.FullName)"
        }
        if (-not $paths.Add($path)) { throw "Duplicate ZIP path: $path" }
        $expandedBytes += $entry.Length
        if ($expandedBytes -gt 32MB) { throw 'ZIP is larger than expected for ArcFrame.' }
    }
    foreach ($entryPath in @(
        "$modId/42.23/mod.info",
        "$modId/42.23/media/java/client/$modId.jar",
        "$modId/42.23/media/viewpoint/addons/intel-arc-fix/ArcFixAddon.jar"
    )) {
        $entry = $archive.Entries | Where-Object { $_.FullName.Replace('\', '/') -ceq $entryPath }
        if (-not $entry -or $entry.Length -eq 0) { throw "Not an ArcFrame release ZIP: missing $entryPath" }
    }
    if (-not $PSCmdlet.ShouldProcess($target, 'Install ArcFrame from release ZIP')) { return }

    if (-not (Test-Path -LiteralPath $mods -PathType Container)) {
        [IO.Directory]::CreateDirectory($mods) | Out-Null
    }
    $stage = Join-Path $mods ('.arcframe-install-' + [Guid]::NewGuid().ToString('N'))
    [IO.Directory]::CreateDirectory($stage) | Out-Null
    try {
        [IO.Compression.ZipFileExtensions]::ExtractToDirectory($archive, $stage)
        $stagedMod = Join-Path $stage $modId
        # Directory.Move refuses to overwrite an existing destination, including a concurrent install.
        [IO.Directory]::Move($stagedMod, $target)
    }
    finally {
        $resolvedStage = (Resolve-Path -LiteralPath $stage).Path
        if ([IO.Path]::GetDirectoryName($resolvedStage) -eq (Resolve-Path -LiteralPath $mods).Path -and
            [IO.Path]::GetFileName($resolvedStage) -match '\A\.arcframe-install-[a-f0-9]{32}\z') {
            Remove-Item -LiteralPath $resolvedStage -Recurse -Force
        }
    }
}
finally {
    $archive.Dispose()
}
Write-Output "Installed: $target"
Write-Output 'Enable ArcFrame in the game and use the normal ZombieBuddy approval prompt. Disable any Steam Workshop copy to avoid duplicate mod IDs.'
