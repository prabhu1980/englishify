<p align="center">
  <img src="assets/banner.png" alt="Englishify: turn any Chinese phone into English" width="100%">
</p>

<h1 align="center">Englishify</h1>

<p align="center">
  <b>Turn a Chinese Android phone into English.</b><br>
  Apps, Settings, YOYO and leftover on-screen Chinese, quietly in the background.<br>
  Fully offline after a one-time download.
</p>

<p align="center"><sub><b>Made by Purpledrops from heaven</b></sub></p>

---

## What it is

Chinese-ROM phones (Honor, Huawei, Xiaomi, Oppo, Vivo and others) still show Chinese where the language setting cannot reach. **Englishify** switches each app to the deepest real English it can take, then covers anything still in Chinese. Built first for the **Honor Magic6 (China ROM)**. Package id: `com.purpledrops.honorenglish`.

### New in v2.1.0

- **Icon-safe translation.** Home-screen icons, folders, docks and suggestion widgets are never OCR’d or covered. False hits such as Instagram showing a **Back** label are gone.
- **Native-looking overlays.** English labels sample the real surface colour around the Chinese text, with matching contrast and rounded corners.
- **Cleaner home screen.** Compact header, short status, glanceable app counts, and options behind one tap.
- **YOYO and Chinese-only screens still translate.** Assistant chips, menus, popups and real Chinese inside pictures stay covered.

## How it works

Each app gets the strongest step that works. Later steps run only when earlier ones cannot finish.

| Step | What it does |
|:--:|---|
| **1** | Switch the app to English, if it already ships English text |
| **2** | Add English text through a public overlay, where the app allows it |
| **3** | Rebuild a user-installed app in English (computer step) |
| **4** | Cover leftover Chinese on screen, including pictures, and read YOYO replies in English |

Step 4 works **without Shizuku**. Steps 1 and 2 need Shizuku. Translation stays on the phone after a one-time ~30 MB download.

## Features

- Background cascade from real English down to an on-screen cover
- Icon-safe live overlay: Chinese UI text is covered, app icons are not
- Offline OCR for Chinese inside pictures, banners and video subtitles
- YOYO replies read aloud in English
- Shizuku optional: Screen mode without it, Full power with it
- Activity log of background changes
- Open source, MIT licence

## Download

Get **`Englishify-v2.1.0.apk`** from the [Releases](https://github.com/prabhu1980/englishify/releases) page.

## Requirements

- Android **12 or newer**, **arm64**
- Optional: **Shizuku** for the real language switch

## Install

1. Install the APK and open Englishify.
2. Turn on **Englishify screen translation** in Accessibility. If the switch is greyed out: App info > ⋮ > **Allow restricted settings**.
3. Download the offline translator when asked.
4. Tap **Make everything English**.
5. Allow background running. On Honor: Settings > Battery > **App launch** > Englishify > Manage manually > Auto-launch, Secondary launch, Run in background.

**Full power:** install and start Shizuku, open Englishify, tap **Allow all the time**, then **Make everything English**.

v2.1 installs over v1 and v2. The package id and signing key are unchanged.

## Limitations

- The on-screen cover is a cover, not a rewrite of the app.
- DRM, banking and other secure windows cannot be read.
- OCR waits for the screen to settle, so picture English appears a moment later.
- The Honor Magic6 cannot be rooted; system apps get the language switch plus the on-screen cover.
- Rebuilt user apps lose their data and no longer auto-update.
- Shizuku must be started again after each reboot.
- Machine translation can read oddly.

## What's inside

| Path | What it is |
|---|---|
| `android/` | Kotlin source. Build: `cd android && ./gradlew test assembleDebug` |
| `assets/banner.png` | README banner |
| `tools/he_tool.py` | Computer helper for overlay and rebuild steps |
| `FINDINGS.md` | What can be forced without root |

---

<p align="center">
  <sub><b>Made by Purpledrops from heaven</b> · MIT License</sub>
</p>
