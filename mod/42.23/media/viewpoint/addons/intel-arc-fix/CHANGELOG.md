## ArcFrame 1.1.0

Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4

1.1.0 adds GPU diagnostics and one-frame capture for testing on Intel Arc cards. It includes no rendering fixes for Alchemist (A750/A770) yet. Missing car bodies, walls, floors and ceilings remain open pending clean 1.1.0 reports without other rendering patches.

- Diagnostics → Capture & export report saves one TXT and shows the filename or the reason it failed. In 3D it records one frame, including CPU timings and FrameStream waits. In 2D it saves a basic report. A capture can briefly stall the frame and consumes GL error flags.
- Surface checks sample the G-buffer, inspect three shadow cascade FBOs and record wall and floor bindings separately on texture unit 41. Vehicle checks record buffer bindings and validate up to 16 indirect commands across up to eight runs on the CPU.
- Free slots in FloorSlices now count as free. They no longer trigger a false `partial` report. The header, pass counts and per-patch counters use the same snapshot, even if another frame starts before the file is written.
- Each tab shows patch status. A four-second notification appears on entering 3D. Turn it off in General. The panel reads the Java patch directly, so it can work without the client Lua script.
- The GPU tab identifies the Intel Arc model and series. Optional Windows PDH telemetry shows dedicated VRAM, busiest-engine load and peaks for the adapter and the game. It defaults to off. Export uses cached readings.
- Diagnostics → Build SHA shows the version and the first 12 digits of the loaded patch JAR's SHA-256.
- FrameStreamSync attempts the `glFinish` fallback only once per failed wait, even if it throws. AddonSync reads settings as a group. A `ConcurrentModificationException` leaves the previous settings intact until the next sync.
- ArcFrame warns when it finds ArcPatch, StreamFix or ArsOpenGLFix on the classpath. The warning doesn't disable any patch.
- If ZombieBuddy loads ArcFrame first, ArcFrame retries the Viewpoint SHA-256 check at Viewpoint startup. Missing classes, unreadable hashes and mismatches have separate status messages.

An earlier preview exported 2D and 3D reports on B580 (Windows driver 32.0.101.9261). Active sun shadows and the panel after a multiplayer Lua reset still need in-game checks.

## 2026-12-17 — Project Zomboid 42.23.0 preview

- Tested in-game on Intel Arc B580 (driver 32.0.101.9261) with Project Zomboid 42.23.0 (bda9fe80f6), Project Viewpoint 0.1.7.2 and ZombieBuddy 2.3.4. Intel Arc A750 is unverified.
- Added the exact Viewpoint 0.1.7.2 JAR to the allowlist. The previously checked 0.1.7.1 JAR remains accepted. Unknown JARs stay inactive.
- The Workshop package now contains only the 42.23 folder and shared metadata. Support for 42.22.2 has ended. The previous 42.22.2 release is archived on GitHub.

## ArcFrame 1.0.0

- Start ArcFrame's standalone GitHub version history at 1.0.0.
- Add the ArcFrame icon and cover. Rendering fixes and configuration are unchanged from the 2.5.2 baseline.
- Existing mod and add-on IDs are unchanged.


## 2.5.2 - Remove legacy indoor halo suppression

- Removed the broad indoor halo rewrites and their Shaders toggle. Existing saved keys are ignored; stock Viewpoint indoor scattering is restored.
- Retained a compatibility signal for optional Viewpoint Light Fix 0.1.0. No changes to XeSS, GL sync/barriers, Arc Safe or BakedPoses behavior.

## 2.5.1 — Stability candidate
- Keep a bounded CPU world-frame interval window and worker-side p95/p99. Report completed long gaps, latest phase, existing fence outcomes and glFinish entered/returned with no new GL synchronization.
- Validate the pooled BakedPoses model layout before reusing cached skin indices; preserve stable slots and invalidate after an interrupted result. No animation palette writes.
- Add a restart-only legacy indoor halo switch (default on). Turning it off disables only the legacy wide rewrite and permits the standalone Light Fix handshake. No change to the XeSS or GL barrier policy.

## 2.5.0 — Stability candidate (PZ 42.22.2 / Viewpoint 0.1.7)
- Guard Viewpoint FrameBetween during normal Arc operation without writing the upstream sticky failure flag.
- Offer an opt-in, restart-only Arc Safe preset that disables FrameBetween and FSR Frame Generation for the process. It leaves XeSS Native AA and saved Viewpoint settings alone.
- Show the original Intel Arc warning by default with fresh settings. Existing explicit warning preference is preserved.
- Report actual JAR SHA-256, driver build when advertised, last coarse render phase, and FrameStream wait outcomes. Summary and uniquely named manual reports use a worker, with no added GL calls or changes to waits/barrier masks.
- Align package metadata and both JAR manifest versions. No shader, Vulkan interop, or skinning cache changes.

## 2.0.3
- Added ZombieBuddy cryptographic ZBS signature support (`Viewpoint_ArcB580_017.jar.zbs`) for verified author identity.
- Added missing Intel Arc GL synchronization barriers on `FloorPlan.write` (`uFloorPlan` 3D texture), `LampLists.upload` (SSBO), and `FrameGeneration.generate` (OpenGL <-> Vulkan FSR 3 Frame Generation handoff).
- Optimized hot-path `FrameStream.put` barrier mask (~78x/frame) by removing redundant `UNIFORM` and `BUFFER_UPDATE` flushes while preserving all active VBO/TBO/Indirect/SSBO barriers.

## 2.0.2
- Fixed native LWJGL abort on `MainThread` when `dumpReport=true` was persisted from a prior session (`ArcGpu.hasCurrentGlContext()` guard via `GL.getCapabilities()` + `GLFW.glfwGetCurrentContext()`).
- Added live `Point-light halo glow (0-100%)` slider in the General tab (`Tuning.lampHalo` / `Tuning.airLampHalo`).

## 2.0.1
- Marked 5 early-loaded patches with `warmUp = true` and verified 35/35 patches load with zero stack traces.

## 2.0.0
- Added native Viewpoint 0.1.7 Addon settings menu (Options > Advanced > Addons > Intel Arc Fix & Diagnostics).
- Added Intel Arc GPU auto-detection (safe to include in shared collections; auto-bypasses GL barriers on NVIDIA/AMD).
- Added live per-subsystem toggles for every barrier group (FrameStream, Shadows, Car Lamps, Sky/Clouds, World, Post/XeSS).
- Added per-patch debug telemetry logging with scope filter and one-click diagnostic report export (Zomboid/viewpoint-arc-report.txt).
