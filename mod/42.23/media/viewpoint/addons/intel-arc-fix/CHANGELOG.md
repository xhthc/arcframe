## ArcFrame 1.1.1

Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4

### Still open in 1.1.1

**Intel Arc A750/A770 (Alchemist): no rendering fix. If your PC froze, needed a forced reboot or lost video output, do not repeat the test.**

- The whole PC can freeze about 10 seconds into 3D. Clean A750 captures place the freeze near the first `FrameStream` wrap (`wraps=1`). It persisted at 4K and 1080p and with changes to XeSS and sun shadows. A770 users report similar freezes. The cause remains unknown.
- Walls, floors and ceilings can disappear. With `igxehpgicd64.dll`, most G-buffer samples were already empty before lighting, even with valid `uFloorPages` bindings and `glError=0x0`.
- Vehicle bodies remain unverified. No clean A750/A770 capture with Viewpoint 0.1.7.2 and ArcFrame has shown a car in view (`selected > 0`).
- We haven't tested 1.1.1 on Alchemist. This release includes no B580 shader optimizations for `Default` or `Vivid`.

### Fixed in 1.1.1

- `Patch_ViewpointStartup` now matches the `String[]` argument of `viewpoint.Main.main(String[])` in ZombieBuddy 2.3.4. If ArcFrame loads first, the hook retries the Viewpoint SHA-256 check at startup.
- `ShaderFix` upgrades Iris tessellation shaders with bare `#version 330` or `#version 330 compatibility` to GLSL 400. It preserves the profile and leading whitespace and removes the tessellation `#extension` only once the header specifies a valid 400 version.
- `ArcBridge` reads settings on the render thread through the volatile `SettingsHub.visible` snapshot and `HostSettings.luaValue`. It avoids the unsynchronized `SettingsHub.open` map (`LinkedHashMap`) and retries after a delay on transient errors.
- `ArcBarriers`, `FrameStreamSync` and `ArcConfig` contain LWJGL exceptions within the failed hook group. FrameStream failures show `INACTIVE`, barrier failures `DEGRADED`. These exceptions no longer reach `SceneDrawer.guarded()` and shut down 3D. FrameStream clears each slot immediately after `glDeleteSync`, rejects `0L` fences, retires handles when sync is off and checks `layoutFailed` before using cached fields.
- `Patch_ContextMenuNullSprite` replaces `ThreadLocal` with a separate `@Patch.Local` for each call. The exit hook (`onThrowable = Throwable.class`) restores the sprite name even on nested calls and exceptions.
- `ArcConfig` honors `-cachedir` at startup. Like Viewpoint's `LiveSettings`, it reads `ZomboidFileSystem.instance.getCacheDir()` and falls back to `user.home/Zomboid`.
- `Patch_ArcFrameStatusRow` skips unsupported Viewpoint hashes. `Patch_ArcFrameToast` resets the hook baseline and conflict cache on leaving 3D. Non-Arc GPUs show `BYPASSED (GL)`.
- After a multiplayer Lua 5.1 reset, `ViewpointArcB580_Options.lua` keeps existing settings if a read is incomplete and reads `enabled` once. `WindowsGpu` and `GpuTelemetry` close failed Windows PDH queries and recreate them after a delay.
- `ReportState` saves `completedWaits`, `totalWait`, `maxWait`, `waitSummary`, GPU capabilities and `Failed GL groups` at capture time for the asynchronous TXT writer. `Ring Wraps` counts actual wraps separately from completed waits. `CascadeProbe`, `SurfaceProbe` and `VehicleProbe` drain GL errors by operation and flag truncated checks as `partial`.

Offline: 11/11 Java smoke classes (12 runs), 19/19 methods woven by ZombieBuddy, Lua 5.1 passed. Live validation of these fixes on Intel Arc B580: 6 3D captures, 2,223 frames, 6/6 wraps, `glFinish=0/0`.

### Что остаётся открытым в 1.1.1

**Intel Arc A750/A770 (Alchemist): исправлений рендера нет. Если ПК завис, потребовалась принудительная перезагрузка или пропал видеосигнал, не повторяйте тест.**

