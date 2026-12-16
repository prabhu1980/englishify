<p align="center">
  <img src="assets/banner.png" alt="Englishify" width="100%">
</p>

<h1 align="center">Englishify</h1>

<p align="center">
  <b>Force your phone into English.</b><br>
  Turn a Chinese Android phone into English — apps, Settings, system screens, notifications and the voice assistant —<br>
  working quietly in the background, deepest fix first, fully offline after a one-time download.
</p>

<p align="center">
  <a href="../../releases/latest"><img alt="Download" src="https://img.shields.io/badge/Download-Releases-8b5cf6?style=for-the-badge&logo=github"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-5be7ff?style=for-the-badge&logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7c6cff?style=for-the-badge&logo=kotlin&logoColor=white">
  <img alt="MIT" src="https://img.shields.io/badge/License-MIT-b07cff?style=for-the-badge">
</p>

<p align="center"><sub><b>Made by Purpledrops from heaven</b></sub></p>

---

## ✨ What it is

Chinese-ROM phones (Xiaomi/Redmi, Oppo, Vivo, OnePlus China, Meizu, Honor, Huawei and others) often show Chinese in places the normal language setting can't reach, and some have no English option at all. **Englishify** works through every app, one at a time, in the background, and gives each app the **deepest real English it can take**. Whatever is still Chinese gets covered on screen with English, so the goal is simple: **you never see Chinese.**

It was built for the **Honor Magic6 (China ROM)**, its primary device. The same methods work on other Chinese Android phones that can run Shizuku.

### New in v2.0.0
- **Shizuku is now optional.** Without it, Englishify still covers Chinese on screen, reads the assistant's replies in English and translates text inside pictures. With it, apps and the phone are also switched to their real English text. The home screen shows which mode is on: **Full power** or **Screen mode**.
- **Shows up in Shizuku properly.** Englishify now registers with Shizuku on first launch and has an **Enable Shizuku power** button, so it appears in Shizuku's app list and can be allowed.
- **Picture and video text.** On-device OCR (ML Kit Chinese text recognition) finds Chinese drawn inside images, graphics and video subtitles and covers it with English.
- **Activity log.** A timeline of everything Englishify did in the background: when, which app, and what (language switched, English text turned on, app rebuilt, covered on screen, picture text translated). Filter it, or clear it (with undo).
- **New name on the phone:** the installed app is now called **Englishify** (package id unchanged, so v2 installs over v1).

---

## 🪜 How it works: the cascade

Each app gets the strongest step that works for it. The next step is only used when the one before can't finish the job.

| Step | What it does | Where it works |
|:--:|---|---|
| **1** | 🌐 **Switch the app to English** — sets the app's own language to English | Any app, system apps included, **if the app already has English text inside** |
| **2** | 🎨 **Add English text (overlay)** — a small package that replaces the app's Chinese words with English | Only text the app marks as publicly replaceable ([details](FINDINGS.md)) |
| **3** | 🔧 **Rebuild the app in English** — decompiles a user-installed app, translates its strings, re-signs and reinstalls it | Apps you installed yourself only, never system apps |
| **4** | 🛡️ **Live on-screen cover + spoken English** — solid English labels over any Chinese still showing (text **and pictures/video subtitles** via on-device OCR), and reads the voice assistant's replies aloud in English | Everything you can see: apps, Settings, status bar, notifications, dialogs, assistant |

- **Step 4 is always on** as the safety net, and works **without Shizuku**. Steps 1 and 2 need Shizuku; steps 2 and 3 also need a computer.
- **New apps** are picked up automatically and go through the same ladder.
- **Fully offline:** translation happens on the phone (ML Kit), after a one-time ~30 MB download. Nothing is sent online.
- **Activity log:** every background change is recorded with its time and app, viewable in the app (Activity screen).
- **Low visibility:** no floating buttons, no pop-ups. Only Android's required low-priority "running quietly" notice, which can be hidden in notification settings.

---

## 📥 Download

Get **`Englishify-v2.0.0.apk`** from the [Releases](../../releases/latest) page.

---

## 📋 Requirements

