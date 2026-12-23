# Intel Arc B580 и Vulkan: подготовка к Viewpoint alpha 0.2

[English](VULKAN_ARC_INTERNALS.md) · **Русский** · [К README](../README_RU.md)

> [!NOTE]
> Это техническое исследование перед выходом Viewpoint alpha 0.2 с Vulkan. **ArcFrame 1.1.6 поддерживает только OpenGL в Viewpoint 0.1.7.2.** Замеры сделаны вне игры, без кода alpha 0.2.

[VERIFIED] 22 декабря 2026 года на B580 под Windows x64 проверили вычислительные шейдеры, метки времени, сохранение и загрузку `VkPipelineCache`, Validation, SyncVal и захват RenderDoc. Для шейдера `pressure` компилятор Intel выбрал SIMD16 и использовал 9 408 байт памяти scratch для выгрузки регистров.

В первой серии из девяти вариантов медиана времени создания одного конвейера составила 65,0782 мс с пустым кэшем приложения и 0,0153 мс после загрузки кэша из файла. При повторе с пустым кэшем она упала до 0,0138 мс. При поиске рывков стоит отдельно измерять задержку при первом использовании каждого варианта материала.

`[VERIFIED]` означает измерение или проверку файла, `[BYTECODE-VERIFIED]` указывает на проверку байткода. Риски для игры помечены `[HYPOTHESIS]`. В тесте нет окна, полноценной сцены, PBR и XeSS. Данные от тестировщиков в замеры не входили.

## 1. Инструменты и условия проверки

[VERIFIED] До установки в `PATH` был системный `vulkaninfo.exe`, переменной `VULKAN_SDK` не было. SDK установили с `copy_only=1`, RenderDoc распаковали из официального ZIP x64. Права администратора не потребовались. Системные `PATH`, слои и настройки драйвера остались прежними.

| Компонент | Проверка | Результат |
|---|---|---|
| LunarG Vulkan SDK | Каталог выпусков LunarG и журнал установки | `1.4.370.0` |
| Загрузчик и утилиты | `vulkaninfo --summary`, `vulkaninfoSDK --summary` | System32 и SDK видят B580, версия экземпляра `1.4.363` |
| Vulkan Configurator | `vkconfig --version` | `3.5.3` |
| Компилятор GLSL | `glslangValidator --version` | `11:16.7.0` |
| SPIRV-Tools | `spirv-dis --version`, `spirv-val` | `v2026.5-1-gbae21b0e`, все девять модулей прошли проверку |
| Khronos Validation | Манифест и загрузка DLL | `VK_LAYER_KHRONOS_validation` `1.4.370`, реализация `1` |
| RenderDoc | `renderdoccmd --version`, наличие `qrenderdoc.exe` | `1.47` x64, захват прочитан через CLI |

Подписи установщиков и извлечённых файлов `qrenderdoc.exe` и `renderdoccmd.exe` действительны. SHA-256 SDK совпал со значением в каталоге LunarG. GUI не открывали. Для проверки хватило переменных окружения текущего процесса и его потомков. Установка для всех пользователей и системная регистрация слоя RenderDoc требуют подтверждения UAC.

## 2. Устройство, драйвер и слои

[VERIFIED] Профиль устройства получили командой `vulkaninfoSDK --json=0 -o b580-vulkaninfo.json`. Текстовый вывод дополнил профиль сведениями о памяти и поверхности Win32. По трассе загрузчика проверили, какой драйвер Vulkan (ICD) и какие слои попали в процесс.

| Поле | Результат |
|---|---|
| GPU | `Intel(R) Arc(TM) B580 Graphics`, дискретная, 20 Xe-ядер по IGCL |
| `vendorID`, `deviceID` | `0x8086`, `0xe20b` |
| `apiVersion`, `conformanceVersion` | `1.4.364` (`4211052`), `1.4.2.0` |
| `driverVersion`, Windows | `101.9261` (`1664045`), `32.0.101.9261` |
| `driverID` | `DRIVER_ID_INTEL_PROPRIETARY_WINDOWS` |
| `pipelineCacheUUID` | Совпал с заголовками кэшей при загрузке |

### Цепочка загрузки и SHA-256

Список модулей сняли после создания первых вычислительных конвейеров. Значение `VulkanDriverName` в разделе видеоадаптера HKLM указывало на манифест Intel. В манифесте указан файл `igvk64.dll` в том же каталоге. Для x86 есть `VulkanDriverNameWow`.

| Файл | Версия файла | Загружен | SHA-256 |
|---|---|---|---|
| `igvk64.json` | Формат `1.0.0`, API `1.4.364` | Манифест ICD | `4097eeed51ad754e552b72db395397d6e9f9fdc60f6bbe8ad987d74c27fddf3c` |
| `igvk64.dll` | `32.0.101.9261` | Да | `60af83cb8a3af9b2e07e444758b16191bb7b3061cb86dc5dfde96b2d3aa87eac` |
| `igc64.dll` | `32.0.101.9261` | Да | `07271c6a3d1ee4ef509c07425590c9885015927761b62e3f4d5707068622c31a` |
| `igc-default64.dll` | `32.0.101.9261` | Да | `7550a60b64c6612183e0c23fb0fea3edf0b62bc3e52aebc0f78cbaf6e05ebcc5` |
| `igc-fallback64.dll` | `32.0.101.9261` | Нет | `f0a75c0bbf6c06007f8ec2e730f919a6b22c0a2958818cac0752316136fae702` |
| `igdgmm64.dll` | `32.0.101.9261` | Да | `cbdaf5a74d18f226562d44240463b8a559b689a1aec5f7b89d265dc666725c04` |
| `vulkan-1.dll` | `1.4.363.0` | Да | `5ba8334df93e2c00558da4a2e69db77df4ef0cd46c819e052faecf1898f6df96` |

