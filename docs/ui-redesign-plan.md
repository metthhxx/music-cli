# Переделка Android-UI под десктопный TUI

Цель: Android-приложение должно выглядеть и вести себя как десктопный терминальный плеер
(`src/ui/*.rs`), для чего переносим его отрисовку, палитру, экраны и тексты.
Спецификация десктопа: `docs/cli-render-spec.md`. Аудит Android до переделки: `docs/android-audit.md`.

## Что уже сделано (не ломать)

- `sources/SoundCloudClient.kt` + регистрация в `StreamResolver`, `MobileFeatures`, `AccountProvider`.
- `art/` — движок рендера (чистый Kotlin, JVM-тесты): `Frame.kt`, `CoverTexture.kt`, `ArtMath.kt`,
  `Transition.kt`, `ArtRenderer.kt`, `FftAnalyzer.kt`, `Visualizers.kt`.
  API см. в самих файлах; кратко: `ArtRenderer.update(dt, playing)` + `render(w, h, mode, palette, analysis)`
  → `AsciiFrame`, `CoverTexture.fromArgb(...)/procedural(...)`, `FftAnalyzer.push/update` → `FftSnapshot`.

## Палитра (из спеки, 0xRRGGBB)

| Токен | Значение |
|---|---|
| фон | `#0B0F14` |
| фон выбранной строки | `#1C222E` (28,34,46) |
| разделители | `#2A2E38` (42,46,56) |
| обычный текст списков | `#BEC6D4` (190,198,212) |
| неактивные вкладки/секции | `#96A1B5` (150,161,181) |
| dim-текст | `#6E7686` (110,118,134) |
| far-текст | `#444A58` (68,74,88) |
| подсказки футера (key/dim) | `#BEC6D4` / `#646C7A` (100,108,122) |
| cyan (акцент, selected, playing) | `#5CE1E6` |
| yellow (ошибки/ожидание/YM) | `#FFD75F` |
| green (успех/аккаунт) | `#58F5A6` |
| lightRed (ошибки сервисов) | `#FF7D7D` |
| lightBlue (selected в настройках) | `#7AA8FF` |
| рамка настроек | `#7387A0` (115,135,160) |
| бейдж качества | `#6E829B` (110,130,155) |
| YTM accent | `#FF7D8B` |
| SC accent / guest | `#FF8232` / `#FFA05A` |
| VK blue | `#4A9EFF` |
| прогресс: заполнено / ручка / остаток | White / Cyan / `#373E4C` (55,62,76) |
| таймкоды | `#7D8798` (125,135,152) |
| артист в плеере | `#8791A5` (135,145,165) |
| транспорт | `#B9C3D2` (185,195,210) |
| aux dim | `#555C6C` (85,92,108) |
| караоке: спето / текущее / ahead | `#D7DEEC` (215,222,236) / accent≥135 / `#919BAF` (145,155,175) |
| караоке: near / far | `#6E7686` (110,118,134) / `#444A58` (68,74,88) |
| пик-маркер столбиков | `#EBF2FF` (235,242,255) |

Шрифт: моноширинный, единый (бандлим JetBrains Mono: Regular/Bold, OFL, добавить в
THIRD_PARTY_NOTICES). Глифы полублоков/Брайля рисуем примитивами в `AsciiFrameView`.

## Примитивы (`ui/term/`)

- `TermColors.kt` — константы выше.
- `TermUi.kt` — Composables без Material-компонентов:
  - `TermTabsRow` — строка вкладок как `mod.rs:150`: активная White+BOLD+UNDERLINED, неактивные muted;
    на узком экране короткие подписи (`1 Лок`, `2 YT`, `3 FM`, `4 ЯМ`, `5 SC`, `7 VK`).
  - `TermFooter` — футер подсказок: пары key/dim, кликабельные (тап = «нажатие» клавиши);
    при статусе/ошибке — `  ! <сообщение>` жёлтым (как `mod.rs:244`).
  - `TermSearchLine` — строка `/ поиск…` с курсором `▌` (BasicTextField без оформления).
  - `TermSectionTabs` — под-вкладки вида `F1 …` с шагом 2, активная цветом сервиса.
  - `TermRow` — строка списка: префикс `▶ `/`▸ `/`  `, подпись `artist — title`, справа `dur`/бейдж,
    стили selected (bg `#1C222E`, BOLD, цвет white/cyan) / playing (Cyan) / unavailable (DarkGray).
  - `TermDialog` — попап с рамкой блочными символами и заголовком в рамке; фон затемняется.
  - `TermButton`, `TermKeyHints`, прогресс-бар `━●─`.
