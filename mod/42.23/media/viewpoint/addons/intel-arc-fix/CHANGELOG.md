## ArcFrame 1.1.7

[v1.1.7-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.7-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский-117)

Build SHA: `1.1.7 · cc17739256c1`

**ArcFrame 1.1.7 is the final release for Viewpoint 0.1.7.2 on OpenGL.** Active support ends here. We have no further OpenGL fixes or features planned. Players reported stable play on B580 and on A750 and A580 with `Direct`.

On December 21, 2026, Viewpoint developer nark announced on Discord that an experimental Vulkan renderer will replace the OpenGL `Modern` renderer in Viewpoint alpha 0.2. Development is on hold until then. Once alpha 0.2 ships, we'll test it on Intel Arc and update ArcFrame if needed. If Vulkan fixes the issues, we'll retire the patch.

- We removed experimental `Dedicated BO` after [Joseph's A580 tests](https://github.com/xhthc/arcframe/issues/4). He saw distorted geometry with that mode and none with `Direct`. Alchemist now offers `Direct` (default) and `Stock`.
- ArcFrame automatically maps `dedicated_bo` to `direct` when loading saved settings, reading the JVM override or syncing settings during play.
- **Clothing source** and the Diagnostics TXT now show the current `skipInvisibleLayers` selection as `requested`. If it differs from the startup value, both show `restart required`. The shader still uses the startup value.
- **Vehicle source** fits Viewpoint's 200-character limit even when both body and glass show `LAST OBSERVED`. The restart notice stays visible. The TXT keeps the full details.

### Русский (1.1.7)

**ArcFrame 1.1.7 — последняя версия для Viewpoint 0.1.7.2 на OpenGL.** Поддержку этой ветки завершаем. Новых исправлений и функций для OpenGL не планируем. По отзывам игроков, игра работала стабильно на B580, а также на A750 и A580 в режиме `Direct`.

21 декабря 2026 года разработчик Viewpoint nark сообщил в Discord, что в Viewpoint alpha 0.2 экспериментальный рендерер на Vulkan заменит `Modern` на OpenGL. До выхода alpha 0.2 приостанавливаем разработку. Затем проверим, как игра работает на Intel Arc. Если проблемы останутся, обновим ArcFrame. Если Vulkan их устранит, завершим работу над патчем.

- Убрали экспериментальный режим `Dedicated BO`. [В тестах на A580](https://github.com/xhthc/arcframe/issues/4) Joseph заметил искажения геометрии в этом режиме. С `Direct` искажений не было. На Alchemist остались `Direct` (по умолчанию) и `Stock`.
- ArcFrame автоматически заменяет `dedicated_bo` на `direct`, когда читает сохранённые настройки или параметр JVM, а также при синхронизации во время игры.
- В строке **Clothing source** и в отчёте TXT поле `requested` теперь показывает текущее значение `skipInvisibleLayers`. Если оно отличается от значения при запуске, появляется `restart required`. Шейдер по-прежнему использует значение на момент запуска игры.
- Строка **Vehicle source** укладывается в 200 символов, даже когда у кузова и стёкол стоит `LAST OBSERVED`. Предупреждение о перезапуске видно целиком. В TXT остались все подробности.

## ArcFrame 1.1.6

[v1.1.6-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.6-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский-116)

Build SHA: `1.1.6 · cd5ad88b46c6`

- `Direct` stays the Alchemist default. In [Issue #4](https://github.com/xhthc/arcframe/issues/4), switching to `Dedicated BO` on an A580 in 1.1.5 raised p95 frame time nearly sixfold, from 65.6 to 389–395 ms. To avoid overwriting commands still in use, `glBufferSubData` now writes to separate ranges instead of always starting at offset 0. Mesh, Slots, Models, Packs and Shells share a three-slot ring (initially 3 × 16,384 commands, 20-byte stride, 960 KiB). ArcFrame checks the next slot's fence with `timeout=0` and orphans the buffer if the slot is busy or the check fails. `Dedicated BO` remains experimental pending in-game A/B tests on A580 and A750.
- `[Viewpoint Scene Counters]` separates the 10-second lamp and shell statistics from live profile fields and captured scene inputs. The TXT includes `lamp lists`, `lamp shadows`, `shell blocks`, `bandVertices`, `lightCount` and `lampShadowCount`.
- Shader status now identifies the pack generation. `APPLIED` confirms a text replacement in the current generation. `LAST OBSERVED` shows when ArcFrame last read a source the pack reused. `NOT SEEN` means ArcFrame hasn't seen that source for this pack.
- Switching indirect modes resets `FrameIntervals`. The TXT and debug log show the mode and sample count (`n/256`) so the previous mode can't skew p95.
- Five Shaders rows share one cached `verification(false)` snapshot. TXT export still takes a fresh snapshot.
- General and the TXT warn that Frame Generation can use an extra 1.5–2 GiB of VRAM on 8 GB cards. To save memory, disable FG or enable Arc Safe and restart.

If the game is stable, compare both modes in the same scene. Return to `Direct` if performance drops, vehicles disappear or the image flickers.

### Русский (1.1.6)

- На Alchemist по умолчанию выбран `Direct`. В [отчёте по A580 № 4](https://github.com/xhthc/arcframe/issues/4) при переходе на `Dedicated BO` в 1.1.5 время кадра по p95 выросло почти в шесть раз: с 65,6 до 389–395 мс. В 1.1.5 `glBufferSubData` каждый раз писал со смещения 0 и мог затронуть команды, которые GPU ещё читал. Теперь Mesh, Slots, Models, Packs и Shells пишут в разные участки кольцевого буфера. Начальный размер 960 КиБ: 3 слота по 16 384 команды с шагом 20 байт. ArcFrame проверяет сигнал GPU для следующего слота с `timeout=0`. Если слот занят или проверка не удалась, драйвер получает запрос на новое хранилище (orphaning). Режим пока экспериментальный. Ждём сравнения с `Direct` в игре на A580 и A750.
- В разделе `[Viewpoint Scene Counters]` сводка за 10 секунд отделена от показаний на момент экспорта и данных захваченного кадра. В TXT видны `lamp lists`, `lamp shadows`, `shell blocks`, `bandVertices`, `lightCount` и `lampShadowCount`.
- Статус шейдера зависит от поколения пакета. `APPLIED` подтверждает замену текста в текущем поколении. Если пакет повторно использовал исходник, `LAST OBSERVED` показывает, когда ArcFrame в последний раз его читал. `NOT SEEN` означает, что для этого пакета ArcFrame ещё не видел исходник.
- При смене режима `FrameIntervals` начинает отсчёт заново. В TXT и журнале отладки видны режим и число интервалов (`n/256`). Замеры из прошлого режима больше не влияют на p95.
- Пять строк вкладки Shaders используют общий снимок `verification(false)` из кэша. При экспорте TXT ArcFrame каждый раз собирает свежие данные.
- Вкладка General и отчёт TXT предупреждают, что на картах с 8 ГБ генерация кадров может занять ещё 1,5–2 ГиБ видеопамяти. Чтобы освободить память, отключите генерацию кадров или включите Arc Safe и перезапустите игру.

Если игра стабильна, сравните оба режима в одной сцене. Если частота кадров упала, пропали машины или мерцает изображение, вернитесь к `Direct`.

## ArcFrame 1.1.5

[v1.1.5-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.5-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4

Build SHA: `1.1.5 · 3f48684c309d`

### Changed

- General (16 settings) shows **Detected GPU**, the active profile and shared controls, including **Skip invisible clothing**. Alchemist (A-Series) has 4 settings, including **Indirect mode** and **Vehicle shader**. Battlemage (B-Series) has 1. The other family's Profile row says `manual override`. Shaders has 3 shared fixes. Diagnostics has 4 logging and telemetry settings, GPU readings and TXT export.
- All 28 keys and defaults from 1.1.4 still work. The client Lua script is unchanged. ArcFrame accepts the December 15 and 20 builds of Viewpoint 0.1.7.2.
- If ArcFrame doesn't recognize `Viewpoint.jar`, it stays inactive and immediately logs one `VIEWPOINT_UNSUPPORTED` line with the full SHA-256 and version numbers. If Viewpoint supports buttons, use **Diagnostics > Copy fingerprint** to share it without capturing a frame. The line also appears in the TXT.
- Shaders and the TXT identify the selected pack. `pattern mismatch` means the expected code is missing, `SHA mismatch` means the source differs from the checked file, and `verification unavailable` means ArcFrame couldn't check it. Switching packs clears the old warnings.

### Fixed

The 19 fixes cover draw failures, GL state and races between threads. FrameStream uses the same allocation path for reserve and grow even if settings change mid-frame. Failed model and pack draws release their bindings. After a readback failure, ArcFrame restores the read buffer on the original framebuffer. Late polls no longer overwrite newer settings. We also fixed stale GPU samples, cached poses and vehicle data from earlier captures.

### Русский (1.1.5)

Сборка: `1.1.5 · 3f48684c309d`. Подходят обе сборки Viewpoint 0.1.7.2: от 15 и 20 декабря.

#### Настройки и диагностика

- На вкладке General (16 настроек) строка **Detected GPU** показывает видеокарту и профиль. Сюда же перенесли **Skip invisible clothing**. В Alchemist (A-Series) 4 настройки, включая **Indirect mode** и **Vehicle shader**. В Battlemage (B-Series) одна настройка. На вкладке другого семейства в строке Profile видна пометка `manual override`. В Shaders остались 3 общие настройки шейдеров. В Diagnostics собраны 4 настройки журнала и телеметрии, показания GPU и экспорт TXT.
- Все 28 ключей и значения по умолчанию из 1.1.4 сохранены. Клиентский скрипт Lua не изменился.
- Если ArcFrame не распознал `Viewpoint.jar`, патч остаётся неактивным и сразу пишет в журнал одну строку `VIEWPOINT_UNSUPPORTED` с полным SHA-256 и версиями. Если Viewpoint поддерживает кнопки, строку можно скопировать через **Diagnostics > Copy fingerprint** без захвата кадра. Отпечаток есть и в TXT.
- На вкладке Shaders и в TXT указаны пакет и причина пропуска правки. `pattern mismatch` означает, что в коде нет нужного фрагмента, `SHA mismatch` указывает на отличие от проверенного файла, а `verification unavailable` означает, что проверить исходник не удалось. При смене пакета старые предупреждения исчезают.

#### Исправления

Исправили 19 ошибок отрисовки, восстановления состояния GL и синхронизации потоков. Если настройки меняются посреди кадра, FrameStream сохраняет выбранный способ выделения памяти до конца операции. После сбоя отрисовки моделей или пакетов ArcFrame снимает привязки GL, а после ошибки чтения пикселей восстанавливает буфер чтения у нужного FBO. Запоздалый опрос больше не затирает новые настройки. Исправили ошибки, из-за которых устаревали показания GPU и записи кэша поз, а данные машин попадали в следующий захват.

## ArcFrame 1.1.4

- Supports the December 15 and 20 builds of Viewpoint 0.1.7.2.
- Alchemist: guards buffer rotation and allocation failures. TXT reports separate draw submissions, commands and upload bytes by mode.
- Reports follow the game cache directory. Shader status shows requested settings and observed source changes.
- Shaders > Experimental: skip invisible clothing layers. Off by default. Restart after changing this or the vehicle shader.

### Русский

- Поддерживаются обе сборки Viewpoint 0.1.7.2: от 15 и 20 декабря.
- Если на Alchemist не удаётся сменить буфер, запись продолжается в текущий. Если во время отрисовки не удаётся зарезервировать место, кадр прерывается. В TXT у каждого режима свои счётчики: вызовы отрисовки, команды, загрузки и объём данных в байтах.
- Отчёты сохраняются в папку кэша игры. На вкладке Shaders и в TXT можно сравнить выбранные настройки с изменениями в шейдерах машин и одежды активного пакета.
- В разделе Shaders > Experimental можно включить пропуск невидимых слоёв одежды. По умолчанию он выключен. После смены этой настройки или шейдера машин перезапустите игру.

## ArcFrame 1.1.3

Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · `v1.1.3-pz42.23.0-vp0.1.7.2`

### Vehicle rendering on Alchemist (experimental)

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

Never repeat a test that froze the PC, forced a reboot or cut video output.

The panel has 5 tabs and 27 settings. Under **Shaders > [Alchemist only] Vehicle shader**, choose a mode, then reload shaders or restart. `-Darcframe.alchemistVehicleShader=full|early_z|off` overrides the selection.

- `Early-Z` (`early_z`) adds `layout(early_fragment_tests) in;` only to `vehicle_glass.frag`. The glass pass reads depth with depth writes disabled.
- `Full` (`full`, default on Alchemist) includes Early-Z. For the body and glass passes, ArcFrame checks the fragment source and `lib/vehicle.glsl` against pinned SHA-256 hashes. The quarter-grid decoder uses 5 zone checks instead of 51. It removes `ZONES[27]`, `GUARDS[4]`, zone matrices and up to 48 dot products. It uses only constant indices, skips zero-weight HSV, rust, damage and blood work, and uses `textureGrad` for conditional samples.
- `Off` keeps the original vehicle shaders. ArcFrame leaves unmatched sources alone. The default B580 path made 0 vehicle rewrites.

Offline on B580, driver `32.0.101.9261` compiled 60/60 shader variants across five built-in packs. In the default pack, all 786,432 synthetic test pixels matched between `Off` and `Full` (RGBA8 body, RGBA16F glass).

### Draw modes and diagnostics

- **Barriers & Sync > [Alchemist only] Indirect mode** switches live between `Direct` (default), `Dedicated BO` (separate command buffer) and `Stock` (Viewpoint). No restart required. `-Darcframe.alchemistIndirect=direct|dedicated_bo|stock` takes precedence. `ModelBatches#issue` now detaches its private VBO from binding 6 in `finally`, including on failure. Offline tests measured 0 B allocated per million warmed hook calls per mode and 0 replacement GL calls on Battlemage.
- Click **Diagnostics > Capture & export report** once. The TXT now includes `[Viewpoint GPU Parts]`. The writer reads the latest cached 10-second sample from `Profile.report()` without locking, even with `profiler.serve=false` and `-debug` off. It converts decimal commas to decimal points. The profiler bridge adds no work to the render loop.
- `WARNING: 0 hits: FrameBetween.frame` no longer appears during loading (`FP.ahead`), in isometric view (`frame(false)`), in multiplayer (`GameClient.client` or `GameServer.server`) or with FrameBetween off. The console and TXT omit `inactive in current mode` once the hook has hits. The separate `FrameBetween.taken` check remains.
- On Alchemist, periodic `[ArcFrame][DEBUG]` lines now end with `alchemistIndirect=... rot=... waitMax=...ms` and list disabled sites if any. The Battlemage log format stays the same.

Thanks to **Visok** for testing Modern graphics and 3D packs on his A750, sending reports and Windows Event Logs, and measuring VRAM use. He helped trace the slowdown near cars to the vehicle shaders and checked the result in 1.1.3.

### Машины на Alchemist (экспериментальный режим)

[LIVE-VERIFIED] Visok проверил обе версии на одной Intel Arc A750 (драйвер `32.0.101.9261`), стоя рядом с машиной из базовой игры. Разрешение на выходе 4K, рендер в режиме XeSS Ultra Quality: 2560x1440 (67%).

| Рядом с машиной | 1.1.2 | 1.1.3 · `Full` (по умолчанию) |
|---|---:|---:|
| `models` | 87,29 мс | 0,38 мс |
| `glass models` | 159,00 мс | 0,10 мс |
| Оба прохода | 246,29 мс | 0,48 мс |
| Reflections | Выкл. | Вкл. (3,16 мс) |
| FPS в отчёте | 3 | 48–52 |

В отчёте 1.1.3 за 5 366 кадров: `gpu_total = 18.43 ms`, `P99 = 26.26 ms`, `glError = 0x0`, `maxWait = 0.00 ms`. Кадров дольше 33,33 мс: 0/256. Статус FrameBetween: `OK (active groups)`. Ложное предупреждение `0 hits` исчезло.

По словам Visok, рядом с машинами стабильно держалось 40–60 FPS без подтормаживаний. Машины выглядели так же, как со штатными шейдерами. По его ощущениям, в режиме `Early-Z` частота кадров была чуть ниже, чем в `Full`. Отдельный TXT для `Early-Z` он не снимал.

В отдельном тесте 1.1.2 Visok переключил XeSS с Ultra Quality на Ultra Performance. При тех же 5 вызовах multi-draw и 0,03 млн треугольников время `models` снизилось до 29,58 мс, а `glass models` до 51,76 мс. Это помогло найти причину просадки: GPU тратил слишком много времени на обработку каждого пикселя кузова и стёкол.

Если ПК завис, потребовалась принудительная перезагрузка или пропал видеосигнал, не повторяйте тест.

На панели 5 вкладок и 27 настроек. Выберите режим в **Shaders > [Alchemist only] Vehicle shader** и перезагрузите шейдеры или перезапустите игру. Параметр JVM `-Darcframe.alchemistVehicleShader=full|early_z|off` имеет приоритет.

- `Early-Z` (`early_z`) добавляет `layout(early_fragment_tests) in;` только в `vehicle_glass.frag`. При отрисовке стёкол запись в буфер глубины выключена.
- `Full` (`full`, по умолчанию на Alchemist) включает Early-Z. Для кузова и стёкол ArcFrame сверяет SHA-256 фрагментных шейдеров и `lib/vehicle.glsl`. Определение зоны по сетке с шагом 0,25 требует 5 проверок вместо 51. Убрали `ZONES[27]`, `GUARDS[4]`, матрицы зон и до 48 скалярных произведений. Все индексы постоянные. При нулевом весе шейдер пропускает расчёты HSV, ржавчины, повреждений и крови. Для выборок внутри условий использует `textureGrad`.
- `Off` сохраняет исходные шейдеры машин. При несовпадении хешей ArcFrame оставляет исходники без изменений. На B580 по умолчанию 0 замен шейдеров машин.

Вне игры на B580 драйвер `32.0.101.9261` скомпилировал 60/60 вариантов из пяти встроенных пакетов. При сравнении `Off` и `Full` в пакете по умолчанию совпали все 786 432 пикселя синтетического теста (кузов RGBA8, стёкла RGBA16F).

### Отрисовка и диагностика

- **Barriers & Sync > [Alchemist only] Indirect mode** переключает режим без перезапуска: `Direct` (по умолчанию), `Dedicated BO` (отдельный буфер команд) или `Stock` (код Viewpoint). Приоритет у `-Darcframe.alchemistIndirect=direct|dedicated_bo|stock`. В `ModelBatches#issue` блок `finally` снимает привязку VBO с позиции 6 даже при ошибке. После прогрева тест зафиксировал 0 байт выделений на миллион вызовов хука в каждом режиме. На Battlemage подмен вызовов GL не было.
- Одно нажатие **Diagnostics > Capture & export report** добавляет в TXT раздел `[Viewpoint GPU Parts]`. При записи отчёта ArcFrame без блокировок читает из `Profile.report()` последнюю сводку за 10 секунд, даже при `profiler.serve=false` и без `-debug`. Десятичные запятые заменяет точками. В цикле рендера дополнительной работы нет.
- Убрали ложное `WARNING: 0 hits: FrameBetween.frame` при загрузке (`FP.ahead`), в изометрии (`frame(false)`), в сетевой игре (`GameClient.client` или `GameServer.server`) и при выключенном FrameBetween. Если хук уже срабатывал, в консоли и TXT нет приписки `inactive in current mode`. Проверка `FrameBetween.taken` остаётся отдельной.
- На Alchemist в конце периодических строк `[ArcFrame][DEBUG]` видны `alchemistIndirect=... rot=... waitMax=...ms` и отключённые точки вызова, если они есть. Формат журнала Battlemage прежний.

Спасибо **Visok** за проверку Modern и пакетов 3D-моделей на своей A750, отчёты, журналы событий Windows и замеры расхода VRAM. Он помог найти причину просадки FPS у машин и проверил результат в 1.1.3.

## ArcFrame 1.1.2

Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · `v1.1.2-pz42.23.0-vp0.1.7.2`

### Battlemage (B580 / B570): render thread and frame timing

- [LIVE-VERIFIED] B580 development runs covered 9.5 hours and 667,295 frames, with 811/811 wrap waits completed and `glFinish=0/0`. A separate 1.1.2 run completed 9/9 waits in 5,829 frames. B570 uses the same path. The measurements are from B580.
- At native 1080p on B580, `Upscaler = Off` with `SMAA T2x` avoided the XeSS fence wait. The reported gain was +20-25 FPS depending on the scene. The long run used about 300 MiB less VRAM.
- [VERIFIED] `BakedPoseCache` reuses pose snapshots via `MethodHandle` and `Reference.refersTo`. Warmed allocation on Java 25 fell from 1,032 B/call to 0 B/call. `FrameStreamSync` and `ArcBridge.pollAddonSettings()` cache method handles. Render-only counters avoid atomic read-modify-write operations, `phase()` timestamps run only for logging or capture, and `frameBetweenBlocked` is cached.
- [BYTECODE-VERIFIED] Removed two redundant exit barriers at `LivePoseGpu.receive` and `AirLuts.skyLight`. The `frameStreamPutBarrier` switch stays on by default.
- [VERIFIED] `Performance Snapshot` excludes `OneFrameCapture` frames from gameplay percentiles and spike counts so manual `glReadPixels` stalls no longer skew them.

### Reliability and diagnostics

- [BYTECODE-VERIFIED] `HookAbiSmoke` expanded from 20 to all 77/77 `@Patch` classes (76 Viewpoint/PZ patches and one simulated optional target). It checks reflection contracts for 55 classes, 118 fields and 29 methods against Viewpoint 0.1.7.2 and PZ 42.23.0. ZombieBuddy 2.3.4 can `break` early when matching already loaded classes.
- [VERIFIED] After 120 world frames, the report shows `Runtime hook check: OK` if the expected hooks fired. Otherwise it lists missing hits under `WARNING` and marks the in-game status `DEGRADED`. On Windows, an Intel-only probe lists loaded OpenGL ICDs and file versions, including `igxe2hpgicd64.dll` and `igxehpgicd64.dll` when both are loaded.
- [VERIFIED] ArcFrame recognizes Mesa `BMG G21` and `DG2`. GL barriers default to Windows only (`BYPASSED (GL) - Linux/Mesa`; override: `-Darcframe.allowNonWindowsGl=true`). `ArcDiagnostics.safe()` preserves `/` and `:`. `ArcSafe` respects the master `enabled` switch.
- [VERIFIED] A-series status is `EXPERIMENTAL`. Only Battlemage (`B`/`XE2`) can suppress `UnsupportedGraphics`. The five tabs label settings `[Battlemage only]` and `[Alchemist only]`.

### Experimental Alchemist (A580 / A750 / A770, `igxehpgicd64.dll`)

- [VERIFIED] On Windows these changes activate automatically on Alchemist and stay off on Battlemage. `FrameStream` alternates two fenced slots (2 × 128 MiB by default) at 75% capacity in `frameStarted()`. Steady-state rotation reuses storage without per-rotation allocations or memory spikes. Oversized writes can still grow a slot.
- [GLSL-VERIFIED] Four `glass_water.comp` guards prevent `0u - 1u` out-of-bounds access in `merge()`, clamp `wipe()` reach to `0..32`, check `glassTexels.length()` and bound `trail()` indices. [VERIFIED] `ProgramsAhead.begin` probes the GPU on the GL thread before shader warmup. Changed source automatically invalidates the old `ProgramCache` SHA-256 key.
- [BYTECODE-VERIFIED] Five sites retain CPU commands: `MeshArena#multiDraw`, `MeshArena#multiDrawSlots`, `ModelBatches#issue` (private instance VBO), `PackDraws#multiDraw` and `ShellArena#issue`. [VERIFIED] Default `direct` bypasses indirect draws. Compare `-Darcframe.alchemistIndirect=dedicated_bo` or `-Darcframe.alchemistIndirect=stock`. The warmed draw benchmark allocated 0 heap bytes over 1 million calls.
- [LIVE-VERIFIED] B580 with `-Darcframe.forceAlchemist=true`: over 14.15 million direct draws, 7 rotations, `maxWait=0.00 ms`, `glError=0x0`.

The older community patch `1.7.9` reportedly used direct draws for 3 vehicle shaders plus a separate redraw. The other 4 MDI sites stayed indirect. That run didn't verify car bodies with stock MDI.

### Post-release testing: Arc A750

Alchemist remains **EXPERIMENTAL**. We still need physical A580 and A770 results. **Do not repeat a test that froze the PC, forced a reboot or caused loss of video.**

[LIVE-VERIFIED] On a physical A750, the released ArcFrame 1.1.2 (`3def7141979a`) ran Modern graphics at about 54-60 FPS in the tested 4K XeSS scenes. Driver: `igxehpgicd64.dll 32.0.101.9261`. The launcher skipped `ProjectZomboid64.json`, so all runs used the default `direct` mode. `dedicated_bo` remains untested on the A750.

- No crashes or hard-locks. The longest run lasted 24 min / 57,869 frames with 8 mods, about 17,000 3D models, rain and snow.
- Another run lasted 16 min / 39,210 frames. The buffers rotated 38 times (ping-pong, 2x128 MiB), with `maxWait=0.00 ms`, `Ring Wraps=0`, `glFinish=0/0` and steady VRAM use of 3.0-3.7 GiB.
- Direct draws ran at 5/5 sites: `mesh`, `slots`, `models`, `packs`, `shells`. Two runs logged 57.5M and 30.6M direct draws. The `packs` counter logged 4.14M draws across 17 packs (9,343 models).
- Walls, floors, furniture, vehicles and 3D packs rendered correctly with `textureCompression=true`. Diagnostics: `glass_water.comp=APPLIED`, `glError=0x0`, `disabled=none`, 9/9 G-buffer samples.
- The loading warning `WARNING: 0 hits: FrameBetween.frame` appeared before 3D and cleared to `OK` in-game. This temporary warning was harmless.

**Vehicles up close:** Standing next to a vehicle dropped the A750 to **2-5 FPS** (`p95=450 ms`, `GPU=98-99.8%`). The slowdown grew as the vehicle filled more of the screen, independently of chunk baking. At the same spot the B580 held 96 FPS without a drop at 1080p (`Reflections=Ultra`, `Raindrops=High`). We compared local `/summary` readings while changing Viewpoint settings to isolate the slow GPU pass on the A750.

**VRAM:** At 4K with 17 packs the 8 GB A750 used 7.01 / 8.10 GiB, peaking at 7.38 GiB. FPS can dip briefly at chunk boundaries while the game bakes walls and floors in a 19x19 area.

Thanks to **Visok** for testing 1.1.2 in-game on his Arc A750 with Modern graphics and 3D model packs. His diagnostic reports, Windows Event Logs and measurements helped document the vehicle slowdown and VRAM pressure.

### Battlemage (B580 / B570): поток рендера и время кадра

- [LIVE-VERIFIED] На B580 за 9,5 часа проверили 667 295 кадров. При возврате к началу буфера завершились 811/811 ожиданий, `glFinish=0/0`. В отдельном запуске 1.1.2 за 5 829 кадров завершились 9/9 ожиданий. На B570 работает тот же код. Замеры сделаны на B580.
- На B580 при родном 1080p с `Upscaler = Off` и `SMAA T2x` не пришлось ждать синхронизации XeSS. В тесте получили +20-25 FPS в зависимости от сцены. В долгом сеансе игра заняла примерно на 300 МиБ меньше VRAM.
- [VERIFIED] `BakedPoseCache` повторно использует снимки поз через `MethodHandle` и `Reference.refersTo`. После прогрева на Java 25 расход памяти на вызов снизился с 1 032 до 0 байт. `FrameStreamSync` и `ArcBridge.pollAddonSettings()` кэшируют `MethodHandle`. Счётчики потока рендера обходятся без атомарных операций чтения с изменением и записью. `phase()` замеряет время только для журнала и захвата, результат `frameBetweenBlocked` кэшируется.
- [BYTECODE-VERIFIED] Убрали два избыточных барьера на выходе из `LivePoseGpu.receive` и `AirLuts.skyLight`. Переключатель `frameStreamPutBarrier` по умолчанию включён.
- [VERIFIED] В `Performance Snapshot` кадры `OneFrameCapture` исключены из расчёта процентилей и числа скачков времени кадра. Задержка `glReadPixels` при ручном захвате больше не искажает статистику игры.

### Надёжность и диагностика

- [BYTECODE-VERIFIED] `HookAbiSmoke` теперь охватывает все 77/77 классов `@Patch` вместо 20 (76 патчей Viewpoint/PZ и одна имитация необязательной внешней цели). Тест сверяет 55 классов, 118 полей и 29 методов, доступных через рефлексию, с Viewpoint 0.1.7.2 и PZ 42.23.0. В ZombieBuddy 2.3.4 ранний `break` может прервать поиск уже загруженных классов.
- [VERIFIED] Если все ожидаемые хуки сработали, через 120 кадров мира в отчёте появится `Runtime hook check: OK`. Иначе в отчёте будет `WARNING` со списком несработавших хуков, а в игре статус сменится на `DEGRADED`. В Windows на картах Intel отчёт показывает загруженные OpenGL ICD и версии файлов. Если загружены и `igxe2hpgicd64.dll`, и `igxehpgicd64.dll`, в отчёт попадут обе библиотеки.
- [VERIFIED] ArcFrame распознаёт `BMG G21` и `DG2` в Mesa. По умолчанию барьеры GL работают только в Windows (`BYPASSED (GL) - Linux/Mesa`; включить принудительно: `-Darcframe.allowNonWindowsGl=true`). `ArcDiagnostics.safe()` сохраняет `/` и `:`. `ArcSafe` учитывает главный переключатель `enabled`.
- [VERIFIED] Для серии A отображается статус `EXPERIMENTAL`. Скрыть `UnsupportedGraphics` можно только на Battlemage (`B`/`XE2`). В интерфейсе из пяти вкладок появились пометки `[Battlemage only]` и `[Alchemist only]`.

### Экспериментальная поддержка Alchemist (A580 / A750 / A770, `igxehpgicd64.dll`)

- [VERIFIED] В Windows эти изменения включаются автоматически на Alchemist. На Battlemage они выключены. При заполнении на 75% `FrameStream` в `frameStarted()` переключается между двумя буферами с синхронизацией через GPU fence (по умолчанию 2 × 128 МиБ). В штатном режиме переключения проходят без повторного выделения памяти и скачков её расхода. Для особо крупной записи буфер может вырасти.
- [GLSL-VERIFIED] Четыре проверки в `glass_water.comp` исключают выход за границы из-за `0u - 1u` в `merge()`, ограничивают радиус `wipe()` диапазоном `0..32`, проверяют `glassTexels.length()` и индексы `trail()`. [VERIFIED] `ProgramsAhead.begin` определяет GPU в потоке GL до прогрева шейдеров. При изменении исходника старый ключ SHA-256 `ProgramCache` автоматически теряет силу.
- [BYTECODE-VERIFIED] Команды на CPU сохраняются в пяти точках: `MeshArena#multiDraw`, `MeshArena#multiDrawSlots`, `ModelBatches#issue` (отдельный VBO экземпляров), `PackDraws#multiDraw` и `ShellArena#issue`. [VERIFIED] По умолчанию `direct` заменяет косвенные вызовы прямыми. Для сравнения: `-Darcframe.alchemistIndirect=dedicated_bo` или `-Darcframe.alchemistIndirect=stock`. После прогрева за 1 млн вызовов тест выделил 0 байт в куче.
- [LIVE-VERIFIED] B580 с `-Darcframe.forceAlchemist=true`: более 14,15 млн прямых вызовов, 7 переключений, `maxWait=0.00 ms`, `glError=0x0`.

По отчёту о старом патче сообщества `1.7.9`, для 3 шейдеров машин использовали прямую отрисовку и отдельный повторный проход. В остальных 4 точках сохранились косвенные вызовы MDI. Тест не подтвердил отрисовку кузовов через штатный MDI.

### Проверка Arc A750 после выхода версии

Статус Alchemist остаётся **EXPERIMENTAL**. Проверка на физических A580 и A770 ещё предстоит. **Не повторяйте тест, после которого завис ПК, потребовалась принудительная перезагрузка или пропал видеосигнал.**

[LIVE-VERIFIED] На физической A750 с ArcFrame 1.1.2 (`3def7141979a`) в проверенных сценах Modern получили около 54–60 FPS при 4K XeSS. Драйвер: `igxehpgicd64.dll 32.0.101.9261`. Лаунчер пропустил `ProjectZomboid64.json`, поэтому во всех запусках работал штатный режим `direct`. Режим `dedicated_bo` на A750 ещё не проверяли.

- Вылетов и полных зависаний ПК не было. Самый долгий сеанс: 24 мин / 57 869 кадров, 8 модов, около 17 000 3D-моделей, дождь и снег.
- В другом сеансе за 16 мин / 39 210 кадров буферы сменились 38 раз (ping-pong, 2x128 МиБ). В отчёте: `maxWait=0.00 ms`, `Ring Wraps=0`, `glFinish=0/0`. Расход VRAM держался в пределах 3,0-3,7 ГиБ.
- Прямые вызовы сработали во всех точках (5/5): `mesh`, `slots`, `models`, `packs`, `shells`. В двух запусках счётчики показали 57,5 млн и 30,6 млн прямых вызовов. На `packs` пришлось 4,14 млн вызовов для 17 пакетов (9 343 модели).
- Стены, пол, мебель, машины и 3D-модели из пакетов отображались правильно при `textureCompression=true`. В отчёте: `glass_water.comp=APPLIED`, `glError=0x0`, `disabled=none`. Проверку прошли 9/9 проб G-buffer.
- До входа в 3D при загрузке появлялось `WARNING: 0 hits: FrameBetween.frame`. В игре оно сменялось на `OK`. Такое временное предупреждение безвредно.

**Машины вблизи.** Вплотную к машине частота на A750 падала до **2-5 FPS** (`p95=450 ms`, `GPU=98-99.8%`). Чем больше места на экране занимала машина, тем ниже был FPS. От запекания чанков это не зависело. В той же точке B580 держала 96 FPS без просадки при 1080p (`Reflections=Ultra`, `Raindrops=High`). Чтобы найти медленный проход GPU на A750, меняли настройки Viewpoint и сравнивали локальные замеры из `/summary`.

**Видеопамять.** В 4K с 17 пакетами на A750 с 8 ГБ было занято 7,01 из 8,10 ГиБ, на пике 7,38 ГиБ. На границах чанков при запекании стен и пола в области 19x19 возможны краткие просадки FPS.

Спасибо **Visok** за тесты 1.1.2 в игре на своей Arc A750 с графикой Modern и пакетами 3D-моделей. Он прислал диагностические отчёты и журналы событий Windows, замерил просадку FPS у машин и рост расхода VRAM.

## ArcFrame 1.1.1

Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4

### Still open in 1.1.1

**Intel Arc A750/A770 (Alchemist): no rendering fix. If your PC froze, needed a forced reboot or lost video output, do not repeat the test.**

- The whole PC can freeze about 10 seconds into 3D. Two earlier A750 logs ended at the first `FrameStream` wrap (`wraps=1`), a third at `wraps=0`. All four TXT captures predated the first wrap. The exact freeze point is unknown. Players reported freezes at 4K and 1080p, even after changing XeSS and sun shadows. A770 users report similar freezes. The cause remains unknown.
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

- Примерно через 10 секунд в 3D может зависнуть вся система. Два прежних журнала A750 обрываются на первом переходе `FrameStream` к началу буфера (`wraps=1`), третий при `wraps=0`. Все четыре захвата TXT сделаны до первого перехода. Точный момент зависания неизвестен. Игроки сообщали о зависаниях в 4K и 1080p даже после смены настроек XeSS и солнечных теней. Владельцы A770 сообщают о похожих зависаниях. Причина пока неизвестна.
- Могут пропадать стены, пол и потолок. С `igxehpgicd64.dll` большинство проб G-buffer пусты ещё до расчёта освещения, даже при корректных привязках `uFloorPages` и `glError=0x0`.
- Отрисовку кузовов пока не проверили. Нет чистого захвата на A750/A770 с Viewpoint 0.1.7.2 и ArcFrame, где машина попала в кадр (`selected > 0`).
- Версию 1.1.1 на Alchemist пока не проверяли. Оптимизация шейдеров B580 (`Default` и `Vivid`) в эту версию не вошла.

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

- Diagnostics > Capture & export report saves one TXT and shows the filename or the reason it failed. In 3D it records one frame, including CPU timings and FrameStream waits. In 2D it saves a basic report. A capture can briefly stall the frame and consumes GL error flags.
- Surface checks sample the G-buffer, inspect three shadow cascade FBOs and record wall and floor bindings separately on texture unit 41. Vehicle checks record buffer bindings and validate up to 16 indirect commands across up to eight runs on the CPU.
- Free slots in FloorSlices now count as free. They no longer trigger a false `partial` report. The header, pass counts and per-patch counters use the same snapshot, even if another frame starts before the file is written.
- Each tab shows patch status. A four-second notification appears on entering 3D. Turn it off in General. The panel reads the Java patch directly, so it can work without the client Lua script.
- The GPU tab identifies the Intel Arc model and series. Optional Windows PDH telemetry shows dedicated VRAM, busiest-engine load and peaks for the adapter and the game. It defaults to off. Export uses cached readings.
- Diagnostics > Build SHA shows the version and the first 12 digits of the loaded patch JAR's SHA-256.
- FrameStreamSync attempts the `glFinish` fallback only once per failed wait, even if it throws. AddonSync reads settings as a group. A `ConcurrentModificationException` leaves the previous settings intact until the next sync.
- ArcFrame warns when it finds ArcPatch, StreamFix or ArsOpenGLFix on the classpath. The warning doesn't disable any patch.
- Added a startup hook to retry the Viewpoint SHA-256 check when ZombieBuddy loads ArcFrame first. Version 1.1.1 corrected the hook's argument match for ZombieBuddy 2.3.4. Missing classes, unreadable hashes and mismatches have separate status messages.

An earlier preview exported 2D and 3D reports on B580 (Windows driver 32.0.101.9261). Active sun shadows and the panel after a multiplayer Lua reset still need in-game checks.

### Что изменилось в 1.1.0

В 1.1.0 появились диагностика GPU и захват одного кадра для тестов на Intel Arc. Исправлений рендера для Alchemist (A750/A770) в этой версии ещё нет. Чтобы выяснить, почему пропадают кузова, стены, пол и потолки, нужны отчёты 1.1.0 без других графических патчей.

- Diagnostics > Capture & export report сохраняет один TXT и показывает имя файла или причину ошибки. В 3D в отчёт попадают данные одного кадра, включая время CPU и ожидания FrameStream. В 2D сохраняется базовый отчёт. Захват может ненадолго задержать кадр и сбрасывает прочитанные флаги ошибок GL.
- Патч берёт пробы G-buffer, проверяет три FBO каскадов теней и отдельно записывает привязки стен и пола на текстурном блоке 41. Для машин он записывает привязки буферов и проверяет на CPU до 16 косвенных команд суммарно по восьми группам.
- Свободные слоты FloorSlices больше не вызывают ложный статус `partial`. Заголовок, число проходов и счётчики патчей берутся из одного снимка, даже если до записи файла начался следующий кадр.
- Статус виден на каждой вкладке. Уведомление при входе в 3D длится четыре секунды. Его можно отключить в General. Панель читает данные прямо из Java-патча и работает без клиентского скрипта Lua.
- Вкладка GPU показывает модель и серию Intel Arc. В Windows можно включить счётчики PDH для карты и игры: выделенная видеопамять, загрузка самого занятого движка и пиковые значения. По умолчанию они выключены. В отчёт попадают данные из кэша.
- Diagnostics > Build SHA показывает версию и первые 12 знаков SHA-256 загруженного JAR патча.
- После неудачного ожидания FrameStreamSync пробует вызвать `glFinish` только один раз, даже при исключении. AddonSync читает настройки группой. При `ConcurrentModificationException` прежние значения сохраняются до следующей синхронизации.
- Если в classpath есть ArcPatch, StreamFix или ArsOpenGLFix, ArcFrame предупреждает об этом, но не отключает патчи.
- Добавили хук запуска Viewpoint для повторной проверки SHA-256, если ZombieBuddy загрузил ArcFrame первым. В версии 1.1.1 исправили сопоставление аргумента хука в ZombieBuddy 2.3.4. Для отсутствующих классов, ошибки чтения хеша и несовпадения хешей предусмотрены разные сообщения.

В предварительной сборке на B580 (Windows, драйвер 32.0.101.9261) удалось сохранить отчёты в 2D и 3D. На момент выпуска ещё предстояло проверить в игре активные солнечные тени и панель после сброса Lua в сетевой игре.

## 2026-12-17: Project Zomboid 42.23.0 preview / Предварительная сборка

- Tested in-game on Intel Arc B580 (driver 32.0.101.9261) with Project Zomboid 42.23.0 (bda9fe80f6), Project Viewpoint 0.1.7.2 and ZombieBuddy 2.3.4. Intel Arc A750 is unverified.
- Added the exact Viewpoint 0.1.7.2 JAR to the allowlist. The previously checked 0.1.7.1 JAR remains accepted. Unknown JARs stay inactive.
- The Workshop package now contains only the 42.23 folder and shared metadata. Support for 42.22.2 has ended. The previous 42.22.2 release is archived on GitHub.

### Русский

- Сборку проверили в игре на Intel Arc B580 (драйвер 32.0.101.9261) с Project Zomboid 42.23.0 (bda9fe80f6), Project Viewpoint 0.1.7.2 и ZombieBuddy 2.3.4. На Intel Arc A750 её ещё не проверяли.
- В список разрешённых JAR добавили проверенный файл Viewpoint 0.1.7.2. Патч также принимает ранее проверенный JAR 0.1.7.1. С неизвестными JAR он неактивен.
- В пакете Мастерской остались только папка 42.23 и общие метаданные. Поддержка 42.22.2 прекращена. Предыдущая версия для 42.22.2 доступна в архиве GitHub.

## ArcFrame 1.0.0

- Start ArcFrame's standalone GitHub version history at 1.0.0.
- Add the ArcFrame icon and cover. Rendering fixes and configuration are unchanged from the 2.5.2 baseline.
- Existing mod and add-on IDs are unchanged.

### Русский

- Начиная с 1.0.0 у ArcFrame своя нумерация версий на GitHub.
- Добавили значок и обложку ArcFrame. Исправления рендера и настройки остались такими же, как в версии 2.5.2.
- Идентификаторы мода и аддона не изменились.

## 2.5.2: Remove legacy indoor halo suppression / Удаление прежней коррекции ореолов в помещениях

- Removed the broad indoor halo rewrites and their Shaders toggle. Existing saved keys are ignored; stock Viewpoint indoor scattering is restored.
- Retained a compatibility signal for optional Viewpoint Light Fix 0.1.0. No changes to XeSS, GL sync/barriers, Arc Safe or BakedPoses behavior.

### Русский

- Убрали общую правку ореолов в помещениях и её переключатель в Shaders. Патч игнорирует старые ключи настроек. Рассеяние света в помещениях снова рассчитывает Viewpoint.
- Сохранили сигнал совместимости с необязательным Viewpoint Light Fix 0.1.0. XeSS, синхронизация и барьеры GL, Arc Safe и BakedPoses не изменились.

## 2.5.1: Stability candidate / Проверка стабильности
- Keep a bounded CPU world-frame interval window and worker-side p95/p99. Report completed long gaps, latest phase, existing fence outcomes and glFinish entered/returned with no new GL synchronization.
- Validate the pooled BakedPoses model layout before reusing cached skin indices; preserve stable slots and invalidate after an interrupted result. No animation palette writes.
- Add a restart-only legacy indoor halo switch (default on). Turning it off disables only the legacy wide rewrite and permits the standalone Light Fix handshake. No change to the XeSS or GL barrier policy.

### Русский

- Число сохранённых интервалов между кадрами мира на CPU ограничено. Фоновый поток считает p95/p99. Отчёт показывает завершившиеся длинные паузы, последнюю фазу, результаты ожиданий и вход в `glFinish` и выход из него. Новых точек синхронизации GL нет.
- Перед повторным использованием индексов скиннинга патч проверяет структуру моделей в пуле BakedPoses. Стабильные слоты сохраняются, после прерывания результат сбрасывается. Патч не пишет в палитру анимации.
- В этой версии появился переключатель прежней коррекции ореолов в помещениях. По умолчанию он включён и требует перезапуска. Отключение убирает только общую правку и разрешает обмен с отдельным Light Fix. Поведение XeSS и барьеров GL прежнее.

## 2.5.0: Stability candidate / Проверка стабильности (PZ 42.22.2 / Viewpoint 0.1.7)
- Guard Viewpoint FrameBetween during normal Arc operation without writing the upstream sticky failure flag.
- Offer an opt-in, restart-only Arc Safe preset that disables FrameBetween and FSR Frame Generation for the process. It leaves XeSS Native AA and saved Viewpoint settings alone.
- Show the original Intel Arc warning by default with fresh settings. Existing explicit warning preference is preserved.
- Report actual JAR SHA-256, driver build when advertised, last coarse render phase, and FrameStream wait outcomes. Summary and uniquely named manual reports use a worker, with no added GL calls or changes to waits/barrier masks.
- Align package metadata and both JAR manifest versions. No shader, Vulkan interop, or skinning cache changes.

### Русский

- На Arc патч ограничивает работу FrameBetween, не меняя флаг постоянной ошибки Viewpoint.
- После перезапуска выбранный пользователем режим Arc Safe отключает FrameBetween и FSR Frame Generation до выхода из игры. XeSS Native AA и сохранённые настройки Viewpoint не меняются.
- При первом запуске видно штатное предупреждение Intel Arc. Если пользователь уже выбрал, показывать ли его, патч сохраняет этот выбор.
- Отчёт показывает фактические SHA-256 JAR, сборку драйвера при наличии, последнюю фазу рендера и результаты ожиданий FrameStream. Фоновый поток готовит сводку и сохраняет ручные отчёты с уникальными именами. Новых вызовов GL нет, ожидания и маски барьеров прежние.
- Обновили номера версий в метаданных пакета и манифестах обоих JAR. Шейдеры, взаимодействие с Vulkan и кэш скиннинга не менялись.

## 2.0.3
- Added ZombieBuddy cryptographic ZBS signature support (`Viewpoint_ArcB580_017.jar.zbs`) for verified author identity.
- Added missing Intel Arc GL synchronization barriers on `FloorPlan.write` (`uFloorPlan` 3D texture), `LampLists.upload` (SSBO), and `FrameGeneration.generate` (OpenGL <-> Vulkan FSR 3 Frame Generation handoff).
- Optimized hot-path `FrameStream.put` barrier mask (~78x/frame) by removing redundant `UNIFORM` and `BUFFER_UPDATE` flushes while preserving all active VBO/TBO/Indirect/SSBO barriers.

### Русский

- Добавили поддержку подписи ZombieBuddy ZBS (`Viewpoint_ArcB580_017.jar.zbs`) для проверки авторства.
- Добавили недостающие барьеры GL на Intel Arc в `FloorPlan.write` (трёхмерная текстура `uFloorPlan`), `LampLists.upload` (SSBO) и `FrameGeneration.generate` (обмен OpenGL и Vulkan при генерации кадров FSR 3).
- В `FrameStream.put` (около 78 вызовов за кадр) убрали лишние сбросы `UNIFORM` и `BUFFER_UPDATE`. Все действующие барьеры VBO, TBO, Indirect и SSBO сохранены.

## 2.0.2
- Fixed native LWJGL abort on `MainThread` when `dumpReport=true` was persisted from a prior session (`ArcGpu.hasCurrentGlContext()` guard via `GL.getCapabilities()` + `GLFW.glfwGetCurrentContext()`).
- Added live `Point-light halo glow (0-100%)` slider in the General tab (`Tuning.lampHalo` / `Tuning.airLampHalo`).

### Русский

- Исправили аварийное завершение LWJGL в `MainThread`, если с прошлого запуска сохранилось `dumpReport=true`. `ArcGpu.hasCurrentGlContext()` проверяет контекст через `GL.getCapabilities()` и `GLFW.glfwGetCurrentContext()`.
- На вкладке General появился ползунок `Point-light halo glow (0-100%)`. Он меняет `Tuning.lampHalo` и `Tuning.airLampHalo` без перезапуска.

## 2.0.1
- Marked 5 early-loaded patches with `warmUp = true` and verified 35/35 patches load with zero stack traces.

### Русский

- Для пяти патчей с ранней загрузкой задали `warmUp = true`. Загрузились 35/35 патчей, в журнале не было трассировок исключений.

## 2.0.0
- Added native Viewpoint 0.1.7 Addon settings menu (Options > Advanced > Addons > Intel Arc Fix & Diagnostics).
- Added Intel Arc GPU auto-detection (safe to include in shared collections; auto-bypasses GL barriers on NVIDIA/AMD).
- Added live per-subsystem toggles for every barrier group (FrameStream, Shadows, Car Lamps, Sky/Clouds, World, Post/XeSS).
- Added per-patch debug telemetry logging with scope filter and one-click diagnostic report export (Zomboid/viewpoint-arc-report.txt).

### Русский

- Добавили меню настроек аддона Viewpoint 0.1.7 (Options > Advanced > Addons > Intel Arc Fix & Diagnostics).
- Патч автоматически определяет Intel Arc. Его можно включать в общие коллекции: на NVIDIA и AMD барьеры GL по умолчанию пропускаются.
- Для каждой группы барьеров появились переключатели без перезапуска: FrameStream, Shadows, Car Lamps, Sky/Clouds, World и Post/XeSS.
- Добавили журнал отладки по патчам с фильтром групп и сохранение отчёта в один клик (`Zomboid/viewpoint-arc-report.txt`).
