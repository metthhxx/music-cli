# Аудит Android-приложения music-cli

Дата: 2026-12-28. Объект: `android/` (Kotlin, Jetpack Compose, Media3/ExoPlayer, OkHttp, Coil).
Код не изменялся, документ описывает текущее состояние.

## 1. Структура `android/`

```
android/
  build.gradle.kts          плагины верхнего уровня
  settings.gradle.kts       репозитории и include(":app")
  gradle.properties         JVM-аргументы, кеш, AndroidX
  README.md                 сборка, разрешения, устройство
  THIRD_PARTY_NOTICES.md    MIT-уведомления (Prime CD, my-music-cli)
  app/
    build.gradle.kts
    proguard-rules.pro      пусто (minify выключен)
    src/main/
      AndroidManifest.xml
      assets/THIRD_PARTY_NOTICES.md   единственный asset
      res/                  иконки, strings.xml, themes.xml, data_extraction_rules.xml
      java/com/musiccli/android/...   (36 Kotlin-файлов, см. §2)
    src/test/java/com/musiccli/android/...  (8 JVM-тестов, см. §8)
```

Gradle wrapper отсутствует: нет `gradlew`, `gradlew.bat`, `gradle/wrapper/*`. Используется системный Gradle 8.11.1 (так указано в `android/README.md:22` и в `.github/workflows/build.yml:147`). `android/local.properties` есть локально, но в `.gitignore` и в репозиторий не входит.

### 1.1 Gradle-файлы

`android/build.gradle.kts:1-5`:
- `com.android.application` 8.7.3;
- `org.jetbrains.kotlin.android` 2.0.21;
- `org.jetbrains.kotlin.plugin.compose` 2.0.21.

`android/settings.gradle.kts`: `google()`, `mavenCentral()`, `gradlePluginPortal()`; `RepositoriesMode.FAIL_ON_PROJECT_REPOS`; проект `music-cli-android`, модуль `:app`.

`android/gradle.properties`: `-Xmx2g -Dfile.encoding=UTF-8`, `org.gradle.caching=true`, `android.useAndroidX=true`, `kotlin.code.style=official`.

`android/app/build.gradle.kts`:
- `namespace = "com.musiccli.android"`, `applicationId = "com.musiccli.android"`;
- `compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`;
- `versionCode = 500`, `versionName = "0.5.0"` (выводится в шапке UI через `BuildConfig.VERSION_NAME`);
- Java 17 / `jvmToolchain(17)`, `buildFeatures { compose = true; buildConfig = true }`;
- зависимости (`:67-93`):
  - Compose BOM `2024.12.01`: `foundation`, `material3`, `ui`, `ui-tooling-preview`; `activity-compose 1.9.3`;
  - Media3 `1.5.1`: `media3-common`, `datasource`, `exoplayer`, `exoplayer-hls`, `session`, `ui`;
  - `okhttp 4.12.0`, `coil-compose 2.7.0`;
  - `kotlinx-coroutines-android` и `-guava` `1.9.0`;
  - `lifecycle-viewmodel-compose` и `lifecycle-runtime-compose` `2.8.7`;
  - тесты: `junit 4.13.2`, `org.json:json:20240303` (замена Android `org.json` в JVM-тестах).
- Подпись (`:7-16`, `:30-50`): четыре переменные окружения `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. `require` требует либо все четыре, либо ни одной. Если их нет — `release` подписывается `signingConfigs.debug`. `isMinifyEnabled = false`, proguard-файлы подключены, но `proguard-rules.pro` содержит только комментарий.

### 1.2 AndroidManifest

`android/app/src/main/AndroidManifest.xml`:
- Разрешения: `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`), `POST_NOTIFICATIONS`.
- `<application>`: `allowBackup=false`, `fullBackupContent=false`, `dataExtractionRules=@xml/data_extraction_rules` (полный запрет cloud-backup и device-transfer), `usesCleartextTraffic=false`, тема `@style/Theme.MusicCli`, иконка `@mipmap/ic_launcher`, label `music-cli`.
- `MainActivity` — exported, launcher intent-filter.
- `PlaybackService` (`playback.PlaybackService`) — exported, `foregroundServiceType="mediaPlayback"`, intent-filter `androidx.media3.session.MediaSessionService`.

Ресурсы: `themes.xml` — `Theme.Material.NoActionBar`, `colorAccent #58F5A6`, фон/статус/навигация `#0B0F14`, светлый статус-бар выключен; `strings.xml` — только `app_name=music-cli`; иконка adaptive (фон/foreground + `mipmap-anydpi-v26`).

## 2. Все Kotlin-файлы (`android/app/src/main/java/com/musiccli/android/`)