- `AsciiFrameView.kt` — Canvas-рендер `AsciiFrame`; обычные символы через `drawText` (monospace),
  полублоки/частичные блоки/Брайль — прямоугольниками/точками.

## Экраны (соответствие десктопу)

- **Каркас** (`MusicCliApp.kt`): верхняя строка вкладок `1 локальные · 2 youtube · 3 радио ·
  4 яндекс · 5 soundcloud · 7 vk` (+ `o` настройки), контент, мини-строка «сейчас играет»,
  футер. Диалоги — через `TermDialog`.
- **Локальные / YouTube / Радио / Яндекс / SoundCloud / VK** (`LibraryScreens.kt`,
  `SourceScreens.kt`): под-вкладки как в десктопе (VK: `F1 Моя музыка F2 Плейлисты
  F3 Рекомендации / Поиск`; SC: `F1 Поиск F2 Лайки F3 Коллекции F4 Лента`; YM: `F1 Моя волна
  F2 Лайки F3 Плейлисты F4 Поиск`), поисковая строка, инфо-строка аккаунта, списки `TermRow`
  с цветами сервисов (SC `#FF8232`, VK `#4A9EFF`, YM yellow, YTM `#FF7D8B`).
- **Плеер** (`PlayerScreen.kt`, `PlayerVisuals.kt`, `PlayerExtras.kt`): desktop player pane +
  Zen-виды: режимная строка `Tab:вид · v:… · g:… · e:…`, обложка (ArtRenderer → AsciiFrameView,
  Pixel → CoverTexture.raster), визуализаторы (towers/perimeter/DotGlow scope/vectorscope/ring,
  cassette), артист, название + бейдж качества, транспорт `-10 |◀ ▶ ▶| +10`, aux
  (shuffle/repeat/volume), прогресс `0:00 ━━●── 3:20`. Виды по `Tab`: `CoverLyrics` (обложка +
  караоке 3/5 строк) → `SideLyrics` → `CoverOnly` → `Split`.
  Циклы: `v` диск→3d ось→статика→кассета; `g` ascii→pixel→hd; `e` Столбики→Осциллограф→
  Векторскоп→Кольцо→Выкл→Вокруг обложки; `h` руки (опционально); `z` shuffle; `r` repeat.
- **Караоке** (`LyricsDialog`/новый виджет): пословная подсветка по `build_active_word_line`
  (веса `cells(word)+1.2`, effective_dur clamp 400..7500), окно 3 или 5 строк, центрирование
  активной, цвета из палитры; plain-режим — прокрутка; состояния Loading/Instrumental/
  Unavailable текстами десктопа.
- **Настройки** (`AccountScreens.kt`): терминальный попап-список как `settings.rs`: строки
  `> [активно] …`, секции «Аккаунты» (YouTube Music, Яндекс, VK, SoundCloud), «Оформление»
  (обложка/палитра/визуализатор), «Прочее» — с существующей функциональностью (вход, выход,
  WebView-логин YouTube, сон-таймер перенести в плеер).
- **Справка** (`?`): попап-текст по `mod.rs:310` (адаптировать клавиши под имеющиеся функции).

## Аудио-анализ

`SpectrumAudioProcessor` сейчас считает 24 полосы (Гёрцель). Нужно: из того же PCM-потока
кормить `art.FftAnalyzer` (стерео L/R, sample rate из `AudioFormat`), публиковать
`FftSnapshot` в общий `AudioAnalysis` (StateFlow) для `ArtRenderer`/визуализаторов.
Старый `AudioSpectrum.bands` можно удалить после перевода `PlayerVisuals`.

## Логика

`MainViewModel`, `PlayerController`, `PlaybackService`, `MobileFeatures`, `StreamResolver`,
`OfflineSaver`, `LyricsRepository`, `LrcParser` — существующую логику сохраняем; меняем
UI-слой и точки, где UI дёргает методы. Новые действия режимов (v/g/e/tab) хранить в
`PlayerPreferences` (SharedPreferences `player_settings`), переживающими перезапуск.