- Примерно через 10 секунд в 3D может зависнуть вся система. На A750 без сторонних графических патчей это происходило около первого перехода `FrameStream` к началу буфера (`wraps=1`). Смена 4K на 1080p, настроек XeSS и солнечных теней не помогла. Владельцы A770 сообщают о похожих зависаниях. Причина пока неизвестна.
- Могут пропадать стены, пол и потолок. С `igxehpgicd64.dll` большинство проб G-buffer пусты ещё до расчёта освещения, даже при корректных привязках `uFloorPages` и `glError=0x0`.
- Отрисовку кузовов пока не проверили. Нет чистого захвата на A750/A770 с Viewpoint 0.1.7.2 и ArcFrame, где машина попала в кадр (`selected > 0`).
- Версию 1.1.1 на Alchemist пока не проверяли. Оптимизация шейдеров B580 (`Default` и `Vivid`) в релиз не вошла.

### Что исправили в 1.1.1

- ZombieBuddy 2.3.4 теперь сопоставляет аргумент `String[]` в `viewpoint.Main.main(String[])` с хуком `Patch_ViewpointStartup`. Если ArcFrame загрузился первым, хук повторно проверяет SHA-256 при запуске Viewpoint.
- `ShaderFix` переводит шейдеры тесселяции Iris с `#version 330` без профиля и с `#version 330 compatibility` на GLSL 400. Профиль и начальные пробелы сохраняются. Патч убирает `#extension` для тесселяции только при корректном заголовке версии 400.
- В потоке рендера `ArcBridge` читает настройки через volatile-снимок `SettingsHub.visible` и `HostSettings.luaValue`. Он больше не обращается к несинхронизированной `SettingsHub.open` (`LinkedHashMap`). После временной ошибки чтение возобновляется с задержкой.
- При исключении LWJGL `ArcBarriers`, `FrameStreamSync` и `ArcConfig` отключают только группу, в которой произошёл сбой. Для FrameStream появляется статус `INACTIVE`, для барьеров `DEGRADED`. Исключение больше не доходит до `SceneDrawer.guarded()`, и 3D продолжает работать. FrameStream очищает слот сразу после `glDeleteSync`, отклоняет фенсы со значением `0L`, освобождает их при отключении синхронизации и проверяет `layoutFailed` до обращения к кэшу полей.
- В `Patch_ContextMenuNullSprite` каждый вызов хранит спрайт в `@Patch.Local` вместо `ThreadLocal`. Хук выхода с `onThrowable = Throwable.class` восстанавливает имя спрайта и при вложенных вызовах, и при исключениях.
- `ArcConfig` учитывает `-cachedir` при запуске. Как и `LiveSettings` в Viewpoint, он берёт путь из `ZomboidFileSystem.instance.getCacheDir()`. Запасной путь: `user.home/Zomboid`.
- `Patch_ArcFrameStatusRow` пропускает неподдерживаемые SHA-256 Viewpoint. При выходе из 3D `Patch_ArcFrameToast` сбрасывает точку отсчёта срабатываний хуков и кэш конфликтов. Для карт других семейств статус показывает `BYPASSED (GL)`.
- После сброса Lua 5.1 в мультиплеере `ViewpointArcB580_Options.lua` сохраняет прежние настройки при неполном чтении и читает `enabled` один раз. `WindowsGpu` и `GpuTelemetry` закрывают сбойные запросы Windows PDH и создают их заново после паузы.
- Для асинхронной записи TXT `ReportState` фиксирует `completedWaits`, `totalWait`, `maxWait`, `waitSummary`, возможности GPU и `Failed GL groups` в момент захвата. `Ring Wraps` отдельно показывает число переходов к началу буфера и число завершённых ожиданий. `CascadeProbe`, `SurfaceProbe` и `VehicleProbe` считывают ошибки GL по операциям и помечают неполные проверки как `partial`.

Офлайн прошли 11/11 классов Java-тестов (12 запусков) и тест Lua 5.1. ZombieBuddy внедрил хуки в 19/19 методов. В игре на Intel Arc B580 проверили эти исправления в 3D: 6 захватов, 2 223 кадра, 6/6 переходов к началу буфера, `glFinish=0/0`.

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