| Файл | Роль и ключевые сущности |
|---|---|
| `MainActivity.kt` | `ComponentActivity`: edge-to-edge, запрос `READ_MEDIA_AUDIO`/`READ_EXTERNAL_STORAGE` и `POST_NOTIFICATIONS`, `BackHandler` на вкладку Local, применение `TerminalTheme(preferences.retro)`, вызов `MusicCliApp`. Extra `OPEN_PLAYER` в `onNewIntent` открывает вкладку Player. |
| `MainViewModel.kt` | `enum UiTab { Local, YouTube, Streams, Player, Settings }` (`:19`), `LibraryState`, `SearchState`; `AndroidViewModel`: скан `LocalLibraryRepository`, поиск YTM, владеет `PlayerController` и `MobileFeatures`; `reloadLibrary`, `submitYtmSearch`, `onCleared` закрывает плеер. |
| `MobileFeatures.kt` | Фасад «не плеера»: `CoverMode`, `StreamPage { Yandex, Vk, Radio, Import }`, `CatalogAction`, `CatalogState`, `AccountsState`, `ImportState`, `PlayerPreferences`; создаёт `StreamResolver`, `LyricsRepository`, `RadioRepository`, `PlaylistImporter`, `OfflineSaver`; аккаунты (`signIn`, `yandexDeviceLogin`, `logout`), каталог (`loadCatalog`, `playCatalog`), импорт (`import`, `readTracklist`), настройки (`setRetro`, `setCoverMode`, `customCover`, `setCustomCover`), сохранение (`saveTrack`). |
| `accounts/SecureAccountStore.kt` | `enum AccountProvider { YouTube, Yandex, Vk }` с `label`; интерфейсы `AccountStorage`, `AccountCrypto`; `SecureAccountStore` (singleton `get`) поверх `SharedPreferences("encrypted_accounts_v1")`; `AesGcmAccountCrypto`: AES-256-GCM, ключ в AndroidKeyStore (`com.musiccli.android.accounts.v1`), AAD = имя провайдера. |
| `accounts/YandexDeviceLogin.kt` | OAuth device-flow Яндекса: `authorize(showCode)` ходит на `https://oauth.yandex.ru/device/code` и `/token`, показывает `user_code`, опрашивает с `interval`, обрабатывает `authorization_pending`/`slow_down`/`access_denied`; `VERIFY_URL`. |
| `library/LocalLibraryRepository.kt` | `LocalTrack`; `scan()` через MediaStore (RELATIVE_PATH на Q+, DATA на старых), форматы `flac, mp3, wav, ogg, opus, m4a, aac, webm`, обложка через `content://media/external/audio/albumart/<albumId>`, поле `folder`. |
| `library/LocalAudioDetails.kt` | `read(context, uri)`: имя/размер/MIME из MediaStore, битрейт через `MediaMetadataRetriever`, кодек/частоту/каналы через `MediaExtractor`, битность из `MediaFormat` или ручной разбор FLAC STREAMINFO / WAV `fmt `. |
| `library/OfflineSaver.kt` | `save(track, legacyFolder, job)`: резолв потока через `StreamResolver`, сохранение в `Music/music-cli` (API 29+ MediaStore `IS_PENDING`) или SAF-папку на 8–9; прямой download (mp3/webm/m4a, лимит 250 МБ, ID3-тег для mp3) и `copyHls`: VOD-плейлист без шифрования/byterange, выбор лучшего variant, remux AAC→m4a через `MediaExtractor`/`MediaMuxer`. |
| `library/PlaylistImporter.kt` | `read(input)`: публичные ссылки YouTube (playlist/track), Spotify (embed `__NEXT_DATA__`), Yandex (playlist/album/track/user), Deezer API, Apple Music (serialized-server-data), CSV/TSV/списки «Исполнитель — Трек»; `parseLink`, `parseText`, `matchScore` (нормализация, исполнитель, допуск длительности 20 с). |
| `lyrics/LrcParser.kt` | `LyricLine`, `Lyrics`, `LrcParser`: LRC-теги `[mm:ss.xx]`, несколько тегов на строку, `[offset:]`, удаление inline-таймкодов `<...>`, сортировка, plain-fallback; `Lyrics.synced`, `activeIndex(positionMs)` (бинарный поиск). |
| `lyrics/LyricsRepository.kt` | `load(uri,title,artist,album,durationMs)`: соседний `.lrc` (`sidecar`), затем LRCLIB `https://lrclib.net/api/get`, `LruCache(60)`; `readFile(uri)` для ручного выбора LRC; лимит 512 КБ. |
| `playback/QueueTrack.kt` | `QueueTrack` + `toMediaItem()` (MediaMetadata, extras source/format/mime), константы `YTM_SCHEME="ytm"`, `SOURCE_KEY`, `FORMAT_KEY`, `MIME_KEY`; расширения `LocalTrack.toQueueTrack()`, `YtmTrack.toQueueTrack()`. |
| `playback/PlayerController.kt` | Клиент `MediaController` к `PlaybackService`; `PlayingTrack`, `PlaybackState`; методы `connect`, `playQueue`, `playAt`, `togglePlay`, `retryTrack`, `seek`, `previous`, `next`, `toggleShuffle`, `toggleRepeat`, `move`, `remove`, `clearQueue`, `setSleepTimer`, `stopIfSource`, `positionMs`; маппинг `playerError`/`PlaybackService.failure` в сообщения; `audioFormat(player)`. |
| `playback/PlaybackService.kt` | `MediaSessionService`: `ExoPlayer`, `MediaSession`, `ResolvingDataSource` с `StreamResolver`, LRU-кеш потоков (24, TTL 120 с), `StreamTypeChanged` для HLS/прогрессивного переключения, кастомная политика ретраев (403/410), `DefaultAudioSink` c `SpectrumAudioProcessor`, `SleepTimer`, ограничение команд чужих контроллеров, `onTaskRemoved` — `pauseAllPlayersAndStopSelf()`. |
| `playback/StreamResolver.kt` | Держит `YtmClient`, `YandexMusicClient`, `VkMusicClient` с лямбдами токенов из `SecureAccountStore`; `provider(uri)` по scheme (`ytm`→YouTube, `ym`→Yandex, `vk`→Vk); `resolve(uri)` по последнему сегменту пути. |
| `playback/SleepTimer.kt` | `SleepTimer(player)`: `schedule(minutes)`, `ALLOWED_MINUTES = {15,30,45,60}`, `END_OF_TRACK=-1` через `pauseAtEndOfMediaItems`, глобальный `status: StateFlow`, `SessionCommand` `com.musiccli.android.sleep`. |
| `playback/AudioSpectrum.kt` | `object AudioSpectrum` (`visible`, `bands: StateFlow<FloatArray(24)>`, `publish`, `reset`) и `SpectrumAudioProcessor` — аудио-процессор Media3, анализирующий PCM16 и пропускающий байты без изменений. |
| `playback/AudioFormatInfo.kt` | `AudioFormatInfo` (codec, bitrate, sampleRate, bitDepth, channels, container, fileBytes, filename), текстовые поля (`kbps`, `кГц`, `бит`, `кан.`), `badge()`, `withFile()`, `codecName(mime)`. |
| `sources/StreamingSource.kt` | Общие модели/интерфейс источников: `SourceException`, `SourceTrack`, `SourcePlaylist`, `ResolvedStream`, `HLS_MIME`, `interface StreamingSource`, `SourceHttp` (OkHttp, 15 с, без редиректов, лимит 8 МБ), JSON-хелперы `objects()`, `value()`, `httpsUrl()`. |
| `sources/VkMusicClient.kt` | Реализация `StreamingSource` для VK (`vk://`): `validate`, `search` (`audio.search`), `collection` (`audio.get`), `recommendations` (`audio.getRecommendations`), `playlists`/`playlist` (`audio.getPlaylists`, `audio.get`), `resolve` (`audio.getById`); парсеры `parseTracks`, `parseTrack`, `parseStream`, фильтр `content_restricted`, HLS по `.m3u8`. |
| `sources/YandexMusicClient.kt` | Реализация `StreamingSource` для Яндекса (`ym://`): `validate` (`account/status`), `search`, `collection` (`users/{uid}/likes/tracks`), `playlists`/`playlist`, `recommendations` (`rotor/station/user:onyourwave/tracks`), `resolve` (`tracks/{id}/download-info`, MP3 без preview, макс. битрейт, XML-подпись MD5); доп. `album`, `track`, `playlistByUuid`; `parseTracks`, `parseTrack`, `parseDownloadInfo`. |
| `sources/RadioRepository.kt` | `RadioStation(name,url)` + `toQueueTrack()`; `RadioRepository` с 4 пресетами (SomaFM Groove Salad/Drone Zone, Radio Paradise, KEXP) и пользовательскими станциями в SharedPreferences `radio_presets` (JSON `custom`), `add()` проверяет HTTPS и дубли; источник `"Радио"`. |
| `ytm/YtmClient.kt` | InnerTube-клиент YouTube Music: `YtmFailure`, `YtmException`, `search`, `validateSession` (`account/account_menu`), `playlist` (`browse` + continuation до 500 треков), `resolve(videoId)` (`player`, последовательность попыток: подписанный веб, `ANDROID_VR`, `ANDROID_MUSIC`, анонимный веб; гостевой `visitorData`); клиенты `WEB`, `WEB_REMIX`, `ANDROID_VR`, `ANDROID_MUSIC`; блокирующий OkHttp (7 с) для Media3 loading thread. |
| `ytm/YtmParser.kt` | `YtmTrack`; `YtmParser`: `isVideoId`, `searchResults` (обход `musicResponsiveListItemRenderer`/`musicCardShelfRenderer`, дедуп, credit-разбор artist/album по `browseEndpoint`), `hasActiveAccount`, `audio` (макс. битрейт `audio/mp4`/`audio/webm` с HTTPS `url`), `status`, `playabilityError`, `visitorData`, `continuation`, `parseDuration`. |
| `ytm/YtmSession.kt` | `YtmSession`: `parse(cookieHeader)` оставляет whitelist cookie (нужен `SAPISID` или `__Secure-3PAPISID`), `cookieHeader()`, `headers(origin)` — `SAPISIDHASH` (SHA-1 от `seconds sid origin`), `Cookie`, `X-Goog-AuthUser: 0`, `X-Origin`. |
| `ui/TerminalTheme.kt` | Палитры `terminal`/`retro`, `CompositionLocal` цветов, Material3 `darkColorScheme`, моношрифтовая `Typography`, `TerminalTheme(useRetro, content)`. |
| `ui/MusicCliApp.kt` | Корневой каркас: шапка `music-cli vX`, 5 вкладок `TerminalTab`, `StatusPanel`, `TerminalButton`, `LoadingIndicator`, `clockText`, уведомления, ошибка подключения, контент вкладок, `MiniPlayer`, `AccountDialog`. |
| `ui/LibraryScreens.kt` | `LocalScreen`, `FolderDialog`, `YouTubeScreen`, `SearchField`, `TrackRow`. |
| `ui/SourceScreens.kt` | `SourcesScreen` (вкладки `StreamPage`), `CatalogScreen` (Yandex/VK), `RadioScreen`, `ImportScreen`. |
| `ui/AccountScreens.kt` | `SettingsScreen`, `CoverModeChooser`, `AccountDialog`, `YouTubeLoginWeb` (WebView-логин Google с whitelist хостов). |
| `ui/PlayerScreen.kt` | `MiniPlayer`, `PlayerScreen`, `SeekControls`. |
| `ui/PlayerExtras.kt` | `rememberAudioDetails`, `PlayerExtras` (О файле / Текст / Ещё), `LyricsDialog` (включая Zen). |
| `ui/PlayerVisuals.kt` | `CoverVisual(mode, artwork, playing, modifier)` — отрисовка всех режимов обложки. |

