# VoxLocal — status

| Field | Value |
| --- | --- |
| Updated | 21 December 2026 |
| Baseline | [InitialAnalysis.md](InitialAnalysis.md) |
| Plan | [ImplementationPlan.md](ImplementationPlan.md) |
| Display name | VoxLocal |
| Tagline | Voice AI. Completely on-device. |
| applicationId and namespace | `app.voxlocal` |
| App license | MIT. The root `LICENSE` file is Prompt 13. Model weights keep their own license. |
| First speech model | OpenAI Whisper Small, multilingual (whisper-small, not whisper-small.en). File, URL, and SHA-256 are not pinned. |
| Polish | On-device. Deterministic cleanup ships with the first transcript. The language model is not chosen. No cloud polish. |
| Test phone | The owner’s personal phone. Marketing name, Android version, and RAM are not copied yet. |
| Build | `arm64-v8a` only. `minSdk` 29. `targetSdk` 36. `compileSdk` 37. |

If this file and the baseline disagree, the baseline wins. A contradiction is written here and the pull request stops. It is not redesigned in the same change.

## Components

Responsibilities are fixed. Class names may change when the component is added. Recognition-service manifest metadata is checked against the pinned SDK in Prompt 8, not copied from an old sample.

| Component | Role | Milestone |
| --- | --- | --- |
| `MainActivity` | Compose UI, permission request, onboarding. The only starter of the microphone service while it is the resumed activity. | Prompt 2 shell, behavior in Prompt 3 and Prompt 7 |
| `VoiceInputActivity` | Exported recognize-speech panel. Resumed activity that starts the microphone service for system voice input. | Prompt 8 |
| `AppRecognitionService` | Exported recognition service. Bound only with the platform bind permission. Does not start the microphone service. | Prompt 8 |
| `VoiceInputMethodService` | Non-default voice input method. No QWERTY. Does not start the microphone service. | Prompt 9 |
| `RecorderService` | Microphone foreground service. The single owner of `AudioRecord`. | Prompt 7 |
| Download foreground service | Data-sync type, only while a transfer the user is watching is in progress. | Prompt 5 |

Packages, once code exists: `app.voxlocal` (composition root), `.ui`, `.domain`, `.data`, `.engine`, `.speech`. Domain does not import `android.*` or `androidx.*`.

## Milestones

Each prompt is one milestone. The next prompt starts only after this one’s acceptance checks pass.

| Prompt | Result | State |
| --- | --- | --- |
| 0 | Standing rules | Recorded in the baseline. Not a pull request. |
| 1 | ADRs and this status page | Done on 21 December 2026. See acceptance below. |
| 2 | Fresh Codespace and Actions produce a debug APK | Shell is in the repo. The Gradle command result is in Commands. |
| 3 | App shell, real screens, unit tests | Not started |
| 4 | Catalog and state machine, one speech fixture | Not started |
| 5 | Durable downloader, tested against a fake server | Not started |
| 6 | Engine spike. One speech model accepted or rejected with measurements | Not started |
| 7 | In-app recording produces a transcript on a phone | Not started |
| 8 | System voice-input paths return that transcript | Not started |
| 9 | Voice keyboard, clipboard fallback, setup instructions | Not started |
| 10 | Privacy and lifecycle fixes | Not started |
| 11 | CI reports and the device checklist filled with real results | Not started |
| 12 | On-device polish language model, measured, or an ADR that rejects it | Not started |
| 13 | Release artifacts, licenses, and store text. No automatic publish | Not started |

## Prompt 1 acceptance

- [x] `Docs/adr/001-kotlin-android.md` through `Docs/adr/006-runtime-pending.md` exist and match the baseline.
- [x] This page lists the components from the baseline.
- [x] These documents quote no model URL and no checksum.
- [x] transcribe.cpp is named as the first engine to spike.
- [x] No application code was added in this milestone.

## MVP acceptance

A green compile does not check these. A row is passed only with a date and, where the check is on a phone, the phone’s identity.

