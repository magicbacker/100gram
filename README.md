<p align="center"><img src="docs/icons-preview.png" width="640" alt="100gram icons"/></p>

# 🥃 100gram

**100gram** — неофициальный open-source клиент Telegram для Android, форк [Nekogram](https://github.com/Nekogram/Nekogram).
Автор: **Tool Exe**.

> 100gram не связан с Telegram FZ-LLC и Nekogram. Используется официальный Telegram API
> (свои `api_id`/`api_hash`), в соответствии с [Telegram API Terms of Service](https://core.telegram.org/api/terms).

## Возможности

| Блок | Что есть |
|---|---|
| База Nekogram | менеджер прокси (MTProto / SOCKS5 / HTTP, локальные туннели `127.0.0.1`), ускорение загрузок, переводчик, мультиаккаунт |
| 👻 Ghost Mode | без «в сети», «печатает…», отчётов о прочтении и просмотре историй; белый список; «прочитать при ответе» |
| 🛡 Защита | PIN / биометрия, **Duress PIN** (скрывает отмеченные чаты), Streamer Mode / `FLAG_SECURE`, локальное AES-GCM шифрование БД (Android Keystore) |
| 🥃 Трезвый режим | блокировка отправки и звонков вручную или по расписанию (23:00–07:00), досрочно — только после 3 задач |
| 🥂 Тост | сниппеты в поле ввода: `/ш␣` → шаблон, плейсхолдеры `{date}`, `{time}` |
| ❄️ Заморозка | локальная полка для чатов с автоматическим возвратом по таймеру, без запросов к серверу |
| ⚡ Шот | движок отложенного «удалить у всех» готов, кнопка в чате — в разработке |
| 🕵️ Anti-Recall | удалённые собеседником сообщения остаются в чате с пометкой «удалено», журнал удалённых с сохранёнными фото и файлами, срок хранения, история правок в меню сообщения, одноразовые медиа не исчезают |
| 🚫 Фильтры | сообщения со словами или /регулярками/ из списка сворачиваются под спойлер; скрытие сообщений заблокированных |
| 💾 Резервная копия | экспорт и импорт настроек 100gram и сниппетов в JSON (без PIN-кодов и скрытых чатов) |
| 🔄 Обновления | проверка релизов на GitHub, APK под процессор устройства |
| 🎨 Вид | адаптивные иконки (4 варианта + monochrome для Material You) — выбираются в нативном пикере Telegram, темы *Crystal Frost* и *Black Label* (`themes/*.attheme`) |

### Локальные команды (вводятся в любом чате, никуда не отправляются)

| Команда | Действие |
|---|---|
| `..ice 2h` | заморозить чат на 2 часа (`s/m/h/d`) |
| `..sober` | добавить/убрать чат из Трезвого режима |
| `..ghost` | добавить/убрать чат из белого списка Ghost Mode |
| `..secret` | скрывать/показывать чат при вводе ложного PIN |

Настройки: **Настройки → 100gram** (отдельный пункт в главном списке настроек Telegram, рядом с «Расширенными настройками»).
Экраны собраны из нативных компонентов Telegram (как у Nekogram / exteraGram), строки переведены (EN + RU).

## Сборка

* CI: `.github/workflows/build.yml` → *Actions → 100gram Build & Release → Run workflow*.
  Нужные secrets: `API_ID`, `API_HASH` (обязательно), `KEYSTORE_JKS` (base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, опционально `GOOGLE_SERVICES_JSON` (base64, для FCM-пушей).
* Локально (Linux / WSL2): `API_ID=… API_HASH=… ./Tools/100gram/build-local.sh`

Подробности архитектуры, карта хуков, схема БД и roadmap — [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Лицензия и атрибуция

GNU GPL v2 (см. [LICENSE](LICENSE)), как и у исходных проектов.
Основано на [Nekogram](https://github.com/Nekogram/Nekogram) © Nekogram contributors и
[Telegram for Android](https://github.com/TelegramMessenger/Telegram-Android) © Telegram FZ-LLC.
Идеи фич: NullcoreGram, Novagram, exteraGram, Cherrygram, Forkgram — см. [NOTICE.md](NOTICE.md).

**100gram © 2026 Tool Exe.**
