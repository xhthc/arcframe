# ArcFrame offline tests

[Русский](#русский)

The build script runs `FrameIntervalsSmoke` (sample window, percentiles and pauses), `CompatibilitySmoke` (game versions and Viewpoint hashes), `GpuDiagnosticsSmoke` (Arc families, engine aggregation and memory readings), `PatchStatusSmoke` (hook counters, entry, bypass, conflict and error priority), `PanelSmoke` (Viewpoint API test doubles, five tabs, live readings without Lua and the telemetry switch) and `StatusToastSmoke` (four-second lifetime, re-entry and delayed hooks). They run without the game, OpenGL context or Windows counters.

`LoadOrderSmoke` uses isolated class loaders to check both JAR orders. It calls the startup advice directly and never runs Viewpoint’s main method. `ReportSmoke` exercises the asynchronous TXT export in the build directory with synthetic GPU readings, missing and stale counters, test class resources and a simulated ImGui wrapper. The wrapper models the case where no current context remains after approval. It cannot verify native behavior. The test doubles in `fixtures/` stay outside both shipped JARs.

Run `lua tests/SettingsSyncSmoke.lua` from the repository root with Lua 5.1 to check the optional settings sync, its polling interval and the missing bridge case.

`ViewpointProfilerBridgeSmoke` checks cached samples, decimal commas and masking. `ReportSmoke` checks frozen TXT snapshots. `AlchemistIndirectSmoke` checks mode counters, VBO failures, cleanup and warmed allocations. `VehicleShaderFixSmoke` checks overrides and material blends. `PanelSmoke` checks 5 tabs and 28 settings. `LookShaderFixSmoke` checks both boot settings, five built-in packs and the pinned source.

For a B580 hardware check, pass `-LookPackDirs @($redraw, $moody, $vibrant)` to the build. Each path points to a folder containing `pack.properties`. This also runs `tests/gl/LookPixels.java` in a hidden OpenGL context. It compares all RGBA32F bits across six synthetic scenes. A rejected pack with no base and no override gets a resource-only check.

## One-frame checks

Run `scripts/build.ps1` in a disposable copy of `mod`, `assets`, `scripts` and `tests`. Use a clean checkout for release builds. The script packages everything under `mod/42.23` and `mod/common`. Use the pinned game 42.23.0, Viewpoint 0.1.7.2 and ZombieBuddy 2.3.4 JARs with JDK 25. This replaces the ZIP in that copy. Lua is a separate check.

- `PanelSmoke` parses the packaged schema with Viewpoint, instantiates its `HostPage`, dispatches presses, refreshes the status and counts actual files. It also checks saved ON/OFF, concurrent polling, missing directory and retry. The current schema omits `dumpReport` because HostPage publishes unused keys. `build/legacy/settings.properties` is the alternative schema for hosts with `value` and `onChange` but no `button`. Its listener is tested with a simulated older API. Keep that file out of the 0.1.7.2 package.
- `OneFrameCaptureSmoke` runs in a separate JVM with recording GL doubles, a simulated render thread and synthetic Viewpoint fields. It exercises timeouts and races, ABI gates, Iris, readback failure and restoration, cascades, pre-MDI inputs, fence and wrap behavior, shader resources, timing, memory and privacy. Labeled examples are under `build/work-*/capture/{complete,partial,2D,timeout}.txt`.
- `HookAbiSmoke` uses a test-only instrumentation agent to let ZombieBuddy convert its annotations, applies the installed patch engine to in-memory class bytes and checks the resulting call sites. It checks all three existing `put` barriers, the guarded `IntBuffer` observer, public access, the Viewpoint scanner and add-on class references including lambda targets. No game classes are replaced in a running client. The agent and test fixtures stay out of both shipped JARs.

First verify delivery on B580 in 2D, then in a stable daylight scene with a wall, floor and vehicle. Check the filename, one new TXT per request, `stateRestored`, both GL boundaries and `samplePoint=VehiclePass.material.exit`. Check the next ordinary frame and an empty scene. Record any missing measurements before comparing A750/A770. Stop on any system failure; never repeat a crash, reboot or display-loss scenario.

For an in-game check, join a server without ArcFrame in its mod list. Open the Diagnostics tab after joining and verify the adapter and status remain visible. Check the four-second notification on 3D entry. Toggle telemetry on, wait for two samples, then turn it off with logging enabled. Check the next summary for `GPU telemetry off`.

## Русский

Скрипт сборки запускает несколько тестов без игры, контекста OpenGL и счётчиков Windows. `FrameIntervalsSmoke` проверяет окно выборки, процентили и паузы, а `CompatibilitySmoke` сверяет версии игры и хеши Viewpoint. `GpuDiagnosticsSmoke` проверяет семейства Arc, загрузку движков и показания памяти. `PatchStatusSmoke` охватывает счётчики хуков, вход, пропуск, конфликты и приоритет ошибок. `PanelSmoke` имитирует API Viewpoint и проверяет пять вкладок, показания без Lua и переключатель телеметрии. `StatusToastSmoke` проверяет, что уведомление видно четыре секунды, а также повторный вход и запоздалые хуки.

`LoadOrderSmoke` проверяет оба порядка загрузки JAR в изолированных загрузчиках классов. Он вызывает хук запуска напрямую, без вызова основного метода Viewpoint. `ReportSmoke` проверяет фоновую запись TXT в папку сборки. Тест использует искусственные показания GPU и ресурсы тестовых классов, проверяет случаи, когда счётчики отсутствуют или устарели. Имитация ImGui воспроизводит отсутствие текущего контекста после подтверждения. Поведение нативного кода этот тест не проверяет. Содержимое `fixtures/` не входит в поставляемые JAR.

Для отдельной проверки на Lua 5.1 выполните `lua tests/SettingsSyncSmoke.lua` из корня репозитория. Тест проверяет необязательную синхронизацию настроек, интервал опроса и работу без связи с Java.

`ViewpointProfilerBridgeSmoke` проверяет сводку из кэша, десятичные запятые и маскирование имён. `ReportSmoke` сверяет сохранённый снимок с TXT. `AlchemistIndirectSmoke` проверяет счётчики режимов, сбои VBO, очистку и выделение памяти после прогрева. `VehicleShaderFixSmoke` проверяет замены и смешивание материалов. `PanelSmoke` проверяет 5 вкладок и 28 настроек. `LookShaderFixSmoke` проверяет оба режима запуска, пять встроенных пакетов и хеш шейдера.

Для проверки на B580 передайте сборке `-LookPackDirs @($redraw, $moody, $vibrant)` с путями к папкам, содержащим `pack.properties`. `tests/gl/LookPixels.java` побитно сравнит RGBA32F в шести синтетических сценах в скрытом контексте OpenGL. Для отклонённого пакета без базового пакета и без замены проверяется только исходный ресурс.

### Проверка захвата одного кадра

Запускайте `scripts/build.ps1` во временной копии `mod`, `assets`, `scripts` и `tests`. Для публикации собирайте мод в чистой копии репозитория. Скрипт включает в пакет всё содержимое `mod/42.23` и `mod/common`. Нужны JDK 25 и проверенные JAR игры 42.23.0, Viewpoint 0.1.7.2 и ZombieBuddy 2.3.4. Сборка заменяет ZIP во временной копии. Тест Lua запустите отдельно.

- `PanelSmoke` загружает схему настроек через Viewpoint, создаёт `HostPage`, обрабатывает нажатия, обновляет статус и считает созданные файлы. Также проверяет сохранённые состояния, одновременный опрос, отсутствие каталога и повторную попытку. В текущей схеме нет `dumpReport`, поскольку HostPage показывает все неиспользованные ключи. Для старого API с `value` и `onChange`, но без `button`, есть `build/legacy/settings.properties`. Обработчик проверяется на имитации старого API. Этот файл не должен попасть в пакет 0.1.7.2.
- `OneFrameCaptureSmoke` работает в отдельной JVM. Вместо настоящих вызовов GL тест записывает операции, имитирует поток рендера и подставляет тестовые поля Viewpoint. Он проверяет тайм-ауты и гонки, совместимость ABI, Iris, сбои чтения и восстановление состояния, каскады, входные данные перед MDI, ожидания и переходы к началу буфера, шейдеры, время кадра, память и приватность. Примеры: `build/work-*/capture/{complete,partial,2D,timeout}.txt`.
- `HookAbiSmoke` с помощью тестового агента запускает преобразование аннотаций ZombieBuddy, применяет патчи к байткоду в памяти и проверяет места вызовов. Тест охватывает все три барьера `put`, защиту наблюдателя `IntBuffer`, публичный доступ, сканер Viewpoint и ссылки из классов аддона, включая цели лямбда-выражений. В работающем клиенте классы игры не заменяются. Агент и тестовые данные не входят в поставляемые JAR.

Сначала проверьте сохранение отчёта на B580 в 2D, затем в стабильной дневной сцене со стеной, полом и машиной. Проверьте имя файла, один новый TXT на запрос, `stateRestored`, обе границы проверки GL и `samplePoint=VehiclePass.material.exit`. Проверьте следующий обычный кадр и пустую сцену. Перед сравнением с A750/A770 отметьте недостающие замеры. При системном сбое остановитесь. Не повторяйте тест после вылета, перезагрузки или пропажи видеосигнала.

Для проверки в сетевой игре подключитесь к серверу без ArcFrame в списке модов. На вкладке Diagnostics проверьте, видны ли видеокарта и статус. При входе в 3D проверьте четырёхсекундное уведомление. Включите телеметрию, дождитесь двух замеров и выключите её при включённом журнале. В следующей сводке должна появиться строка `GPU telemetry off`.
