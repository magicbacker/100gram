# 100gram — архитектура, карта хуков, БД и roadmap

Автор: **Tool Exe**. База: форк `https://github.com/Nekogram/Nekogram` (слит с апстримом `059479b`, Nekogram 13.4.6 / TG 7421).

---

## 1. Чеклист форка и ребрендинга

| Файл | Изменение |
|---|---|
| `gradle.properties` | `APP_PACKAGE=org.hundredgram.android`, `APP_VERSION_NAME=1.0.0` (TG-версии не трогаем) |
| `settings.gradle` | `rootProject.name = "100gram"` |
| `build.gradle` (root) | `minSdkVersion 24` (targetSdk 36, compileSdk 37 — как в апстриме) |
| `TMessagesProj/build.gradle` | `ndk { abiFilters 'armeabi-v7a', 'arm64-v8a' }` — нативка только под ARM |
| `TMessagesProj_App/build.gradle` | убран Sentry Gradle plugin (FOSS), ABI-сплиты только ARM, имя файла `100gram-<ver>-<code>-<abi>.apk` |
| `AndroidManifest.xml` | `@string/Nekogram` → «100gram»; mime-типы `vnd.org.hundredgram.android.*`; + `HundredGramSettingsActivity`, `LockActivity` |
| `res/xml/auth.xml`, `sync_contacts.xml`, `auth_menu.xml`, `contacts.xml`, `ContactsController.java` | accountType `org.hundredgram.android` (иначе конфликт с установленным Nekogram) |
| `res/values*/strings.xml`, `strings_neko.xml` | `AppName`=100gram; «Nekogram» в текстах → «100gram» (ключи не менялись) |
| `res/drawable/ic_launcher_*`, `mipmap-*` | новые иконки, см. §4 |
| `Extra.java` | **не меняется**: `APP_ID/APP_HASH` берутся из `BuildConfig.API_ID/API_HASH`, которые Gradle читает из `local.properties` (`apiId`, `apiHash`) |
| `UpdateHelper.java` | отключён канал обновлений Nekogram (иначе предложит «обновиться» на Nekogram) |
| `AnalyticsHelper.java` | аналитика/Sentry по умолчанию **выключены** (opt-in) |
| `NekoSettingsActivity.java` | строка «100gram Preferences»; убраны канал/донат/перевод/новости Nekogram; ссылки → репозиторий 100gram |

### `local.properties`
```properties
sdk.dir=/home/<you>/Android/Sdk
apiId=1234567                     # https://my.telegram.org/apps
apiHash=0123456789abcdef0123456789abcdef
storeFile=/abs/path/100gram.jks   # опционально: подпись релиза
storePassword=***
keyAlias=100gram
keyPassword=***
```

### Первая сборка (Linux / WSL2, Ubuntu 22.04+)
```bash
sudo apt update && sudo apt install -y git curl unzip openjdk-21-jdk ccache
git clone --recursive --shallow-submodules https://github.com/magicbacker/100gram.git && cd 100gram
API_ID=1234567 API_HASH=0123... ./Tools/100gram/build-local.sh
# результат: TMessagesProj_App/build/outputs/apk/release/100gram-1.0.0-73030-arm64-v8a.apk
```
Ресурсы: ≥ 16 ГБ RAM, ≥ 40 ГБ диска; первая нативная сборка (ffmpeg, boringssl, tgcalls, libvpx…) — 1–3 часа.

