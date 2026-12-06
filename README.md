# Pulse Player

**Pulse Player** — автономний музичний плеєр для **Android** та **Windows (PC)** із універсальною підтримкою **Dynamic Island / Live Alerts / Now Bar / HyperIsland / Magic Capsule** на всіх сучасних Android-оболонках, вбудованим завантаженням треків за посиланнями або назвою та двосторонньою **Wi-Fi синхронізацією акаунта** між ПК і телефоном.

---

## Основні можливості

### Android (`/android`)
- **Універсальна підтримка Dynamic Island / Live Capsule**:
  - **ColorOS / OxygenOS / Realme UI** (Live Alerts / Fluid Cloud)
  - **Xiaomi HyperOS** (HyperIsland / Dynamic Notch)
  - **Samsung One UI 7+** (Now Bar)
  - **vivo / iQOO OriginOS** (Atomic Island)
  - **Honor MagicOS** (Magic Capsule)
  - **Android 16+** (Live Updates / `POST_PROMOTED_NOTIFICATIONS`) та сторонні додатки типу *dynamicSpot*
  - Реалізовано через `AndroidX Media3` (`MediaSessionService`, виділена монохромна векторна іконка сповіщень `ic_pulse_notification`, `MediaButtonReceiver` та передача обкладинки у `MediaMetadata`).
- **Автономне завантаження прямо на телефоні** (`youtubedl-android` + `ffmpeg`):
  - **Пошук за назвою**: введи назву треку — плеєр покаже **5 варіантів** з обкладинкою, виконавцем та тривалістю треку.
  - **Spotify**: завантаження без API-ключів (витягує метадані та HD-обкладинку, підтягує аудіо).
  - **SoundCloud та YouTube Music**: пряме завантаження аудіо в `M4A` з обкладинкою.
  - **Поділитися (Share Sheet)**: можна надіслати посилання прямо зі Spotify / SoundCloud / YouTube Music у Pulse Player.
- **Інтерфейс на Jetpack Compose**: темна AMOLED-тема, окремі вкладки **Музика** та **Завантаження**, динамічні кольори з обкладинки (`Palette`), повноекранний плеєр із розмитим фоном і пружинною анімацією обкладинки.
- **Автооновлення `yt-dlp`** у фоні + ручна кнопка оновлення в налаштуваннях.

### Windows PC (`/pc`)
- **Нативне безрамкове вікно (Electron)** із фіксованим розміром `1180×760`, неоновим дизайном та підтримкою медіа-клавіш Windows (`MediaSession` / SMTC).
- **Пошук треків за назвою (5 варіантів із тривалістю)** та завантаження зі Spotify / SoundCloud / YouTube Music (`yt-dlp` + `ffmpeg`).
- **Локальний сервер двосторонньої синхронізації (Wi-Fi)**:
  - Система акаунтів (реєстрація, вхід, перемикання акаунтів, зміна пароля, збереження сесії).
  - Двостороння синхронізація треків, обкладинок і «Улюблених» між ПК і телефоном без хмарних лімітів.

---

## Швидкий старт

### Android
1. Завантаж готовий `PulsePlayer-v1.1.0-arm64.apk` зі сторінки **Releases** (або збери самостійно: `cd android && ./gradlew assembleDebug`).
2. Встанови APK на телефон і **дозволь сповіщення** при першому запуску (потрібно для Dynamic Island / Live Alerts).

### Windows PC
Потрібен [Node.js 20+](https://nodejs.org/).

```bash
cd pc
npm install
```

Завантаж `yt-dlp.exe` у папку `pc/bin/yt-dlp.exe` з [офіційних релізів yt-dlp](https://github.com/yt-dlp/yt-dlp/releases/latest) і запусти:

```bash
npm start
```

### Синхронізація ПК ↔ Телефон
1. Створи акаунт у **Pulse Player PC** та відкрий вкладку **Синхронізація** — там вказана локальна Wi-Fi адреса твого ПК (наприклад, `http://192.168.1.x:8787`).
2. На телефоні відкрий **Pulse Player → Налаштування → Акаунт і синхронізація з ПК**, введи адресу ПК, логін і пароль та натисни **Увійти**.

---

## Стек технологій
- **Android**: Kotlin, Jetpack Compose, Material 3, AndroidX Media3 (ExoPlayer + MediaSession), Palette, Coil, OkHttp, `youtubedl-android`.
- **PC**: Electron, Node.js, Express, Multer, `yt-dlp`, `ffmpeg-static`.

## Ліцензія
[MIT](LICENSE)
