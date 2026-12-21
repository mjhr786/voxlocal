# ADR 003 — Speech engine and polish stage

| Field | Value |
| --- | --- |
| Status | Accepted |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

The product is Handy-like dictation on Android with a Wispr Flow-like result: the user speaks, cleaned text appears, and the wait stays short. Wispr reaches that speed with cloud GPUs and, on Android, a floating bubble. This app copies neither.

Handy’s speech runtime is transcribe.cpp, which loads GGUF files and vendors Silero. Handy’s own cleanup is an experimental HTTP call. VoxLocal’s cleanup stays in-process.

The first speech model, chosen 21 December 2026, is OpenAI Whisper Small, the multilingual model usually called whisper-small. It is not whisper-small.en and not a Parakeet model. Choosing Whisper does not add whisper.cpp.

## Decision

- The first engine to spike is **transcribe.cpp**. One speech engine ships.
- sherpa-onnx is the fallback only if that spike fails compile, load, or 16 KB alignment, and only in a later reviewed change. The catalog does not mix GGUF and ONNX for the same engine.
- whisper.cpp is not a dependency.
- llama.cpp is the polish runtime only. It is a second JNI boundary, not a second speech engine, and not an HTTP client. Prompt 12 spikes it after a phone has produced a transcript. It is not added in the speech spike.
- The domain speech port is a session opened when recording starts: `accept(frame)`, `finish()`, `cancel()`, and `partials`. The first native call may transcribe the whole buffer inside `finish()`. Callers do not use a one-shot `transcribe` function. `partials` stays empty until a later build. Chunked transcription while the user is still speaking uses this same session and is not part of the first phone proof.
- `TextPolish` is a separate port. `DeterministicPolish` (trim, collapse whitespace, optional trailing space) ships with the first transcript. It does not rewrite grammar or translate.
- The language model may remove fillers, repair punctuation, apply a spoken self-correction, and format a spoken list. It may not add facts, answer the user, or translate.
- Polish failure, empty output, a deadline, or a speech stage that already used the latency budget delivers the deterministic text. Dictation does not fail because polish failed.
- The hot path never unloads the speech model to run polish. Both stay resident only after the owner’s phone shows they fit. Until that measurement, only the speech model is resident. One speech inference at a time and one polish inference at a time, never on the main thread.
- The active speech model loads on activation and on process start when the file verifies. It does not load on the stop tap.
- Product target, not a measurement and not a claim that Whisper Small meets it: stop-to-text within 1500 ms for a short utterance on the owner’s phone, airplane mode, models already warm. `POLISH_DEADLINE_MS` is 2000. It is a hang cap, not permission to spend two seconds.
- No model URL, byte size, or checksum is recorded in this ADR. OpenAI publishes Whisper weights under MIT. A converted GGUF can add terms, so the spike re-reads that file’s card.

## Consequences

- If Whisper Small is slower than speech, or a short clip misses 1500 ms, the next measurements are Whisper Base, then Whisper Tiny, on the same phone. The family does not change in that same unmeasured change. A faster family is a later measured row.
- If both models do not fit, or polish usually hits the deadline, Prompt 12 rejects the language model in `Docs/adr/008-polish-model.md` and dictation keeps delivering deterministic text.
- Audio is not sent to a server. There is no cloud polish, no API key, and no inference endpoint.
- The debug APK does not embed a model.