По одной `igc64.dll` нельзя определить, какой компилятор выбрал драйвер. В процессе была и `igc-default64.dll`. Модуля `igc-fallback64.dll` в списке не было.

### Реестр и неявные слои

В обеих разрядностях `SOFTWARE\Khronos\Vulkan` в HKCU отсутствовали `Drivers`, `ImplicitLayers` и `ExplicitLayers`. В HKLM из этих разделов был только `ImplicitLayers`. Предупреждение `Registry lookup failed to get layer manifest files` появлялось и при успешном выборе ICD. Проверяйте `vkCreateInstance layer callstack` и `Inserted device layer` в журнале конкретного процесса.

| Манифест x64 | Реестр / условие | В обычном `vulkaninfoSDK` | Что проверить при сбое |
|---|---|---|---|
| `<STEAM_DIR>\SteamOverlayVulkanLayer64.json` | `0`, `ENABLE_VK_LAYER_VALVE_steam_overlay_1=1` | `VK_LAYER_VALVE_steam_overlay` доступен, не загружен | Проверить Present или захват без оверлея |
| `<STEAM_DIR>\SteamFossilizeVulkanLayer64.json` | `0`, `ENABLE_VK_LAYER_VALVE_steam_fossilize_1=1` | `VK_LAYER_VALVE_steam_fossilize` доступен, не загружен | Сравнить время создания конвейеров при одинаковых слоях |
| `obs-vulkan64.json` | `1`, отключён | `VK_LAYER_OBS_HOOK` не загружен | Не совмещать захват OBS с диагностическим захватом |
| `renderdoc.json` | Системной записи нет | `VK_LAYER_RENDERDOC_Capture` загружен только в отдельном тесте | Проверить журнал загрузчика и убрать другие перехватчики |

При обычной проверке активных неявных слоёв не было. В этих ветках не нашлось манифестов RTSS, Discord, PresentMon или Intel Arc. Steam может изменить окружение при запуске. Проверка не исключает перехватов вне Vulkan Loader. Конфликт LWJGL с конкретным слоем не подтверждён.

## 3. Возможности B580

### Память и ReBAR

| Heap | Размер, байт | Бюджет на момент опроса, байт | Использование процесса, байт | Флаг |
|---|---:|---:|---:|---|
| 0 | 12 706 643 968 | 11 901 272 064 | 4 096 | `DEVICE_LOCAL` |
| 1 | 17 073 977 344 | 16 268 670 976 | 0 | Нет |

| Тип | Heap | Флаги памяти |
|---|---:|---|
| 0 | 0 | `DEVICE_LOCAL` |
| 1 | 0 | `DEVICE_LOCAL` |
| 2 | 1 | `HOST_VISIBLE`, `HOST_COHERENT` |
| 3 | 1 | `HOST_VISIBLE`, `HOST_COHERENT`, `HOST_CACHED` |
| 4 | 0 | `DEVICE_LOCAL`, `HOST_VISIBLE`, `HOST_COHERENT` |

[VERIFIED] **ReBAR включён.** Intel Control Library вернула `resizable_bar_supported=1`, `resizable_bar_enabled=1`. Level Zero подтвердил оба флага, но вернул нулевой размер BAR. Тип 4 даёт CPU доступ к локальной куче Vulkan объёмом 11,83 ГиБ. Отдельной кучи с ограничением 256 МиБ нет. Стенд отобразил в адресное пространство процесса 524 288 байт типа 4 и проверил запись и чтение. Физический размер окна PCI и скорость передачи всей VRAM не измеряли.

`maxMemoryAllocationCount = 4 362 339`, `maxMemoryAllocationSize = 4 294 901 760` байт. Ограничение отдельного выделения действует даже при большем объёме кучи. Бюджет меняется со временем. Проверяйте `memoryTypeBits` для каждого ресурса, даже если у двух типов одинаковые флаги.

### Очереди, метки времени и вычисления

| Семейство | Очередей | Флаги | `timestampValidBits` | Present Win32 |
|---|---:|---|---:|---|
| 0 | 1 | `GRAPHICS`, `COMPUTE`, `TRANSFER`, `SPARSE_BINDING` | 64 | Да |
| 1 | 4 | `COMPUTE`, `SPARSE_BINDING` | 64 | Да |
| 2 | 2 | `TRANSFER`, `SPARSE_BINDING` | 64 | Да |
| 3 | 2 | `VIDEO_DECODE_KHR` | 64 | Нет |

API сообщает `timestampPeriod = 52,0833320618` нс. Стенд использовал очередь 0 семейства 0. По числу очередей нельзя судить, сколько задач исполняется параллельно.

| Свойство | Значение |
|---|---|
| `subgroupSize`, минимум и максимум | 32; диапазон 16–32, `subgroupSizeControl=true` |
| `requiredSubgroupSizeStages` | `COMPUTE`, `TASK_EXT`, `MESH_EXT` |
| `maxComputeSharedMemorySize` | 49 152 байта SLM на группу |
| `maxComputeWorkGroupInvocations` | 1 024 |
| `maxComputeWorkGroupSize` | 1 024 × 1 024 × 64; действует также предел общего числа вызовов |
| `maxComputeWorkGroupCount` | 65 536 × 65 536 × 65 536 |
| `maxComputeWorkgroupSubgroups` | 64 |