- Android **12 or newer**
- **arm64** phone
- Optional: **[Shizuku](https://shizuku.rikka.app/download/)** (started through Wireless debugging or from a PC with adb, Developer options on) for the real language switch. Not needed for the on-screen cover, OCR and spoken English.

---

## 🚀 Install & setup (once)

**Screen mode (no Shizuku):** install the APK, open Englishify, tap **Turn on** under *Get set up* and switch on **Englishify screen translation** in Accessibility. If the switch is greyed out (Android 13+ protection for sideloaded apps): App info > ⋮ menu > **Allow restricted settings**, then try again. Download the offline translator when asked, then tap **Make everything English**.

**Full power (with Shizuku):**

1. **Turn on Developer options:** Settings > About phone > tap **Build number** 7 times. Then in Developer options turn on **USB debugging** and **Wireless debugging**.
2. **Install Shizuku** from [shizuku.rikka.app](https://shizuku.rikka.app/download/) or its GitHub releases.
3. **Start Shizuku**, either:
   - In Shizuku: **Start via Wireless debugging** > Pairing, then pair with the code shown in Developer options; or
   - From a PC over USB: `adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh`
4. **Install Englishify:** `adb install -r Englishify-v2.0.0.apk`, or open the APK on the phone. (v2 installs over v1; settings are kept.)
5. **Register with Shizuku (important):** with Shizuku running, **open Englishify once**. It asks Shizuku for access straight away; tap **Allow all the time**. If you missed it, go to **More options > Shizuku power** and tap **Enable Shizuku power**. Englishify then appears in Shizuku's app list. (Shizuku only lists apps after they ask for access once.) If you tapped Deny, open Shizuku and allow Englishify from its app list.
6. In **Get set up**, turn on screen translation (done for you once Shizuku is allowed) and download the offline translator (about 30 MB, once).
7. Tap **Make everything English**.
8. **Keep it alive in the background.** On Honor: Settings > Battery > **App launch** > Englishify > *Manage manually* > allow **Auto-launch, Secondary launch, Run in background**. Xiaomi, Oppo, Vivo and others have similar battery / auto-start settings; allow background running and auto-start there too. Otherwise the phone may stop it.

Optional, from a PC (the same grants the app makes itself through Shizuku):

```
adb shell pm grant com.purpledrops.honorenglish android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.purpledrops.honorenglish android.permission.CHANGE_CONFIGURATION
adb shell pm grant com.purpledrops.honorenglish android.permission.POST_NOTIFICATIONS
adb shell dumpsys deviceidle whitelist +com.purpledrops.honorenglish
```

These grants survive restarts, so after a reboot Englishify turns screen translation back on by itself, even before Shizuku is started again. **Shizuku itself must be restarted after each reboot.** Only steps 1 and 2 need it, and their changes stay in place.

### Computer steps (2 and 3)

Steps 2 and 3 use the computer helper `tools/he_tool.py`. It needs Python 3, Java 17 and Android SDK build-tools + platform-tools.

```
cd tools && ./setup_tools.sh
python3 he_tool.py pull                                   # copy the phone's translation files
python3 he_tool.py probe --apk some.apk                   # does this app allow replacing its text?
python3 he_tool.py rro  --package com.example --install   # step 2: build, install, turn on English text
python3 he_tool.py edit --package com.example --install   # step 3: rebuild a user app in English
python3 he_tool.py restore --package com.example          # put the original app back
```

Translations come from the phone (offline) in `Android/data/com.purpledrops.honorenglish/files/export/<package>.json`.

---

## 🗣️ Voice assistant (YOYO and others)

- **On-screen text** from the assistant is covered in English like any other app.
- **The assistant's own voice** on a China ROM is often Chinese-only, and no setting or Shizuku command can switch it to English.
- **What works:** when the assistant shows a Chinese reply, Englishify translates it and **reads it aloud in English**, and can mute the assistant's own voice meanwhile. On Chinese-only assistants you still speak to it in Chinese.
- Best English reading voice: **Speech Services by Google** with the US English voice.

---

## 📒 Activity log

Open **Activity** on the home screen. Each entry shows the time, the app and what happened:
- **Switched to English** / **Couldn't switch language** (step 1, with the phone's reason)
- **English text turned on** (step 2 overlay enabled)
- **Rebuilt in English** (step 3: the app came back with a new signature)
- **Covered on screen** / **Picture text translated** (step 4; at most once per app every 30 minutes, to keep the log readable)
- **Phone language** and **Checked** (each app's result after the background check)

Filter by *Changes*, *On screen* or *Problems*. The bin icon clears it (Undo is offered for a few seconds). The log stays on the phone and keeps the latest ~2000 entries.

---

## ⚠️ Limitations (honest)

- **Deep system-app editing needs root.** Changing signed system apps from the inside, or "fabricating" overlays, is only allowed for root ([checked in Android's source](FINDINGS.md)).
- **The Honor Magic6 can't be rooted** — Honor has closed bootloader unlocking on it. So on the Magic6, system apps rely on the **language switch** (where the app has English inside) plus the **on-screen cover**.
- **Some other Chinese phones can be rooted.** Many Xiaomi/Redmi models, for example, allow bootloader unlocking. On a rooted phone, real system-app edits become possible in principle; v1.0.0 does not do rooted edits yet.
- **Self-signed overlays only reach "public" text.** An overlay we sign ourselves can only replace text an app marks as publicly replaceable, which most system apps barely do.
- **Step 1 only helps apps that ship English.** Apps with their own in-app language menu may ignore it.
- **Rebuilt apps (step 3)** lose their data (logins, chats, settings) because the original must be uninstalled, and they no longer auto-update. Banking, payment and some game apps may refuse to run after a rebuild; use `restore` then.
- **The on-screen cover** is a cover, not a real change. It skips password fields and the box you're typing in, and can lag slightly during fast scrolling.
- **Picture/video OCR** reads the screen about once a second when it changes, so it uses extra battery and appears a moment after the picture. It can't read **protected screens** (DRM video such as Netflix, banking apps and other secure windows, which Android blanks out), very small, stylised or handwritten text, or fast-changing subtitles reliably. On Android 14+ it reads only the app window; on Android 12-13 it reads the whole screen.
- **Keyboards** that don't expose their keys' text can only be covered by OCR, and only while visible.
- **Shizuku must be re-enabled after each reboot.**
- **The assistant's voice can't be forced to English**; Englishify speaks its replies in English instead.
- **Not yet verified on a real phone:** v2.0.0 compiles and its manifest was checked, but on-phone behaviour (Shizuku listing, label alignment, OCR accuracy and battery use, speech, whether the ROM accepts self-signed overlays) still needs a real device check.
- Machine translation: some words will read oddly. Screen translation uses a little more battery than normal.

---

## 📁 What's inside

| Path | What it is |
|---|---|
| `android/` | Full Kotlin source (Gradle). Build: `cd android && ./gradlew assembleRelease` |
| `tools/he_tool.py` | Computer helper for steps 2 and 3 (overlay builder, app rebuilder, restore) |
| `tools/setup_tools.sh` | Downloads apktool for the helper |
| `tools/selftest/` | A tiny Chinese test app used to check the helper |
| `FINDINGS.md` | What can and can't be forced without root, checked against Android's source |

---

<p align="center">
  <sub>Made by <b>Purpledrops from heaven</b> · MIT License</sub>
</p>
