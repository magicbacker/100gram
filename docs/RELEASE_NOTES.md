## 100gram — сборка из исходников Nekogram

Автор: **Tool Exe** · лицензия GPL v2 · основано на Nekogram / Telegram for Android.

**Файлы**
* `100gram-*-arm64-v8a.apk` — для большинства современных телефонов
* `100gram-*-armeabi-v7a.apk` — для старых 32-битных устройств
* `100gram-*-universal.apk` — обе архитектуры в одном файле
* `CrystalFrost.attheme`, `BlackLabel.attheme` — откройте файл в 100gram, чтобы применить тему
* `SHA256SUMS.txt` — контрольные суммы

**Что внутри**: ребрендинг, 100gram Preferences, Ghost Mode, Трезвый режим, Тост-сниппеты, Заморозка,
блокировка приложения + ложный PIN, Streamer Mode, новые иконки (Material You monochrome).
Пуш-уведомления через FCM требуют своего `google-services.json`; без него сообщения приходят, пока приложение активно.