## 3. Навигация и UI

### 3.1 Навигация

- Навигация самописная, без Navigation Compose: состояние `UiTab` в `MainViewModel.selectedTab` (`StateFlow`), `MainActivity` читает его и передаёт в `MusicCliApp`.
- Вкладки (`MusicCliApp.kt:92-96`): «Файлы» (`Local`), «YouTube», «Сервисы» (`Streams`), «Плеер» (`Player`), «Настройки» (`Settings`). `BackHandler` (`MainActivity.kt:60`) при вкладке не `Local` переводит на `Local`.
- Внутри «Сервисы» — подстраницы `StreamPage` (`MobileFeatures.kt:42`): «Яндекс», «VK», «Радио», «Импорт»; переключаются строкой `TerminalButton` (`SourceScreens.kt:38-43`). Внутри каталога есть `CatalogAction` (`Search`, `Collection`, `Playlists`, `Recommendations`, `OpenPlaylist`).
- Диалоги/шторки открываются локальным `remember { mutableStateOf(...) }`: `AccountDialog` из `MusicCliApp.kt:131-136`, `FolderDialog`, `AlertDialog` добавления радиостанции, `ModalBottomSheet`/`AlertDialog` в `PlayerExtras`, `Dialog` для текста и Zen, WebView-диалог входа.
- Внешний вход в приложение с открытием плеера: extra `OPEN_PLAYER` из PendingIntent MediaSession (`PlaybackService.kt:143-146`) и `MainActivity.openPlayerIfRequested` (`:99-101`).

### 3.2 `TerminalTheme.kt` — цвета и типографика

`Palette` (`:13-16`): `background`, `surface`, `accent`, `secondary`, `amber`, `text`, `muted`, `border`.

| Токен | Terminal (по умолчанию) | Retro |
|---|---|---|
| background | `#0B0F14` | `#1E1416` |
| surface | `#121821` | `#302022` |
| accent (`TerminalGreen`) | `#58F5A6` | `#FFC979` |
| secondary (`TerminalCyan`) | `#5CE1E6` | `#FFA68E` |
| amber (`TerminalAmber`) | `#FFB86C` | `#FFAF87` |
| text | `#E6EDF3` | `#FFF1DF` |
| muted | `#A0AAB6` | `#C9ACA0` |
| border | `#354155` | `#74514F` |

- Доступ через `TerminalBackground`, `TerminalSurface`, `TerminalGreen`, `TerminalCyan`, `TerminalAmber`, `TerminalText`, `TerminalMuted`, `TerminalBorder` (`:24-31`).
- `Palette.scheme()` (`:33-38`) мапит токены в `darkColorScheme` (error тоже amber, outline muted, outlineVariant border).
- `terminalType` (`:43-63`): все 15 стилей стандартной `Typography()` получают `FontFamily.Monospace`; размеры/веса — дефолтные Material3 (bodyMedium ~14sp, bodySmall 12sp, labelSmall 11sp, titleLarge 22sp и т. д.). Точечные переопределения: вкладки `10.sp` без letterSpacing (`MusicCliApp.kt:152`), ASCII-обложка `10.sp / lineHeight 11.sp` (`PlayerVisuals.kt:101`).
- `TerminalTheme` (`:65-71`): `CompositionLocalProvider(localPalette, LocalContentColor)` + `MaterialTheme`.

### 3.3 Экраны и компоненты

`MusicCliApp.kt`:
- Корневой `Column`: `padding(horizontal = 12.dp, vertical = 8.dp)`, `safeDrawingPadding`, `imePadding`, `spacedBy(8.dp)`.
- Шапка: `"music-cli v${BuildConfig.VERSION_NAME}"`, `titleMedium`, цвет `TerminalGreen`, фон `TerminalSurface`, рамка 1 dp `TerminalBorder`, padding 10/8 dp.
- `TerminalTab` (`:140-156`): 5 равных по весу кнопок, `heightIn(min = 48.dp)`, прямоугольные, фон surface/background, рамка 1 dp зелёная у выбранной, текст `labelSmall` 10 sp, активный зелёный, остальные muted.
- `TerminalButton` (`:159-181`): `TextButton` с `RectangleShape` (скруглений нет), рамка 1 dp, `labelMedium`, цвет по умолчанию зелёный; поддержка `description` для accessibility.
- `StatusPanel` (`:184-202`): колонка surface + рамка 1 dp + padding 10/8, тело `bodyMedium`, опциональный ряд действий.
- `LoadingIndicator` (`:205-214`): `CircularProgressIndicator` 24 dp, stroke 2 dp + текст `TerminalCyan`.
- Внизу: сообщение `StatusPanel` с кнопкой «Закрыть»; `MiniPlayer` показывается на всех вкладках кроме Player.
- `clockText` (`:216-223`): `m:ss` или `h:mm:ss`.

`LibraryScreens.kt`:
- `LocalScreen` (`:46`): при отсутствии разрешения — `StatusPanel` с «Дать доступ»; поле фильтра (`OutlinedTextField`, прямоугольное), ряд кнопок «Папка/Все папки» (`TerminalCyan`) и «Обновить»; состояния loading/error/empty; `LazyColumn` с `TrackRow`; фильтрация по папке/названию/артисту/альбому; клик — `playQueue(tracks.map(toQueueTrack), index)`.
- `FolderDialog`: `Dialog`, список папок кнопками.
- `YouTubeScreen` (`:149`): поле поиска + «Найти», `TrackRow` с маркером `YTM`, клик — очередь из результатов.
- `SearchField` (`:192`): `OutlinedTextField`, `RectangleShape`, `singleLine`, IME Done/Search.
- `TrackRow` (`:213`): `heightIn(min = 56.dp)`, фон surface, рамка 1 dp border, padding 8/6; обложка 40 dp с рамкой и заглушкой `♫` + `AsyncImage` (Coil) crop; заголовок `bodyMedium` text; строка `артист · альбом` `bodySmall` muted; справа маркер `labelSmall` cyan и длительность `bodySmall` muted.

`SourceScreens.kt`:
- `SourcesScreen`: ряд кнопок подстраниц (активная зелёная, остальные muted), контент Radio/Import/каталог.
- `CatalogScreen` (`:56`): если гость — панель с «Войти»; поле поиска и «Найти»; ряд кнопок «Лайки/Мои аудио», «Плейлисты», «Моя волна/Для тебя»; список плейлистов кнопками, треков — `TrackRow` с маркером-названием источника или «Недоступен»; клик по недоступному заблокирован.
- `RadioScreen` (`:100`): «Добавить станцию» → `AlertDialog` с полями «Название» и «HTTPS-поток» (Material `AlertDialog`, `OutlinedTextField`); список `TrackRow` с маркером «Радио».
- `ImportScreen` (`:137`): многострочное поле (лимит 96 000 символов), кнопки «Импортировать» и «Открыть файл» (`OpenDocument` для `text/*`, csv, xls), прогресс «Сопоставляю X из Y», отмена, панель «Найдено N · пропущено M», очередь и список `TrackRow`.

