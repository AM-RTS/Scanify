# Scanify

Use your phone’s assistant shortcut to open the current screen in Google Lens.

![Scanify's setup screen opened in Google Lens after holding Home](docs/lens-screenshot.jpg)

The screenshot shows the original MIUI build.

Android 11+ · no accessibility service · no MediaProjection · no accessibility permission.

> **Unofficial.** Scanify is an independent project. It is not affiliated with, endorsed by, or sponsored by Google. Google Lens, Google Assistant, Android, and Gemini are trademarks of Google LLC.

## Background

Google Assistant's screen search was replaced by Gemini, and Gemini does not hand the current screen to Google Lens. On MIUI the **Assist and voice input** settings still expose **Use text from screen** and **Use screenshot**, but the screenshot side is part of the platform assistant API: a `VoiceInteractionService` session receives it through `onHandleScreenshot(Bitmap)` when shown with `SHOW_WITH_SCREENSHOT`. An `ACTION_ASSIST` activity only receives the assist text/structure, not pixels.

Scanify implements that voice-session path. The assistant shortcut starts the session, the platform supplies a full-screen bitmap, and Scanify opens Lens with it.

## Verified

On MIUI / Android 11 with no accessibility service enabled:

```text
I Scanify : voice session shown, flags=7
I Scanify : onHandleScreenshot: 1080x2340
```

`flags=7` is `SHOW_WITH_ASSIST | SHOW_WITH_SCREENSHOT | SHOW_SOURCE_ASSIST_GESTURE`. `1080x2340` is the full display.

The screenshot above shows the result: the current Scanify screen opened inside Google Lens, with **Select text** available.

## Install

1. Download `Scanify-release.apk` from [Releases](https://github.com/AM-RTS/Scanify/releases/latest).
2. Install it on the phone. Android 11 or newer.
3. Open **Scanify**.
4. Tap **Open assistant settings**.
5. Choose **Scanify** under **Digital assistant app**.
6. Return to Scanify. Follow the Lens prompt if needed. **Ready to scan** means both the assistant and Lens are set up.
7. With button navigation, hold Home while viewing the screen you want to scan. With gesture navigation, swipe in from either bottom corner if your phone supports the assistant gesture. The available shortcut depends on the phone and its settings.

No accessibility service needs to be enabled.

## Boot, MIUI and force-stop behavior

- Android binds the selected `VoiceInteractionService` itself; the app does not need to auto-open.
- After setup, open **More options** and choose **Reboot reminder** to opt in. It sends one notification if Scanify is no longer selected after a restart. Reselect Scanify to receive a reminder again. Android 13 and newer ask for notification permission when you enable the reminder.
- The receiver **cannot restore the assistant setting automatically**. Writing `Settings.Secure` requires privileged access.
- MIUI is aggressive about killing background apps. Enable **Autostart** for Scanify, set battery saver to **No restrictions**, and lock it in recents.
- An explicit **force stop** puts Scanify in the stopped state; its services cannot run and MIUI falls back to Google. No unprivileged app can prevent that. Reselect after the next launch or restore automatically with root/privileged access.

## Permissions and privacy

The app requests only:

- `RECEIVE_BOOT_COMPLETED` — to post the reselect reminder after boot.
- `POST_NOTIFICATIONS` — optional permission for the reminder on Android 13 and newer.

Scanify encodes screenshots in memory and grants Google Lens read access to each capture through its own link. The link expires after one minute or sooner if two newer captures are created. Scanify has no internet permission. Google processes images used for Lens searches. [Google Lens image handling](https://support.google.com/websearch/answer/14601082?co=GENIE.Platform%3DAndroid&hl=en-UG)

## If the assistant shortcut does not open Lens

Open Scanify to check for the next setup step. If Android supplies no screenshot, check **Use screenshot** in the system assistant settings if your phone offers it, or try a different screen.

Check the selected service:

```text
adb shell settings get secure voice_interaction_service
adb shell settings get secure assistant
```

Point them at Scanify if needed:

```text
adb shell settings put secure voice_interaction_service com.scanify.assist/com.scanify.assist.ScanifyVoiceInteractionService
adb shell settings put secure assistant com.scanify.assist/com.scanify.assist.AssistActivity
```

Logs:

```text
adb logcat -s Scanify
```

A working run shows `voice session shown, flags=…` and `onHandleScreenshot: WIDTHxHEIGHT`. If MIUI starts the activity path instead, the app shows a toast saying so and exits. If no screenshot arrives, it shows the “no system screenshot” toast.

## Responsiveness

- The assistant session window is transparent; Scanify does not draw a full-screen UI.
- The PNG encode runs on a background thread (`scanify-encode`) and stays in memory; no screenshot file is written.
- `ScreenshotProvider` serves the bytes through a pipe for every Lens open, because Lens opens the URI more than once.
- `adb logcat -s Scanify` reports the timing: `onHandleScreenshot: 1080x2340 (+Xms)` and `screenshot encoded in Yms`.
- A brief black frame can still come from Lens's own cold start. That part is outside Scanify.

## Build

```text
./gradlew assembleRelease
```

AGP 8.13.1, Gradle 8.14.3, compileSdk 35, minSdk 30, targetSdk 34, Java 17. The app has no third-party runtime dependencies. Run `./gradlew testDebugUnitTest` for the screenshot-store tests.

The release build intentionally uses `signingConfigs.debug` for personal sideloading. **No signing keys are included in this repository.** The official APK in Releases is signed with the maintainer's local debug key; a fresh build on another machine will have a different signature and cannot update over it without uninstalling first.

## Implementation

- `ScanifyVoiceInteractionService` — selected assistant service.
- `ScanifySessionService` / `ScanifySession` — receives the platform screenshot, encodes it off the main thread, and opens Lens.
- `ScanifyRecognitionService` — required no-op recognition stub; no microphone use.
- `ScreenshotProvider` — memory-backed read-only provider; each Lens open gets a pipe over the encoded bytes.
- `AssistActivity` — kept as the `ACTION_ASSIST` entry point; it only shows a toast if a ROM uses the activity path.
- `BootReceiver` — posts a reselect reminder for users who opted in.

## Limitations

- MIUI can reset the assistant selection or prevent third-party assistants from autostarting. This cannot be fixed from an unprivileged app.
- `FLAG_SECURE` screens may produce a black screenshot or no screenshot.
- The voice session path requires the platform to deliver `SHOW_WITH_SCREENSHOT`; if the device uses the activity path, there is no capture.
- Personal debug-key signature; not intended for Google Play.

## Lens handoff

`GoogleLens.apk` was decompiled for reference: `com.google.ar.lens/com.google.vr.apps.ornament.app.lens.LensLauncherActivity` is exported and accepts `ACTION_SEND` with `image/jpeg` and `image/png`, reading `Intent.EXTRA_STREAM` as a `Uri`. Scanify supplies that URI through its memory-backed provider with `FLAG_GRANT_READ_URI_PERMISSION`, so Lens reads the PNG stream directly and no copy is left in the gallery.
