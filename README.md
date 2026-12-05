<p align="center">
  <img src="docs/assets/banner.png" alt="Aurora VPN" width="100%">
</p>

<p align="center">
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B%20%C2%B7%20API%2026-3DDC84?logo=android&amp;logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?logo=kotlin&amp;logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Compose-BOM%202025.04.01-4285F4?logo=jetpackcompose&amp;logoColor=white">
  <img alt="sing-box" src="https://img.shields.io/badge/sing--box-1.12.0-00A8E8">
  <img alt="arm64-v8a" src="https://img.shields.io/badge/ABI-arm64--v8a-8957E5">
  <img alt="Version" src="https://img.shields.io/badge/version-0.9.10-2EA043">
  <img alt="Tests" src="https://img.shields.io/badge/tests-89%20passed-2EA043">
  <img alt="Build" src="https://img.shields.io/badge/build-BUILD%20SUCCESSFUL-2EA043">
  <img alt="Telemetry" src="https://img.shields.io/badge/telemetry-none-0B7285">
  <img alt="sing-box license" src="https://img.shields.io/badge/sing--box%20license-GPL--3.0--or--later-orange">
</p>

<h1 align="center">Aurora VPN</h1>

<p align="center">
  Нативный Android-клиент для защищённого туннеля на Kotlin и Jetpack Compose.<br>
  Пересобранный sing-box 1.12.0, локальная расшифровка Happ, Material 3 и маскот Аврора.
</p>

---

**Aurora VPN** — Android-приложение с собственной оболочкой и локальной обработкой данных. Версия **0.9.10**, минимальная система **Android 8 (API 26)**, базовая ABI — **arm64-v8a**. Автор — **clustix**.

| Параметр | Значение |
|---|---|
| Пакет | `dev.clustix.aurora` |
| Версия | `0.9.10` (`versionCode 19`) |
| Android | 8+ / API 26, target SDK 35 |
| Язык | Kotlin 2.1.20 |
| UI | Jetpack Compose, Material 3 |
| VPN-ядро | sing-box 1.12.0 + REALITY-патч |
| Нативный мост | Rust JNI, hpwnr |
| ABI | arm64-v8a |
| Телеметрия | отсутствует |

## Содержание

