# ADR 002 — How text gets into other apps

| Field | Value |
| --- | --- |
| Status | Accepted |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

Handy on the desktop pastes into the focused field. Android does not let an ordinary app do that. A foreground service cannot type into another app. The supported platform paths are a recognition service, a recognize-speech activity, and an input method the user has selected.

A `RecognitionService` is the plugin a keyboard binds with `SpeechRecognizer`. The keyboard inserts the text we return. An `InputMethodService` is a keyboard. It can call `commitText` only on a field that is using our keyboard.

On `targetSdk` 36, a microphone foreground service can be started only while the app has a visible resumed activity. `MainActivity` or `VoiceInputActivity` is that activity. The recognition service and the input method hand off by starting `VoiceInputActivity`. They do not start `RecorderService`.

## Decision

Insertion order:

1. `AppRecognitionService` for keyboards that call `SpeechRecognizer`.
2. An exported activity for `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`.
3. A minimal voice input method that inserts with `InputConnection.commitText()`.
4. Clipboard as a copy action when insertion fails. It is not the design.

The in-app microphone on `MainActivity` is the first end-to-end proof. System insertion does not block that proof.

Rules that stay with those paths:

- Every `startActivity` from the recognition service or the input method sets `Intent.FLAG_ACTIVITY_NEW_TASK`, including the permission hand-off to `MainActivity`. `excludeFromRecents` and `singleTop` stay.
- `FLAG_ACTIVITY_NEW_TASK` does not replace `BIND_ALLOW_ACTIVITY_STARTS` (API 34). If `startActivity` is still blocked after the flag is set, that pull request stops, the result is written in `Docs/Status.md`, and the microphone service is not started from the service or the input method.
- `RECORD_AUDIO` is requested only from `MainActivity`.
- The voice input method has no QWERTY, no keystroke capture, and no field reading. It refuses password, visible-password, web-password, and number-password fields. Domain sees only `secret` and whether a connection exists.
- Commit runs on the `InputConnection` delivered by a later `onStartInput` after the panel finishes, and only when that field is not secret. `IME_RESHOW_DEADLINE_MS` is 3000. It is an engineering deadline, not a benchmark. A missed reshow leaves the history row as copy-offered and allows the next session.
- `RecorderService` is the single `AudioRecord` owner. `onStartCommand` calls `startForeground` with the microphone type before opening the recorder, and returns `START_NOT_STICKY`.
- Tap to toggle. No hold-to-talk, no global hotkey, no continuous background recording.
- Gboard is expected not to delegate to a third-party recognizer. That is not stated as fact until the phone test says so.
- On 27 December 2026 the owner added a floating button. It draws over other apps and an Accessibility service places text in the focused field while the current keyboard stays. Password fields stay blocked. The service does not capture keystrokes or perform gestures, and it does not store the field text. `BubbleMicActivity` is the resumed activity that starts the microphone, and it finishes after `startForeground` so the keyboard can return. The overlay and the accessibility service do not start `RecorderService`.

## Consequences

- No programmatic keyboard switch. The floating button is an extra insertion path, not a replacement for the voice keyboard.
- Cancel inserts nothing. Stop keeps the text even if insertion fails. A failed floating-button insert puts the dictated text on the clipboard.
- Prompt 8 verifies the recognition-service manifest metadata against the pinned SDK before any sample XML is copied.
- Headset and Bluetooth microphones stay a known limitation until the device checklist records a result.
