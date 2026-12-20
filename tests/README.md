# ArcFrame offline tests

[Русский](#русский)

The build script runs `FrameIntervalsSmoke` (sample window, percentiles and pauses), `CompatibilitySmoke` (game versions and Viewpoint hashes), `GpuDiagnosticsSmoke` (Arc families, engine aggregation and memory readings), `PatchStatusSmoke` (hook counters, entry, bypass, conflict and error priority), `PanelSmoke` (Viewpoint API test doubles, five tabs, live readings without Lua and the telemetry switch) and `StatusToastSmoke` (four-second lifetime, re-entry and delayed hooks). They run without the game, OpenGL context or Windows counters.

`LoadOrderSmoke` uses isolated class loaders to check both JAR orders. It calls the startup advice directly and never runs Viewpoint’s main method. `ReportSmoke` exercises the asynchronous TXT export in the build directory with synthetic GPU readings, missing and stale counters, test class resources and a simulated ImGui wrapper. The wrapper models the case where no current context remains after approval. It cannot verify native behavior. The test doubles in `fixtures/` stay outside both shipped JARs.

Run `lua tests/SettingsSyncSmoke.lua` from the repository root with Lua 5.1 to check the optional settings sync, its polling interval and the missing bridge case.

`ViewpointProfilerBridgeSmoke` checks the cached profiler sample, decimal commas and missing data. `ReportSmoke` checks the TXT and console against the current FrameBetween mode and hook counts. `AlchemistIndirectSmoke` switches modes, checks VBO cleanup and measures warmed allocations. `VehicleShaderFixSmoke` tests shader loading, pack overrides, zone decoding and material blends. `PanelSmoke` checks 5 tabs and 27 settings. The build uses simulated adapters. Driver compilation, pixel comparisons and in-game frame times require separate runs.

## One-frame checks

Run `scripts/build.ps1` in a disposable copy of `mod`, `assets`, `scripts` and `tests`. Use a clean checkout for release builds. The script packages everything under `mod/42.23` and `mod/common`. Use the pinned game 42.23.0, Viewpoint 0.1.7.2 and ZombieBuddy 2.3.4 JARs with JDK 25. This replaces the ZIP in that copy. Lua is a separate check.

- `PanelSmoke` parses the packaged schema with Viewpoint, instantiates its `HostPage`, dispatches presses, refreshes the status and counts actual files. It also checks saved ON/OFF, concurrent polling, missing directory and retry. The current schema omits `dumpReport` because HostPage publishes unused keys. `build/legacy/settings.properties` is the alternative schema for hosts with `value` and `onChange` but no `button`. Its listener is tested with a simulated older API. Keep that file out of the 0.1.7.2 package.
- `OneFrameCaptureSmoke` runs in a separate JVM with recording GL doubles, a simulated render thread and synthetic Viewpoint fields. It exercises timeouts and races, ABI gates, Iris, readback failure and restoration, cascades, pre-MDI inputs, fence and wrap behavior, shader resources, timing, memory and privacy. Labeled examples are under `build/work-*/capture/{complete,partial,2D,timeout}.txt`.
- `HookAbiSmoke` uses a test-only instrumentation agent to let ZombieBuddy convert its annotations, applies the installed patch engine to in-memory class bytes and checks the resulting call sites. It checks all three existing `put` barriers, the guarded `IntBuffer` observer, public access, the Viewpoint scanner and add-on class references including lambda targets. No game classes are replaced in a running client. The agent and test fixtures stay out of both shipped JARs.

First verify delivery on B580 in 2D, then in a stable daylight scene with a wall, floor and vehicle. Check the filename, one new TXT per request, `stateRestored`, both GL boundaries and `samplePoint=VehiclePass.material.exit`. Check the next ordinary frame and an empty scene. Record any missing measurements before comparing A750/A770. Stop on any system failure; never repeat a crash, reboot or display-loss scenario.

For an in-game check, join a server without ArcFrame in its mod list. Open the GPU tab after joining and verify the adapter and status remain visible. Check the four-second notification on 3D entry. Toggle telemetry on, wait for two samples, then turn it off with logging enabled. Check the next summary for `GPU telemetry off`.

## Русский

Скрипт сборки запускает `FrameIntervalsSmoke` (окно выборки, процентили и паузы), `CompatibilitySmoke` (версии игры и хеши Viewpoint), `GpuDiagnosticsSmoke` (семейства Arc, загрузка движков и показания памяти), `PatchStatusSmoke` (счётчики хуков, вход, пропуск, конфликты и приоритет ошибок), `PanelSmoke` (имитация API Viewpoint, пять вкладок, показания без Lua и переключатель телеметрии) и `StatusToastSmoke` (показ в течение четырёх секунд, повторный вход и запоздалые хуки). Этим тестам не нужны запущенная игра, контекст OpenGL или счётчики Windows.

`LoadOrderSmoke` проверяет оба порядка загрузки JAR через изолированные загрузчики классов. Он напрямую вызывает хук запуска, не запуская основной метод Viewpoint. `ReportSmoke` проверяет фоновую запись TXT в каталоге сборки на искусственных показаниях GPU, отсутствующих и устаревших счётчиках, ресурсах тестовых классов и имитации ImGui. Она воспроизводит отсутствие текущего контекста после подтверждения. Поведение нативного кода этот тест не проверяет. Содержимое `fixtures/` не входит в поставляемые JAR.

Для отдельной проверки на Lua 5.1 выполните `lua tests/SettingsSyncSmoke.lua` из корня репозитория. Тест проверяет необязательную синхронизацию настроек, интервал опроса и работу без связи с Java.

`ViewpointProfilerBridgeSmoke` проверяет сводку из кэша, десятичные запятые и пропуски данных. `ReportSmoke` сверяет TXT и консоль с режимом FrameBetween и счётчиками хуков. `AlchemistIndirectSmoke` переключает режимы, проверяет снятие привязки VBO и измеряет выделение памяти после прогрева. `VehicleShaderFixSmoke` проверяет загрузку шейдеров, замены из пакетов, определение зон и смешивание материалов. `PanelSmoke` проверяет 5 вкладок и 27 настроек. При сборке тесты имитируют видеокарты. Компиляцию на драйвере, совпадение пикселей и время кадра в игре проверяют отдельно.

### Проверка захвата одного кадра

Запускайте `scripts/build.ps1` во временной копии `mod`, `assets`, `scripts` и `tests`. Для релиза используйте чистую копию репозитория. Скрипт включает в пакет всё содержимое `mod/42.23` и `mod/common`. Нужны JDK 25 и проверенные JAR игры 42.23.0, Viewpoint 0.1.7.2 и ZombieBuddy 2.3.4. Сборка заменяет ZIP во временной копии. Lua проверяется отдельно.

- `PanelSmoke` загружает схему настроек через Viewpoint, создаёт `HostPage`, обрабатывает нажатия, обновляет статус и считает созданные файлы. Также проверяет сохранённые состояния, одновременный опрос, отсутствие каталога и повторную попытку. В текущей схеме нет `dumpReport`, поскольку HostPage показывает все неиспользованные ключи. Для старого API с `value` и `onChange`, но без `button`, есть `build/legacy/settings.properties`. Обработчик проверяется на имитации старого API. Этот файл не должен попасть в пакет 0.1.7.2.
- `OneFrameCaptureSmoke` работает в отдельной JVM. Вместо настоящих вызовов GL тест записывает операции, имитирует поток рендера и подставляет тестовые поля Viewpoint. Он проверяет тайм-ауты и гонки, совместимость ABI, Iris, сбои чтения и восстановление состояния, каскады, входные данные перед MDI, ожидания и переходы к началу буфера, шейдеры, время кадра, память и приватность. Примеры: `build/work-*/capture/{complete,partial,2D,timeout}.txt`.
- `HookAbiSmoke` с помощью тестового агента запускает преобразование аннотаций ZombieBuddy, применяет патчи к байткоду в памяти и проверяет места вызовов. Тест охватывает все три барьера `put`, защиту наблюдателя `IntBuffer`, публичный доступ, сканер Viewpoint и ссылки из классов аддона, включая цели лямбда-выражений. В работающем клиенте классы игры не заменяются. Агент и тестовые данные не входят в поставляемые JAR.

Сначала проверьте сохранение отчёта на B580 в 2D, затем в стабильной дневной сцене со стеной, полом и машиной. Проверьте имя файла, один новый TXT на запрос, `stateRestored`, обе границы проверки GL и `samplePoint=VehiclePass.material.exit`. Проверьте следующий обычный кадр и пустую сцену. Перед сравнением с A750/A770 отметьте недостающие замеры. При системном сбое остановитесь. Не повторяйте тест после вылета, перезагрузки или пропажи видеосигнала.

Для проверки в сетевой игре подключитесь к серверу без ArcFrame в списке модов. Откройте вкладку GPU и убедитесь, что видны видеокарта и статус. При входе в 3D проверьте четырёхсекундное уведомление. Включите телеметрию, дождитесь двух замеров и выключите её при включённом журнале. В следующей сводке должна появиться строка `GPU telemetry off`.