- [Возможности](#возможности)
- [Аврора и оформление](#аврора-и-оформление)
- [Архитектура](#архитектура)
- [Структура проекта](#структура-проекта)
- [Протоколы](#протоколы)
- [Сборка](#сборка)
- [Проверки](#проверки)
- [Безопасность и приватность](#безопасность-и-приватность)
- [Ограничения](#ограничения)
- [Документация](#документация)
- [Источники и лицензии](#источники-и-лицензии)

## Возможности

| Направление | Реализация |
|---|---|
| **Туннель** | Foreground `VpnService`, TUN, `protect(fd)` для сокетов ядра, IPv4 и IPv6, локальные DNS и маршруты |
| **Ядро** | Пересобранный sing-box 1.12.0 с исправлением совместимости REALITY; патч в `native/patches/reality-hybrid.patch` |
| **Протоколы** | VLESS / Reality / Vision, VMess, Trojan, Shadowsocks / SS2022, Hysteria 1/2, TUIC v5, AnyTLS, WireGuard, SOCKS, HTTP(S) |
| **Импорт** | Ссылка, буфер обмена, QR-код, текстовый файл UTF-8 до 8 МБ, JSON, `.conf`, списки URI |
| **Подписки** | HTTPS, Happ, Base64-список URI, сворачиваемые группы, `profile-title`, ручное и фоновое обновление |
| **HWID** | Собственный стабильный псевдоним Android ID для разрешённых прямых HTTPS-подписок; привязка к origin, без обхода лимитов |
| **Квоты** | `subscription-userinfo`: расход, лимит, остаток, срок действия и число дней; отсутствие данных не выдаётся за безлимит |
| **Happ** | Локальная расшифровка ссылки и тела ответа через hpwnr; без стороннего сервиса расшифровки |
| **Сеть** | Smart Connect по TCP-задержке с бюджетом 12 секунд, Split Tunneling, VPN-ярлыки приложений |
| **Интерфейс** | Material 3 и Modern UI, 12 акцентов + системный, светлая/тёмная/OLED-тема, локальный фон Modern UI |
| **Аврора** | 36 достижений, 4 ежедневных задания, серии, дружба, 3 костюма, анимация глаз и реакции на состояние VPN |
| **Статистика** | Получено/отправлено, время, сеансы, лучший сеанс, последние 30 дней, график за 7 дней |
| **Виджеты** | Три домашних виджета 2×2, 4×2 и 4×4; плитка быстрых настроек; 5 вариантов иконки |
| **Данные** | Приватный DataStore, экспорт и импорт настроек и прогресса в JSON, без облака |
| **Обновления** | Ручная проверка GitHub Releases и переход на страницу релиза; адрес репозитория пуст по умолчанию |

### Импорт и подписки

Поток импорта: **ссылка → локальная расшифровка → проверка HTTPS → загрузка → проверка Encrypt-Tag → расшифровка тела → парсер → DataStore → выбор сервера**.

- Поддерживаются обычные HTTPS-подписки, разрешённые экспорты провайдера и JSON-массивы ссылок.
- Ошибка показывает конкретный этап: ссылка, загрузка, расшифровка тела или парсинг.
- HTTPS-редиректы поддерживаются; допустимые серверы из смешанных списков сохраняются.
- Для прямых HTTPS-подписок автоматически передаётся `x-hwid`; необязательные `x-device-os`, `x-ver-os` и `x-device-model` отправляются только с корректными значениями.
- Идентификатор ограничен origin и не передаётся другому домену при редиректе.
- Зашифрованные ссылки и ссылки с чужой привязкой HWID не получают автоматическую регистрацию.
- Локальные профили не запрашиваются по сети при автообновлении.
- Фоновое обновление: WorkManager, интервал 1/3/6/12/24/48 часов, сетевое ограничение и повторные попытки.

### Туннель

Поток подключения: **системное разрешение VpnService → foreground notification → libbox → callback `openTun` → `VpnService.Builder.establish` → запуск ядра → статус Connected → счётчики и измерение задержки**.

- Само приложение исключено из TUN для загрузки подписок и доступа к локальному API.
- Сетевые сокеты ядра дополнительно защищаются `protect(fd)`.
- Локальный Clash API слушает случайный свободный порт на `127.0.0.1` и защищён случайным Bearer secret на каждый сеанс.
- Задержка измеряется HTTPS URL-test через outbound proxy каждые 15 секунд; это не ICMP ping.
- Скорости считаются по разнице счётчиков `/connections` и реальному монотонному интервалу.
- Always-on, восстановление туннеля после перезапуска, системный kill switch и бесшовный reconnect не реализованы.

### Аврора и оформление

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/mascot_awake.webp" width="170" alt="Аврора, классический костюм">
  <img src="app/src/main/res/drawable-nodpi/mascot_starlight.webp" width="170" alt="Аврора, костюм Звёздный дозор">
  <img src="app/src/main/res/drawable-nodpi/mascot_cozy.webp" width="170" alt="Аврора, костюм Уютное утро">
</p>

<p align="center">
  <sub>Классика · Звёздный дозор · Уютное утро. Иллюстрации — ресурсы приложения, не скриншоты интерфейса.</sub>
</p>

- 12 акцентов и системный Material You на Android 12+.
- Светлая, тёмная и OLED-тема; Modern UI с локальным фоном через Android OpenDocument.
- 36 достижений, включая 3 секретных; прежние идентификаторы сохранены.
- Четыре ежедневных задания дают XP после получения награды.
- Серии 3/7/14/30/60 дней начисляются автоматически.
- Дружба растёт за подключения, время и приветствия.
- Два костюма открываются за достижения и применяются во всех разделах и диалогах.
- Пять бодрствующих поз имеют отдельные кадры открытых и закрытых глаз.
- Моргание каждые 2,6–5,8 секунды, закрытие глаз на 105–155 мс, иногда двойное моргание, реакция на касание.
- Спящая поза не открывает глаза; постоянные покачивания и наклон удалены.
- Реплики зависят от времени суток, подключения, ошибки и задержки от 200 мс.

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/icon_starlight.webp" width="88" alt="Иконка Starlight">
  <img src="app/src/main/res/drawable-nodpi/icon_cozy.webp" width="88" alt="Иконка Cozy">
  <img src="app/src/main/res/drawable-nodpi/icon_guide.webp" width="88" alt="Иконка Guide">
  <img src="app/src/main/res/drawable-nodpi/icon_detective.webp" width="88" alt="Иконка Detective">
  <img src="app/src/main/res/drawable-nodpi/aurora_avatar.webp" width="88" alt="Портрет Авроры">
</p>

### Виджеты и быстрые действия

- **2×2** — маскот, статус и краткая статистика.
- **4×2** — статус VPN и основные действия.
- **4×4** — статистика и прогресс.
- Касание виджета открывает приложение.
- Плитка Aurora VPN добавляется через редактор быстрых настроек Android.
- Автоподключение реализовано через закрепляемые ярлыки выбранных приложений: сначала VPN, затем запуск приложения.
- Обычные запуски приложений не отслеживаются; Accessibility и Usage Access не требуются.

## Архитектура

| Слой | Основные файлы | Ответственность |
|---|---|---|
| Интерфейс | `ui/AuroraScreen.kt`, `ui/ModernHome.kt`, `ui/UsageScreen.kt`, `ui/Mascot.kt`, `ui/MainViewModel.kt` | Compose MD3, навигация, акценты, маскот, серверы, статистика, достижения, журнал |
| Данные | `data/Repository.kt`, `data/Models.kt` | Retrofit/OkHttp, DataStore, атомарное обновление подписок |
| Импорт | `crypto/HappDecryptor.kt`, `data/SubscriptionParser.kt`, `data/ProxyUri.kt` | HTTPS, Happ, Base64, URI, JSON, WireGuard |
| Регистрация | `data/DeviceRegistration.kt`, `data/SubscriptionQuota.kt`, `data/SubscriptionHttpError.kt` | HWID, метаданные устройства, квоты, диагностика HTTP |
| Криптография | `native/happ/src/lib.rs` | JNI к зафиксированной версии hpwnr |
| Туннель | `vpn/AuroraVpnService.kt`, `vpn/LibboxEngine.kt` | Foreground VpnService, TUN, libbox, `protect(fd)`, жизненный цикл |
| Конфигурация | `vpn/CoreConfig.kt` | Локальные TUN/DNS/маршруты и outbound / WireGuard endpoint |
| Метрики | `vpn/CoreStats.kt`, `vpn/TunnelRuntime.kt`, `vpn/ServerLatency.kt` | Скорости, счётчики, задержка и состояние |
| Фон | `data/SubscriptionWorker.kt`, `AuroraApp.kt`, `AuroraWidgets.kt` | WorkManager, виджеты, фоновые обновления |
| Резервные копии | `data/Backup.kt` | Экспорт и импорт настроек и прогресса JSON |

## Структура проекта

```text
AuroraVPN/
├── app/
│   ├── build.gradle.kts
│   ├── libs/
│   │   └── libbox.aar                  # пересобранный sing-box
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/dev/clustix/aurora/
│       │   │   ├── MainActivity.kt
│       │   │   ├── AuroraApp.kt
│       │   │   ├── AuroraWidgets.kt
│       │   │   ├── LauncherIcons.kt
│       │   │   ├── crypto/             # Happ JNI-обёртка
│       │   │   ├── data/               # подписки, парсеры, квоты, статистика
│       │   │   ├── ui/                 # Compose-экраны и темы
│       │   │   └── vpn/                # VpnService, libbox, метрики
│       │   ├── jniLibs/arm64-v8a/
│       │   │   └── libaurora_happ.so   # Rust-мост hpwnr
│       │   └── res/                    # drawable, layout, values, xml
│       └── test/java/dev/clustix/aurora/   # 19 файлов unit-тестов
├── native/
│   ├── happ/                           # Rust JNI, hpwnr
│   └── patches/                        # REALITY hybrid patch и тест
├── scripts/
│   ├── build-native.sh
│   ├── test-happ-jni.sh
│   └── test-dns-startup.py
├── signing/                            # тестовый debug-ключ
├── docs/assets/                        # баннер README
├── BUILD_STATUS.md
├── PROTOCOLS.md
├── ASSETS.md
└── README.md
```

Всего в приложении **42 Kotlin-файла** и **19 файлов тестов**.

## Протоколы

| Протокол / формат | Импорт | Возможности |
|---|---|---|
| VLESS | `vless://`, JSON | TLS, Reality, Vision, TCP, WS, gRPC, HTTP/2, HTTPUpgrade, QUIC |
| VMess | `vmess://` Base64 JSON, JSON | TCP, WS, gRPC, HTTP/2, HTTPUpgrade, QUIC |
| Trojan | `trojan://`, JSON | TLS, TCP, WS, gRPC, HTTP/2, HTTPUpgrade |
| Shadowsocks | `ss://` SIP002, legacy Base64, JSON | AEAD, SS2022, obfs-local/simple-obfs, v2ray-plugin |
| Hysteria 1 | `hysteria://`, `hy://`, JSON | UDP, auth_str, xplus, up/down Mbps, TLS, port hopping |
| Hysteria 2 | `hysteria2://`, `hy2://`, JSON | Salamander, TLS/SNI/ALPN, port hopping, up/down Mbps |
| TUIC v5 | `tuic://`, JSON | UUID/password, congestion control, UDP relay, 0-RTT |
| AnyTLS | `anytls://`, JSON | Пароль, TLS/SNI/ALPN |
| WireGuard | `.conf`, JSON | Endpoint API, один peer, IPv4/IPv6, PresharedKey, PersistentKeepalive |
| SOCKS | `socks://`, `socks5://`, `socks4://`, `socks4a://`, JSON | Аутентификация, IPv4/IPv6 |
| HTTP(S) proxy | `http://`, `https://`, JSON | Аутентификация, TLS для HTTPS |
| Xray JSON | объект / массив JSON | Совместимые outbounds через hpwnr |
| Happ | `happ://crypt…`, обёртки | Локальная расшифровка ссылки и тела ответа |
| Подписки | HTTPS, Happ, Base64 | Загрузка, хранение, фоновое обновление |

**Не поддерживаются:** XHTTP/SplitHTTP, mKCP, VLESS Encryption, gRPC multiMode, TCP HTTP-header, SSR, OpenVPN и IKEv2. Xray JSON — это совместимость формата, а не ядро Xray: в сборке работает sing-box 1.12.0. Полная матрица и ограничения — в [PROTOCOLS.md](PROTOCOLS.md).

### Happ

В Kotlin нет выдуманного AES-ключа для `crypt5`. Реальная криптография выполняется библиотекой [hpwnr](https://github.com/Omegaplexx/hpwnr), связанной с проектом [Happwner](https://github.com/Xposed-Modules-Repo/com.happwner).

- Зафиксированный commit: `e87e377bcb8a2980026d634463ddb148d5eedb1e`.
- Поддержка crypt/crypt2/crypt3/crypt4/crypt5 определяется этой версией.
- `resolve()` возвращает HTTPS URL; `decodeBody()` получает URL, сырые байты HTTP и Encrypt-Tag.
- Если заголовок присутствует, а upstream вернул исходные байты, JNI отклоняет ответ.
- Ошибки JNI превращаются в `IllegalArgumentException`, panic перехватывается.
- Ключи и алгоритмы не копируются в Kotlin.

## Сборка

В архив включены готовые `app/libs/libbox.aar` и `app/src/main/jniLibs/arm64-v8a/libaurora_happ.so`. Для обычной сборки приложения достаточно Android Studio или Gradle:

```bash
./gradlew :app:assembleDebug
```

Для воспроизводимой пересборки нативных компонентов нужны:

- JDK 17+
- Android SDK platform 35 / build-tools 35.0.0
- NDK `28.0.13004108`
- Go `1.24.3`
- Rust stable с поддержкой edition 2024 и let chains
- `cargo-ndk 3.5.4`

```bash
export ANDROID_HOME=/path/to/Android/Sdk
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.0.13004108"
cargo install cargo-ndk --version 3.5.4 --locked
./scripts/build-native.sh
./gradlew :app:assembleDebug
```

PowerShell: запустите native-скрипт в Linux/WSL с Linux SDK/NDK, затем используйте `gradlew.bat :app:assembleDebug` с Windows Android SDK.

Результаты нативной сборки:

- `app/libs/libbox.aar`
- `app/src/main/jniLibs/arm64-v8a/libaurora_happ.so`

Для другой ABI нужно одновременно изменить target gomobile и список targets cargo-ndk. Наличие Gradle wrapper само по себе не собирает ядра автоматически.

## Проверки

По отчёту [BUILD_STATUS.md](BUILD_STATUS.md):

| Проверка | Результат |
|---|---|
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| `:app:testDebugUnitTest` | 89 тестов, ошибок и падений нет |
| sing-box 1.12.0 `check` | 13 конфигураций приняты |
| REALITY hybrid keyshare | 2 теста прошли |
| Happ JNI | 4 интеграционные проверки |
| `apksigner verify` | APK Signature Scheme v2 |
| `zipalign -c -P 16 4` | успешно |
| Manifest | `dev.clustix.aurora`, 0.9.10 (19), API 26, arm64-v8a |
| Физическое устройство и реальный VPN-сервер | не проверено |

Повторение проверок:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
./scripts/test-happ-jni.sh
```

Тесты используют вымышленные адреса `example.org` и тестовые ключи. Проверка `check` подтверждает принятие конфигураций ядром, но не заменяет сетевую проверку с реальными реквизитами провайдера.

## Безопасность и приватность

- Ссылки и серверные реквизиты хранятся в приватном DataStore; резервное копирование Android отключено.
- Экспорт настроек и прогресса не включает подписки, ключи, идентификатор выбранного сервера и локальный URI изображения.
- Внешней телеметрии нет. Статистика хранится локально.
- Журнал содержит обезличенные события; исходные сообщения ядра не выводятся. Логи ограничены 150 записями в памяти.
- Локальный Clash API доступен только через loopback и защищён случайным Bearer secret.
- HTTPS-подписки не могут понизить транспорт до HTTP.
- Нет подмены HWID, обхода лимитов аккаунта и стороннего сервиса расшифровки.
- Внешние `vless://`, `vmess://`, `trojan://` и другие ссылки обрабатываются через стандартный Android intent; Accessibility и Usage Access не используются.
- При рутированном устройстве приватное хранилище не защищает от root.
- Debug-сборка подписана тестовым ключом из `signing/aurora-debug.keystore`; release-подпись отдельно не настроена.

## Ограничения

- Только Android и только `arm64-v8a`.
- iOS-порт не входит в текущий Gradle-проект. Для iOS потребуется отдельное приложение, Packet Tunnel Provider, порт ядра, замена VpnService и настройка Xcode.
- Always-on, автоматическое восстановление туннеля и системный kill switch не реализованы.
- Физическое устройство и реальный VPN-сервер не проверялись. Виджеты, смена иконок, плитка и маршрутизация Split Tunneling на устройстве не проверены.
- Проверка реального GitHub-релиза невозможна до задания репозитория.
- APK 0.9.10 собран отдельно; это debug-сборка с прежней тестовой подписью 0.2.0.
- XHTTP, mKCP и дополнительные параметры проверки ML-DSA-65 не поддержаны.

## Документация

| Документ | Содержание |
|---|---|
| [PROTOCOLS.md](PROTOCOLS.md) | Матрица протоколов, форматы импорта и ограничения |
| [BUILD_STATUS.md](BUILD_STATUS.md) | Результаты проверок, история версий и известные ограничения |
| [ASSETS.md](ASSETS.md) | Источники иллюстраций, промпты и описание кадров |
| [NATIVE_SHA256SUMS](NATIVE_SHA256SUMS) | SHA-256 нативных артефактов |

## Источники и лицензии

- [sing-box Android](https://sing-box.sagernet.org/clients/android/)
- [libbox v1.12.0](https://github.com/SagerNet/sing-box/tree/v1.12.0/experimental/libbox)
- [Android VPN](https://developer.android.com/develop/connectivity/vpn)
- [hpwnr](https://github.com/Omegaplexx/hpwnr)
- [Happwner](https://github.com/Xposed-Modules-Repo/com.happwner)
- [Remnawave HWID](https://docs.rw/features/hwid-device-limit/)

sing-box распространяется под **GPL-3.0-or-later**; текст приложен в [LICENSE-sing-box](LICENSE-sing-box). Авторство upstream и условия его распространения сохраняются. Права на изображение определяются исходным изображением пользователя.

---

<p align="center">
  <sub>Aurora VPN 0.9.10 · Android · Kotlin · Jetpack Compose · sing-box</sub>
</p>
