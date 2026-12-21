# What can be forced without root on the Honor Magic6 (China ROM)
> **Note:** this app is now called **Englishify**. The installed app may still show the earlier name "English Layer" on the phone in v1.0.0; the package id stays `com.purpledrops.honorenglish`.

Checked against Android's own source code (frameworks/base, main branch) on 16 Dec 2026. Not yet tried on the phone: the app checks each app on the phone and records the real result.

## Fabricated overlays (`cmd overlay fabricate`): not possible
`OverlayManagerShellCommand.runFabricate()` starts with:

~~~
if (Binder.getCallingUid() != Process.ROOT_UID) {
    err.println("Error: must be root to fabricate overlays through the shell");
~~~

Shizuku without root runs as the shell user, so this is refused on every Android version that has it. The app doesn't use it.

## Self-signed overlay APKs (`cmd overlay enable`): only "public" text
Installing an overlay and running `cmd overlay enable` is allowed from the shell. Android then checks each word the overlay wants to replace (idmap2 `ResourceMapping.cpp`, `CheckOverlayable`):

- If the target app declares **no** overlayable list, the overlay must be **preinstalled** on a system partition, **signed with the app's own key**, or signed with the phone's configured overlay key. Ours is signed with our key, so it's refused. Honor system apps use Honor's keys, which nobody outside Honor has.
- If the app **does** declare overlayable lists, only words in a list with the **public** policy can be replaced. Words in signature/system/vendor-only lists, or not listed, are refused.
- `android:isStatic` overlays only count when preinstalled, so ours are non-static (turned on at runtime).

What that means here:

- Most Honor system apps (Settings, Phone, Gallery, YOYO, SystemUI) are expected **not** to have public replaceable text, so step 2 falls through for them. The app reads each app's resource table on the phone and marks only apps with public replaceable Chinese text as "English text can be added from a computer".
- Android's own framework has a few public groups, mostly theme values, not interface text.
- User apps rarely declare them either.

## Per-app language (`cmd locale set-app-locales`): works for any app with English inside
Allowed from the shell for every installed app, system apps included. It only helps if the app ships English text. China-ROM Honor apps often do (shared with the global ROM), so this is expected to be the biggest real win for system apps. The app compares each app's Chinese and English text on the phone to tell which ones have it.

## Whole-phone language: works
Needs `CHANGE_CONFIGURATION`, which Shizuku can grant to the app.

## Rebuilding apps: user apps only
Re-signing changes an app's signature. Android only installs that over a system app with root. User apps can be uninstalled and reinstalled rebuilt (their data is lost).

## Expected result per kind of app

| Kind of app | Real English inside | Covered on screen |
|---|---|---|
| Honor system app that ships English | Yes, per-app language (step 1) | Leftover words |
| Honor system app, Chinese only | No | Yes (step 4) |
| Any app with public replaceable text | Those words (step 2) | The rest |
| User app that ships English | Yes (step 1) | Leftover words |
| User app, Chinese only | Yes by rebuild (step 3), if it tolerates re-signing | Otherwise step 4 |
| YOYO | Text: step 1 if it has English, else step 4. Voice: no | Replies re-spoken in English by Englishify |

## UI verification record

| Check | Result | Notes |
|---|---|---|
| App compiles (assembleDebug, Android 16 SDK) | Passed | No compiler errors or Kotlin warnings |
| Main action visible within 3 seconds | Passed (by design) | "Make everything English" fixed at the bottom; one primary button |
| Text contrast 4.5:1 | Passed (calculated) | Body #15161A / #4A4B55 on white and #F6F6F9; dark #EDEDF2 / #B4B4BE on #0B0B0E; accent #3F4BC4 on white about 7:1 |
| Status uses icon + words, not colour alone | Passed (by design) | Check / warning icons with labels |
| Touch targets 48 dp | Passed (by design) | Buttons and toggle rows have 48 dp minimum height |
| Minimal chrome while scrolling | Passed (by design) | Large title collapses; only the bottom action stays |
| Copy free of instruction text and jargon | Passed (review) | Plain wording, no package names in the main flow |
| Empty, loading, error states | Passed (by design) | App list loading and empty messages; setup errors explain the fix |
| Real-window screenshots on the phone | Not run | No phone or emulator screen available from the box |
| Overlay alignment and speech on the Honor phone | Not run | Needs the real phone |
| Self-signed overlay accepted by this ROM | Not run | Built and verified offline only; needs the phone |


## v2.0.0 verification record

| Check | Result | Evidence |
|---|---|---|
| Release build compiles (assembleRelease, Android 16 SDK) | Passed | No compiler errors or warnings |
| App name shown on the phone | Passed | `aapt2 dump badging`: application-label 'Englishify'; package id unchanged |
| Installs over v1 | Passed (signature) | Same signing certificate as v1.0.0 (SHA-256 5fa003b0…8d74) |
| Shizuku registration in the APK | Passed | Final manifest has `moe.shizuku.manager.permission.API_V23`, `moe.shizuku.client.V3_SUPPORT=true`, `rikka.shizuku.ShizukuProvider` (authority com.purpledrops.honorenglish.shizuku) and a `queries` entry for Shizuku |
| Asks Shizuku on first launch | Passed (code review) | Sticky binder listener calls `Shizuku.requestPermission` once; "Enable Shizuku power" button calls it again |
| Englishify appears in Shizuku's list and can be allowed | Not run | Needs the real phone with Shizuku running |
| Works without Shizuku | Passed (code review) | Screen layer, OCR and speech never call Shizuku; Shizuku-only toggles are disabled with an explanation |
| Screenshot permission for OCR | Passed | Accessibility config has `canTakeScreenshot=true` |
| OCR accuracy, label placement, battery | Not run | Needs the real phone |
| Activity log screen: empty, loading, filtered, clear + undo states | Passed (by design) | Built into the screen; not seen on a device |
| Text contrast 4.5:1 | Passed (calculated) | Same colours as v1 (5.4:1 to 18:1); status pills pair an icon with words |
| Real-window screenshots | Not run | No phone or emulator screen available from the box |

## Android 11 (API 30) experimental build

Checked against the Android 11 SDK stubs and the current Englishify source on 21 Dec 2026. Screen mode is feasible on Android 11. The standard flavor stays `minSdk 31`.

| Check | Result | Notes |
|---|---|---|
| Accessibility screenshot OCR | Available on API 30 | `takeScreenshot` and `canTakeScreenshot` were added in Android 11. Window-only capture still needs API 34, so Android 11 uses the full-screen path already used on Android 12–13 |
| Overlay window APIs | Available on API 30 | `TYPE_ACCESSIBILITY_OVERLAY`, cutout mode `ALWAYS`, and `setFitInsetsTypes` exist on Android 11 |
| ML Kit translate / Chinese OCR | Compatible | Both libraries require API 23+ |
| Android 12 notification API | Guarded | `Notification.Builder.setForegroundServiceBehavior` is API 31+. Android 11 skips it and still shows the quiet foreground notice |
| Per-app language | Not available | `cmd locale set-app-locales` arrived in Android 13. Screen cover remains the fallback |
| Standard release APK | Passed | `assembleStandardRelease`: `minSdk 31`, `versionName 2.0.0`, label Englishify |
| Experimental Android 11 release APK | Passed | `assembleAndroid11ExperimentalRelease`: `minSdk 30`, `versionName 2.0.0-android11`, label Englishify |
| Unit tests | Passed | 7 tests, 0 failures on both `standardDebug` and `android11ExperimentalDebug` |
| Real MIUI 12.5 phone | Not run | Needs a device check for accessibility, OCR, speech, and background limits |

