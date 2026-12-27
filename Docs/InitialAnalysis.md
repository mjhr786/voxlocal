# VoxLocal — architecture baseline

**Status:** Reviewed and updated on 21 December 2026. This file is the binding baseline for implementation.

**Audience:** The product owner, and the coding agent that implements one prompt at a time.

**Product intent:** An Android app with Handy’s job and Wispr Flow’s result. The user is already writing in another app, speaks, and finished text appears in that field. The text is what they said, cleaned up: filler words, punctuation, a spoken self-correction, and a simple list. Speech recognition and text polish both run on the phone. After the models are installed, dictation works with no network.

The product name is **VoxLocal**. The tagline is **Voice AI. Completely on-device.** The launcher label is `VoxLocal`. The tagline appears on onboarding and in About. It means the speech model and the polish model run on the phone. It does not add a chatbot, a cloud model, or an account.

Wispr Flow is the speed and cleanup reference. It is not the architecture to copy. Wispr’s help center says transcription needs an internet connection. VoxLocal does not send audio to a server. On 27 December 2026 the owner chose a floating button that stays over the keyboard already on screen. That button uses Display over other apps and an Accessibility service to place text in the focused field. Password fields stay blocked. The service does not read keystrokes, does not perform gestures, and does not store the field text. The voice-input provider and the thin voice keyboard remain. The speed still has to come from the on-device pipeline in this file. A cloud model would match Wispr’s latency by abandoning the product.

This app is not Handy. The Handy name, logo, icon, and brand assets are not open source. Use the VoxLocal name and our own icon. Do not imply that CJ Pais or the Handy project ships or endorses this app.

---

## 1. Review findings

The previous draft was a cloud-development plan plus a 13-prompt pack. The development loop is sound. Several technical choices were wrong or missing, and the file still contained export debris: image URLs, `&#x20;` entities, “Docs+2” citation fragments, and `utm_source=chatgpt.com` links. Those are removed.

### Wrong or unsafe

