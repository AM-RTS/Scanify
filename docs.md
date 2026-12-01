# Scanify technical documentation

[Back to Scanify setup](README.md)

## Troubleshooting

Open Scanify to see the next setup step. If it shows **Ready to scan** and Android supplies no screenshot, check **Use screenshot** in your phone’s assistant settings if available. Try another screen if the current app blocks screenshots with `FLAG_SECURE`.

Check the selected assistant and capture logs with ADB.

```sh
adb shell settings get secure voice_interaction_service
adb shell settings get secure assistant
adb logcat -s Scanify
```

A working capture logs `voice session shown, flags=…` followed by `onHandleScreenshot: WIDTHxHEIGHT` and `screenshot encoded in Yms`. If the phone launches the fallback `ACTION_ASSIST` activity, Scanify shows a message explaining that screen capture is unavailable.

The original MIUI / Android 11 test received a 1080 × 2340 screenshot with flags `7` (`SHOW_WITH_ASSIST | SHOW_WITH_SCREENSHOT | SHOW_SOURCE_ASSIST_GESTURE`). [Original MIUI capture in Google Lens](docs/lens-screenshot.jpg)

The original MIUI instructions documented these component values for manual testing. Prefer selecting the assistant through system settings on current devices.

```sh
adb shell settings put secure voice_interaction_service com.scanify.assist/com.scanify.assist.ScanifyVoiceInteractionService
adb shell settings put secure assistant com.scanify.assist/com.scanify.assist.AssistActivity
```

### Reboot and force-stop behavior

Android binds the selected voice interaction service automatically. On MIUI builds that stop background services, check the **Autostart** and battery settings for Scanify. If MIUI switches assistants after a force stop, open Scanify and select it again.

After setup, use **More options → Reboot reminder** to opt in. If Scanify is no longer selected after a restart, it can post one notification. Selecting Scanify again re-arms the reminder. Restoring the assistant selection requires user action or privileged access.

## Capture and privacy

- `ScanifyVoiceInteractionService` and `ScanifySessionService` start the assistant session. When Android requests `SHOW_WITH_SCREENSHOT`, it can deliver the current screen to `ScanifySession.onHandleScreenshot`.
- The assistant window is transparent. Scanify encodes the screenshot as PNG on a background thread and discards results from dismissed sessions.
- `ScreenshotProvider` holds up to two captures in memory, each with its own content URI. A share expires after one minute or when two newer captures replace it. Each read gets a fresh pipe so Lens can open the same capture multiple times.
- Scanify sends a package-targeted `ACTION_SEND` intent to `com.google.ar.lens` with `image/png`, `Intent.EXTRA_STREAM`, and temporary URI read access. The reference Lens APK handles this intent in `LensLauncherActivity`.
- `ScanifyRecognitionService` is the framework recognition stub. Scanify uses the Android assistant screenshot path and requires no microphone, accessibility service, MediaProjection, or internet permission.

`RECEIVE_BOOT_COMPLETED` supports the reminder. On Android 13 and newer, Scanify requests `POST_NOTIFICATIONS` when the user enables it. Google processes images used for Lens searches. [Google Lens image handling](https://support.google.com/websearch/answer/14601082?co=GENIE.Platform%3DAndroid&hl=en-UG)

## Build and signing

```sh
./gradlew assembleRelease lintRelease testDebugUnitTest
```

The project uses Java 17, AGP 8.13.1, Gradle 8.14.3, `compileSdk 35`, `targetSdk 34`, and `minSdk 30`. The release build enables R8 minification and resource shrinking. The APK is written to `app/build/outputs/apk/release/app-release.apk`.

The official sideloaded APK uses the maintainer’s local debug signing certificate. Android requires the same certificate for an in-place update. A build signed with another machine’s debug key requires a fresh install. Signing keys are kept outside the repository.

Scanify is an independent project. Google Lens, Google Assistant, Android, and Gemini are trademarks of Google LLC.
