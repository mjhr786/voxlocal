# Install, models, and voice input

This is the sideload and setup guide. It does not publish the app.

## Sideload

GitHub Actions builds a debug APK, a release APK, and a release app bundle. The release files are signed only when the four `VOXLOCAL_` signing secrets are set on the repository. When those secrets are absent, the release APK and bundle are still produced and they are unsigned. No keystore is stored in this repository. The workflow does not upload anything to Google Play.

Install an APK over the existing VoxLocal app to keep the downloaded model files and history. Uninstalling the app removes them. The phone must allow install from the source you use. The package name is `app.voxlocal`.

The release build shrinks and obfuscates the app code. Debug does not. `versionName` is 0.1.0 and `versionCode` is 1. A release build has not been installed on the test phone.

## Model files

Open Models. Download Whisper Small for dictation. Download Qwen 0.5B for cleanup. Each finished download is checked and then activated. The files stay on this phone. The network is not used again for dictation.

Qwen 0.5B is fetched and not approved. If it does not load beside the speech model, dictation continues with deterministic cleanup. On the test phone, Whisper Small took 7 seconds for a short text, which is past the 1500 ms budget, so cleanup stays deterministic until speech is faster. That is expected. It is not a failed download.

Deleting a model in the app removes its finished file and any half-finished download. Airplane mode still dictates after the speech file is on the phone.

## Voice input

Choose VoxLocal in the system voice-input settings. This app cannot select it for you.

Enable VoxLocal in the keyboard settings, then switch to Voice input. Use that when the keyboard you type with does not call system voice input.

Gboard is expected not to use another app's voice recognition. That has not been checked on the test phone.

The voice panel does not start the microphone by itself. The microphone starts from the panel activity after you tap start. A password field does not start dictation. If the panel is not visible, leave the row unpassed and record what the phone showed. Do not switch the input-method subtype away from voice to force a keyboard strip.

## If something does not start

The microphone permission is requested from the main screen. A model that is not downloaded cannot transcribe. A download needs HTTPS. A redirect that leaves HTTPS is refused. Text that cannot be inserted is kept and can be copied. Cancel inserts nothing.
