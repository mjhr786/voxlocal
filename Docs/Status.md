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
| First speech model | OpenAI Whisper Small, multilingual (whisper-small, not whisper-small.en), quant Q8_0. The file can be downloaded in the app. It is not approved. Speed is unmeasured. See [adr/007-first-asr-model.md](adr/007-first-asr-model.md). |
| Polish | On-device. Deterministic cleanup ships with the first transcript. The language model is not chosen. No cloud polish. |
| Test phone | iQOO Neo 6. Android 14, Funtouch OS 14. RAM reported by the owner as 8 + 8 GB. Recorded 21 December 2026. |
| Build | `arm64-v8a` only. `minSdk` 29. `targetSdk` 36. `compileSdk` 37.2. |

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
| 2 | Fresh Codespace and Actions produce a debug APK | Done on 21 December 2026. Actions published the debug APK. A Codespace has not been opened. |
| 3 | App shell, real screens, unit tests | Done on 21 December 2026. Actions passed, and the owner installed the update on the iQOO Neo 6. The Home screenshot matches the empty shell. |
| 4 | Catalog and state machine, one speech fixture | Done on 21 December 2026. Actions passed, and the owner installed the update on the iQOO Neo 6. The Models and Model detail screenshots match the speech fixture. |
| 5 | Durable downloader, tested against a fake server | Done on 21 December 2026. Actions passed. The phone kill-and-resume check has not been run. |
| 6 | Engine spike. One speech model accepted or rejected with measurements | Actions passed on 21 December 2026. The arm64 library is 16 KB aligned. The phone loaded the library on 21 December 2026. Settings shows “Speech engine transcribe.cpp 0.6.0”. Whisper Small Q8_0 can be downloaded in the app. It is not approved. Speed is unmeasured. The milestone stays open. |
| 7 | In-app recording produces a transcript on a phone | Done on 21 December 2026. Actions passed. Home showed one Wi-Fi transcript, and the owner then reported that in-app dictation works in airplane mode on the iQOO Neo 6. No new transcript text was pasted with that report, and no millisecond figure was given. Speed stays on Prompt 6. Untrimmed audio is what ships. Voice-activity detection is a follow-up. |
| 8 | System voice-input paths return that transcript | Actions passed on 21 December 2026. A keyboard has not returned a transcript. The milestone stays open. |
| 9 | Voice keyboard, clipboard fallback, setup instructions | Actions passed on 21 December 2026. The voice input method does not start the microphone service. The resumed panel does. A commit runs only on the connection delivered after that panel finishes. The notes-field check has not been run. The phone has not installed this build. The milestone stays open. Gboard wording stays expected. |
| 10 | Privacy and lifecycle fixes | The review is in the tree. Backup, cleartext, logging, model delete, and the recording lifecycle match section 8. Minify stays off. The JNI keep rule is applied when Prompt 13 turns minify on. Actions has not recorded this build. The milestone stays open. |
| 11 | CI reports and the device checklist filled with real results | Not started |
| 12 | On-device polish language model, measured, or an ADR that rejects it | Not started |
| 13 | Release artifacts, licenses, and store text. No automatic publish | Not started |

## Prompt 1 acceptance

- [x] `Docs/adr/001-kotlin-android.md` through `Docs/adr/006-runtime-pending.md` exist and match the baseline.
- [x] This page lists the components from the baseline.
- [x] These documents quote no model URL and no checksum.
- [x] transcribe.cpp is named as the first engine to spike.
- [x] No application code was added in this milestone.

## Prompt 2 acceptance

- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50768311324](https://github.com/mjhr786/voxlocal/actions/runs/50768311324), commit `26c0f36`, on 21 December 2026.
- [x] Actions published artifact `debug-apk` (11,600,613 bytes) and artifact `unit-test-results`.
- [ ] A Codespace has not been opened. The workflow used the same `.devcontainer/install-android-sdk.sh` on `ubuntu-latest`.
- [x] The owner installed the debug APK on an iQOO Neo 6 on 21 December 2026. The first screen showed VoxLocal and the tagline. It does not record audio.

## Prompt 3 acceptance

- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50780170917](https://github.com/mjhr786/voxlocal/actions/runs/50780170917), commit `83cdf72`, on 21 December 2026. 28 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (12,817,798 bytes) and `unit-test-results` (14,860 bytes). Robolectric ran at SDK 35 because JDK 17 cannot run Robolectric SDK 36. `targetSdk` stayed 36. Run [50777969071](https://github.com/mjhr786/voxlocal/actions/runs/50777969071) on `9022f6e` failed `:app:compileDebugKotlin`. Run [50779454433](https://github.com/mjhr786/voxlocal/actions/runs/50779454433) on `d989b24` failed `:app:compileDebugUnitTestKotlin`.
- [x] `navigationReachesEveryScreen` passed. It opens Onboarding, Home, Models, Model detail, History, and Settings.
- [x] `modelsHaveNoPolishSwitchAndNoDownload` and `ArchitectureBoundaryTest` passed. No screen claims a model can download or transcribe. The models screen has no switch that says polish is on.
- [x] The owner installed the updated debug APK on the iQOO Neo 6 on 21 December 2026. The screenshot shows Home: Idle, no speech model, Microphone, Cancel, and Copy appear disabled, “No text yet”, “Downloads are not available yet.”, “Transcription is not available yet.”, Setup, and the Home, Models, History, and Settings bar with Home selected. Onboarding is not in the screenshot. The phone identity stays Android 14, Funtouch OS 14, RAM reported as 8 + 8 GB.

## Prompt 4 acceptance

- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50789939254](https://github.com/mjhr786/voxlocal/actions/runs/50789939254), commit `fd03ef1`, on 21 December 2026. 55 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (13,139,924 bytes), `unit-test-results` (20,320 bytes), and `room-schema` (1,126 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. Run [50788011930](https://github.com/mjhr786/voxlocal/actions/runs/50788011930) on `eed5eab` failed `:app:compileDebugKotlin`. Run [50788729696](https://github.com/mjhr786/voxlocal/actions/runs/50788729696) on `26cb8ca` failed `navigationReachesEveryScreen`.
- [x] That run covers legal and illegal transitions, one active speech model, an incompatible abi, deletion of the active row, deletion while the gate is busy, a fixture that cannot be queued or activated, and startup repair. `navigationReachesEveryScreen` passed.
- [x] The owner installed the updated debug APK on the iQOO Neo 6 on 21 December 2026. Two screenshots at 5:08 show Models and Model detail, with Models selected in the bar. Models shows Speech, “Fixture ASR (not a real model)”, “Fixture — not a real model”, “Downloads are not available yet.”, “Transcription is not available yet.”, Language model, “The language model is not available yet.”, and Model detail. Model detail shows the same fixture name and banner, the same two unavailable lines, Size “32 bytes”, License “fixture”, Language “en”, and Memory “Not a real model.”, with Back in the top bar. No Download button, Transcribe button, or polish switch is on either screen. Home, History, and Settings are not in these screenshots. Onboarding is not in these screenshots. The phone identity stays Android 14, Funtouch OS 14, RAM reported as 8 + 8 GB.

At the end of Prompt 4 the manifest had no `INTERNET` permission and no `RECORD_AUDIO` permission. The speech engine was not bound. Startup repair did not enqueue a transfer. A dead transfer was already `Paused` with `ProcessDeath`, which Prompt 5 resumes. The fixture `minimumRamBytes` of 0 and the version `fixture` are not a measurement of the iQOO Neo 6.

## Prompt 5 acceptance

- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50799763469](https://github.com/mjhr786/voxlocal/actions/runs/50799763469), commit `651d30e`, on 21 December 2026. 64 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (13,898,476 bytes), `unit-test-results` (23,508 bytes), and `room-schema` (2,242 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. Run [50797652070](https://github.com/mjhr786/voxlocal/actions/runs/50797652070) on `c0d9547` failed `:app:compileDebugKotlin`. Run [50798607018](https://github.com/mjhr786/voxlocal/actions/runs/50798607018) on `8f5f97e` failed `productionClientRejectsCleartextAndAnHttpRedirect`.
- [x] That run covers a bad checksum that cannot become active, a resumed body hashed from byte 0, a full-body 200 that replaces a partial, a fixture that never opens a socket, low space, a size mismatch that keeps a verified file, cleartext and an http redirect rejected before the next socket, and startup repair that resumes only a non-fixture `Paused` / `ProcessDeath` row.
- [ ] The owner has installed a later debug APK than the Prompt 4 build from Actions run [50789939254](https://github.com/mjhr786/voxlocal/actions/runs/50789939254), commit `fd03ef1`. Kill-and-resume on a phone has not been run.

The Models screen still says “Downloads are not available yet.” There is no Download button. The only catalog row is the speech fixture. Production code does not open a socket for that fixture. No real model URL, size, or SHA-256 was added. OkHttp 5.5.1 and WorkManager 2.12.0 are the pins in the table below. The manifest adds `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, and `POST_NOTIFICATIONS`. It has no `RECORD_AUDIO` permission and no microphone foreground-service type. Cleartext is off. WorkManager’s manifest merge adds `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, and `FOREGROUND_SERVICE`. Those stay. `SystemForegroundService` is merged with type `dataSync`. WorkManager 2.12.0 can throw `InvalidForegroundServiceTypeException` on Android 17 when `setForeground` reports type none (issue tracker 577459420). The test phone is Android 14. The worker catches `SecurityException` and `IllegalStateException`, leaves the partial, and does not start the data-sync service. `ModelDownloadService` returns `START_NOT_STICKY`. `onTimeout` pauses and does not start another data-sync service. At the end of Prompt 5 the speech engine was not bound. `active_polish_model_id` is still absent. History still has no insert.

## Prompt 6 acceptance

- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50807545115](https://github.com/mjhr786/voxlocal/actions/runs/50807545115), commit `09963ec`, on 21 December 2026. 82 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,111,826 bytes), `unit-test-results` (25,534 bytes), and `room-schema` (2,242 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. Run [50806097239](https://github.com/mjhr786/voxlocal/actions/runs/50806097239) on `00f15da` failed `:app:configureCMakeDebug`. Run [50806710511](https://github.com/mjhr786/voxlocal/actions/runs/50806710511) on `9645dc6` built the library and then failed the symbol check on a broken pipe.
- [x] On 21 December 2026 the owner opened the installed debug APK on the iQOO Neo 6, Android 14, Funtouch OS 14, RAM reported as 8 + 8 GB. Settings shows “Speech engine transcribe.cpp 0.6.0”. The native library loaded. The same session’s Home screen showed Could not dictate, No speech model, and “No speech model is loaded.” Cancel and Copy were disabled. The status bar showed a mobile network.
- [ ] Speed is unmeasured. The file is on the phone and in use. On 21 December 2026 Home showed a transcript and the owner said it felt a little slow. The screen had no millisecond figure. Later the same day the owner reported that dictation works in airplane mode and feels fine. That report has no millisecond figure, so it is not a pass or a fail of the 1500 ms target.
- [x] `Docs/adr/007-first-asr-model.md` records the fetched Whisper Small Q8_0 file: 269,751,136 bytes, SHA-256 `9b9c8811bbcc82a7766f0fb0925614bdacb0923b2cc630daeac17108b655b860`, card license Apache-2.0. The row can be downloaded. It is not approved. The 1500 ms stop-to-text figure stays a target.

The speech binding is transcribe.cpp 0.6.0, commit `fcdf11ce393741db1bf7a84c9d3b6d74c6684866`, CPU only, `GGML_NATIVE` off, `armv8-a`. The version string comes from the library. VAD is not in this change. `UnavailableSpeechEngine` stays the test fallback. Production uses one `TranscribeCppEngine` as the speech engine and as the inference gate. Startup loads a model only when one non-fixture Active speech file exists. Settings shows “Speech engine is not loaded.” until the phone loads the library, and then “Speech engine transcribe.cpp” plus the library version. At the end of the Prompt 6 code, transcription stayed unavailable, downloads stayed unavailable, and the manifest had no `RECORD_AUDIO` permission. Later prompts added the microphone and, on 21 December 2026, a downloadable Whisper Small row. That row is not approved. JNI keep rules are in `app/proguard-rules.pro`. Minify stays off. Prompt 13 applies that keep rule when it turns minify on. The workflow timeout is 90 minutes.

## Prompt 7

The in-app recorder is in the repo. After onboarding, Home can ask for the microphone when Microphone is tapped. Models can download Whisper Small. Until that file is downloaded and active, the tap fails with no model loaded and does not open the microphone. The capture path keeps the whole clip. Voice-activity detection is a follow-up. On 21 December 2026 the owner’s Home screen first showed the no-model failure on a mobile network. Later the same day, after the download, Home showed Done, Whisper Small, and the transcript “The response is little bit slow.” The status bar showed Wi-Fi. The owner said that response felt a little slow. No millisecond figure was on the screen. Later the same day the owner reported that dictation works in airplane mode. No new transcript text was pasted with that report. Speed stays unmeasured and stays on Prompt 6.

- [x] Airplane-mode in-app dictation has been seen on a phone. On 21 December 2026 the owner reported that dictation works in airplane mode on the iQOO Neo 6. No new transcript text was pasted, and no millisecond figure was given.
- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50818507137](https://github.com/mjhr786/voxlocal/actions/runs/50818507137), commit `c8a0aaf`, on 21 December 2026. 123 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,214,795 bytes), `unit-test-results` (30,986 bytes), and `room-schema` (2,242 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. Run [50815800327](https://github.com/mjhr786/voxlocal/actions/runs/50815800327) on `1d6101c` failed `:app:compileDebugKotlin`. Run [50816641442](https://github.com/mjhr786/voxlocal/actions/runs/50816641442) on `c8e52f7` failed `:app:compileDebugUnitTestKotlin`. Run [50817435086](https://github.com/mjhr786/voxlocal/actions/runs/50817435086) on `46bf5ee` compiled and then failed `:app:testDebugUnitTest` (123 tests, 12 failures).

## Prompt 8

`AppRecognitionService` and `VoiceInputActivity` are in the repo. The recognition service does not start the microphone service. The resumed panel does. Onboarding opens the system voice-input settings when that page exists. Until Whisper Small is downloaded and active, a listen request fails with no model loaded and does not open the microphone. A keyboard has not returned a transcript. This milestone stays open.

The recognition metadata was checked against the platform contract this app compiles, not against an old sample. `RecognitionService.SERVICE_META_DATA` is `android.speech`. `SERVICE_INTERFACE` is `android.speech.RecognitionService`. The system parser accepts a root tag of `recognition-service` and rejects a different root. The styleable attributes in that tag are `settingsActivity` and `selectableAsDefault`. `selectableAsDefault` has existed since API 31 and defaults to true. This app sets it true and points settings at `MainActivity`. `onTriggerModelDownload` has three overloads: one added in API 33, and two added in API 34. Each returns without starting the downloader. The listener overload reports `ERROR_CLIENT`.

- [ ] Text from this app has landed in another app from a non-Gboard voice button.
- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50827244224](https://github.com/mjhr786/voxlocal/actions/runs/50827244224), commit `eb34aeb`, on 21 December 2026. 132 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,240,425 bytes), `unit-test-results` (32,327 bytes), and `room-schema` (2,242 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported.

## Prompt 9

`VoiceInputMethodService` is a voice-only input method. It has no key rows. The start tap can refuse a hidden field, then starts `VoiceInputActivity`. That resumed activity starts the microphone. The input method does not. After the transcript is stored, the panel finishes, and only then does the app wait up to 3000 ms for the input method to be shown again. `commitText` runs only on that later connection, and only when the field is not hidden. A hidden field, a rejected commit, or a missed show keeps the history row and offers copy. The wait is not armed before the panel finishes. Hiding the input method while the panel opens does not end the session. Onboarding can open keyboard settings. The Gboard sentence stays an expectation. History already offers copy. The phone check has not been run.

- [ ] A notes field shows text from this voice input after the panel finishes and the input method is shown again.
- [x] `./gradlew :app:assembleDebug :app:testDebugUnitTest` passed on Actions run [50848071403](https://github.com/mjhr786/voxlocal/actions/runs/50848071403), commit `56cd689`, on 21 December 2026. 142 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,299,917 bytes), `unit-test-results` (34,792 bytes), and `room-schema` (2,242 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. The phone has not installed this build.

## Prompt 10

Section 8 was checked against the current source. History and model files stay out of cloud backup and device transfer. Cleartext stays off. A release log cannot carry a transcript or a recording. Deleting a model removes the final file, the partial, and a leftover replace copy. A failed download deletes the partial and does not replace a verified file. Cancel, audio-focus loss, and destruction of the recording service stop the microphone. A duck does not. The manifest requests the six baseline permissions and does not add one for the microphone hand-off. WorkManager 2.12.0 still merges wake lock, network state, boot completed, and foreground service for an unfinished download. Minify stays off. The JNI keep rule in `app/proguard-rules.pro` is applied when Prompt 13 turns minify on. [Privacy.md](Privacy.md) states what stays on the phone, what the network is for, and which permissions exist.

- [x] `Docs/Privacy.md` has a checklist with file references.
- [ ] `./gradlew :app:assembleDebug :app:testDebugUnitTest` has not been recorded for this change.

## Whisper Small download

Models can download the pinned Whisper Small Q8_0 file. A finished check activates the row. A failed check does not. Run [50834484392](https://github.com/mjhr786/voxlocal/actions/runs/50834484392) on `79e61ab` compiled and then failed two unit tests. Run [50835692036](https://github.com/mjhr786/voxlocal/actions/runs/50835692036) on `5929b6b` passed on 21 December 2026. 136 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,274,406 bytes), `unit-test-results` (33,597 bytes), and `room-schema` (2,242 bytes). Robolectric ran at SDK 35. `targetSdk` stayed 36. `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. Actions did not download the file. On 21 December 2026 the phone did download it and showed it in use. Home then returned one transcript over Wi-Fi. The owner said that response felt a little slow. Later the same day the owner reported that dictation works in airplane mode. No millisecond figure was recorded. The row is not approved. Milestone 7’s airplane check is met. Milestones 6 and 8 stay open.

The decode path after that report still loads this same file. It does not ask the engine for segment timestamps, it keeps the engine session until unload, and it pins the speech thread to the fast CPU cluster when sysfs names that cluster. A debug log records speech milliseconds and audio milliseconds, not the transcript. That is not a measured real-time factor. If a later short clip misses 1500 ms, or is slower than the audio, the next measurement is Whisper Base and then Whisper Tiny on this phone. The family does not change in that step. Actions run [50842116769](https://github.com/mjhr786/voxlocal/actions/runs/50842116769) on commit `159f779` passed on 21 December 2026. 136 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,277,401 bytes), `unit-test-results` (33,494 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. The phone has not retried this build.

## MVP acceptance

A green compile does not check these. A row is passed only with a date and, where the check is on a phone, the phone’s identity.

- [x] 1. A phone can install the debug or release APK. Passed 21 December 2026 on the iQOO Neo 6, Android 14, Funtouch OS 14, RAM reported as 8 + 8 GB. The first debug APK opened to VoxLocal and the tagline. A later screenshot of the Prompt 3 update shows Home: Idle, no speech model, and the unavailable download and transcription lines. Screenshots of the Prompt 4 update show the speech fixture on Models and Model detail: size 32 bytes, license fixture, language en, and memory “Not a real model.”
- [ ] 2. The user can grant the microphone permission and select the voice-input provider from in-app instructions.
- [ ] 3. The app can download the one pinned speech model, verify it, activate it, and delete it.
- [x] 4. With the network off, an in-app recording produces text. Passed 21 December 2026. The owner reported that in-app dictation works in airplane mode on the iQOO Neo 6, Android 14, Funtouch OS 14. No new transcript text was pasted with that report, and no millisecond figure was given.
- [ ] 5. A keyboard that uses Android speech recognition, or our voice keyboard, inserts that text into another app’s field.
- [ ] 6. Gboard’s limitation is stated in the UI if the device test still shows it.
- [ ] 7. Cancel inserts nothing. Stop keeps text even if insertion fails.
- [ ] 8. History survives leaving the app, and deleting history removes the rows.
- [x] 9. Unit tests pass in Actions, and the 16 KB check passes if native code is present. Passed 21 December 2026 on Actions run [50848071403](https://github.com/mjhr786/voxlocal/actions/runs/50848071403), commit `56cd689`. 142 tests, 0 failures, 0 skipped. `llvm-readelf` reported `LOAD` alignment `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. The warm-session build passed on run [50842116769](https://github.com/mjhr786/voxlocal/actions/runs/50842116769), commit `159f779`, with 136 tests, 0 failures, and 0 skipped. The download build passed on run [50835692036](https://github.com/mjhr786/voxlocal/actions/runs/50835692036), commit `5929b6b`, with 136 tests, 0 failures, and 0 skipped. The Prompt 8 build passed on run [50827244224](https://github.com/mjhr786/voxlocal/actions/runs/50827244224), commit `eb34aeb`, with 132 tests, 0 failures, and 0 skipped. The Prompt 7 build passed on run [50818507137](https://github.com/mjhr786/voxlocal/actions/runs/50818507137), commit `c8a0aaf`, with 123 tests, 0 failures, and 0 skipped.
- [ ] 10. No cloud inference, account, or backend is required.
- [ ] 11. Every successful transcript runs the polish stage. Delivered text is the deterministic cleanup until Prompt 12 accepts a language model. A model that does not fit beside speech, or that misses the polish deadline, is rejected in an ADR. Dictation still delivers the deterministic text. There is no cloud polish.

## Commands

| Command | Result |
| --- | --- |
| `./gradlew :app:assembleDebug :app:testDebugUnitTest` | Passed for the voice input method on Actions run [50848071403](https://github.com/mjhr786/voxlocal/actions/runs/50848071403), commit `56cd689`, on 21 December 2026. 142 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,299,917 bytes), `unit-test-results` (34,792 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. Robolectric SDK 35. `targetSdk` stayed 36. The phone has not installed this build. Passed for the warm Whisper session on Actions run [50842116769](https://github.com/mjhr786/voxlocal/actions/runs/50842116769), commit `159f779`, on 21 December 2026. 136 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,277,401 bytes), `unit-test-results` (33,494 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed: every packaged `arm64-v8a` `LOAD` alignment was `0x4000`, `zipalign -c -P 16` passed, and `Java_app_voxlocal_engine_NativeBridge_nativeVersion` is exported. Robolectric SDK 35. `targetSdk` stayed 36. The phone has not retried this build. Passed for the Whisper Small download on Actions run [50835692036](https://github.com/mjhr786/voxlocal/actions/runs/50835692036), commit `5929b6b`, on 21 December 2026. 136 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,274,406 bytes), `unit-test-results` (33,597 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed, including `zipalign -c -P 16`. Robolectric SDK 35. `targetSdk` stayed 36. Run [50834484392](https://github.com/mjhr786/voxlocal/actions/runs/50834484392) on `79e61ab` compiled and then failed two unit tests. Passed for Prompt 8 on Actions run [50827244224](https://github.com/mjhr786/voxlocal/actions/runs/50827244224), commit `eb34aeb`, on 21 December 2026. 132 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,240,425 bytes), `unit-test-results` (32,327 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed, including `zipalign -c -P 16`. Robolectric SDK 35. `targetSdk` stayed 36. The Prompt 7 build passed on Actions run [50818507137](https://github.com/mjhr786/voxlocal/actions/runs/50818507137), commit `c8a0aaf`, on 21 December 2026. 123 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,214,795 bytes), `unit-test-results` (30,986 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed, including `zipalign -c -P 16`. Robolectric SDK 35. `targetSdk` stayed 36. The Prompt 6 build passed on Actions run [50807545115](https://github.com/mjhr786/voxlocal/actions/runs/50807545115), commit `09963ec`, on 21 December 2026. 82 tests, 0 failures, 0 skipped. Artifacts: `debug-apk` (16,111,826 bytes), `unit-test-results` (25,534 bytes), and `room-schema` (2,242 bytes). `tools/check_elf_alignment.sh` passed, including `zipalign -c -P 16`. Robolectric SDK 35. `targetSdk` stayed 36. The Prompt 5 downloader passed on run [50799763469](https://github.com/mjhr786/voxlocal/actions/runs/50799763469), commit `651d30e`, artifact `debug-apk` 13,898,476 bytes, 64 tests. The Prompt 4 catalog passed on run [50789939254](https://github.com/mjhr786/voxlocal/actions/runs/50789939254), commit `fd03ef1`, artifact `debug-apk` 13,139,924 bytes. The Prompt 3 screens passed on run [50780170917](https://github.com/mjhr786/voxlocal/actions/runs/50780170917), commit `83cdf72`, artifact `debug-apk` 12,817,798 bytes. The Prompt 2 shell passed on run [50768311324](https://github.com/mjhr786/voxlocal/actions/runs/50768311324), commit `26c0f36`, artifact `debug-apk` 11,600,613 bytes. The Windows PC has no Java, so the command has not been run there. |

## Pinned versions

Checked 21 December 2026. The catalog is `gradle/libs.versions.toml`.

| Pin | Value | License | Source |
| --- | --- | --- | --- |
| Android Gradle Plugin | 9.5.3 | Apache-2.0 | Current stable 9.5 patch on the Android Gradle plugin API page, 17 December 2026. 9.6 is still a release candidate and is not used. |
| Gradle | 9.6.0 | Apache-2.0 | AGP 9.5 release notes: minimum and default Gradle. |
| JDK | Temurin 17 | GPLv2 with Classpath Exception | AGP 9.5 release notes: JDK 17 minimum and default. |
| compileSdk | 37.2 (`compileSdk` 37, `compileSdkMinor` 2) | — | Owner accepted compile SDK 37 on 21 December 2026. Actions run 1 showed Compose 1.13.1 requires 37.1 or newer. The Gradle message names 37.2. AGP 9.5.3 is above the 9.4.0 minimum for API 37.2 on the AGP page updated 17 December 2026. |
| targetSdk | 36 | — | Unchanged. Play’s target API page, 16 December 2026, requires 36 or higher for a new phone app. |
| minSdk | 29 | — | Baseline. |
| NDK | 30.0.16248370 (r30 LTS) | Apache-2.0 | NDK downloads page, 9 December 2026, latest LTS. r31 is a beta. 16 KB alignment by default began in r28. Actions run [50807545115](https://github.com/mjhr786/voxlocal/actions/runs/50807545115) confirmed `LOAD` alignment `0x4000` with `llvm-readelf`. Actions run [50818507137](https://github.com/mjhr786/voxlocal/actions/runs/50818507137) confirmed the same alignment. Actions run [50827244224](https://github.com/mjhr786/voxlocal/actions/runs/50827244224) confirmed the same alignment. |
| Build-tools | 36.0.0 | — | AGP 9.5 release notes: minimum and default. |
| Platform | `platforms/android-37.2` | — | Actions run 1 installed `platforms/android-37.0` and Gradle rejected it. `platforms/android-37` is not a package. |
| Command-line tools | 15859902 | — | `commandlinetools-linux-15859902_latest.zip` returned HTTP 200 on 21 December 2026. |
| Kotlin | 2.5.0 | Apache-2.0 | JetBrains, 2 December 2026. The Compose compiler plugin declares this version. AGP 9.0 through 9.5 aligns its built-in Kotlin to a Compose plugin of 2.2.10 or higher. The `kotlin-android` plugin is not applied. |
| Compose BOM | 2026.12.00 | Apache-2.0 | Compose setup guide, 16 December 2026. |
| activity-compose | 1.13.1 | Apache-2.0 | Activity release notes, stable, 18 December 2026. |
| JUnit | 4.13.2 | EPL-1.0 | Unit test only. |
| Navigation Compose | 2.10.2 | Apache-2.0 | Navigation release notes, 23 September 2026, stable. This is the NavHost library. Navigation 3 is a different API and is not used. |
| Lifecycle | 2.11.1 | Apache-2.0 | Lifecycle release notes, 16 December 2026, stable. 2.12.0-rc01 is not used. |
| DataStore | 1.3.0 | Apache-2.0 | DataStore release notes, 21 October 2026, stable. 1.4.0-alpha01 is not used. |
| kotlinx.coroutines | 1.11.0 | Apache-2.0 | GitHub release, 8 May 2026, latest stable. 1.12.0-rc01 is not used. |
| Robolectric | 4.18.1 | MIT | Maven, 19 November 2026, latest stable. Shell tests run at SDK 35 because SDK 36 and newer need JDK 21, and Actions uses Temurin 17. |
| Compose UI test | BOM 2026.12.00 | Apache-2.0 | `ui-test-junit4` and `ui-test-manifest` follow the Compose BOM. |
| KSP | 2.3.16 | Apache-2.0 | GitHub releases, 16 December 2026, latest stable. Kotlin’s compatibility table still lists 2.3.15 with Kotlin 2.5.0. 2.3.16 is the newer stable and fixes the KSP task dependency when AGP’s built-in Kotlin is used and the `kotlin-android` plugin is not applied. KSP is a build tool. It is not in the APK and it is not in the settings license list. |
| Room | 2.8.5 | Apache-2.0 | Room release notes, 9 September 2026, latest stable of `androidx.room`. Room 3.0.3 is the `androidx.room3` line and is not used. `room-ktx` is not a dependency. The compiler runs through KSP. |
| OkHttp | 5.5.1 | Apache-2.0 | Maven Central, 22 October 2026, latest stable. 4.12.1 is not used. The test server is `mockwebserver3` 5.5.1, test only. `okhttp-tls` 5.5.1 is test only. |
| WorkManager | 2.12.0 | Apache-2.0 | WorkManager release notes, 23 September 2026, latest stable. Not expedited. The unattended job requires a connected network. |
| transcribe.cpp | 0.6.0 (`fcdf11ce393741db1bf7a84c9d3b6d74c6684866`) | MIT | Source tarball pinned in `app/src/main/cpp/CMakeLists.txt`. ggml is the vendored tree in that tarball, upstream commit `2ca32666e16586ff4e8008b8c92f2e534b8e4f51`, also MIT. CPU only. No model file. |

`active_model_id` is the DataStore cache of the Room speech row. `active_polish_model_id` is still absent. The speech engine is bound, and no speech file is resident. Startup repair pauses a dead transfer and enqueues unattended work for a non-fixture `Paused` / `ProcessDeath` row. A user pause is not resumed. The manifest has `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, and `RECORD_AUDIO`. `RecorderService` is not exported and its foreground type is microphone. The download service stays `dataSync`. No speech model file is resident, so a microphone tap fails with no model loaded and does not open the microphone. Prompt 7 records the whole clip. Voice-activity detection is a follow-up. The owner reported on 21 December 2026 that in-app dictation works in airplane mode, so that milestone’s phone check is met. No millisecond figure was given. Actions run 50818507137 recorded the Prompt 7 build and the 16 KB check. System voice input is in the repo. The recognition service does not start the microphone service. A keyboard has not returned a transcript, and that milestone stays open. Actions run 50827244224 recorded the Prompt 8 build and the 16 KB check. The fixture `minimumRamBytes` of 0 and the version `fixture` are not a measurement of the iQOO Neo 6. Room schema version 1 from the Prompt 4 compile is committed at `app/schemas/debug/app.voxlocal.data.db.AppDatabase/1.json`. The digest on the fixture is a sentinel of 64 `f` characters, not a model-card checksum. Whisper Small Q8_0 is the one real speech row. Its URL, size, and SHA-256 are in `Docs/adr/007-first-asr-model.md`. The file is not in Git and Actions does not download it. It is not approved. Actions run 50835692036 on `5929b6b` built the download. 136 tests passed, and the 16 KB check passed. The phone downloaded the file on 21 December 2026 and showed it in use. Home returned one Wi-Fi transcript, and the owner said it felt a little slow. Later the same day the owner reported that dictation works in airplane mode. No millisecond figure was recorded. The phone loaded the library on 21 December 2026. Settings shows “Speech engine transcribe.cpp 0.6.0”. Speed is unmeasured. The speech file is resident after the phone downloads it and the row becomes active. Actions run 50842116769 on `159f779` built the warm session. 136 tests passed, and the 16 KB check passed. The phone has not retried that build. The voice input method is in the repo. It does not start the microphone service. Actions run 50848071403 on `56cd689` built it. 142 tests passed, and the 16 KB check passed. The phone has not installed that build. A notes field has not shown text from that input method. Prompt 10 checked backup, cleartext, logging, model delete, and the recording lifecycle. Minify stays off, and the JNI keep rule is applied when Prompt 13 turns minify on. Actions has not recorded that privacy pass.

## Challenges

### compileSdk 37.2, required by the first Actions build

The baseline originally pinned `compileSdk` 36. The owner accepted compile SDK 37 on 21 December 2026, and `targetSdk` stayed 36. Actions run 1 installed `platforms/android-37.0`. `:app:checkDebugAarMetadata` then failed six times: `androidx.compose` 1.13.1 artifacts from BOM `2026.12.00` require compile SDK 37.1 or newer. The task named 37.2 as the example. AGP 9.4.0 is the minimum that supports API 37.2, and this project uses AGP 9.5.3. `compileSdkMinor` is 2. `targetSdk` stays 36. That does not opt the app into Android 17 runtime behavior.

### Command-line SDK install

Command-line tools 15859902 deprecates `sdkmanager`. The install script uses `android sdk install`. Actions run 2 requested `platforms/android-37.2` and `:app:checkDebugAarMetadata` passed, so that platform satisfies Compose 1.13.1. `targetSdk` stays 36.

### Downloadable speech file before the phone measurement

The implementation plan said not to add a non-fixture catalog row until a phone measurement was written down. The baseline says not to call the model approved until that measurement, and Prompt 7 says to ship the pinned file through the downloader. The owner required the download through the app before a phone test can exist. The row is downloadable and is not approved. Speed stays unmeasured. Milestone 7’s airplane check is met. Milestones 6 and 8 stay open. Actions run 50848071403 passed the voice input method build. Milestone 9’s notes-field check has not been run.

No other settled decision is challenged. iOS, Kotlin Multiplatform, an Accessibility Service, a cloud model, and a floating bubble stay out.
