<p align="center"><img src="assets/logo.svg" width="144" height="144" alt="ArcFrame logo"></p>

# ArcFrame

**English** · [Русский](README.ru.md)

ArcFrame is an unofficial compatibility patch for Project Viewpoint’s OpenGL renderer in Project Zomboid. It targets the Intel Arc B580.

[Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) · [GitHub releases](https://github.com/xhthc/arcframe/releases)

## Compatibility

| Project Zomboid | ArcFrame | Project Viewpoint |
| --- | --- | --- |
| 42.22.2 | [1.0.0](https://github.com/xhthc/arcframe/releases/tag/v1.0.0) | 0.1.7 is the original target. Hooks and shader patches were observed on 0.1.7.1. |
| 42.23.0 | [Experimental preview](https://github.com/xhthc/arcframe/releases/tag/v1.0.0-pz42.23-preview) | Requires the exact 0.1.7.1 Workshop JAR checked by the preview. |

The 42.23.0 preview passed offline Java checks with the dedicated-server files and ZombieBuddy. It hasn’t been tested in-game. The B580 reference setup used Windows driver `32.0.101.9261`. Other GPUs aren’t validated, and no FPS gain has been measured.

## What ArcFrame changes

- **[Shaders](mod/src/viewpoint_arc017/ShaderFix.java).** Renames the reserved GLSL identifier `sample` in `epipolar.glsl`, moves the Iris tessellation shaders to GLSL 400 core, and checks for out-of-range bone indices and non-finite vertex positions. The XeSS input shader guards depth and motion vectors against invalid values without changing your selected XeSS mode.
- **[GPU synchronization](mod/src/viewpoint_arc017/FrameStreamSync.java).** The FrameStream ring-size setting defaults to 256 MiB. GPU fences guard against reusing ring space that is still in use. [OpenGL memory barriers](mod/src/viewpoint_arc017/ArcBarriers.java) cover selected passes, including shadows, lamps, terrain, and post-processing.
- **[Pose cache](mod/src/viewpoint_arc017/BakedPoseCache.java).** Checks the layout of reused model slots and invalidates the `BakedPoses` cache entry if the layout changed.
- **Arc Safe.** An optional preset that turns off FrameBetween and FSR Frame Generation. XeSS Native AA stays available.

Open **Viewpoint → Settings → Advanced → Addons → ArcFrame** to adjust the fixes or export diagnostics. Older 1.0.0 downloads label the add-on **Intel Arc Fix & Diagnostics**. ArcFrame leaves Viewpoint’s indoor lighting in place; Light Fix and other add-ons are separate.

## Installation

Enable ArcFrame alongside Project Viewpoint and ZombieBuddy. The Workshop item includes both builds; the game selects one for its version. If you already installed ArcFrame manually, remove that copy before enabling the Workshop version. The Mod ID is `Viewpoint_ArcB580_017`.

For a manual Windows install, download the mod ZIP from [GitHub Releases](https://github.com/xhthc/arcframe/releases) and run [the installer](scripts/install.ps1) from the repository root:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath "C:\Downloads\ArcFrame-1.0.0.zip"
```

Add `-WhatIf` to preview the destination or `-Sha256` with the ZIP hash from the release checksums to verify the download. The installer refuses to overwrite an existing local copy. Don’t enable a Steam Workshop copy at the same time. It does not configure ZombieBuddy; enable the mod and approve it in the game as usual.

## Repository layout

- [mod/](mod/) contains the Java patches, Viewpoint settings add-on, and Project Zomboid mod metadata.
- [assets/](assets/) contains the icon, cover, and Workshop preview.
- [scripts/](scripts/) builds both JARs and the full mod ZIP.
- [tests/](tests/) contains the frame timing smoke test.

The distributed folder and Mod ID remain Viewpoint_ArcB580_017 so existing profiles and dependencies still resolve.

## Build from source

You need JDK 21 or newer and local copies of the game, ZombieBuddy, and Viewpoint JARs. The build does not download, redistribute, or modify any of them. Run from PowerShell:

```powershell
pwsh -File .\scripts\build.ps1 -GameJar "C:\path\to\projectzomboid.jar" `
  -ZombieBuddyJar "C:\path\to\ZombieBuddy.jar" `
  -ViewpointJar "C:\path\to\Viewpoint.jar"
```

The script builds two Java 21 JARs, runs the frame-window smoke test, and creates `build/ArcFrame-1.0.0.zip`. Test on a separate local profile first: extract the `Viewpoint_ArcB580_017` folder into that profile’s `mods` directory, enable it after Viewpoint, and use the normal ZombieBuddy approval flow. Do not load two copies of the same mod ID. For a Workshop card, use the [square preview](assets/workshop-preview.png).

## Reporting a problem

Include the game and Viewpoint versions, your GPU and driver, and the steps that reproduce the problem. Say if it only happens on the first switch to 3D. If available, attach a Viewpoint Profiler export and the `viewpoint-arc-report-*.txt` file from your `Zomboid` folder. The report includes p95/p99 intervals between completed world frames, the last render phase, and fence waits. These intervals are not GPU execution times. Remove usernames and private server addresses before sharing logs.

Independent community project. Not affiliated with Intel, The Indie Stone, Viewpoint, or ZombieBuddy. This source snapshot does not assign a new license or include game/Workshop binaries.