### Расширения устройства и вывод на экран

В таблице приведена часть из 167 расширений устройства. В скобках указана ревизия. Возможности отдельных слоёв SDK в список не входят.

| Назначение | Доступно | Отсутствует |
|---|---|---|
| Память | `VK_EXT_memory_budget` (1), `VK_EXT_memory_priority` (1), `memoryPriority=true` | |
| Вычисления | `VK_EXT_subgroup_size_control` (2), `VK_KHR_buffer_device_address` (1) | |
| Рендеринг | `VK_KHR_dynamic_rendering` (1), `VK_KHR_synchronization2` (1) | `VK_EXT_shader_object` |
| Дескрипторы | `VK_EXT_descriptor_indexing` (2), `VK_KHR_push_descriptor` (2) | |
| Компиляция | `VK_EXT_graphics_pipeline_library` (1), `VK_EXT_pipeline_creation_cache_control` (3), `VK_EXT_pipeline_creation_feedback` (1), `VK_KHR_pipeline_executable_properties` (1) | |
| Трассировка | `VK_KHR_ray_query` (1), `VK_KHR_ray_tracing_pipeline` (1), `VK_KHR_acceleration_structure` (13) | |
| Геометрия | `VK_EXT_mesh_shader` (1), `taskShader=true`, `meshShader=true` | |
| Масштабирование | `VK_KHR_shader_float16_int8` (1), `VK_KHR_shader_integer_dot_product` (1), `VK_KHR_cooperative_matrix` (2) | `VK_INTEL_shader_integer_functions2` |
| Обмен между API | `VK_KHR_external_memory_win32` (1), `VK_KHR_external_semaphore_win32` (1) | |
| Вывод | `VK_KHR_swapchain` (70), `VK_EXT_full_screen_exclusive` (4) | `VK_KHR_present_id`, `VK_KHR_present_wait` |

Драйвер сообщает `shaderFloat16`, `shaderInt8`, `shaderIntegerDotProduct` и `cooperativeMatrix`. Для матриц заявлена стадия compute. Поддержку конкретной версии XeSS нужно проверить при инициализации библиотеки. В тесте глобального освещения (GI) аппаратные запросы лучей не использовали. Для поверхности Win32 `vulkaninfo` вернул `PRESENT_MODE_IMMEDIATE_KHR` и `PRESENT_MODE_FIFO_KHR`, от 2 до 16 изображений. При создании окна игры опросите поверхность заново.

**Bindless.** `maxBoundDescriptorSets = 32`, `maxPushDescriptors = 32`. Лимит для samplers, sampled images, storage images, uniform buffers и storage buffers составляет 33 554 432 по каждому виду на стадию и на набор. Такие же пределы действуют с `UpdateAfterBind`. Общий `maxUpdateAfterBindDescriptorsInAllPools = 33 554 432`, `maxPerStageUpdateAfterBindResources = 33 554 432`. Динамических UBO и SSBO допускается по 16 на набор, обычных input attachments по 7 на стадию и набор.

Доступны `runtimeDescriptorArray`, `descriptorBindingPartiallyBound`, `descriptorBindingVariableDescriptorCount` и неравномерная индексация sampled images и storage buffers. Для входных вложений `shaderInputAttachmentArrayNonUniformIndexing=false`. Это пределы API. Доступную память нужно проверять отдельно.

### Alchemist и Battlemage

