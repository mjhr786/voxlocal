# ADR 001 — Kotlin on Android

| Field | Value |
| --- | --- |
| Status | Accepted |
| Date | 21 December 2026 |
| Baseline | [InitialAnalysis.md](../InitialAnalysis.md) |

## Context

VoxLocal is one Android app. The hard parts are Android services and a JNI boundary. The owner is an experienced .NET developer and new to Android. The Windows PC is not the build machine. GitHub Codespaces and GitHub Actions are.

An Activity is a screen with a lifecycle. A Service has no screen. A foreground service is how Android keeps microphone or download work alive while the user can see a notification. It is not a .NET `BackgroundService`, and it is not a WorkManager job. JNI is the P/Invoke boundary into the native library. Gradle `:app` is the single project until a later spike writes a measured reason to split one.

## Decision

- Language: Kotlin. UI: Jetpack Compose, Material 3, edge-to-edge.
- Concurrency: coroutines and Flow. Native calls never run on the main thread.
- Structure: Clean Architecture by package inside one `:app` module. Packages are `app.voxlocal`, `app.voxlocal.ui`, `.domain`, `.data`, `.engine`, and `.speech`.
- Domain holds business rules and does not import `android.*` or `androidx.*`.
- Constructor injection. One composition root, `AppGraph`, created in `VoxLocalApp`. No Hilt, Koin, or Dagger unless a later ADR says the root is no longer readable.
- Display name **VoxLocal**. Tagline **Voice AI. Completely on-device.** The launcher label is the name only. The tagline means the speech model and the polish model run on the phone. It does not add a chatbot, a cloud model, or an account.
- `applicationId` and the Kotlin namespace are **`app.voxlocal`**. The owner has no domain. This id is permanent. Changing it later is a new install. Model files and history do not move.
- App license: **MIT**, chosen 21 December 2026. Prompt 13 adds the root `LICENSE` file. The app license does not license model weights.
- `minSdk` 29. `targetSdk` 36. ABI `arm64-v8a` only. No 32-bit ABI. `x86_64` only if a later debug-only emulator variant is added on purpose.
- `compileSdk` 37 with `compileSdkMinor` 2, so the platform is 37.2. The owner accepted compile SDK 37 on 21 December 2026. Actions run 1 then showed Compose 1.13.1 requires 37.1 or newer and named 37.2. `targetSdk` stays 36 so the app does not opt into Android 17 runtime behavior. Play still accepts target 36.

## Consequences

- Shared Kotlin Multiplatform, iOS, and desktop code are out of this repository’s first release.
- A second Gradle module is allowed only in the speech-engine spike, and only with the reason written in that ADR.
- User-facing strings use VoxLocal. They do not use Handy’s name, logo, or brand assets.
- The repository directory may remain `LocalVoiceToText`.
