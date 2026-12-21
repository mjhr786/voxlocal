# VoxLocal — setup

The Windows PC is not the build machine. It needs a browser. GitHub Codespaces builds the debug APK. GitHub Actions is the build that still finishes if the Codespace sleeps.

## Open the Codespace

1. Push this repository to GitHub.
2. On the repository page, choose Code, then Codespaces, then create a codespace on the default branch.
3. The dev container requests 8 cores, 16 GB of memory, and 64 GB of disk when the Codespaces plan allows it. A smaller machine still starts. Native compiles later will be slow on a 2-core machine.
4. The container installs JDK 17 and the command-line Android SDK only. It does not install an emulator.

The SDK lives at `/opt/android-sdk` inside the container. Do not point a script at a Windows path or a home directory.

## Build

In the Codespace terminal:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

Actions runs the same command on every push and pull request. The workflow uploads two artifacts: `debug-apk` and `unit-test-results`.

## Install on a phone without adb

An Android App Bundle is not a sideload format. Use the debug APK.

1. On the phone, open the GitHub Actions run for this repository in the browser.
2. Download the `debug-apk` artifact. GitHub wraps artifacts in a zip. Open the zip and tap `app-debug.apk`.
3. If Android asks, allow that browser or the Files app to install unknown apps.
4. Confirm the launcher name is VoxLocal.

Onboarding shows the name and the tagline and does not record. It can open the system voice-input settings. After Continue, open Models and tap Download on Whisper Small. The file stays on this phone. Until that download finishes and the model is in use, a microphone tap fails with no model loaded and does not open the microphone. One Wi-Fi transcript was seen on 21 December 2026. The owner then reported that in-app dictation works in airplane mode. Onboarding can open keyboard settings for the voice input method. Actions run [50848071403](https://github.com/mjhr786/voxlocal/actions/runs/50848071403) on commit `56cd689` built that input method. Update in place so the downloaded speech file stays. The phone has not installed that build. A keyboard has not returned a transcript, and a notes field has not shown text from that input method. Speed is unmeasured.

`versionName` is `0.1.0` for this shell. The release pull request sets the store version.

## What is pinned

Exact versions and the document each one came from are in `Docs/Status.md`. `compileSdk` is 37.2. `targetSdk` is 36. `minSdk` is 29. The ABI filter is `arm64-v8a` only. A 32-bit phone cannot install the APK.
