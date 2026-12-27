#!/usr/bin/env bash
# Signs the release APK and AAB when all four secrets are present.
# The keystore is written only under RUNNER_TEMP and removed before exit.
# Missing secrets leave the unsigned artifacts and exit 0. Secret values are not printed.
set -euo pipefail

if [[ -z "${VOXLOCAL_KEYSTORE_BASE64:-}" || -z "${VOXLOCAL_KEYSTORE_PASSWORD:-}" || -z "${VOXLOCAL_KEY_ALIAS:-}" || -z "${VOXLOCAL_KEY_PASSWORD:-}" ]]; then
    echo "Release artifacts are unsigned. Signing secrets are absent."
    exit 0
fi

: "${ANDROID_HOME:?ANDROID_HOME is required}"
apksigner="${ANDROID_HOME}/build-tools/36.0.0/apksigner"
if [[ ! -x "${apksigner}" ]]; then
    echo "apksigner is missing under build-tools 36.0.0" >&2
    exit 1
fi

root="$(cd "$(dirname "$0")/.." && pwd)"
unsigned="$(find "${root}/app/build/outputs/apk/release" -name 'app-release-unsigned.apk' -print -quit)"
bundle="$(find "${root}/app/build/outputs/bundle/release" -name 'app-release.aab' -print -quit)"
if [[ -z "${unsigned}" || -z "${bundle}" ]]; then
    echo "Release APK or AAB is missing" >&2
    exit 1
fi

work="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/voxlocal-sign-$$"
mkdir -p "${work}"
chmod 700 "${work}"
cleanup() {
    rm -rf "${work}"
}
trap cleanup EXIT

umask 077
printf '%s' "${VOXLOCAL_KEYSTORE_BASE64}" | base64 -d > "${work}/release.keystore"
printf '%s' "${VOXLOCAL_KEYSTORE_PASSWORD}" > "${work}/store.pass"
printf '%s' "${VOXLOCAL_KEY_PASSWORD}" > "${work}/key.pass"

signed="$(dirname "${unsigned}")/app-release.apk"
"${apksigner}" sign \
    --ks "${work}/release.keystore" \
    --ks-pass "file:${work}/store.pass" \
    --ks-key-alias "${VOXLOCAL_KEY_ALIAS}" \
    --key-pass "file:${work}/key.pass" \
    --out "${signed}" \
    "${unsigned}"
"${apksigner}" verify "${signed}"

jarsigner \
    -sigalg SHA256withRSA \
    -digestalg SHA-256 \
    -keystore "${work}/release.keystore" \
    -storepass:env VOXLOCAL_KEYSTORE_PASSWORD \
    -keypass:env VOXLOCAL_KEY_PASSWORD \
    "${bundle}" \
    "${VOXLOCAL_KEY_ALIAS}"

echo "Release APK and AAB were signed."