На стенде была только B580. Модели и PCI ID взяты из INF Intel, форматы команд вычислительного блока из Intel Compute Runtime: [Xe-HPG](https://github.com/intel/compute-runtime/blob/2dcb72b63593343159e7ea612f8f40759e28cc84/shared/source/generated/xe_hpg_core/hw_cmds_generated_xe_hpg_core.inl) и [Xe2-HPG](https://github.com/intel/compute-runtime/blob/2dcb72b63593343159e7ea612f8f40759e28cc84/shared/source/generated/xe2_hpg_core/hw_cmds_generated_xe2_hpg_core.inl). Размер регистра общего назначения (GRF) сверили с [моделью IGA](https://github.com/intel/intel-graphics-compiler/blob/c196c98ca2256a2222a3d8db9781e986229af93b/visa/iga/IGALibrary/Models/Models.cpp#L286).

| Семейство | Модели и PCI ID из INF | Размер GRF | Варианты ширины в описании команд |
|---|---|---:|---|
| Alchemist, DG2, Xe-HPG | A580 `56A2`, A750 `56A1`, A770 `56A0` | 32 байта | SIMD8, SIMD16, SIMD32 |
| Battlemage, BMG, Xe2-HPG | B580 `E20B` | 64 байта | SIMT16, SIMT32 |

Вектор из 16 значений FP32 занимает 64 байта. При плотной укладке это два GRF на Xe-HPG и один на Xe2. Компилятор выбирает распределение регистров, ширину SIMD и обращения к scratch для каждого ядра. На A580, A750 и A770 нужно заново запросить возможности Vulkan и измерить те же три размера группы. Расширения, ReBAR, задержки и порог выгрузки регистров на этих картах могут отличаться.

## 4. Что видно в Intel ICD и IGC

[VERIFIED] Для проверки использовали PE-таблицы из `llvm-readobj`, строки ASCII и UTF-16LE и их смещения в файлах. У `igvk64.dll` 138 экспортов, среди них `vk_icdGetInstanceProcAddr`, `vk_icdNegotiateLoaderICDInterfaceVersion` и `DumpRegistryKeyDefinitions`. У `igc64.dll` 8 экспортов, у `igc-default64.dll` и `igc-fallback64.dll` по 14. Все три библиотеки IGC экспортируют `OpenVulkanCompiler`. Внутренние диагностические функции драйвера не вызывали.

| Категория | Наблюдение | Граница вывода |
|---|---|---|
| Переменные процесса | В `igvk64.dll` есть префикс `INTEL_VULKAN_HDC_INDICATOR_`, формат `%s%p`, значение `1`. Видны `SetEnvironmentVariableA`, проверка через `GetEnvironmentVariableA` и удаление переменной | Внутренний маркер с динамическим суффиксом |
| IGC | Диагностика называет `IGC_ForcePerThreadPrivateMemorySize` переменной окружения, `IGC_PrintfBufferSize` ключом, `IGC_StackOverflowDetection` функцией. Есть ссылки на `IGC_DebugInfoValidation`, `IGC_EnableRelocations` | Строки есть в обеих больших DLL IGC. Действие в Vulkan не проверяли |
| Дамп и статистика | `CommandBufferDump`, `igvkDumpDiskCacheKernelsStatsFileName.txt`, `igvkDumpPipelinesStatsFileName.txt`, `igvkMemoryRequirementsDump.dump`, `ShaderCacheStats` | Имена файлов и каталогов не раскрывают способ включения |
| Параметры компилятора | `-dumpVISAJsonStats`, `-dumpVISASendInfoStats`, `-dumpToCurrentDir`, `-shaderDumpRegexFilter`, устаревший `-dumpvisa` | Строки параметров vISA. Передача из LWJGL через окружение не подтверждена |
| Реестр | `SOFTWARE\INTEL\IGFX\VULKAN`, `Software\Intel\Display\igfxcui\3D`, `ShaderCacheForceDisabled`, `OfflineShaderCacheFile` | Ветка `3D` есть в HKLM, оба значения там отсутствуют. Веток `IGFX\Vulkan` и `IGFX\IGC` в проверенных HKLM/HKCU нет |
| Профили приложений | `VK::DriverConfiguration::InitAIL`, `PresentOverD3D12ByBlit`, `VkDeviceMemoryResidencyTrimming`, `ScratchSpaceDeferredResidency`, `MaxStoreToDiskCacheOn32BitCount`, `ForceGraphicsPipelineLibraryCompilerOptimizationOption` | Привязка этих правил к Project Zomboid не установлена |

Поиск не выявил литерала `IGVK_` в ICD и `ShaderDumpEnable` в обеих больших DLL IGC. В открытом коде Intel [ReadIGCEnv](https://github.com/intel/intel-graphics-compiler/blob/c196c98ca2256a2222a3d8db9781e986229af93b/IGC/common/igc_regkeys.cpp#L467) строит имена с `IGC_`. В [перечне флагов](https://github.com/intel/intel-graphics-compiler/blob/c196c98ca2256a2222a3d8db9781e986229af93b/IGC/common/igc_flags.h) есть `ShaderDumpEnable`, `DumpToCurrentDir` и `DumpToCustomDir`. Динамические имена по строкам около вызовов API восстановить не удалось. Неизвестно, какие флаги вошли в эту сборку. Рабочий переключатель выгрузки SPIR-V или ISA через окружение не подтверждён. Настройки драйвера не меняли.

**Дисковый кэш.** На стенде был каталог `<USERPROFILE>\AppData\LocalLow\Intel\ShaderCache`. В `AppData\Local\Intel` одноимённого каталога не было. В ICD есть строка `\Intel\ShaderCache`. При первом запуске появился файл размером 40 822 байта. Он вырос до 170 702 байт при сборе статистики и до 171 688 байт при валидации. При повторных запусках `warm` в наблюдаемых каталогах изменений не было. Сравнивали снимки файловой системы по времени, принадлежность операций процессу через ETW не проверяли. Системные кэши не очищали. Кэш приложения хранился отдельно.

## 5. [BYTECODE-VERIFIED] Обмен между OpenGL и Vulkan в Viewpoint 0.1.7.2

Проверили состав JAR, нативные символы и вызовы в байткоде через `jdx` и `javap`. BCI означает смещение инструкции в байткоде метода. Анализ охватывает только сборку Viewpoint от 15 декабря. Сборку от 20 декабря не исследовали.

| Компонент | Файл | SHA-256 |
|---|---|---|
| Project Viewpoint `0.1.7.2` | `Viewpoint.jar` | `5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485` |
| Project Zomboid `42.23.0` | `<GAME_DIR>\projectzomboid.jar` | `88987df1947615122ef2e565f16ea61ad8c090e32107efed7511416ca45e436f` |

| Где | Что обнаружено |
|---|---|
| PZ | LWJGL core `3.4.1 STABLE`, 0 классов `org.lwjgl.vulkan`. `Display.create()V` создаёт окно GLFW, делает контекст GL текущим, вызывает `GL.createCapabilities` и `glfwSwapBuffers` на BCI 198, 296, 299, 325 соответственно |
| Viewpoint | `viewpoint/notices/LWJGL.txt` указывает `lwjgl-vulkan 3.4.1`. В JAR 3 840 классов `org.lwjgl.vulkan`. Среди 2 464 классов Viewpoint нашлись 42 прямых вызова `vk*`, все в `viewpoint.upscale` |
| Нативные библиотеки | В проверенных JAR и файлах игры нет собственной `vulkan-1.dll`, привязок или нативных библиотек shaderc и VMA. В GLFW есть ссылка на `vulkan-1.dll`, в `Configuration` есть настройки shaderc. Файлы поставщиков вне проверенных каталогов не изучали |

`Upscaling` на BCI 58 и `FrameGeneration` на BCI 29 вызывают `VulkanDevice.open`. Код проверяет `GL_EXT_memory_object_win32` и `GL_EXT_semaphore_win32`, запрашивает Vulkan 1.3, сопоставляет UUID устройств и запрашивает внешнюю память и семафоры Win32.

| Метод `VulkanDevice` | Вызов | BCI |
|---|---|---:|
| `instance` | `vkCreateInstance` | 69 |
| `device` | `vkCreateDevice` | 162 |
| `submit(Lorg/lwjgl/vulkan/VkCommandBuffer;JJ)V` | `vkQueueSubmit` | 89 |

В проверенном коде Viewpoint нет прямых вызовов отрисовки Vulkan, `vkCmdDispatch`, создания графического конвейера и Present. Упоминание Vulkan в журнале этой версии совместимо с отрисовкой через OpenGL.

## 6. Измерения на B580

### A. Шейдеры, Xe2 ISA и память

[VERIFIED] Стенд на C++ собрали с Clang 23.1.4 x64 и `vulkan-1.lib` из SDK. Для каждого размера группы запускали `glslangValidator -V --target-env vulkan1.1`, `spirv-val` и `spirv-dis`. Приложение запрашивало Vulkan 1.3. Один SSBO содержал входную сетку и отдельную область результата. На каждый dispatch приходилось 65 536 вызовов шейдера.

- `base`: чтение, линейное преобразование, запись. CPU проверяет каждый результат.
- `trace`: луч проходит до 40 шагов по сетке плотности с выборками из буфера, развилками, затуханием и ранним выходом. Направление зависит от двух значений в общей памяти группы (SLM).
- `pressure`: 64 отдельных `vec4` сохраняют значения между восемью итерациями. Итог зависит от всех векторов. Динамической индексации приватного массива нет.

В первых двух сериях сосед для крайнего потока `trace` зависел от размера группы. В третьей серии пары задаёт `lane ^ 1u`. Для каждого шейдера контрольные суммы совпали во всех трёх группах и с включённой валидацией. **Для сравнения размеров группы использовали только третью серию.**

Два вызова `vkCmdWriteTimestamp` ограничивали интервал от `TOP_OF_PIPE` до `BOTTOM_OF_PIPE`. После трёх прогревочных запусков взяли медиану 11 измерений. CPU ждал завершения очереди между запусками. Ожидание CPU в интервал GPU не входит. Слои захвата и Validation были выключены. При создании конвейера включили `CAPTURE_STATISTICS` и `CAPTURE_INTERNAL_REPRESENTATIONS`.

| Ядро | `local_size_x` | SIMD | Инструкции GEN | GRF по операндам | Scratch, байт | SLM, байт | GPU, мс |
|---|---:|---:|---:|---:|---:|---:|---:|
| base | 64 | 32 | 14 | 15 | 0 | 0 | 0,002031 |
| base | 128 | 32 | 14 | 15 | 0 | 0 | 0,002031 |
| base | 256 | 32 | 14 | 15 | 0 | 0 | 0,002031 |
| trace | 64 | 32 | 1 030 | 127 | 0 | 256 | 0,014740 |
| trace | 128 | 32 | 1 030 | 127 | 0 | 512 | 0,014427 |
| trace | 256 | 32 | 1 027 | 127 | 0 | 1 024 | 0,015260 |
| pressure | 64 | 16 | 2 396 | 126 | 9 408 | 0 | 0,392708 |
| pressure | 128 | 16 | 2 396 | 126 | 9 408 | 0 | 0,388385 |
| pressure | 256 | 16 | 2 396 | 126 | 9 408 | 0 | 0,396875 |

**Откуда взялась ISA.** `vkGetPipelineExecutablePropertiesKHR` вернул ширину подгруппы каждого ядра. `vkGetPipelineExecutableStatisticsKHR` вернул число инструкций, блоков, циклов, объём scratch и SLM. `vkGetPipelineExecutableInternalRepresentationsKHR` вернул 0 представлений во всех девяти случаях. Машинный код из собственных сериализованных кэшей разобрали с помощью Intel Graphics Assembler из состава драйвера (`iga64.dll`, `IGA 1.1.0-int-065c6a51f3dd`, `IGA_XE2`). Данные кэша при анализе не исполняли и не изменяли.

В этих файлах код начинался со смещения 1 252, длина с выравниванием хранилась по смещению 964. Проверили заголовок, UUID, границы, `EOT` и совпадение байтов кода в копиях `cold` и `warm`. Во всех девяти случаях число декодированных инструкций совпало со статистикой Vulkan. Формат за пределами заголовка зависит от драйвера. После обновления эти смещения нужно проверить заново.

**Как читать GRF.** В таблице посчитаны разные физические номера `rN` в операндах и диапазонах чтения и записи IGA, включая многорегистровые операции. У `pressure` встречается 126 номеров, у `trace` 127. Это число не показывает пик одновременно живых значений. Драйвер не сообщил точный размер блока регистров, выделенного IGC. У всех трёх шейдеров встречается `r127` в завершении потока, поэтому считать расход по старшему номеру нельзя.

**Выгрузка регистров (spill).** У `pressure-128` в статистике указано `Scratch Memory Size = 9408`. В машинном коде есть 239 статических инструкций записи и 162 чтения через `ss[a0.1]`. Диапазоны записей и чтений по отдельности покрывают байты с 0 по 9 407. Обычные обращения к SSBO идут через `bss[a0.0]`. Умножение размера scratch на число вызовов не даёт фактический трафик. Вариант `pressure` выполняет больше арифметики и обращений к памяти, поэтому по этому опыту нельзя выделить долю задержки от spill.

Наименьшая медиана `trace` в этой серии у 128 потоков. Для `pressure-128` отдельные отсчёты доходили до 0,711667 мс. Чтобы выбрать размер группы для игры, сравнение нужно повторить на её шейдерах в нескольких сценах.

### B. Время создания конвейеров и устойчивость кэша

[VERIFIED] Таймер `steady_clock` охватывал один вызов `vkCreateComputePipelines`. Создание модуля, чтение файла и сериализацию исключили. Для каждого варианта выделили свой кэш. В `cold` он пуст, в `warm` новый процесс загружает соответствующий файл после проверки заголовка, PCI ID и `pipelineCacheUUID`. Обе серии прошли без Validation, RenderDoc и флагов захвата статистики. `driver_ns` и `feedback` получены через Pipeline Creation Feedback. Время включает работу драйвера вокруг компилятора. Чистое время IGC отдельно недоступно.

| Вариант | Первое создание с пустым кэшем, мс | Из файла, мс | Размер, байт |
|---|---:|---:|---:|
| base-64 | 3,9449 | 0,0507 | 1 476 |
| base-128 | 2,3746 | 0,0076 | 1 476 |
| base-256 | 2,3275 | 0,0059 | 1 476 |
| trace-64 | 65,0782 | 0,0153 | 14 532 |
| trace-128 | 65,0601 | 0,0070 | 14 532 |
| trace-256 | 66,1975 | 0,0061 | 14 532 |
| pressure-64 | 100,1653 | 0,0767 | 31 684 |
| pressure-128 | 98,4601 | 0,0489 | 31 684 |
| pressure-256 | 99,5714 | 0,0467 | 31 684 |

В таблице приведены первые замеры с ранней версией `trace`. В третьей серии с исправленным `trace-128` получили 65,0546 мс с пустым кэшем и 0,0067 мс после загрузки кэша из файла. Модули `base` и `pressure` в этих сериях побайтово совпали.

| Первая серия, отдельные процессы | Медиана по 9 вариантам, мс | Подтверждённые попадания в кэш приложения |
|---|---:|---:|
| `cold` | 65,0782 | 0/9 |
| `warm` | 0,0153 | 9/9 |
| `warm2` | 0,0131 | 9/9 |
| `empty2` | 0,0138 | 0/9 |
| `empty3` | 0,0166 | 0/9 |
| `warm3` | 0,0160 | 9/9 |

У пустых кэшей `feedback=1` означает действительные данные. У восстановленных `feedback=3` дополнительно установлен `APPLICATION_PIPELINE_CACHE_HIT`. Повторный запуск с пустым кэшем уже быстрый: кэш приложения не контролирует остальные кэши системы. Для анализа рывков записывайте первый запуск, повтор с пустым объектом и загрузку файла отдельно. Из разницы первых двух строк нельзя вывести гарантированное ускорение.

Общий размер девяти файлов в каждой серии составил 143 076 байт. Два последовательных вызова `vkGetPipelineCacheData` без изменения объекта вернули одинаковые байты. При повторном сохранении в других процессах размер каждого варианта сохранился, SHA-256 различались во всех шести сериях. Код ISA в `cold` и `warm` совпал. При обновлении кэша сохраняйте файл через временную копию, проверяйте совместимость заголовка и отбрасывайте повреждённые данные.

### C. Validation, синхронизация и RenderDoc

[VERIFIED] В отдельном процессе стенд включил `VK_LAYER_KHRONOS_validation`, `VK_EXT_layer_settings`, параметры `validate_sync` и `syncval_record_time_validation`. Обработчик `VK_EXT_debug_utils` принял сообщение при записи команды. Обе контрольные записи стенд сбросил без отправки на GPU.

| Проверка SyncVal | Результат |
|---|---|
| Девять корректных dispatch и контрольная пара с барьером | 0 ошибок |
| `vkCmdFillBuffer`, затем `vkCmdCopyBuffer` для тех же 256 байт без зависимости `TRANSFER_WRITE` / `TRANSFER_READ` | 1 ожидаемая ошибка `SYNC-HAZARD-READ-AFTER-WRITE` на `vkCmdCopyBuffer`, 0 отправок ошибочной записи |

Загрузчик также предупредил о поиске манифестов. При отдельной проверке настройки слоя через переменные окружения в файле сообщений появились `Core Checks` и `Synchronization`. При первом запуске слой сообщил, что `shader_validation_cache.bin` ещё не создан.

**RenderDoc.** В другом процессе без Validation захват `trace-128` занял 534 804 байта. `renderdoccmd convert` прочитал запись. В XML между двумя `vkCmdWriteTimestamp` есть `vkCmdDispatch(512, 1, 1)`, далее `vkQueueSubmit`. Контрольная сумма результата `3046932118` совпала с обычным запуском. Захват охватывает только вычисления без swapchain. Воспроизведение кадра игры в GUI не проверяли.

## 7. [HYPOTHESIS] Риски для Viewpoint alpha 0.2

Каждая строка описывает гипотезу для будущей проверки в игре. В этом опыте не обнаружили утечки памяти, гонки в `igvk64.dll` или потери устройства.

| Риск | Что записать в первый день | Как отделить причины |
|---|---|---|
| Конкурентный доступ к `VkPipelineCache` | Флаги создания, потоки, время `create`, `merge`, `get data`, `destroy`, первый стек ошибки | При обычном создании конвейеров с общим кэшем синхронизацию обеспечивает драйвер. При `EXTERNALLY_SYNCHRONIZED` за изменения отвечает приложение. Проверить сроки жизни, защиту слияния и сохранения. Сравнить с одним потоком, прежде чем подозревать ICD |
| Загрузка чанков Java/LWJGL | На кадр: число отправок и выделений, размеры, время CPU, очередь, fences, бюджет кучи | Сопоставить пики с загрузкой мира, проверить внешнюю синхронизацию доступа к одной очереди, срок жизни буферов и освобождение после fence. Затем сравнить пакетирование команд и подвыделение памяти |
| Барьеры, layout, `VK_ERROR_DEVICE_LOST` | Первое сообщение SyncVal или VUID, ресурс, диапазон, стадии, доступ, владелец, предыдущее и следующее использование | Проверить запись compute в GI, чтение освещения и переход к Present. Ошибка синхронизации не обязательно приводит к `DEVICE_LOST`. Сам код возврата не указывает причину. При потере устройства остановить опыт и сохранить журналы |
| Alt+Tab и swapchain | Размер окна, формат, режим Present, `acquire` / `present`, `OUT_OF_DATE`, `SUBOPTIMAL` | При нулевом размере приостановить вывод. Проверить пересоздание зависимых изображений, ожидание старой работы и повторный опрос поверхности |
| Software RT GI и PBR | Время отдельных dispatch, SIMD, scratch, SLM, число шагов и разрешение | Сравнить одинаковую сцену с GI и без неё. При росте scratch сократить время жизни временных векторов и повторить 64/128/256. Проверить корректность результата |
| Рывки при создании PSO | Ключ варианта материала, первое использование, `vkCreate*Pipelines`, `feedback`, UUID кэша | Разделить холодную компиляцию и ввод-вывод. Для частых вариантов проверить предварительную сборку вне отрисовки кадра |
| Сторонние слои | Фактический список в процессе JVM, `vkCreateInstance`, `vkCreateDevice` и момент сбоя | Сначала обычный запуск, затем отдельные проверки Validation и RenderDoc. Возвращать оверлеи по одному. Регистрация слоя не доказывает его загрузку |

Документация Khronos: [правила работы с кэшем конвейеров](https://github.com/KhronosGroup/Vulkan-Docs/blob/52a587d618bb7be59f3ed023843ac813c65c2247/chapters/pipelines.adoc) (строки 8158–8166 и 8368–8374), [проверка синхронизации с SyncVal](https://github.com/KhronosGroup/Vulkan-ValidationLayers/blob/c1e93ec850aea2a143536a36ec894a5cf60026cb/docs/syncval_usage.md).

## 8. Протокол первого дня

> [!WARNING]
> **Если пропал видеосигнал, драйвер сбросился или игра зависла, прекратите проверку.** Не повторяйте этот сценарий. Сохраните уже собранные материалы. Перед передачей проверьте журналы и `.rdc` на личные данные и чужие ресурсы.

1. Запишите версию PZ, SHA-256 и источник нового JAR, драйвер, `vulkaninfo --summary`, настройки GI, PBR, масштабирования и режим окна. Убедитесь, что игра выбрала Vulkan. Первый проход проведите без ArcFrame 1.1.6, диагностических слоёв и оверлеев. Запишите, какую сцену вы выбрали и сколько времени заняла загрузка. Системный кэш не очищайте.
2. Для Validation откройте отдельный PowerShell в доступном для записи каталоге. В примерах замените `<WORK_DIR>` на каталог с инструментами и при необходимости поправьте версии в путях.

   ```powershell
   $env:VULKAN_SDK = '<WORK_DIR>\tools\VulkanSDK\1.4.370.0'
   $env:VK_ADD_LAYER_PATH = "$env:VULKAN_SDK\Bin"
   $env:Path = "$env:VULKAN_SDK\Bin;$env:Path"
   $log = New-Item -ItemType Directory -Path (Join-Path $PWD ('day1-' + (Get-Date -Format yyyyMMdd-HHmmss)))
   $env:VK_INSTANCE_LAYERS = 'VK_LAYER_KHRONOS_validation'
   $env:VK_VALIDATION_VALIDATE_SYNC = '1'
   $env:VK_VALIDATION_DEBUG_ACTION = 'VK_DBG_LAYER_ACTION_LOG_MSG'
   $env:VK_VALIDATION_REPORT_FLAGS = 'error;warn;info'
   $env:VK_VALIDATION_LOG_FILENAME = Join-Path $log.FullName 'validation.txt'
   $env:VK_LOADER_DEBUG = 'warn,error,layer'
   ```

3. Из этой консоли запустите игру штатным способом с её обычным рабочим каталогом. Сохраните stdout и stderr в `$log.FullName`, отдельно скопируйте журнал игры. Уже работающий Steam может не передать переменные дочерней JVM. В журнале загрузчика найдите `Inserted device layer`. В сообщениях слоя проверьте, есть ли в блоке `CURRENT-VALIDATION-ENABLED` строка `Synchronization`. Если записей нет, проверьте наследование окружения и путь к SDK. Запишите первое сообщение, даже если это предупреждение. Укажите, какое сохранение мира загрузили, какие настройки использовали и когда произошло событие. После выхода закройте консоль.
4. Для RenderDoc откройте новую консоль без Validation. Для переносной версии задайте в окружении целевого процесса следующие переменные. На стенде слой работал без системной регистрации.

   ```powershell
   $env:VK_ADD_IMPLICIT_LAYER_PATH = '<WORK_DIR>\tools\RenderDoc_1.47_64'
   $env:Path = "$env:VK_ADD_IMPLICIT_LAYER_PATH;$env:Path"
   $env:ENABLE_VULKAN_RENDERDOC_CAPTURE = '1'
   ```

5. Из этой консоли откройте `qrenderdoc.exe` из каталога RenderDoc. Если GUI требует системной регистрации слоя, выберите один способ: установщик MSI или `renderdoccmd vulkanlayer --register --system` с правами администратора. В **Launch Application** укажите штатные EXE, аргументы и рабочий каталог. Если загрузчик создаёт отдельную JVM, включите захват дочерних процессов. Убедитесь, что слой попал в процесс рендеринга.
6. На стабильном кадре один раз нажмите клавишу захвата из оверлея. Сохраните `.rdc` в каталог сеанса. В Event Browser найдите GI dispatch, зависимые чтения, PBR и Present. Запишите номера событий, размеры групп и имена ресурсов. Время измеряйте отдельно, в обычном запуске без захвата.

## 9. Что можно перенести в ArcFrame 2.0

Проверены исходники ArcFrame 1.1.4 на коммите `0843a2217239bc03cde20edd34661038cd018037`. Названия `SettingsSync` и `HashGate` обозначают функции проекта. Возможность переноса зависит от ABI будущего Viewpoint.

| Часть | Что сохранить | Что проверить или заменить |
|---|---|---|
| UI / SettingsSync | Схему настроек, обработку изменений в [ViewpointArcB580_Options.lua](../mod/42.23/media/lua/client/ViewpointArcB580_Options.lua#L32), [тест синхронизации](../tests/SettingsSyncSmoke.lua) | Контракт AddonSystem и [ArcBridge](../mod/src/viewpoint_arc017/ArcBridge.java#L37-L96), доступ к `SettingsHub.visible`, имена параметров. Убрать из профиля Vulkan опции GL |
| HashGate | `ArcBuildInfo.viewpointHash()` и отказ для неизвестного JAR в [ArcCompatibility](../mod/src/viewpoint_arc017/ArcCompatibility.java#L70-L98) | Составить новый список допустимых SHA-256 после проверки ABI, мест вызовов и внедрения хуков. Старые хеши не разрешают запуск на 0.2 |
| GPU | Классификацию A/B и обработку неизвестного адаптера из `ArcGpu`, сведения ОС из `WindowsGpu` | [ArcGpu](../mod/src/viewpoint_arc017/ArcGpu.java#L129-L139) вызывает GL. Использовать реально выбранный `VkPhysicalDevice`, PCI ID, UUID и свойства драйвера |
| TXT | [Снимки состояния](../mod/src/viewpoint_arc017/ArcDiagnostics.java#L285) и [запись файла](../mod/src/viewpoint_arc017/ArcDiagnostics.java#L604-L614), интервалы и телеметрию | Заменить снимок GL отчётом о Vulkan: очереди, бюджеты, PSO, `VkResult`, VUID, первая ошибка SyncVal. Доступ к Vulkan оставить в основном модуле, вне ограниченного AddonSystem |
| Отсечение сцены в Java | Только независимые от API проверки, если они обнаружатся при сверке новой версии | Готовый модуль отсечения сцены в 1.1.4 не подтверждён. [Patch_SceneDrawerFrame](../mod/src/viewpoint_arc017/Patch_SceneDrawerFrame.java#L5-L15) защищает FrameStream. [VehicleProbe](../mod/src/viewpoint_arc017/VehicleProbe.java#L65) не повторяет фильтр frustum/FarOcclusion. Невидимые слои одежды пропускает шейдер |

`ArcBarriers`, `AlchemistIndirect`, захват состояния GL и подмены GLSL требуют отдельного проектирования. До проверки alpha 0.2 нет оснований включать обходные решения для драйвера или менять стабильное поведение B580.

## 10. Условия повторной проверки

Для сверки результатов нужны девять вариантов шейдеров, шесть серий кэша в отдельных процессах и по 11 отсчётов GPU после прогрева. У каждого варианта проверьте запись всех 65 536 результатов. Для каждого шейдера сравните контрольные суммы между размерами группы и с включённой валидацией. В контрольном тесте SyncVal ожидается одна ошибка при записи команды без барьера.

При повторе кэш драйвера уже может содержать нужный код. Разбор ISA зависел от версии драйвера и хеша IGA. Исходники стенда, кэши, двоичные файлы, захваты и журналы в репозиторий не входят. При исследовании не меняли ArcFrame, Viewpoint, файлы и ключи реестра драйвера. Драйвер обновлял свой кэш при обычной работе.
