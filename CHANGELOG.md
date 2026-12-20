# ArcFrame 1.1.3

[v1.1.3-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.3-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [По-русски](README_RU.md#что-нового-в-113)

## Vehicle shaders on Alchemist

Visok compared 4K XeSS presets on his Arc A750 (driver `32.0.101.9261`). Both runs drew the same geometry: 5 multi-draws and 0.03 M triangles. The drop in GPU time at lower internal resolution identified a bottleneck in vehicle fragment shading.

| GPU pass | Ultra Quality | Ultra Performance |
|---|---:|---:|
| `models` | 87.29 ms | 29.58 ms |
| `glass models` | 159.00 ms | 51.76 ms |

Both runs predate the new shader. **Its effect on A750 frame times is still unknown.** On a stable A750, please send [one-click reports](README.md#diagnostics) for `Off` and `Full` at the same camera angle and XeSS preset. Never repeat a test that froze the PC, forced a reboot or cut video output.

The panel now has 5 tabs and 27 settings. Open **Shaders > [Alchemist only] Vehicle shader**. Reload shaders or restart after changing it. `-Darcframe.alchemistVehicleShader=full|early_z|off` overrides the menu.

- `Early-Z` adds `layout(early_fragment_tests) in;` only to `vehicle_glass.frag`, where depth writes are disabled.
- `Full` (Alchemist default) includes Early-Z. ArcFrame checks the SHA-256 of both fragment sources and `lib/vehicle.glsl` before rewriting the body and glass passes. A quarter-grid decoder cuts zone checks from 51 to 5. It removes `ZONES[27]`, `GUARDS[4]`, zone matrices and up to 48 dot products. The shader uses constant indices, skips zero-weight HSV, rust, damage and blood work, and uses `textureGrad` for conditional samples.
- `Off` keeps the original shaders. ArcFrame skips modified sources. The default B580 path made 0 vehicle rewrites.

Offline on B580, driver `32.0.101.9261` compiled 60/60 variants across five built-in packs. All 786,432 synthetic test pixels matched between `Off` and `Full` in the default pack (RGBA8 body, RGBA16F glass).

## Draw modes and diagnostics

- **Barriers & Sync > [Alchemist only] Indirect mode** switches live between `Direct` (default), `Dedicated BO` (separate command buffer) and `Stock` (Viewpoint). No restart required. `-Darcframe.alchemistIndirect=direct|dedicated_bo|stock` takes precedence. `ModelBatches#issue` detaches the private VBO from binding 6 in `finally`. Offline tests measured 0 B per million warmed hook calls per mode and 0 replacement GL calls on Battlemage.
- **Diagnostics > Capture & export report** adds `[Viewpoint GPU Parts]` to the TXT in one click. The report writer reads the latest 10-second sample from `Profile.report()` without locking. It works with `profiler.serve=false` and `-debug` off, converts decimal commas to points and adds no work to the render loop.
- Fixed false `WARNING: 0 hits: FrameBetween.frame` messages during loading (`FP.ahead`), in isometric view (`frame(false)`), in multiplayer (`GameClient.client` or `GameServer.server`) and when FrameBetween is off. The console and TXT omit `inactive in current mode` if the hook has hits.
- Periodic `[ArcFrame][DEBUG]` lines on Alchemist include `alchemistIndirect=... rot=... waitMax=...ms` and any disabled sites. The Battlemage format stays the same.

Thanks to **Visok** for testing Modern graphics and 3D packs on his A750, sending reports and Windows Event Logs, and measuring VRAM use and the slowdown near cars. His XeSS comparison guided the vehicle shader changes.

## Earlier releases

The [packaged changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md) includes English and Russian notes and the original entries for [1.1.2](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-112), [1.1.1](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-111), [1.1.0](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-110) and older versions.
