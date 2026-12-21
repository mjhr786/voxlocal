#!/usr/bin/env bash
# Installs the pinned command-line Android SDK. No emulator images.
# sdkmanager in command-line tools 15859902 is deprecated. This script uses
# the android sdk install command that ships in the same package.
set -euo pipefail

SDK_ROOT="${ANDROID_HOME:-${HOME}/android-sdk}"
CMDLINE_TOOLS_VERSION="15859902"

export ANDROID_HOME="${SDK_ROOT}"
export ANDROID_SDK_ROOT="${SDK_ROOT}"

mkdir -p "${SDK_ROOT}/cmdline-tools"
ANDROID="${SDK_ROOT}/cmdline-tools/latest/bin/android"

if [[ ! -x "${ANDROID}" ]]; then
    work="$(mktemp -d)"
    trap 'rm -rf "${work}"' EXIT
    curl -fsSL -o "${work}/commandlinetools.zip" \
        "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip"
    unzip -q "${work}/commandlinetools.zip" -d "${work}"
    rm -rf "${SDK_ROOT}/cmdline-tools/latest"
    mkdir -p "${SDK_ROOT}/cmdline-tools/latest"
    mv "${work}/cmdline-tools/"* "${SDK_ROOT}/cmdline-tools/latest/"
    trap - EXIT
    rm -rf "${work}"
fi

# compileSdk 37.2. There is no platforms/android-37 package.
# Compose 1.13.1 rejects android-37.0 and requires 37.1 or newer.
"${ANDROID}" --sdk="${SDK_ROOT}" sdk install \
    "platforms/android-37.2" \
    "build-tools/36.0.0" \
    "platform-tools" \
    "ndk/30.0.16248370"
