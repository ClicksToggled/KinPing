<div align="center">

<img src="docs/icon.png" alt="KinPing app icon" width="132">

# KinPing

**A one-tap family intercom for Android phones and tablets on the same Wi‑Fi.**
Ring someone upstairs for tea, dinner, or anything you type. Their device rings like an alarm until they answer.

[![Download APK](https://img.shields.io/badge/Download-APK-25B2E6?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ClicksToggled/KinPing/releases/latest/download/KinPing.apk)

[![Latest release](https://img.shields.io/github/v/release/ClicksToggled/KinPing?style=flat-square&color=25B2E6)](https://github.com/ClicksToggled/KinPing/releases/latest)
![Android 8.1+](https://img.shields.io/badge/Android-8.1%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![No internet needed](https://img.shields.io/badge/Internet-not%20needed-0F1E2C?style=flat-square)
[![License: MIT](https://img.shields.io/badge/License-MIT-lightgrey?style=flat-square)](LICENSE)

[Download](#-download) · [Features](#-features) · [Screenshots](#-screenshots) · [How it works](#-how-it-works) · [Build](#-build-from-source)

</div>

---

## 📖 About

KinPing turns every Android device in your home into a doorbell for the people you live with.

Install it on each phone and tablet, give each one a name like **Mom's Phone** or **Sam's Tab**, and they find each other on the Wi‑Fi by themselves. From any device, tap **Tea**, **Dinner**, **Come here** or type your own message. The other device plays a loud alarm, vibrates and shows a full-screen call, even when it's locked or on silent. They tap **On my way** and you get a reply.

Each device also chooses how loudly it rings: **sound and vibrate**, **vibrate only**, or **silent** (just a notification).

No accounts, no servers, no internet. Messages never leave your home network.

## 📥 Download

| | |
|---|---|
| **Latest APK** | [**KinPing.apk**](https://github.com/ClicksToggled/KinPing/releases/latest/download/KinPing.apk) |
| **All versions** | [Releases page](https://github.com/ClicksToggled/KinPing/releases) |
| **Needs** | Android 8.1 or newer, all devices on the same Wi‑Fi |

## ✨ Features

- **One-tap calls.** Tea, Dinner and Come here buttons for every device, plus your own typed message.
- **Ring everyone.** One card rings every device in the house at once.
- **Ring modes.** Each device picks *Sound and vibrate*, *Vibrate only* or *Silent* from the menu, so a sleeping teenager can still get a quiet nudge.
- **Rings like an alarm.** Full volume on the alarm channel (even on silent), repeating vibration and a full-screen call over the lock screen. Volume goes back to normal afterwards.
- **Answer back.** "On my way" sends a reply notification to the caller. Ringing stops by itself after 60 seconds.
- **Finds devices automatically.** Every device on the Wi‑Fi shows up with an online dot. Devices that are asleep still get tried.
- **Friendly names.** Rename any device; everyone sees the new name straight away.
- **Always listening.** Runs quietly in the background and starts again after a restart.
- **Built-in checks.** Banners show if notifications, full-screen alerts or battery settings would block calls, with a tap to fix.
- **Private by design.** Local network only. No account, no cloud, no tracking.

## 📱 Screenshots

<p align="center">
  <img src="docs/screenshots/home.png" width="200" alt="Home screen with Everyone, Tea's ready and Dinner's ready tiles and a device list">
  <img src="docs/screenshots/device.png" width="200" alt="Ring-a-device screen with quick call cards">
  <img src="docs/screenshots/incoming.png" width="200" alt="Full-screen incoming call saying Dinner's ready with On my way and Stop ringing buttons">
  <img src="docs/screenshots/settings.png" width="200" alt="Device settings with Sound and vibrate, Vibrate only and Silent">
</p>

<p align="center"><sub>Home &nbsp;·&nbsp; Ring a device &nbsp;·&nbsp; Incoming call &nbsp;·&nbsp; Name and ring mode</sub></p>

Want to try it without a second device? **Long-press your name** at the top of the home screen to add demo devices. You can also open [`design/index.html`](design/index.html) in a browser to click through the design.

## 🚀 Getting started

1. **Install on every device.** Download `KinPing.apk` on each phone and tablet and open it. Allow **Install unknown apps** when Android asks.
2. **Name each device.** KinPing asks on first open. Pick something everyone will recognise.
3. **Clear the yellow banners.** Tap each one to allow notifications, full-screen alerts and battery access.
4. **Choose how this device rings.** Tap the menu (top right) to pick *Sound and vibrate*, *Vibrate only* or *Silent*.
5. **Ring someone.** Devices on the same Wi‑Fi appear within a few seconds. Tap a button and their device rings.

> **Tip:** use **Test the alarm on this device** at the bottom of the screen to hear what a call sounds like.

## 🔐 Permissions

| Permission | Why KinPing needs it |
|---|---|
| Wi‑Fi and network access | Find the other devices and send calls over your home network |
| Notifications | Show incoming calls and replies |
| Full-screen alerts | Show the call over the lock screen |
| Run in the background | Keep listening for calls when the app is closed |
| Ignore battery optimisation | Stop Android from putting KinPing to sleep |
| Vibrate, change volume, wake lock | Ring loudly, vibrate and wake the screen during a call |
| Start at boot | Start listening again after the device restarts |

## ⚙️ How it works

```mermaid
sequenceDiagram
    participant A as Mom's Phone
    participant N as Home Wi‑Fi
    participant B as Sam's Tab
    loop every 5 seconds
        A-->>N: "hello" broadcast (UDP 47811)
        B-->>N: "hello" broadcast (UDP 47811)
    end
    Note over A,B: Each device keeps a list of the others it has heard
    A->>B: ring kind=dinner "Dinner's ready!" (TCP 47812)
    B-->>A: ok
    Note over B: Rings using its own mode (sound, vibrate or silent)
    B->>A: ack "On my way" (TCP 47812)
    Note over A: Reply notification
```

- **Discovery:** every device broadcasts a small `hello` (its ID, name and whether it's a phone or tablet) on UDP port **47811** every 5 seconds and answers other devices' hellos.
- **Calls:** a ring is one short JSON message over TCP port **47812**, sent straight to the other device, carrying the caller's name, the kind of call (tea, dinner, come, custom) and the text. It replies `ok`, so the caller knows it got through.
- **Background:** a foreground service keeps the listener alive, and a boot receiver starts it after a restart.
- **Ringing:** depends on the receiving device's mode. *Sound and vibrate* plays on the alarm channel at full volume with a repeating vibration and opens the full-screen call; *Vibrate only* skips the sound; *Silent* just posts a notification.

## 🛠 Troubleshooting

| Problem | Try this |
|---|---|
| A device only shows a notification | It's set to **Silent**. Open the menu on that device and pick *Sound and vibrate*. |
| A device doesn't show up | Check both are on the **same** Wi‑Fi. Guest networks and "AP isolation" stop devices from seeing each other. |
| "Couldn't reach" message | Open KinPing on that device once. If it was asleep, try again; it retries automatically. |
| Calls stop after a while | On **Samsung**, add KinPing to *Settings → Battery → Never sleeping apps*. On **Xiaomi**, turn on *Autostart* and set battery to *No restrictions*. |
| No sound | Make sure the alarm volume isn't muted in system settings, and tap **Test the alarm**. |
| Doesn't show on the lock screen | Clear the "full-screen alerts" banner in the app. |

## 🧱 Build from source

Requirements: Android Studio (or JDK 17+) with the Android SDK, platform 36.

```bash
git clone https://github.com/ClicksToggled/KinPing.git
cd KinPing
./gradlew assembleRelease          # Windows: gradlew.bat assembleRelease
```

The APK appears in `app/build/outputs/apk/release/`.

## 📂 Project structure

```text
KinPing/
├── app/src/main/
│   ├── java/com/kinping/app/
│   │   ├── Core.kt             # Devices, saved settings, networking, demo devices
│   │   ├── IntercomService.kt  # Background discovery and call listener
│   │   ├── Alarm.kt            # Alarm sound, vibration, notifications, receivers
│   │   ├── MainActivity.kt     # Home screen and settings sheet
│   │   ├── DeviceActivity.kt   # Ring one device (or everyone): quick calls and messages
│   │   ├── RingActivity.kt     # Full-screen incoming call
│   │   └── Ui.kt               # Sky-and-glass design system: colours, sky, pills, avatars
│   ├── res/                    # Icon and resources
│   └── AndroidManifest.xml
├── design/                     # Clickable HTML preview of the design
│   └── icons/render.html       # Draws the app icon and its launcher layers
└── docs/                       # Icon and screenshots for this README
```

## 🗺 Roadmap

- [x] Find devices automatically on the Wi‑Fi
- [x] Quick calls, custom messages and "ring everyone"
- [x] Alarm-style ringing with "On my way" replies
- [x] New "sky and glass" design (v1.1)
- [x] Per-device ring mode: sound and vibrate, vibrate only, or silent (v1.1)
- [ ] Custom quick-call buttons

## 📄 License

Released under the [MIT License](LICENSE).