### GitHub Actions
`.github/workflows/build.yml` (ubuntu-latest, ccache, JDK 25, NDK 27.3): запуск по тегу `v*` или вручную.
Secrets: `API_ID`, `API_HASH`, `KEYSTORE_JKS` (base64 jks), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`,
`GOOGLE_SERVICES_JSON` (опционально; без него генерируется заглушка → FCM-пуши не работают).

---

## 2. Пакет `org.hundredgram.*` и точки врезки

```
org.hundredgram
├── HundredGram.kt            init, lifecycle (FLAG_SECURE, app lock), top activity
├── HundredGramConfig.kt      SharedPreferences "hundredgram_config" (отдельно от NekoConfig)
├── HundredGramHooks.kt       ЕДИНСТВЕННЫЙ API для апстрима: @JvmStatic, никогда не бросает, fail-open
├── TelegramBridge.kt         единственный Kotlin-«движок», импортирующий org.telegram.* (буфер для merge)
├── db/                       HundredGramDatabase (SQLiteOpenHelper), DAO, CryptoBox (AES-GCM, Keystore)
├── features/
│   ├── ghost/GhostMode.kt
│   ├── antirecall/AntiRecall.kt
│   ├── applock/AppLock.kt, LockActivity.kt
│   ├── duress/Duress.kt
│   ├── soberlock/SoberLock.kt, SoberQuiz.kt
│   ├── quickshot/QuickShot.kt
│   ├── toast/ToastEngine.kt
│   ├── icebox/Icebox.kt
│   └── LocalCommands.kt      ..ice / ..sober / ..ghost / ..secret
└── ui/                       Java, нативный UI Telegram:
    ├── HundredGramSettingsActivity.java  BaseNekoSettingsActivity, страницы MAIN/GHOST/PROTECTION/SOBER/SNIPPETS/ICEBOX
    ├── HgAlerts.java                     диалоги PIN / сниппетов (AlertDialog + EditTextBoldCursor)
    ├── SoberQuizAlert.java               «Трезвый режим»: блокировка + проверка
    └── IconSwitcher.kt                   делегат к LauncherIconController
```

UI пишется на Java поверх компонентов Telegram (`UniversalRecyclerView`, `UItem`, `TextCheckCell`,
`BulletinFactory`, `DialogsActivity` как выбор чата), чтобы экраны выглядели и вели себя как остальные
настройки и следовали текущей теме. Строки — `res/values*/strings_hundredgram.xml` (ключи `Hg*`).

### Карта хуков (всё помечено `// 100gram`)

