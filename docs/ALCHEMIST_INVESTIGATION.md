# Intel Arc A580 / A750 / A770: Alchemist investigation

**English** · [Русский](ALCHEMIST_INVESTIGATION.ru.md) · [Back to README](../README.md)

> [!WARNING]
> **Do not repeat a scenario that froze the PC, forced a reboot or cut video output.** Use the logs you already have. ArcFrame 1.1.7 enables the experimental fixes automatically on Windows for A580, A750 and A770.

## In-game results by GPU

- [LIVE-VERIFIED] **A750.** Visok sent Diagnostics TXT reports for 1.1.2 and 1.1.3. He also reported stable two-hour sessions and a gain of 5–10 FPS with the experimental `Skip invisible clothing` setting.
- [TESTER-CLAIM] **A580.** Joseph reported that 1.1.4 worked in-game, including multiplayer. He saw about 30–40 FPS, no crashes or flickering, and no invisible cars. His Diagnostics TXT reports cover 1.1.5.
- **A770.** ArcFrame uses the same Alchemist profile as on A750 and A580. We're still waiting for in-game reports with these fixes.

## ArcFrame 1.1.7: indirect mode comparison closed

[LIVE-VERIFIED] [Joseph's A580 test](https://github.com/xhthc/arcframe/issues/4) with `Direct` in 1.1.6 ran at 50–80 FPS at native 1080p (Modern / vivid) without geometry distortion. He saw distorted geometry with `Dedicated BO`. We removed that mode in 1.1.7. `Direct` remains the default and `Stock` uses Viewpoint's original draws.

<details>
<summary>Earlier A580 findings and test plans through 1.1.6</summary>

## A580 after a fresh Windows 11 install

[TESTER-CLAIM] In [Issue #4](https://github.com/xhthc/arcframe/issues/4#issuecomment-7981613373), Joseph reported a steady 50–60 FPS on Modern Medium, compared with roughly 15–35 FPS on his previous Windows installation. With Sun Shadow and Lamp both set to `0`, he saw 70–75 FPS, with peaks near 90 and lows around 40. He hasn't attached a new Diagnostics TXT. These runs don't isolate the effect of an ArcFrame update.

Joseph also reported glitches in the game world when he enabled `Dedicated BO`. He hasn't confirmed whether he was running 1.1.5 or 1.1.6. Keep `Direct`, the recommended default, while `Dedicated BO` remains experimental.

## ArcFrame 1.1.6: A580 frame times

In [Joseph's 1.1.5 tests on A580](https://github.com/xhthc/arcframe/issues/4), total VRAM use fell from 6,705 to 4,652 MiB with Frame Generation off, then to 3,872 MiB with XeSS Ultra Performance. In Modern / vivid with Arc Safe on and FG off, Joseph reported about 20 FPS indoors and 15 outdoors without XeSS, and 30–35 FPS with Ultra Performance at the cost of a softer image.

`Direct` stays the Alchemist default. In [Issue #4](https://github.com/xhthc/arcframe/issues/4), switching to `Dedicated BO` on an A580 in 1.1.5 raised p95 frame time nearly sixfold, from 65.6 to 389–395 ms. To avoid overwriting commands still in use, `glBufferSubData` now writes to separate ranges instead of always starting at offset 0. Mesh, Slots, Models, Packs and Shells share a three-slot ring (initially 3 × 16,384 commands, 20-byte stride, 960 KiB). ArcFrame checks the next slot's fence with `timeout=0` and orphans the buffer if the slot is busy or the check fails. `Dedicated BO` remains experimental pending in-game A/B tests on A580 and A750.

</details>

## ArcFrame 1.1.5: Viewpoint builds and draw counters

The December 15 (`5094c574ec90…`) and December 20 (`2acbefd11a76…`) JARs both report Viewpoint 0.1.7.2. ArcFrame 1.1.3 rejected the second hash. [ArcFrame 1.1.5](../CHANGELOG.md#arcframe-115) accepts both. Each passed the offline hook checks.

`Direct` still issues one draw per nonempty command. ArcFrame now reuses buffer storage when an upload fits. The TXT tracks submissions, commands, uploads and bytes separately for `Direct` and `Dedicated BO`. These are session totals. The vehicle timings below come from earlier releases.

Switch draw modes under `Alchemist (A-Series) > Indirect mode`. Check `Shaders` for warnings about the selected pack. Use `Diagnostics` for GPU readings and TXT export.

`Alchemist (A-Series) > [Alchemist only] Vehicle shader` defaults to `Full`. It reduces work per fragment on the body and glass. `Early-Z` isolates the glass depth change. `Off` uses the original shaders. Restart after changing Vehicle shader or `General > Skip invisible clothing`. The offline B580 test on driver `32.0.101.9261` compiled 60/60 variants and found zero differences across 786,432 RGBA8/RGBA16F test pixels. On Battlemage B580, ArcFrame rewrites 0 vehicle shaders by default.

On a stable system, keep the same scene, camera, XeSS preset and draw mode. Wait at least 10 seconds after each change. Click **Diagnostics > Capture & export report** once per mode. Compare `models` and `glass models` in `[Viewpoint GPU Parts]` and include the rewrite counters `vehicleGlassEarlyZ` and `vehicleMaterialOpt`. The GPU figures come from Viewpoint's latest interval and can include earlier frames.

## ArcFrame 1.1.3: vehicle fragment cost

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

In a separate 1.1.2 test, Visok switched from XeSS Ultra Quality to Ultra Performance. With the same 5 multi-draws and 0.03 M triangles, `models` fell to 29.58 ms and `glass models` to 51.76 ms. That pointed to the cost of shading each pixel of the body and glass.

## ArcFrame 1.1.2: A750 results

[LIVE-VERIFIED] The physical A750 ran the released ArcFrame 1.1.2 (`3def7141979a`) with `igxehpgicd64.dll 32.0.101.9261`, Modern graphics and 4K XeSS. The launcher skipped `ProjectZomboid64.json`, so every run used `direct`. We have no physical A750 result for `dedicated_bo` yet.

No session crashed or locked up the PC. The longest ran for 24 min / 57,869 frames with 8 mods, about 17,000 3D models, rain and snow. Another run lasted 16 min / 39,210 frames. The buffers rotated 38 times (ping-pong, 2x128 MiB) and VRAM stayed at 3.0-3.7 GiB. The report showed `maxWait=0.00 ms`, `Ring Wraps=0` and `glFinish=0/0`.

| Check | A750 result |
|---|---|
| Direct draws | 5/5 sites: `mesh`, `slots`, `models`, `packs`, `shells`. Two runs logged 57.5M and 30.6M direct draws. |
| 3D packs | 4.14M `packs` draws across 17 packs (9,343 models). |
| Shader and GL status | `glass_water.comp=APPLIED`, `glError=0x0`, `disabled=none`. |
| Modern graphics | 9/9 G-buffer samples. Walls, floors, furniture, vehicles and 3D packs rendered correctly with `textureCompression=true`. The tested scenes ran at about 54-60 FPS. |
| Loading | `WARNING: 0 hits: FrameBetween.frame` appeared before 3D and cleared to `OK` in-game. This temporary warning was harmless. |

**Vehicle slowdown.** Standing next to a vehicle cut the A750 to **2-5 FPS** (`p95=450 ms`, `GPU=98-99.8%`). The slowdown grew with the area the vehicle covered on screen, independently of chunk baking. At the same spot the B580 held 96 FPS without a drop at 1080p (`Reflections=Ultra`, `Raindrops=High`).

**VRAM pressure.** At 4K with 17 packs, the 8 GB A750 used 7.01 / 8.10 GiB, with a peak of 7.38 GiB. At chunk boundaries, baking walls and floors in a 19x19 area can cause brief FPS dips.

Thanks to **Visok** for running 1.1.2 on his Arc A750 and checking Modern graphics and 3D model packs in-game. He sent diagnostic reports and Windows Event Logs and measured both the vehicle slowdown and VRAM pressure.

**B580 baseline.** Across 9.5 hours and 667,295 frames, 811/811 wrap waits completed with `glFinish=0/0`. At native 1080p, `Upscaler = Off` with `SMAA T2x` avoided the XeSS fence wait. The reported gain was +20-25 FPS depending on the scene. The long run used about 300 MiB less VRAM.

## 2026-12-19 · ArcFrame 1.1.2: what changed

[ArcFrame 1.1.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.2-pz42.23.0-vp0.1.7.2) · `Viewpoint_ArcB580_017.jar` SHA-256: `3def7141979a684d90a3ac47917c6efe8630c57e627f4eb389b746f9c94c5bdc`

- [VERIFIED] **Earlier A750 hang.** The Windows Event Log corroborates the forced shutdown: `Kernel-Power 41`, `Bugcheck=0x0`, zero `Display 4101` TDR events. [TESTER-CLAIM] The entire PC stopped responding. This is consistent with a hang below the TDR recovery path; the events alone cannot identify the failing GPU command.
- [LOG-VERIFIED] **Pre-release experiment.** Avoiding `FrameStream` wrap and guarding `glass_water.comp` together prevented the previous 10-second lock in a 20-minute A750 run: about 23,800 frames and 50+ rotations. The run did not isolate the two changes. [TESTER-CLAIM] With a fresh 256 MiB allocation per rotation, FPS deteriorated after about 10 minutes under WDDM.
- [VERIFIED] **Memory use.** [AlchemistFrameStream](../mod/src/viewpoint_arc017/AlchemistFrameStream.java) switches between two fenced slots (2 × 128 MiB by default) at 75% capacity in `frameStarted()`. Normal rotations reuse the slots without allocating another buffer.
- [GLSL-VERIFIED] **463 shaders in Viewpoint 0.1.7.2** (337 in `viewpoint/shaders`, 126 in `viewpoint/shaderpacks`): zero non-uniform sampler-array indices (literal `switch` cases), zero unpatched reserved keywords and zero unpatched version mismatches. The only HIGH/MED findings were four hazards in `glass_water.comp`. [ShaderFix](../mod/src/viewpoint_arc017/ShaderFix.java) guards `merge()` against `0u - 1u`, clamps `wipe()` reach to `0..32`, checks `glassTexels.length()` and bounds `trail()` accesses.
- [BYTECODE-VERIFIED] **Draw commands.** CPU command buffers remain intact at all four indexed sites below and the fifth, non-indexed `MeshArena#multiDrawSlots`. [VERIFIED] [AlchemistIndirect](../mod/src/viewpoint_arc017/AlchemistIndirect.java) implements `direct` (default) and `dedicated_bo` at all five. `ModelBatches#issue` uses a private instance VBO. For A/B comparisons the JVM option is `-Darcframe.alchemistIndirect=dedicated_bo`; `stock` restores the original draw path.
- [LIVE-VERIFIED] **B580 with `-Darcframe.forceAlchemist=true`.** 14,157,560 direct draws (over 14.15 million), 7 rotations, `maxWait=0.00 ms`, `Capture=COMPLETE`, `glError=0x0`. This was a separate Xe2 control.

## [VERIFIED] Original audit baseline

ArcFrame source: [`92e4a2e`](https://github.com/xhthc/arcframe/commit/92e4a2e8c7a5ec0bd10d4402f13ee6354a0c7b25). Intel Windows driver: `32.0.101.9261`. The clean A750 runs used ArcFrame `1.1.0`. The original audit included no Alchemist runs on `1.1.1`.

| Component | Binary | SHA-256 |
|---|---|---|
| Project Zomboid `42.23.0` (`bda9fe80f6`) | `projectzomboid.jar` | `88987df1947615122ef2e565f16ea61ad8c090e32107efed7511416ca45e436f` |
| Project Viewpoint `0.1.7.2` | `Viewpoint.jar` | `5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485` |
| ZombieBuddy `2.3.4` | `ZombieBuddy.jar` | `eb79b9876332010733a8e0d7ce4fe0377846059a9e28859029e2a0fb449f6cf2` |
| ArcFrame `1.1.1` | `Viewpoint_ArcB580_017.jar` | `ae9fa1c5cbed1a13be2e9be8905e6fd1409332c42ebdb49ac4c1b3c9813a2561` |

## [VERIFIED] Windows OpenGL drivers

Intel's signed `iigd_dch_d.inf` maps B580 (`E20B`, Battlemage / Xe2) to `igxe2hpgicd64.dll` and A750 (`56A1`) / A770 (`56A0`, Alchemist / Xe HPG) to `igxehpgicd64.dll`. The A750 and B580 captures agree on [all measured limits](https://github.com/xhthc/arcframe/blob/92e4a2e8c7a5ec0bd10d4402f13ee6354a0c7b25/mod/src/viewpoint_arc017/ArcGpu.java#L128-L149): OpenGL 4.6, 32 fragment and 192 combined texture units, 2048 array layers, 16 SSBO bindings, `glMultiDrawElementsIndirect` (MDI) and `glCopyImageSubData`.

The Xe HPG DLL contains 42 distinct ASCII strings absent from the Xe2 DLL that match `flush`, `cache` or `stall` (case-insensitive, excluding filenames). Examples include `Tile Cache`, `RAW WA`, `gfxGenMipMapUtility` and `Flush indirect buffer writes to memory.` The strings do not establish which workarounds ran.

## Earlier captures and reports (before 1.1.2)

- [VERIFIED] **B580.** Seven complete captures from the `1.1.0` development cycle cover 22,000+ stable frames. Six more validated the [1.1.1 changes](../mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#fixed-in-111): 2,223 frames, 6/6 wrap waits completed, `glFinish=0/0`, 3/3 complete cascade FBOs and `Failed GL groups: none`. Walls, floors and vehicles rendered normally. The six captures identify a `1.1.0` build (`5bf87b6a7ea4`); its hook JAR differs from `1.1.1` only in version strings.
- [VERIFIED] **A750 community captures.** All three runs peaked at `100.0%` GPU load with no known patch conflicts detected. Two logs end at `wraps=1`, both waits ready in `0.01 ms`. The third ends at `wraps=0`. All four TXT snapshots precede the first wrap.
- [VERIFIED] **A750 surfaces and vehicles.** In 4/4 snapshots, only `1/9` G-buffer samples changed in both depth and RGB before lighting. Wall and floor `uFloorPages` IDs matched nonzero bindings on unit `41`, with `glError=0x0`. All four show `floors.baked=true`, `textureCompression=true` and `VehiclePass.gbuffer` with `selected=0`. Those 1.1.0 captures could not establish whether car bodies rendered.
- [TESTER-CLAIM] **Symptoms.** All three A750 runs reportedly froze the PC near the first wrap and required a forced reboot, with no `hs_err` or TDR Event 4101. Baked walls, floors and ceilings were missing in all four views. External A770 16 GB reports describe a full freeze after 10-15 seconds even on Potato or Vanilla. The logs cannot establish the exact freeze point.

### [TESTER-CLAIM] A750 with third-party changes

The older community patch `1.7.9` used direct draws for 3 vehicle shaders plus a separate redraw. The other 4 MDI sites stayed indirect. Car bodies appeared with the vehicle workaround. That test didn't establish that stock indirect draws rendered them.

- Switching to a fresh `FrameStream` buffer at 192 of 256 MiB before reuse of `offset=0`, plus guards in `glass_water.comp`, avoided the 10-second freeze. Committed memory grew by several GB. The changes were tested together.
- On PZ `42.23` with Viewpoint `0.1.7.1` to `0.1.7.2`, walls, floors and ceilings stayed invisible. The report includes non-baked floors with `floors.baked=false` (no TXT). 3D doors, wheels and distant buildings flickered.
- In `VehiclePass.gbuffer()`, a forced NDC triangle in `model.vert` via MDI gave `verticesIn=0`, `GL_ANY_SAMPLES_PASSED=0` and `glError=0`. Direct `glDrawElementsInstancedBaseVertexBaseInstance` with the same program, VAO and data rendered bodies and glass.

## [VERIFIED] Closed leads: do not retest

Each conclusion is limited to the condition shown. Shader line numbers refer to `viewpoint/shaders/` in `Viewpoint.jar`.

| # | Proposed cause | Evidence |
|---|---|---|
| 1 | XeSS required | The affected A750 run with `upscaler=off` still had `1/9` coverage and a reported freeze. |
| 2 | 4K or exhausted VRAM required | At 1080p the last A750 sample showed `wraps=1` with 5377 of 8098 MiB used, about 2.7 GiB free. |
| 3 | Sun cascades required | Two affected captures show `frameSun=false` and `cascade_copy=0`. |
| 4 | Disabling Resizable BAR alone breaks rendering | B580 completed a wrap (`wraps=1`). [TESTER-CLAIM] With ReBAR off in BIOS, FPS fell to about 8 but the grid passed `9/9`. This control covers B580 only. |
| 5 | Dynamic sampler indexing or `GL_ARB_gpu_shader5` | Zero extension references or dynamic sampler-array reads in 462 shader files plus `glass_flow.geom`. All 64 accesses use literal indices in `switch` branches. |
| 6 | Legacy `0.1.7` state leaks | In `0.1.7.2`, `ModelPass.gbuffer` calls `VehiclePass.gbuffer` before `ModelPass.end()` unbinds SSBO `8/9`. `GL_STENCIL_TEST` uses `GL_ALWAYS`; all four surface captures show scissor off, excluding a `32x32` clip there. |
| 7 | Stock `FrameStream.grow()` invalidates vehicle offsets | `ModelUploads$Range` keeps the buffer ID and offset. `grow()` defers deletion; `ModelBatches#issue` uploads fresh instances and commands per call. |
| 8 | Face culling or `det < 0` explains `verticesIn=0` | Culling follows vertex shading. It cannot erase [submitted vertices](https://registry.khronos.org/OpenGL/extensions/ARB/ARB_pipeline_statistics_query.txt). |
| 9 | Missing `GL_COMMAND_BARRIER_BIT` | [Active masks](https://github.com/xhthc/arcframe/blob/92e4a2e8c7a5ec0bd10d4402f13ee6354a0c7b25/mod/src/viewpoint_arc017/FrameStreamSync.java#L10-L23): `afterPut` = `0x2049` includes `COMMAND` (`0x40`) and `SHADER_STORAGE` (`0x2000`); `afterUpload` = `0x224D` also includes `BUFFER_UPDATE` (`0x200`) and `UNIFORM` (`0x4`). |
| 10 | `LayeredLooks` FBO bakes car bodies | Only `CharacterLooks` and `CorpseCapture` populate `DrawLooks` for this path. |
| 11 | All units `>= 32` fail | `ModelPass` assigns `uTextures` to `64..79`. [TESTER-CLAIM] Regular models and wheels remain visible on A750. |
| 12 | `FLAG_SOLID_FLOOR` discards floors | `lib/mesh_vertex.glsl:148-156` adjusts depth; `lib/sample_sprite_body.glsl:29-31` sets alpha to `1.0` when `own >= 0.3`. Non-baked floors use the same `sampleSprite` path as `Tiles2x` (`gbuffer.frag:78-83`). |
| 13 | Windows always compresses the packs differently | `Core` defaults `textureCompression` to `false`. Normally `GameWindow.mainThreadInit` copies that setting to `TextureID.useCompression`. With compression off, `enter()` requests `GL_RGBA` for both packs; with it on, `enter()` clears the bit for `Tiles2x.floor`. `Onboarding#makeChangesAndQuit` can enable compression in `options.ini`. |

## [GLSL-VERIFIED] Original shader findings

**Viewpoint `0.1.7.2`, `glass_water.comp:339-343`.** In `merge()`, a zero list entry makes `imageLoad(uLists, ...).r - 1u` wrap to `0xFFFFFFFF`. The shader reads `drops[j]` unchecked and can then call `atomicAdd(taken[j], ...)` at line 351. The fragment path skips `i < 0` (`lib/glass_water.glsl:235-239`). A zero entry during a live dispatch remains unconfirmed.

**`glass_water.comp:249-258`.** `wipe()` visits `(2*reach+1)^2` cells with `reach = int(ceil(d.size.x / 0.002))` (`lib/glass_water_grid.glsl:17`). It neither checks for non-finite sizes nor caps the radius.

## [BYTECODE-VERIFIED] Original draw and hook behavior

**Viewpoint MDI.** Stock `FrameStream.put` and `write` upload with `glBufferSubData` on `GL_COPY_WRITE_BUFFER` without an explicit memory barrier. All four indexed MDI sites can read commands and other data from different ranges of the same buffer. BCI denotes the bytecode offset of the MDI call.

| Method | BCI | Other `FrameStream` reads |
|---|---:|---|
| `MeshArena#multiDraw` | 21 | World surfaces: VBO binding `6` for records. |
| `ModelBatches#issue` | 201 | Models and vehicles: VBO `6` for instances, SSBO `8/9` for palettes and records. |
| `PackDraws#multiDraw` | 176 | Packed models including 3D doors: VBO `9`, `divisor=1073741824`, TBO unit `89`. |
| `ShellArena#issue` | 185 | Distant buildings: VBO `6`, TBO unit `94`. |

**ArcFrame `1.1.1`.** On wrap, [FrameStreamSync](https://github.com/xhthc/arcframe/blob/92e4a2e8c7a5ec0bd10d4402f13ee6354a0c7b25/mod/src/viewpoint_arc017/FrameStreamSync.java#L203-L245) normally waits only for the `N-3` fence. The accumulated byte count can select `N-2` or `N-1`. After waiting for `N-3`, newer work may still be in flight at `offset=0` reuse, including `BakedPoseGpu.expand` writes to the palette range (`baked_poses.comp:11,20-28`). Range overlap at the first wrap is unproven.

**ZombieBuddy `2.3.4`.** `PatchEngine#applyPatches` adds the first matching already-loaded class to `advLoadedClasses`, then exits the loop at BCI `646` (`goto 652`, Java line 208). This matters only if Viewpoint targets load before ArcFrame registers advice.

## [HYPOTHESIS] Remaining causes and safe checks

**Earlier full-PC freeze.** The stable 1.1.2 sessions do not isolate the cause. Both early buffer reuse and invalid water compute accesses remain plausible. Do not remove individual guards to reproduce the hang.

**Indirect reads.** An MDI flush hazard in `igxehpgicd64.dll` could explain the earlier missing draws. The A580 results closed the `Direct` versus `Dedicated BO` test plan in 1.1.7. The driver hypothesis remains unproven. If car bodies disappear again, check the capture for `selected > 0`, valid SSBO ranges and intact commands.

**Texture copies.** Modern walls and floors rendered on the A750 with compression enabled. Reserve `textureCompression=false` for a regression where surfaces disappear again. Check `Tiles2x` and `Tiles2x.floor` formats separately. `WallBaker` and `FloorBaker` generate mipmaps on RGBA8 scratch textures, then copy each level to `WallArray` or `FloorSlices` via `glCopyImageSubData` (`2D -> 2D_ARRAY`). Compare matching `4x4` regions with `glGetTextureSubImage` before and after the copy. `gfxGenMipMapUtility` is a driver string; its involvement is unproven.
