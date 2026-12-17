<p align="center"><img src="assets/logo.svg" width="144" height="144" alt="ArcFrame logo"></p>

# ArcFrame

[English](README.md) · **Русский**

ArcFrame исправляет работу OpenGL-рендера Project Viewpoint на Intel Arc B580 в Project Zomboid. Это неофициальный патч.

[Мастерская Steam](https://steamcommunity.com/sharedfiles/filedetails/?id=3856928158) · [Скачать сборку и SHA-256](https://github.com/xhthc/arcframe/releases/tag/v1.0.0-pz42.23.0-vp0.1.7.2) · [История изменений](mod/42.23/media/viewpoint/addons/intel-arc-fix/CHANGELOG.md)

## Совместимость

**Текущая сборка только для Project Zomboid 42.23.** Патч рассчитан на **42.23.0** (`bda9fe80f6`). Более поздние версии 42.23.x не поддерживаются. Поддержка 42.22.2 прекращена. Для этой версии доступен [архивный релиз 42.22.2](https://github.com/xhthc/arcframe/releases/tag/v1.0.0).

Проверено в игре на **Intel Arc B580** (драйвер Windows `32.0.101.9261`) с **Project Viewpoint 0.1.7.2** и **ZombieBuddy 2.3.4**. Intel Arc A750 пока не проверена. Прирост FPS не измерялся.

**Варианты запуска Steam:** На B580 режим 3D в Viewpoint заработал и через обычный запуск, и через **Alternate Launch**. В одном тесте с обычным запуском первый переход из изометрии в 3D занял около 38 секунд, после чего игра продолжилась.

ArcFrame [проверяет SHA-256 файла Viewpoint.jar](mod/src/viewpoint_arc017/ArcCompatibility.java). Подходят проверенный в игре файл 0.1.7.2 и ранее проверенный 0.1.7.1. С другим файлом патч не активируется, даже если номер версии совпадает.

## Что меняет ArcFrame

- **[Шейдеры](mod/src/viewpoint_arc017/ShaderFix.java).** Переименовывает зарезервированное в GLSL имя `sample` в `epipolar.glsl`, переводит тесселяцию Iris на GLSL 400 core и отсекает неверные индексы костей и некорректные координаты вершин. Во входном шейдере XeSS добавляет проверки глубины и векторов движения. Выбранный режим XeSS не меняется.
- **[Синхронизация GPU](mod/src/viewpoint_arc017/FrameStreamSync.java).** Размер кольцевого буфера FrameStream по умолчанию задан как 256 МиБ. GPU-фенсы не дают переиспользовать ещё занятый участок буфера. [Барьеры памяти OpenGL](mod/src/viewpoint_arc017/ArcBarriers.java) добавлены в отдельные проходы рендера, в том числе для теней, ламп, ландшафта и постобработки.
- **[Кэш поз](mod/src/viewpoint_arc017/BakedPoseCache.java).** Проверяет раскладку повторно используемого слота модели. Если она изменилась, сбрасывает соответствующую запись в `BakedPoses`.
- **Arc Safe.** Опциональный режим отключает FrameBetween и генерацию кадров FSR. XeSS Native AA остаётся доступен.

Настройки и экспорт диагностики находятся в **Viewpoint → Settings → Advanced → Addons → ArcFrame**. В ранних архивах 1.0.0 пункт назывался **Intel Arc Fix & Diagnostics**. Патч оставляет штатное освещение помещений Viewpoint. Light Fix и другие аддоны устанавливаются отдельно.

## Установка

Установите [ZombieBuddy по инструкции](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853). Включите по порядку ZombieBuddy, [Project Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) и ArcFrame. Отключите старые Arc-патчи и Stream Fix. Если ставили ArcFrame вручную, перенесите локальную копию из `mods` перед включением версии из Мастерской. Перезапустите игру и пройдите штатную проверку модов ZombieBuddy.

Для ручной установки на Windows скачайте полный ZIP с модом по ссылке выше и запустите [установщик](scripts/install.ps1) из корня репозитория:

```powershell
powershell -NoProfile -File .\scripts\install.ps1 -ZipPath "C:\Downloads\ArcFrame-42.23.0-vp0.1.7.2.zip"
```

С `-WhatIf` можно посмотреть путь установки без записи файлов. Для проверки архива передайте его SHA-256 из релиза через `-Sha256`. Установщик не перезаписывает существующую локальную копию. Не включайте копию из Мастерской одновременно с локальной. ZombieBuddy скрипт не настраивает: включите мод и одобрите его в игре как обычно.

## Что где лежит

- [mod/](mod/): Java-патчи, аддон настроек Viewpoint и метаданные мода.
- [assets/](assets/): иконка, обложка и превью для Мастерской.
- [scripts/](scripts/): сборка двух JAR и ZIP с модом.
- [tests/](tests/): проверки интервалов между кадрами, версий игры и хэшей Viewpoint.

Папка мода и его ID по-прежнему называются `Viewpoint_ArcB580_017`, чтобы существующие профили и зависимости продолжили работать.

## Сборка из исходников

Нужны JDK 25 и локальные клиентские JAR игры, ZombieBuddy и Viewpoint указанных выше версий. Для релиза использовали Eclipse Temurin `25.0.5.1` на Windows. Скрипт не скачивает, не распространяет и не изменяет зависимости. Запустите в PowerShell:

```powershell
powershell -NoProfile -File .\scripts\build.ps1 -GameJar "C:\path\to\projectzomboid.jar" `
  -ZombieBuddyJar "C:\path\to\ZombieBuddy.jar" `
  -ViewpointJar "C:\path\to\Viewpoint.jar"
```

Скрипт собирает два JAR под Java 21, запускает оба теста и создаёт `build/ArcFrame-42.23.0-preview.zip`. Сверьте хэши распакованных JAR с `SHA256SUMS.txt` из релиза. Временные метки в ZIP могут отличаться при повторной сборке. Игра выбирает папку `42.23/`, а в `common/` лежат только метаданные и изображения.

## Как сообщить об ошибке

Укажите версии игры и Viewpoint, модель видеокарты, драйвер и действия, после которых возникает проблема. Если это происходит только при первом переходе в 3D, напишите об этом. По возможности приложите экспорт Viewpoint Profiler и `viewpoint-arc-report-*.txt` из папки `Zomboid`. В отчёте есть p95/p99 интервалов между завершёнными кадрами мира, последний этап рендера и ожидания GPU-фенсов. Интервалы между кадрами не равны времени работы GPU. Перед отправкой удалите из логов имена пользователей и адреса приватных серверов.

Независимый проект сообщества. Не связан с Intel, The Indie Stone, Viewpoint или ZombieBuddy. Эта публикация исходников не устанавливает новую лицензию и не включает бинарные файлы игры или Мастерской.
