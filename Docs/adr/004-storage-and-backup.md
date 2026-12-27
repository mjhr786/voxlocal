# ADR 004 — Storage and backup

| Field | Value |
| --- | --- |
| Status | Accepted |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

The app stores settings, a model catalog, download progress, and dictation history. It also stores large model files and short temporary audio. An Android backup or a device-to-device transfer must not copy the history database or the model files to Google. The first manifest exists before any of those files exist.

DataStore is a small preferences file. Room is SQLite plus a compile-time DAO. History is not a preference, and a download job is not a preference.

## Decision

- Settings live in DataStore: onboarding complete, trailing space, duration cap (default 60 seconds, clamped to 1..60 until a device test raises the cap), and the active speech model id as a cache.
- Room database `lvt.db`, schema version 1, `exportSchema` true, no destructive migration. Room owns which model is active for each role. DataStore is repaired from Room. `active_polish_model_id` was absent until Prompt 12. Prompt 12 added that cache. Room is still the authority.
- History schema version 1 is created before any row is written. Columns: `transcript` (speech text before polish), `deliveredText`, `polishMode` (`Deterministic` or `OnDeviceLlm`), `modelId`, `polishModelId` (nullable), `durationMs`, `asrDurationMs`, `polishDurationMs`, `language` (nullable), `insertionOutcome`, `origin`. No destination package, no audio, no URL, and no path.
- Model files live in `noBackupFilesDir`. A verified download moves into place with a same-volume rename. A bad checksum never becomes active.
- Temporary PCM lives in `cacheDir/audio` and is deleted on success, failure, cancel, and process start. History does not store audio.
- The blank first manifest sets `android:allowBackup="false"`. The catalog pull request sets `allowBackup` true together with `backup_rules.xml` and `data_extraction_rules.xml` that exclude `lvt.db`, its `-wal` and `-shm` files, and `models` from both cloud backup and device transfer, before any history row is written.
- Cleartext is disabled. Catalog URLs are HTTPS. No certificate pinning.
- No broad storage permission and no `MANAGE_EXTERNAL_STORAGE`.
- An active model is not deleted until inference is idle and another model of the same role is active, or the user deactivates it first.
- Logs take codes, longs, enum names, and only three string keys: catalog model id, engine version, and state. No transcripts, PCM, URLs, paths, or device ids. No analytics SDK.

## Consequences

- Adding the polish columns later would be a migration. They exist in schema 1 so Prompt 12 does not restructure the database.
- The app license does not decide backup policy. Model weights are excluded because they are large and because their license is separate.
- A public privacy policy is a static page from `Docs/Privacy.md` in Prompt 10. It is not a backend.
