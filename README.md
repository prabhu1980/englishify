<p align="center">
  <img src="assets/banner.png" alt="Englishify: turn any Chinese phone into English" width="100%">
</p>

<h1 align="center">Englishify</h1>

<p align="center">
  <b>Turn a Chinese Android phone into English.</b><br>
  Apps, Settings, system screens, notifications and the voice assistant, working quietly in the background.<br>
  Fully offline after a one-time download.
</p>

<p align="center"><sub><b>Made by Purpledrops from heaven</b></sub></p>

---

## What it is

Chinese-ROM phones (Xiaomi/Redmi, Oppo, Vivo, OnePlus China, Meizu, Honor, Huawei and others) often show Chinese in places the normal language setting can't reach, and some apps have no English at all. **Englishify** is a free, open-source Android app that goes through every app, one at a time, in the background, and gives each app the **deepest real English it can take**. Anything still in Chinese is covered on screen with English. The goal is simple: **you never see Chinese.**

It was built for the **Honor Magic6 (China ROM)**, its primary device. The same methods work on other Chinese Android phones. Package id: `com.purpledrops.honorenglish`.

### New in v2.0.0

- **Shizuku is now optional.** Without it ("Screen mode"), Englishify still covers Chinese on screen, reads the assistant's replies in English and translates text inside pictures. With it ("Full power"), apps and the phone are also switched to their real English text. The home screen shows which mode is on.
- **Shows up in Shizuku properly.** Englishify registers with Shizuku on first launch and has an **Enable Shizuku power** button, so it appears in Shizuku's app list and can be allowed.
- **Picture and video text.** On-device OCR (ML Kit Chinese text recognition) finds Chinese drawn inside images, graphics and video subtitles and covers it with English.
- **Activity log.** A timeline of everything Englishify did in the background: when, which app, and what. Filter it, or clear it (with undo).
- **New name on the phone:** the installed app is now called **Englishify**. The package id is unchanged and v2 uses the same signing key, so **v2 installs over v1**.

## How it works: the cascade

Each app gets the strongest step that works for it. The next step is only used when the one before can't finish the job.

| Step | What it does | Where it works |
|:--:|---|---|
| **1** | **Switch the app to English**: sets the app's own language to English | Any app, system apps included, **if the app already has English text inside** |
| **2** | **Add English text (overlay)**: a small package that replaces the app's Chinese words with English | Only text the app marks as publicly replaceable ([details](FINDINGS.md)) |
| **3** | **Rebuild the app in English**: decompiles a user-installed app, translates its strings, re-signs and reinstalls it | Apps you installed yourself only, never system apps |
| **4** | **Live on-screen cover + spoken English**: solid English labels over any Chinese still showing (text **and pictures/video subtitles** via on-device OCR), and reads the voice assistant's replies aloud in English | Everything you can see: apps, Settings, status bar, notifications, dialogs, assistant |

- **Step 4 is always on** as the safety net, and works **without Shizuku**. Steps 1 and 2 need Shizuku; steps 2 and 3 also need a computer.
- **New apps** are picked up automatically and go through the same steps.
- **Fully offline:** translation happens on the phone (ML Kit), after a one-time ~30 MB download. Nothing is sent online.
- **Low visibility:** no floating buttons, no pop-ups. Only Android's required low-priority "running quietly" notice, which can be hidden in notification settings.

## Features

- Background cascade: language switch, then overlay, then rebuild, then on-screen cover, using the strongest fix that works for each app
- Live English overlay over leftover Chinese in apps, Settings, the status bar, notifications and dialogs
- Offline OCR that finds Chinese inside pictures, graphics and video subtitles
- Reads the voice assistant's Chinese replies aloud in English, and can mute the assistant's own voice
- **Shizuku optional (v2.0.0):** "Screen mode" works without Shizuku; "Full power" adds the real language switch
- Activity log of every background change (when, which app, what was done), with filters and clear-with-undo; keeps the latest ~2,000 entries on the phone
- Open source, MIT licence

## Screenshots

Screenshots coming after on-device testing.

## Download

