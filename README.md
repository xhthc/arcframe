<div align="center">

<img src="assets/logo.svg" width="136" height="136" alt="ArcFrame logo">

# ArcFrame

ArcFrame is an unofficial Intel Arc compatibility patch with frame diagnostics for [Project Viewpoint 0.1.7.2](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) on Project Zomboid 42.23.0.

**English** · [Русский](README.ru.md)

[Release 1.1.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.2-pz42.23.0-vp0.1.7.2) · [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) · [Download ZIP](https://github.com/xhthc/arcframe/releases/download/v1.1.2-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.2-42.23.0.zip) · [What It Fixes](#what-arcframe-fixes-and-improves) · [Installation](#installation) · [Diagnostics](#diagnostics) · [Alchemist Notes](docs/ALCHEMIST_INVESTIGATION.md) · [Roadmap](#roadmap) · [Changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md) · [Report a bug](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml)

</div>

> [!WARNING]
> **Intel Arc A580 / A750 / A770: experimental support in 1.1.2.**
> Earlier A750/A770 runs produced reports of missing surfaces and full-PC freezes about 10 seconds into 3D. On a physical [A750](#arc-a750), 1.1.2 rendered Modern scenes without freezes in the tested sessions, but standing next to a vehicle dropped performance to **2-5 FPS**. A580 and A770 tests are pending.
> **If your PC froze, needed a hard reboot or lost video output, do not repeat the test.**
>
> [Alchemist investigation: ruled-out causes and active hypotheses](docs/ALCHEMIST_INVESTIGATION.md).

## Compatibility and GPU status

**Client only.** Use **Project Zomboid 42.23.0** (Build ID `bda9fe80f6`), **Project Viewpoint 0.1.7.2** and **ZombieBuddy 2.3.4**. ArcFrame checks the exact SHA-256 of `Viewpoint.jar`. Later game builds are unsupported. For 42.22.2, use [archived v1.0.0](https://github.com/xhthc/arcframe/releases/tag/v1.0.0).

| GPU | Status | Evidence |
|---|---|---|
| B580 (Battlemage) | **[LIVE-VERIFIED]** | Windows `32.0.101.9261`: 9.5 hours, 667,295 frames, 811/811 wrap waits, `glFinish=0/0`. A separate 1.1.2 run reached 5,829 frames and 9/9 waits. |
| B570 (Battlemage) | **[VERIFIED]** | Same validated Battlemage path. Offline tests cover detection, the 256 MiB ring and all five draw hooks. Live numbers are from B580. |
| A750 (Alchemist) | **EXPERIMENTAL** | [LIVE-VERIFIED] Automatic Windows path, default `direct`. [Results and limits](#arc-a750) |
| A580 / A770 (Alchemist) | **EXPERIMENTAL** | Automatic on Windows. Physical verification of 1.1.2 is pending on both cards. |
| Other Arc and Xe iGPUs | Detection only | [Recognized models](#gpu-models) |

On B580, the first switch from 2D to 3D can pause while the shader cache builds. One test took 38 seconds cold and 1.2 seconds with a warm cache.

> [!CAUTION]
> Disable Viewpoint ArcPatch (`3822444851`), Arc A750 Stream Fix (`3851236258`) and ArsOpenGLFix (`3816745766`).
> ArcPatch caused flickering shadows on B580. Stream Fix increased memory use.
> ArcFrame flags conflicts but leaves the other mods enabled.

### Arc A750

**[LIVE-VERIFIED] Physical A750, published ArcFrame 1.1.2** (`3def7141979a`), `igxehpgicd64.dll 32.0.101.9261`, Modern graphics, 4K XeSS. These results cover the A750 only.

- **Stability.** No crashes or hard-locks in the tested sessions. The longest ran for 24 min / 57,869 frames with 8 mods, about 17,000 3D models, rain and snow. Another session lasted 16 min / 39,210 frames and recorded 38 ping-pong rotations (2x128 MiB), `maxWait=0.00 ms`, `Ring Wraps=0`, `glFinish=0/0` and steady VRAM use of 3.0-3.7 GiB.
- **Modern rendering.** The bypass ran at 5/5 sites (`mesh`, `slots`, `models`, `packs`, `shells`). Two runs recorded 57.5M and 30.6M direct draws. The 17 3D packs (9,343 models) accounted for 4.14M `packs` draws. `glass_water.comp` was `APPLIED`, `glError=0x0`, `disabled=none`. G-buffer coverage: 9/9. Walls, floors, furniture, vehicles and 3D packs rendered correctly with `textureCompression=true`, at about 54-60 FPS in the tested 4K XeSS scenes.
- **Vehicles up close.** Standing next to a vehicle dropped the A750 to **2-5 FPS** (`p95=450 ms`, `GPU=98-99.8%`). The slowdown scales with the vehicle's screen coverage independently of chunk baking. At the same position the B580 held 96 FPS with no drop at 1080p (`Reflections=Ultra`, `Raindrops=High`). Profiling with `127.0.0.1:7381/summary` and Viewpoint toggles is ongoing to identify the A750 GPU pass responsible.
- **8 GB VRAM.** At 4K with 17 packs, usage reached 7.01 / 8.10 GiB and peaked at 7.38 GiB. FPS can dip briefly when crossing chunk boundaries triggers 19x19 wall and floor baking.
- **Draw mode.** The launcher bypassed `ProjectZomboid64.json`. All A750 runs used the default `direct`; `dedicated_bo` remains unverified on physical A750 hardware.
- **Loading.** `WARNING: 0 hits: FrameBetween.frame` can appear before entering 3D. This temporary warning is harmless when it clears to `OK` in-game, as it did here.

### B580 / B570 performance tip

**[LIVE-VERIFIED] Try `Upscaler = Off` at native 1080p with `SMAA T2x`.** On B580 this skipped Viewpoint's XeSS OpenGL/Vulkan `vkWaitForFences` wait. CPU time in `WorldRenderer.finish` fell from **6.2–7.6 ms to 3.2–3.7 ms**. Game VRAM use fell by about **300 MiB** in the long run.

The reported gain was **+20–25 FPS**. Separate snapshots show estimated world FPS as low as **53 with XeSS** and **81–87 at native resolution**. These samples cover different runs; results depend on the scene.

## What ArcFrame fixes and improves

- **Shader errors, stretched models and flashes.** ArcFrame fixes compilation errors in `epipolar.glsl` and Iris tessellation shaders (`#version 330` with or without `compatibility`). It rejects invalid bone indices and NaN/Inf vertex coordinates. It also filters bad depth and motion values in `upscale_inputs.frag` to prevent flashes.
- **Memory use.** Battlemage reuses a 256 MiB `FrameStream` ring with three GPU fences. Alchemist rotates two fenced buffers (128 MiB each by default) at 75% capacity.
- **OpenGL on Intel Arc.** Memory barriers keep shadows, lighting, clouds, world baking, post-processing and compute passes from reading unfinished GPU work. A failure disables only the affected barrier group (`DEGRADED`) or FrameStream sync (`INACTIVE`). 3D keeps running.
- **Right-click crashes and startup.** ArcFrame prevents a crash when you right-click an object with an unnamed sprite. It respects `-cachedir` and retries the SHA-256 check if Viewpoint loads later. Unknown JARs leave it inactive. On NVIDIA and AMD, it skips GL barriers by default (`BYPASSED (GL)`).
- **Arc Safe.** Under **Viewpoint → Settings → Advanced → Addons → ArcFrame → General**, turn on **Arc Safe** and restart to disable FrameBetween and FSR Frame Generation. XeSS Native AA remains available.
- **In-game diagnostics.** The Addons panel shows live status, conflicting patches, **Build SHA** and optional Windows GPU load and VRAM readings. You can export one frame to TXT. Capture adds no diagnostic GL calls to ordinary frames.

### What's new in 1.1.2

- [VERIFIED] The warmed pose cache reuses memory. Manual captures no longer skew gameplay percentiles or spike counts. Reports list loaded Intel OpenGL drivers on Windows and check active hooks after 120 world frames.
- [VERIFIED] Alchemist gets four `glass_water.comp` guards and direct draws at five sites. For A/B testing on a stable system, `-Darcframe.alchemistIndirect=dedicated_bo` keeps indirect draws in a separate command buffer. These changes stay off on Battlemage by default.
- [BYTECODE-VERIFIED] Offline tests cover **77/77 `@Patch` classes** and reflection contracts for 55 classes, 118 fields and 29 methods. [Full changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md)

## Installation

1. Subscribe to [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) and [ZombieBuddy](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853). **Follow ZombieBuddy's installation instructions. Subscribing alone is not enough.**
2. Subscribe to ArcFrame on [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) or install [ArcFrame-1.1.2-42.23.0.zip](https://github.com/xhthc/arcframe/releases/download/v1.1.2-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.2-42.23.0.zip). **Enable only one copy.** Remove any manual copy before using Workshop.
3. Enable **ZombieBuddy → Project Viewpoint → ArcFrame** in that order. Restart the game, then review and accept the ZombieBuddy and Viewpoint prompts. Viewpoint may show `Amber` because the add-on calls the companion Java patch.

<details>
<summary>Manual installation &amp; PowerShell installer</summary>

Close the game. In your Zomboid user directory, move the old `Viewpoint_ArcB580_017` folder out of `mods`. The folder name and Mod ID stay the same for existing profiles and saves. Extract the release ZIP into `mods`. Both JARs are included.

Alternatively, put the ZIP in the repository root and run [scripts/install.ps1](scripts/install.ps1) there:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath .\ArcFrame-1.1.2-42.23.0.zip
```

Add `-WhatIf` to preview the destination or `-Sha256 <hash>` to check the ZIP against its entry in `SHA256SUMS.txt`. The installer refuses to overwrite an existing copy.

</details>

## Diagnostics

**Capture only if the game is stable.** After a full-PC freeze, reboot or loss of video, send only the files you already have.

1. Open **Viewpoint → Settings → Advanced → Addons → ArcFrame → Diagnostics**. Check for `Other patches: None detected` and `Build SHA: 1.1.2 · 3def7141979a`.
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
| `EXPERIMENTAL` | ArcFrame detected Alchemist. The label also applies to the tested A750. |
| `BYPASSED (GL)` | The default filters skip GL barriers on non-Arc GPUs and outside Windows, including Linux/Mesa. |
| `BYPASSED` | FrameStream sync is off. |
| `DEGRADED` | A barrier group failed or an expected hook recorded zero hits. Check `Runtime hook check` in the report. |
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
| v1.1.1 | Iris tessellation fixes, thread-safe settings sync, multiplayer Lua reset support, GL failure isolation and consistent frame reports. |
| **v1.1.2 (current)** | Lower render-thread overhead, runtime hook checks, Intel ICD diagnostics and experimental Alchemist rendering. |

### v1.2.x · Research

**[Alchemist](docs/ALCHEMIST_INVESTIGATION.md).** Identify the A750 GPU pass behind close-up vehicle slowdowns, measure VRAM pressure during baking and verify `dedicated_bo`. Physical A580 and A770 validation remains open.

**B580 (Battlemage).** Compare `Default` and `Vivid` pass times with Viewpoint's `GpuParts` profiler.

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

The build runs the [offline Java tests](tests/README.md), Viewpoint scanner and ZombieBuddy weaving checks, then writes `build/ArcFrame-1.1.2-42.23.0.zip`. The Lua check runs separately.

</details>

Thanks to **Visok** for live testing 1.1.2 on a physical Arc A750, validating Modern graphics and 3D model packs, sharing diagnostic reports and Windows Event Logs, and documenting the vehicle slowdown and VRAM pressure. Thanks also to everyone who shared captures and driver details. This unofficial patch has no affiliation with Intel, The Indie Stone, Project Viewpoint or ZombieBuddy.