| Класс апстрима | Место | Однострочный хук |
|---|---|---|
| `ApplicationLoader` | `onCreate()` после проверки widget-процесса | `HundredGramHooks.init(this);` |
| `MessagesController` | `sendTyping(..., String emojicon, ...)` | `if (HundredGramHooks.shouldBlockTyping(dialogId)) return false;` |
| `MessagesController` | `completeReadTask(ReadTask)` | `if (HundredGramHooks.shouldBlockReadReceipt(currentAccount, task.dialogId, task.maxId)) return;` |
| `MessagesController` | `updateTimerProc()` — условие онлайна | `&& !HundredGramHooks.isOnlineBlocked()` |
| `MessagesController` | `markMessageContentAsRead`, `markMentionMessageAsRead`, `markMessageAsRead2` | `if (HundredGramHooks.shouldBlockContentRead(dialogId)) return;` (отметка «прослушано/просмотрено»; локально помечается) |
| `StoriesController` | `markStoryAsRead(...)`, `StoriesList.markAsRead(...)` (`incrementStoryViews`) | `if (!HundredGramHooks.shouldBlockStoryRead(dialogId)) sendRequest(...)` |
| `NotificationsController` | `getNotifyOverride`, `processNewMessages`, `processLoadedUnreadMessages`, `getTotalAllUnreadCount` | `HundredGramHooks.shouldMuteDialog(account, dialogId)` — скрытые (Duress) и замороженные чаты не уведомляют и не входят в бейдж |
| `SendMessagesHelper` | `sendMessage(SendMessageParams)` | `if (HundredGramHooks.shouldBlockSend(currentAccount, p.peer, p.message)) return;` |
| `SendMessagesHelper` | `sendMessage(ArrayList<MessageObject>, peer, …)` (пересылка) | `if (HundredGramHooks.shouldBlockForward(peer)) return 0;` |
| `MessagesController` | `processUpdateArray`: перед применением удалений | `deletedMessages = HundredGramHooks.interceptDeletedMessages(currentAccount, deletedMessages);` (Anti-Recall) |
| `MessagesController` | `processUpdateArray`: `TL_updateEditMessage`/`TL_updateEditChannelMessage` | `HundredGramHooks.onMessageEdited(...)` — старый текст читается из БД Telegram до записи нового |
| `ChatMessageCell` | `measureTime` | `HundredGramHooks.recalledMark(...)` — «удалено» перед временем |
| `MessagesStorage` | `overwriteChannel`, `clearLocalDatabase`: `DELETE FROM messages_v2` | `+ HundredGramHooks.keepRecalledSql(currentAccount, did)` — сохранённые Anti-Recall сообщения переживают сброс чата |
| `MessageFilterHelper` (Nekogram) | `shouldBlockMessage` | `HundredGramHooks.isFilteredText(out, text)` — фильтры сообщений сворачивают совпадения, как у заблокированных |
| `MessageObject`, `FileLoader` | `isSecretMedia`, `needDrawBluredPreview`, `isVoiceOnce`/`isRoundOnce`, `getPathToMessage` (только обычные чаты) | `HundredGramHooks.keepViewOnce()` — одноразовые медиа как обычные |
| `ChatActivity` | меню сообщения + `processSelectedOption` | `OPTION_HG_EDIT_HISTORY` → `EditHistoryAlert.show(...)` |
| `ChatActivityEnterView` | `sendMessageInternal` → `send` до очистки поля | `if (HundredGramHooks.shouldBlockComposerSend(dialog_id, text)) return;` — текст не теряется |
| `VoIPHelper` | `startCall(User, …, confirmed)` | `if (user != null && HundredGramHooks.shouldBlockCall(user.id)) return;` |
| `ChatActivityEnterView` | `TextWatcher.afterTextChanged` | `if (HundredGramHooks.onComposerTextChanged(editable)) return;` |
| `DialogsAdapter` | сборка списка диалогов | `array = HundredGramHooks.filterDialogs(array, currentAccount, d -> d.id);` |
| `SettingsActivity` | список + `onClick` | пункт «100gram» (id 51) → `presentSettingFragment(new HundredGramSettingsActivity())` |
| `NekoSettingsActivity` | список + `onItemClick` | строка «Настройки 100gram» → `presentFragment(new HundredGramSettingsActivity())` |
| `LauncherIconController` | `enum LauncherIcon`, `setIcon` | только 4 рюмки 100gram; старые Telegram-алиасы отключаются |

Запланированные хуки (Спринты 2–3): `MessagesController.processUpdates` (`TL_updateDeleteMessages`,
`TL_updateDeleteChannelMessages`, `TL_updateEditMessage`) → `AntiRecall`; `ChatMessageCell` → бейдж «удалено/изменено»;
`ChatActivityEnterView` send-button long-press → `QuickShot`; `ConnectionsManager.setProxySettings` → прокси per-account;
`ChatActivity` / `DialogsActivity` меню → «Заморозить», «Ghost-исключение», «Секретный чат».

---

## 3. Схема локальной БД (`hundredgram.db`, v1)

| Таблица | Колонки | DAO |
|---|---|---|
| `deleted_messages` | id PK, account, dialog_id, message_id, sender_id, date, deleted_at, **text BLOB (AES-GCM)**, media_type; UNIQUE(account,dialog_id,message_id) | `DeletedMessageDao` insert / isDeleted / forDialog / purgeOlderThan |
| `message_edits` | id PK, account, dialog_id, message_id, edit_date, **old_text BLOB**, **new_text BLOB** | `MessageEditDao` insert / history / editCount |
| `sober_rules` | dialog_id PK, start_minute, end_minute, days_mask (Пн=bit0), enabled | `SoberRuleDao` upsert / get / all / delete |
| `icebox` | (account, dialog_id) PK, frozen_at, unfreeze_at, note | `IceboxDao` freeze / unfreeze / all / deleteExpired |
| `toast_snippets` | id PK, shortcut UNIQUE, template, is_markdown, use_count, updated_at | `SnippetDao` all / upsert / delete / bumpUse (+ seed `/ш`, `/тост`, `/адрес`, `/ок`) |
| `account_proxy` | account PK, type, host, port, username, **password BLOB**, **secret BLOB** | `AccountProxyDao` bind / get / unbind |
| `duress_hidden` | (account, dialog_id) PK | `DuressHiddenDao` all / add / remove |

