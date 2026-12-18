<p align="center"><img src="assets/logo.svg" width="144" height="144" alt="ArcFrame logo"></p>

# ArcFrame

**English** · [Русский](README.ru.md)

ArcFrame is an unofficial Intel Arc compatibility patch for [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528), the 3D renderer for Project Zomboid. It fixes shader compilation errors and adds OpenGL synchronization.

[Stable release 1.1.0](https://github.com/xhthc/arcframe/releases/tag/v1.1.0-pz42.23.0-vp0.1.7.2) adds GPU diagnostics and [one-frame capture](#capture-a-frame) for testing on Intel Arc cards.

**Alchemist (A750/A770):** 1.1.0 includes no rendering fixes for these cards yet. Missing car bodies, walls, floors and ceilings remain open. We need clean 1.1.0 reports with other rendering patches disabled.

[Installation](#installation) · [Changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md) · [Roadmap](#roadmap) · [Report a bug](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml)

## Compatibility

Use **Project Zomboid 42.23.0** (`bda9fe80f6`), **Project Viewpoint 0.1.7.2** and **ZombieBuddy 2.3.4**. Later `42.23.x` builds are unsupported. The [42.22.2 release](https://github.com/xhthc/arcframe/releases/tag/v1.0.0) is archived.

ArcFrame [checks the SHA-256 of `Viewpoint.jar`](mod/src/viewpoint_arc017/ArcCompatibility.java). It accepts the tested `0.1.7.2` file and the previously checked `0.1.7.1` file. A different file, even one with the same version number, leaves the patch inactive. One-frame capture requires the checked `0.1.7.2` file.

| GPU | Status | What we know |
|---|---|---|
| B580 (Battlemage) | Tested in game | 3D worked in single-player and multiplayer on Windows driver `32.0.101.9261`. An earlier preview exported 2D and 3D reports, including G-buffer samples, unit 41, three cascade FBOs and vehicle buffer bindings. |
| B570 (Battlemage) | Untested | ArcFrame recognizes the model. We still need an in-game report. |
| A750 (Alchemist) | Awaiting a clean report | Players reported missing vehicle bodies, walls, floors and ceilings. The logs for drivers `9175` and `9261` also showed a local copy of ArcPatch. |
| A770 (Alchemist) | Awaiting a clean report | Players reported nearby surfaces disappearing with shadows on. We have no original log or frame capture yet. |
| Other Arc and integrated Xe | Model detection only | See the [list of recognized models](#gpu-and-patch-status). |

On the B580, both the standard Steam launch and **Alternate Launch** reached Viewpoint's 3D mode. In one standard-launch test the first switch from 2D to 3D took about 38 seconds, then the game resumed. With a warm shader cache, the same switch took about 1.2 seconds in a new process. We haven't measured an FPS gain.

> **Disable other rendering patches before starting the game.** Remove Viewpoint ArcPatch (`3822444851`), Arc A750 Stream Fix (`3851236258`) and ArsOpenGLFix (`3816745766`) from the active mod list.
>
> In B580 tests with Viewpoint `0.1.7.2`, the `CascadeLayer.copyTo` hook in ArcPatch `1.0.0` caused sun shadows to flicker on walls and floors. Stream Fix rotated 256 MiB buffers every few seconds and the process's committed memory grew. ArcFrame `1.1.0` warns when it finds these classes. It doesn't disable any patch.

## Installation

1. Install [ZombieBuddy](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853) and [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528).
2. Install [ArcFrame-1.1.0-42.23.0.zip](https://github.com/xhthc/arcframe/releases/download/v1.1.0-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.0-42.23.0.zip) or use the [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) copy when available. Enable only one copy. The ZIP includes both JARs, settings and mod metadata. The separate JARs are for verification.
3. Enable **ZombieBuddy → Project Viewpoint → ArcFrame** in that order. Restart the game and review the ZombieBuddy and Viewpoint prompts. Viewpoint may show `Amber` because the add-on calls the companion Java patch.

For a manual install, close the game and move any older local `Viewpoint_ArcB580_017` folder out of `%USERPROFILE%\Zomboid\mods`. Extract the ZIP into that `mods` folder or run [scripts/install.ps1](scripts/install.ps1) from the repository root:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath "C:\Downloads\ArcFrame-1.1.0-42.23.0.zip"
```

Use `-WhatIf` to preview the destination or `-Sha256 <hash>` with the ZIP hash from `SHA256SUMS.txt`. The installer won't overwrite an existing local copy. The folder and mod ID stay `Viewpoint_ArcB580_017` for existing profiles and saves.

## Diagnostics in 1.1.0

Open **Viewpoint → Settings → Advanced → Addons → ArcFrame**. **Diagnostics → Build SHA** shows `1.1.0` and the first 12 digits of the loaded patch JAR's SHA-256.

### Capture a frame

1. When the problem is visible, keep the camera still and leave rendering unpaused.
2. Click **Diagnostics → Capture & export report** once. You can leave debug logging and full GPU telemetry off.
3. Wait for `saved` in **Report**. Open the named `viewpoint-arc-report-*.txt` file in `%USERPROFILE%\Zomboid`.

In 3D, ArcFrame samples the next world frame. `complete` means the requested measurements were collected. A complete report can still show a rendering error. For `partial`, see **Capture Completeness** for all recorded reasons. In 2D you get a basic report.

For walls and floors, the TXT summarizes depth and albedo at up to nine points after `SurfacePass.gbuffer`. It records the first nonzero binding on unit 41 (`uFloorPages`) separately for walls and floors, plus the depth attachments of three shadow framebuffers.

For vehicles, the report shows how many models passed each selection step. ArcFrame checks up to 16 indirect commands across up to eight runs on the CPU. It records SSBO 8/9, `GL_DRAW_INDIRECT_BUFFER` and vertex binding 6 before the expected draw. These checks can't tell which pixels the GPU ultimately displayed.

Manual capture reads GL error flags and can briefly stall the frame. Use the CPU intervals **before** capture for timing comparisons. The capture hooks add no diagnostic GL calls to ordinary frames. ArcFrame checks cascade framebuffers when Viewpoint creates or resizes them.

### Report a rendering problem

Use the [bug report form](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml). Include the TXT, GPU and driver, game and mod versions, single-player or multiplayer, and a cropped screenshot from the same angle. Remove personal information before posting.

- For a missing vehicle body, say whether the wheels and glass are visible.
- For missing walls or floors, if the game is stable, capture the same scene with **Shader Options → Sun shadows** on and off. Leave **General → Shadows** unchanged. A single report is useful if you can't get both.
- If export fails, include the **Report** message, the time you clicked and the matching `[ArcFrame][Report]` lines from `DebugLog.txt`.

**If the PC froze, restarted or lost video output, don't repeat the test.** Send only what you already have.

### GPU and patch status

Every tab shows **Patch status** and **Other patches**. A `WARNING` in **Other patches** means ArcFrame found a known class on the classpath. It can't tell whether that patch ran. You can turn off the four-second 3D entry notification in **General**.

| Status | Meaning |
|---|---|
| `ACTIVE · OK` | ArcFrame recognized the Arc family, verified the FrameStream layout and observed a hook. |
| `WAITING 3D` | The patch is waiting for 3D or a check named in the status line. |
| `BYPASSED` | The `intelOnly` filter applies or FrameStream sync is off. |
| `INACTIVE` | The status line names the failed check or disabled setting. |

The **GPU** tab shows the OpenGL renderer, Arc family, driver and known conflicts. **Enable full GPU telemetry** defaults to off. On Windows it shows dedicated VRAM, busiest-engine load and sampled peaks for the adapter and the game. `N/A` means the reading is unavailable. Export uses cached readings.

<details>
<summary>Recognized Intel Arc models</summary>

| Line | Recognized model names |
|---|---|
| Arc A desktop | A310, A310 LP, A380, A580, A750, A770 (8 and 16 GB) |
| Arc A mobile | A350M, A370M, A530M, A550M, A570M, A730M, A770M |
| Arc A Edge and Automotive | A310E, A350E, A370E, A380E, A580E, A750E, A760A |
| Arc Pro A | A30M, A40, A50, A60, A60M |
| Arc B desktop | B570, B580 |
| Arc Pro B | B50, B60, B65, B65 Super, B70 |
| Integrated Arc | 130T, 140T (Xe-LPG+); 130V, 140V (Xe2); B370, B390 (Xe3) |

If the driver reports only `Intel Arc Graphics`, the status stays yellow: `ACTIVE · Arc (series unknown)`.

</details>

## What ArcFrame changes

- [ShaderFix](mod/src/viewpoint_arc017/ShaderFix.java) renames the reserved `sample` identifier in `epipolar.glsl`, updates Iris tessellation to GLSL 400 core and guards against invalid bone indices and non-finite vertex, depth and motion values. Your XeSS mode stays unchanged.
- [FrameStreamSync](mod/src/viewpoint_arc017/FrameStreamSync.java) uses a 256 MiB ring buffer by default and tracks three GPU fences. [ArcBarriers](mod/src/viewpoint_arc017/ArcBarriers.java) adds memory barriers to specific rendering passes.
- [BakedPoseCache](mod/src/viewpoint_arc017/BakedPoseCache.java) invalidates stale pose data when a reused model slot changes layout.
- **Arc Safe** disables FrameBetween and FSR Frame Generation after a restart. XeSS Native AA remains available. ArcFrame keeps Viewpoint's indoor lighting. Light Fix is a separate add-on.

## Roadmap

On B580, we still need to check active sun shadows (`sunStrength > 0.02`, `frameSun=true`) and the panel after a multiplayer Lua reset.

For `1.1.x`, the first step is to collect A750 and A770 captures without other rendering patches. For missing vehicle bodies on A750, we'll check the draw commands and buffer bindings. For walls and floors on either card, we'll compare the texture arrays, G-buffer and shadow cascades with sun shadows on and off. We haven't selected a workaround.

For `1.2.0`, profile FrameStream uploads and barriers on B580/B570, compare cold and warm 3D startup, and measure `Default` and `Vivid` pass times and VRAM use before changing performance settings.

**Out of scope:** porting ArcPatch's shadow cadence or texture remapping, rotating buffers as Stream Fix does, rewriting the renderer for Vulkan or Zink, and changing driver files.

## Build from source

Use JDK 25 (release builds use Eclipse Temurin `25.0.5.1` targeting Java 21) and your own client JARs. The repository doesn't include or download the game, Viewpoint or ZombieBuddy binaries.

```powershell
powershell -NoProfile -File .\scripts\build.ps1 `
  -GameJar "C:\path\to\projectzomboid.jar" `
  -ZombieBuddyJar "C:\path\to\ZombieBuddy.jar" `
  -ViewpointJar "C:\path\to\Viewpoint.jar"
```

The script builds both JARs from [mod/](mod/), runs the [offline Java tests](tests/README.md) and writes `build/ArcFrame-1.1.0-42.23.0.zip`. Run `lua tests/SettingsSyncSmoke.lua` separately with Lua 5.1.

ArcFrame is a community project. It has no affiliation with Intel, The Indie Stone, Project Viewpoint or ZombieBuddy.
