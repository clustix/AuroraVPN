<p align="center">
  <img src="docs/assets/banner.png" alt="Aurora VPN" width="100%">
</p>

<h1 align="center">Aurora VPN</h1>

<p align="center">
  <img alt="Version" src="https://img.shields.io/badge/version-1.0-2EA043">
  <img alt="Android" src="https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white">
  <img alt="sing-box" src="https://img.shields.io/badge/sing--box-1.12.0-00A8E8">
</p>

Нативный VPN-клиент для Android на Kotlin и Jetpack Compose с ядром sing-box, настраиваемым интерфейсом и интерактивным маскотом Авророй.

## Возможности

- Импорт профилей и подписок по ссылке, QR-коду и из файла, автоматическое обновление.
- Smart Connect, Split Tunneling, автоматическое подключение и отключение VPN для выбранных приложений.
- Карта серверов, проверка задержки, статистика трафика и времени подключений.
- Material 3 и Modern UI, светлая, тёмная и OLED-темы, цветовые акценты.
- Анимированная Аврора, 6 костюмов, достижения, ежедневные задания и уровни дружбы.
- 12 иконок приложения, виджеты и плитка быстрых настроек.
- Резервное копирование настроек и прогресса, проверка обновлений через GitHub.
- Локальное хранение данных без телеметрии.

## Поддерживаемые протоколы

VLESS, VMess, Trojan, Shadowsocks, Hysteria, Hysteria 2, TUIC, AnyTLS, WireGuard, SOCKS и HTTP(S). Поддерживается импорт совместимых JSON-профилей и подписок.

## Установка и сборка

Требования: **Android 8+**, **arm64-v8a**.

Скачайте APK из [Releases](https://github.com/clustix/AuroraVPN/releases).

Сборка из исходников (JDK 17 и Android SDK 35):

```bash
./gradlew :app:assembleDebug
```

## Автор и лицензии

Разработчик: **[clustix](https://github.com/clustix)**. VPN-ядро [sing-box](https://github.com/SagerNet/sing-box) распространяется под GPL-3.0-or-later.