- [ ] 1. A phone can install the debug or release APK.
- [ ] 2. The user can grant the microphone permission and select the voice-input provider from in-app instructions.
- [ ] 3. The app can download the one pinned speech model, verify it, activate it, and delete it.
- [ ] 4. With the network off, an in-app recording produces text.
- [ ] 5. A keyboard that uses Android speech recognition, or our voice keyboard, inserts that text into another app’s field.
- [ ] 6. Gboard’s limitation is stated in the UI if the device test still shows it.
- [ ] 7. Cancel inserts nothing. Stop keeps text even if insertion fails.
- [ ] 8. History survives leaving the app, and deleting history removes the rows.
- [ ] 9. Unit tests pass in Actions, and the 16 KB check passes if native code is present.
- [ ] 10. No cloud inference, account, or backend is required.
- [ ] 11. Every successful transcript runs the polish stage. Delivered text is the deterministic cleanup until Prompt 12 accepts a language model. A model that does not fit beside speech, or that misses the polish deadline, is rejected in an ADR. Dictation still delivers the deterministic text. There is no cloud polish.

## Commands

| Command | Result |
| --- | --- |
| `./gradlew :app:assembleDebug :app:testDebugUnitTest` | Not run. The Windows PC has no Java. The first Linux image build exited 1 because `sdkmanager` in command-line tools 15859902 is deprecated. The second build was stopped after it printed `Package platforms/android-37 not found`. The install script now requests `platforms/android-37.0`. That corrected install has not been run. Actions has not run. |

## Pinned versions

Checked 21 December 2026. The catalog is `gradle/libs.versions.toml`.

| Pin | Value | License | Source |
| --- | --- | --- | --- |
| Android Gradle Plugin | 9.5.3 | Apache-2.0 | Current stable 9.5 patch on the Android Gradle plugin API page, 17 December 2026. 9.6 is still a release candidate and is not used. |
| Gradle | 9.6.0 | Apache-2.0 | AGP 9.5 release notes: minimum and default Gradle. |
| JDK | Temurin 17 | GPLv2 with Classpath Exception | AGP 9.5 release notes: JDK 17 minimum and default. |
| compileSdk | 37 | — | Owner decision, 21 December 2026. Compose 1.12 and later require it. |
| targetSdk | 36 | — | Unchanged. Play’s target API page, 16 December 2026, requires 36 or higher for a new phone app. |
| minSdk | 29 | — | Baseline. |
| NDK | 30.0.16248370 (r30 LTS) | Apache-2.0 | NDK downloads page, 9 December 2026, latest LTS. r31 is a beta. 16 KB alignment by default began in r28. The native milestone still proves it with `llvm-readelf`. |
| Build-tools | 36.0.0 | — | AGP 9.5 release notes: minimum and default. |
| Platform | `platforms/android-37.0` | — | `compileSdk` stays 37. `android sdk install` reported that `platforms/android-37` is not a package. The minor package is the one the install script requests. |
| Command-line tools | 15859902 | — | `commandlinetools-linux-15859902_latest.zip` returned HTTP 200 on 21 December 2026. |
| Kotlin | 2.5.0 | Apache-2.0 | JetBrains, 2 December 2026. The Compose compiler plugin declares this version. AGP 9.0 through 9.5 aligns its built-in Kotlin to a Compose plugin of 2.2.10 or higher. The `kotlin-android` plugin is not applied. |
| Compose BOM | 2026.12.00 | Apache-2.0 | Compose setup guide, 16 December 2026. |
| activity-compose | 1.13.1 | Apache-2.0 | Activity release notes, stable, 18 December 2026. |
| JUnit | 4.13.2 | EPL-1.0 | Unit test only. |

Navigation, Lifecycle, DataStore, Room, KSP, OkHttp, MockWebServer, and WorkManager are not dependencies yet.

## Challenges

### compileSdk 37, resolved

The baseline originally pinned `compileSdk` 36. The Compose setup guide (16 December 2026) says Compose 1.12.0 and later require `compileSdk` 37 and AGP 9. The owner accepted `compileSdk` 37 on 21 December 2026. `targetSdk` stays 36. The baseline, the plan, and ADR 001 record that split.

### Command-line SDK install, open until a build succeeds

Command-line tools 15859902 prints that `sdkmanager` is deprecated and tells the caller to use `android sdk` instead. The first image build exited 1 on the old `sdkmanager --licenses` step. The install script no longer calls `sdkmanager`. The second build printed `Package platforms/android-37 not found` and was stopped. The script now requests `platforms/android-37.0`, which is the package that matches integer `compileSdk` 37. `targetSdk` stays 36. NDK r30 and build-tools 36.0.0 were not rejected in that log. None of those packages are confirmed until `android sdk install` exits 0 and Gradle runs.

No other settled decision is challenged. iOS, Kotlin Multiplatform, an Accessibility Service, a cloud model, and a floating bubble stay out.
