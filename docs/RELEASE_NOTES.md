## 🥃 100gram v1.0.0

Первый релиз **100gram** — Android-клиента Telegram на базе [Nekogram](https://github.com/Nekogram/Nekogram) (Nekogram 13.2.2 / Telegram 7303).

**Автор: Tool Exe** · лицензия GPL v2 · основано на Nekogram и Telegram for Android ([NOTICE](https://github.com/magicbacker/100gram/blob/main/NOTICE.md)).

### ✨ Что нового
- **Ребрендинг**: приложение `org.hundredgram.android`, отдельный раздел **100gram Preferences** в настройках.
- **👻 Ghost Mode**: не отправлять «печатает…», отметки о прочтении и статус «в сети», скрытый просмотр историй.
- **🛡 Anti-Recall**: удалённые собеседником сообщения сохраняются локально (зашифрованы AES-GCM через Android Keystore).
- **🔒 App Lock + Duress PIN**: PIN-блокировка приложения; ложный PIN открывает «чистый» профиль и скрывает выбранные чаты.
- **🎥 Streamer Mode**: скрывает номера, имена и превью уведомлений при показе экрана.
- **🍸 Sober Lock**: в выбранные часы перед отправкой сообщения нужно решить мини-тест.
- **⚡ Quick Shot**: отправка медиа одним касанием без лишних диалогов.
- **🥂 Toast-сниппеты**: быстрые шаблоны сообщений по локальным командам.
- **🧊 Icebox**: «заморозка» чатов — скрыты из списка и без уведомлений до разморозки.
- **Иконки-рюмки**: Classic, Frost, Black Label, Silver (с монохромной иконкой Material You).
- Аналитика выключена по умолчанию, апдейтер Nekogram отключён.

### 🎨 Темы
| Файл | Описание |
|---|---|
| `CrystalFrost.attheme` | светлая ледяная тема, голубые акценты |
| `BlackLabel.attheme` | AMOLED-чёрная тема с серебристыми акцентами |

Как применить: скачайте файл → откройте его в 100gram (или отправьте себе в «Избранное» и нажмите) → **Применить**.

### 📦 APK
APK собираются автоматически (GitHub Actions) и прикрепляются к релизу:
- `100gram-*-arm64-v8a.apk` — большинство современных телефонов
- `100gram-*-armeabi-v7a.apk` — старые 32-битные устройства
- `100gram-*-universal.apk` — обе архитектуры
- `SHA256SUMS.txt` — контрольные суммы всех файлов

Официальные APK подписаны ключом 100gram. SHA-256 сертификата подписи:
```
83:47:CF:27:A6:7C:15:48:B2:F4:39:F6:B1:22:1B:CE:8A:83:52:4B:53:34:5B:67:1D:7B:76:1B:F2:45:57:53
```
Проверка: `apksigner verify --print-certs <файл>.apk`

> 100gram устанавливается рядом с Telegram и Nekogram (отдельный пакет). Push-уведомления через FCM требуют собственного `google-services.json`; без него сообщения приходят, пока приложение активно.

### 📚 Документация
- [README](https://github.com/magicbacker/100gram/blob/main/README.md) — сборка и настройка
- [ARCHITECTURE](https://github.com/magicbacker/100gram/blob/main/docs/ARCHITECTURE.md) — устройство модуля `org.hundredgram`