`AccountScreens.kt`:
- `SettingsScreen` (`:50`): вертикальный скролл; заголовок «Аккаунты» (`titleLarge`); карточки провайдеров (`StatusPanel`): «YouTube Music · Гостевой режим/Аккаунт подключён» и т. п., кнопки «Войти/Сменить», «Повторить» для YT при ошибке, «Выйти». Раздел «Оформление»: «Terminal» / «Retro», затем `CoverModeChooser`.
- `CoverModeChooser` (`:81`): заголовок `titleSmall` cyan, кнопки режимов по 3 в строке (`chunked(3)`), активный зелёный.
- `AccountDialog` (`:96`): `AlertDialog`; для YouTube — кнопка «Открыть вход Google» (WebView) и поле Cookie; для VK/Яндекса — поле токена с `PasswordVisualTransformation`; для Яндекса — «Войти по коду устройства» (поля Client ID/секрет, вывод кода в `SelectionContainer` `headlineSmall` зелёным, ссылка на `https://oauth.yandex.ru/device`, кнопка «Вставить токен»); индикатор прогресса; ошибка amber.
- `YouTubeLoginWeb` (`:175`): полноэкранный `Dialog` с `WebView` (JS/DOM включены, сторонние cookie запрещены, файлы/контент запрещены, mixed content запрещён), разрешённые хосты только `accounts.google.com`, `music.youtube.com`, `www.youtube.com`, `consent.youtube.com`, `consent.google.com`; ловит cookie для `music.youtube.com` после загрузки страницы и проверяет `YtmSession.parse`; при закрытии чистит cookies/историю/кеш/WebStorage.

`PlayerScreen.kt`:
- `MiniPlayer` (`:50`): ряд surface + рамка 1 dp, padding 6 dp; слева заголовок/статус (клик открывает Player), справа кнопки `❚❚`/`▶` и `>|`.
- `PlayerScreen` (`:93`): `LazyColumn`, `spacedBy(8.dp)`.
  - Ошибка: `StatusPanel` + «Повторить», для `YTM` — «Войти/Сменить/Аккаунт» и «Выйти».
  - Буферизация: `LoadingIndicator`.
  - Карточка трека: surface, рамка 1 dp, padding 12 dp; обложка `CoverVisual` с `widthIn(max=220.dp)`, `aspectRatio(1f)`, рамка 1 dp cyan; название `titleLarge` (если радио — ICY-название `state.radioTitle`); строка `артист · альбом` `bodyMedium` muted; бейдж `источник · формат` `labelSmall` cyan с рамкой; `SeekControls`; транспорт `|<`, `❚❚`/`▶`, `>|` кнопками; повтор (`Выкл/Очередь/Трек`) и случайный порядок; `PlayerExtras`.
  - `SeekControls` (`:230`): спозиционированный текст `[━━━━━━━━━━───]` из 20 символов (`labelSmall`, cyan) между временем и длительностью, плюс Material3 `Slider` с `TerminalBorder` для неактивной дорожки; `LaunchedEffect` опрашивает `positionMs()` каждые 250 мс; перетаскивание обновляет позицию по окончании.
  - Очередь: заголовок «Очередь · N» (`titleMedium`, cyan) + «Очистить»; строки `heightIn(min=48.dp)`, фон surface, активная — зелёная рамка и `▶`, кнопки `↑`, `↓`, `×`.

`PlayerExtras.kt`:
- `rememberAudioDetails` (`:56`): для `LOCAL` читает `LocalAudioDetails`, затем сливает с текущим `state.audioFormat` (Media3) через `withFile`; контейнер по `track.format`.
- `PlayerExtras` (`:69`): ряд кнопок «О файле», «Текст» (не для «Радио»), «Ещё».
  - «О файле» — `ModalBottomSheet`: список «Источник, Кодек, Битрейт, Частота, Разрядность, Каналы, Контейнер, Файл, Размер» (label muted / значение).
  - «Ещё» — `AlertDialog` (прокрутка до 440 dp): `CoverModeChooser`, выбор/сброс пользовательской обложки (через `OpenDocument`, сохраняется URI с persistable permission в SharedPreferences `player_settings` по SHA-256 от URI), таймер сна (`15/30/45/60`, «До конца», «Выкл.», обратный отсчёт каждую секунду), «Сохранить в Music» для схем `ytm`, `ym`, `vk` (на API 29+ сразу, на 8–9 через выбор папки `OpenDocumentTree`).
  - «Текст» — `LyricsDialog` (см. §7).

## 4. `CoverMode` и визуализация

`enum CoverMode` (`MobileFeatures.kt:39-41`), 7 режимов: `Hd("HD")`, `Ascii("ASCII")`, `Pixel("Pixel")`, `Cassette("Кассета")`, `Bars("Спектр")`, `Spikes("Шипы")`, `Plasma("Плазма")`. Хранится в SharedPreferences `player_settings` (`cover_mode`) и выбирается в настройках и в «Ещё» плеера.

Отрисовка в `CoverVisual` (`ui/PlayerVisuals.kt:53-167`), контейнер `Box` с фоном `TerminalBackground`:
- **Hd**: заглушка `♫` `headlineSmall` muted + `AsyncImage` (Coil) с `ContentScale.Crop` на весь квадрат.
- **Pixel**: Coil-запрос `allowHardware(false).size(80)`, `Bitmap.createScaledBitmap` до 28×28, затем `Image` с `FilterQuality.None` и `FillBounds` (nearest-neighbor).
- **Ascii**: та же загрузка, масштаб 28×17, перевод в градации серого по формуле `0.2126R+0.7152G+0.0722B`, символы из шкалы `" .:-=+*#%@"`, вывод `Text` моноширинным шрифтом `10.sp`, `lineHeight 11.sp`, цвет `TerminalGreen`, padding 4 dp.
- **Cassette**: `Canvas` рисует корпус кассеты (94%×58%, скругление 14 dp, серо-синий вертикальный градиент), тёмную планку, две катушки с 6 спицами (`TerminalGreen`), вращение противоположное при воспроизведении (фаза 0→360° за 4200 мс), нижнюю линию cyan; поверх по центру круглая обложка 44 dp (`AsyncImage` + `CircleShape`).
- **Bars**: `Canvas` с padding 12 dp, 24 полосы по числу `AudioSpectrum.bands`; высота `4% + 91%·level`, ширина 70% шага, вертикальный градиент `TerminalGreen → TerminalCyan`.
- **Spikes**: `Canvas`, окружность радиуса 22% minDimension; 24 луча из центра наружу от `radius` до `radius·(1.13+level)`, чётные зелёные, нечётные cyan; плюс бледное кольцо.
- **Plasma**: `Canvas`, 3 слоя-контура по 96 точкам вокруг центра; радиус `radius·(0.86 + layer·0.26 + ripple·(0.13 + level·0.59))`, где `ripple = sin(angle·(4+layer) + phase)`; цвета cyan, green, `#C968E8`; `drawPath` со `Stroke((2+layer).dp)` и alpha 0.60; вращение фазы при воспроизведении.
- Реактивные режимы (`Bars`, `Spikes`, `Plasma`) включают `AudioSpectrum.visible = true` только при `playing`, в `DisposableEffect` сбрасывают `visible` и `AudioSpectrum.reset()`. `Cassette`/`Plasma` используют `rememberInfiniteTransition` (линейно 4200 мс) для фазы.
- Для `Pixel`/`Ascii`/`Cassette`/`Plasma` обложка грузится отдельно от `Hd`; для реактивных режимов сама обложка не рисуется (только визуализация).

### `AudioSpectrum` — как получает данные

