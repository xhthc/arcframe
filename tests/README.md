# ArcFrame offline tests

The build script runs `FrameIntervalsSmoke` (sample window, percentiles and pauses), `CompatibilitySmoke` (game versions and Viewpoint hashes), `GpuDiagnosticsSmoke` (Arc families, engine aggregation and memory readings), `PatchStatusSmoke` (hook counters, entry, bypass, conflict and error priority), `PanelSmoke` (Viewpoint API test doubles, five tabs, live readings without Lua and the telemetry switch) and `StatusToastSmoke` (four-second lifetime, re-entry and delayed hooks). They run without the game, OpenGL context or Windows counters.

`LoadOrderSmoke` uses isolated class loaders to check both JAR orders. It calls the startup advice directly and never runs Viewpoint’s main method. `ReportSmoke` exercises the asynchronous TXT export in the build directory with synthetic GPU readings, missing and stale counters, test class resources and a simulated ImGui wrapper. The wrapper models the case where no current context remains after approval. It cannot verify native behavior. The test doubles in `fixtures/` stay outside both shipped JARs.

Run `lua tests/SettingsSyncSmoke.lua` from the repository root with Lua 5.1 to check the optional settings sync, its polling interval and the missing bridge case.

## One-frame checks

Run `scripts/build.ps1` in a disposable copy of `mod`, `assets`, `scripts` and `tests`, including untracked files. Use the pinned game 42.23.0, Viewpoint 0.1.7.2 and ZombieBuddy 2.3.4 JARs with JDK 25. This replaces the ZIP in that copy. Lua is a separate check.

- `PanelSmoke` parses the packaged schema with Viewpoint, instantiates its `HostPage`, dispatches presses, refreshes the status and counts actual files. It also checks saved ON/OFF, concurrent polling, missing directory and retry. The current schema omits `dumpReport` because HostPage publishes unused keys. `build/legacy/settings.properties` is the alternative schema for hosts with `value` and `onChange` but no `button`. Its listener is tested with a simulated older API. Keep that file out of the 0.1.7.2 package.
- `OneFrameCaptureSmoke` runs in a separate JVM with recording GL doubles, a simulated render thread and synthetic Viewpoint fields. It exercises timeouts and races, ABI gates, Iris, readback failure and restoration, cascades, pre-MDI inputs, fence and wrap behavior, shader resources, timing, memory and privacy. Labeled examples are under `build/work-*/capture/{complete,partial,2D,timeout}.txt`.
- `HookAbiSmoke` uses a test-only instrumentation agent to let ZombieBuddy convert its annotations, applies the installed patch engine to in-memory class bytes and checks the resulting call sites. It checks all three existing `put` barriers, the guarded `IntBuffer` observer, public access, the Viewpoint scanner and add-on class references including lambda targets. No game classes are replaced in a running client. The agent and test fixtures stay out of both shipped JARs.

First verify delivery on B580 in 2D, then in a stable daylight scene with a wall, floor and vehicle. Check the filename, one new TXT per request, `stateRestored`, both GL boundaries and `samplePoint=VehiclePass.material.exit`. Check the next ordinary frame and an empty scene. Record any missing measurements before comparing A750/A770. Stop on any system failure; never repeat a crash, reboot or display-loss scenario.

For an in-game check, join a server without ArcFrame in its mod list. Open the GPU tab after joining and verify the adapter and status remain visible. Check the four-second notification on 3D entry. Toggle telemetry on, wait for two samples, then turn it off with logging enabled. Check the next summary for `GPU telemetry off`.
