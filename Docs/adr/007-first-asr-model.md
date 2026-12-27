# ADR 007 — First speech file, not yet approved

| Field | Value |
| --- | --- |
| Status | Fetched. Not approved. A short text took 7 seconds to respond on 21 December 2026 and again on 27 December 2026. That misses 1500 ms. The language model was not loaded for the later timing. Load time, peak memory, and real-time factor are unrecorded. |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

The speech library is transcribe.cpp 0.6.0. The phone loaded that library. No speech file was on the phone, so dictation stopped at “No speech model is loaded.” The owner required the file to be downloaded through the app before a phone test can exist. This record is the file that was fetched. The phone section records the 7 second timing. This file is not approved.

## Decision

- The file is OpenAI Whisper Small, multilingual. It is `whisper-small`, not `whisper-small.en`.
- The quant is Q8_0. The engine document for the pinned transcribe.cpp commit names Q8_0 as the default recommended quant and uses `whisper-small-Q8_0.gguf` in the quick start. This is the same model family. It is not a switch to Base, Tiny, or another family.
- The bytes were downloaded on 21 December 2026 from the public card. The card is not gated. The download did not ask for an account.
- URL: `https://huggingface.co/handy-computer/whisper-small-gguf/resolve/4afdc7942ecf1997f359deae48a63506b062eac4/whisper-small-Q8_0.gguf`
- Card revision: `4afdc7942ecf1997f359deae48a63506b062eac4`
- File name: `whisper-small-Q8_0.gguf`
- Size: 269,751,136 bytes
- SHA-256, recomputed from those bytes: `9b9c8811bbcc82a7766f0fb0925614bdacb0923b2cc630daeac17108b655b860`
- The same digest is the Git LFS oid published for that file at that revision.
- License on the card: Apache-2.0. The card’s NOTICE says the file is a conversion of `openai/whisper-small` at commit `973afd2`, and that the weights were not retrained. OpenAI’s own Whisper weights are published under MIT. This converted file’s card is Apache-2.0, so that is the license recorded here. The transcribe.cpp MIT license does not license the weights.
- The catalog id is `whisper-small`. The display name is “Whisper Small”. The fixture row stays and cannot be downloaded. No polish row was added.
- The debug APK does not contain the file. Git does not contain the file. Actions does not download it. The Models screen starts the existing downloader. After the hash matches, the app activates the row and loads it. Until that happens, a microphone tap still fails with no model loaded.
- Peak memory, load time, and real-time factor are not recorded. On 21 December 2026 the owner timed a short text at 7 seconds to respond. That misses the 1500 ms stop-to-text target. This ADR does not approve the file.

## Phone

On 21 December 2026 the iQOO Neo 6 downloaded this file through the app and showed it in use. Home then showed Done, Whisper Small, and the transcript “The response is little bit slow.” Model detail showed that transcript line as unavailable because that screen is not a dictation surface. It showed the catalog size, Apache-2.0, multilingual, and memory not measured. The status bar showed Wi-Fi, including traffic on the model screen, so that run was not airplane mode. The owner said the response felt a little slow. The screen did not show milliseconds. Later the same day the owner reported that dictation works in airplane mode and feels fine. No new transcript text was pasted with that report, and no millisecond figure was given. Those two reports are not a real-time factor and are not a pass or a fail of the 1500 ms target. Later the same day the owner timed a short text at 7 seconds to respond. The PC has no platform-tools, so load time, peak memory, audio duration, and compute time were not recorded. Seven seconds misses the 1500 ms stop-to-text target. It is not a real-time factor, and it does not approve this file.

The decode path after that report still uses this same file. It does not request segment timestamps, it keeps the engine session until the model is unloaded, and it pins the speech thread to the fast CPU cluster when sysfs names that cluster. Those changes are not a measurement. Actions run 50842116769 on commit `159f779` compiled them on 21 December 2026. 136 tests passed and the 16 KB check passed. The phone has not retried this build.

## Consequences

- A bad checksum cannot become active. The size in the catalog must match the HTTP size.
- The 7 second short-text timing misses 1500 ms. The next measurement is Whisper Base, then Whisper Tiny, on the same phone. Do not switch family in that change. Do not send audio to a server. The Wi-Fi transcript above is not that measurement. Load time, peak memory, and real-time factor are still unrecorded.
- Do not mark milestone 6 or 8 done from this file. Milestone 7’s airplane check is the owner’s 21 December 2026 report, not a speed approval of this file.
