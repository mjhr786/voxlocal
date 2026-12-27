# VoxLocal — Android implementation plan

| Field | Value |
| --- | --- |
| Author | Principal architect |
| Date | 21 December 2026 |
| Status | Updated 21 December 2026 for the on-device polish pipeline. Ready to implement |
| Baseline | [Docs/InitialAnalysis.md](InitialAnalysis.md), reviewed 21 December 2026 |
| Repository on that date | `Docs/InitialAnalysis.md` only. No application code, Gradle build, or CI exists yet. Paths below are files this plan tells later pull requests to create. They are not in the tree today. |

This plan expands the baseline into work a coding agent can merge one pull request at a time. It does not reopen settled decisions. If this plan and the baseline ever disagree, the baseline wins: stop, write the contradiction in `Docs/Status.md`, and do not quietly redesign the app.

The display name is **VoxLocal**. The tagline is **Voice AI. Completely on-device.** The launcher label is the name only. Onboarding and About show the tagline. The tagline means the speech model and the polish model run on the phone. It does not add a chatbot, a cloud model, or an account. The repository directory may still be named LocalVoiceToText. User-facing strings use VoxLocal.

The `applicationId` and the Kotlin namespace are **`app.voxlocal`**. The owner has no domain, and this id is the one to ship. Do not invent a different id in a pull request. Models live under `noBackupFilesDir` and history lives in `lvt.db` for this id. Changing it later is a new install, not an upgrade, and those files do not move.

The app license is **MIT**. The owner chose it on 21 December 2026. Prompt 13 adds the root `LICENSE` file. The app license does not license model weights.

The first speech model to measure is **OpenAI Whisper Small**, the multilingual model usually called whisper-small, not whisper-small.en. The engine stays `transcribe.cpp`. The exact GGUF file, URL, byte size, and SHA-256 are written only after that file is fetched and measured. Do not invent them here.

The test device is the owner’s personal phone. Sideload, microphone, insertion, and speed use that phone. The checklist copies the marketing name, Android version, and RAM from the device. Do not invent them. The build is `arm64-v8a` only.