- `playback/AudioSpectrum.kt:17-24`: синглтон с `@Volatile var visible`, `MutableStateFlow(FloatArray(24))` `bands` (подписывается `CoverVisual` через `collectAsStateWithLifecycle`), `publish()` и `reset()`.
- `SpectrumAudioProcessor` (`:27-86`) — `BaseAudioProcessor` Media3, устанавливается в `PlaybackService.kt:83-89` в `DefaultAudioSink.Builder().setAudioProcessors(arrayOf(SpectrumAudioProcessor()))`. Работает только для PCM16 (`onConfigure`), иначе отключается.
- В `queueInput` при `AudioSpectrum.visible`:
  - дублирует буфер little-endian, микширует каналы в моно (сумма short / channels / 32768);
  - заполняет окно 512 сэмплов с окном Ханна;
  - при заполнении считает 24 полосы: коэффициенты `2·cos(2π·f/rate)`, `f` логарифмически от 90 Гц до 6300 Гц (ограничение Найквистом), рекурсивный резонатор (алгоритм Гёрцеля), мощность → `ln1p(sqrt(power)/3)/3`, clamp 0..1;
  - публикует массив в `AudioSpectrum.bands`, сбрасывает окно и пропускает кадры до частоты обновления 20 Гц (`sampleRate/20 - 512`);
  - при `visible=false` анализ пропускается.
- В конце всегда `replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()` — байты аудио не изменяются (это проверяет тест `SpectrumAudioProcessorTest`). При смене трека `PlaybackService` вызывает `AudioSpectrum.reset()`.

## 5. Источники, аккаунты и точки расширения

### 5.1 `AccountProvider` и хранение

- `AccountProvider` (`accounts/SecureAccountStore.kt:13-15`): `YouTube("YouTube Music")`, `Yandex("Яндекс Музыка")`, `Vk("VK Музыка")`.
- `SecureAccountStore`: шифрует AES-256-GCM (IV 12 байт + ciphertext + tag 16 байт) с ключом AndroidKeyStore, AAD = имя провайдера; хранит Base64 в `SharedPreferences("encrypted_accounts_v1")`; расшифровка при ошибке возвращает `null`. Используется в `MainViewModel`, `MobileFeatures`, `PlaybackService` (`StreamResolver`).
- Вход (`MobileFeatures.kt:166-196`):
  - YouTube: пользователь вставляет заголовок Cookie или логинится в WebView; `YtmSession.parse` проверяет наличие `SAPISID`/`__Secure-3PAPISID`, затем `streams.youtube.validateSession`.
  - Yandex: токен OAuth (печатные ASCII 0x21..0x7e) либо device-flow `YandexDeviceLogin` с Client ID/секретом собственного OAuth-приложения; валидация `streams.yandex.validate`.
  - VK: токен с доступом к аудио; валидация `streams.vk.validate`.
  - После валидации `accounts.save`, вызов `PlaybackService.accountsChanged()` (инкремент `accountRevision`, сбрасывает кеш потоков), обновление `signedIn`.
- `MobileFeatures.init` (`:103-108`) на старте заполняет `signedIn` по наличию credential в хранилище.

### 5.2 `StreamingSource`

`interface StreamingSource` (`sources/StreamingSource.kt:37-47`):
```kotlin
val provider: AccountProvider
val scheme: String
fun validate(token: String)
fun search(query: String): List<SourceTrack>
fun collection(): List<SourceTrack>
fun playlists(): List<SourcePlaylist>
fun playlist(id: String): List<SourceTrack>
fun recommendations(): List<SourceTrack>
fun resolve(id: String): ResolvedStream
```
- `SourceTrack(id,title,artist,album,artwork,durationMs,available,hls)`; `toQueueTrack(source)` строит URI `source.scheme://track/<id>`, source = `provider.label`, `mimeType = HLS_MIME` при `hls`.
- `SourceHttp` — общий OkHttp: `callTimeout=15s`, `followRedirects=false`, ошибки 401/403/404/451/прочие HTTP маппятся в `SourceException`, лимит ответа 8 МБ (по умолчанию). `httpsUrl` пропускает только HTTPS без userinfo.
- `ResolvedStream(url, mime)`; `HLS_MIME = "application/x-mpegURL"`.

`VkMusicClient` (`sources/VkMusicClient.kt`):
- `scheme="vk"`, базовый URL `https://api.vk.com/method/`, версия API `5.131`, `lang=ru`, POST-form `access_token`.
- Методы: `validate` → `audio.get` (`count=1`); `search` → `audio.search (q, count=100)`; `collection` → `audio.get (count=100)`; `recommendations` → `audio.getRecommendations (count=100, shuffle=1)`; `playlists` → `audio.getPlaylists (count=100)`; `playlist(id)` → `audio.get` с `owner_id`, `playlist_id`, `album_id`, `access_key` (id формата `owner_id_playlist_id[_access_key]`); `resolve(id)` → `audio.getById (audios=id)` + `parseStream`.
- Парсинг: `parseTracks` читает `response.items`; `parseTrack` формирует id из `owner_id`, `id`, `access_key`, берёт `title` + `subtitle` в скобках, `artist`, `album.title`, `album.thumb.photo_600/300`, длительность с→мс; `available` = есть поток или нет `content_restricted`/`url`; `parseStream` только HTTPS `url`, отбрасывает `audio_api_unavailable`, HLS если `.m3u8` без query, иначе `audio/mpeg`. Ошибки VK: коды 5/27/28 — токен, 7/15/201/203 — доступ к аудио.

`YandexMusicClient` (`sources/YandexMusicClient.kt`):
- `scheme="ym"`, база `https://api.music.yandex.net`, заголовки `X-Yandex-Music-Client: YandexMusicAndroid/24023621`, `Authorization: OAuth <token>`.
- Методы: `validate`/`accountId` → `account/status` (`result.account.uid`), `search` → `search?text=&type=track`, `collection` → `users/{uid}/likes/tracks` → `findTracks` через POST `tracks` (`track-ids` до 100 за запрос, максимум 500), `playlists` → `users/{uid}/playlists/list` + `users/{uid}/likes/playlists` (id `owner:kind`), `playlist(owner:kind)` → `users/{owner}/playlists/{kind}?rich-tracks=true`, `recommendations` → `rotor/station/user:onyourwave/tracks?settings2=true`, `resolve(id)` → `tracks/{id}/download-info`: выбор лучшего `mp3` без `preview`, скачивание XML `downloadInfoUrl` (лимит 64 КБ), `parseDownloadInfo` формирует MD5-подпись `XGRlBW9FXlekgbPrRHuSiA` + путь без `/` + `s`, возвращает `https://<host>/get-mp3/<md5>/<ts><path>` с MIME `audio/mpeg`. Дополнительно `album(id)`, `track(id)`, `playlistByUuid(id)` для импорта.
- `parseTrack`: id `\d+(:\d+)?`, отбрасывает `podcast`/`audiobook*`, склеивает артистов через `, `, версию в скобках, обложку `coverUri` с заменой `%%` на `400x400`, длительность `durationMs`, `available`/`availableForPremiumUsers`.

