# ADR 006 — Runtime pending

| Field | Value |
| --- | --- |
| Status | Accepted. The speech library is pinned. Prompt 7 records untrimmed audio. The phone loaded the library on 21 December 2026. Settings on the iQOO Neo 6 shows “Speech engine transcribe.cpp 0.6.0”. The owner reported airplane-mode dictation on 21 December 2026. Speed is unmeasured. |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

The speech engine and the polish language model are chosen as a strategy in ADR 003. Actions run 50807545115 compiled the pinned speech library and passed the 16 KB check. The phone loaded that library on 21 December 2026. Neither engine has been measured. This record exists so later prompts do not treat the strategy as a passing benchmark.

The test device is the owner’s iQOO Neo 6, Android 14, Funtouch OS 14, with RAM reported as 8 + 8 GB on 21 December 2026. The same figures are in `Docs/Status.md`. The build is `arm64-v8a` only, so a 32-bit phone cannot install it.

## Decision

- The speech library is transcribe.cpp 0.6.0, commit `fcdf11ce393741db1bf7a84c9d3b6d74c6684866`, from `https://github.com/handy-computer/transcribe.cpp`. The source tarball SHA-256 is `2549f11a50447b95db742844b0c1f7c9eb4a9fa9408aa23ff800e34aa7a1a8a2`. ggml is the copy vendored in that tarball, upstream commit `2ca32666e16586ff4e8008b8c92f2e534b8e4f51`. Both libraries are MIT. This pin is not a model-weight license.
- The build is CPU only. `GGML_NATIVE` is off. `GGML_CPU_ARM_ARCH` is `armv8-a`, so the binary does not require dotprod, i8mm, or SVE. The test phone is a Snapdragon 870. That choice is not a speed result. One shared JNI library, `libvoxlocal_speech.so`, statically links the speech archive and ggml. The page size flag is 16 KB. `UnavailableSpeechEngine` remains the test fallback. Production binds `TranscribeCppEngine`. The version string comes from `transcribe_version()`.
- The speech port is a session. It accepts PCM frames, finishes to a transcript, and can be cancelled. `partials` exists and stays empty. JNI `nativeTranscribe` is called only from `finish()`. Trim is ignored, so `vadApplied` is false. The dictionary hint is stored and is not passed to the library. There is no one-shot file call.
- No speech model is resident until the phone downloads one and the row becomes active. Startup load is a no-op until one non-fixture Active speech row has a file. `Docs/adr/007-first-asr-model.md` records the fetched Whisper Small file. That file is not approved. Speed is unmeasured.
- Polish is a separate port, `TextPolish`. The binding until Prompt 12 is deterministic cleanup. The polish language model is not chosen. llama.cpp is not a dependency yet. No polish URL and no polish checksum exist.
- The first speech model to measure is OpenAI Whisper Small, multilingual. The fetched file, URL, byte size, card license, and SHA-256 are in `Docs/adr/007-first-asr-model.md`. The phone downloaded it and the owner reported airplane-mode dictation. No millisecond figure was given, so the row is downloadable and is not approved.
- Capture, once the recorder exists: `AudioRecord`, `VOICE_RECOGNITION`, 16 kHz mono PCM16, with one 48 kHz retry if 16 kHz does not open. Resample in-process. The 31-tap Hamming filter at a 7600 Hz cutoff is an unmeasured starting point, not a measured anti-alias design. No signal-to-noise claim is made.
- Prompt 7 records untrimmed audio. On 21 December 2026 Home showed one Wi-Fi transcript, and the owner then reported that dictation works in airplane mode. Silero trim stays a follow-up. VAD is not in this change. VAD failure falls back to the untrimmed clip.
- Speed stays **unmeasured**. The 1500 ms stop-to-text figure is a target. It is not a result. Actions run 50807545115 recorded the build and the 16 KB check. On 21 December 2026 Settings on the iQOO Neo 6 showed “Speech engine transcribe.cpp 0.6.0”, so the phone loaded the library. A JVM test still shows “Speech engine is not loaded.”

## Consequences

- Do not copy a URL, a byte size, or a checksum into the app from memory. The one exception is the file fetched for `Docs/adr/007-first-asr-model.md`. Do not add another row that way.
- Do not add sherpa-onnx, whisper.cpp, llama.cpp, or an extra ONNX Runtime in the speech spike.
- If transcribe.cpp fails the Android build or the 16 KB check, stop. Write the concrete failure in this file and in `Docs/Status.md`. Do not add the fallback in that same pull request.
- Prompt 12 may add `Docs/adr/008-polish-model.md` only after its own fetch and phone measurement. Until then the language model stays unloaded.
