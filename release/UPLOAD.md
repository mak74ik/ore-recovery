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
