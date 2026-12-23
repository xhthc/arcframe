<div align="center">

<img src="assets/logo.svg" width="136" height="136" alt="ArcFrame logo">

# ArcFrame

ArcFrame is an unofficial Intel Arc compatibility patch with frame diagnostics for [Project Viewpoint 0.1.7.2](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) on Project Zomboid 42.23.0.

**English** · [Русский](README_RU.md)

[Release 1.1.7](https://github.com/xhthc/arcframe/releases/tag/v1.1.7-pz42.23.0-vp0.1.7.2) · [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) · [Download ZIP](https://github.com/xhthc/arcframe/releases/download/v1.1.7-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.7-42.23.0.zip) · [What It Fixes](#what-arcframe-fixes-and-improves) · [Installation](#installation) · [Diagnostics](#diagnostics) · [Alchemist Notes](docs/ALCHEMIST_INVESTIGATION.md) · [Roadmap](#roadmap) · [Changelog](CHANGELOG.md) · [Report a bug](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml)

</div>

> [!IMPORTANT]
> **ArcFrame 1.1.7 is the final release for Viewpoint 0.1.7.2 on OpenGL.** Active support ends here. We have no further OpenGL fixes or features planned. Players reported stable play on B580 and on A750 and A580 with `Direct`.
>
> On December 21, 2026, Viewpoint developer nark announced on Discord that an experimental Vulkan renderer will replace the OpenGL `Modern` renderer in Viewpoint alpha 0.2. Development is on hold until then. Once alpha 0.2 ships, we'll test it on Intel Arc and update ArcFrame if needed. If Vulkan fixes the issues, we'll retire the patch. [Vulkan measurements on Intel Arc B580](docs/VULKAN_ARC_INTERNALS.md)

> [!WARNING]
> **Intel Arc A580 / A750 / A770: experimental support in 1.1.7.**
> Earlier A750 and A770 reports described missing surfaces and PC freezes about 10 seconds into 3D. On [Visok's A750](#arc-a750), 1.1.3 ran at 40–60 FPS near cars without lag in the default `Full` mode.
> **If your PC froze, needed a hard reboot or lost video output, do not repeat the test.**
>
> [Alchemist investigation: ruled-out causes and active hypotheses](docs/ALCHEMIST_INVESTIGATION.md).

## Compatibility and GPU status

**Client only.** Use **Project Zomboid 42.23.0** (Build ID `bda9fe80f6`), **Project Viewpoint 0.1.7.2** and **ZombieBuddy 2.3.4**. ArcFrame checks the exact SHA-256 of `Viewpoint.jar`. Later game builds are unsupported. For 42.22.2, use [archived v1.0.0](https://github.com/xhthc/arcframe/releases/tag/v1.0.0).

| GPU | Status | Evidence |
|---|---|---|
| B580 (Battlemage) | **[LIVE-VERIFIED]** | The author tested both Viewpoint 0.1.7.2 builds (December 15 and 20) on Windows driver `32.0.101.9261`. Booga-Suga-Jones also confirmed ArcFrame works on an Arc B580 Sparkle Titan OC. |
| A750 (Alchemist) | **[LIVE-VERIFIED]** · experimental | Visok sent [Diagnostics TXT reports for 1.1.2 and 1.1.3](#arc-a750). He also reported stable two-hour sessions and a gain of 5–10 FPS with the experimental `Skip invisible clothing` setting. |
| A580 (Alchemist) | **[LIVE-VERIFIED]** · experimental | [Joseph tested 1.1.6](https://github.com/xhthc/arcframe/issues/4) with `Direct` at native 1080p (Modern / vivid). He saw 50–70 FPS and 70–80 FPS with no geometry glitches. His TXT showed 13.70 ms GPU time, a mean of 62.7 FPS and 48 active lamps. |
| A580 (Alchemist) | **[TESTER-CLAIM]** · experimental | Joseph reported about 30–40 FPS on 1.1.4, including multiplayer, with no crashes, flickering or invisible cars. He didn't submit a Diagnostics TXT report. |
| A770 (Alchemist) | **EXPERIMENTAL** | Same profile as A750 and A580. Awaiting in-game reports with these fixes. |
| B570 (Battlemage) | **Offline checks only** | Same profile as B580. Offline tests cover detection, the 256 MiB ring and all five draw hooks. Awaiting in-game reports. |
| Other Arc models and Xe iGPUs | [GPU detection](#gpu-models) | Automatic Alchemist fixes apply only to A580, A750 and A770. |

On Windows, ArcFrame 1.1.7 defaults to `Direct` and `Full` on A580, A750 and A770.

<details>
<summary>Earlier A580 reports, before the 1.1.6 Direct test</summary>

**A580 after a fresh Windows 11 install [TESTER-CLAIM].** [Joseph reported](https://github.com/xhthc/arcframe/issues/4#issuecomment-7981613373) a steady 50–60 FPS on Modern Medium, up from roughly 15–35 FPS on his previous Windows installation. With Sun Shadow and Lamp both set to `0`, he saw 70–75 FPS, with peaks near 90 and lows around 40. He hasn't attached a new Diagnostics TXT.

**Keep `Direct`, the default.** Joseph also saw rendering glitches in the game world with experimental `Dedicated BO`. He hasn't confirmed whether he saw them in 1.1.5 or 1.1.6.

**Earlier A580 tests.** Joseph supplied Diagnostics TXT reports for 1.1.5.

In [Joseph's 1.1.5 tests on A580](https://github.com/xhthc/arcframe/issues/4), total VRAM use fell from 6,705 to 4,652 MiB with Frame Generation off, then to 3,872 MiB with XeSS Ultra Performance. In Modern / vivid with Arc Safe on and FG off, Joseph reported about 20 FPS indoors and 15 outdoors without XeSS, and 30–35 FPS with Ultra Performance at the cost of a softer image.

</details>

On B580, a 9.5-hour run covered 667,295 frames with 811/811 wrap waits and `glFinish=0/0`. A separate 1.1.2 run reached 5,829 frames and 9/9 waits. The first switch from 2D to 3D can pause while the shader cache builds. One test took 38 seconds cold and 1.2 seconds with a warm cache.

> [!CAUTION]
> Disable Viewpoint ArcPatch (`3822444851`), Arc A750 Stream Fix (`3851236258`) and ArsOpenGLFix (`3816745766`).
> ArcPatch caused flickering shadows on B580. Stream Fix increased memory use.
> ArcFrame flags conflicts but leaves the other mods enabled.

### Arc A750

#### ArcFrame 1.1.3 near a car

[LIVE-VERIFIED] Visok tested both versions on one Intel Arc A750 (driver `32.0.101.9261`) while standing next to a vanilla car. XeSS Ultra Quality rendered at 2560x1440 (67%) for 4K output.

| Near a vanilla car | 1.1.2 | 1.1.3 · `Full` (default) |
|---|---:|---:|
| `models` | 87.29 ms | 0.38 ms |
| `glass models` | 159.00 ms | 0.10 ms |
| Both passes | 246.29 ms | 0.48 ms |
| Reflections | Off | On (3.16 ms) |
| FPS in the report | 3 | 48–52 |

The 1.1.3 report covered 5,366 frames. It recorded `gpu_total = 18.43 ms`, `P99 = 26.26 ms`, `glError = 0x0` and `maxWait = 0.00 ms`. Frames over 33.33 ms: 0/256. FrameBetween showed `OK (active groups)` without the false `0 hits` warning.

Visok reported a steady 40–60 FPS near vehicles, no lag and the same visuals as stock. He felt FPS was slightly lower with `Early-Z` alone than with `Full`. He did not capture a separate `Early-Z` TXT.

#### Earlier tests on 1.1.2

[LIVE-VERIFIED] On a physical A750, ArcFrame 1.1.2 (`3def7141979a`) ran at about **54-60 FPS** in the tested Modern scenes with 4K XeSS and `igxehpgicd64.dll 32.0.101.9261`. Walls, floors, furniture, vehicles and 3D packs rendered correctly with `textureCompression=true`.

**Standing next to a vehicle dropped the A750 to 2-5 FPS** (`p95=450 ms`, `GPU=98-99.8%`). The more of the screen the vehicle filled, the lower the frame rate. This happened independently of chunk baking. At the same spot the B580 held 96 FPS at 1080p (`Reflections=Ultra`, `Raindrops=High`).

Before the shader change, Visok compared 4K XeSS **Ultra Quality** and **Ultra Performance** on his A750 (driver `32.0.101.9261`). With the same 5 multi-draws and 0.03 M triangles, `models` fell from 87.29 to 29.58 ms and `glass models` from 159.00 to 51.76 ms. The times tracked the number of pixels shaded. That led to the body and glass fragment shader changes in 1.1.3.

With 17 packs at 4K, the 8 GB A750 used 7.01 / 8.10 GiB of VRAM, peaking at 7.38 GiB. FPS can also dip briefly at chunk boundaries while the game bakes walls and floors in a 19x19 area.

None of the sessions crashed or locked up the PC.

| Session | Observations |
|---|---|
| 24 min / 57,869 frames | Longest run: 8 mods, about 17,000 3D models, rain and snow. |
| 16 min / 39,210 frames | 38 ping-pong rotations (2x128 MiB), `maxWait=0.00 ms`, `Ring Wraps=0`, `glFinish=0/0`. VRAM stayed at 3.0-3.7 GiB. |

Direct draws ran at 5/5 sites: `mesh`, `slots`, `models`, `packs`, `shells`. Two runs logged 57.5M and 30.6M direct draws. The `packs` counter logged 4.14M draws across 17 packs (9,343 models). The reports showed `glass_water.comp=APPLIED`, `glError=0x0`, `disabled=none` and 9/9 G-buffer samples.

The launcher skipped `ProjectZomboid64.json`, so every A750 run used the default `direct` mode. `dedicated_bo` is still untested on the A750.

### B580 performance tip

**[LIVE-VERIFIED] Try `Upscaler = Off` at native 1080p with `SMAA T2x`.** On B580 this skipped Viewpoint's XeSS OpenGL/Vulkan `vkWaitForFences` wait. CPU time in `WorldRenderer.finish` fell from **6.2–7.6 ms to 3.2–3.7 ms**. Game VRAM use fell by about **300 MiB** in the long run.

The reported gain was **+20–25 FPS**, depending on the scene. Separate runs showed estimated world FPS as low as **53 with XeSS** and **81–87 at native resolution**.

## What ArcFrame fixes and improves

- **Shader errors, stretched models and flashes.** ArcFrame fixes compilation errors in `epipolar.glsl` and Iris tessellation shaders (`#version 330` with or without `compatibility`). It rejects invalid bone indices and NaN/Inf vertex coordinates. It also filters bad depth and motion values in `upscale_inputs.frag` to prevent flashes.
- **Memory use.** Battlemage reuses a 256 MiB `FrameStream` ring with three GPU fences. Alchemist rotates two fenced buffers (128 MiB each by default) at 75% capacity.
- **OpenGL on Intel Arc.** Memory barriers keep shadows, lighting, clouds, world baking, post-processing and compute passes from reading unfinished GPU work. A failure disables only the affected barrier group (`DEGRADED`) or FrameStream sync (`INACTIVE`). 3D keeps running.
- **Right-click crashes and startup.** ArcFrame prevents a crash when you right-click an object with an unnamed sprite. It respects `-cachedir` and retries the SHA-256 check if Viewpoint loads later. Unknown JARs leave it inactive. On NVIDIA and AMD, it skips GL barriers by default (`BYPASSED (GL)`).
- **Arc Safe.** Under **Viewpoint → Settings → Advanced → Addons → ArcFrame → General**, turn on **Arc Safe** and restart to disable FrameBetween and FSR Frame Generation. XeSS Native AA remains available.
- **In-game diagnostics.** The Addons panel shows live status, conflicting patches, **Build SHA** and optional Windows GPU load and VRAM readings. You can export one frame to TXT. Capture adds no diagnostic GL calls to ordinary frames.

### What's new in 1.1.7

We removed `Dedicated BO` after Joseph saw distorted geometry on his A580. ArcFrame treats `dedicated_bo` as `direct` in saved settings, JVM overrides and live updates. You can keep your existing configuration.

**Clothing source** and the TXT show the selected `skipInvisibleLayers` value immediately. The shader changes only after a restart. **Vehicle source** now keeps `restart required` visible even when both body and glass show `LAST OBSERVED`. In that case, the TXT still lists the last observed generation and the current one for each source.

<details>
<summary>1.1.6 archive: B580 results and the retired command buffer experiment</summary>

### What's new in 1.1.6

On Alchemist, keep `Direct` unless you're testing. The experimental `Dedicated BO` now rotates through three command slots to address the A580 stalls in [Issue #4](https://github.com/xhthc/arcframe/issues/4). In-game A/B results on A580 and A750 are still pending. Switching modes resets `FrameIntervals`; check `n/256` before comparing p95.

The TXT adds lamp, shadow and shell data under `[Viewpoint Scene Counters]`. The Shaders tab shares a cached `verification(false)` snapshot across five rows. `APPLIED` confirms a replacement in this generation, `LAST OBSERVED` identifies an earlier read and `NOT SEEN` means the source hasn't appeared for this pack. General and the TXT warn about extra VRAM use with Frame Generation on 8 GB cards.

The author ran 1.1.6 on B580 for 20 minutes (Viewpoint December 20, `2acbefd11a76…`, driver `32.0.101.9261`, Modern / vivid). No crashes occurred in 68,127 frames. The 10-second sample showed 85 FPS, `gpu_total=7.52 ms` and `render_cpu_total=6.72 ms`. All FrameStream wrap waits (84/84) returned `ready` (maximum 0.01 ms, no timeouts, failures or `glFinish` calls).

The profiler showed `lamp lists`, `lamp shadows` and 104 shell blocks in view. At export, `shell blocks=0` and `bandVertices=225416`. The captured scene had `lightCount=0` and `lampShadowCount=0`. For `skipInvisibleLayers`, the report showed `LAST OBSERVED (gen 3; current gen 6 — pack reused expanded source)`. The addon UI row exceeded 2 ms once at startup (`f:0`). The warning never recurred in gameplay from `f:1` onward.

</details>

### What's new in 1.1.5

ArcFrame still accepts both Viewpoint 0.1.7.2 builds (December 15 and 20). The 19 fixes cover FrameStream reservations when settings change mid-frame, GL bindings after failed draws and readbacks, stale GPU readings, cached poses and delayed settings updates. [Full changelog](CHANGELOG.md#arcframe-115)

Both December builds of Viewpoint passed the offline checks: 78/78 `@Patch` classes (including a simulated Rolling Hills target) and reflection contracts for 69 classes, 127 fields and 36 methods. [Full changelog](CHANGELOG.md#arcframe-115)

### Settings in 1.1.7

Your 1.1.4 settings carry over. All 28 keys and defaults are unchanged, as is the client Lua script. **General > Detected GPU** shows the adapter and profile. Look for `manual override` in the Profile row on the other family's tab. Opening that tab doesn't switch profiles.

| Tab | Settings | Where to look |
|---|---:|---|
| General | 16 | Shared controls, FrameStream, GL barriers and **Skip invisible clothing** (experimental, off by default, restart required) |
| Alchemist (A-Series) | 4 | FrameStream recovery, Indirect mode, the `glass_water.comp` guard and Vehicle shader |
| Battlemage (B-Series) | 1 | Hide the unsupported Intel Arc warning |
| Shaders | 3 | Epipolar, tessellation and model fixes, plus source checks for the selected pack |
| Diagnostics | 4 | Logging and telemetry, GPU readings, Build SHA and TXT export |

ArcFrame skips the clothing change if the pack modifies `lib/look.glsl`.

On **Alchemist (A-Series)**:

- **[Alchemist only] Indirect mode** switches between `Direct` (default, one draw per nonempty command) and `Stock` (Viewpoint's original draws) without a restart. `-Darcframe.alchemistIndirect=direct|stock` overrides the menu. `ModelBatches#issue` detaches its VBO from binding 6 in `finally`. Offline tests measured 0 B per million warmed hook calls per mode and 0 replacement GL calls on Battlemage.
- **[Alchemist only] Vehicle shader** offers `Full` (default), `Early-Z` and `Off`. Restart to apply. JVM override: `-Darcframe.alchemistVehicleShader=full|early_z|off`. `Early-Z` adds `layout(early_fragment_tests) in;` only to `vehicle_glass.frag`, where depth writes are off. `Off` keeps the original shaders.

`Full` includes Early-Z and checks the SHA-256 of the body and glass sources and `lib/vehicle.glsl` before rewriting them. The quarter-grid decoder cuts zone checks from 51 to 5, removes `ZONES[27]`, `GUARDS[4]`, zone matrices and up to 48 dot products, and uses constant indices only. The shader skips zero-weight HSV, rust, damage and blood work and uses `textureGrad` for conditional samples. The default B580 path rewrites 0 vehicle shaders.

Offline on B580, driver `32.0.101.9261` compiled 60/60 variants across five built-in packs. In the default pack, all 786,432 synthetic test pixels matched between `Off` and `Full` (RGBA8 body, RGBA16F glass). See [Visok's A750 results](#arc-a750) for in-game timings.

The earlier community patch `1.7.9` reportedly used direct draws for 3 vehicle shaders plus a separate redraw. The other 4 MDI sites stayed indirect. Seeing car bodies in that test didn't establish that stock MDI worked.

## Installation

1. Subscribe to [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) and [ZombieBuddy](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853). **Follow ZombieBuddy's installation instructions. Subscribing alone is not enough.**
2. Subscribe to ArcFrame on [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) or install [ArcFrame-1.1.7-42.23.0.zip](https://github.com/xhthc/arcframe/releases/download/v1.1.7-pz42.23.0-vp0.1.7.2/ArcFrame-1.1.7-42.23.0.zip). **Enable only one copy.** Remove any manual copy before using Workshop.
3. Enable **ZombieBuddy → Project Viewpoint → ArcFrame** in that order. Restart the game, then review and accept the ZombieBuddy and Viewpoint prompts. Viewpoint may show `Amber` because the add-on calls the companion Java patch.

<details>
<summary>Manual installation &amp; PowerShell installer</summary>

Close the game. In your Zomboid user directory, move the old `Viewpoint_ArcB580_017` folder out of `mods`. The folder name and Mod ID stay the same for existing profiles and saves. Extract the release ZIP into `mods`. Both JARs are included.

Alternatively, put the ZIP in the repository root and run [scripts/install.ps1](scripts/install.ps1) there:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath .\ArcFrame-1.1.7-42.23.0.zip
```

Add `-WhatIf` to preview the destination or `-Sha256 <hash>` to check the ZIP against its entry in `SHA256SUMS.txt`. The installer refuses to overwrite an existing copy.

</details>

## Diagnostics

If the hash of `Viewpoint.jar` is unknown, ArcFrame stays inactive. Look for the single `VIEWPOINT_UNSUPPORTED` line in `console.txt`. It includes the full SHA-256 and the Viewpoint, PZ and ArcFrame versions. If Viewpoint supports buttons, use **Diagnostics > Copy fingerprint** before entering 3D.

**Shaders** and the TXT show warnings for the selected pack. `pattern mismatch` means an expected code fragment is missing. `SHA mismatch` means the source differs from the verified file. `verification unavailable` means ArcFrame couldn't check the source. Switching packs clears the previous warnings.

**Capture only if the game is stable.** After a full-PC freeze, reboot or loss of video, send only the files you already have.

The TXT separates the captured frame, session totals and Viewpoint's latest 10-second GPU sample. `[Alchemist Path]` shows the selected mode (`direct` or `stock`) and whether `Direct` is active. `direct[...]` counts submissions, commands, uploads and bytes for the session. Switching modes resets the frame interval window but keeps those totals.

1. Open **Viewpoint → Settings → Advanced → Addons → ArcFrame → Diagnostics**. Check for `Other patches: None detected` and `Build SHA: 1.1.7 · cc17739256c1`.
2. With the problem visible in 3D, keep the camera still and rendering unpaused. Allow at least 10 seconds for a profiler sample. Click **Capture & export report** once. Wait for `saved` in **Report**. GPU pass times cover the latest profiler interval and can include earlier frames.
3. Use the path shown in **Report**. Attach `viewpoint-arc-report-*.txt` and a screenshot from the same angle to a [GitHub bug report](https://github.com/xhthc/arcframe/issues/new?template=bug_report.yml). Include your GPU, driver, versions and game mode. Remove personal details before posting.

If a car body is missing, say whether you can see the wheels and glass. If export fails, include the **Report** message, the time you clicked and the matching `[ArcFrame][Report]` lines from `DebugLog.txt`.

<details>
<summary>What the frame report measures</summary>

In 3D, ArcFrame samples the next world frame. In 2D, it saves a basic report. Debug logging and full GPU telemetry can stay off. `complete` means the measurements were collected, even if the image is wrong. For `partial`, see **Capture Completeness**.

- **Surfaces:** up to 3×3 depth and albedo samples after `SurfacePass.gbuffer`, the first nonzero `uFloorPages` binding on texture unit `41` for walls and floors separately, and depth attachments for three shadow cascade FBOs. ArcFrame checks the FBOs at creation and resize.
- **Vehicles:** model selection counts and a CPU check of up to 16 indirect commands across up to 8 runs. The report records SSBO `8/9`, `GL_DRAW_INDIRECT_BUFFER` and vertex binding `6` before the expected draw. These inputs cannot confirm which pixels appeared on screen.
- **Timing:** manual capture reads GL error flags and may briefly stall the frame. Compare CPU intervals **before** capture. **Ring Wraps** counts wraps separately from completed waits.
- **FrameBetween:** ArcFrame skips the `0 hits` warning during loading, in isometric view, in multiplayer and when FrameBetween is off.
- **Shaders:** `requested` is the selected setting. `observed` describes the source ArcFrame read for the active pack. It cannot confirm which shader ran on the GPU.

</details>

<details>
<summary>Patch status, conflicts and Windows telemetry</summary>

| Status | Meaning |
|---|---|
| `ACTIVE · OK` | ArcFrame recognized the Arc family, verified the FrameStream layout and observed a hook. |
| `WAITING 3D` | Waiting for 3D or the check named in the status line. |
| `CONFLICT` | ArcFrame detected another rendering patch. |
| `EXPERIMENTAL` | ArcFrame detected an A580, A750 or A770 and selected the experimental Alchemist fixes. |
| `BYPASSED (GL)` | The default filters skip GL barriers on non-Arc GPUs and outside Windows, including Linux/Mesa. |
| `BYPASSED` | FrameStream sync is off. |
| `DEGRADED` | A barrier group failed or an expected hook recorded zero hits. Check `Runtime hook check` in the report. |
| `INACTIVE` | FrameStream failed, a compatibility check failed or the patch is off. |

**Other patches: WARNING** means ArcFrame found a known patch class. It can't tell whether the patch ran. You can turn off the four-second 3D entry notification in **General**.

**Diagnostics → Enable full GPU telemetry** is off by default. Windows PDH reports dedicated VRAM, busiest-engine load and sampled peaks for the adapter and the game. `N/A` means the reading is unavailable. Export uses cached readings.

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
| v1.0.0 | B580 compatibility for [PZ 42.22.2 and Viewpoint 0.1.7](https://github.com/xhthc/arcframe/releases/tag/v1.0.0), later ported to [PZ 42.23.0 and Viewpoint 0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.0.0-pz42.23.0-vp0.1.7.2). |
| v1.1.0 | One-frame TXT export, Intel Arc series detection, Windows PDH GPU/VRAM telemetry and conflict detection. |
| v1.1.1 | Iris tessellation fixes, thread-safe settings sync, multiplayer Lua reset support, GL failure isolation and consistent frame reports. |
| v1.1.2 | Lower render-thread overhead, runtime hook checks, Intel ICD diagnostics and experimental Alchemist rendering. |
| v1.1.3 | GPU pass times in TXT, live draw selection, experimental vehicle shaders and corrected FrameBetween warnings. |
| v1.1.4 | December 20 Viewpoint build, FrameStream failure handling, per-mode counters and optional clothing layer skipping. |
| **v1.1.5** | GPU family tabs, Viewpoint fingerprints, shader warnings by pack and 19 stability fixes. |
| **v1.1.6** | Experimental command ring, per-mode frame intervals, scene counters, shader status and 8 GB VRAM warning. |
| **v1.1.7 (current)** | Removed `Dedicated BO`, migrated old settings to `Direct` and fixed the clothing and vehicle status rows. |

### Research on hold

**[Alchemist](docs/ALCHEMIST_INVESTIGATION.md).** Compare vehicle shader modes on A750 and measure VRAM use during baking. Collect in-game results from A770.

**B580 (Battlemage).** Compare `Default` and `Vivid` pass times with Viewpoint's `GpuParts` profiler.

## Developers and architecture

<details>
<summary>JAR boundaries, compatibility checks and offline build</summary>

- `Viewpoint_ArcB580_017.jar` contains the ZombieBuddy hooks, [shader fixes](mod/src/viewpoint_arc017/ShaderFix.java), [pose cache checks](mod/src/viewpoint_arc017/BakedPoseCache.java), [FrameStream sync](mod/src/viewpoint_arc017/FrameStreamSync.java), [GL barriers](mod/src/viewpoint_arc017/ArcBarriers.java), Windows PDH and diagnostics.
- `ArcFixAddon.jar` contains the [settings panel](mod/src_addon/arcfixaddon/ArcFixAddon.java). Viewpoint's allowlist limits it to `viewpoint.api.*`, approved JDK symbols and the companion JAR's `ArcBridge` and `ArcConfig`.
- The [compatibility check](mod/src/viewpoint_arc017/ArcCompatibility.java) also accepts the previously verified 0.1.7.1 JAR. One-frame capture in 1.1.7 supports both 0.1.7.2 builds: December 15 (`5094c574ec90…`) and December 20 (`2acbefd11a76…`).

Use JDK 25 targeting Java 21 and Lua 5.1. In a fresh copy of the repository, set the three PowerShell variables to your client JAR paths and run:

```powershell
powershell -NoProfile -File .\scripts\build.ps1 `
  -GameJar $gameJar `
  -ZombieBuddyJar $zombieBuddyJar `
  -ViewpointJar $viewpointJar
lua tests/SettingsSyncSmoke.lua
```

The build runs the [offline Java tests](tests/README.md), Viewpoint scanner and ZombieBuddy weaving checks, then writes `build/ArcFrame-1.1.7-42.23.0.zip`. The Lua check runs separately.

</details>

Thanks to **Visok** for testing 1.1.2 and 1.1.3 on his Arc A750. He checked Modern graphics and 3D packs, sent diagnostic reports and Windows Event Logs, and measured VRAM use and the slowdown near cars. His XeSS comparison helped isolate the bottleneck. He then checked the new shader's timings and visuals in-game.

This unofficial patch has no affiliation with Intel, The Indie Stone, Project Viewpoint or ZombieBuddy.
