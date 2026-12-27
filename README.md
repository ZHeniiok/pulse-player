# Pulse Player

**English** | [Русский](README.ru.md)

**Pulse Player** is an autonomous music player for **Android** and **Windows (PC)** featuring universal **Dynamic Island / Live Capsule** support across modern Android shells, built-in track search & downloading (Spotify, SoundCloud, YouTube Music), 5-language UI (English default), and two-way **Wi-Fi account sync** between PC and phone.

---

## Key Features

### Android (`/android`)
- **Song recognition** (source builds after v1.2.0). Copy the artist and title when a match is found.
  - **Listen to TikTok on Android 10+**. Share a post with Pulse, tap **Listen to TikTok**, grant audio recording and approve Android’s sharing prompt. Select TikTok if asked. Return to the clip and keep the same video playing for 12 seconds. New shares reuse the existing player window and cancel the previous scan. Pulse uses Android playback capture restricted to TikTok. It captures no screen images or microphone input. After a maximum of 25 seconds the session ends. If audio was detected, Pulse sends up to 12 seconds of audio from memory to [AudD](https://docs.audd.io/) in one or two requests and shows the result in Pulse and a notification. When there is enough audio, Pulse compares two separate clips. A single hit is tentative. Conflicting results prompt another try. Stop from the notification or Android’s sharing controls. If capture is blocked or silent, try a saved file.
  - **Use link** is a separate option. It sends the TikTok sound or post URL to AudD, which can require a personal token. Link matches are tentative because the attached sound can differ from what you hear. Captions and track credits are ignored.
  - **Audio and video files**. Choose **Downloads → Identify a song from a file** or share a file with Pulse Player and confirm. The phone extracts up to the first 12 seconds of audio and sends the clip to AudD. Pulse deletes the temporary clip after the request and leaves the original untouched.
  - AudD may require a [personal token](https://dashboard.audd.io/) for links even if file recognition works in demo mode. You can enter your token in the confirmation dialog for the current session.
- **Universal Dynamic Island / Live Capsule Support**:
  - **ColorOS / OxygenOS / Realme UI** (Live Alerts / Fluid Cloud)
  - **Xiaomi HyperOS** (HyperIsland / Dynamic Notch)
  - **Samsung One UI 7+** (Now Bar)
  - **vivo / iQOO OriginOS** (Atomic Island)
  - **Honor MagicOS** (Magic Capsule)
  - **Android 16+** (Live Updates / `POST_PROMOTED_NOTIFICATIONS`) & third-party apps like *dynamicSpot*
  - Powered by `AndroidX Media3` (`MediaSessionService`, dedicated monochrome vector notification icon `ic_pulse_notification`, `MediaButtonReceiver`, and embedded cover art in `MediaMetadata`).
- **Autonomous On-Device Downloading** (`youtubedl-android` + `ffmpeg`):
  - **Search by Track Name**: type any song name to get **5 results** with cover art, artist, and duration.
  - **Spotify**: zero-API-key metadata + HD cover art resolver.
  - **SoundCloud & YouTube Music**: direct high-quality `M4A` audio downloads with artwork.
  - **Android Share Sheet**: tap *Share* in Spotify, SoundCloud, or YouTube Music → choose **Pulse Player**.
- **5-Language Interface**: **English** (default), **Русский**, **Español**, **Deutsch**, **Français** — instant switching in Settings.
- **Jetpack Compose UI**: AMOLED dark theme, separate **Music** and **Downloads** tabs, dynamic cover-art color palette, full-screen blurred Now Playing screen, and automatic background `yt-dlp` updates.

### Windows PC (`/pc`)
- **Native Frameless Desktop Window (Electron)** with fixed `1180×760` layout, vector SVG icons, and Windows **SMTC** hardware media key support.
- **Track Search (5 variants with duration)** & downloading from Spotify, SoundCloud, and YouTube Music (`yt-dlp` + `ffmpeg`).
- **5-Language Interface** (English default, Русский, Español, Deutsch, Français).
- **Local Two-Way Wi-Fi Sync Server**:
  - Local accounts (register, sign in, account switcher, password change, persistent login).
  - Unlimited two-way sync of tracks, covers, and Favorites between PC and Android over Wi-Fi.

---

## Quick Start

### Android
1. Download `PulsePlayer-v1.2.0-arm64.apk` from the **[Releases](https://github.com/ZHeniiok/pulse-player/releases)** page (or build from source: `cd android && ./gradlew assembleDebug`).
2. Install the APK and **allow notifications** on first launch (required for Dynamic Island / Live Capsule).

### Windows PC
Requires [Node.js 20+](https://nodejs.org/).

```bash
cd pc
npm install
```

Download `yt-dlp.exe` from [yt-dlp official releases](https://github.com/yt-dlp/yt-dlp/releases/latest) into `pc/bin/yt-dlp.exe`, then run:

```bash
npm start
```

### PC ↔ Phone Sync
1. Create an account in **Pulse Player PC** and open the **Sync** tab to see your PC's local Wi-Fi URL (e.g. `http://192.168.1.x:8787`).
2. On your phone, open **Pulse Player → Settings → Account & PC Sync**, enter the PC address, username, and password, and tap **Sign In**.

---

## Tech Stack
- **Android**: Kotlin, Jetpack Compose, Material 3, AndroidX Media3 (ExoPlayer + MediaSession), Palette, Coil, OkHttp, `youtubedl-android`.
- **PC**: Electron, Node.js, Express, Multer, `yt-dlp`, `ffmpeg-static`.

## License
[MIT](LICENSE)
