# ADR 006 — Runtime pending

| Field | Value |
| --- | --- |
| Status | Accepted. Neither spike has run. |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

The speech engine and the polish language model are chosen as a strategy in ADR 003. Neither has been compiled for this app, loaded on a phone, or measured. This record exists so later prompts do not treat the strategy as a passing benchmark.

The test device is the owner’s personal phone. Its marketing name, Android version, and RAM are copied from the device when the checklist is filled. They are not invented here. The build is `arm64-v8a` only, so a 32-bit phone cannot install it.

## Decision

- transcribe.cpp is the first engine to spike. The spike has not run. `UnavailableSpeechEngine` is the binding until it does. That implementation returns an unavailable failure and does not touch the network or a native library.
- The speech port is a session. It accepts PCM frames, finishes to a transcript, and can be cancelled. `partials` exists and stays empty in the first build. JNI `nativeTranscribe` is called only from `finish()`.
- Polish is a separate port, `TextPolish`. The binding until Prompt 12 is deterministic cleanup. The polish language model is not chosen. llama.cpp is not a dependency yet. No polish URL and no polish checksum exist.
- The first speech model to measure is OpenAI Whisper Small, multilingual. The exact GGUF file, URL, byte size, card license, and SHA-256 are written only in `Docs/adr/007-first-asr-model.md`, and only after that file is fetched and a measurement on the owner’s personal phone exists. If that phone check is not run, the spike does not add a catalog row and does not call the model approved.
- Capture, once the recorder exists: `AudioRecord`, `VOICE_RECOGNITION`, 16 kHz mono PCM16, with one 48 kHz retry if 16 kHz does not open. Resample in-process. The 31-tap Hamming filter at a 7600 Hz cutoff is an unmeasured starting point, not a measured anti-alias design. No signal-to-noise claim is made.
- The first phone transcript sends the whole clip. Silero trim is the next commit on that milestone. VAD failure falls back to the untrimmed clip.
- Speed stays **unmeasured**. The 1500 ms stop-to-text figure is a target. It is not a result.

## Consequences

- Do not copy a URL, a byte size, or a checksum into the app from memory, from a model card, or from the baseline.
- Do not add sherpa-onnx, whisper.cpp, llama.cpp, or an extra ONNX Runtime in the speech spike.
- If transcribe.cpp fails the Android build or the 16 KB check, stop. Write the concrete failure in this file and in `Docs/Status.md`. Do not add the fallback in that same pull request.
- Prompt 12 may add `Docs/adr/008-polish-model.md` only after its own fetch and phone measurement. Until then the language model stays unloaded.