This app is not Handy. Do not use that product’s name, logo, icon, or brand assets in the application, store listing, or launcher. The baseline document may name Handy as the behavior reference. Application source and user-facing strings must not. Do not import code from the third-party notune Android transcribe app. It is behavior prior art only (`RecognitionService`, `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, an optional voice input method, NDK r28, a `transcribe.cpp` JNI boundary).

---

## Overview

VoxLocal is a private, on-device Android dictation app. The user speaks in the app they were already writing in. Finished text appears in that field. The speech model and a text-polish stage both run on the phone. After the speech model is installed, dictation works with the network off. The polish language model is added only after it is measured beside the speech model. There is no cloud AI, no account, no analytics SDK, and no application backend.

Wispr Flow is the behavior bar: speak naturally, get cleaned text, and do not wait. Wispr reaches that bar with cloud GPUs. This plan does not copy the cloud. On 27 December 2026 the owner added a floating button that keeps the current keyboard. Handy is the on-device speech reference. Handy’s own cleanup is an experimental HTTP call. VoxLocal’s cleanup is in-process.

The implementation is one Kotlin app module. Jetpack Compose Material 3 draws the screens. Business rules live in a `domain` package that does not import Android types. A `speech` package owns the Android components that record and insert text. A `data` package owns settings, history, the model catalog, and downloads. A small JNI boundary loads one GGUF speech engine, `transcribe.cpp`, after a spike proves the Android build. `sherpa-onnx` is attempted only if that spike fails compile, load, or 16 KB alignment, and only in a later reviewed change. One engine ships.

Text reaches other apps in a fixed order. A `RecognitionService` serves keyboards that call `SpeechRecognizer`. An exported recognize-speech activity serves `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`. A minimal voice input method inserts with `InputConnection.commitText()` when the user has switched to it. A floating button, added on 27 December 2026, places text in the focused field while the current keyboard stays. The clipboard is a copy action, not the design. The in-app microphone is the first end-to-end proof and is not blocked by system insertion.

---

## Background & Motivation

### What exists today

The repository contains the architecture baseline and nothing else. There is no Gradle wrapper, no manifest, no Kotlin source, and no pinned model. The Windows PC is not the build machine. GitHub Codespaces (Linux, bash) and GitHub Actions are. Day-to-day phone installs are debug APKs downloaded in the phone’s browser. An AAB is not a sideload format.

### Why this shape

Android does not let an ordinary app type into whatever field is focused. Handy on the desktop pastes into the focused field. The Android equivalent is the platform speech-provider path, plus a thin voice keyboard for keyboards that never call that path. Gboard is expected not to delegate to a third-party recognizer. That expectation is not a measured fact until the device checklist says so, and it must not be written as permanent in the user guide before that confirmation.

A full typing keyboard, a global hotkey, and a programmatic keyboard switch stay out of scope. The floating button is the 27 December 2026 decision. Its Accessibility service places text and does not capture keys or perform gestures.

The speech runtime has to match the model family. `transcribe.cpp` (MIT, [handy-computer/transcribe.cpp](https://github.com/handy-computer/transcribe.cpp)) runs GGUF files and vendors Silero, so voice-activity detection does not need a second ONNX Runtime. `whisper.cpp` runs Whisper only. The polish language model is a separate runtime, `llama.cpp`, spiked only in Prompt 12. It is not loaded by unloading the speech model. Until a phone measurement says both fit, only the speech model is resident and polish is deterministic.

### Android notes for an engineer who knows .NET

- An **Activity** is a screen with a lifecycle. `MainActivity` is the app. `VoiceInputActivity` is a short-lived panel started by other apps.
- A **Service** has no screen. A **foreground service** is the supported way to keep work alive while the user can see a notification. The microphone service and the download service are two different foreground types. They are not `Task` / `BackgroundService` in the .NET sense, and they are not WorkManager jobs.
- A **RecognitionService** is a system plugin. Keyboards bind to it with `SpeechRecognizer`. The keyboard, not our process, inserts the text we return.
- An **InputMethodService** is a keyboard component. It is only active when the user selects it. `commitText` types into the focused field of that keyboard only.
- **Room** is SQLite plus a compile-time DAO, closer to EF Core than to a document store. **DataStore** is a small preferences file, closer to a typed `appsettings` section than to a database.
- **Coroutines** are async/await. **Flow** is a cold or hot async sequence. **JNI** is P/Invoke into a shared library we build with the NDK.
- **Gradle** `:app` is the single project in the solution until a later spike has a concrete reason to split a native module.

---

## Goals & Non-Goals

### Goals (MVP)

The MVP is complete only when all eleven checks in section 10 of the baseline are true:

1. A phone can install the debug or release APK.
2. The user can grant the microphone permission and select the voice-input provider from in-app instructions.
3. The app can download the one pinned speech model, verify it, activate it, and delete it.
4. With the network off, an in-app recording produces text.
5. A keyboard that uses Android speech recognition, or our voice keyboard, inserts that text into another app’s field.
6. Gboard’s limitation is stated in the UI if the device test still shows it.
7. Cancel inserts nothing. Stop keeps text even if insertion fails.
8. History survives leaving the app, and deleting history removes the rows.
9. Unit tests pass in Actions, and the 16 KB check passes if native code is present.
10. No cloud inference, account, or backend is required.
11. Every successful transcript runs the polish stage. Delivered text is the deterministic cleanup until Prompt 12 accepts a language model. A model that does not fit beside the speech model, or that misses the polish deadline, is rejected in an ADR. Dictation still delivers the deterministic text.

Engineering goals that sit under those checks:

- One composition root, constructor injection, no Hilt.
- Domain state machines that unit tests can exhaust without a device or a model file.
- The speech model stays resident across utterances. The polish model is resident only after the combined phone measurement. One speech inference at a time, and one polish inference at a time. The hot path never unloads one to load the other.
- The domain speech port is a session opened when recording starts. The first native call may still transcribe the whole buffer inside `finish()`. Callers do not depend on a one-shot function, so chunked transcription later is not a new architecture.
- Temporary audio deleted after success, failure, and cancel. History stores the transcript and the delivered text, not audio.
- Downloads that survive process death, never promote a bad checksum, and never use cleartext.
- Stop-to-text target, not a measurement: 1500 ms for a short utterance on the owner’s phone, airplane mode, models already warm. `POLISH_DEADLINE_MS` is 2000. It is a hang cap, not permission to spend two seconds, and not a benchmark. If speech has already used the 1500 ms budget, skip the language model.

### Non-goals

Permanent, from the baseline:

- Hosted API, account, subscription, telemetry SDK, or uploading audio, transcripts, or contacts.
- Keystroke capture, gestures, or password-field reading through the Accessibility service. Global hotkey, programmatic IME switch, and continuous background recording.
- A general-purpose keyboard (QWERTY, autocorrect, swipe, multilingual layouts).
- Bundled model weights in Git or in the debug APK.
- iOS, desktop, and shared Kotlin Multiplatform code.
- `whisper.cpp` as a dependency. `llama.cpp` before Prompt 12.
- A second engine beside the one that won the spike.
- Arbitrary user-entered model URLs.
- Certificate pinning.
- Emulator tests as a merge gate. A nightly emulator job is optional later and is not part of these PRs.
- Automatic Play publishing.

Not in the speech-loop pull requests, and not a reason to add a second pipeline later:

- The llama.cpp polish model (Prompt 12, after the speech checks). The polish port, the `Polishing` state, and the history columns are in the earlier pull requests.
- Extra catalog models, custom dictionary words, live partial text, chunked transcription while the user is still speaking, Vulkan, file transcription, Quick Settings tile, history search and export, clipboard restore of the user’s previous clip.

Deterministic polish is in the first transcript: trim, collapse internal whitespace, and an optional trailing space. No grammar rewrite and no translation until the measured language model, and that model still may not add facts or answer the user.

---

## Proposed Design

### Package and class map

One Gradle module, `:app`, until the native spike proves that configuring CMake inside `:app` makes every Kotlin change pay a native configure. The default is to stay in `:app`. Splitting an `:engine` module is allowed only in the spike PR, and only with that reason written in the ADR. Do not start with multiple modules.

Namespace and `applicationId`: `app.voxlocal`.

```
app.voxlocal
  VoxLocalApp                 Application subclass; owns AppGraph
  AppGraph                      composition root; constructor wiring only
  PermissionNavigator           implemented here so speech does not depend on ui

app.voxlocal.ui
  AppNavHost
  theme/Theme.kt
  onboarding/OnboardingScreen.kt, OnboardingViewModel.kt
  home/HomeScreen.kt, HomeViewModel.kt
  models/ModelsScreen.kt, ModelsViewModel.kt
  models/ModelDetailScreen.kt, ModelDetailViewModel.kt
  history/HistoryScreen.kt, HistoryDetailScreen.kt, HistoryViewModel.kt
  settings/SettingsScreen.kt, SettingsViewModel.kt

app.voxlocal.domain
  model/ModelId.kt, CatalogEntry.kt, ModelSnapshot.kt, ModelFormat.kt
  model/DownloadState.kt, DownloadEvent.kt, DownloadStateMachine.kt
  model/ActivationPolicy.kt, DeletePolicy.kt
  audio/Pcm16Mono.kt, PcmFrame.kt, PcmResampler.kt, DurationCap.kt
  text/TranscriptCleanup.kt, TextPolish.kt, DeterministicPolish.kt
  session/SessionState.kt, SessionEvent.kt, SessionReducer.kt
  session/SessionOrigin.kt, InsertionOutcome.kt, InsertionPlan.kt
  session/DictationCoordinator.kt          interface
  engine/SpeechRecognitionEngine.kt, SpeechSession.kt
  history/HistoryRepository.kt, HistoryEntry.kt
  download/DownloadCoordinator.kt          interface
  settings/SettingsRepository.kt, Settings.kt

app.voxlocal.data
  db/AppDatabase.kt, DownloadJobEntity.kt, HistoryEntity.kt, Daos
  settings/DataStoreSettingsRepository.kt
  catalog/FixtureCatalog.kt, RoomModelRepository.kt
  download/OkHttpDownloadClient.kt, DownloadExecutor.kt
  download/ModelDownloadService.kt, DownloadResumeWorker.kt
  files/ModelStore.kt, AudioCache.kt

app.voxlocal.engine
  UnavailableSpeechEngine.kt               until the spike replaces the binding
  TranscribeCppEngine.kt                   spike and after
  NativeBridge.kt                          JNI declarations only
  UnavailableTextPolish.kt                 binds DeterministicPolish until Prompt 12
  LlamaCppPolish.kt                        Prompt 12 only

app.voxlocal.speech
  RecorderService.kt                       microphone foreground service
  AudioCapture.kt                          AudioRecord reader
  AudioFocus.kt
  AppRecognitionService.kt
  VoiceInputActivity.kt
  VoiceInputMethodService.kt
  ImeComposeLifecycle.kt
  InputSensitivity.kt
```

Dependency rule, enforced by review and by the CI greps in the test plan:

| Package | May import | Must not import |
| --- | --- | --- |
| `domain` | Kotlin, coroutines, `java.security` only inside tests | `android.*`, `androidx.*`, OkHttp, Room, the engine |
| `ui` | `domain`, Compose, Android UI | `data`, `engine`, `speech` |
| `data` | `domain`, Room, DataStore, OkHttp, WorkManager, Android | `speech`, `ui`, `engine` |
| `engine` | `domain`, JNI, Android only as required to load a library | `ui`, `speech`, OkHttp |
| `speech` | `domain`, Android framework, Compose UI primitives (`androidx.compose.*`, and the lifecycle classes needed to host a `ComposeView` in the IME) | `app.voxlocal.ui` screens, Room, OkHttp, the `data` package |
| app root | all of the above | business rules |

`speech` may build the IME’s Compose panel. It must not import a screen or view model from `ui`. It starts the permission screen through `PermissionNavigator`, implemented in the app root. A CI grep fails the build if `speech` imports `app.voxlocal.ui`.

`AppGraph` is created once in `VoxLocalApp.onCreate` and exposed as `val appGraph`. View models are constructed with an explicit `ViewModelProvider.Factory` that closes over the graph. No service locator inside Compose. No Hilt, Koin, or Dagger in the MVP. If a later reader cannot follow the root because it has grown past a single screen of wiring, stop and write an ADR. Do not add a DI framework in an MVP pull request.

Until the spike merges, `AppGraph` binds `UnavailableSpeechEngine`. That implementation returns `TranscriptResult.Failure(EngineError.Unavailable)` and never touches the network or a native library.

### Component architecture

```mermaid
flowchart TD
  subgraph uiPack [ui]
    Main[MainActivity plus Compose]
  end
  subgraph speechPack [speech]
    Rec[AppRecognitionService]
    Panel[VoiceInputActivity]
    Ime[VoiceInputMethodService]
    Mic[RecorderService]
  end
  subgraph domainPack [domain]
    Red[SessionReducer]
    Pol[ActivationPolicy and DownloadStateMachine]
    EngPort[SpeechRecognitionEngine]
  end
  subgraph dataPack [data]
    Room[(Room)]
    Store[DataStore]
    Http[OkHttp download client]
    Dl[ModelDownloadService]
  end
  subgraph enginePack [engine]
    Jni[NativeBridge]
    So[libtranscribe JNI]
  end
  Main --> Red
  Rec --> Red
  Panel --> Red
  Ime --> Red
  Red --> Mic
  Mic --> EngPort
  EngPort --> Jni
  Jni --> So
  Main --> Pol
  Pol --> Room
  Pol --> Store
  Dl --> Http
  Dl --> Room
```

Process model: one application process. The input method, the recognition service, and the activities share that process by default. Do not set `android:process`. A second process would load a second copy of the model and break the one-resident-model rule.

`RecorderService` is the only class allowed to construct an `AudioRecord`. Other components send session commands to the process-wide coordinator. The service returns `START_NOT_STICKY`. If the process is killed, recording does not restart by itself. The next process start deletes leftover PCM. A dictation starts only after a new user action. Only a resumed activity may call `startForegroundService` for this service. `AppRecognitionService` and `VoiceInputMethodService` do not. The hand-off is specified under “Microphone start sequence.”

### Insertion paths

```mermaid
flowchart TD
  mic[User asks to dictate]
  mic --> pathA[Keyboard calls SpeechRecognizer]
  mic --> pathB[Caller sends RECOGNIZE_SPEECH]
  mic --> pathC[User switches to our voice input]
  mic --> pathD[Mic button on Home]
  pathA --> panel[VoiceInputActivity resumed]
  pathB --> panel
  pathC --> panel
  pathD --> home[MainActivity already resumed]
  panel --> fg[Activity starts RecorderService]
  home --> fg
  fg --> session[DictationCoordinator]
  session --> pipe[Record then resample then transcribe then persist]
  pipe --> back[Callback.results or setResult or commitText or Home]
  back --> clip[On failure: history row plus copy action]
```

Gboard is expected to ignore paths A and B. The UI says that as an expectation. The device checklist either confirms it or contradicts it. Only a passed checklist row may harden the wording into “Gboard does not use this app’s voice recognition.”

What we will not add in any MVP PR: `InputMethodManager.switchToLastInputMethod` or any other programmatic IME switch, a global key listener, or recording that starts because the screen turned on. The floating button the owner added on 27 December 2026 uses `SYSTEM_ALERT_WINDOW` and an `AccessibilityService`. That service does not capture keys, does not perform gestures, and does not insert into a password field. The microphone for it still starts from a resumed activity.

### Session state machine

`SessionReducer` is a pure function: `(SessionState, SessionEvent) -> SessionStep`. `SessionStep` is the next state plus a list of effects. The coordinator in `speech` performs effects. Tests assert transitions without Robolectric.

States:

| State | Meaning |
| --- | --- |
| `Idle` | No capture, no inference |
| `Starting` | Foreground service and audio focus are coming up |
| `Recording` | Mic is open, user can stop or cancel |
| `Stopping` | Capture is closed; about to accept or reject the clip |
| `Transcribing` | Resample if still required, then `finish()` on the speech session that was opened when recording started |
| `Polishing` | Deterministic polish, or the resident language model with a deadline. Failure still has text |
| `Persisting` | Room write of the transcript and the delivered text, before insertion |
| `Inserting` | Deliver to the caller, the input connection, or the home screen |
| `Completed` | Terminal. Text was kept |
| `Cancelled` | Terminal. Nothing inserted, no history row |
| `Failed` | Terminal. No invented text |

Origins: `InApp`, `RecognitionService`, `RecognizeSpeechActivity`, `VoiceIme`.

Effects: `StartForegroundMic`, `OpenPermissionScreen`, `CloseCapture`, `ReleaseMic`, `DiscardAudio`, `ResampleAndInfer`, `PolishTranscript`, `DropResultWhenReady`, `Persist`, `Insert`, `ShowFailure`.

`StartForegroundMic` is performed by the resumed activity, not by the reducer itself. The reducer only emits it. `CloseCapture` stops the reader and closes the temp file. The following event is `CaptureClosed(durationMs, reason)`, which is the only way to leave `Stopping`.

Legal transitions:

| From | Event | To | Effects |
| --- | --- | --- | --- |
| `Idle` or any terminal | `StartRequested` and permission granted, field not secret, gate free | `Starting` | `StartForegroundMic` |
| `Idle` or any terminal | `StartRequested` and no permission | `Failed` | `OpenPermissionScreen` |
| `Idle` or any terminal | `StartRequested` and secret field | `Failed` | none. Do not open the mic |
| `Idle` or any terminal | `StartRequested` and inference or capture already held | `Failed` | none. Reason `Busy` |
| `Starting` | `MicReady` | `Recording` | none |
| `Starting` | `StartFailed` | `Failed` | `ReleaseMic`, `DiscardAudio` |
| `Starting` or `Recording` | `CancelRequested` | `Cancelled` | `ReleaseMic`, `DiscardAudio` |
| `Recording` | `StopRequested` or `CapReached` | `Stopping` | `CloseCapture`. Reason `UserStop` or `Cap` |
| `Recording` | `FocusLost` or `AudioInterrupted` | `Stopping` | `CloseCapture`. The reason is carried into `CaptureClosed` |
| `Recording` | `AudioFailed` or `AudioOverrun` | `Failed` | `ReleaseMic`, `DiscardAudio`. Do not transcribe a torn clip |
| `Stopping` | `CaptureClosed` and `durationMs` less than `MIN_TRANSCRIBE_DURATION_MS` | `Failed` | `DiscardAudio`. Reason `NoSpeech` or `Interrupted` |
| `Stopping` | `CaptureClosed` and `durationMs` at least `MIN_TRANSCRIBE_DURATION_MS` | `Transcribing` | `ResampleAndInfer` |
| `Transcribing` | `CancelRequested` | `Cancelled` | `DropResultWhenReady`, `DiscardAudio` |
| `Transcribing` | non-empty text | `Polishing` | `PolishTranscript` |
| `Transcribing` | empty text | `Failed` | `DiscardAudio`. No history row |
| `Transcribing` | engine failure | `Failed` | `DiscardAudio`. No invented text |
| `Polishing` | `CancelRequested` | `Cancelled` | `DropResultWhenReady`. No history row |
| `Polishing` | deterministic or language-model text | `Persisting` | `Persist` the transcript and the delivered text |
| `Polishing` | polish threw, returned empty, or `POLISH_DEADLINE_MS` elapsed | `Persisting` | `Persist` with the deterministic text. Do not fail the session |
| `Persisting` | row written | `Inserting` | `Insert` the delivered text |
| `Persisting` | Room failed | `Completed` | keep the string on the in-memory state and show copy. Log `HistoryWriteFailed`. Do not drop the only copy from the screen |
| `Inserting` | delivery succeeded | `Completed` | update the row’s outcome to the success value for that origin |
| `Inserting` | delivery failed, including `ImeReshowDeadlineElapsed` | `Completed` | leave outcome `CopyOffered` |

`MIN_TRANSCRIBE_DURATION_MS` is 250. It is a floor so a tapped-and-immediately-lost focus does not call the model. It is not a measured speech threshold. VAD replaces any clever silence policy later. Do not tune it from a guess about accuracy.

`IME_RESHOW_DEADLINE_MS` is 3000. It is an engineering deadline so a missed IME show cannot leave the session in `Inserting`. It is not a measured speech threshold, not a measured keyboard latency, and not a benchmark. Do not tune it from a guess about how fast a keyboard returns.

The deadline applies only to origin `VoiceIme`. The `Insert` effect writes nothing further: the row is already `CopyOffered`. It calls `VoiceInputActivity.finish()` and only then arms the wait. Do not arm it before `finish()` returns. A missing connection at the `finish()` call is not failure, because `onStartInput` is asynchronous and runs after the panel is gone. `onWindowHidden` is never the failure event. The hide that happens when the panel opens is the IME stepping aside for that activity. It must not complete the session and must not skip the later commit.

The only success input is a later `onStartInput` for this same session whose `EditorInfo` has `InputSensitivity.isSecret` false. The coordinator then `commitText`s on that new connection. Success is `delivery succeeded`: `Inserting` to `Completed`, outcome `Committed`. A later `onStartInput` whose field is secret, or a `commitText` that does not return `CommitResult.Ok`, is `delivery failed` immediately, and the coordinator cancels the armed wait. If no later `onStartInput` for this session has arrived when `IME_RESHOW_DEADLINE_MS` elapses, the coordinator emits `ImeReshowDeadlineElapsed`. That event is the existing delivery-failed transition: `Inserting` to `Completed`, outcome stays `CopyOffered`. `Completed` is terminal, so the next `StartRequested` is legal and is not `Busy`. `ImeReshowDeadlineElapsed` is ignored in every state other than `Inserting`. An `onStartInput` that arrives after `Completed` does not commit and does not reopen the session. The connection captured before `startActivity` is not a success input. The IME does not start `RecorderService`.

Terminal states accept a new `StartRequested` by leaving the terminal state first. They ignore `StopRequested` and `CancelRequested`.

Cancel is honored through `Polishing`. If the native call has no cancel flag, the call is not killed and is not preempted by a second inference. When it returns, the result is discarded: no history row, no insertion. Do not kill the process to cancel. A polish deadline is not a cancel. It delivers the deterministic text.

A focus loss or an interruption is a forced stop, not a cancel. A long enough clip is transcribed and kept. The UI names the reason (`AudioFocusLoss`). Do not request `READ_PHONE_STATE`. Transient audio focus is the only call signal.

Stop after a non-empty transcript always persists before insertion. The first write uses outcome `CopyOffered` for every origin except `InApp`, which uses `NotRequested`. A successful delivery updates the row. If the process dies after the insert and before the update, the row still exists and still says the text was kept. That is the process-death contract.

Cancel never writes a history row and never calls `commitText`, `setResult(RESULT_OK)`, or `Callback.results`.

Empty engine text is a failure, not a transcript. The UI may say that no speech was recognized. It must not invent words.

Insertion plan is a function of origin, not of the screen that happens to be open:

| Origin | Plan | Success outcome | Failure outcome |
| --- | --- | --- | --- |
| `InApp` | Show on Home | `NotRequested` | still `NotRequested`; text is on Home |
| `RecognitionService` | `Callback.results` | `ReturnedToCaller` | `CopyOffered` |
| `RecognizeSpeechActivity` | activity result | `ReturnedToCaller` | `CopyOffered` |
| `VoiceIme` | After the row is persisted, finish `VoiceInputActivity`, arm `IME_RESHOW_DEADLINE_MS`, then `commitText` only on a later `onStartInput` for this session if that field is not secret | `Committed` | `CopyOffered` if the deadline elapses with no later `onStartInput`, the new field is secret, or `commitText` fails |

The home screen and history always offer copy of a stored row. Copy writes the clipboard only when the user taps it. The app does not read the clipboard, does not call `getPrimaryClip`, and does not restore the user’s previous clip.

The baseline forbids leaving the transcript on the clipboard longer than the copy action requires. `ClipboardManager.clearPrimaryClip()` is available at `minSdk` 29 (API 28) and clears without reading. A copy tap arms a one-shot flag. The clear runs at the first moment that is after the paste window, not during it:

- Do not clear in the same turn as the copy.
- Do not clear in `onPause`, `onStop`, or `InputMethodService.onWindowHidden`. That is when the user leaves our UI to paste into the other app.
- Do clear in `MainActivity.onResume` or `VoiceInputActivity.onResume` when the previous lifecycle event for that activity was `onStop` (they left and came back).
- Do clear in `VoiceInputMethodService.onWindowShown` when the window was previously hidden after the copy.
- Do clear when a later session enters `Recording`, so the next dictation does not keep the old transcript on the clipboard.
- If the process dies before any of those events, we cannot clear a clipboard we no longer control. Do not start a service to clear it. Say that limit in `Docs/Privacy.md`.

That is the whole clipboard feature. It is not “write once and never clear.”

### Recording rules

- Control is tap-to-toggle, plus a separate cancel control. Not hold-to-talk.
- A second tap while `Recording` is stop. Taps during `Starting`, `Transcribing`, and `Polishing` are ignored except cancel, which remains available through `Polishing`.
- The duration cap is read when the session starts. Default 60 seconds. The settings control may lower it. The domain clamps to `1..DurationCapPolicy.ABSOLUTE_MAX_SECONDS`. `ABSOLUTE_MAX_SECONDS` stays 60 until a device test recorded in `Docs/Status.md` raises it. The remaining time is visible while recording.
- Cap expiry is `CapReached`, which follows the stop path.
- The clock is `SystemClock.elapsedRealtime`, not wall clock.
- One session process-wide. The second requester gets `Busy`.

Who counts as the user action that may start audio:

| Origin | User action | Who calls `startForegroundService` |
| --- | --- | --- |
| `InApp` | Tap the home mic | `MainActivity`, already resumed, after permission |
| `RecognizeSpeechActivity` | The caller fired `ACTION_RECOGNIZE_SPEECH` | `VoiceInputActivity` in `onResume`, after permission |
| `RecognitionService` | The keyboard called `startListening` | Not the service. It starts `VoiceInputActivity`. That activity calls `startForegroundService` only after it is resumed |
| `VoiceIme` | Tap start on our input view. Never `onStartInput` | Not the IME. The tap starts `VoiceInputActivity`. That activity calls `startForegroundService` only after it is resumed |

A missing permission never prompts from the IME or the recognition service. Both call `PermissionNavigator` and, for the recognizer, `Callback.error(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)` exactly once. Every `startActivity` from `AppRecognitionService` or `VoiceInputMethodService`, including that permission hand-off to `MainActivity`, sets `Intent.FLAG_ACTIVITY_NEW_TASK`. Without the flag, `Context.startActivity` from a service throws `AndroidRuntimeException` and the panel never resumes. `BIND_ALLOW_ACTIVITY_STARTS` does not replace the flag. `RECORD_AUDIO` is requested only from `MainActivity`. No new permission is added for the hand-off. Neither component starts `RecorderService`.

### Audio pipeline

Capture contract:

| Item | Value |
| --- | --- |
| API | `AudioRecord` |
| Source | `MediaRecorder.AudioSource.VOICE_RECOGNITION` |
| Encoding | PCM 16-bit, mono |
| Rate we ask for | 16,000 Hz |
| Rate we keep | 16,000 Hz mono PCM16 |
| Device quirk | If the device opens another rate, accept it and resample after capture |
| Focus | `AUDIOFOCUS_GAIN_TRANSIENT` with `USAGE_MEDIA` and `CONTENT_TYPE_SPEECH`. `AUDIOFOCUS_LOSS` and `AUDIOFOCUS_LOSS_TRANSIENT` stop the session. `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` does not |
| Cap | 60 seconds of capture, also bounded by bytes |
| Owner | `RecorderService` only. Started only from a resumed activity |

Open order inside the service, after `ServiceCompat.startForeground` has succeeded:

1. Ask `AudioRecord.getMinBufferSize` for 16,000 Hz, `CHANNEL_IN_MONO`, `ENCODING_PCM_16BIT`. Build `AudioRecord` with `VOICE_RECOGNITION` and that rate. The read size is that minimum, or one 20 ms frame if the minimum is smaller. If `getMinBufferSize` returns `ERROR` or `ERROR_BAD_VALUE`, or the recorder’s state is not `STATE_INITIALIZED`, release it and continue.
2. One retry only, at 48,000 Hz, with the same source, channel, and encoding, and with `getMinBufferSize` for 48,000 Hz. Do not call `AudioTrack.getNativeOutputSampleRate`. Do not open a third rate. There is no “reported rate” to read from a recorder that failed to initialize.
3. If neither recorder is `STATE_INITIALIZED`, fail the session with `AudioInit`.
4. Keep the recorder that initialized. Its `sampleRate` is the resampler input. Log that integer. Do not log samples.
5. Request transient audio focus with `AudioAttributes.USAGE_MEDIA` and `CONTENT_TYPE_SPEECH`. Do not use `USAGE_VOICE_COMMUNICATION` or `USAGE_ASSISTANT`. Do not call `AudioManager.setMode`, and do not set `MODE_IN_COMMUNICATION`. `USAGE_VOICE_COMMUNICATION` is the usage that most often changes routing; this app is not a call and not the assistant. Focus loss (`AUDIOFOCUS_LOSS`, `AUDIOFOCUS_LOSS_TRANSIENT`) emits `FocusLost` and stops the session. A duck hint (`AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK`) is logged and ignored: we are not playing audio, and the baseline says loss stops the session, not a notification beep. Whether a real call stops us is a device-checklist row. Do not add `READ_PHONE_STATE`.
6. Start a reader thread. The reader only writes frames to a `Channel<ByteArray>` of capacity 64. The consumer coroutine appends to the temp file. The main thread never reads the mic.
7. If the channel is full, emit `AudioOverrun`. The reducer treats it like `AudioFailed`: `Failed`, `ReleaseMic`, `DiscardAudio`. Do not transcribe the torn clip. Do not drop frames quietly and do not block the main thread.

Byte ceiling, checked on each read: `sampleRate * 2 * capSeconds + oneRead`. At 16 kHz the 60-second PCM is `60 * 16000 * 2 = 1,920,000` bytes, about 1.83 MiB. At 48 kHz it is `60 * 48000 * 2 = 5,760,000` bytes, about 5.5 MiB. Those are size bounds, not performance measurements.

Temp file: `cacheDir/audio/{sessionId}.pcm`. Create it when the mic is ready. Delete it in a `finally` path on success, failure, cancel, and in `RecorderService.onDestroy`. `VoxLocalApp.onCreate` sweeps `cacheDir/audio`. History never stores the path. There is no “keep recordings” switch.

The speech session is opened when recording starts, after the active speech model is already resident. The reader’s frames are the session’s input. The first build may only buffer them. `finish()` is what transcribes. Resample runs on the inference dispatcher when capture closes, before `finish()`, not on the audio thread. Then delete the file, then drop the high-rate buffer, then call `finish()` with 16 kHz samples only. Peak extra RAM beside the model is one 16 kHz clip, about 1.83 MiB for a full 60 seconds, plus a short-lived 48 kHz buffer only during the resample. A later build may transcribe stable frames from `accept` without changing this session type. Do not add that in the first transcript pull request.

Resampler, pure Kotlin in `domain`, so unit tests do not need a device:

- If the input rate is 16,000, copy.
- If the input rate is an integer multiple of 16,000, low-pass then decimate. The common case is 48,000 to 16,000, factor 3.
- The filter is a windowed sinc computed in code, not a coefficient table copied from memory. The unmeasured starting point is a Hamming window, odd length 31, cutoff 7,600 Hz. That cutoff sits 400 Hz under the 8 kHz output Nyquist and is not a claim that aliases are well attenuated. Unit tests check length and DC only. The device checklist records perceived quality. If speech sounds aliased, a later commit may lengthen the same pure-Kotlin filter. Do not treat 31 taps as a settled acoustic design, and do not add a native resampler in the MVP.
- If the rate is not a multiple of 16,000, linearly interpolate in time and record the actual rate on the device checklist as a quality risk. Do not add a native resampler dependency in the MVP.

Unit tests for the resampler: 16 kHz input length is unchanged; a 48 kHz buffer whose length is divisible by 3 yields length/3; a constant DC signal stays within a few LSBs of that constant; an empty buffer returns empty; a rate of 0 throws in the domain and is not passed to the model. Do not assert an SNR number. Nobody has measured one.

Inference gate: a `Mutex` with `tryLock`. If the lock is held, the new session gets `Busy`. Do not queue a second clip behind the first. The native call runs on a single thread created for JNI (`Executors.newSingleThreadExecutor` wrapped as a coroutine dispatcher). Native calls never use `Dispatchers.Main`.

VAD is not on the first end-to-end path. The first phone transcript sends the whole 16 kHz clip. The next commit on that same milestone may set `TranscribeOptions.trimNonSpeech = true` and use the engine’s vendored Silero. If VAD throws or returns a failure, transcribe the untrimmed clip and set `vadApplied = false`. Do not fail a good transcript because VAD failed. If VAD slips past the milestone, ship the untrimmed path and record the follow-up in `Docs/Status.md`. Auto-stop on trailing silence arrives only with a working VAD. There is no sensitivity slider in the MVP.

### Speech engine port

```kotlin
package app.voxlocal.domain.engine

interface SpeechRecognitionEngine {
    val engineId: String
    val residentModelId: ModelId?
    suspend fun load(file: ModelFile): LoadResult
    suspend fun unload()
    fun openSession(options: TranscribeOptions = TranscribeOptions()): SpeechSession
}

interface SpeechSession {
    val partials: Flow<String>
    suspend fun accept(frame: PcmFrame)
    suspend fun finish(): TranscriptResult
    fun cancel()
}

data class ModelFile(val modelId: ModelId, val absolutePath: String)

data class PcmFrame(val sampleRateHz: Int, val samples: ShortArray)

data class TranscribeOptions(
    val hint: String? = null,
    val trimNonSpeech: Boolean = false,
)

sealed interface LoadResult {
    data object Loaded : LoadResult
    data class Failed(val code: EngineError) : LoadResult
}

sealed interface TranscriptResult {
    data class Text(
        val text: String,
        val language: String?,
        val vadApplied: Boolean,
    ) : TranscriptResult
    data class Failure(val code: EngineError) : TranscriptResult
}

enum class EngineError {
    Unavailable,
    NotLoaded,
    Busy,
    InvalidAudio,
    Native,
    OutOfMemory,
    Cancelled,
}
```

`partials` is part of the port so a later streaming build does not replace the type. The first implementation emits nothing. The UI does not render live words in another app. `accept` may buffer. `finish()` is the first build’s only native transcribe call. Do not also publish `transcribe(pcm)` on the domain interface.

`hint` is the unused dictionary hook required by the baseline. The UI does not pass it and does not show a custom-words screen.

`residentModelId` is how the activation policy sees that a speech model is loaded. `load` of a different speech id unloads the current speech model first. `load` of the same id is a no-op success. This interface does not load the polish model. Polish has its own port and its own resident id.

```kotlin
package app.voxlocal.domain.text

interface TextPolish {
    suspend fun polish(transcript: String): PolishResult
}

data class PolishResult(
    val deliveredText: String,
    val mode: PolishMode,
    val durationMs: Long,
)

enum class PolishMode { Deterministic, OnDeviceLlm }
```

`DeterministicPolish` is the binding until Prompt 12. It trims, collapses whitespace, and applies the trailing-space setting. `OnDeviceLlmPolish` wraps it. It tries the language model only when that model is resident and the speech stage has not already used the 1500 ms stop-to-text budget. On that skip, on a throw, on empty output, or at `POLISH_DEADLINE_MS`, it returns the deterministic result and the duration it actually took. The reducer does not need to know which implementation is bound.

The speech JNI surface stays this small. Names are illustrative; the spike PR may adjust them after reading the pinned `transcribe.cpp` headers. Do not wrap the whole C++ API. `nativeTranscribe` is called only from `SpeechSession.finish()`.

```text
nativeVersion(): String
nativeLoad(modelPath: String): Long          // 0 means failure
nativeTranscribe(handle: Long, pcm: ShortArray, sampleRate: Int, trim: Boolean): String
nativeUnload(handle: Long)
nativeCancel(handle: Long)                   // optional; only if the library has a documented cancel
```

A zero handle, a thrown pending exception, or a native crash is `EngineError.Native` or `OutOfMemory`. The Kotlin wrapper catches throwables and returns `Failure`. It does not log the returned string. Empty string is `Text("")`, and the reducer turns that into `Failed` / no history.

The active speech model is loaded when the user activates it and when the process starts with a verified active file. DataStore is not consulted. The stop handler does not load it. Unload on `RecorderService` destroy is not required if the process is about to die anyway. Unload when the user deactivates or deletes that model. Do not unload it because polish is about to run. The polish GGUF is not loaded until Prompt 12’s measurement.

### Download state machine

Download state and “active” are related but not the same flag. A file becomes usable only in `Downloaded`. `Active` means that verified file is the one model of its role to load. One speech model and, after Prompt 12 accepts one, one polish model. A `Failed` job never moves to `Downloaded` or `Active`.

```kotlin
enum class DownloadState {
    NotDownloaded,
    Queued,
    Downloading,
    Paused,
    Verifying,
    Downloaded,
    Failed,
    Active,
}

enum class ChecksumResult { NotChecked, Match, Mismatch }

enum class DownloadError {
    None,
    Offline,
    Http,
    DiskFull,
    SizeMismatch,
    ChecksumMismatch,
    RedirectRejected,
    MissingFile,
    Busy,
    Cancelled,
    ProcessDeath,
    Incompatible,
    FixtureBlocked,
    Unknown,
}
```

Legal transitions (`DownloadStateMachine.on(state, event)`):

| From | Event | To |
| --- | --- | --- |
| `NotDownloaded`, `Failed`, `Paused` | `Enqueue` and preconditions pass | `Queued` |
| `Queued` | `TransferStarted` | `Downloading` |
| `Queued` | `PreconditionsFailed` | `Failed` |
| `Downloading` | `Progress` | `Downloading` |
| `Downloading` | `UserPaused` | `Paused` |
| `Downloading` | `BytesComplete` | `Verifying` |
| `Downloading` | `TransportFailed` | `Failed` |
| `Downloading` or `Verifying` | `ProcessDied` | `Paused` with `ProcessDeath` |
| `Paused` | `Enqueue` | `Queued` |
| `Verifying` | `HashMatched` | `Downloaded` |
| `Verifying` | `HashMismatch` | `Failed` with `ChecksumMismatch`, partial deleted |
| `Downloaded` | `Activate` and policy allows | `Active` |
| `Active` | `Deactivate` and inference idle | `Downloaded` |
| `Active` | `ActivateOther` in the same transaction | `Downloaded` |
| `Downloaded`, `Failed`, `NotDownloaded`, `Paused` | `Delete` and inference idle | `NotDownloaded`, files removed |
| `Failed` | `Retry` | `Queued` |
| any non-active | `Cancel` | `NotDownloaded` if no complete file, otherwise `Downloaded` if a verified file already existed and the new partial was abandoned |

Illegal transitions throw in debug tests and return a `Rejected` result in production. In particular:

- `Failed` to `Active` is illegal.
- `Failed` to `Downloaded` is illegal.
- `Verifying` to `Active` is illegal.
- `Downloading` to `Active` is illegal.
- Delete of `Active` is illegal until the user deactivates it, or until another model is active (which means this row is no longer `Active`) and inference is idle.
- Delete while the inference gate is held is illegal for every state.

Activation policy, all required:

- State is `Downloaded` or the row is already the single `Active` row and the file was re-checked.
- `checksumResult` is `Match`.
- File length equals the catalog size and the size observed at download.
- `isFixture` is false.
- `engineId` equals the shipping engine id (`transcribe.cpp` until and unless an ADR records a spike failure and a reviewed sherpa switch).
- `format` is the shipping format (`Gguf` for transcribe.cpp).
- `abi` is `arm64-v8a`.
- Inference gate is free.
- On activate, hash the file again and refuse on mismatch. Do not treat a stored flag as sufficient by itself. Hashing a few hundred megabytes at activate time is acceptable because activate is rare. Do not record a made-up duration.

Only one row is `Active`. Activating B sets A back to `Downloaded` in the same Room transaction. A’s file stays on disk.

Room is the only authority for which model is active. `Settings.activeModelId` is a cache. The activate, deactivate, and delete use cases commit Room first, then rewrite the cache to the same id or to absent. Room and DataStore cannot share one transaction. If the DataStore write fails, log `SettingsWriteFailed` and do not roll back the Room row. The next startup repair rewrites the cache from Room.

The speech path loads the file of the single Room row in `Active`. It never loads whatever id happens to be in DataStore. Startup repair, inside `reconcileOnStartup` (which also performs download recovery):

- Zero or one `Active` row is legal. If more than one exists, keep at most one whose file exists, whose length matches, and whose checksum matches. Demote the others to `Downloaded` if their own files verify, otherwise `Failed`.
- If the Room `Active` row’s file exists and the checksum matches, rewrite DataStore to that id even when DataStore names a different id or is empty.
- If Room has `Active` but the file is missing or the checksum does not match, set that row to `Failed` / `MissingFile`, clear DataStore, and do not load.
- If DataStore names an id and Room has no `Active` row, clear DataStore. Do not promote the cache to `Active`.
- If both are empty, load nothing.

The home screen shows the name from the Room row after repair has run, not from a stale cache.

Fixtures are catalog rows with `isFixture = true`. The production coordinator rejects `Enqueue` and `Activate` for them with `FixtureBlocked`. Tests build non-fixture entries in memory and point them at the fake HTTP server. The shipping UI shows the fixture as “Fixture — not a real model” and disables download. No production code path contacts the network for a fixture.

### Download protocol

Interactive transfer: `ModelDownloadService`, foreground service type `dataSync`. The models screen starts it when the user taps download, pause, resume, or cancel. `onStartCommand` calls `ServiceCompat.startForeground` with `FOREGROUND_SERVICE_TYPE_DATA_SYNC` before any socket work, then runs `DownloadExecutor`, and returns `START_NOT_STICKY`. The service does not restart itself after process death. Recovery is `reconcileOnStartup` enqueueing the worker, not a sticky redelivery.

Unattended retry: `DownloadResumeWorker`, a WorkManager one-time job. It is enqueued only when process start finds a job left in `Downloading` or `Verifying`, or when the data-sync service is destroyed while a transfer is incomplete. The worker calls the same executor. It does not construct `AudioRecord` and it does not reference `speech`. It is not the path used while the user is watching.

When the user taps resume, or taps an in-progress row to watch it, the UI does not rely on `ExistingWorkPolicy.KEEP`. It cancels unique work `download:{modelId}`, then starts `ModelDownloadService`. The worker’s cancellation handler stops the socket, does not delete the partial, does not set `Failed`, releases the per-model mutex, and does not write the row if a handoff flag is set. The service then owns the row, moves it to `Downloading`, and continues with `Range`. If the worker is cancelled and no service is starting, its cleanup sets `Paused` and keeps the partial. The duplicate-prevention mutex is what stops the two from writing the file together. The service starts only after the worker has released that mutex.

On targetSdk 34 and higher, a worker that calls `ListenableWorker.setForeground` with type data sync crashes unless the manifest merges `android:foregroundServiceType="dataSync"` onto WorkManager’s own foreground service and the app holds `FOREGROUND_SERVICE_DATA_SYNC`. The merge, confirmed against the pinned WorkManager before it is copied, is:

```xml
<service
    android:name="androidx.work.impl.foreground.SystemForegroundService"
    android:foregroundServiceType="dataSync"
    tools:node="merge" />
```

`ForegroundInfo` uses `FOREGROUND_SERVICE_TYPE_DATA_SYNC`. If that class name is gone in the pinned WorkManager, use the manifest merge that version documents. Do not invent a different service name. Android 16 applies job runtime quotas to WorkManager, including work that runs beside a foreground service. A multi-hundred-megabyte unattended transfer can be stopped. If the worker is stopped, leave the row `Paused`, keep the partial, and log `WorkInfo.getStopReason()` as a number. Do not start `ModelDownloadService` from the worker. The next user tap starts the interactive service. This is not a reason to move the microphone, or a download the user is watching, onto WorkManager.

WorkManager constraints: `NetworkType.CONNECTED`, not expedited, unique work name `download:{modelId}` with `ExistingWorkPolicy.KEEP` only for the unattended enqueue. A user-initiated resume cancels that work first, as above.

Duplicate prevention: a process-wide mutex per model id, plus a Room precondition that the row is `Queued` or `Paused` before moving to `Downloading`.

Files, all under `context.noBackupFilesDir` so Auto Backup does not upload them even if an XML rule is wrong:

- Partial: `models/incoming/{modelId}.partial`
- Final: `models/{modelId}.gguf` (or `.onnx` only if an ADR has switched the engine)

`noBackupFilesDir` and `filesDir` live on the same app volume on Android. The partial and the final are both under `noBackupFilesDir`, so `File.renameTo` is a same-directory-tree rename. If `renameTo` returns false, copy to the final name, fsync, then delete the partial, and only if both paths are under `noBackupFilesDir`. If the copy fails, delete the incomplete final. Never leave a partial file at the final path. The engine will not load a path whose row is not `Downloaded` or `Active`.

Free space, before enqueue is allowed to start the socket, and again before a resume: `StatFs.availableBytes` on `noBackupFilesDir` must be at least `remoteSize + remoteSize / 5` (size plus 20 percent). Use the larger of the catalog size and the HTTP size. If either size is missing, fail closed. If they disagree, `SizeMismatch`, delete nothing that is already verified, delete the new partial.

HTTP client: OkHttp in `main`. Production factory:

- HTTPS only. An interceptor rejects any request whose scheme is not `https`, and any redirect hop whose scheme is not `https`.
- Follow redirects.
- No certificate pinning.
- No OkHttp disk cache for model bodies.
- Connect timeout 15 seconds, read timeout 30 seconds, as starting values. If a phone test needs different values, change them in a pull request and note the reason in `Docs/Status.md`. These are timeouts, not benchmarks.
- User-Agent: `VoxLocal/{versionName} (Android; arm64-v8a)`. No device serial, no Android id, no model URL.
- Cleartext is impossible on this client. The test source set uses a different client factory only so MockWebServer can use its own TLS certificate. `createProductionClient()` has no trust-all switch and no localhost exception.

Range resume:

1. If no partial exists, `GET` without `Range`.
2. If a partial exists, `GET` with `Range: bytes={partialLength}-`.
3. `206`: append. Do not reset a digest that already covers the bytes still in the file.
4. `200` while a partial exists: the server ignored the range. Truncate the partial to length 0, call `MessageDigest.reset()` if a digest object is live, and rewrite. Do not append a full body onto a partial, and do not leave the discarded prefix in the digest.
5. `416`: if the partial length already equals the expected size, move to `Verifying`. Otherwise fail.
6. Any other status: `Failed` with `Http`, keep the partial for a later resume unless the status is 404, in which case delete the partial.

Checksum: the digest that is compared to the catalog is a SHA-256 of the finished partial from byte 0, after the socket closes. A streaming `MessageDigest` during the write is allowed only when this process wrote every byte from offset 0 and did not truncate. A `200` that replaces a partial resets that digest before the new bytes are written. After process death the in-memory digest is gone; hash the assembled file from byte 0 before `renameTo`. A mismatch deletes the partial, sets `ChecksumMismatch`, and does not call `renameTo`. A second hash of the final file runs at activation.

Process death:

```mermaid
sequenceDiagram
  participant UI as Models screen
  participant Svc as ModelDownloadService
  participant Room as Room
  participant Http as OkHttp
  participant Disk as noBackupFilesDir
  UI->>Room: Enqueue
  UI->>Svc: startForegroundService
  Svc->>Svc: startForeground dataSync
  Svc->>Room: Downloading
  Svc->>Http: GET with optional Range
  Http-->>Disk: append partial
  Note over Svc: Process killed
  participant App as Next process start
  App->>Room: Downloading becomes Paused ProcessDeath
  App->>App: enqueue WorkManager unique work
  Note over App: Partial file kept
  App->>Http: later GET Range partialLength
  Http-->>Disk: append until complete
  App->>App: SHA-256
  alt match
    App->>Disk: rename incoming to models
    App->>Room: Downloaded
  else mismatch
    App->>Disk: delete partial
    App->>Room: Failed ChecksumMismatch
  end
```

`onTimeout(int, int)` on the data-sync service, present for apps that target API 35 and higher: move the job to `Paused`, keep the partial, call `stopSelf`. Do not start another data-sync service from `onTimeout`, and do not loop. The platform allows `dataSync` foreground services a total of 6 hours in a 24-hour period ([foreground service timeouts](https://developer.android.com/develop/background-work/services/fgs/timeout)). A model under the baseline’s rough 700 MB budget should finish far sooner. The callback still has to exist so a stall cannot crash the process. Implement `onTimeout` only after confirming the method on `Service` in the pinned SDK. Also override the single-int overload if that SDK still declares it.

The models screen shows byte progress as `bytesDownloaded / remoteSize`. It does not show the URL.

`reconcileOnStartup` runs from `VoxLocalApp.onCreate` and is the same function as process-death recovery:

- Sweep `cacheDir/audio`.
- Any `Downloading` or `Verifying` row becomes `Paused` / `ProcessDeath` because a new process means the old socket is gone. Keep the partial. Enqueue unattended work. Do not start `ModelDownloadService` from this path.
- Repair the active model as specified above. Room wins when its file and checksum are good. A missing file clears both stores and marks `Failed` / `MissingFile`. A DataStore id with no Room `Active` row is cleared and is not promoted.
- Do not start `RecorderService`.

### Catalog

Curated list compiled into the app. No URL text field in the MVP.

```kotlin
data class CatalogEntry(
    val id: ModelId,
    val displayName: String,
    val version: String,
    val languages: List<String>,
    val role: ModelRole,
    val format: ModelFormat,
    val engineId: String,
    val url: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val licenseName: String,
    val attribution: String,
    val minimumRamBytes: Long,
    val abi: String,
    val isFixture: Boolean,
)

enum class ModelRole { Speech, Polish }

enum class ModelFormat { Gguf, Onnx }
```

The first production list contains one fixture, not a real model:

- id `fixture-asr`
- display name `Fixture ASR (not a real model)`
- role `Speech`, format `Gguf`, engine id `transcribe.cpp`, abi `arm64-v8a`, language `en`
- URL `https://example.invalid/fixture/asr-small.gguf` (the `.invalid` TLD does not resolve; this is not a model URL)
- size `32`
- `sha256Hex` is the 64-character sentinel of the letter `f` repeated, constant name `FIXTURE_SHA256_SENTINEL`
- `isFixture = true`
- license name `fixture`, attribution `Fixture. Not a real model.`

Do not copy a digest from the baseline, from memory, or from a model card into this fixture. The spike PR adds at most one non-fixture row, and only after a measurement on the owner’s personal phone is written into `Docs/adr/007-first-asr-model.md` together with the license and the SHA-256 that were actually fetched. If that phone check is not run, the spike does not add a catalog row and does not call the model approved. Speed stays “unmeasured.”

The first model to measure is OpenAI Whisper Small, multilingual (whisper-small, not whisper-small.en). The owner chose it on 21 December 2026. The engine remains transcribe.cpp. Do not add whisper.cpp because the model is a Whisper model.

The spike fetches one public ungated GGUF of that model. Re-read that file’s card for license, size, and digest, and recompute the SHA-256. OpenAI publishes the Whisper weights under MIT. A converted GGUF needs its own check. The engine’s MIT license does not license the weights. Reject a file that is gated behind an account or a license click-through. Do not write the URL or the digest into this plan.

Rough budget from the baseline, not a measurement: under 700 MB on disk, and comfortable in a phone with 6 GB of RAM. The measurement runs on the owner’s personal phone. Record that phone’s marketing name, Android version, and RAM on the checklist from the device. Do not invent them. The build is `arm64-v8a` only.

Accept or reject a measured model with real-time factor: compute seconds divided by audio seconds. If that factor is greater than 1, the model is slower than speech. Also record stop-to-text on a short clip against the 1500 ms target. That target is not a measurement, and this plan does not claim Whisper Small will meet it. Measure Whisper Base, then Whisper Tiny, the same way. Do not send audio to a server. Do not switch family in that change. Do not write a factor into this plan. The phone test writes the factor down. If those smaller Whisper files are also slower than speech, the spike ADR rejects them and check 4 stays open. A faster family the same engine already runs is a later measured row, not this change.

Pin `transcribe.cpp` to a commit during the spike. Record the SHA in the ADR. Do not track the upstream default branch.

### Screens

Compose Material 3, `enableEdgeToEdge()`, `Scaffold` window insets. One `MainActivity` hosts a `NavHost`.

| Route | Content |
| --- | --- |
| Onboarding | What stays on device. Microphone permission. Voice-input setup. Optional voice-input enablement, described as a second step. Gboard wording as an expectation. |
| Home | Mic toggle, cancel, idle/recording/transcribing, remaining time, active model name, latest transcript, copy, links back to setup |
| Models | Speech section and polish section. The polish section says the language model is not available yet. No switch that claims it is on |
| Model detail | Size, license, language, RAM requirement from the catalog, error code |
| History | List newest first, detail, copy, delete one, delete all with a confirm |
| Settings | Duration cap, trailing-space switch, about, licenses, privacy summary |

Empty, permission-denied, offline, and download-failed states are part of these screens. Before the downloader exists, copy says that downloads are not available yet. Before the engine exists, copy says that transcription is not available yet. No screen may claim a model can download or transcribe until that PR has landed.

Onboarding does not finish by guessing that the user selected the recognizer. The app cannot write `Settings.Secure.VOICE_RECOGNITION_SERVICE`. The user has to do that in system settings. The button sends `Settings.ACTION_VOICE_INPUT_SETTINGS` (`android.settings.VOICE_INPUT_SETTINGS`, API 21) only after `resolveActivity` returns non-null. The API reference describes that action as settings to configure input methods. Do not tell the user it is “the recognizer list” until the test phone shows what it actually opens. If it does not resolve, or it opens the wrong screen, show manual steps and record the actual screen on the checklist. Do not hard-code `com.android.settings` component names.

The keyboard step uses `Settings.ACTION_INPUT_METHOD_SETTINGS` when it resolves. Enabling our input method is optional for finishing onboarding.

Voice-input setup and the recognizer are the first path. The voice IME is the second step, for keyboards that never call the recognizer.

Light cleanup, domain, used on the text that is stored and inserted:

```kotlin
fun cleanup(raw: String, trailingSpace: Boolean): String {
    val collapsed = raw.trim().replace(Regex("\\s+"), " ")
    if (collapsed.isEmpty()) return ""
    return if (trailingSpace) "$collapsed " else collapsed
}
```

The deterministic function is the first `TextPolish`. Store both strings. `transcript` is the speech text before polish. `deliveredText` is what was inserted. Before Prompt 12 they differ only by trim, whitespace, and the optional trailing space. Do not drop the transcript to save a column. Adding it later would be a migration.

### Microphone start sequence

`targetSdk` 36 means the Android 14 while-in-use rule applies. A microphone foreground service must be created while the app has a visible activity, unless a while-in-use exemption applies. Those exemptions are a system component starting the service, a widget, a notification, a `PendingIntent` from a visible app, a device owner, `VoiceInteractionService`, or `START_ACTIVITIES_FROM_BACKGROUND`. The current input method is an exemption from ordinary background foreground-service starts. It is not on the while-in-use list. Source: [restrictions on starting a foreground service from the background](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).

`PermissionChecker.checkSelfPermission` returning granted does not prove the process may open the mic. This app is not a `VoiceInteractionService` and must not become one. The floating button does not get around this rule. Its overlay tap opens `BubbleMicActivity`, and that resumed activity is what starts the microphone service.

One rule: only a resumed activity calls `startForegroundService` for `RecorderService`. `MainActivity` does it for the in-app mic. `VoiceInputActivity` does it for the recognition service, the recognize-speech activity, and the voice keyboard. `BubbleMicActivity` does it for the floating button, and it finishes after `startForeground` so the other app’s keyboard can return. The overlay, the accessibility service, `AppRecognitionService`, and `VoiceInputMethodService` never call it.

```mermaid
sequenceDiagram
  participant Caller as Keyboard or IME
  participant Svc as AppRecognitionService or IME
  participant Coord as In-process coordinator
  participant Panel as VoiceInputActivity
  participant Mic as RecorderService
  Caller->>Svc: startListening or Start tap
  Svc->>Coord: pending session plus AttributionSource on API 31+
  Svc->>Panel: startActivity FLAG_ACTIVITY_NEW_TASK
  Panel->>Panel: onResume
  Panel->>Mic: startForegroundService
  Mic->>Mic: startForeground microphone or catch and stopSelf
  Mic->>Coord: MicReady
  Note over Coord: Persist, finish the panel, then arm IME_RESHOW_DEADLINE_MS
  alt RecognitionService
    Coord-->>Caller: readyForSpeech then results or error
  else later onStartInput for this session and field not secret
    Caller->>Svc: onStartInput with a new InputConnection
    Svc->>Caller: commitText on that new connection
    Coord-->>Coord: Inserting to Completed, outcome Committed
  else deadline elapsed, secret field, or commit fails
    Coord-->>Coord: Inserting to Completed, outcome stays CopyOffered
  end
```

Hand-off details:

- Every `startActivity` from `AppRecognitionService` or `VoiceInputMethodService` adds `Intent.FLAG_ACTIVITY_NEW_TASK`. That includes starting `VoiceInputActivity` and starting `MainActivity` when permission is missing. `VoiceInputActivity` keeps `excludeFromRecents="true"` and `launchMode="singleTop"`. `singleTop` delivers a second start to `onNewIntent` instead of stacking another panel. `onNewIntent` does not start a second microphone service if a session is already active.
- The recognition service, on `onStartListening`, stores the `Callback` and, on API 31 and newer, `Callback.getCallingAttributionSource()` in the process-wide coordinator. It then starts `VoiceInputActivity` with an explicit component name, `FLAG_ACTIVITY_NEW_TASK`, and a session id. The id is looked up only in memory. An intent whose id is not a session this process just created does not start the mic. The public `ACTION_RECOGNIZE_SPEECH` path is unchanged: the activity itself creates the session because that intent is the user action, and the panel is visible. A caller that is already an activity does not need the flag. A service always does.
- The IME, on the start tap only, may read the current `EditorInfo` to refuse a secret field before opening the panel. It does not keep that `InputConnection` for later `commitText`. It starts `VoiceInputActivity` with `FLAG_ACTIVITY_NEW_TASK` and origin `VoiceIme`. It does not start the mic from `onStartInput`, and it does not start `RecorderService`.
- Before relying on `startActivity` from `onStartListening`, the PR 8 implementer checks the pinned SDK for whether the system bind sets `Context.BIND_ALLOW_ACTIVITY_STARTS` (API 34). The flag and that bind bit are both required. The flag makes the call legal from a non-activity `Context`. The bind bit is whether the platform allows the recognition service to start an activity at all. If `startActivity` still throws or is blocked after `FLAG_ACTIVITY_NEW_TASK` is set, stop and write the contradiction in `Docs/Status.md`. Do not start `RecorderService` from the recognition service or the IME. Do not add an overlay, an accessibility service, or a permission.
- The activity calls `startForegroundService` in `onResume`, before any other work, and only if permission is already granted. Until `MicReady`, it does not call `readyForSpeech`.
- Voice IME insertion happens only after the transcript is persisted. The order is: write the history row as `CopyOffered`, enter `Inserting`, finish `VoiceInputActivity`, and only then arm `IME_RESHOW_DEADLINE_MS`. Do not arm the wait before `finish()`, and do not treat a missing connection at `finish()` as failure. The `onWindowHidden` that runs when the panel opens is not failure. The only success input is a later `onStartInput` for this session with `InputSensitivity.isSecret` false: `commitText` on that new connection, then `Inserting` to `Completed` with outcome `Committed`. If that `onStartInput` says the field is secret, or `commitText` fails, take delivery failed immediately and cancel the wait. If no later `onStartInput` for this session has arrived when the deadline elapses, emit `ImeReshowDeadlineElapsed`, the same delivery-failed transition: `Inserting` to `Completed`, outcome stays `CopyOffered`, and the next `StartRequested` is legal. Offer copy from history and from the IME if it is visible. Do not call `commitText` on the connection that existed before `startActivity`. A finished connection is often non-null and still rejects `commitText`. The IME does not start `RecorderService`. Do not call `switchToLastInputMethod` or any other programmatic IME switch. Finishing the panel is what lets the system show our IME again. Do not paper over a missed show with an overlay.
- For a recognition-service session, delivery stays `Callback.results` or `Callback.error` from the service. The calling keyboard inserts that text. The activity does not `setResult` for that internal hand-off, and this path does not use `commitText`. For `ACTION_RECOGNIZE_SPEECH`, the activity still `setResult`s before it finishes.

`RecorderService.onStartCommand` calls `ServiceCompat.startForeground` with `FOREGROUND_SERVICE_TYPE_MICROPHONE` before any `AudioRecord` work. It catches `SecurityException` and `ForegroundServiceStartNotAllowedException` inside `onStartCommand`. On either catch it signals `StartFailed`, calls `stopSelf`, and returns `START_NOT_STICKY`. An exception that escapes `onStartCommand` can kill the process. The catch is a backstop. The normal path is still the resumed activity. On a catch, do not open the mic.

Attribution crosses the process as data, not as a `Context`. A `Context` is not an `Intent` extra. `AttributionSource` is parcelable, and in this one process it does not need to be parcelled: the coordinator holds it. On API 31 and newer, `RecorderService` builds `createContext(ContextParams.Builder().setNextAttributionSource(source).build())` and passes that context to `AudioRecord.Builder.setContext`, so the caller is blamed and this app is blamed as the proxy. Below API 31, it opens with the service context. Confirm `getCallingAttributionSource` on the pinned `Callback` before calling it. Close the mic before `results`. The recognition service still does not construct `AudioRecord`.

`dataSync` is the wrong type for recording. `microphone` is the wrong type for a download. Do not combine them on one service.

### Manifest component contracts

Verify every metadata attribute against the pinned `platforms/android-36` tree before copying XML. The recognition-service attribute set in particular must be read from the platform `attrs` and from `RecognitionService.SERVICE_META_DATA`, not from an old blog post. The notes below are the contract to verify, dated against the public reference on 21 December 2026.

| Component | Exported | Permission / type | Intent |
| --- | --- | --- | --- |
| `MainActivity` | `true` | none; launcher | `MAIN` / `LAUNCHER` |
| `VoiceInputActivity` | `true` | none. Any app may send the public recognizer intent. The panel is visible and cancel is on screen | `android.speech.action.RECOGNIZE_SPEECH` plus `DEFAULT` |
| `AppRecognitionService` | `true` | `android:permission="android.permission.BIND_RECOGNITION_SERVICE"` so only the platform can bind. Confirm the constant on `android.Manifest.permission` | action `android.speech.RecognitionService` (`RecognitionService.SERVICE_INTERFACE`) |
| `VoiceInputMethodService` | `true` | `android.permission.BIND_INPUT_METHOD` | action `android.view.InputMethod` |
| `RecorderService` | `false` | `android:foregroundServiceType="microphone"` | explicit starts only |
| `ModelDownloadService` | `false` | `android:foregroundServiceType="dataSync"` | explicit starts only. `onStartCommand` returns `START_NOT_STICKY` |
| `androidx.work.impl.foreground.SystemForegroundService` | merge | `foregroundServiceType="dataSync"` with `tools:node="merge"`, class name confirmed against the pinned WorkManager | WorkManager’s own service, not one we start for the mic |

Application attributes:

- The blank manifest in the build PR sets `android:allowBackup="false"` so an early sideload has nothing to upload. The catalog PR sets `android:allowBackup="true"` in the same change that creates `lvt.db`, together with both rule files below. Backup stays on from then so DataStore preferences can restore, but the excluded domains cannot. Do not create the database while `allowBackup` is still the platform default of true and the rules are absent.
- `android:dataExtractionRules="@xml/data_extraction_rules"` (API 31 and newer, including device-to-device).
- `android:fullBackupContent="@xml/backup_rules"` (API 29 and 30).
- `android:usesCleartextTraffic="false"`.
- No `networkSecurityConfig` that permits cleartext.
- `icon` and `label` are our own. Prompt 13 replaces the default icon. Do not ship a Handy asset.

Permissions, and no others:

- `android.permission.RECORD_AUDIO`
- `android.permission.INTERNET`
- `android.permission.FOREGROUND_SERVICE`
- `android.permission.FOREGROUND_SERVICE_MICROPHONE`
- `android.permission.FOREGROUND_SERVICE_DATA_SYNC`
- `android.permission.POST_NOTIFICATIONS`

No `MANAGE_EXTERNAL_STORAGE`, no storage permission for public directories, no accessibility, no overlay, no contacts, no location, no Bluetooth connect permission in the MVP, no request to ignore battery optimizations. Headset and Bluetooth mics are a known limitation until the device checklist passes. Do not add a permission in order to probe them.

Recognition service metadata shape, unverified until the spike reads the SDK:

- `android:name` is `RecognitionService.SERVICE_META_DATA`, constant value `android.speech`.
- The resource contains `<recognition-service>` or `<on-device-recognition-service>`, whichever the pinned platform documents for a fully on-device recognizer.
- If `settingsActivity` exists as an attribute, set it to `MainActivity`.
- Do not invent `selectableAsDefault` unless the attribute exists in that SDK.

Service behavior to verify against the same javadoc (reference reviewed 17 December 2026):

- Implement `onStartListening`, `onCancel`, and `onStopListening`. Do not override `getMaxConcurrentSessionsCount`. The default is 1.
- The platform describes the service as stateless. Persist the transcript through Room before `results`. Do not keep the only copy in the service instance. The `Callback` reference lives only for the in-process session.
- Callback order, exactly. `partialResults` stays unused. `beginningOfSpeech` and `endOfSpeech` are not called in the MVP. If a device test shows a keyboard never finishes after `readyForSpeech`, add that pair in a follow-up without adding a second terminal callback.
  1. After `RecorderService` is in the foreground and `AudioRecord` is open, call `readyForSpeech` once. Do not call it before the mic is open.
  2. On a non-empty transcript, call `results` once with `SpeechRecognizer.RESULTS_RECOGNITION` set to an `ArrayList` of one string. Confirm the constant in the pinned SDK. Do not also call `error`.
  3. On failure, call `error` once and do not call `results`.
  4. If the user cancels on our panel while the caller is still waiting, call `error(ERROR_CLIENT)` once and do not call `results`. If `onCancel` was invoked by the caller, the caller has already abandoned the session: discard audio, and call neither `error` nor `results`.
- `onStopListening` follows our stop path (transcribe and keep), then step 2 or step 3. `onCancel` from the caller follows step 4’s second sentence.
- Do not implement caller-driven model download. Override every `onTriggerModelDownload` overload that exists in the pinned SDK so it reports an error and returns. Our downloader runs only from our models screen. The reference currently lists three overloads, added in API 33 and API 34. Re-read them when the SDK is pinned.
- Leave `onCheckRecognitionSupport` on the platform default unless a device test shows that a keyboard will not bind without it. The default reports `ERROR_CANNOT_CHECK_SUPPORT`. If a test forces an implementation, report support only for the pinned model’s language, and do not claim languages we did not ship.
- Map failures without pretending there is a network: missing permission → `ERROR_INSUFFICIENT_PERMISSIONS`; busy → `ERROR_RECOGNIZER_BUSY`; no speech → `ERROR_SPEECH_TIMEOUT` or `ERROR_NO_MATCH`; audio init or overrun → `ERROR_AUDIO`; engine failure and panel cancel → `ERROR_CLIENT`. Do not use `ERROR_NETWORK`, `ERROR_NETWORK_TIMEOUT`, or `ERROR_SERVER` for local failures. A keyboard that shows “check your connection” would be lying.
- Re-read the pinned SDK before copying the recognition XML. The callback order above is the integration contract; the XML attributes are not copied from this plan.

`VoiceInputActivity`:

- Dialog or translucent theme so the previous app remains visible. `excludeFromRecents="true"`. `launchMode="singleTop"`. Do not set `noHistory`, because that can destroy the activity before `setResult`.
- If `RecognizerIntent.EXTRA_RESULTS_PENDINGINTENT` is present, deliver the same result bundle through that pending intent. Confirm the extra name in the pinned SDK. Do not attach audio, file paths, or the partial URL.
- Also `setResult`. `RESULT_OK` only when a non-empty transcript was produced. Cancel and failure are `RESULT_CANCELED` with no transcript extra.
- Honor `EXTRA_PROMPT` as panel text when present. Ignore extras that ask us to transcribe a file. File transcription is not MVP.
- `EXTRA_LANGUAGE` and `EXTRA_LANGUAGE_MODEL` are not a promise we can switch models. We have one model. Do not fail solely because the extra names a language the catalog did not list, and do not pretend we detected a language we did not run.

Voice IME:

- Metadata `android:name="android.view.im"` pointing at an `<input-method>` resource. Verify the schema in the pinned SDK.
- `supportsSwitchingToNextInputMethod="true"` if that attribute exists.
- One subtype, mode `voice`, label “Voice input”. Do not ship a QWERTY subtype.
- The input view is a short Compose panel: start/stop, cancel, status, and a button that calls `InputMethodManager.showInputMethodPicker()`. No key rows. No `getTextBeforeCursor`, `getExtractedText`, or `getSelectedText`. The commit port’s interface does not include those methods, so a test double would have nothing to fail if someone called them. Review any new `InputConnection` call.
- `ImeComposeLifecycle` is a `LifecycleOwner`, `ViewModelStoreOwner`, and `SavedStateRegistryOwner` installed on the `ComposeView`. `InputMethodService` is not a `ComponentActivity`. This owner is created in `onCreate` and destroyed in `onDestroy`.
- If Compose inside the IME blocks the milestone, stop and write the blocker in `Docs/Status.md` before replacing the panel with ordinary Views. Do not switch silently.
- Secret fields: `InputSensitivity.isSecret` masks `EditorInfo.inputType`. It does not compare the raw integer for equality. Text secrets require `TYPE_MASK_CLASS` equal to `TYPE_CLASS_TEXT` and `TYPE_MASK_VARIATION` equal to `TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, or `TYPE_TEXT_VARIATION_WEB_PASSWORD`. Number secrets require `TYPE_MASK_CLASS` equal to `TYPE_CLASS_NUMBER` and `TYPE_MASK_VARIATION` equal to `TYPE_NUMBER_VARIATION_PASSWORD`. Number-password is a superset of the baseline and uses a different class, so one mask is not enough. Domain receives only `secret: Boolean` and `hasInputConnection: Boolean`. The Robolectric test builds `TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD` and the number-password pair and expects true, and expects false for plain text.
- After a successful transcript the panel is finished first, and only then is `IME_RESHOW_DEADLINE_MS` armed. `commitText` runs only on the `InputConnection` from a later `onStartInput` for this session, and only when that field is not secret. That path ends in `Completed` with `Committed`. If the deadline elapses with no later `onStartInput`, the new field is secret, or `commitText` fails, the session leaves `Inserting` for `Completed`, the history row stays `CopyOffered`, and the IME or history screen offers copy. The next `StartRequested` is legal. The `onWindowHidden` from opening the panel is not that failure. The connection captured before `startActivity` is not used for insertion. The IME does not start `RecorderService` and does not record keystrokes to “try again.”
- Our IME does not call `requestPermissions`. A missing permission starts `MainActivity` with `FLAG_ACTIVITY_NEW_TASK`.

Notification channels, created before the first `startForeground`:

- `recording`, id used as notification id `1001`, ongoing, type microphone.
- `downloads`, notification id `1002`, progress, a cancel action, type data sync.

`POST_NOTIFICATIONS` is requested from `MainActivity` on API 33 and newer during onboarding. Denial does not block dictation. The service still calls `startForeground`. Confirm on the test phone whether the system still shows the foreground notification. Record the result. Do not add a second permission.

`ServiceCompat.startForeground` runs at the top of `onStartCommand`, before mic or socket work, so a later failure cannot trip `ForegroundServiceDidNotStartInTimeException`. The microphone service uses `FOREGROUND_SERVICE_TYPE_MICROPHONE` and catches `SecurityException` and `ForegroundServiceStartNotAllowedException` before they leave `onStartCommand`. The download service uses `FOREGROUND_SERVICE_TYPE_DATA_SYNC` and returns `START_NOT_STICKY`. On failure, update or remove the notification and `stopSelf`.

### Build and packaging

Pin exact versions in the pull request that creates the build, after reading current docs. This plan deliberately does not name an AGP patch, an NDK patch, a JDK major, a Kotlin version, or a Compose BOM. The implementer checks:

- The Android Gradle Plugin release notes, for a version greater than or equal to 8.5.1, and the JDK that plugin supports.
- The NDK release notes, for a version greater than or equal to r28, which links 16 KB-aligned ELF by default. Confirm that default. Do not pass a 4 KB max page size.
- `android sdk list` for the real package ids of platform 37.2, one build-tools package, and that NDK. Command-line tools 15859902 deprecates `sdkmanager`; `android sdk install` is the command in that package. Slash package paths are the form the install script uses. `platforms/android-37` is not a package. Compose 1.13.1 rejects `platforms/android-37.0`. Install `platforms/android-37.2`, build-tools, platform-tools, and the NDK only. No emulator system images.
- Library versions and licenses for Compose BOM, Navigation, Lifecycle, DataStore, Room, KSP, OkHttp, MockWebServer, Coroutines, and WorkManager. Prefer the current stable line. Record each version and license in `Docs/Status.md` or the version catalog.

Sketch, with tokens rather than fake patches:

```kotlin
android {
    namespace = "app.voxlocal"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        applicationId = "app.voxlocal"
        minSdk = 29
        targetSdk = 36
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
    buildFeatures { compose = true }
}
```

`useLegacyPackaging = false` keeps JNI libraries uncompressed and zip-aligned. AGP 8.5.1 and newer aligns uncompressed JNI to the 16 KB zip boundary. Do not set `useLegacyPackaging = true`. That flag compresses `.so` files and is the documented workaround only for old AGP. We are not on old AGP.

No `x86_64` filter until an emulator variant is explicitly added. That variant would be debug-only. No 32-bit ABI.

R8 keep rules are added when `minifyEnabled` turns on. That is the release PR unless a reason forces it earlier. The rule keeps the JNI class and its native methods. A release build on a phone must load the library; CI cannot load an `arm64-v8a` `.so` on a typical x86_64 runner. CI checks that the APK contains `lib/arm64-v8a/*.so` and that the ELF alignment script passes. The device checklist has the load smoke test.

Codespace: `.devcontainer` requests 8 cores and 16 GB when the host plan allows it. Scripts are bash. No Windows paths and no home-directory paths. The dev container installs the command-line SDK only.

Actions, on every push and pull request: `./gradlew :app:assembleDebug :app:testDebugUnitTest`, upload the debug APK and the test report, cache Gradle. No emulator. No model download. After `.so` files exist, run `tools/check_elf_alignment.sh` and fail the job if any `arm64-v8a` `LOAD` segment alignment is below `0x4000`. The script uses `llvm-readelf -l` from the pinned NDK (`toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf`). If the pinned build-tools `zipalign` supports `-P 16`, also run `zipalign -c -P 16` on the APK. If that flag is absent, do not invent a replacement; the ELF check is the mandatory one. Fail the script rather than skipping it once native code is in the PR.

`.gitignore` covers `build/`, `.gradle/`, `local.properties`, `*.keystore`, `*.jks`, `.cxx/`, `*.gguf`, `*.onnx`, `*.bin`, and captured audio. Secrets are not committed. The debug keystore is the Gradle default. The release keystore exists only as GitHub Actions secrets, decoded into the runner temp directory.

---

## API / Interface Changes

There is no existing application API. These are the new boundaries. Signatures use `app.voxlocal`.

### Settings

```kotlin
data class Settings(
    val onboardingComplete: Boolean,
    val trailingSpace: Boolean,
    val durationCapSeconds: Int,
    val activeModelId: ModelId?,
)

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun setOnboardingComplete(value: Boolean)
    suspend fun setTrailingSpace(value: Boolean)
    suspend fun setDurationCapSeconds(value: Int)
    suspend fun setActiveModelId(id: ModelId?)
}
```

`setDurationCapSeconds` clamps through `DurationCapPolicy` before writing. Callers cannot store 61.

### History

```kotlin
interface HistoryRepository {
    fun observeAll(): Flow<List<HistoryEntry>>
    suspend fun get(id: HistoryId): HistoryEntry?
    suspend fun append(entry: NewHistoryEntry): HistoryId
    suspend fun updateOutcome(id: HistoryId, outcome: InsertionOutcome)
    suspend fun delete(id: HistoryId)
    suspend fun deleteAll()
}

enum class InsertionOutcome {
    NotRequested,
    ReturnedToCaller,
    Committed,
    CopyOffered,
}
```

`Discarded` is not stored, because cancel does not write a row.

### Downloads

```kotlin
interface DownloadCoordinator {
    fun observe(id: ModelId): Flow<DownloadSnapshot>
    suspend fun enqueue(id: ModelId): DownloadCommandResult
    suspend fun pause(id: ModelId): DownloadCommandResult
    suspend fun resume(id: ModelId): DownloadCommandResult
    suspend fun cancel(id: ModelId): DownloadCommandResult
    suspend fun reconcileOnStartup()
}

interface DownloadTransport {
    suspend fun open(request: DownloadRequest): OpenedDownload
}

data class DownloadRequest(val url: String, val rangeFromByteInclusive: Long?)
```

`DownloadTransport` is what unit tests fake. OkHttp implements it in `data`. Domain does not see OkHttp types, `ResponseBody`, or `Uri`.

### Dictation

```kotlin
interface DictationCoordinator {
    val state: StateFlow<DictationState>
    suspend fun start(request: StartRequest): StartResult
    suspend fun stop()
    suspend fun cancel()
}

data class StartRequest(
    val origin: SessionOrigin,
    val permissionGranted: Boolean,
    val secretField: Boolean,
    val hasInputConnection: Boolean,
)
```

`secretField` at start refuses a secret field before the panel opens. It is not the check used for `commitText`. That second check reads the `EditorInfo` delivered with the new connection after the panel finishes. `hasInputConnection` at start only means a field was focused when the user tapped start. It is not a handle the coordinator may commit on. Other origins pass `secretField = false` and `hasInputConnection = true`.

### Text commit and activity result

These two interfaces live next to their Android callers. They are not in `domain`.

```kotlin
interface TextCommitter {
    fun commit(text: String): CommitResult
}

sealed interface CommitResult {
    data object Ok : CommitResult
    data object NoConnection : CommitResult
}
```

The activity result and the recognition `Callback` are Android types and stay inside `speech`. The reducer only emits `Insert(plan)`. For `VoiceIme`, the effect behind that plan persists first, finishes `VoiceInputActivity`, arms `IME_RESHOW_DEADLINE_MS`, and calls `TextCommitter.commit` only with the connection from a later `onStartInput` for this session when that field is not secret. The coordinator cancels the wait when that input is accepted or rejected. `ImeReshowDeadlineElapsed` while still `Inserting` is delivery failed: `Completed`, outcome stays `CopyOffered`, and a following `StartRequested` is not `Busy`. A unit test supplies a fake pre-start connection, a fake post-finish connection, and a virtual clock. It fails if `commit` is invoked on the pre-start one, if the wait is armed before `finish()`, or if `onWindowHidden` from opening the panel ends the session. `NoConnection`, a secret field, a rejected commit, or the deadline with no later `onStartInput` leaves `CopyOffered` and `Completed`.

---

## Data Model Changes

No legacy data exists. Schema version 1, created in the catalog PR, contains both tables so the history PR does not need a migration. `exportSchema = true`. `fallbackToDestructiveMigration()` is forbidden. A later column change ships a real `Migration` and a reason in the PR. Room testing on a device is not a CI gate; keeping one schema through the MVP is how we avoid an untested migration.

### Room

Database name: `lvt.db`.

`download_jobs`:

| Column | Type | Notes |
| --- | --- | --- |
| `modelId` | TEXT primary key | catalog id |
| `state` | TEXT | `DownloadState` name |
| `bytesDownloaded` | INTEGER | |
| `remoteSize` | INTEGER nullable | |
| `partialRelativePath` | TEXT nullable | under `noBackupFilesDir` |
| `finalRelativePath` | TEXT nullable | |
| `checksumResult` | TEXT | `NotChecked`, `Match`, `Mismatch` |
| `errorCode` | TEXT nullable | `DownloadError` name |
| `supportsRange` | INTEGER nullable | observed from headers |
| `createdAtEpochMs` | INTEGER | |
| `updatedAtEpochMs` | INTEGER | |

`history`:

| Column | Type | Notes |
| --- | --- | --- |
| `id` | TEXT primary key | UUID |
| `createdAtEpochMs` | INTEGER | |
| `transcript` | TEXT | speech text before polish, not audio |
| `deliveredText` | TEXT | text that was inserted or offered for copy |
| `polishMode` | TEXT | `Deterministic` or `OnDeviceLlm` |
| `modelId` | TEXT | speech model id |
| `polishModelId` | TEXT nullable | set only when `OnDeviceLlm` ran |
| `durationMs` | INTEGER | captured audio duration |
| `asrDurationMs` | INTEGER | speech compute time. A measurement, not a log of text |
| `polishDurationMs` | INTEGER | polish stage time |
| `language` | TEXT nullable | only if the engine reports one |
| `insertionOutcome` | TEXT | |
| `origin` | TEXT | `SessionOrigin` name |

Do not add a destination package name, a download URL, a file path to audio, or a PCM blob.

Indexes: `history.createdAtEpochMs` so the list can order without a scan once the table is large. Planning estimate, not a measurement: a row is a short string and a handful of columns, on the order of a kilobyte, so thousands of rows stay far smaller than one model file.

### DataStore

Preferences file `settings.preferences_pb`. Keys:

| Key | Type | Default |
| --- | --- | --- |
| `onboarding_complete` | Boolean | `false` |
| `trailing_space` | Boolean | `false` |
| `duration_cap_seconds` | Int | `60` |
| `active_model_id` | String | absent. Cache of the Room active speech row, not the authority |
| `active_polish_model_id` | String | absent until Prompt 12. Same cache rule, for the polish role |

On `CorruptionException`, replace the file with defaults and log `SettingsReset`. Do not crash. Model files are not inside DataStore, so they survive. Startup repair then rewrites this cache from Room, or clears it when Room has no verified `Active` row.

### Backup exclusions

Models live in `noBackupFilesDir`, which Auto Backup skips. The XML rules are still required by the baseline and cover a database that would otherwise be included.

Both rule files are added in the catalog PR, the same PR that creates `lvt.db`, and before any pull request writes a history row. The privacy PR checks that they are still present and still name the right paths. It does not introduce them. `res/xml/backup_rules.xml` for API 29–30, and `res/xml/data_extraction_rules.xml` for cloud backup and device-to-device on API 31 and newer, exclude:

- database domain: `lvt.db`, `lvt.db-wal`, `lvt.db-shm`
- file domain: `models` (and the same relative path if a future change puts models under `filesDir`)

Both `<cloud-backup>` and `<device-transfer>` must exclude those paths. A missing `<device-transfer>` block means device-to-device copies everything that is not already in `noBackup` or cache. Cache audio is under `cacheDir`, which is not backed up. Partials are under `noBackupFilesDir`.

DataStore is allowed to restore. `active_model_id` is only a cache of the Room `Active` row. After a restore that brought preferences and not the model file, startup repair clears the cache and does not load. History does not restore. That is intentional. Transcripts must not ride along in Google backup or a phone-to-phone transfer.

An app update must not wipe `noBackupFilesDir`. Do not put models in `cacheDir`. Deleting a model deletes both the final file and any incoming partial.

### What is not stored

Audio, contacts, the focused app’s package name, clipboard contents, keystrokes, field text, download URLs with query strings, or account tokens. There is no account.

---

## Alternatives Considered

### Speech runtime

| Option | What it would give us | Why it is not the MVP choice |
| --- | --- | --- |
| **transcribe.cpp** | GGUF, Whisper-class and Parakeet-class models, vendored Silero, MIT, CPU, one native library. This is the Handy project’s runtime. An existing Android app shows the direction is possible. | The Android build, 16 KB alignment, and phone speed are unproven in this repo. That is what the spike is for. |
| **sherpa-onnx** | Published Android artifacts, Parakeet, Whisper, and Silero as ONNX. | A second runtime and a different file format. Catalog entries cannot mix GGUF and ONNX for one engine. Switching throws away any pinned GGUF. It is the fallback only after transcribe.cpp fails compile, load, or alignment, and only after that failure is written down and reviewed. |
| **whisper.cpp** | A well-known Whisper runtime. The first model is Whisper, so this runtime could load it. | transcribe.cpp already runs Whisper GGUF and leaves room for a later non-Whisper model without a second engine. whisper.cpp is not a dependency unless transcribe.cpp and sherpa-onnx both fail and the owner accepts a Whisper-only runtime. Not in the same week as a failed spike. |

**Decision:** spike transcribe.cpp. Ship one engine. Do not add sherpa-onnx in the spike PR.

### How text gets into other apps

| Option | What it would give us | Why it is not the design |
| --- | --- | --- |
| **RecognitionService first, then the recognize-speech activity, then a thin voice IME** | Keyboards that already call `SpeechRecognizer` keep their own keys and insert our text. The activity covers `RECOGNIZE_SPEECH`. The IME covers keyboards that never delegate, which is the expected Gboard case. | The user must select a voice-input provider, and Gboard users must switch input methods for that moment. Onboarding has to say so. |
| **A full custom keyboard as the primary path** | `commitText` works while our keyboard is selected. | It only works while our keyboard is selected. It does not reproduce the system speech path. A QWERTY keyboard is a different product and will be judged as one. |
| **Floating button over the current keyboard** | The user keeps Gboard. A button starts recording. The check mark places text in the focused field. | Added on 27 December 2026. It needs Display over other apps and an Accessibility service. The service reads the focused field only to place text. Password fields stay blocked. It does not capture keystrokes or perform gestures. The microphone still starts from `BubbleMicActivity`. |

**Decision:** the four-path order in the baseline. The voice IME is start, stop, cancel, status, the system picker, and `commitText` on the connection delivered after the panel finishes. The wait for that connection is armed only after `finish()` and ends at `IME_RESHOW_DEADLINE_MS` if `onStartInput` does not arrive, so the session reaches `Completed` and the next dictation is legal. It refuses password fields at the start tap and again on that later connection. It does not read the field.

### App technology

| Option | What it would give us | Why it is not the choice |
| --- | --- | --- |
| **Kotlin, Compose, the Android SDK** | The components we must ship (`RecognitionService`, input method, foreground services, JNI) are Kotlin- or Java-shaped. Coroutines match the async work. A .NET developer’s architecture habits still apply. | The language is new to the owner. The plan therefore keeps business rules in pure Kotlin and explains the framework pieces in place. |
| **.NET MAUI** | C# for the owner. | MAUI would still need a custom Android binding for the recognition service, the IME, the foreground services, and JNI. That binding is the hard part, with a worse debugging story. |
| **Flutter or React Native** | A familiar UI toolkit. | Same problem. Platform channels would wrap every component that matters, and native packaging for 16 KB would still be ours. |
| **Kotlin Multiplatform shared with a future iOS app** | A head start on iOS. | iOS is out of scope until the Android MVP works. A shared module now would invent an iOS design the baseline forbids. |

**Decision:** Kotlin. Do not introduce MAUI, Flutter, React Native, or KMP in this repository’s first release.

### Dependency injection and downloads

These were also settled, and they are recorded so a later PR does not “simplify” them.

- **Hilt now** would hide the object graph behind annotations before the graph exists. One `AppGraph` is readable at this size. Hilt waits until that file is hard to follow, which is not an MVP trigger.
- **WorkManager as the only downloader** would defer an interactive transfer and is the wrong owner for a multi-hundred-megabyte download the user is watching. It is also forbidden from owning the microphone. The data-sync foreground service owns the interactive socket. WorkManager only retries an unattended, already-started download after process death.

---

## Security & Privacy Considerations

### Threat model

| Threat | Severity | Response |
| --- | --- | --- |
| A model file is tampered in transit | High | HTTPS, redirect scheme check, SHA-256 before rename, second hash on activate. No pinning, because a pin we cannot rotate from a server would brick installs. |
| A bad file replaces a good one | High | Rename only after a match. Activation refuses `Failed` and `Mismatch`. Delete of the active file is refused while it is active or while inference is busy. |
| Transcripts or audio leave the device in backup | High | History database excluded from cloud and device-to-device rules. Models and partials in `noBackupFilesDir`. Audio only in `cacheDir`, and deleted after the session. |
| Transcripts or audio leave in logs or a crash SDK | High | No telemetry and no crash SDK. The logger has no string message parameter. Intents are not dumped. |
| Another app starts our exported activity to turn on the mic | Medium | The panel is visible, the microphone notification is ongoing, and cancel is on screen. We do not record in the background because an intent arrived while the activity is stopped. This is the same exposure as any `RECOGNIZE_SPEECH` handler. |
| A keyboard asks our `RecognitionService` to download a model | Medium | `onTriggerModelDownload` fails and does not start `ModelDownloadService`. |
| The voice IME is used on a password field | High | Secret input types never start a session. The same check runs again on the `EditorInfo` delivered when the IME is shown after the panel finishes, and a secret field is not committed. |
| The IME reads the field or keystrokes | High | The commit interface cannot read text. No QWERTY. |
| Cleartext or a token in a query string | Medium | Production client rejects non-HTTPS. Logs may include scheme and host only, never path or query. |
| Process killed under memory pressure | High | One resident model. Transcript is in Room before insertion. PCM is not kept. |
| User expects cloud quality and we “fix” a slow model by uploading audio | High | Forbidden. The spike tries a smaller Whisper model or rejects the candidate. |

### Permissions and user-visible behavior

`RECORD_AUDIO` is a runtime permission requested from `MainActivity` only, with a short explanation of dictation before the system dialog. Denial leaves Home in a permission-needed state. The app does not send the user to a battery-optimization screen.

`INTERNET` is for the model the user downloads and for nothing else. After that download, airplane mode must still transcribe. That is a device-checklist row.

`POST_NOTIFICATIONS` exists so Android 13 and newer can show the recording and download notices. It is not a precondition of `startForeground`.

### Release logging boundary

`AppLog.event` accepts a `LogCode` and a map of field name to either a `Long` or a string token. There is no free-form message parameter. A string is accepted only when the key is one of:

- `modelId`, the catalog id, never a URL or a file path
- `engineVersion`, only the string returned by `nativeVersion`
- `state`, the enum name of a session state, download state, origin, or error. Never `ordinal()`

Any other string key throws in debug and is dropped in release. Numbers cover HTTP status, byte counts, durations, sample rate, and `WorkInfo.getStopReason()`.

Never logged, in debug or release:

- PCM samples or RMS series that could reconstruct speech
- transcripts, partial hypotheses, cleanup output
- clipboard contents
- input-connection text
- full URLs, paths, or query strings
- Android id, serial, or advertising id

Debug builds may log state-transition codes at info. Release builds log warning and error codes only. No build has a remote sink.

### Native and supply chain

- Pin `transcribe.cpp` by commit in the spike ADR. Do not vendor model weights.
- Record third-party licenses next to the version catalog when each library is added.
- The app license is MIT, chosen by the owner on 21 December 2026. Prompt 13 adds a root `LICENSE` file. Do not substitute another license. Third-party notices are still listed as each library is added. The MIT grant does not license model weights.
- R8 must not strip JNI entry points once minify is on.
- CI fails a 4 KB-aligned `arm64-v8a` library.

### Play

A public privacy policy is required before a Play upload. It is a static page generated from `Docs/Privacy.md`. It is not a backend. Play publishing is manual. The repo has no publisher plugin and no Play credentials in git. Foreground-service declarations in the Play Console are checked against the policy current at release time, not against this paragraph. Keep the permission rationale in `Docs/` so that form can be filled without inventing a new purpose.

---

## Observability

There is no metrics pipeline, no tracing collector, and no alerting product. “Observability” here means what a developer can see in logcat and what the device checklist records.

| Signal | Where | Allowed content |
| --- | --- | --- |
| Session transition | logcat via `AppLog` | origin and state enum names, error code, duration ms, sample rate, PCM byte count |
| Download transition | logcat via `AppLog` | `modelId` catalog id, state enum name, HTTP status number, byte count, error code, worker stop-reason number |
| Native failure | logcat | engine error code, and `engineVersion` from `nativeVersion` |
| UI | the screen | error code in words a person can act on, without the URL and without a stack trace |

Do not log at a higher rate than state changes and errors. The audio reader must not log per buffer.

No dashboards. A failed checksum, a failed alignment check, or a red unit test fails the pull request. A failed phone check stays “not run” or “failed” in `Docs/DeviceChecklist.md` and blocks the MVP claim. It does not block merging unrelated documentation, but it does block marking Prompt 7, 8, or 9 complete.

Crash handling is the platform dialog only. Do not persist intent extras to disk on a crash. Those extras can contain the transcript.

---

## Rollout Plan

There is no feature-flag service and no remote config. A behavior is either in the binary or it is not. The polish path is not in the MVP pull requests, so it is off because it is absent. Do not add a disabled LLM toggle “for later.”

| Stage | Who installs | Artifact | Rollback |
| --- | --- | --- | --- |
| 1. Sideload | Owner, from the phone browser | Actions debug APK | Uninstall, or install an older debug APK from Actions. Debug signing is the Gradle debug key. |
| 2. Release candidate | Owner, still sideload | Signed release APK from Actions. AAB is uploaded as an artifact and is not how the phone is installed | Install the previous signed APK. This requires the same release key. A debug build and a release build do not upgrade in place over each other. |
| 3. Play, later, manual | The owner, outside this repo | The AAB from stage 2, after the privacy page is hosted and the current Play target-API and foreground-service forms are checked | Play’s own halt/rollback. Still no plugin in the repo. |

Stage 2 signing: GitHub secrets hold the keystore bytes and passwords. The workflow writes them to the runner temp directory, signs `assembleRelease` and `bundleRelease`, and uploads the artifacts. It does not call any Play API. The repo contains no keystore.

Model rollback does not require an app rollback. The user can deactivate or delete the model. If a catalog update must refuse a file that was already installed, that update marks the id incompatible and will not load it. It still does not delete the bytes until the user deletes the model, so a bad catalog change cannot wipe the only good file without a tap.

Database rollback: because destructive migration is forbidden, a bad schema ships forward with a migration, or the PR is reverted before anyone installs it. Do not tell the owner to clear storage as the MVP’s rollback plan.

Onboarding and Gboard copy can change in a normal pull request. There is no experiment framework.

Prompt 12 is the polish-model pull request. It waits until the speech-loop checks are green. It does not unload the speech model. A failure delivers the deterministic text. The session type and the history columns are already in place, so this pull request does not restructure them.

---

## Open Questions

No settled decision is reopened. The owner closed the product choices on 21 December 2026:

- Application license: MIT. Prompt 13 writes the root `LICENSE` file. Do not write a different license.
- First speech model: OpenAI Whisper Small, multilingual. The exact GGUF file is not chosen yet.
- Text polish stays on the device. The language-model file is not chosen yet. Cloud polish is not a choice.
- Test device: the owner’s iQOO Neo 6, Android 14, Funtouch OS 14, RAM reported as 8 + 8 GB. Recorded in `Docs/Status.md` on 21 December 2026.

Decided identity: display name VoxLocal, tagline “Voice AI. Completely on-device.”, `applicationId` and namespace `app.voxlocal`. The owner has no domain. Do not change the id. A later change does not carry the model or the history.

Verification tasks, not product changes. The implementer records the answer. They do not guess:

- The public ungated Whisper Small GGUF: URL, byte size, the license text on that file’s card, and the SHA-256 recomputed from the download. Those go in `Docs/adr/007-first-asr-model.md` only after the file is fetched and the phone measurement exists.
- The personal phone’s marketing name, Android version, and RAM are recorded in `Docs/Status.md`: iQOO Neo 6, Android 14, Funtouch OS 14, 8 + 8 GB.
- Exact AGP, NDK, JDK, Kotlin, and library patches, pinned in the build PR after the current docs and `android sdk list` are read. `sdkmanager` in command-line tools 15859902 is deprecated.
- Whether `Settings.ACTION_VOICE_INPUT_SETTINGS` on that phone opens voice-input provider selection or a different input screen.
- Whether the system bind of `RecognitionService` allows `startActivity` (`BIND_ALLOW_ACTIVITY_STARTS` on API 34) so `VoiceInputActivity` can become the resumed component that starts `RecorderService`. If that start is blocked, write it in `Docs/Status.md` and stop. Do not start the microphone service from the recognition service or the IME, and do not add an overlay or a permission.
- The `RecognitionService` XML attributes and `onTriggerModelDownload` overloads in the pinned `android.jar`.
- Whether a keyboard requires `onCheckRecognitionSupport` before it will call us.
- Headset and Bluetooth capture, listed as a known limitation until tried.
- Real-time factor, load time, peak memory, and stop-to-text time of the Whisper Small GGUF. Unmeasured until the phone test writes them down.
- The polish GGUF: URL, size, card license, recomputed SHA-256, peak memory with the speech model still loaded, and polish duration. `Docs/adr/008-polish-model.md` only after that fetch and that phone measurement. Unmeasured until then.

If a current SDK document contradicts the baseline, stop and write the contradiction in `Docs/Status.md`. Do not redesign in the same pull request.

---

## References

- Baseline: [f:\Projects\LocalVoiceToText\Docs\InitialAnalysis.md](InitialAnalysis.md)
- Engine to spike: [transcribe.cpp](https://github.com/handy-computer/transcribe.cpp), MIT. Pin a commit at spike time. Do not float on the default branch.
- Fallback engine, not in the spike PR: sherpa-onnx, only after a reviewed failure of compile, load, or 16 KB alignment.
- [RecognitionService](https://developer.android.com/reference/android/speech/RecognitionService), reference current as of 17 December 2026. `SERVICE_INTERFACE` is `android.speech.RecognitionService`. `SERVICE_META_DATA` is `android.speech`.
- [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) error and result constants.
- [RecognizerIntent](https://developer.android.com/reference/android/speech/RecognizerIntent), including `ACTION_RECOGNIZE_SPEECH`.
- [Settings.ACTION_VOICE_INPUT_SETTINGS](https://developer.android.com/reference/android/provider/Settings), value `android.settings.VOICE_INPUT_SETTINGS`, API 21. Resolve it before starting it. The official description is input-method configuration. Confirm the screen on the test phone.
- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), microphone and data sync.
- [Background start restrictions and while-in-use limits](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).
- [dataSync timeout](https://developer.android.com/develop/background-work/services/fgs/timeout): 6 hours in 24 hours for apps targeting API 35 and higher, then `Service.onTimeout`.
- [16 KB page sizes](https://developer.android.com/guide/practices/page-sizes): AGP 8.5.1 or newer, uncompressed JNI, NDK r28 or newer for 16 KB ELF alignment by default.
- [Auto Backup](https://developer.android.com/identity/data/autobackup) and the separate full-backup and data-extraction rule files.
- [JniLibsPackaging.useLegacyPackaging](https://developer.android.com/reference/tools/gradle-api/8.5/com/android/build/api/dsl/JniLibsPackaging): false, or null with `minSdk` 23 or higher, stores `.so` files uncompressed and page-aligned. Set false explicitly.

---

## Key Decisions

| Decision | Rationale |
| --- | --- |
| Kotlin, Compose Material 3, one `:app` module, `AppGraph` constructor injection | Baseline. The framework surface is Android-native. A second Gradle module waits on a measured CMake cost in the spike. Hilt waits until the root is hard to follow. |
| Display name VoxLocal, tagline “Voice AI. Completely on-device.” | The owner chose both on 21 December 2026. The launcher label is `VoxLocal`. Onboarding and About show the tagline. The words “Voice AI” mean on-device speech and on-device polish. They do not add a chat product or a cloud model. |
| `applicationId` and namespace `app.voxlocal` | The owner has no domain and chose this id. It is the Play id and the Kotlin package root. Changing it later is a second install, and the model and history do not move. |
| App license MIT | The owner chose MIT on 21 December 2026. Prompt 13 adds the root `LICENSE` file. Model weights keep their own license. |
| First model is OpenAI Whisper Small | The owner chose the multilingual small Whisper model on 21 December 2026. transcribe.cpp loads one GGUF of it. The file, URL, and SHA-256 wait for the spike. A slow result tries Whisper Base, then Tiny. |
| Test device is the owner’s personal phone | Sideload, microphone, insertion, and speed use that phone. The checklist records the marketing name, Android version, and RAM from the device. |
| Domain state machines, Android at the edges | A .NET-shaped engineer can test the product rules with JUnit. `domain` imports no `android.*` types. |
| transcribe.cpp first, one speech engine, Silero only through that engine | The first speech model is Whisper Small, and this engine loads that GGUF. A second ONNX Runtime just for VAD is forbidden. sherpa-onnx is a reviewed fallback, not a second shipping engine. whisper.cpp is not a dependency. llama.cpp is the polish runtime in Prompt 12, not a second speech engine. |
| Insertion order: `RecognitionService`, recognize-speech activity, thin voice IME, copy action | That is how existing keyboards already insert speech. A full keyboard does not reproduce it. Gboard is expected not to use the first two paths; the UI stays tentative until a phone confirms it. |
| `RecorderService` is the only `AudioRecord` owner, and only a resumed activity starts it | `MainActivity` or `VoiceInputActivity` calls `startForegroundService`. The recognition service and the IME hand off to that panel. `START_NOT_STICKY`, and `onStartCommand` catches the foreground-service exceptions. API 31+ passes an `AttributionSource` through the in-process coordinator, not a `Context` in an `Intent`. |
| Tap-to-toggle, 60-second cap, cancel discards, stop persists first | There is no safe global hold-to-talk shortcut. The cap bounds RAM. History is the recovery path when insertion or the process fails. |
| 250 ms minimum before inference | Engineering floor against an empty clip. Not a tuned VAD. VAD comes after the first untrimmed transcript. |
| 3000 ms IME reshow deadline | Engineering deadline so a missed `onStartInput` cannot leave a voice-IME session in `Inserting`. Armed only after `VoiceInputActivity.finish()`. Not a measured keyboard latency and not a benchmark. |
| Pure Kotlin resampler, with an unmeasured 31-tap starting filter | 48 kHz to 16 kHz is the common integer ratio and the length and DC behavior can be unit-tested. Tap length and cutoff are not a measured anti-alias design. Perceived quality is a device-checklist row. A native resampler would be a second native dependency. |
| Room for history and download jobs, DataStore for settings, models in `noBackupFilesDir` | Matches the baseline stores. `noBackupFilesDir` plus XML rules, added in the same PR as `lvt.db`, keep transcripts and weights out of cloud backup and device-to-device transfer. |
| Room owns `Active`; DataStore `active_model_id` is a cache repaired on startup | The two stores cannot share a transaction. Speech loads the Room row only. Startup trusts Room when the file and checksum match, and otherwise clears both. |
| Same-volume rename only after SHA-256, free space at size plus 20 percent, fixtures cannot hit the network | A bad file never becomes active. Interactive downloads use the data-sync foreground service. WorkManager only resumes an unattended transfer after process death. |
| OkHttp behind `DownloadTransport` | The baseline allows an OkHttp bias. Tests do not need the production TLS stack to prove the state machine. The production client has no cleartext switch. |
| IME UI is Compose with an explicit lifecycle owner | The app UI stack is Compose. `InputMethodService` is not a `ComponentActivity`, so the lifecycle has to be supplied. A View fallback requires a written blocker. |
| Logging is codes, numbers, enum names, and two string tokens | There is no analytics SDK and no remote sink. String fields are only `modelId`, `engineVersion`, and `state`. A transcript still cannot be passed. |
| Versions are pinned in the build PR after checking docs | Naming a patch in this plan would invent a version. The floors are compile/target SDK 36, min SDK 29, AGP at least 8.5.1, NDK at least r28, `arm64-v8a` only. |
| CI is unit tests, a debug APK, and later the 16 KB ELF check | Emulators do not prove the microphone, thermals, or model speed. They are not a merge gate. |
| Polish is a stage from the first transcript; the language model waits for a combined measurement | Unloading speech to load an LLM makes every utterance wait on model load, which cannot feel like Wispr Flow. Deterministic polish, the `Polishing` state, and both history strings ship first. Prompt 12 loads llama.cpp only if both models fit, and a miss delivers the deterministic text. |
| Release artifacts are signed in Actions and not published | Sideload uses the APK. The AAB is for a later manual Play upload. No keystore in git. |

---

## Risks

| Risk | Severity | What the implementing agent does |
| --- | --- | --- |
| transcribe.cpp does not compile, does not load, or the `.so` is 4 KB aligned | High | Stop the spike. Write the concrete failure in `Docs/adr/006-runtime-pending.md` and `Docs/Status.md`. Do not add sherpa-onnx in that PR. A later reviewed PR may replace the engine with sherpa-onnx and change the catalog format to ONNX. Do not ship both. Do not start whisper.cpp in that same week. |
| The measured model is slower than speech, or stop-to-text on a short clip misses 1500 ms | High | Do not upload audio. Measure Whisper Base, then Whisper Tiny, on the same phone. If those also fail the bar, the ADR rejects them and check 4 stays open. Do not switch family in that change. A faster family is a later measured row. |
| The model card license is stricter than we can ship, or a converted GGUF does not keep the MIT terms OpenAI publishes for Whisper | High | Do not add the row. The engine license does not license the weights. |
| Gboard does not call us | Medium | Expected. Ship the voice IME and keep the UI wording tentative until the checklist row is passed. |
| `startActivity` from `RecognitionService` is blocked even with `FLAG_ACTIVITY_NEW_TASK` | High | The flag is required and is not a substitute for `BIND_ALLOW_ACTIVITY_STARTS`. If the start is still blocked, do not start `RecorderService` from the recognition service or the IME. Write the SDK result in `Docs/Status.md` and stop that PR. The floating button is a separate path, and its microphone still starts from a resumed activity. The in-app mic on `MainActivity` still stands. |
| `startForeground` throws even from the resumed activity | High | `onStartCommand` catches `SecurityException` and `ForegroundServiceStartNotAllowedException`, signals `StartFailed`, `stopSelf`, returns `START_NOT_STICKY`. Do not open `AudioRecord`. |
| The process is killed while models are loaded or text is being inserted | High | Persist the transcript and the delivered text first. Keep the speech model. Do not load the polish model until the combined measurement fits. `START_NOT_STICKY` so the mic does not come back on its own. |
| The polish model makes every utterance slow | High | Do not unload speech to load it. `POLISH_DEADLINE_MS` (2000, an engineering deadline) delivers the deterministic text. If the phone usually hits that deadline, the ADR leaves the language model unloaded. |
| dataSync service hits the 6-hour timeout or `onTimeout` | Low | Pause, keep the partial, `stopSelf`. Do not loop-restart. |
| Codespaces disk fills with SDK images | Medium | Install only the pinned platform, build-tools, platform-tools, and NDK. No emulator images. |
| Play later rejects the recognition service or the foreground-service declaration | Medium | Keep the rationale in `Docs/`. Re-read the policy at Prompt 13. Do not publish from CI. |
| Users think the voice IME is a normal keyboard | Medium | Call it voice input in every user-facing string. No QWERTY. |
| A redirect to HTTP or a tokenized URL is logged or fetched | Medium | Reject non-HTTPS in the production client. Log scheme and host only. |
| Backup copies history or models | High | `noBackupFilesDir`, both XML rule sets, and the startup test that a missing model file clears the active id. |
| R8 removes JNI in the release build | High | Keep rules in the release PR. Phone smoke test loads the library. CI cannot load `arm64-v8a` on an x86_64 runner, so CI checks packaging and ELF alignment instead. |
| Headset or Bluetooth mic behavior differs | Low | Known limitation until the checklist row passes. Do not add phone-state or Bluetooth permissions to probe it. |
| Recognition metadata copied from memory is wrong | Medium | Read the pinned platform `attrs` and javadoc in that PR. The shapes in this plan are labeled unverified on purpose. |
| Fixture catalog is left downloadable | Medium | `isFixture` rejects enqueue and activate. CI grep: production catalog entries shipped before the ADR are fixtures. |
| VAD work blocks the first transcript | Medium | Ship untrimmed first. VAD failure falls back to the full clip. If it slips, write the follow-up and finish the milestone. |

---

## Test matrix

### Automated, every pull request

Command, from the repository root, in Codespaces or Actions:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

That command is the acceptance command from Prompt 2 onward. A green compile is not a substitute for the unit tests. A green unit test is not a substitute for a phone check.

CI greps, added once the packages exist:

- `app/src/main/kotlin/app/voxlocal/domain` contains no `import android.` and no `import androidx.`
- `app/src/main/kotlin/app/voxlocal/data` contains no `RecorderService`, `AudioRecord`, or `app.voxlocal.speech`
- `app/src` user-facing strings do not contain `Handy` or `cjpais`. The baseline document is allowed to name them and is not part of this grep.
- `app/src/main/kotlin/app/voxlocal/speech` contains no `import app.voxlocal.ui`.

Later, once `.so` files exist:

```bash
tools/check_elf_alignment.sh
```

The script fails if any packaged `arm64-v8a` library has a `LOAD` alignment below 16384. It also fails if `useLegacyPackaging` is true.

| Behavior | Layer | PR that adds it |
| --- | --- | --- |
| Onboarding and empty home/models/history states | ViewModel unit tests. Compose or Robolectric for empty copy | App shell |
| Duration cap clamp, trailing-space cleanup | Domain unit tests | App shell for cleanup and cap policy; recorder PR uses them |
| Download legal and illegal transitions | `DownloadStateMachine` | Catalog |
| One active model per role, incompatible abi/engine, delete while active, delete while busy | `ActivationPolicy` / `DeletePolicy` | Catalog |
| DataStore cache disagrees with Room `Active` | Startup repair: trust Room when the file and checksum match, otherwise clear both | Catalog |
| Fixture cannot enqueue or activate | `DownloadCoordinator` with the production fixture | Catalog and downloader |
| Checksum mismatch does not rename and cannot activate | Fake transport plus policy | Downloader |
| HTTP 200 after a partial resets the digest; the hash is of the replacement body only | Fake transport | Downloader |
| Resume appends and the final hash matches a non-fixture test entry | Fake transport | Downloader |
| HTTP redirect to HTTPS succeeds; redirect to HTTP is `RedirectRejected` | MockWebServer against the production client factory, test trust manager only in `src/test` | Downloader |
| Free-space refusal, size mismatch, cancel, offline | Fake transport | Downloader |
| Process-death recovery moves `Downloading` to `Paused` and does not delete the partial | `reconcileOnStartup` unit test | Downloader |
| Resampler ratios and DC | `PcmResampler` | Recorder |
| Cancel writes no history and no insertion effect, including cancel during `Polishing` | `SessionReducer` | Recorder for in-app; extended when insertion plans exist |
| Polish failure or the polish deadline still persists deterministic text | `SessionReducer` | Recorder for the deterministic stage; Prompt 12 adds the deadline case |
| Stop persists even when the insert effect will fail | Reducer | Recorder, then IME |
| Empty and failed transcribe invent no text | Reducer | Recorder |
| Short clip does not call infer | `CaptureClosed` under `MIN_TRANSCRIBE_DURATION_MS` | Recorder |
| `AudioOverrun` discards and does not infer | Reducer | Recorder |
| Secret field does not emit `StartForegroundMic` | Reducer | Voice IME |
| Password detection uses class and variation masks | Robolectric `InputSensitivity` | Voice IME |
| `commitText` uses only the post-finish connection, and a missed show ends `Inserting` | Fake `TextCommitter` and a virtual clock. Arm `IME_RESHOW_DEADLINE_MS` only after `finish()`. A pre-start connection must not be committed. `onWindowHidden` from opening the panel is not failure. Success is a later `onStartInput` for this session with `isSecret` false, then `commitText`, then `Completed` with `Committed`. A secret field, a failed commit, or the deadline with no later `onStartInput` is `Completed` with `CopyOffered`, and the next `StartRequested` is accepted | Voice IME |
| History delete one and delete all | Repository test with an in-memory Room database if the test artifact runs on the JVM; otherwise a fake repository plus a DAO test only if it stays in `testDebugUnitTest` | Recorder for the repository; evidence PR fills gaps |
| Home, models, and history view models | ViewModel tests with fakes | App shell, extended as features appear |
| Backup rule files mention `lvt.db` and `models` | A JVM test that reads the XML from the module resources, or a source test that reads the files from disk | Catalog. The privacy PR re-checks the same files |
| Worker class does not start the microphone | Package grep above | Downloader |

MockWebServer and the in-memory fakes use small bodies. CI must not download a real model. Robolectric is allowed for the input-type mapping test (`InputSensitivity` equals the `InputType` constants) and for empty Compose states. It is not required for the reducer.

No `androidTest` merge gate. Do not add an emulator job.

### Device checklist

`Docs/DeviceChecklist.md` is created in the evidence PR and may be sketched earlier. Rows start as `not run`. Nobody marks `passed` without a date and the phone identity. The phone identity is the open question, filled in when the owner names it.

Rows: first install of the debug APK from the browser; permission denial; voice-input settings screen actually reached; model download; airplane-mode dictation after the model is installed; stop-to-text time for a short clip with the speech model already warm; cancel inserts nothing; stop keeps text when insertion fails; polish deadline or polish failure still inserts the deterministic text; both models resident, or the ADR that rejected the language model; insertion from a non-Gboard keyboard that uses the speech API, with the panel resumed before the mic starts; insertion from our voice input into a notes field after the panel finishes and the IME is shown again, using `commitText` on that new connection; Gboard behavior; password field does not record; low storage refuses the download; process kill during download leaves the partial and a `Paused` row; process kill during inference leaves a history row if persist had happened, and does not leave a PCM file; headset or Bluetooth mic; perceived resample quality; a notification duck does not abort dictation; a call or real focus loss does; clipboard is cleared only after leaving our UI and coming back; `BIND_ALLOW_ACTIVITY_STARTS` result for the recognition service; release build loads the native library.

Prompt 7 is not complete until airplane-mode in-app dictation has been seen on a phone. If the agent cannot run the phone, the milestone stays open. Do not substitute a fake engine and call it done.

### 16 KB check

Mandatory in CI from the engine PR onward. The implementer writes `tools/check_elf_alignment.sh` against the real `llvm-readelf -l` output of that PR. This plan does not include a sample of that output, because we have not built the library.

---

## PR Plan

Prompt 0 is standing rules for the agent. It is not a pull request. Prompt 12 is the on-device polish model and is PR 12. Prompt 13 is the release-candidate PR. It produces signed artifacts and does not publish. Do not start the speech native PR before the app shell and the download state machine are merged. Do not start llama.cpp before the speech loop has been seen on the phone.

### PR 1 — Lock the architecture into repo docs

- **Maps to:** Prompt 1
- **Depends on:** none
- **Files:** `Docs/Status.md`, `Docs/adr/001-kotlin-android.md`, `Docs/adr/002-insertion-paths.md`, `Docs/adr/003-engine-strategy.md`, `Docs/adr/004-storage-and-backup.md`, `Docs/adr/005-ci.md`, `Docs/adr/006-runtime-pending.md`
- **Description:** Milestone table and acceptance checkboxes copied from the baseline, plus the component list. Six ADRs that restate language, insertion, the pending engine spike, storage and backup, and CI. Record the decided license (MIT), the first speech model to measure (OpenAI Whisper Small, file not yet pinned), on-device polish (deterministic first, language model not chosen, no cloud polish), and the test device (the owner’s personal phone, marketing name not yet copied from the device). No application code. No model URL and no checksum. `006` says transcribe.cpp is the first engine to spike, the speech port is a session, polish is a separate port, and neither spike has run. Disagreements, if any, go under Challenges in `Docs/Status.md` and the PR stops for review.

### PR 2 — Codespaces and CI build a debug APK

- **Maps to:** Prompt 2
- **Depends on:** PR 1
- **Files:** `.devcontainer/**`, `.github/workflows/android.yml`, `.gitignore`, `gradle/libs.versions.toml`, Gradle wrapper, `settings.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, a blank Compose `MainActivity`, `Docs/Setup.md`, an update to `Docs/Status.md`
- **Description:** Linux dev container, 8 cores and 16 GB when the plan allows, command-line SDK only. Pin AGP at or above 8.5.1, NDK at or above r28, and the JDK that AGP’s current docs require, after checking those docs. `compileSdk` 37.2, `targetSdk` 36, `minSdk` 29. The owner accepted compile SDK 37 on 21 December 2026 because current stable Compose requires it. Actions run 1 required minor 2. Do not raise `targetSdk` in that change. `namespace` and `applicationId` are `app.voxlocal`. Do not substitute another id. `app_name` is `VoxLocal`. A `tagline` string resource is `Voice AI. Completely on-device.` `abiFilters` is `arm64-v8a`. `useLegacyPackaging` false. The blank manifest sets `android:allowBackup="false"`. No emulator packages, no release secrets, no machine-specific paths. The workflow runs `./gradlew :app:assembleDebug :app:testDebugUnitTest`, caches Gradle, and uploads the APK and test results. `Docs/Setup.md` explains how to open the Codespace and sideload the APK from the phone browser without adb. Record the real command result in `Docs/Status.md`.

### PR 3 — App shell and empty screens

- **Maps to:** Prompt 3
- **Depends on:** PR 2
- **Files:** `app/src/main/kotlin/app/voxlocal/ui/**`, `domain` screen-state types, `TranscriptCleanup`, `DurationCapPolicy`, DataStore keys `onboarding_complete`, `trailing_space`, and `duration_cap_seconds` (default 60, clamp `1..60` until a device test raises the absolute max), navigation, theme, unit tests, the domain-import grep
- **Description:** Onboarding, Home, Models, History, Settings, and Model detail. Material 3 and edge-to-edge. Onboarding and About show VoxLocal and the tagline. The launcher label stays `VoxLocal` with no tagline. Settings shows the duration cap and the trailing-space switch even though recording does not read them until the recorder PR. Home shows a mic control, an idle state, a placeholder for the active model, and an empty delivered text. Models shows an empty speech section and an empty polish section whose copy says the language model is not available yet. No switch claims polish is on. Copy says downloads and transcription are not available yet. `AppGraph` and a `ViewModelProvider.Factory` exist, even if only settings are wired. Room is not required yet. Tests cover view-model state, the cap clamp, and empty screens via Compose tests or Robolectric, on the JVM. The Prompt 2 Gradle command still passes. No screen claims a model can download or transcribe.

### PR 4 — Catalog and download state machine

- **Maps to:** Prompt 4
- **Depends on:** PR 3
- **Files:** `domain/model/**`, `FixtureCatalog`, Room `lvt.db` with `download_jobs` and an empty `history` table at schema version 1, DataStore cache key `active_model_id`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`, manifest `allowBackup="true"` plus both backup attributes, activation and delete policies, startup repair, tests
- **Description:** One speech fixture with the fake `.invalid` URL and `FIXTURE_SHA256_SENTINEL`, `isFixture = true`, role `Speech`. No polish fixture and no network call. Room is the authority for the active model of each role; DataStore is the cache, repaired when they disagree. History schema version 1 includes `transcript`, `deliveredText`, `polishMode`, `asrDurationMs`, and `polishDurationMs` before any row is written. Tests cover legal transitions, illegal transitions, one active model per role, incompatible abi, deletion of an active row, deletion while busy, and the repair cases. Production code cannot enqueue a fixture. The backup rules ship in this PR, before any history row is written, and a test asserts they name `lvt.db` and `models`. `exportSchema` true. No destructive migration.

### PR 5 — Durable downloader

- **Maps to:** Prompt 5
- **Depends on:** PR 4
- **Files:** `DownloadTransport`, `OkHttpDownloadClient`, `DownloadExecutor`, `ModelStore`, `ModelDownloadService`, `DownloadResumeWorker`, manifest service and permissions for data sync, the WorkManager `SystemForegroundService` merge after checking the pinned artifact, `reconcileOnStartup`, MockWebServer tests, `Docs/Status.md` note that kill-and-resume on a phone is still manual
- **Description:** HTTPS only, range resume, free-space check, same-volume rename, checksum of the finished partial from byte 0 before the file can become `Downloaded`. A `200` that replaces a partial truncates the file and resets the digest. Partials stay in `models/incoming`. `ModelDownloadService.onStartCommand` returns `START_NOT_STICKY`. User resume cancels unique work `download:{modelId}` and then starts that service. WorkManager is only the unattended retry, uses `ForegroundInfo` type data sync, and does not reference the microphone. If the worker is stopped, the row stays `Paused` and the partial stays. `onTimeout` pauses and stops without starting another data-sync service. Tests use a non-fixture entry built in memory, not the production fixture. They prove a bad checksum cannot become active, a resumed body hashes correctly, and a full-body `200` after a partial does not include the discarded prefix. Small bodies only. No real model download.

### PR 6 — transcribe.cpp spike

- **Maps to:** Prompt 6
- **Depends on:** PR 5
- **Files:** `app/src/main/cpp/**` or, only with a written reason, a new `:engine` module; `NativeBridge`, `TranscribeCppEngine`, `SpeechRecognitionEngine` already sketched in domain and now implemented; `tools/check_elf_alignment.sh`; CI step; R8 keep file present but minify still off unless required to prove the keep rule; `Docs/adr/007-first-asr-model.md` only if a phone measurement exists; update `Docs/adr/006-runtime-pending.md`
- **Description:** NDK r28 or newer, `arm64-v8a` only, 16 KB check required. A tiny JNI call loads the library and returns the engine version. The domain port is `SpeechSession`: `openSession`, `accept`, `finish`, empty `partials`. `nativeTranscribe` is called only from `finish()`. No sherpa-onnx, no whisper.cpp, no llama.cpp, no model bytes in Git. If compile, load, or alignment fails, the ADR records the failure and the PR does not start a second engine. The model measured on the owner’s personal phone, when that phone is available for the run, is one public ungated GGUF of OpenAI Whisper Small. Record load time, peak memory, audio duration, compute time, and stop-to-text on a short clip from that run, and record the phone’s marketing name, Android version, and RAM from the device. Re-verify license and SHA-256 from the model card that was fetched. If that phone check is not run, do not add a non-fixture catalog row. If Whisper Small is slower than speech, or it misses the 1500 ms target, a follow-up measurement may try Whisper Base and then Whisper Tiny. Do not switch family in this PR. The dictionary `hint` parameter exists and is unused by the UI. Load the model on activation, not on the stop tap.

### PR 7 — In-app record and transcribe

- **Maps to:** Prompt 7
- **Depends on:** PR 6, and on a pinned model row if the phone acceptance is in scope. The code can merge with the engine behind the active-model check before the phone row is filled; the milestone is not complete until the phone test passes.
- **Files:** `RecorderService`, `AudioCapture`, `AudioFocus`, `PcmResampler`, `AudioCache`, `SessionReducer`, `DictationCoordinator`, history DAO now used, Home wired to the coordinator, microphone foreground-service manifest entries, `RECORD_AUDIO` requested from `MainActivity`
- **Description:** `MainActivity`, already resumed, is the only component in this PR that calls `startForegroundService`. `onStartCommand` catches the foreground-service exceptions and returns `START_NOT_STICKY`. Voice-recognition source, 16 kHz then one 48 kHz retry, resample to 16 kHz mono, frames into a speech session opened when recording starts, 60-second cap read from `duration_cap_seconds`, tap-to-toggle, cancel versus stop, `CaptureClosed` for the 250 ms floor, `AudioOverrun` discards. Focus is `USAGE_MEDIA` plus `CONTENT_TYPE_SPEECH`. Duck does not stop the session. Loss does. Temp file deleted. The active speech model is already resident. After non-empty text, the `Polishing` state runs `DeterministicPolish` only. Persist `transcript` and `deliveredText`. Cancel during polish writes nothing. The loaded speech model is the Room active speech row. Failures visible, no transcript logging. No llama.cpp. Ship untrimmed audio first. VAD is a follow-up commit on this branch after that works, or a note in `Docs/Status.md` if it slips. Unit tests cover resample length and DC, cap, cancel, polish failure still delivering deterministic text, short `CaptureClosed`, overrun, and “failed transcribe invents nothing.” Mark physical microphone checks and perceived resample quality as manual.

### PR 8 — System voice input

- **Maps to:** Prompt 8
- **Depends on:** PR 7
- **Files:** `AppRecognitionService`, recognition metadata XML after reading the pinned SDK, `VoiceInputActivity`, `PermissionNavigator`, onboarding button for `ACTION_VOICE_INPUT_SETTINGS`, session tests for recognizer and activity origins
- **Description:** Verify the manifest contract against the pinned SDK in this PR. `AppRecognitionService` does not start `RecorderService`. It stores the `Callback` and, on API 31 and newer, the `AttributionSource`, then starts `VoiceInputActivity` with `Intent.FLAG_ACTIVITY_NEW_TASK`. The same flag is set on the permission hand-off to `MainActivity`. `excludeFromRecents` and `singleTop` stay. That resumed activity starts the microphone service. `FLAG_ACTIVITY_NEW_TASK` does not replace `BIND_ALLOW_ACTIVITY_STARTS`. If `startActivity` is still blocked after the flag is set, stop and write `Docs/Status.md`. Do not add a permission, an overlay, or an accessibility service, and do not start the microphone service from the recognition service. Callback order is `readyForSpeech` once the mic is open, then exactly one of `results` or `error`. Caller `onCancel` sends neither. Panel cancel sends `error(ERROR_CLIENT)` and not `results`. `partialResults` stays unused. Persist before `results` or `setResult`. Missing permission reports `ERROR_INSUFFICIENT_PERMISSIONS`. Do not add the IME. Do not claim Gboard support. Override `onTriggerModelDownload` so a caller cannot start our downloader. Device test: text lands in another app from a non-Gboard voice button, or `Docs/Status.md` says that test has not been run.

### PR 9 — Voice input method and copy fallback

- **Maps to:** Prompt 9
- **Depends on:** PR 8
- **Files:** `VoiceInputMethodService`, `ImeComposeLifecycle`, input-method XML, `InputSensitivity`, `TextCommitter`, onboarding page for the expected Gboard limitation, history copy action
- **Description:** The IME does not start `RecorderService`. The start tap starts `VoiceInputActivity` with `Intent.FLAG_ACTIVITY_NEW_TASK`. That resumed activity starts the mic. The start tap may refuse a secret field, but it does not retain the `InputConnection` for insertion. Persist the transcript, finish the panel, and only then arm `IME_RESHOW_DEADLINE_MS` (3000, an unmeasured engineering deadline, not a benchmark). `commitText` runs only on the connection a later `onStartInput` delivers for this session, and only if that field is not secret. That is `Completed` with `Committed`. Do not treat `onWindowHidden` when the panel opens as failure, and do not treat a missing connection at `finish()` as failure. If the deadline elapses with no later `onStartInput`, the field is secret, or `commitText` fails, leave `Inserting` for `Completed`, keep the history row at `CopyOffered`, offer copy, and accept the next `StartRequested`. Do not commit the pre-start connection. Password detection uses the class and variation masks, including number-password, and is unit-tested with Robolectric, both at start and on the post-finish `EditorInfo`. System keyboard picker only; no programmatic switch. No keystroke capture and no reading of the field. The IME panel is Compose inside `speech` and does not import `ui`. Copy arms the clipboard clear that runs after the user leaves and comes back, not on the way out. Unit tests use a virtual clock and cover secret-field refusal, a commit on the post-finish connection only, a failed commit, and the deadline ending `Inserting` so the next start is legal. The phone check, recorded in `Docs/Status.md`, is a notes app, our voice input, the panel finishing, and text in the note from the connection delivered when the IME is shown again. Wording stays “expected” until the Gboard row is passed.

### PR 10 — Privacy and lifecycle

- **Maps to:** Prompt 10
- **Depends on:** PR 9
- **Files:** `Docs/Privacy.md`, a pass over the backup rules and manifest that already exist from the catalog PR, `AppLog` if a string field other than `modelId`, `engineVersion`, or `state` snuck in, manifest audit
- **Description:** Verification pass, not the first time backup rules exist. Walk section 8 of the baseline and fix gaps. Confirm the rules still exclude `lvt.db`, its wal and shm files, and `models`, in both cloud backup and device-to-device. Cleartext off. Release logging cannot print transcripts or audio. Clipboard clear-on-return is described, including the limit if the process dies. Model delete removes files. A failed download cannot replace a good model. Recording stops on cancel, audio-focus loss, and service destruction. Duck does not. Foreground types match the services, including the WorkManager merge. The permission list matches the manifest and does not gain a permission for the mic hand-off. If minify is still off, say in `Docs/Status.md` that the JNI keep rule is applied when the release PR turns minify on. `Docs/Privacy.md` states, in plain language, what stays on the device, what the network is for, and which permissions exist, with file references.

### PR 11 — Test evidence

- **Maps to:** Prompt 11
- **Depends on:** PR 10
- **Files:** remaining unit tests from the matrix, `Docs/DeviceChecklist.md`, CI artifact paths for test results, alignment step if it was missing, `Docs/Status.md` with the real Gradle summary
- **Description:** Fill automated gaps: catalog transitions, checksum and resume, home/models/history view models, resampling and duration cap, recognizer session, IME coordinator, history delete. Do not add an emulator job. Every device row is `passed` with a date or `not run`. Do not mark a row passed because the code looks right.

### PR 12 — On-device polish model

- **Maps to:** Prompt 12
- **Depends on:** PR 11, and on the speech-loop checks being green. The `Polishing` state and the history columns already exist. This PR does not add a session type.
- **Files:** `LlamaCppPolish`, a second JNI boundary, `Docs/adr/008-polish-model.md` only after a fetch and a phone measurement, the polish section of the models screen becoming real, DataStore `active_polish_model_id` if it was not already wired, reducer tests for the deadline
- **Description:** Spike one small public ungated GGUF with llama.cpp. Measure it on the owner’s personal phone with the speech model still resident. Record both peak memory numbers and the polish duration. Do not unload the speech model. Do not send the transcript anywhere. The model may remove fillers, repair punctuation, apply a spoken self-correction, and format a spoken list. It may not add facts, answer the user, or translate. A throw, an empty result, `POLISH_DEADLINE_MS`, or a combined memory miss delivers the deterministic text and still completes dictation. If the model does not fit or usually hits the deadline, leave it unloaded and say so in the ADR. No cloud provider and no API key. No model bytes in Git. The 16 KB check covers this library too.

### PR 13 — Release candidate, not published

- **Maps to:** Prompt 13
- **Depends on:** PR 12
- **Files:** release build type, GitHub Actions signing that reads secrets and writes the keystore only to the runner temp directory, version code, root `LICENSE` (MIT), third-party attribution inventory, app icon that is not Handy’s, `Docs/Privacy.md` in a form that can be hosted as a static page, permission copy, model install guide, sideload and voice-input troubleshooting, R8 JNI keep rules, minify on, `Docs/Status.md` limitations
- **Description:** Produce a signed release APK and a signed AAB. Store text and the launcher use the name VoxLocal and the tagline “Voice AI. Completely on-device.” Report the artifact names. Re-check the current Play target API and foreground-service policy before describing any upload, and then do not upload. The repo contains no keystore. The app license is MIT. Add the root `LICENSE` file and the third-party notices, including llama.cpp if PR 12 added it. Do not substitute another app license. Known limitations include anything on the device checklist that is still `not run`, including Gboard if unconfirmed, and a rejected polish model if the ADR rejected it. Deterministic polish is still on in that case.