`YtmClient` / `YtmSession` (`ytm/`):
- InnerTube: POST `https://music.youtube.com/youtubei/v1/<endpoint>?prettyPrint=false` (и `https://www.youtube.com` для части попыток), `context.client` из профилей `WEB`, `WEB_REMIX`, `ANDROID_VR`, `ANDROID_MUSIC`; `X-YouTube-Client-Name/Version`, User-Agent, `X-Goog-Visitor-Id`, подписанные заголовки сессии. OkHttp с `callTimeout=7s`, без редиректов, лимит ответа 8 МБ.
- `search` — endpoint `search`, params `EgWKAQIIAWoKEAkQChAFEAMQBA%3D%3D` (песни/треки); при `AUTH_REQUIRED` с протухшей сессией повторяет как гость.
- `validateSession` — `account/account_menu`, проверяет `loggedOut` и `hasActiveAccount`.
- `playlist(id)` — `browse` с `browseId=VL<id>`, пагинация `continuation` (не более 10 страниц/500 треков).
- `resolve(videoId)` — синхронный (вызывается Media3 на потоке загрузки): `player` с `videoId`; попытки по порядку: подписанный `WEB_REMIX` на music origin (если есть сессия), `ANDROID_VR`, `ANDROID_MUSIC`, анонимный `WEB_REMIX`; для анонимных используется `visitorData` (из поиска или probe `browse`). Выбор аудио — `YtmParser.audio`: `streamingData.adaptiveFormats`, только `audio/mp4` и `audio/webm` с HTTPS `url` (без `signatureCipher`), максимальный битрейт. Ошибки — `YtmFailure` (`AUTH_REQUIRED`, `AGE_RESTRICTED`, `UNAVAILABLE`, `NETWORK_ERROR`).
- `YtmSession` — не хранит токенов само по себе: разбирает заголовок Cookie, оставляет только известные поля сессии (`SID`, `HSID`, `SSID`, `APISID`, `SAPISID`, `SIDCC`, `LOGIN_INFO`, `__Secure-1/3*`, `VISITOR_INFO1_LIVE`), требует `SAPISID` или `__Secure-3PAPISID`; генерирует `SAPISIDHASH` SHA-1 (`seconds sid origin`) и заголовки для music origin. Сам Cookie/сессия хранится только в `SecureAccountStore` под ключом `YouTube`.
- `YtmParser` — разбор поиска (`musicResponsiveListItemRenderer`, `musicCardShelfRenderer` top result), дедупликация по videoId, артист/альбом по `browseEndpoint` (`UC...`, `MPRE...`), длительность из `lengthText`/`fixedColumns`/subtitle, обложка — максимальная из thumbnail; `playabilityError` различает возраст, логин, сеть и недоступность; `hasActiveAccount`, `isVideoId` (11 символов), `visitorData` (безопасные ASCII 0x21..0x7e), `continuation`.

`RadioRepository`: см. §2; станции хранятся как `name`+HTTPS URL, пресеты зашиты, `add` запрещает дубли; поток играет как обычный URL (source `"Радио"`), без отдельного resolver.

### 5.3 SoundCloud и добавление нового источника

**SoundCloud отсутствует.** Нет ни класса, ни домена, ни упоминания в коде/README. Поддерживаемые сетевые источники: YouTube Music (вкладка YouTube), Яндекс Музыка и VK Музыка (каталог «Сервисы»), радио (поток по URL), импорт плейлистов Spotify/Deezer/Apple Music/Яндекс/YouTube (только как список для сопоставления с локальной библиотекой и поиском YTM, не как плееры).

Отдельного файла вроде `Sources.kt` или реестра провайдеров нет — подключение нового `StreamingSource` распределено по жёстко зашитым местам:
1. `AccountProvider` (`accounts/SecureAccountStore.kt:13`) — добавить провайдера, если нужен аккаунт (иначе потребуется переделка типов `StreamingSource.provider` и `StreamPage`).
2. Реализация `StreamingSource` с `scheme`, `validate/search/collection/playlists/playlist/recommendations/resolve` и URI-схемой для `QueueTrack` (`sources/StreamingSource.kt`).
3. `StreamResolver` (`playback/StreamResolver.kt:12-32`): создать клиент с лямбдой токена, добавить ветку в `provider(uri)` и `resolve(uri)`.
4. `MobileFeatures`: `StreamPage` enum (`:42`), `provider(page)` (`:160-164`), `storeValidated` (`:188-196`), `signIn`/UI входа (`AccountScreens.kt:96+`, `YouTubeLoginWeb` для особых случаев).
5. UI: `SourceScreens.kt` (`SourcesScreen`/`CatalogScreen`), подписи и действия.
6. `PlaybackService.onAddMediaItems`/`ResolvingDataSource` подхватят любую схему, для которой `StreamResolver.provider(uri) != null`; HLS поддерживается через `StreamingSource` → `SourceTrack.hls`/`ResolvedStream.mime` и `HLS_MIME`.
7. `OfflineSaver` (`library/OfflineSaver.kt:147`) — добавление схемы в `PlayerExtras` (`track.uri.scheme in setOf(QueueTrack.YTM_SCHEME, "ym", "vk")`) и поддержка MIME/юзкейса сохранения.
8. `PlaylistImporter` — только если нужен импорт ссылок этого сервиса.
9. Тесты парсеров в `src/test` (JVM, без Android).

То есть минимальная точка для нового потокового источника без аккаунта/каталога — `StreamingSource` + `StreamResolver` + схема; для полноценного каталога с аккаунтом — ещё 4–5 мест (см. выше). Radio фактически отдельный лёгкий источник (URL) без интерфейса `StreamingSource`.

## 6. Плеер

### 6.1 `QueueTrack` и модели

- `QueueTrack` (`playback/QueueTrack.kt:12-22`): `uri`, `title`, `artist`, `album`, `artwork`, `durationMs`, `source`, `format`, `mimeType`. `toMediaItem()` пишет `mediaId = uri`, `requestMetadata.mediaUri`, метаданные (title/artist/album/artwork/duration/music/playable) и extras `source`, `format`, `mime`.
- `LocalTrack.toQueueTrack()` → source `"LOCAL"`; `YtmTrack.toQueueTrack()` → URI `ytm://track/<videoId>`, source `"YTM"`; `SourceTrack.toQueueTrack(source)` → `<scheme>://track/<id>`, source = label провайдера («Яндекс Музыка», «VK Музыка»); радио — прямой HTTPS URL, source `"Радио"`.
- `PlayingTrack` (`PlayerController.kt:26-34`) — облегчённое представление для UI; `PlaybackState` (`:36-57`) — подключение, ошибки (`error`, `ytmFailure`), `audioFormat`, `radioTitle`, очередь, индексы, `playing`, `showPause`, `buffering`, `canSeek/canPrevious/canNext`, позиция/длительность, shuffle, repeat.

### 6.2 `PlayerController`

- Создаёт `SessionToken` на `ComponentName(PlaybackService)`, `MediaController.Builder(...).buildAsync()`, подключается в `init` (`:73-75`), слушает `Player.Listener.onEvents` → `refreshQueueAndPlayback`.
- `refreshQueueAndPlayback` (`:198-229`) пересобирает `PlaybackState`: очередь из `getMediaItemAt` → `toPlayingTrack`, текущую позицию/длительность (берёт метаданные, если `player.duration` неизвестна), доступность команд, `audioFormat(player)` (выбранная аудиодорожка: кодек, битрейт, частота, `pcmEncoding` → битность, каналы, контейнер), ошибку из `PlaybackService.failure` (по совпадению mediaId) или `PlaybackException` → `errorText` (ищет `YtmException` в цепочке cause, иначе русские сообщения по кодам IO).
- Управление: `playQueue` (`setMediaItems`, `prepare`, `play`), `playAt`, `togglePlay` (`Util.handlePlayPauseButtonAction`), `retryTrack` (`prepare` + `play`), `seek`, `previous`/`next` с проверкой доступности команд, `toggleShuffle`, `toggleRepeat` (OFF→ALL→ONE→OFF), `move`/`remove`/`clearQueue`, `setSleepTimer` (custom command), `stopIfSource` (останавливает, если текущий источник совпадает — используется при логауте), `positionMs()`.
- `PlaybackService.failure` — статический `@Volatile` `Failure(mediaId, message, type)`, заполняется в `onPlayerError` по `YtmException`/`SourceException`; `errorText` UI берёт его при наличии.

### 6.3 `PlaybackService`

- `onCreate` (`PlaybackService.kt:59-151`): `StreamResolver(SecureAccountStore.get(this))`; `ResolvingDataSource.Factory(DefaultDataSource.Factory)` — если `resolver.provider(uri) != null`, URI подменяется на резолвнутый поток; `DefaultLoadErrorHandlingPolicy`:
  - не ретраит `StreamTypeChanged`, `SourceException`, `YtmException` (кроме сетевой);
  - при HTTP 403/410 для потокового URI удаляет кеш и до 2 раз повторяет с задержкой `300·errorCount` мс.
