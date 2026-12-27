# VoxLocal privacy

VoxLocal dictates on this phone. The speech model and the text cleanup both run here. There is no account and no VoxLocal server.

The hostable copy of this statement is [privacy.html](privacy.html). The checklist under it points at the files that implement each rule. Rows other than the network, settings cache, and minify rows were checked on 21 December 2026. Those three rows were updated with the code on 27 December 2026. No new phone check was run for them.

## What stays on the phone

A recording is a temporary file in the app cache. The app deletes it when the session ends, and again when the app process starts. Android does not include the cache in backup.

The transcript and the cleaned text are rows in the app database `lvt.db` on this phone. Cloud backup and phone-to-phone transfer both skip that database, its write-ahead file, and its shared-memory file. An app update does not delete the database.

The speech model file lives in app storage that Android already keeps out of backup. Deleting the model in the app deletes the finished file, a half-finished download, and a leftover copy from a replacement that did not finish. A download that fails its check deletes only the half-finished file. It does not replace a file that already passed the check.

Settings can be restored by Android backup. Those settings are the duration limit, the trailing-space switch, whether onboarding is finished, and cached names of the active speech model and the active cleanup model. A cached name is not the model file. If the file is not on the phone, the app does not load one. Room remains the authority for which file is active.

The app does not store contacts, location, the name of the app you were typing in, or keystrokes. The accessibility service reads the focused field only to place dictated text, and it does not save what was already there. Password fields are skipped.

## Clipboard

Copy puts the dictated text on the clipboard after you tap Copy. If the floating button cannot place that text in the field, the same clip is put on the clipboard so you can paste it. The app does not read the clipboard and does not put your previous clip back.

The app clears that clip when you leave VoxLocal and come back, when the voice keyboard is shown again after it was hidden, or when the next recording starts. It does not clear the clip on the way out, because that is when you paste.

If the app process is killed before one of those moments, the clip remains with Android. This app cannot clear a clipboard it no longer controls, and it does not start a service to try.

## Network

The network is used to download model files. The request is HTTPS. The app sends a stable user agent, `VoxLocal/` plus the app version and `Android; arm64-v8a`. It does not send an advertising id, a device serial, the recording, or the transcript.

The speech file and the cleanup file are downloaded from their pinned addresses. The exact address, size, and checksum are in the app catalog. A redirect that leaves HTTPS is refused. The app does not pin a certificate.

After the files are on the phone, dictation and text cleanup run with the network off. Text cleanup is deterministic when the language model is not resident, when speech has already used the 1500 ms budget, or when cleanup hits the hang cap. The cleanup file is fetched and not approved. There is no cloud model.

## Permissions

The app asks for these permissions. The microphone is the only one that shows a system prompt from VoxLocal, and only from the main screen.

| Permission | Why |
| --- | --- |
| Microphone (`RECORD_AUDIO`) | Dictation |
| Internet (`INTERNET`) | Model-file download |
| Foreground service (`FOREGROUND_SERVICE`) | Required to show the recording and download notices |
| Microphone foreground service (`FOREGROUND_SERVICE_MICROPHONE`) | The recording notice while the microphone is on |
| Data-sync foreground service (`FOREGROUND_SERVICE_DATA_SYNC`) | The download notice while a model file is transferring |
| Notifications (`POST_NOTIFICATIONS`) | So Android 13 and newer can show those notices |
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | The floating button. Android grants this from system settings, not from a prompt inside VoxLocal. |
| Accessibility service | Places dictated text in the focused field. You turn it on in system settings. VoxLocal cannot turn it on. Password fields stay blocked. |

The app does not request storage management, contacts, location, phone state, or a battery-optimization exemption.

The download library merged into the app also requests wake lock, network state, boot completed, and foreground service. Those let an unfinished model download resume. They do not start the microphone. This app does not add a permission so another app can start the microphone screen.

While you dictate, a notification says the microphone is on. While a download you are watching is in progress, a notification shows that transfer. Neither notification contains the transcript.

## Recording

Cancel discards the recording and inserts nothing. Stop keeps the text even when it cannot be placed into the field. A phone call or another real loss of audio focus stops the recording. A notification that only ducks other audio does not.

A hidden field, such as a password, does not start dictation. The voice keyboard also refuses to commit into a hidden field.

## Logs

The app has no analytics and no crash-reporting account. Log lines stay on the phone. A release build writes a warning code, a model id, an engine version, or a state name. It does not write the transcript, the recording, a file path, or a download address.

## Checklist

Each row was checked against the file. The date for a row is in the introduction when it is not 21 December 2026.

- [x] Cloud backup and device transfer exclude `lvt.db`, `lvt.db-wal`, `lvt.db-shm`, and `models`. Files: `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/AndroidManifest.xml`.
- [x] Model files are under `noBackupFilesDir`. Capture audio is under `cacheDir`. Files: `app/src/main/kotlin/app/voxlocal/AppGraph.kt`, `app/src/main/kotlin/app/voxlocal/data/files/ManagedModelFiles.kt`, `app/src/main/kotlin/app/voxlocal/data/files/AudioCache.kt`.
- [x] Cleartext is off, and the download client stays on HTTPS. Files: `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml`, `app/src/main/kotlin/app/voxlocal/data/download/OkHttpDownloadClient.kt`.
- [x] A string log field is only `modelId`, `engineVersion`, or `state`. Release info lines are dropped. File: `app/src/main/kotlin/app/voxlocal/AppLog.kt`.
- [x] Copy clears on return, including the voice keyboard’s next show. A dead process cannot clear the clip, and no service is started to clear it. Files: `app/src/main/kotlin/app/voxlocal/AndroidTranscriptClipboard.kt`, `app/src/main/kotlin/app/voxlocal/MainActivity.kt`, `app/src/main/kotlin/app/voxlocal/speech/VoiceInputActivity.kt`, `app/src/main/kotlin/app/voxlocal/speech/VoiceInputMethodService.kt`.
- [x] Model delete removes the final file, the partial, and a leftover replace copy. File: `app/src/main/kotlin/app/voxlocal/data/files/NoBackupModelFileStore.kt`.
- [x] A failed checksum deletes the partial and does not call delete on the verified file. File: `app/src/main/kotlin/app/voxlocal/data/download/DownloadExecutor.kt`.
- [x] Cancel and focus loss release the microphone. Destruction of the recording service stops capture. A duck does not. Files: `app/src/main/kotlin/app/voxlocal/speech/InProcessDictation.kt`, `app/src/main/kotlin/app/voxlocal/speech/AudioFocus.kt`, `app/src/main/kotlin/app/voxlocal/speech/RecorderService.kt`.
- [x] The recording service is `microphone`. The download service and the merged WorkManager service are `dataSync`. File: `app/src/main/AndroidManifest.xml`. WorkManager 2.12.0 also contributes wake lock, network state, boot completed, and foreground service.
- [x] The app manifest requests the install-time permissions in the table above, plus Display over other apps, and does not request a microphone hand-off permission. The accessibility service is bound with `BIND_ACCESSIBILITY_SERVICE`. File: `app/src/main/AndroidManifest.xml`. The phone has not confirmed the floating button.
- [x] Release minify and resource shrinking are on. Debug stays unminified. The JNI keep rules for `NativeBridge` and `PolishNativeBridge` are in `app/proguard-rules.pro`. `Docs/Status.md` records that the release build has not been installed.
