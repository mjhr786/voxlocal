# VoxLocal device checklist

The phone is an iQOO Neo 6, Android 14, Funtouch OS 14. RAM was reported by the owner as 8 + 8 GB.

A row is `passed` only with a date and that phone. A check the owner ran that missed its target is `failed`. A check nobody has run is `not run`. A unit test does not pass a device row. Milestones 6, 8, and 9 stay open.

## Automated

`.github/workflows/android.yml` runs these on every push. There is no emulator job.

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
bash tools/check_elf_alignment.sh app/build/outputs/apk/debug/app-debug.apk
```

| Artifact | Path uploaded |
| --- | --- |
| `unit-test-results` | `app/build/reports/tests/testDebugUnitTest/**` |
| `debug-apk` | `app/build/outputs/apk/debug/*.apk` |
| `room-schema` | `app/schemas/**` |

The Windows PC has no Java. The Gradle summary for the change that added this page is written in [Status.md](Status.md) after that Actions run finishes. It is not invented here.

## Device

| Check | Result | Evidence |
| --- | --- | --- |
| First install of the debug APK from the browser | passed | 21 December 2026. The owner installed a debug APK on this phone. The first screen showed VoxLocal and the tagline. The report did not say the file was opened from the phone browser. |
| Permission denial | not run | The owner has not reported denying the microphone. |
| Voice-input settings screen actually reached | not run | The owner has not reported opening the system voice-input settings. Switching the keyboard to VoxLocal is a different screen and is recorded on the notes row. |
| Model download | passed | 21 December 2026. The owner downloaded Whisper Small through the app. Model detail showed it in use for dictation. Deleting that file on the phone has not been run. |
| Airplane-mode dictation after the model is installed | passed | 21 December 2026. The owner reported that in-app dictation works in airplane mode. No new transcript text was pasted, and no millisecond figure was given. |
| Stop-to-text time for a short clip with the speech model already warm | failed | 21 December 2026. A short text took 7 seconds to respond. That misses 1500 ms. The report did not say whether the model was already warm or whether the phone was in airplane mode. Load time, peak memory, audio duration, and compute time were not recorded. The PC has no platform-tools. Whisper Small stays unapproved. On 27 December 2026 the owner timed a short text again with a stopwatch at 7 seconds and said the language model is not loaded. Warm state and airplane mode were not stated for that timing. |
| Cancel inserts nothing | not run | Cancel on the phone has not been reported. |
| Stop keeps text when insertion fails | not run | A failed insertion on the phone has not been reported. |
| Polish deadline or polish failure still inserts the deterministic text | not run | A polish failure on the phone has not been reported. Actions run 52106142422 on `8d21dad` built the language-model library on 27 December 2026. On 27 December 2026 the owner said the language model is not loaded. |
| Both models resident, or the ADR that rejected the language model | not run | [adr/008-polish-model.md](adr/008-polish-model.md) records a fetched file that is not approved. Actions run 52106142422 built the library. Peak memory and polish duration have not been measured. |
| Insertion from a non-Gboard keyboard that uses the speech API, with the panel resumed before the mic starts | not run | Gboard is the only keyboard. A non-Gboard voice button has not returned a transcript. |
| Insertion from our voice input into a notes field after the panel finishes and the input method is shown again | failed | 21 December 2026. The owner switched the input method to VoxLocal in a notes app and could not see the VoxLocal panel. No text landed in the note. Which Actions artifact was installed was not reported. Actions run [52094197299](https://github.com/mjhr786/voxlocal/actions/runs/52094197299) on `c80a772` built a bounded strip on 27 December 2026. Actions run [52096393713](https://github.com/mjhr786/voxlocal/actions/runs/52096393713) on `011e21a` is a later debug APK with that same strip. The phone has not installed either build. On 27 December 2026 the owner reported again that selecting VoxLocal in another app still shows no panel. The subtype stays voice. The follow-up enables that subtype and asks the system to show the strip. That follow-up has not been installed. At 18:39 the same day the owner sent screenshots of Wispr Flow in a notes app: Gboard stayed visible, a floating button started recording, and a check mark was the stop control. The owner then chose that floating button. The service can read the focused field. Password fields stay blocked. The phone has not tried it. Actions run [52119316964](https://github.com/mjhr786/voxlocal/actions/runs/52119316964) on `0d545cf` passed on 27 December 2026. 192 tests, 0 failures, 0 skipped. The phone has not installed that debug APK, and this row stays failed until text from VoxLocal lands in the note. |
| Gboard behavior | not run | Gboard is the only keyboard. Whether its voice button calls this app has not been checked. The onboarding sentence stays an expectation. |
| Password field does not record | not run | A password field has not been tried on the phone. |
| Low storage refuses the download | not run | Low storage has not been tried on the phone. |
| Process kill during download leaves the partial and a Paused row | not run | The phone has not been killed during a download. |
| Process kill during inference leaves a history row if persist had happened, and does not leave a PCM file | not run | The phone has not been killed during speech. |
| Headset or Bluetooth mic | not run | A headset or Bluetooth microphone has not been tried. |
| Perceived resample quality | not run | Perceived resample quality has not been reported. |
| A notification duck does not abort dictation | not run | A notification during dictation has not been reported. |
| A call or real focus loss does | not run | A call or other focus loss during dictation has not been reported. |
| Clipboard is cleared only after leaving our UI and coming back | not run | Clipboard clearing after leaving and returning has not been reported. |
| `BIND_ALLOW_ACTIVITY_STARTS` result for the recognition service | not run | The recognition service has not been observed starting its panel on this phone. The app does not request that permission. |
| Release build loads the native library | not run | Actions run 52106142422 produced an unsigned release APK and bundle on 27 December 2026. A release build has not been installed. |
