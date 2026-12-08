# Как выложить на CurseForge

Всё нужное лежит в этой папке (`release/`).

## 1. Создать проект
curseforge.com → Create Project → Minecraft → Mods.

| Поле | Что вписать |
|---|---|
| Name | `Ore Recovery` |
| Summary | `Mined-out chunks slowly grow their ore back, hidden inside solid rock. Server-side, works with modded ores.` |
| Logo / Avatar | `icon_400.png` |
| Main category | **World Gen** → *Ores and Resources* |
| Доп. категории | *Server Utility* |
| License | MIT |
| Description | пока любой текст, вставим после картинок (шаг 3) |

## 2. Загрузить картинки
Вкладка **Images** проекта:
- `banner.png`: баннер для начала описания;
- `recovery.gif`: руда отрастает по ночам;
- `screenshot_2_before_after.png`: до / выкопали / через 40 ночей;
- `screenshot_1_xray_ores.png`: красивый общий вид.

Отметь `screenshot_1_xray_ores.png` как **Featured**. Он будет показываться в карточке мода.

## 3. Описание
Открой `description.md` и замени ссылки на загруженные картинки. Чтобы скопировать ссылку, кликни по картинке во вкладке Images:
- `BANNER_URL` → ссылка на banner.png
- `GIF_URL` → ссылка на recovery.gif
- `BEFORE_AFTER_URL` → ссылка на screenshot_2_before_after.png

В редакторе описания выбери режим **Markdown** и вставь весь текст.

## 4. Загрузить файл
Вкладка **Files** → Upload File:

| Поле | Значение |
|---|---|
| File | `ore_recovery-neoforge-1.21.1-0.1.0.jar` |
| Display name | `Ore Recovery 0.1.0-beta (NeoForge 1.21.1)` |
| Release type | **Beta** |
| Game version | **1.21.1** |
| Mod loader | **NeoForge** |
| Java | **21** |
| Environment | **Server** |
| Changelog | содержимое `changelog.md` (режим Markdown) |
| Dependencies | нет |

После загрузки проект уйдёт на модерацию CurseForge. Обычно это от нескольких часов до пары дней.

## 5. Порты на другие версии (каждый jar — отдельный файл на той же странице)

Все jar лежат в `release/jars/` (пересобрать: `tools/build_all.sh`). На странице проекта
**Files → Upload File**, по одному jar за раз. Changelog можно брать тот же (`release/changelog.md`).

| Файл | Game Version (отметить) | Mod Loader | Java |
|---|---|---|---|
| ore_recovery-forge-1.20.1-0.1.0.jar | 1.20.1 | Forge | Java 17 |
| ore_recovery-fabric-1.20.1-0.1.0.jar | 1.20.1 | Fabric (+ Quilt можно) | Java 17 |
| ore_recovery-neoforge-1.21.1-0.1.0.jar | 1.21.1 *(уже загружен)* | NeoForge | Java 21 |
| ore_recovery-fabric-1.21.1-0.1.0.jar | 1.21.1 | Fabric | Java 21 |
| ore_recovery-neoforge-1.21.11-0.1.0.jar | 1.21.11 | NeoForge | Java 21 |
| ore_recovery-fabric-1.21.11-0.1.0.jar | 1.21.11 | Fabric | Java 21 |
| ore_recovery-neoforge-26.2-0.1.0.jar | 26.2 | NeoForge | Java 25 |
| ore_recovery-fabric-26.2-0.1.0.jar | 26.2 | Fabric | Java 25 |
| ore_recovery-neoforge-26.3-0.1.0.jar | 26.3 | NeoForge | Java 25 |
| ore_recovery-fabric-26.3-0.1.0.jar | 26.3 | Fabric | Java 25 |

- **Release Type:** Beta (как у первого файла).
- **Fabric-файлы:** в **Related Projects / Dependencies** добавить **Fabric API** как *Required Dependency*.
- Отмечать **только одну** версию игры на файл: jar собран под конкретную версию и на соседней не запустится.
- Environment: **Server** (на клиент ставить не нужно; в одиночной игре работает, если поставить в клиент).
