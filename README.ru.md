# Pulse Player

[English](README.md) | **Русский**

**Pulse Player** — автономный музыкальный плеер для **Android** и **Windows (PC)** с универсальной поддержкой **Dynamic Island / Live Capsule** на всех современных Android-оболочках, встроенным поиском и загрузкой треков (Spotify, SoundCloud, YouTube Music), поддержкой **5 языков** (английский по умолчанию) и двусторонней **Wi-Fi синхронизацией аккаунта** между ПК и телефоном.

---

## Основные возможности

### Android (`/android`)
- **Универсальная поддержка Dynamic Island / Live Capsule**:
  - **ColorOS / OxygenOS / Realme UI** (Live Alerts / Fluid Cloud)
  - **Xiaomi HyperOS** (HyperIsland / Dynamic Notch)
  - **Samsung One UI 7+** (Now Bar)
  - **vivo / iQOO OriginOS** (Atomic Island)
  - **Honor MagicOS** (Magic Capsule)
  - **Android 16+** (Live Updates / `POST_PROMOTED_NOTIFICATIONS`) и сторонние приложения вроде *dynamicSpot*
  - Реализовано на базе `AndroidX Media3` (`MediaSessionService`, выделенная монохромная векторная иконка `ic_pulse_notification`, `MediaButtonReceiver` и обложка в `MediaMetadata`).
- **Автономная загрузка прямо на телефоне** (`youtubedl-android` + `ffmpeg`):
  - **Поиск по названию**: введи название трека — плеер покажет **5 вариантов** с обложкой, исполнителем и длительностью.
  - **Spotify**: загрузка без API-ключей (получение метаданных и HD-обложки).
  - **SoundCloud и YouTube Music**: прямая загрузка аудио в `M4A` с обложкой.
  - **Кнопка «Поделиться»**: отправляй ссылки напрямую из Spotify / SoundCloud / YouTube Music в Pulse Player.
- **5 языков интерфейса**: **English** (по умолчанию), **Русский**, **Español**, **Deutsch**, **Français** — мгновенное переключение в настройках.
- **Интерфейс на Jetpack Compose**: тёмная AMOLED-тема, отдельные вкладки **Музыка** и **Загрузки**, динамические цвета из обложки (`Palette`), полноэкранный плеер с размытым фоном и автообновление `yt-dlp`.

### Windows PC (`/pc`)
- **Нативное безрамочное окно (Electron)** с фиксированным размером `1180×760`, векторными SVG-иконками и поддержкой медиа-клавиш Windows (`MediaSession` / SMTC).
- **Поиск треков по названию (5 вариантов с длительностью)** и загрузка из Spotify / SoundCloud / YouTube Music (`yt-dlp` + `ffmpeg`).
- **5 языков интерфейса** (English по умолчанию, Русский, Español, Deutsch, Français).
- **Локальный сервер двусторонней синхронизации по Wi-Fi**:
  - Локальные аккаунты (регистрация, вход, переключение аккаунтов, смена пароля, сохранение сессии).
  - Безлимитная двусторонняя синхронизация треков, обложек и «Избранного» между ПК и телефоном.

---

## Быстрый старт

### Android
1. Скачай готовый `PulsePlayer-v1.2.0-arm64.apk` со страницы **[Releases](https://github.com/ZHeniiok/pulse-player/releases)** (или собери вручную: `cd android && ./gradlew assembleDebug`).
2. Установи APK на телефон и **разреши уведомления** при первом запуске (нужно для Dynamic Island / Live Capsule).

### Windows PC
Требуется [Node.js 20+](https://nodejs.org/).

```bash
cd pc
npm install
```

Скачай `yt-dlp.exe` из [официальных релизов yt-dlp](https://github.com/yt-dlp/yt-dlp/releases/latest) в папку `pc/bin/yt-dlp.exe` и запусти:

```bash
npm start
```

### Синхронизация ПК ↔ Телефон
1. Создай аккаунт в **Pulse Player PC** и открой вкладку **Синхронизация**, чтобы увидеть локальный Wi-Fi адрес ПК (например, `http://192.168.1.x:8787`).
2. На телефоне открой **Pulse Player → Настройки → Аккаунт и синхронизация с ПК**, введи адрес ПК, логин и пароль и нажми **Войти**.

---

## Стек технологий
- **Android**: Kotlin, Jetpack Compose, Material 3, AndroidX Media3 (ExoPlayer + MediaSession), Palette, Coil, OkHttp, `youtubedl-android`.
- **PC**: Electron, Node.js, Express, Multer, `yt-dlp`, `ffmpeg-static`.

## Лицензия
[MIT](LICENSE)
