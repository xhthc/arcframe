# ArcFrame 1.1.7

[v1.1.7-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.7-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский-117)

Build SHA: `1.1.7 · cc17739256c1`

**ArcFrame 1.1.7 is the final release for Viewpoint 0.1.7.2 on OpenGL.** Active support ends here. We have no further OpenGL fixes or features planned. Players reported stable play on B580 and on A750 and A580 with `Direct`.

On December 21, 2026, Viewpoint developer nark announced on Discord that an experimental Vulkan renderer will replace the OpenGL `Modern` renderer in Viewpoint alpha 0.2. Development is on hold until then. Once alpha 0.2 ships, we'll test it on Intel Arc and update ArcFrame if needed. If Vulkan fixes the issues, we'll retire the patch.

- We removed experimental `Dedicated BO` after [Joseph's A580 tests](https://github.com/xhthc/arcframe/issues/4). He saw distorted geometry with that mode and none with `Direct`. Alchemist now offers `Direct` (default) and `Stock`.
- ArcFrame automatically maps `dedicated_bo` to `direct` when loading saved settings, reading the JVM override or syncing settings during play.
- **Clothing source** and the Diagnostics TXT now show the current `skipInvisibleLayers` selection as `requested`. If it differs from the startup value, both show `restart required`. The shader still uses the startup value.
- **Vehicle source** fits Viewpoint's 200-character limit even when both body and glass show `LAST OBSERVED`. The restart notice stays visible. The TXT keeps the full details.

## Русский (1.1.7)

**ArcFrame 1.1.7 — последняя версия для Viewpoint 0.1.7.2 на OpenGL.** Поддержку этой ветки завершаем. Новых исправлений и функций для OpenGL не планируем. По отзывам игроков, игра работала стабильно на B580, а также на A750 и A580 в режиме `Direct`.

21 декабря 2026 года разработчик Viewpoint nark сообщил в Discord, что в Viewpoint alpha 0.2 экспериментальный рендерер на Vulkan заменит `Modern` на OpenGL. До выхода alpha 0.2 приостанавливаем разработку. Затем проверим, как игра работает на Intel Arc. Если проблемы останутся, обновим ArcFrame. Если Vulkan их устранит, завершим работу над патчем.

- Убрали экспериментальный режим `Dedicated BO`. [В тестах на A580](https://github.com/xhthc/arcframe/issues/4) Joseph заметил искажения геометрии в этом режиме. С `Direct` искажений не было. На Alchemist остались `Direct` (по умолчанию) и `Stock`.
- ArcFrame автоматически заменяет `dedicated_bo` на `direct`, когда читает сохранённые настройки или параметр JVM, а также при синхронизации во время игры.
- В строке **Clothing source** и в отчёте TXT поле `requested` теперь показывает текущее значение `skipInvisibleLayers`. Если оно отличается от значения при запуске, появляется `restart required`. Шейдер по-прежнему использует значение на момент запуска игры.
- Строка **Vehicle source** укладывается в 200 символов, даже когда у кузова и стёкол стоит `LAST OBSERVED`. Предупреждение о перезапуске видно целиком. В TXT остались все подробности.

# ArcFrame 1.1.6

[v1.1.6-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.6-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский-116)

Build SHA: `1.1.6 · cd5ad88b46c6`

- `Direct` stays the Alchemist default. In [Issue #4](https://github.com/xhthc/arcframe/issues/4), switching to `Dedicated BO` on an A580 in 1.1.5 raised p95 frame time nearly sixfold, from 65.6 to 389–395 ms. To avoid overwriting commands still in use, `glBufferSubData` now writes to separate ranges instead of always starting at offset 0. Mesh, Slots, Models, Packs and Shells share a three-slot ring (initially 3 × 16,384 commands, 20-byte stride, 960 KiB). ArcFrame checks the next slot's fence with `timeout=0` and orphans the buffer if the slot is busy or the check fails. `Dedicated BO` remains experimental pending in-game A/B tests on A580 and A750.
- `[Viewpoint Scene Counters]` separates the 10-second lamp and shell statistics from live profile fields and captured scene inputs. The TXT includes `lamp lists`, `lamp shadows`, `shell blocks`, `bandVertices`, `lightCount` and `lampShadowCount`.
- Shader status now identifies the pack generation. `APPLIED` confirms a text replacement in the current generation. `LAST OBSERVED` shows when ArcFrame last read a source the pack reused. `NOT SEEN` means ArcFrame hasn't seen that source for this pack.
- Switching indirect modes resets `FrameIntervals`. The TXT and debug log show the mode and sample count (`n/256`) so the previous mode can't skew p95.
- Five Shaders rows share one cached `verification(false)` snapshot. TXT export still takes a fresh snapshot.
- General and the TXT warn that Frame Generation can use an extra 1.5–2 GiB of VRAM on 8 GB cards. To save memory, disable FG or enable Arc Safe and restart.

If the game is stable, compare both modes in the same scene. Return to `Direct` if performance drops, vehicles disappear or the image flickers.

## Русский (1.1.6)

- На Alchemist по умолчанию выбран `Direct`. В [отчёте по A580 № 4](https://github.com/xhthc/arcframe/issues/4) при переходе на `Dedicated BO` в 1.1.5 время кадра по p95 выросло почти в шесть раз: с 65,6 до 389–395 мс. В 1.1.5 `glBufferSubData` каждый раз писал со смещения 0 и мог затронуть команды, которые GPU ещё читал. Теперь Mesh, Slots, Models, Packs и Shells пишут в разные участки кольцевого буфера. Начальный размер 960 КиБ: 3 слота по 16 384 команды с шагом 20 байт. ArcFrame проверяет сигнал GPU для следующего слота с `timeout=0`. Если слот занят или проверка не удалась, драйвер получает запрос на новое хранилище (orphaning). Режим пока экспериментальный. Ждём сравнения с `Direct` в игре на A580 и A750.
- В разделе `[Viewpoint Scene Counters]` сводка за 10 секунд отделена от показаний на момент экспорта и данных захваченного кадра. В TXT видны `lamp lists`, `lamp shadows`, `shell blocks`, `bandVertices`, `lightCount` и `lampShadowCount`.
- Статус шейдера зависит от поколения пакета. `APPLIED` подтверждает замену текста в текущем поколении. Если пакет повторно использовал исходник, `LAST OBSERVED` показывает, когда ArcFrame в последний раз его читал. `NOT SEEN` означает, что для этого пакета ArcFrame ещё не видел исходник.
- При смене режима `FrameIntervals` начинает отсчёт заново. В TXT и журнале отладки видны режим и число интервалов (`n/256`). Замеры из прошлого режима больше не влияют на p95.
- Пять строк вкладки Shaders используют общий снимок `verification(false)` из кэша. При экспорте TXT ArcFrame каждый раз собирает свежие данные.
- Вкладка General и отчёт TXT предупреждают, что на картах с 8 ГБ генерация кадров может занять ещё 1,5–2 ГиБ видеопамяти. Чтобы освободить память, отключите генерацию кадров или включите Arc Safe и перезапустите игру.

Если игра стабильна, сравните оба режима в одной сцене. Если частота кадров упала, пропали машины или мерцает изображение, вернитесь к `Direct`.

# ArcFrame 1.1.5

[v1.1.5-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.5-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский-115)

Build SHA: `1.1.5 · 3f48684c309d`

## Changed

- General (16 settings) shows **Detected GPU**, the active profile and shared controls, including **Skip invisible clothing**. Alchemist (A-Series) has 4 settings, including **Indirect mode** and **Vehicle shader**. Battlemage (B-Series) has 1. The other family's Profile row says `manual override`. Shaders has 3 shared fixes. Diagnostics has 4 logging and telemetry settings, GPU readings and TXT export.
- All 28 keys and defaults from 1.1.4 still work. The client Lua script is unchanged. ArcFrame accepts the December 15 and 20 builds of Viewpoint 0.1.7.2.
- If ArcFrame doesn't recognize `Viewpoint.jar`, it stays inactive and immediately logs one `VIEWPOINT_UNSUPPORTED` line with the full SHA-256 and version numbers. If Viewpoint supports buttons, use **Diagnostics > Copy fingerprint** to share it without capturing a frame. The line also appears in the TXT.
- Shaders and the TXT identify the selected pack. `pattern mismatch` means the expected code is missing, `SHA mismatch` means the source differs from the checked file, and `verification unavailable` means ArcFrame couldn't check it. Switching packs clears the old warnings.

## Fixed

The 19 fixes cover draw failures, GL state and races between threads. FrameStream uses the same allocation path for reserve and grow even if settings change mid-frame. Failed model and pack draws release their bindings. After a readback failure, ArcFrame restores the read buffer on the original framebuffer. Late polls no longer overwrite newer settings. We also fixed stale GPU samples, cached poses and vehicle data from earlier captures.

## Русский (1.1.5)

Сборка: `1.1.5 · 3f48684c309d`. Подходят обе сборки Viewpoint 0.1.7.2: от 15 и 20 декабря.

### Настройки и диагностика

- На вкладке General (16 настроек) строка **Detected GPU** показывает видеокарту и профиль. Сюда же перенесли **Skip invisible clothing**. В Alchemist (A-Series) 4 настройки, включая **Indirect mode** и **Vehicle shader**. В Battlemage (B-Series) одна настройка. На вкладке другого семейства в строке Profile видна пометка `manual override`. В Shaders остались 3 общие настройки шейдеров. В Diagnostics собраны 4 настройки журнала и телеметрии, показания GPU и экспорт TXT.
- Все 28 ключей и значения по умолчанию из 1.1.4 сохранены. Клиентский скрипт Lua не изменился.
- Если ArcFrame не распознал `Viewpoint.jar`, патч остаётся неактивным и сразу пишет в журнал одну строку `VIEWPOINT_UNSUPPORTED` с полным SHA-256 и версиями. Если Viewpoint поддерживает кнопки, строку можно скопировать через **Diagnostics > Copy fingerprint** без захвата кадра. Отпечаток есть и в TXT.
- На вкладке Shaders и в TXT указаны пакет и причина пропуска правки. `pattern mismatch` означает, что в коде нет нужного фрагмента, `SHA mismatch` указывает на отличие от проверенного файла, а `verification unavailable` означает, что проверить исходник не удалось. При смене пакета старые предупреждения исчезают.

### Исправления

Исправили 19 ошибок отрисовки, восстановления состояния GL и синхронизации потоков. Если настройки меняются посреди кадра, FrameStream сохраняет выбранный способ выделения памяти до конца операции. После сбоя отрисовки моделей или пакетов ArcFrame снимает привязки GL, а после ошибки чтения пикселей восстанавливает буфер чтения у нужного FBO. Запоздалый опрос больше не затирает новые настройки. Исправили ошибки, из-за которых устаревали показания GPU и записи кэша поз, а данные машин попадали в следующий захват.

# ArcFrame 1.1.4

[v1.1.4-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.4-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский)

## Changed

- ArcFrame now accepts the December 20 build of Viewpoint 0.1.7.2 alongside the December 15 build. Both use the same version number but have different JAR hashes.
- Automatic Alchemist fixes on Windows now target the A580, A750 and A770.
- The Shaders tab has an experimental option to skip invisible clothing layers. It defaults to off. Restart after changing this option or Vehicle shader.

## Fixed

- On Alchemist, a failed FrameStream rotation keeps the current buffer. If a reservation fails during drawing, ArcFrame stops the frame before a draw can use an invalid offset.
- TXT reports now follow the game's cache directory, including `-cachedir`. The Report row shows the saved path.
- If the game clock is unavailable, Lua polls settings once every 30 ticks. A failed setter no longer triggers a successful link message.

## Improved

- ArcFrame reuses allocated command and instance buffers when the next upload fits. TXT reports count submissions, commands, uploads and bytes separately for Direct and Dedicated BO.
- The Shaders tab and TXT reports show both the requested vehicle and clothing settings and the changes ArcFrame saw in the active pack's shader sources.

**Add-ons:** ArcFrame now matches exact shader paths for the epipolar, vertex and upscaling fixes. It skips the clothing rewrite if `lib/look.glsl` differs from the checked source. ArcFrame still adds GL barriers to Viewpoint's weather and terrain passes. We found no overlapping shader replacements or render hooks in the local copies of PZVoxelStudioViewpoint, DGVWindows3D or ViewpointRoofs. In-game compatibility remains untested.

## Русский

### Изменения

- ArcFrame распознаёт обе сборки Viewpoint 0.1.7.2: от 15 и 20 декабря. Номер версии у них один, но хеши JAR различаются.
- В Windows исправления для Alchemist автоматически включаются на A580, A750 и A770.
- На вкладке Shaders можно включить пропуск невидимых слоёв одежды. Это экспериментальная настройка, по умолчанию она выключена. Если изменили её или Vehicle shader, перезапустите игру.

### Исправления

- На Alchemist при неудачном переключении FrameStream продолжает запись в текущий буфер. Если во время отрисовки не удаётся зарезервировать место, ArcFrame прерывает кадр, чтобы не отправить команду с неверным смещением.
- ArcFrame сохраняет TXT в папку кэша игры, в том числе заданную через `-cachedir`. В строке Report виден полный путь к файлу.
- Если часы игры недоступны, Lua опрашивает настройки раз в 30 тиков. При ошибке записи настройки Lua больше не сообщает об успешном подключении.

### Улучшения

- Если новые данные помещаются в буферы команд и экземпляров, ArcFrame использует их повторно. В TXT у Direct и Dedicated BO свои счётчики: вызовы отрисовки, команды, загрузки и объём данных в байтах.
- На вкладке Shaders и в TXT можно сравнить выбранные настройки с тем, что ArcFrame изменил в шейдерах машин и одежды активного пакета.

**Аддоны:** ArcFrame меняет вершинные шейдеры, шейдеры эпиполярного освещения и масштабирования только при точном совпадении пути к файлу. Если `lib/look.glsl` отличается от проверенного исходника, ArcFrame оставляет шейдер одежды без изменений. В проходах погоды и рельефа по-прежнему работают барьеры GL. Локальные версии PZVoxelStudioViewpoint, DGVWindows3D и ViewpointRoofs регистрируют пакеты моделей. Совпадающих замен шейдеров или хуков отрисовки в них не нашли. Совместимость в игре не проверяли.

# ArcFrame 1.1.3

[v1.1.3-pz42.23.0-vp0.1.7.2](https://github.com/xhthc/arcframe/releases/tag/v1.1.3-pz42.23.0-vp0.1.7.2) · Project Zomboid 42.23.0 · Project Viewpoint 0.1.7.2 · ZombieBuddy 2.3.4 · [Русский](#русский-113)

## Vehicle shaders on Alchemist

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

Thanks to **Visok** for testing Modern graphics and 3D packs on his A750, sending reports and Windows Event Logs, and measuring VRAM use. He helped trace the slowdown near cars to the vehicle shaders and checked the result in 1.1.3.

## Earlier releases

The [add-on changelog](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md) includes English and Russian notes for [1.1.2](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-112), [1.1.1](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-111), [1.1.0](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-110) and older versions.

---

## Русский (1.1.3)

### Шейдеры машин на Alchemist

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

На панели 5 вкладок и 27 настроек. Откройте **Shaders > [Alchemist only] Vehicle shader**. После смены режима перезагрузите шейдеры или перезапустите игру. Параметр `-Darcframe.alchemistVehicleShader=full|early_z|off` имеет приоритет над выбором в меню.

- `Early-Z` добавляет `layout(early_fragment_tests) in;` только в `vehicle_glass.frag`. В этом проходе запись в буфер глубины отключена.
- `Full` (по умолчанию на Alchemist) включает Early-Z. Перед изменением проходов отрисовки кузова и стёкол ArcFrame сверяет SHA-256 обоих фрагментных шейдеров и `lib/vehicle.glsl`. Определение зоны по сетке с шагом 0,25 требует 5 проверок вместо 51. Убрали `ZONES[27]`, `GUARDS[4]`, матрицы зон и до 48 скалярных произведений. Шейдер использует постоянные индексы и при нулевом весе пропускает расчёты HSV, ржавчины, повреждений и крови. Для выборок внутри условий он использует `textureGrad`.
- `Off` оставляет исходные шейдеры. ArcFrame пропускает изменённые исходники. На B580 с настройками по умолчанию замен шейдеров машин не было.

Вне игры на B580 драйвер `32.0.101.9261` скомпилировал 60/60 вариантов из пяти встроенных пакетов. При сравнении `Off` и `Full` в пакете по умолчанию совпали все 786 432 пикселя синтетического теста (кузов RGBA8, стёкла RGBA16F).

### Режимы отрисовки и диагностика

- В **Barriers & Sync > [Alchemist only] Indirect mode** можно без перезапуска переключаться между `Direct` (по умолчанию), `Dedicated BO` (отдельный буфер команд) и `Stock` (штатный режим Viewpoint). Приоритет у `-Darcframe.alchemistIndirect=direct|dedicated_bo|stock`. В `ModelBatches#issue` блок `finally` снимает привязку собственного VBO с позиции 6. В офлайн-тестах после прогрева на миллион вызовов хука пришлось 0 байт выделенной памяти в каждом режиме. На Battlemage подмен вызовов GL не было.
- Одно нажатие **Diagnostics > Capture & export report** добавляет в TXT раздел `[Viewpoint GPU Parts]`. При записи отчёта ArcFrame без блокировок читает из `Profile.report()` последнюю сводку за 10 секунд и заменяет десятичные запятые точками. Это работает при `profiler.serve=false` и без `-debug`. В цикле рендера дополнительной работы нет.
- Убрали ложное предупреждение `WARNING: 0 hits: FrameBetween.frame` при загрузке (`FP.ahead`), в изометрии (`frame(false)`), в сетевой игре (`GameClient.client` или `GameServer.server`) и при выключенном FrameBetween. Если хук срабатывал, в консоли и TXT нет приписки `inactive in current mode`.
- На Alchemist в периодических строках `[ArcFrame][DEBUG]` видны `alchemistIndirect=... rot=... waitMax=...ms` и отключённые точки вызова, если они есть. Формат журнала Battlemage прежний.

Спасибо **Visok** за проверку Modern и пакетов 3D-моделей на своей A750, отчёты, журналы событий Windows и замеры расхода VRAM. Он помог найти причину просадки FPS у машин и проверил результат в 1.1.3.

### Предыдущие версии

В [истории изменений аддона](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md) есть записи на английском и русском языках для [1.1.2](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-112), [1.1.1](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-111), [1.1.0](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md#arcframe-110) и более ранних версий.