- `DefaultRenderersFactory` с `DefaultAudioSink.Builder().setEnableFloatOutput(false).setAudioProcessors(arrayOf(SpectrumAudioProcessor()))`; `ExoPlayer` с `AudioAttributes` usage=media/content=music (обработка фокуса), `setHandleAudioBecomingNoisy(true)`, `setWakeMode(WAKE_MODE_NETWORK)`.
- Слушатель: сброс `failure`/`AudioSpectrum` при смене трека, сброс `failure` на READY/BUFFERING, `onPlayerError`: если в cause есть `StreamTypeChanged` и трек ещё не пробовали — на следующем тике подменяет `MediaItem` (fragment `hls` и/или `HLS_MIME`) и переподготавливает с сохранением `playWhenReady`; иначе сохраняет `Failure` для UI.
- `MediaSession` с `SessionCallback`:
  - `setSessionActivity` — PendingIntent на `MainActivity` с `OPEN_PLAYER=true`.
  - `onConnect`: для чужих контроллеров убирает `COMMAND_SET_MEDIA_ITEM` и `COMMAND_CHANGE_MEDIA_ITEMS`; своему приложению добавляет `SleepTimer.COMMAND`.
  - `onCustomCommand`: только своё приложение и только `SleepTimer.COMMAND`.
  - `onAddMediaItems`: только своё приложение; выставляет `setUri(withStreamType(uri, mime))` и `setMimeType(mime)` по `MIME_KEY`.
- `resolveStream` (`:155-170`): LRU `LruCache<Uri, CachedStream>(24)`, запись `(uri, hls, validUntil = now + 120_000 мс)`; при изменении `accountRevision` кеш полностью чистится; если реальный тип потока расходится с fragment `"hls"`, бросает `StreamTypeChanged` для переключения.
- `onTaskRemoved` — `pauseAllPlayersAndStopSelf()`; `onDestroy` — закрытие таймера, `failure=null`, `AudioSpectrum.reset()`, освобождение player/session.
- `SleepTimer` (`playback/SleepTimer.kt`): таймер на `Handler`, по истечении `pause()`; «до конца трека» через `pauseAtEndOfMediaItems`; статус в общем `StateFlow` для UI.

### 6.4 `StreamResolver`

- Держит три клиента с лямбдами, читающими `SecureAccountStore.credential(provider)` при каждом обращении (поэтому после смены токена берутся новые).
- `provider(uri)` (`:17-22`): `ytm`→YouTube, `ym`→Yandex, `vk`→Vk, иначе `null` (локальные файлы, радио, произвольные URL идут напрямую без резолвера).
- `resolve(uri)` (`:24-32`): берёт `uri.lastPathSegment` как id; YouTube → `youtube.resolve(id)` (URL + mimeType), Yandex → `yandex.resolve(id)`, VK → `vk.resolve(id)`; `null` → `SourceException`. Вызывается из `ResolvingDataSource` (плеер) и `OfflineSaver.save` (сохранение).

### 6.5 `OfflineSaver`

- Резолвит `PlayingTrack.uri` через `StreamResolver`, проверяет HTTPS-URL; поддерживаемые MIME: `HLS_MIME`/`audio/mp4` → `.m4a`, `audio/webm` → `.webm`, `audio/mpeg` → `.mp3`, иначе ошибка.
- Имя файла `Artist - Title` с очисткой недопустимых символов (до 120 символов).
- API 29+: `MediaStore.Audio.Media` с `RELATIVE_PATH=Music/music-cli`, `IS_PENDING=1` → запись → снятие `IS_PENDING`; при ошибке удаление. API 26–28: `DocumentsContract.createDocument` в выбранной пользователем папке (SAF).
- Прогрессивный поток: для mp3 дописывает ID3v2.4 (`TIT2`, `TPE1`, `TALB`), затем копирование с лимитом 250 МБ и проверкой `job.ensureActive()`.
- HLS (`copyHls`): скачивает плейлист (лимит 2 МБ), выбирает вариант с максимальным `BANDWIDTH` (один уровень), требует `#EXTM3U` и `#EXT-X-ENDLIST`, отвергает `BYTERANGE`, `DISCONTINUITY` и шифрование (`EXT-X-KEY` не `NONE`), собирает сегменты и `EXT-X-MAP` (до 2000), скачивает во временные файлы, remux-ит AAC-дорожку (`audio/mp4a-latm`) через `MediaExtractor` → `MediaMuxer` в MP4, копирует в назначение, временные файлы удаляет.

## 7. Тексты песен

- `LrcParser` (`lyrics/LrcParser.kt`): парсит LRC-строки с тегами `[mm:ss]`, `[mm:ss.xx]`, `[h:mm:ss.xx]` (1–4 цифры минут, 1–3 дробных), поддерживает несколько тегов в строке (дубликат текста на каждое время), `[offset:ms]` (±1 ч), удаляет `[ar:...]`/`[ti:...]` и подобные заголовки в plain-режиме, вырезает enhanced-таймкоды `<mm:ss.xx>`; если есть хоть один таймированный тег — `Lyrics.synced = true` (все строки имеют время) и сортирует по времени; иначе plain-строки без времени. `activeIndex(positionMs)` — бинарный поиск последней строки с временем ≤ позиции, `-1` до первой или для несинхронизированного текста.
- `LyricsRepository` (`lyrics/LyricsRepository.kt`): `load` сначала ищет соседний `.lrc` рядом с локальным файлом (`sidecar`: `file`-путь или `MediaStore.DATA` через content URI; на Android 10+ доступ может быть закрыт scoped storage → тогда пользователь может выбрать LRC вручную), затем запрос `GET https://lrclib.net/api/get?track_name=&artist_name=[&album_name=][&duration=секунды]` с `User-Agent: music-cli-android/0.5.0`; ответ до 512 КБ; берёт `syncedLyrics` → `LrcParser.parse` (если `synced`), иначе `plainLyrics` → `LrcParser.plain`; успешный результат кешируется в `LruCache(60)` по `(uri,title,artist,album,duration)`; 404 → `null`. `readFile(uri)` читает выбранный пользователем файл (до 512 КБ).
- Показ в UI (`ui/PlayerExtras.kt:167-228`, `LyricsDialog`):
  - открывается кнопкой «Текст» в `PlayerExtras` (недоступна для `Радио`);
  - загрузка в `produceState` на `Dispatchers.IO`; состояния «Ищу текст…», ошибка, «Текст не найден.» или список строк;
  - синхронизированные строки: позиция опрашивается каждые 140 мс через `model.player.positionMs()`, активная строка (`lines.activeIndex(position)`) подсвечивается `TerminalGreen`, остальные `TerminalText`; `LazyColumn` автоматически прокручивается на `active - 2`; клик по строке с таймкодом делает `player.seek(time)` (если `state.canSeek`); plain-текст просто отображается без подсветки;
  - кнопки «Дзен»/«Обычный вид» — Zen разворачивает диалог на весь экран (`DialogProperties(usePlatformDefaultWidth=false, decorFitsSystemWindows=false)`), шрифт `headlineSmall`, `safeDrawingPadding`; «Открыть LRC» — выбор файла; «Закрыть»;
  - **перевода нет**, **караоке по словам нет** (enhanced-таймкоды удаляются), **поиска/редактирования текста нет**; Zen — только полноэкранный режим текущего списка.

## 8. Тесты

Все тесты — обычные JVM-тесты JUnit 4 в `android/app/src/test/java/com/musiccli/android/`; `androidTest/` нет, инструментальных тестов нет. Запуск: `gradle testDebugUnitTest` из `android/` (так в README и CI), либо `gradle test` (задача `testDebugUnitTest`).