Get **`Englishify-v2.0.0.apk`** from the [Releases](https://github.com/prabhu1980/englishify/releases/tag/v2.0.0) page.

## Requirements

- Android **12 or newer** for the standard APK
- **arm64** phone
- Optional: **Shizuku** (started through Wireless debugging, or from a PC with adb, Developer options on) for the real language switch. Not needed for the on-screen cover, OCR and spoken English.

### Experimental Android 11 build

MIUI 12.5 phones run Android 11 (API 30). Screen mode can run there: the on-screen cover, picture/video OCR, offline translation and spoken English all use APIs that exist on Android 11. The standard release stays on Android 12+ so that APK is unchanged.

Build the experimental APK with:

```
cd android && ./gradlew assembleAndroid11ExperimentalRelease
```

The standard Android 12+ APK is still:

```
cd android && ./gradlew assembleStandardRelease
```

Android 11 limitations to expect:

- **Screen mode is the supported path.** Turn on Englishify screen translation in Accessibility, download the offline translator, then use the live English cover.
- **Per-app language switching needs Android 13.** On Android 11, Full power cannot ask each app to use its own English text. Leftover Chinese is covered on screen instead.
- **Picture OCR reads the whole screen** on Android 11, the same as Android 12–13. Window-only capture needs Android 14.
- **Not yet verified on a real MIUI 12.5 phone.** Xiaomi battery / auto-start settings still need to allow Englishify to run in the background.
- Shizuku can still be started on Android 11 through Wireless debugging, but the real per-app language switch remains unavailable until Android 13.

## Install & setup (once)

**Screen mode (no Shizuku):** install the APK, open Englishify, tap **Turn on** under *Get set up* and switch on **Englishify screen translation** in Accessibility. If the switch is greyed out (Android 13+ protection for sideloaded apps): App info > ⋮ menu > **Allow restricted settings**, then try again. Download the offline translator when asked, then tap **Make everything English**.

**Full power (with Shizuku):**

1. **Turn on Developer options:** Settings > About phone > tap **Build number** 7 times. Then in Developer options turn on **USB debugging** and **Wireless debugging**.
2. **Install Shizuku** from its official download page or GitHub releases.
3. **Start Shizuku**, either:
   - In Shizuku: **Start via Wireless debugging** > Pairing, then pair with the code shown in Developer options; or
   - From a PC over USB: `adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh`
4. **Install Englishify:** `adb install -r Englishify-v2.0.0.apk`, or open the APK on the phone. (v2 installs over v1; settings are kept.)
5. **Allow Englishify in Shizuku (important):** with Shizuku running, **open Englishify once**. It asks Shizuku for access straight away; tap **Allow all the time**. If you missed it, go to **More options > Shizuku power** and tap **Enable Shizuku power**. Englishify then appears in Shizuku's app list. (Shizuku only lists apps after they ask for access once.) If you tapped Deny, open Shizuku and allow Englishify from its app list.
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

## Voice assistant (YOYO and others)

- **On-screen text** from the assistant is covered in English like any other app.
- **The assistant's own voice** on a China ROM is often Chinese-only, and no setting or Shizuku command can switch it to English.
- **What works:** when the assistant shows a Chinese reply, Englishify translates it and **reads it aloud in English**, and can mute the assistant's own voice meanwhile. On Chinese-only assistants you still speak to it in Chinese.
- Best English reading voice: **Speech Services by Google** with the US English voice.

## Activity log

Open **Activity** on the home screen. Each entry shows the time, the app and what happened:
- **Switched to English** / **Couldn't switch language** (step 1, with the phone's reason)
- **English text turned on** (step 2 overlay enabled)
- **Rebuilt in English** (step 3: the app came back with a new signature)
- **Covered on screen** / **Picture text translated** (step 4; at most once per app every 30 minutes, to keep the log readable)
- **Phone language** and **Checked** (each app's result after the background check)

Filter by *Changes*, *On screen* or *Problems*. The bin icon clears it (Undo is offered for a few seconds). The log stays on the phone and keeps the latest ~2000 entries.

## Limitations (honest)

- **Not yet verified on a real phone:** v2.0.0 compiles and its manifest was checked, but on-phone behaviour (Shizuku listing, label alignment, OCR accuracy and battery use, speech, whether the ROM accepts self-signed overlays) still needs a real device check.
- **Deep system-app editing needs root.** Changing signed system apps from the inside is only allowed for root ([checked in Android's source](FINDINGS.md)). On non-rooted phones, system apps get the language switch (where the app has English inside) plus the on-screen cover.
- **The Honor Magic6 can't be rooted**, because Honor has closed bootloader unlocking on it. Some other phones, many Xiaomi/Redmi models for example, can be rooted; rooted system-app edits are not done yet.
- **Self-signed overlays only reach "public" text.** An overlay signed by us can only replace text an app marks as publicly replaceable, which most system apps barely do.
- **Step 1 only helps apps that ship English.** Apps with their own in-app language menu may ignore it.
- **Rebuilt apps (step 3)** lose their data (logins, chats, settings) because the original must be uninstalled, and they no longer auto-update. Banking, payment and some game apps may refuse to run after a rebuild; use `restore` then. Steps 2 and 3 need a computer.
- **The on-screen cover** is a cover, not a real change. It skips password fields and the box you're typing in, and can lag slightly during fast scrolling.
- **Protected screens can't be read.** DRM video (such as Netflix), banking apps and other secure windows are blanked by Android, so they are not covered.
- **Picture/video OCR** checks the screen about once a second when it changes, so English appears a moment later and battery use goes up. Very small, stylised or handwritten text and fast-changing subtitles aren't read reliably. On Android 14+ it reads only the app window; on Android 12-13 it reads the whole screen.
- **Keyboards** that don't expose their keys' text can only be covered by OCR, and only while visible.
- **Shizuku must be re-enabled after each reboot.**
- **The assistant's voice can't be forced to English**; Englishify speaks its replies in English instead.
- **Background running:** battery or auto-start settings must allow Englishify to run in the background, or the phone may stop it.
- Machine translation: some words will read oddly.

## What's inside

| Path | What it is |
|---|---|
| `android/` | Full Kotlin source (Gradle). Standard build: `cd android && ./gradlew assembleStandardRelease`. Experimental Android 11 build: `./gradlew assembleAndroid11ExperimentalRelease` |
| `assets/banner.png` | The banner shown at the top of this page |
| `tools/he_tool.py` | Computer helper for steps 2 and 3 (overlay builder, app rebuilder, restore) |
| `tools/setup_tools.sh` | Downloads apktool for the helper |
| `tools/selftest/` | A tiny Chinese test app used to check the helper |
| `FINDINGS.md` | What can and can't be forced without root, checked against Android's source |

---

<p align="center">
  <sub><b>Made by Purpledrops from heaven</b> · MIT License</sub>
</p>