| Draft claim | What is true |
| --- | --- |
| Choose between sherpa-onnx and whisper.cpp, then add llama.cpp. | Current Handy speech models are GGUF files run by [transcribe.cpp](https://github.com/handy-computer/transcribe.cpp) (ggml). whisper.cpp runs Whisper only. It cannot run Parakeet, Canary, Moonshine, or the other families Handy now catalogs. A second ONNX runtime plus llama.cpp would duplicate engines and memory. |
| The first text-insertion design is a custom keyboard using `InputConnection.commitText()`. | That API is valid only while our keyboard is the selected keyboard and a field is focused. It does not reproduce Handy. Android already has a speech-provider path that lets many existing keyboards insert the result. A custom keyboard is the secondary path. |
| “Basic keyboard usability” belongs in the keyboard milestone. | A full typing keyboard is a separate product. The voice keyboard records, cancels, shows status, inserts text, and switches back to the previous keyboard. |
| Background work is WorkManager or “an appropriate foreground service.” | WorkManager is for deferrable work. It must not own the microphone or interactive inference. Recording uses a microphone foreground service. A download may use a data-sync foreground service. WorkManager may only retry a download that the user is not watching. |
| Silero VAD is a separate ONNX component beside the ASR engine. | transcribe.cpp vendors Silero. sherpa-onnx also includes Silero. The selected engine should supply VAD. A third runtime just for VAD is unnecessary. |
| MVP completion requires a downloaded polishing LLM before speech works, loaded by unloading the speech model. | The speech loop is proven first. On-device polish is part of the product, behind its own port, and is not a cloud endpoint. The hot path never unloads the speech model to run polish. Both stay resident only after a phone measurement says they fit. Until then, polish is a deterministic text pass. |
| Prompt 4 pins real model URLs before the runtime spike. | The file format depends on the engine. Fixture catalog entries come first. One real URL is pinned only after the spike measures it on a phone. |
| GitHub Actions must run instrumentation tests on an emulator, and that helps prove audio quality. | Default GitHub-hosted runners often have no usable hardware acceleration. An emulator cannot prove microphone routing, battery use, thermal throttling, or model speed. Pull-request CI is unit tests. Device checks are manual. |
| The first prompt asks the agent to invent the architecture, including a future iOS design. | This file is the architecture. Reopening it produces a second, conflicting design. iOS and Kotlin Multiplatform are out of scope until the Android MVP works. |

### Missing

- **System speech integration.** `RecognitionService` and a `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` activity are how SwiftKey, AOSP-style keyboards, and many voice-search buttons hand audio to an app and insert the returned text. A third-party Android app already ships this shape on top of transcribe.cpp. Treat that app as a behavior reference only. Do not import its code.
- **Gboard does not delegate to a third-party recognizer.** Gboard users need our voice keyboard, or another keyboard. Confirm this on a device before writing it in the user guide as permanent.
- **There is no global hotkey.** Android does not let a normal app capture a shortcut while another app is focused. Accessibility-based key capture is out of scope.
- **The keyboard and the recognizer cannot show the microphone permission dialog.** `RECORD_AUDIO` is granted from our main activity. Other components open that activity when permission is missing.
- **Process death.** The IME process can be killed while a model is loaded. The transcript is stored before insertion, and the user can copy it from history.
- **Audio contract.** 16 kHz mono PCM. Many phones only deliver 48 kHz, so we resample. Capture uses the voice-recognition source. Audio focus loss stops recording. A maximum duration bounds memory. Temporary audio is deleted. History stores text, not audio.
- **Play and device requirements as of this review.** New Play uploads need `targetSdk` 36. Native libraries must be 16 KB aligned. Ship `arm64-v8a` only. Build with Android Gradle Plugin 8.5.1 or newer and NDK r28 or newer. Verify the current patch versions at implementation time.
- **Backup.** Auto Backup must not upload transcripts or model files.
- **Onboarding.** The user has to grant the microphone permission and select this app as a voice-input provider. Enabling a keyboard is a second step, not the first.
- **Why this is Kotlin.** The hard work is Android framework components plus a C++ library. .NET MAUI, Flutter, and React Native still need those same Android components, with a weaker JNI and service story. .NET experience still applies to the architecture and tests. The language of the app is Kotlin.

### Kept

- No cloud inference, no accounts, no analytics, no application backend.
- Models are downloaded from approved HTTPS URLs and checked with SHA-256. Weights are not committed.
- GitHub Codespaces is the build machine. Android Studio is not required on the Windows PC.
- A physical phone is required before we call recording, insertion, or speed done.
- One milestone at a time, with a build and tests before the next milestone.
- Firebase Studio is not a fallback. Google has disabled new workspaces and is shutting Firebase Studio down on 22 March 2027.
- `InputConnection.commitText()` remains the insertion API for our own keyboard.
- The Accessibility service reads only the focused field, and only to place dictated text. It is not used for global keys, gestures, or storing what was already typed.

---

## 2. Product scope

### Core loop

1. The user starts a recording with an explicit action. The active speech model is already resident. It is not loaded on the stop tap.
2. The app records until the user stops, the user cancels, silence auto-stop fires, the duration cap is hit, or the system interrupts the microphone. Capture emits frames. The same bytes go to the temp file.
3. Silence outside the speech is trimmed when VAD is available.
4. The on-device speech model transcribes. The first build may do that in one call when the user stops. The session type already accepts frames, so a later build can transcribe stable chunks while the user is still speaking without a new pipeline.
5. A polish stage cleans the transcript. The first implementation is deterministic and does not rewrite grammar. The on-device language model is the second implementation of that same stage. If it fails, times out, or is not resident, the deterministic text is what gets delivered. Dictation does not fail because polish failed.
6. The delivered text is inserted into the calling field. If insertion is impossible, both the transcript and the delivered text stay in history and the delivered text is offered for copy.
7. Cancel discards the clip and inserts nothing. Cancel during polish inserts nothing.

Mobile MVP uses tap to start and tap to stop. Handy’s hold-to-talk shortcut has no safe Android equivalent. Auto-stop after trailing silence arrives with VAD, after the first successful transcript.

### Handy parity

| Handy behavior | Android MVP | Later |
| --- | --- | --- |
| Shortcut starts dictation in any app | Microphone on keyboards that call the system recognizer, plus our voice keyboard | Quick Settings tile |
| Local Whisper and Parakeet-class models | One pinned GGUF: OpenAI Whisper Small, through transcribe.cpp | More catalog entries after each model is measured |
| Silero silence trimming | Yes, through the selected engine, after the first end-to-end transcript | Auto-stop sensitivity control |
| Paste into the focused field | Recognizer result, or `commitText` from our voice keyboard | Clipboard restore when Android allows the previous clip to be read |
| History | Text, model id, time, duration, insertion outcome | Search and export |
| Optional LLM cleanup, usually a local or cloud HTTP endpoint | On-device polish stage on every successful transcript. Deterministic until a measured language model is resident. No HTTP polish | Faster chunked transcription in the same session type. The language model stays a separate runtime |
| Custom dictionary | A prompt hook on the engine interface, unused | Enable only if the pinned engine supports it |
| GPU acceleration | CPU | Vulkan only after a device benchmark |
| Transcribe an audio file | No | Separate milestone |
| Cloud cleanup | No, including as an option | No |

### Permanent non-goals

- A hosted API, account, subscription, or telemetry SDK.
- Uploading audio, transcripts, or contacts.
- Using the Accessibility service to capture keystrokes, perform gestures, or read password fields.
- A general-purpose keyboard with autocorrect, swipe, or multilingual layouts.
- Bundled model weights in Git or in the debug APK.
- iOS, desktop, and shared Kotlin Multiplatform code in this repository’s first release.

---

## 3. Settled technical decisions

| Layer | Decision |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose, Material 3, edge-to-edge |
| Structure | Clean Architecture by package. One Gradle app module until the native library needs its own module |
| Concurrency | Coroutines and Flow. Native calls never run on the main thread |
| Settings | DataStore |
| History and download records | Room |
| Speech engine | transcribe.cpp through a small JNI boundary, after the spike proves the Android build |
| Engine fallback | sherpa-onnx, only if transcribe.cpp fails the spike. One engine ships |
| VAD | The selected engine’s Silero implementation |
| Polishing | Its own port, `TextPolish`. Deterministic cleanup ships with the first transcript. A small on-device GGUF through llama.cpp is Prompt 12, after the speech loop works. It never replaces the speech runtime, and the hot path never unloads speech to load it |
| Capture | `AudioRecord`, voice-recognition source, resample to 16 kHz mono PCM16 |
| Insertion | `RecognitionService`, a recognize-speech activity, a minimal voice IME, then clipboard |
| Downloads | Persisted state machine. Transfer in a data-sync foreground service with a testable HTTP client. Resume after process death |
| DI | Constructor injection and one composition root in the app package. No Hilt until that root becomes hard to follow |
| Identity | Display name **VoxLocal**. Tagline **Voice AI. Completely on-device.** `applicationId` and namespace `app.voxlocal`. The owner has no domain, so this id is the permanent one |
| App license | **MIT**, chosen by the owner on 21 December 2026. Model weights keep their own license |
| First speech model | **OpenAI Whisper Small**, multilingual. One GGUF through transcribe.cpp. The file, URL, and SHA-256 are pinned only after the phone measurement |
| Test phone | The owner’s iQOO Neo 6. Android 14, Funtouch OS 14. RAM reported as 8 + 8 GB on 21 December 2026 |
| Versions | `compileSdk` 37.2, `targetSdk` 36, `minSdk` 29. The owner accepted compile SDK 37 on 21 December 2026 because current stable Compose requires it, and Actions run 1 moved the minor to 2. `targetSdk` stays 36, which is the Play behavior level. AGP at least 8.5.1, and 9.4.0 or newer for API 37.2. NDK at least r28. JDK version is whatever that AGP supports. Exact pins live in `gradle/libs.versions.toml` |
| ABI | `arm64-v8a` for phone builds. `x86_64` only in a debug variant if an emulator is ever added. No 32-bit ABIs |
| CI | Unit tests on every change. Native 16 KB alignment check once `.so` files exist. No emulator gate |

`minSdk` 29 drops legacy storage behavior we do not need. Phones that can run a 0.5 GB speech model are overwhelmingly on Android 10 or newer.

Packages, not a pile of Gradle modules:

- `ui` — Compose screens and view models
- `domain` — models, use cases, engine interfaces
- `data` — catalog, files, DataStore, Room, HTTP
- `engine` — JNI, added in the spike
- `speech` — recognizer service, voice activity, voice IME, recorder service

Business rules live in `domain` and do not import Android types.

---

## 4. How text gets into other apps

Handy pastes into whatever field is focused. Android does not allow that from an ordinary foreground service. These are the supported paths. Path E is the floating button added on 27 December 2026.

```mermaid
flowchart TD
  mic[User asks to dictate]
  mic --> pathA[Keyboard calls system speech]
  mic --> pathB[App or site sends RECOGNIZE_SPEECH]
  mic --> pathC[User switches to our voice keyboard]
  mic --> pathD[Mic button inside our app]
  mic --> pathE[Floating button over the current keyboard]
  pathA --> session[Our recognition session]
  pathB --> panel[Voice panel activity]
  pathC --> ime[Voice IME]
  pathD --> home[In-app session]
  session --> pipe[Record, trim, transcribe, polish, save]
  panel --> pipe
  ime --> pipe
  home --> pipe
  pathE --> bubble[Resumed trampoline, then accessibility insert]
  bubble --> pipe
  pipe --> back[Return text to the caller or commitText]
  back --> clip[On failure: history plus copy]
```

### Path A — recognition service

A `RecognitionService` is what Android binds when a keyboard uses `SpeechRecognizer`. The calling keyboard inserts the text we return. This is the closest equivalent to Handy, because the user keeps the keyboard they already type with.

The user must select this app as the voice-input provider. Onboarding opens the system voice-input settings with the public settings action, after checking that the current SDK still exposes it.

### Path B — recognize-speech activity

Some keyboards and web voice-search buttons start `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`. A small exported activity shows a panel over the current app: recording state, stop, and cancel. The result goes back in the activity result.

### Path C — voice IME

Some keyboards never call the recognizer. Their mic key switches to a voice input method. Gboard is expected to ignore paths A and B. Our IME is a thin voice screen:

- start, stop, and cancel
- status and errors
- a control that opens the system keyboard picker
- `commitText` of the finished transcript
- no ordinary key capture, no reading of the field, no full QWERTY layout

Password, visible-password, and web-password input types do not record and do not polish. An invalid `InputConnection` keeps the transcript in history and tells the user to copy it.

Our IME does not request runtime permissions itself. It sends the user to the main activity.

### Path D — in-app microphone

The home screen records and shows the transcript before any other app is involved. This is the first end-to-end proof. System insertion is not allowed to block that proof.

### Clipboard

Clipboard is the fallback, not the design. We do not leave the transcript on the clipboard longer than the copy action requires. We do not read or restore the user’s previous clipboard unless a later spike shows a reliable, permission-free way.

### Path E — floating button

On 27 December 2026 the owner chose this path so Gboard can stay on screen. A button draws over the other app. Tap starts a recording. X discards it and inserts nothing. The check mark stops and places the text in the focused field. The microphone still starts from a resumed activity, `BubbleMicActivity`, which finishes once the microphone foreground service is up so the keyboard can return. The Accessibility service places the text with `ACTION_SET_TEXT` at the selection. It does not start the microphone. Password fields stay blocked. If the text cannot be placed, it stays in history and is put on the clipboard.

### What we will not do

- We will not extend the Accessibility service to keystroke capture, gestures, or password fields.
- We will not programmatically switch the active keyboard. Only the user or the system can do that.
- We will not record while no user action started the session.
- We will not keep recording after the user leaves the flow, except for the few seconds needed to finish a clip they already stopped. Continuous background recording is out of scope.

---

## 5. Speech runtime and models

### Engine choice

The spike in Prompt 6 tries transcribe.cpp first.

Reasons:

- It is the Handy project’s GGUF runtime and is MIT licensed.
- One library covers the Whisper and Parakeet-class families we care about.
- It vendors Silero VAD, so VAD and ASR share a runtime.
- It is C/C++ with a CPU backend, which is what a mid-range phone will use.
- An existing Android app already runs it through the NDK. That proves the direction. It does not remove our spike. We still have to compile our own JNI build, check the 16 KB alignment, and measure a phone.

sherpa-onnx is the fallback because it publishes Android builds and supports Parakeet, Whisper, and Silero as ONNX. Switching to it changes the model files. The catalog must not mix GGUF and ONNX entries for the same engine.

whisper.cpp is not a planned dependency. The first model is Whisper Small, and transcribe.cpp is what loads that GGUF. whisper.cpp becomes relevant only if transcribe.cpp and sherpa-onnx both fail and we deliberately accept a Whisper-only runtime.

llama.cpp is the polish runtime only. It is not added in the speech spike. Prompt 12 spikes it after a phone has produced a transcript. It is a second JNI boundary, not a second speech engine, and not an HTTP client.

### First model

The owner chose **OpenAI Whisper Small** on 21 December 2026. That is the multilingual small Whisper model, the one usually called whisper-small. It is not the English-only whisper-small.en, and it is not a Parakeet model. transcribe.cpp stays the engine. Choosing Whisper does not add whisper.cpp.

The spike still pins one file of that model, and only a file that satisfies all of these:

- Public HTTPS URL, no account, no gated Hugging Face license click-through.
- A documented license we can ship attribution for. OpenAI publishes the Whisper weights under MIT. Confirm the exact GGUF file’s card. A converted file can add terms. Do not assume the conversion keeps MIT without checking.
- A published SHA-256, which we recompute from the bytes we fetched.
- A size the spike records from that file. A rough budget is under 700 MB on disk and comfortable in a phone with 6 GB of RAM.
- Measured on the owner’s personal phone: load time, peak memory, and seconds of compute per second of speech.

Do not copy a URL, a byte size, or a checksum into the app from memory or from this document. If Whisper Small is slower than speech on that phone, measure Whisper Base and then Whisper Tiny the same way. Do not send audio to a server. Do not switch the first model to another family in that same change. If the smaller Whisper files also miss the stop-to-text target in Memory and speed, a later measured row may try a faster family that transcribe.cpp already runs. That row is a new measurement, not a silent replacement.

The debug APK does not embed the model. The app shows an empty state until the download finishes.

### Catalog rules

- The catalog shipped in the app is a curated list. Users do not paste arbitrary URLs in the MVP.
- Each entry has a stable id, display name, version, language coverage, role (speech or polish), format, engine id, URL, byte size, SHA-256, license name, attribution text, minimum RAM, and ABI.
- States: not downloaded, queued, downloading, paused, verifying, downloaded, failed, active. A failed download never becomes active.
- Each entry has a role, speech or polish. Only one model is active per role.
- An active model is not deleted until inference is idle and another model of the same role is active, or the user explicitly deactivates it first.
- Hugging Face `resolve` URLs redirect. The downloader follows redirects and then hashes the bytes. A checksum mismatch deletes the partial file.
- Reserved free space before starting is at least the file size plus 20 percent.

### VAD

The first transcript milestone may send the whole clip to the engine. The next increment trims non-speech with the engine’s Silero VAD and can auto-stop after a configured trailing silence. VAD failure falls back to the untrimmed clip.

### Memory and speed

Loading a model when the user taps stop, or unloading the speech model so the language model can load, costs seconds. That cannot feel like Wispr Flow. The hot path does neither.

- The active speech model loads when the user activates it, and again when the process starts and the active file still verifies. It stays resident across utterances.
- The polish language model stays resident too, and only after a measurement on the owner’s phone shows that both models fit at once. Until that measurement, only the speech model is resident.
- One speech inference at a time, and one polish inference at a time. Neither runs on the main thread. They are not swapped per utterance.
- A polish failure returns the deterministic text. The speech transcript is kept either way.
- The product target, not a measurement: after the user stops, a short utterance is in the field within 1500 ms on the owner’s phone, in airplane mode, with the models already warm. The phone test accepts or rejects a model against that bar. Wispr is faster because its model is not on the phone. This file does not claim Whisper Small will meet the bar.
- `POLISH_DEADLINE_MS` is 2000. It is an engineering deadline, not a benchmark, and it is a hang cap. It is not permission to spend two seconds when the 1500 ms stop-to-text target is the bar. If the speech stage has already used that budget, skip the language model and deliver the deterministic text. If the language model is still running when the hang cap elapses, deliver the deterministic text and record the timeout. Do not leave the user waiting on polish.

Chunked transcription while the user is still speaking is how an on-device model can approach that bar. The session already accepts frames, so that work does not require a new pipeline. It is not part of the first phone proof. Live partial text in the other app’s field is not part of that proof either.

### Audio retention

Temporary PCM lives in the app cache directory. It is deleted after success, failure, or cancel. History does not store audio. There is no “keep recordings” switch in the MVP.

---

## 6. Audio capture

| Rule | Choice |
| --- | --- |
| API | `AudioRecord` |
| Source | `MediaRecorder.AudioSource.VOICE_RECOGNITION` |
| Format we keep | 16 kHz, mono, PCM 16-bit |
| Device quirk | If the device opens 48 kHz or another rate, resample in our process before inference |
| Session | Starts only after a user action and after `RECORD_AUDIO` is granted |
| Focus | Transient audio focus. Loss, an incoming call, or a microphone interruption stops the session and reports why |
| Indicator | Ongoing microphone foreground-service notification plus an in-UI recording state |
| Cap | 60 seconds unless a later device test raises it. The cap is visible |
| Threads | The audio callback only enqueues bytes. Inference uses a separate single-flight coroutine |
| Logs | Do not log samples or transcripts |

Headset and Bluetooth microphones are tested on a device and listed as a known limitation until that test passes. Do not request phone-state permission to detect calls. Audio focus is enough.

---

## 7. Application shape

### Android components

| Component | Role |
| --- | --- |
| `MainActivity` | Compose UI, permission request, onboarding |
| `VoiceInputActivity` | Exported recognize-speech panel |
| `AppRecognitionService` | Exported recognition service, bound only with the platform bind permission |
| `VoiceInputMethodService` | Non-default voice IME |
| `RecorderService` | Microphone foreground service. The single owner of `AudioRecord` |
| Download foreground service | Data-sync type, only while a transfer is in progress |

Exact class names may change. The responsibilities may not. Verify the current manifest metadata for `RecognitionService` against the pinned SDK before copying an old sample.

### Screens

1. **Onboarding** — the name VoxLocal, the tagline, microphone permission, voice-input setup, optional keyboard setup, what Gboard cannot do.
2. **Home** — mic, recording state, active model, latest transcript, copy, link to setup when something is missing.
3. **Models** — catalog, progress, activate, delete. Two sections: speech and polish. The polish section says the language model is not available until Prompt 12 measures one. No switch that claims polish is already on.
4. **History** — list and detail, copy, delete one, delete all.
5. **Settings** — duration cap, trailing-space toggle, about (name and tagline), licenses, privacy summary.
6. **Model detail** — size, license, language, RAM requirement, error detail.

Empty, offline, permission-denied, and download-failed states are part of these screens, not later polish.

### Data

DataStore holds the active model id, trailing-space flag, duration cap, and whether onboarding finished.

Room holds history rows and download jobs: id, timestamps, byte progress, remote size, checksum result, local path, and error code. History schema version 1 stores the speech transcript and the delivered text, the speech model id, the polish mode, audio duration, and the speech and polish durations. Language is stored only if the engine reports it. Rows also store the insertion outcome. They do not store the destination package name. Those columns exist before any row is written, so polish does not need a migration.

### Text polish

Every successful transcript passes through one `TextPolish` port.

The deterministic implementation trims, collapses internal whitespace, and may add one trailing space. It does not rewrite grammar, does not translate, and does not call a model. It ships with the first transcript.

The language-model implementation is Prompt 12. It may remove fillers, repair punctuation, apply a spoken self-correction, and format a spoken list. It may not add facts, answer the user, or translate. That would make it a chatbot, which the tagline does not promise. The model file is chosen only when it is fetched and measured. This file does not name one.

---

## 8. Privacy, security, and Play readiness

### Permissions

| Permission | Why |
| --- | --- |
| `RECORD_AUDIO` | Dictation. Runtime prompt from `MainActivity` only |
| `INTERNET` | Model download and nothing else |
| `FOREGROUND_SERVICE` | Required to start our services |
| `FOREGROUND_SERVICE_MICROPHONE` | Recording service on current target SDKs |
| `FOREGROUND_SERVICE_DATA_SYNC` | Visible model download |
| `POST_NOTIFICATIONS` | So the user can see the recording and download notices on Android 13 and newer |

No broad storage permission, no `MANAGE_EXTERNAL_STORAGE`, no accessibility, no overlay, no contacts, no location, and no request to ignore battery optimizations. OEM battery settings belong in the troubleshooting guide.

### Storage and backup

Model files live in app-specific storage. Move a verified download into place with a same-volume rename. Exclude model files and the history database from full backup and from device-to-device transfer rules. Deleting a model deletes its files. An app update must not wipe the model directory.

### Network and logs

Cleartext is disabled. Catalog URLs are HTTPS. No certificate pinning. Release logs do not contain transcripts, audio, or full download URLs with query tokens. The HTTP client sends a stable user agent and follows redirects.

### Native packaging

Once `.so` files exist:

- Link 64-bit libraries for a 16 KB max page size. NDK r28 does this by default. Confirm with a readelf or llvm-readelf check in CI.
- Keep JNI entry points in R8. A release build smoke test must load the library.
- Package uncompressed JNI libs on the 16 KB zip boundary, which current AGP does when legacy packaging is off.
- Fail CI if an `arm64-v8a` library is 4 KB aligned.

### Signing

The debug build uses the Gradle debug keystore. The release keystore and passwords stay in GitHub secrets. Nothing secret is committed. Play publishing is a manual step at the end. The repo does not publish by itself.

A public privacy policy is required for Play. It can be a static page. It is not a reason to create a backend.

---

## 9. Build, CI, and proof

### Where we build

The Windows PC needs a browser and, later, a phone. It does not need Android Studio, an SDK, a JDK, or an emulator.

Codespaces is a Linux machine. Scripts are bash. Do not hard-code Windows paths or a developer’s home directory.

The default codespace should be large enough for the NDK milestone: 8 cores and 16 GB RAM. A 2-core machine will thrash while compiling ggml. The dev container installs command-line SDK packages only: platform tools, the pinned platform, build-tools, and the NDK. It does not download emulator system images.

Codespaces can sleep and kill a long native compile. The native milestone’s source of truth is the GitHub Actions build, which can outlive the editor.

Install a test build by downloading the Actions APK in the phone’s browser and allowing that browser to install unknown apps. An AAB is not a sideload format. Day-to-day device tests use the debug APK.

### CI

On every push and pull request:

1. Assemble the debug APK.
2. Run unit tests.
3. Upload the APK and the test report.
4. After the engine exists, run the 16 KB alignment check and fail on a bad library.

The workflow caches Gradle dependencies. It does not start an emulator. It does not download multi-hundred-megabyte models. Download tests use a local fake server and small fixtures.

A nightly emulator job is optional later and is not a merge gate.

### What “done” means

A milestone is done when its command output is recorded and its acceptance checks pass. A green compile does not prove the microphone, a vendor keyboard, or model speed. Those stay open until the device checklist says otherwise.

---

## 10. Milestones

Each prompt below is one milestone. Do not start the next prompt until the current acceptance checks pass and the result is committed.

| Prompt | Result |
| --- | --- |
| 0 | Standing rules. Paste once into the agent’s project instructions |
| 1 | ADRs and a status page that match this file |
| 2 | Fresh Codespace and Actions produce a debug APK |
| 3 | App shell, real screens, unit tests |
| 4 | Catalog and state machine, fixture models |
| 5 | Durable downloader, tested against a fake server |
| 6 | Engine spike and one model accepted or rejected with measurements |
| 7 | In-app recording produces a transcript on a phone |
| 8 | System voice-input paths return that transcript |
| 9 | Voice keyboard, clipboard fallback, setup instructions |
| 10 | Privacy and lifecycle fixes |
| 11 | CI reports and the device checklist filled in with real results |
| 12 | On-device polish language model, measured on the phone, or an ADR that rejects it. The deterministic polish stage already exists |
| 13 | Release artifacts, licenses, and store text. No automatic publish |

### MVP is complete when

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
11. Every successful transcript runs the polish stage. The delivered text is the deterministic cleanup until Prompt 12 accepts a language model. If that model does not fit in RAM beside the speech model, or it misses the polish deadline, the ADR says so and dictation still delivers the deterministic text. There is no cloud polish.

Extra catalog models, custom words, live partial text, chunked transcription while the user is still speaking, and Vulkan are not required for those checks. The session type and the history columns already have room for them. Do not add them by inventing a second pipeline.

---

## 11. Risks

| Risk | What we will do |
| --- | --- |
| transcribe.cpp’s Android build fails or the `.so` is 4 KB aligned | Stop and try sherpa-onnx. Do not add a third engine in the same week |
| The pinned model is slower than speech, or stop-to-text misses 1500 ms on a short clip | Measure Whisper Base, then Whisper Tiny, on the same phone. If those also miss, a later row may measure a faster family the same engine already runs. Do not send audio to a server |
| Both models resident get the process killed | Do not load the language model until the phone measurement says both fit. Until then, polish stays deterministic. Never unload speech on the hot path to make room |
| Gboard cannot see us | Ship the voice keyboard and say so during onboarding |
| A phone kills the process under memory pressure | Persist the transcript and the delivered text first. Keep the speech model resident. Add the polish model only after the combined measurement |
| Codespaces disk fills with SDK images | Install only the pinned platform and NDK |
| A model card license is stricter than the runtime license | Do not ship that file. The engine license does not license the weights |
| Play rejects a future upload over the recognition service or foreground service declaration | Keep the permission rationale in `Docs/` and match the current policy at release time |
| Users expect a real keyboard | The UI calls it voice input, not a replacement keyboard |

---

## 12. Decided product choices

The owner settled these on 21 December 2026. The coding agent must not change them.

1. App license: **MIT**. Prompt 13 adds a root `LICENSE` file and the third-party attribution inventory. Third-party licenses are recorded as each library is added. The app license does not license the model weights.
2. First speech model: **OpenAI Whisper Small**, multilingual (whisper-small, not whisper-small.en). The engine stays transcribe.cpp. The spike measures one public ungated GGUF of that model. The exact file, URL, byte size, and SHA-256 are written into `Docs/adr/007-first-asr-model.md` from the file that was fetched. Do not invent them in an earlier prompt. OpenAI publishes the Whisper weights under MIT. A converted GGUF can add terms, so the spike re-reads that file’s card before the row is added. If the measured model is slower than speech, or a short clip misses the 1500 ms stop-to-text target, the next try is Whisper Base, then Whisper Tiny, measured the same way. Do not send audio to a server, and do not switch family in that same change. A faster family is allowed only as a later measured row.
3. Test phone: the owner’s iQOO Neo 6, Android 14, Funtouch OS 14, RAM reported as 8 + 8 GB on 21 December 2026. It is the device for sideload, microphone, insertion, and speed. The build is `arm64-v8a` only, so a 32-bit phone cannot install it.
4. Text polish is part of the product and stays on the device. The owner required a polish language model, and Wispr Flow-like speed, before implementation started. The polish model file is not chosen here. Prompt 12 measures one small public ungated GGUF and records whether both models fit. Cloud polish is not an option. The floating button the owner added on 27 December 2026 still keeps speech and polish on the device. The tagline covers the polish model. It still does not mean a chatbot.

Decided identity, which the coding agent must not change: display name **VoxLocal**, tagline **Voice AI. Completely on-device.**, `applicationId` and Kotlin namespace **`app.voxlocal`**. There is no owner domain. A later id change is a new install, and the model and history do not move.

Nothing above is still an open product choice. What remains is verification: the speech GGUF file, the polish GGUF file, and the measurements neither spike has run. The phone identity is recorded in `Docs/Status.md`.

---

## 13. Prompt pack

Give these to the coding agent one at a time. Each prompt assumes the agent can read this repository.

### PROMPT 0 — Standing instructions

Act as the principal engineer for this repository. I am an experienced .NET developer and new to Android. The build runs in GitHub Codespaces or GitHub Actions, not on my Windows PC.

Read `Docs/InitialAnalysis.md` before every task. Its settled decisions are binding. If a current Android SDK document contradicts this file, stop and write the contradiction down. Do not quietly redesign the app.

Rules:

1. Inspect the repository before editing.
2. Explain a new Android concept in a few sentences when you introduce it.
3. Keep business rules out of Compose and out of framework services.
4. Use Kotlin, Jetpack Compose, Coroutines, and Flow.
5. Prefer the platform and a small set of well-known libraries. Verify the current version, API, and license before adding one.
6. Do not invent APIs, model URLs, checksums, or benchmark numbers.
7. Do not add a cloud AI SDK, an inference endpoint, analytics, or an account system.
8. Do not upload or log audio or transcripts.
9. Do not commit model weights, keystores, or secrets.
10. Do not add a full typing keyboard. The floating button and its Accessibility service are the 27 December 2026 decision. Do not extend that service to keystroke capture, gestures, or password fields.
11. Do not add whisper.cpp, sherpa-onnx, llama.cpp, or an extra ONNX Runtime unless the milestone you are executing names that library. llama.cpp is named only by Prompt 12.
12. Do not unload the speech model to run polish. Do not load the polish language model before Prompt 12’s phone measurement. Do not load two speech models.
13. Do not claim a device behavior works unless a phone or a test you ran shows it.
14. Run the milestone’s build and unit tests. Fix failures. Do not skip them and do not replace the feature with a mock and call it done.
15. One milestone at a time.
16. Preserve behavior that already passed.

At the end of a task, report: what changed, files touched, commands run, actual results, limitations, and whether the milestone acceptance checks passed.

### PROMPT 1 — Lock the architecture into the repo

Read `Docs/InitialAnalysis.md`. Create the repo documents that implementers will keep up to date.

Create:

- `Docs/Status.md` with the milestone table from the baseline and a checkbox for each acceptance check.
- `Docs/adr/001-kotlin-android.md` through `Docs/adr/006-runtime-pending.md`, covering language, insertion paths, engine strategy, storage and backup, CI, and the pending engine spike.
- A short component list in `Docs/Status.md` that matches the components in the baseline.

Do not reopen iOS, Kotlin Multiplatform, or a cloud model. The floating button was added later, on 27 December 2026. Do not write application code yet. If you disagree with a settled decision, record the disagreement in `Docs/Status.md` under “Challenges” and stop for a review.

The ADRs record the decided license (MIT), the first speech model to measure (OpenAI Whisper Small, file not yet pinned), the on-device polish stage (deterministic first, llama.cpp only in Prompt 12, no model URL), and the test device (the owner’s personal phone). `006` records that the speech session accepts frames, that polish is a separate port, and that neither spike has run. Acceptance: the new docs quote no model URL or checksum, and they name transcribe.cpp as the first engine to spike.

### PROMPT 2 — Codespaces and CI

Prepare this repository so a fresh Codespace can build Android from the command line.

Requirements:

1. `.devcontainer` for a Linux environment with at least 8 cores and 16 GB when the host plan allows it.
2. Install a pinned JDK that matches the pinned Android Gradle Plugin, plus Android command-line tools, one compile SDK platform, build-tools, and the NDK. Verify current package names. Do not install emulator images.
3. `compileSdk` 37.2, `targetSdk` 36, `minSdk` 29, AGP 8.5.1 or newer (9.4.0 or newer for API 37.2), NDK r28 or newer, Kotlin, and the Gradle wrapper. Pin exact versions in version control. Compile SDK 37 is the owner’s decision from 21 December 2026. Minor 2 is required by Compose 1.13.1. Do not raise `targetSdk` in that change.
4. A blank Compose activity so the build has a real module. `applicationId` and namespace are `app.voxlocal`. The launcher label is VoxLocal. Add a string resource for the tagline: Voice AI. Completely on-device.
5. `.gitignore` for builds, `.gradle`, `local.properties`, keystores, `.cxx`, and model files.
6. A GitHub Actions workflow that runs unit tests, assembles the debug APK, and uploads the APK and test results. Cache Gradle. No emulator.
7. `Docs/Setup.md` explaining how to open the Codespace, where the APK appears, and how to install that APK on a phone without adb.

No machine-specific paths. No release signing secrets. Run `./gradlew :app:assembleDebug :app:testDebugUnitTest` and put the result in `Docs/Status.md`.

Acceptance: a clean build produces a debug APK, unit tests pass, and Actions publishes the APK artifact.

### PROMPT 3 — App shell

Build the MVP screens from the baseline: Onboarding, Home, Models, History, Settings, and Model detail. Use Material 3 and edge-to-edge insets.

The home screen shows a microphone control, an idle recording state, the active model name, and the latest delivered text. The models screen shows an empty speech section and an empty polish section. The polish copy says the language model is not available yet. Do not show a switch that claims polish is on. Use fixture copy that says downloads and transcription are not available yet.

Add a `domain` package with the screen state types and a `data` package with DataStore for the two settings that exist now: onboarding complete, and trailing-space enabled. Room can wait until history rows are real.

Write unit tests for view-model state and Compose tests or Robolectric tests for the empty states. Keep the tests free of a device.

Acceptance: the Prompt 2 Gradle commands pass, navigation reaches every screen, and no screen claims that a model can download or transcribe.

### PROMPT 4 — Model catalog and states

Implement the ASR catalog domain from the baseline. Use fixture entries with fake URLs and fake checksums clearly marked as fixtures. Do not add a network call.

Include the fields, states, and rules in the baseline: role, compatibility, one active model per role, and refusal to delete an active model while it is busy. The history table is schema version 1 and already has transcript, delivered text, and polish mode, even though no row is written yet. Persist download and activation state in Room. Keep settings in DataStore. The only fixture is a speech fixture. Do not add a polish model URL.

Unit-test legal transitions, illegal transitions, activation of an incompatible fixture, and deletion rules.

Acceptance: tests cover the state machine, and no production code contacts the network.

### PROMPT 5 — Download manager

Implement the download use case behind an interface.

Requirements from the baseline: HTTPS only, progress, cancel, pause and resume when the server supports range requests, retry after process death, SHA-256 before the file becomes usable, partial files kept out of the active directory, atomic same-volume rename, duplicate-download prevention, free-space check, and safe delete.

Use a data-sync foreground service for an active transfer. WorkManager must not be the component that holds the socket while the user is watching. Unit-test the state machine with a fake HTTP server and small files. Do not download a real model yet.

Handle: offline, interrupted transfer, disk full, bad checksum, missing file, HTTP error, cancel, and process restart.

Acceptance: automated tests prove a bad checksum cannot become active, and a resumed fixture finishes with the right hash. Document the manual kill-and-resume check for a later phone pass.

### PROMPT 6 — Engine spike

Spike transcribe.cpp on Android. Do not integrate sherpa-onnx in the same change.

Prove:

1. The NDK build produces `arm64-v8a` libraries from the cloud build.
2. Those libraries are 16 KB aligned. Check the ELF alignment and fail the spike if they are not.
3. A tiny JNI call loads the library and reports the engine version.
4. One public ungated GGUF of OpenAI Whisper Small runs on the owner’s personal phone when that phone is available for the run. Record load time, peak memory, audio duration, and compute time. If that phone check is not run, say that speed is unmeasured and do not add the model to the catalog as approved. If Whisper Small is slower than speech, or a short clip misses the 1500 ms stop-to-text target, the next measurements are Whisper Base and then Whisper Tiny. Do not send audio to a server. Do not switch family in this prompt.
5. The model card license and SHA-256 are written into `Docs/adr/007-first-asr-model.md` from the sources you actually fetched.

Put the JNI API behind a speech session in `domain`. Open the session when recording starts, accept PCM frames, and return text from `finish()`. The first native call may transcribe the whole buffer inside `finish()`. Do not make a one-shot `transcribe(file)` function the domain port. `partials` may stay empty. An optional hint string for a future dictionary exists and is unused by the UI.

If transcribe.cpp cannot meet items 1–3, stop and write the failure in the ADR. Do not start the sherpa-onnx fallback until this prompt is reviewed.

No llama.cpp. No model bytes in Git. Add the alignment check to CI for the libraries this spike builds.

Acceptance: CI builds the native library and passes the alignment check, or the ADR explains the concrete build failure.

### PROMPT 7 — Record and transcribe inside the app

Wire the home-screen microphone to the recorder service and the engine.

Requirements from the baseline: runtime permission from the activity, voice-recognition audio source, resample to 16 kHz mono, frames into a speech session opened when recording starts, the active speech model already resident, foreground notification, audio-focus loss, cancel versus stop, 60-second cap, no transcript logging, delete the temporary audio, run deterministic polish, save the transcript and the delivered text to Room, and show engine failures in the UI. Do not load llama.cpp in this prompt.

Ship the first pinned model through the Prompt 5 downloader. The home screen transcribes only when that model is downloaded and active.

VAD trimming is in this milestone only after an untrimmed recording has produced text. If VAD slips, ship the untrimmed path and record VAD as a follow-up in `Docs/Status.md`.

Unit-test resampling, the duration cap, cancel, and the rule that a failed transcribe does not invent text. Mark physical microphone checks as manual.

Acceptance: unit tests pass. On a phone, with the network disabled after the model download, a spoken phrase appears on the home screen. If you cannot run the phone check, the milestone is not complete.

### PROMPT 8 — System voice input

Expose the working pipeline through:

1. `RecognitionService`, with the manifest contract verified against the pinned SDK.
2. An exported recognize-speech activity with a visible stop and cancel panel.

Onboarding explains how to select this app as the system voice input and uses the platform settings intent when it exists. If microphone permission is missing, these entry points open `MainActivity` instead of failing silently.

Return the transcript to the caller. Persist it before returning. Cancel returns no text.

Do not add the IME in this prompt. Do not claim Gboard support. Test with one keyboard that uses Android’s speech API, or document that the phone test is still open.

Acceptance: automated tests cover the session state machine. A device test shows text landing in another app from a non-Gboard voice button, or the status page says that device test has not been run.

### PROMPT 9 — Voice keyboard and fallback

Add the minimal voice IME from the baseline. It uses the same pipeline and inserts with `commitText`. It refuses password input types. It offers the system keyboard picker. It does not record keystrokes and does not read the current field.

When insertion fails, keep the history row and show a copy action. The in-app history screen can copy as well.

Update onboarding so Gboard users have a path that does not depend on Gboard’s mic button.

Test the insertion coordinator with a fake input connection. The physical check is: open a notes app, switch to our voice keyboard, dictate, and see the text in the note.

Acceptance: unit tests cover password refusal and a failed input connection. The phone check is recorded in `Docs/Status.md`.

### PROMPT 10 — Privacy and lifecycle

Review the implementation against section 8 of the baseline.

Confirm and fix:

- Backup rules exclude history and models.
- Cleartext is off.
- Release logging cannot print transcripts or audio.
- Model delete removes files.
- A failed download cannot replace a good model.
- Recording stops on cancel, audio-focus loss, and service destruction.
- Foreground-service types match the services that are started.
- The permission list matches the manifest.
- R8 keep rules cover JNI in a minified build, if release minify is already on. If minify arrives in Prompt 13, leave a note in `Docs/Status.md`.

Write `Docs/Privacy.md` in plain language: what stays on the device, what the network is used for, and which permissions exist.

Acceptance: a checklist in `Docs/Privacy.md` is marked with file references, and unit tests still pass.

### PROMPT 11 — Test evidence

Fill the gaps that are still automated.

Unit tests to have before calling MVP tested:

- catalog transitions
- download checksum and resume
- view models for home, models, and history
- resampling and the duration cap
- recognizer session and IME insertion coordinator
- history delete

CI already builds the APK and runs unit tests. Add the native alignment step if it is not there yet. Publish test results as an artifact. Do not add an emulator job.

Extend `Docs/DeviceChecklist.md` with: first install, permission denial, voice-input setup, model download, airplane-mode dictation, cancel, insertion from another keyboard, insertion from our IME, Gboard behavior, password field, low storage, process kill during download, and process kill during inference.

Run the automated tests and paste the real command output summary into `Docs/Status.md`. Do not mark device rows as passed unless you or the owner ran them.

Acceptance: Actions is green, and every device row is either “passed” with a date or “not run.”

### PROMPT 12 — On-device polish model

Do not start this prompt until the speech-loop checks in section 10 are green. The polish stage and the history columns already exist. This prompt fills the language-model implementation. It does not add a new session type.

Spike one small, ungated, license-cleared GGUF with llama.cpp, or stop if no such file exists. Measure it on the owner’s personal phone with the speech model still loaded. Record both peak memory numbers and the polish duration. Do not unload the speech model to run the test. Do not send the transcript to a server. No API key.

The language model may remove fillers, repair punctuation, apply a spoken self-correction, and format a spoken list. It may not add facts, answer the user, or translate. If it throws, returns empty, exceeds `POLISH_DEADLINE_MS`, or both models do not fit, deliver the deterministic text. Dictation still completes.

If the combined measurement does not fit, or polish usually hits the deadline, leave the language model unloaded and say so in the ADR. The product still ships the deterministic stage.

Acceptance: `Docs/adr/008-polish-model.md` records the file that was fetched, the license, both memory numbers, the polish duration, and whether the language model is accepted or rejected. It quotes a URL and a checksum only from that fetch. The session reducer tests show that a polish failure still persists and delivers the deterministic text.

### PROMPT 13 — Release candidate

Prepare a release build without publishing it.

The app license is MIT. Include a root `LICENSE` file, the third-party attribution inventory, versioning, release APK and AAB, signing from GitHub secrets, `Docs/Privacy.md` suitable to host as a static policy, permission copy, icon, the model install guide, and a troubleshooting page for sideload and voice-input setup.

Check the current Play target API and foreground-service policy before configuring the upload. Generate the artifacts in Actions. Report their names. Do not submit them to Play.

Acceptance: a signed release artifact is produced from CI, the repo contains no keystore, and `Docs/Status.md` lists known limitations.

---

## 14. Start here

The production implementation plan is [ImplementationPlan.md](ImplementationPlan.md). It turns the prompts below into ordered pull requests. This file stays the binding architecture. If the plan and this file disagree, this file wins.

1. Put this repository on GitHub.
2. Paste Prompt 0 into the coding agent’s standing instructions.
3. Run Prompt 1, review the ADRs, then Prompt 2.
4. Install the first debug APK on a phone only to prove sideloading. Real microphone proof is Prompt 7.

The first engineering deliverable is a Codespace that builds a debug APK in Actions. Native code starts at Prompt 6, after the app shell and the download state machine exist.
