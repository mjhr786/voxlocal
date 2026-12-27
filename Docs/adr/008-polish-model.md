# ADR 008 — Polish file, fetched and not approved

| Field | Value |
| --- | --- |
| Status | Fetched. Not approved. The phone measurement has not been run. |
| Date | 27 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

Text cleanup already runs on the phone as deterministic text. Prompt 12 adds one on-device language model beside the speech model. The owner asked for the remaining development to finish before the next phone test. This record is the file that was fetched. It is not an approval, and it is not a measurement.

## Decision

- The runtime is llama.cpp 1.2.0, commit `7b923e60af99239b876f33c192b736623ab573cf`. CPU only. `GGML_NATIVE` is off. The ARM architecture is `armv8-a`. The library is `libvoxlocal_polish.so`. It does not replace `libvoxlocal_speech.so`.
- The file is the official ungated Qwen2.5-0.5B-Instruct GGUF, quant Q4_K_M. The card is not gated. The fetch did not ask for an account.
- URL: `https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_k_m.gguf`
- Card revision: `9217f5db79a29953eb74d5343926648285ec7e67`
- File name: `qwen2.5-0.5b-instruct-q4_k_m.gguf`
- Size: 491,400,032 bytes. That is the Hub `Content-Length` and `X-Linked-Size` read on 27 December 2026.
- SHA-256: `74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db`. That is the Hub `X-Linked-ETag` for this file, not the CDN ETag. The app hashes the bytes again on download.
- License on the card: Apache-2.0. The app MIT license does not license these weights. Attribution names Qwen2.5 0.5B Instruct, quant Q4_K_M, and the upstream checkpoint `Qwen/Qwen2.5-0.5B-Instruct`.
- The catalog id is `qwen2.5-0.5b-instruct`. The display name is “Qwen 0.5B”. There is no polish fixture.
- The context cap in the app is 512. Generation stops at 96 tokens. The system prompt only edits dictated text. A blank result, a chat marker, a reply that is much longer than the transcript, a throw, speech that already used 1500 ms, or the 2000 ms hang cap returns the deterministic text.
- Speech stays loaded. A polish load failure unloads only the polish handle. The verified file is not deleted when the load runs out of memory.
- The debug APK does not contain the file. Git does not contain the file. Actions does not download it. Actions run 52106142422 on commit `8d21dad` built `libvoxlocal_polish.so` on 27 December 2026. That build does not load the file and does not approve it.
- Peak memory and polish duration are not measured. This ADR does not approve the file.

## Phone

Not run. The iQOO Neo 6 has not loaded this file. On 27 December 2026 the owner said the language model is not loaded. Both models resident, polish duration, and peak memory are unrecorded. On 21 December 2026 a short text with Whisper Small took 7 seconds, so the language model is skipped until speech is inside 1500 ms. That skip is the specified budget. It is not a measurement of this file.

## Consequences

- Milestone 12 stays open until a phone measurement approves this file or a later ADR rejects it.
- Dictation still completes. When the language model is skipped, missing, or late, the delivered text is the deterministic cleanup.
- Do not start Whisper Base or Tiny from this file. That measurement is separate, and it has not been requested as this change.
- Do not send the transcript to a server. Do not unload the speech model to make room.