Почему не Room: в `TMessagesProj` нет KSP/kapt, а добавление annotation processor к модулю на ~2 млн строк
замедляет сборку и усложняет merge. DAO написаны вручную; переход на Room/SQLCipher — изолированный рефакторинг пакета `db`.

---

## 4. Иконка

`res/drawable/ic_launcher_foreground.xml` — гранёная стопка (5 граней, тяжёлое дно, ледяная жидкость с мениском,
блик + искра, этикетка «100g»). `ic_launcher_background.xml` — диагональный градиент `#0E1A24 → #000000`.
`ic_launcher_monochrome.xml` — контур для тематических иконок Android 13+.
Варианты через существующие `<activity-alias>` апстрима (без новых launcher-entry):

| Вариант | alias | mipmap |
|---|---|---|
| 100g Classic | `org.telegram.messenger.DefaultIcon` | `ic_launcher` |
| Crystal Frost | `org.telegram.messenger.AquaIcon` | `icon_4_launcher` |
| Black Label | `org.telegram.messenger.PremiumIcon` | `icon_3_launcher` |
| Silver Shot | `org.telegram.messenger.TurboIcon` | `icon_5_launcher` |

Переключение — нативный `AppIconsSelectorCell` (Оформление → Иконка, и экран 100gram) →
`LauncherIconController.setIcon()`: сначала включается цель, затем отключаются остальные, включая
Telegram-алиасы `NoxIcon … MaterialIcon`, которые остались в манифесте апстрима. `IconSwitcher.apply(id)` — тонкий делегат.

---

## 5. Roadmap

| Спринт | Содержание | Статус |
|---|---|---|
| **1. Чистая сборка** | форк, ребрендинг, accountType, ARM-only, CI + релиз APK, иконки, отключение апдейтера/аналитики Nekogram | ✅ в v1.0.0 |
| **2. Приватность и защита** | Ghost Mode (онлайн/typing/read/stories, whitelist, read-on-reply) ✅; App Lock + биометрия ✅; Duress PIN (скрытие чатов) ✅; Streamer/FLAG_SECURE ✅; Anti-Recall: хук `processUpdateArray` (фильтр своих/ботов, остальное удаляется через `TelegramBridge.recallMessages`) + пометка в `ChatMessageCell` + журнал + история правок ✅; маскировка номера/имён в Streamer Mode ⏳ | частично |
| **3. Уникальные фичи** | Трезвый режим (расписание, звонки, квиз) ✅; Тост ✅; Заморозка + авто-возврат ✅; Шот: движок ✅, long-press на «Отправить» ⏳; контекстные меню вместо `..команд` ⏳ | частично |
| **4. UI и релиз** | темы как встроенные (`Theme.java`) вместо `.attheme` ⏳; Material You / шрифты (из Nekogram) ⏳; прокси на аккаунт ⏳; хуки-скрипты (exteraGram-style plugin API поверх `HundredGramHooks`) ⏳; Decoy-профиль (отдельный аккаунт) ⏳; F-Droid-совместимая сборка без GMS (Forkgram) ⏳ | план |

### Правила merge с апстримом
```bash
git remote add upstream https://github.com/Nekogram/Nekogram.git
git fetch upstream && git merge upstream/main   # конфликты только в строках с // 100gram
grep -rn "// 100gram" TMessagesProj/src/main/java | wc -l   # контроль числа врезок
```

## Signature check (colorado)

Nekogram's native library (`TMessagesProj/jni/colorado`) verifies the APK on start-up and kills the
process (`SIGKILL`, no Java stack trace) unless the APK path contains the package name and the v2
signing certificate matches `CERT_SIZE`/`CERT_HASH` in `colorado.h`. 100gram sets these to
`org.hundredgram.android` and the 100gram release certificate (SHA-256 `83:47:CF:27:…:45:57:53`).
If you sign with another key, recompute both values (size and CRC32 of the DER certificate from
the APK Signature Scheme v2 block) or the app will close immediately after launch.