| Файл | Что проверяет |
|---|---|
| `AudioFormatInfoTest.kt` | форматирование бейджа (кбит/с, кГц, бит, кан.), `codecName`, `withFile` (только недостающие поля), отрицательные значения игнорируются. |
| `LrcParserTest.kt` | сортировка/несколько тегов/offset/BOM, `activeIndex`, plain без фейковых времён, заголовки, enhanced-таймкоды, пустой результат при одних заголовках. |
| `PlaylistImporterTest.kt` | `parseLink` для Spotify/Deezer/Yandex/Apple/YouTube и отказ от фишинговых/неполных URL; CSV с кавычками/переносами; `;`/TSV/plain-списки; `matchScore` (артист, длительность). |
| `SecureAccountStoreTest.kt` | round-trip всех провайдеров, уникальные nonce, logout только своего ключа, отказ при подмене шифртекста/битой Base64/переносе между провайдерами. |
| `SourceParsersTest.kt` | парсинг трека Яндекса (артисты, версия, обложка, `available`, фильтр аудиокниг), MD5-подпись `downloadInfoUrl` и валидация host/path, VK: id `owner_id_access_key`, HLS/MP3, `content_restricted`, placeholder `audio_api_unavailable`, парсинг ответа/ошибок. |
| `SpectrumAudioProcessorTest.kt` | пустой буфер Media3, анализ не изменяет и не теряет PCM-байты. |
| `YtmParserTest.kt` | поиск (shelf, top result, дедуп, коллекции), пустые/битые ответы, `isVideoId`, выбор максимального битрейта HTTPS `audio/mp4`/`audio/webm` без `signatureCipher`/http, `playabilityError` (логин/регион/сеть). |
| `YtmPlayabilityTest.kt` | различение AGE/AUTH/UNAVAILABLE/NETWORK, continuation, валидация `visitorData`, `YtmSession.parse` whitelist cookie и `SAPISIDHASH`, отказ от инъекции заголовков. |

Не покрыты тестами: UI/Compose, `PlaybackService`, `PlayerController`, `StreamResolver`, `OfflineSaver`, `LocalLibraryRepository`/`LocalAudioDetails`, `MobileFeatures`, `LyricsRepository` (сеть/sidecar), `YandexDeviceLogin`, `RadioRepository`, реальные сетевые вызовы.

## 9. Сборка

Из `android/README.md:20-34` и `android/app/build.gradle.kts`:
- Требования: JDK 17, Gradle 8.11.1, Android SDK (platform `android-35`, build-tools `34.0.0`), лицензии `sdkmanager --licenses`, путь к SDK в `ANDROID_HOME` или `android/local.properties`.
- Команды:
  ```sh
  sdkmanager "platforms;android-35" "build-tools;34.0.0"
  cd android
  gradle testDebugUnitTest assembleRelease
  ```
- Артефакт: `android/app/build/outputs/apk/release/app-release.apk`; установка `adb install app/build/outputs/apk/release/app-release.apk`.
- Подпись: 4 переменные `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`; если все отсутствуют — release подписывается debug-ключом. `isMinifyEnabled=false`, `proguard-rules.pro` пуст.
- Gradle wrapper не входит в репозиторий (`gradlew` отсутствует) — используется установленный Gradle.
- CI (`.github/workflows/build.yml:136-191`): job `build-android` ставит JDK и Gradle 8.11.1, ставит SDK-пакеты, для тегов `v*` собирает keystore из секрета `ANDROID_KEYSTORE_BASE64` и трёх паролей/алиаса, запускает `gradle testDebugUnitTest assembleRelease`, проверяет APK через `apksigner` и кладёт `music-cli-android.apk` в релиз.
- `android/README.md` также упоминает локальный комплект `android/.local/run.ps1` для Windows (каталог в `.gitignore`) и ограничения путей с кириллицей для AAPT2.

## 10. Вывод: что уже есть из «терминальной» эстетики и что предстоит сделать

### Уже есть
- Тёмная палитра terminal/retro (`#0B0F14`/`#121821` + зелёный `#58F5A6`, cyan `#5CE1E6`, amber `#FFB86C`) и переключение Terminal/Retro в настройках (`TerminalTheme.kt`).
- Моноширинная типографика для всей `MaterialTheme` (`terminalType`).
- Прямоугольные элементы без скруглений: `TerminalButton` (`RectangleShape`), рамки 1 dp, панели `StatusPanel`, вкладки `TerminalTab`, строки треков и очереди, карточка плеера.
- Символьная «терминальная» графика: ASCII-прогресс `[━━━───]` в `SeekControls`, заглушка `♫`, ASCII-обложка из символов `" .:-=+*#%@"`, кнопки `|<`, `❚❚`, `▶`, `>|`, `↑`, `↓`, `×`, `▶` в очереди.
- Пользовательские визуализации обложки (`CoverMode`: HD, ASCII, Pixel, Cassette, Bars, Spikes, Plasma) с реакцией на звук через реальный спектр из аудио-пайплайна (`SpectrumAudioProcessor` → `AudioSpectrum`).
- Минималистичный `MiniPlayer`, шапка `music-cli v0.5.0`, Zen-режим текста, инфо-панель «О файле».

### Что выглядит недоделанным / предстоит переделать или добавить
- **Material3-компоненты всё ещё «материальны»**: `OutlinedTextField` (скруглённые углы по умолчанию, Material-подсветка), `Slider` (стандартный Material-слайдер вместо чисто терминального бара/символьной шкалы), `AlertDialog`, `ModalBottomSheet`, `CircularProgressIndicator`, `TextButton` с `ButtonDefaults` — единый терминальный стиль не выдержан; часть диалогов имеет скругления и стандартные цвета Material.
- **Вкладки**: 5 вкладок с фиксированным весом и шрифтом 10 sp сжимаются на узких экранах; нет терминального ряда `[1] Файлы [2] YouTube ...`, командной строки/команд, горячих клавиш, статус-бара с подсказками.
- **ASCII-обложка и Pixel**: жёстко фиксированные 28×17/28×28 и 10 sp, зависят от ширины; нет адаптации к размеру контейнера, дизеринга, цветной ASCII, настройки плотности (как `g:hd>pixel` в CLI) и кеша битмапов.
- **Визуализатор**: только 24 полосы, только PCM16, частота обновления 20 Гц, привязан к глобальному `AudioSpectrum.visible` (сбрасывается при dispose); нет режима «выключено» в перечислении (есть только Hd/ASCII/Pixel/Cassette/Bars/Spikes/Plasma), нет визуализации вокруг обложки в одном кадре с ней (Bars/Spikes/Plasma полностью заменяют обложку), нет плавных анимаций затухания (значения скачут).
- **Плеер/очередь**: экран плеера — длинный `LazyColumn` с карточкой и очередью; нет отдельных терминальных панелей/вкладок, нет drag-and-drop очереди (только `↑`/`↓`), нет waveform/перемотки символами без `Slider`, опрос позиции 250/140 мс через корутины.
- **Тексты**: нет перевода, караоке по словам, поиска, регулировки смещения, кеша LRCLIB на диск; Zen — просто полноэкранный диалог; sidecar `.lrc` на Android 10+ часто недоступен без ручного выбора файла.
- **Настройки**: только аккаунты, выбор Terminal/Retro и вид обложки; нет настроек темы/шрифта/плотности, размера обложки, поведения вкладок, кеша, прозрачности/фона.
- **Источники**: нет SoundCloud и других потоковых сервисов; интеграция нового источника жёстко размазана по `AccountProvider`/`StreamResolver`/`MobileFeatures`/`SourceScreens`/`OfflineSaver` (нет реестра/`Sources.kt`); URL-источники (радио) не используют `StreamingSource`.
- **Сборка и качество**: нет gradle wrapper; release без minify; только JVM-тесты парсеров (нет тестов PlaybackService/UI/OfflineSaver/сети); release по умолчанию подписывается debug-ключом; `usesCleartextTraffic=false` и whitelists — осознанные ограничения, но требуют учёта при новых источниках.
