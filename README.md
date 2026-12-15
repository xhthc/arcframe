<p align="center"><img src="assets/logo.svg" width="144" height="144" alt="ArcFrame logo"></p>

# ArcFrame

> [!WARNING]
> **Experimental: ArcFrame has not been tested in-game on Project Zomboid 42.23.0.** Offline Java checks passed using the dedicated-server distribution. Client rendering and gameplay are not verified. For 42.22.2, use the [stable release](https://github.com/xhthc/arcframe/releases/tag/v1.0.0).

ArcFrame is an unofficial Intel Arc B580 compatibility patch for Project Viewpoint on Project Zomboid Build 42.22.2. It adjusts selected OpenGL sync points, fixes specific GLSL issues, and records frame timing. It does not replace Viewpoint or add an upscaler.

| | Status |
| --- | --- |
| ArcFrame branch | 42.23 compatibility preview; stable release is 1.0.0 |
| Game | 42.22.2 baseline; 42.23.0 tested in Java offline, live client pending |
| Viewpoint | Existing 42.22 behavior; exact Workshop 0.1.7.1 JAR required on 42.23.0 |
| Tested GPU | Intel Arc B580, Windows driver `32.0.101.9261` |
| Other GPUs or game builds | Not validated |

### 42.23 preview

The offline tests use 42.23.0 dedicated-server Java files (revision bda9fe80f6), the installed Viewpoint 0.1.7.1 JAR, and real ZombieBuddy weaving. All 56 hook sites loaded in the offline check. The graphical client, gameplay, and Intel Arc rendering were not tested on 42.23.0. Later game builds and a different Viewpoint JAR on 42.23 are left inactive rather than assumed compatible. The 1.0.0 release has not changed.

## What changes

- GLSL fixes for the epipolar shader, tessellation, and select skinning inputs.
- Intel Arc-specific GL barriers and a FrameStream wrap fence.
- An optional Arc Safe preset that disables FrameBetween and FSR Frame Generation without changing XeSS Native AA.
- Frame interval and wait diagnostics in **Viewpoint → Settings → Advanced → Addons → ArcFrame**.

Older 1.0.0 downloads show “Intel Arc Fix & Diagnostics” in the add-on menu. This is not a measured FPS boost. A long first switch into 3D and slow frames after the renderer has warmed up are separate problems. Use the same scene and settings when comparing runs. ArcFrame leaves stock Viewpoint indoor lighting in place. EFZ, Light Fix, and other add-ons are not bundled.

## Repository layout

- [mod/](mod/) contains the Java patches, Viewpoint settings add-on, and Project Zomboid mod metadata.
- [assets/](assets/) contains the icon, cover, and Workshop preview.
- [scripts/](scripts/) builds both JARs and the full mod ZIP.
- [tests/](tests/) contains the frame timing smoke test.

The distributed folder and Mod ID remain Viewpoint_ArcB580_017 so existing profiles and dependencies still resolve.

## Build from source

You need JDK 25 and local copies of the game, ZombieBuddy, and Viewpoint JARs. The build does not download, redistribute, or modify any of them. Run from PowerShell:

```powershell
pwsh -File .\scripts\build.ps1 -GameJar "C:\path\to\projectzomboid.jar" `
  -ZombieBuddyJar "C:\path\to\ZombieBuddy.jar" `
  -ViewpointJar "C:\path\to\Viewpoint.jar"
```

The script builds two Java 21 JARs, runs the frame-window and compatibility smoke tests, and creates `build/ArcFrame-42.23.0-preview.zip`. Test on a separate local profile first: extract the `Viewpoint_ArcB580_017` folder into that profile’s `mods` directory, enable it after Viewpoint, and use the normal ZombieBuddy approval flow. Do not load two copies of the same mod ID. For a Workshop card, use the [square preview](assets/workshop-preview.png).

## Reporting a problem

Include the game and Viewpoint versions, the GPU driver, the exact scene or action, and whether it happens on the first or every run. If it is a stutter, include the Viewpoint Profiler export and the Arc diagnostics report if available. Remove usernames, private server addresses, and other unrelated data from logs.

Independent community project. Not affiliated with Intel, The Indie Stone, Viewpoint, or ZombieBuddy. This source snapshot does not assign a new license or include game/Workshop binaries.
