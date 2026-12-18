<div align="center">

<img src="assets/logo.svg" width="136" height="136" alt="ArcFrame logo">

# ArcFrame

ArcFrame is an unofficial Intel Arc compatibility patch with frame diagnostics for [Project Viewpoint 0.1.7.2](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) on Project Zomboid 42.23.0.

**English** · [Русский](README.ru.md)

[Release 1.1.1](https://github.com/xhthc/arcframe/releases/tag/v1.1.1-pz42.23.0-vp0.1.7.2) · [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) · [Download ZIP](https://github.com/xhthc/arcframe/releases/download/v1.1.1-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.1-42.23.0.zip) · [What It Fixes](#what-arcframe-fixes-and-improves) · [Installation](#installation) · [Diagnostics](#diagnostics) · [Alchemist Notes](docs/ALCHEMIST_INVESTIGATION.md) · [Roadmap](#roadmap) · [Changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md) · [Report a bug](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml)

</div>

> [!WARNING]
> **Intel Arc A750 / A770 (Alchemist): no rendering fixes in 1.1.1.**
> The whole PC can freeze about 10 seconds into 3D, near the first `FrameStream` ring wrap on A750.
> Walls, floors and ceilings can disappear with `igxehpgicd64.dll`. Car bodies remain unverified.
> **If your PC froze, needed a hard reboot or lost video output, do not repeat the test.**
>
> [Alchemist investigation: ruled-out causes and active hypotheses](docs/ALCHEMIST_INVESTIGATION.md).

## Compatibility and GPU status

**Client only.** Use **Project Zomboid 42.23.0** (Build ID `bda9fe80f6`), **Project Viewpoint 0.1.7.2** and **ZombieBuddy 2.3.4**. ArcFrame checks the exact SHA-256 of `Viewpoint.jar`. Later game builds are unsupported. For 42.22.2, use [archived v1.0.0](https://github.com/xhthc/arcframe/releases/tag/v1.0.0).

| GPU | Status | In-game results |
|---|---|---|
| B580 (Battlemage) | **Verified in-game (1.1.1)** | Stable 3D in single-player and multiplayer on Windows driver `32.0.101.9261`. Both Steam launch options worked: Play Project Zomboid and Alternate Launch. We checked walls, shadows and vehicles across 6 live 3D captures: 2,223 frames, 6/6 wraps, `glFinish=0/0`. |
| B570 (Battlemage) | Recognized, untested | We still need an in-game report. |
| A750 (Alchemist) | Open issues (1.1.1 untested) | In 1.1.0 tests without other rendering patches, the PC froze near the first wrap. Most G-buffer samples were empty with `igxehpgicd64.dll`. No clean capture with a car in view. |
| A770 (Alchemist) | Open issues (1.1.1 untested) | Players report missing surfaces and full-PC freezes after 10–15 seconds. No clean 1.1.x capture yet. |
| Other Arc and Xe iGPUs | Detection only | [Recognized models](#gpu-models) |

On B580, the first switch from 2D to 3D can pause while the shader cache builds. One test took 38 seconds cold and 1.2 seconds with a warm cache.

> [!CAUTION]
> Disable Viewpoint ArcPatch (`3822444851`), Arc A750 Stream Fix (`3851236258`) and ArsOpenGLFix (`3816745766`).
> ArcPatch caused flickering shadows on B580. Stream Fix increased memory use.
> ArcFrame flags conflicts but leaves the other mods enabled.

## What ArcFrame fixes and improves

- **Shader errors, stretched models and flashes.** ArcFrame fixes compilation errors in `epipolar.glsl` and Iris tessellation shaders (`#version 330` with or without `compatibility`). It rejects invalid bone indices and NaN/Inf vertex coordinates. It also filters bad depth and motion values in `upscale_inputs.frag` to prevent flashes.
- **Memory use.** Three GPU fences tell Viewpoint when it can reuse the `FrameStream` ring (256 MiB by default). Reusing the buffer avoids allocating gigabytes of replacements.
- **OpenGL on Intel Arc.** Memory barriers keep shadows, lighting, clouds, world baking, post-processing and compute passes from reading unfinished GPU work. A failure disables only the affected barrier group (`DEGRADED`) or FrameStream sync (`INACTIVE`). 3D keeps running.
- **Right-click crashes and startup.** ArcFrame prevents a crash when you right-click an object with an unnamed sprite. It respects `-cachedir` and retries the SHA-256 check if Viewpoint loads later. Unknown JARs leave it inactive. On NVIDIA and AMD, it skips GL barriers by default (`BYPASSED (GL)`).
- **Arc Safe.** Under **Viewpoint → Settings → Advanced → Addons → ArcFrame → General**, turn on **Arc Safe** and restart to disable FrameBetween and FSR Frame Generation. XeSS Native AA remains available.
- **In-game diagnostics.** The Addons panel shows live status, conflicting patches, **Build SHA** and optional Windows GPU load and VRAM readings. You can export one frame to TXT. Capture adds no diagnostic GL calls to ordinary frames.

### What's new in 1.1.1

Iris tessellation shaders now compile with either GLSL 330 header. Your settings survive a multiplayer Lua reset.<br>
If GPU synchronization fails, 3D stays on. Reports identify the failed group and save readings from the captured frame.<br>
[Release 1.1.1](https://github.com/xhthc/arcframe/releases/tag/v1.1.1-pz42.23.0-vp0.1.7.2) · [Full changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md)

## Installation

1. Subscribe to [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) and [ZombieBuddy](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853). **Follow ZombieBuddy's installation instructions. Subscribing alone is not enough.**
2. Subscribe to ArcFrame on [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) or install [ArcFrame-1.1.1-42.23.0.zip](https://github.com/xhthc/arcframe/releases/download/v1.1.1-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.1-42.23.0.zip). **Enable only one copy.** Remove any manual copy before using Workshop.
3. Enable **ZombieBuddy → Project Viewpoint → ArcFrame** in that order. Restart the game, then review and accept the ZombieBuddy and Viewpoint prompts. Viewpoint may show `Amber` because the add-on calls the companion Java patch.

<details>
<summary>Manual installation &amp; PowerShell installer</summary>

Close the game. In your Zomboid user directory, move the old `Viewpoint_ArcB580_017` folder out of `mods`. The folder name and Mod ID stay the same for existing profiles and saves. Extract the release ZIP into `mods`. Both JARs are included.

Alternatively, put the ZIP in the repository root and run [scripts/install.ps1](scripts/install.ps1) there:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath .\ArcFrame-1.1.1-42.23.0.zip
```

Add `-WhatIf` to preview the destination or `-Sha256 <hash>` to check the ZIP against its entry in `SHA256SUMS.txt`. The installer refuses to overwrite an existing copy.

</details>

## Diagnostics

**Capture only if the game is stable.** After a full-PC freeze, reboot or loss of video, send only the files you already have.

1. Open **Viewpoint → Settings → Advanced → Addons → ArcFrame → Diagnostics**. Check for `Other patches: None detected` and `Build SHA: 1.1.1 · ae9fa1c5cbed`.
2. With the problem visible in 3D, keep the camera still and rendering unpaused. Click **Capture & export report** once. Wait for `saved` in **Report**.
3. Attach `viewpoint-arc-report-*.txt` from your Zomboid user directory and a screenshot from the same angle to a [GitHub bug report](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml). Include your GPU, driver, versions and game mode. Remove personal details before posting.

If a car body is missing, say whether you can see the wheels and glass. If export fails, include the **Report** message, the time you clicked and the matching `[ArcFrame][Report]` lines from `DebugLog.txt`.

<details>
<summary>What the frame report measures</summary>

In 3D, ArcFrame samples the next world frame. In 2D, it saves a basic report. Debug logging and full GPU telemetry can stay off. `complete` means the measurements were collected, even if the image is wrong. For `partial`, see **Capture Completeness**.

- **Surfaces:** up to 3×3 depth and albedo samples after `SurfacePass.gbuffer`, the first nonzero `uFloorPages` binding on texture unit `41` for walls and floors separately, and depth attachments for three shadow cascade FBOs. ArcFrame checks the FBOs at creation and resize.
- **Vehicles:** model selection counts and a CPU check of up to 16 indirect commands across up to 8 runs. The report records SSBO `8/9`, `GL_DRAW_INDIRECT_BUFFER` and vertex binding `6` before the expected draw. These inputs cannot confirm which pixels appeared on screen.
- **Timing:** manual capture reads GL error flags and may briefly stall the frame. Compare CPU intervals **before** capture. **Ring Wraps** counts wraps separately from completed waits.

</details>

<details>
<summary>Patch status, conflicts and Windows telemetry</summary>

| Status | Meaning |
|---|---|
| `ACTIVE · OK` | ArcFrame recognized the Arc family, verified the FrameStream layout and observed a hook. |
| `WAITING 3D` | Waiting for 3D or the check named in the status line. |
| `CONFLICT` | ArcFrame detected another rendering patch. |
| `BYPASSED (GL)` | The default Intel-only filter skipped GL hooks on a non-Arc GPU. |
| `BYPASSED` | FrameStream sync is off. |
| `DEGRADED` | The named barrier group failed. Other groups can still run. |
| `INACTIVE` | FrameStream failed, a compatibility check failed or the patch is off. |

**Other patches: WARNING** means ArcFrame found a known patch class. It can't tell whether the patch ran. You can turn off the four-second 3D entry notification in **General**.

**GPU → Enable full GPU telemetry** is off by default. Windows PDH reports dedicated VRAM, busiest-engine load and sampled peaks for the adapter and the game. `N/A` means the reading is unavailable. Export uses cached readings.

</details>

<a name="gpu-models"></a>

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

## Roadmap

### Done

| Version | Shipped |
|---|---|
| v1.0.0 | Core B580 compatibility for PZ 42.22.2, later ported to PZ 42.23.0 and Viewpoint 0.1.7.2. |
| v1.1.0 | One-frame TXT export, Intel Arc series detection, Windows PDH GPU/VRAM telemetry and conflict detection. |
| **v1.1.1 (current)** | ZombieBuddy weaving passed for 19/19 methods, including startup and context menus. Fixed tessellation for bare `#version 330` and `#version 330 compatibility`, made settings sync thread-safe, honored `-cachedir` and preserved settings across multiplayer Lua resets. GL exceptions stay isolated. Background reports preserve `Failed GL groups` and counters at capture time. Probes track GL errors per operation. |

### v1.2.x · Research

**[A750 / A770](docs/ALCHEMIST_INVESTIGATION.md) (Alchemist, `igxehpgicd64.dll`).** Any workaround will apply only to Alchemist and leave B580 unchanged.

- Find and fix the full-PC freeze near the first `FrameStream` wrap (`wraps=1`, about 10 seconds) without Stream Fix's memory growth. The cause is unknown.
- Trace why `SurfacePass.gbuffer` samples are mostly empty before lighting and restore missing walls, floors and ceilings. Changing sun shadows didn't resolve the A750 issue.
- Check car bodies in `VehiclePass` once a clean Viewpoint 0.1.7.2 capture shows `selected > 0`. Fix any confirmed rendering fault.

**B580 (Battlemage).** Compare `Default` and `Vivid` pass times with Viewpoint's `GpuParts` profiler to locate Xe2 bottlenecks. No FPS gain has been measured.

### Future · Planned

Support newer Project Zomboid 42.x and Project Viewpoint builds after offline SHA-256 and ABI checks.

## Developers and architecture

<details>
<summary>JAR boundaries, compatibility checks and offline build</summary>

- `Viewpoint_ArcB580_017.jar` contains the ZombieBuddy hooks, [shader fixes](mod/src/viewpoint_arc017/ShaderFix.java), [pose cache checks](mod/src/viewpoint_arc017/BakedPoseCache.java), [FrameStream sync](mod/src/viewpoint_arc017/FrameStreamSync.java), [GL barriers](mod/src/viewpoint_arc017/ArcBarriers.java), Windows PDH and diagnostics.
- `ArcFixAddon.jar` contains the [settings panel](mod/src_addon/arcfixaddon/ArcFixAddon.java). Viewpoint's allowlist limits it to `viewpoint.api.*`, approved JDK symbols and the companion JAR's `ArcBridge` and `ArcConfig`.
- The [compatibility check](mod/src/viewpoint_arc017/ArcCompatibility.java) accepts the previously verified 0.1.7.1 JAR too. One-frame capture requires 0.1.7.2 with SHA-256 `5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485`.

Use JDK 25 targeting Java 21 and Lua 5.1. In a fresh copy of the repository, set the three PowerShell variables to your client JAR paths and run:

```powershell
powershell -NoProfile -File .\scripts\build.ps1 `
  -GameJar $gameJar `
  -ZombieBuddyJar $zombieBuddyJar `
  -ViewpointJar $viewpointJar
lua tests/SettingsSyncSmoke.lua
```

The build runs the [offline Java tests](tests/README.md), Viewpoint scanner and ZombieBuddy weaving checks, then writes `build/ArcFrame-1.1.1-42.23.0.zip`. The Lua check runs separately.

</details>

ArcFrame by **fs0x1337**. Thanks to the players who supplied captures and driver details. This unofficial patch has no affiliation with Intel, The Indie Stone, Project Viewpoint or ZombieBuddy.
