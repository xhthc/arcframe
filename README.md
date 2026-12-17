<p align="center"><img src="assets/logo.svg" width="144" height="144" alt="ArcFrame logo"></p>

# ArcFrame

**English** · [Русский](README.ru.md)

ArcFrame is an unofficial compatibility patch for Project Viewpoint’s OpenGL renderer in Project Zomboid. It targets the Intel Arc B580.

[Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) · [Download and SHA-256](https://github.com/xhthc/arcframe/releases/tag/v1.0.0-pz42.23.0-vp0.1.7.2) · [Changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md)

## Compatibility

**The current package is for Project Zomboid 42.23 only.** It targets **42.23.0** (`bda9fe80f6`). Later 42.23.x builds are not supported. Support for 42.22.2 has ended. For that version, use the [archived 42.22.2 release](https://github.com/xhthc/arcframe/releases/tag/v1.0.0).

Tested in-game on **Intel Arc B580** (Windows driver `32.0.101.9261`) with **Project Viewpoint 0.1.7.2** and **ZombieBuddy 2.3.4**. Intel Arc A750 is unverified. No FPS gain was measured.

**Steam launch options:** Both the standard launch and **Alternate Launch** reached Viewpoint’s 3D mode on the B580. In one standard-launch test, the first switch from isometric view to 3D took about 38 seconds, then the game resumed.

ArcFrame [checks the SHA-256 of Viewpoint.jar](mod/src/viewpoint_arc017/ArcCompatibility.java). It accepts the tested 0.1.7.2 file and the previously checked 0.1.7.1 file. A different file, even one with the same version number, leaves the patch inactive.

## What ArcFrame changes

- **[Shaders](mod/src/viewpoint_arc017/ShaderFix.java).** Renames the reserved GLSL identifier `sample` in `epipolar.glsl`, moves the Iris tessellation shaders to GLSL 400 core, and checks for out-of-range bone indices and non-finite vertex positions. The XeSS input shader guards depth and motion vectors against invalid values without changing your selected XeSS mode.
- **[GPU synchronization](mod/src/viewpoint_arc017/FrameStreamSync.java).** The FrameStream ring-size setting defaults to 256 MiB. GPU fences guard against reusing ring space that is still in use. [OpenGL memory barriers](mod/src/viewpoint_arc017/ArcBarriers.java) cover selected passes, including shadows, lamps, terrain, and post-processing.
- **[Pose cache](mod/src/viewpoint_arc017/BakedPoseCache.java).** Checks the layout of reused model slots and invalidates the `BakedPoses` cache entry if the layout changed.
- **Arc Safe.** An optional preset that turns off FrameBetween and FSR Frame Generation. XeSS Native AA stays available.

Open **Viewpoint → Settings → Advanced → Addons → ArcFrame** to adjust the fixes or export diagnostics. Older 1.0.0 downloads label the add-on **Intel Arc Fix & Diagnostics**. ArcFrame leaves Viewpoint’s indoor lighting in place; Light Fix and other add-ons are separate.

## Installation

Follow the [ZombieBuddy installation instructions](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853). Enable ZombieBuddy, [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528), then ArcFrame. Disable older Arc patches and Stream Fix. If you installed ArcFrame manually, move that copy out of `mods` before enabling the Workshop version. Restart the game and follow the ZombieBuddy approval prompts.

For a manual Windows install, download the full mod ZIP from the release above and run [the installer](scripts/install.ps1) from the repository root:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath "C:\Downloads\ArcFrame-42.23.0-vp0.1.7.2.zip"
```

Add `-WhatIf` to preview the destination or `-Sha256` with the ZIP hash from the release checksums to verify the download. The installer refuses to overwrite an existing local copy. Don’t enable a Steam Workshop copy at the same time. It does not configure ZombieBuddy; enable the mod and approve it in the game as usual.

## Repository layout

- [mod/](mod/) contains the Java patches, Viewpoint settings add-on, and Project Zomboid mod metadata.
- [assets/](assets/) contains the icon, cover, and Workshop preview.
- [scripts/](scripts/) builds both JARs and the full mod ZIP.
- [tests/](tests/) checks frame intervals, game versions and Viewpoint hashes.

The distributed folder and Mod ID remain Viewpoint_ArcB580_017 so existing profiles and dependencies still resolve.

## Build from source

Use JDK 25 and local copies of the three client JARs listed above. The release was built on Windows with Eclipse Temurin `25.0.5.1`. The build does not download, redistribute, or modify the dependencies. Run from PowerShell:

```powershell
powershell -NoProfile -File .\scripts\build.ps1 -GameJar "C:\path\to\projectzomboid.jar" `
  -ZombieBuddyJar "C:\path\to\ZombieBuddy.jar" `
  -ViewpointJar "C:\path\to\Viewpoint.jar"
```

The script builds two Java 21 JARs, runs both smoke tests and creates `build/ArcFrame-42.23.0-preview.zip`. Compare the extracted JARs with `SHA256SUMS.txt` in the release. ZIP timestamps can differ between builds. The game selects `42.23/`; `common/` contains only metadata and artwork.

## Reporting a problem

Include the game and Viewpoint versions, your GPU and driver, and the steps that reproduce the problem. Say if it only happens on the first switch to 3D. If available, attach a Viewpoint Profiler export and the `viewpoint-arc-report-*.txt` file from your `Zomboid` folder. The report includes p95/p99 intervals between completed world frames, the last render phase, and fence waits. These intervals are not GPU execution times. Remove usernames and private server addresses before sharing logs.

Independent community project. Not affiliated with Intel, The Indie Stone, Viewpoint, or ZombieBuddy. This source snapshot does not assign a new license or include game/Workshop binaries.
