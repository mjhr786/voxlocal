#!/usr/bin/env bash
# Fails when a packaged arm64-v8a LOAD segment is aligned below 16 KB,
# when another ABI is present, or when a required JNI symbol is missing.
# zipalign -P 16 runs only when the pinned build-tools binary accepts -P.
set -euo pipefail

if [[ $# -ne 1 ]]; then
    echo "usage: $0 <apk>" >&2
    exit 2
fi

apk="$1"
if [[ ! -f "${apk}" ]]; then
    echo "APK not found: ${apk}" >&2
    exit 2
fi

: "${ANDROID_HOME:?ANDROID_HOME is required}"
prebuilt="${ANDROID_HOME}/ndk/30.0.16248370/toolchains/llvm/prebuilt/linux-x86_64/bin"
readelf="${prebuilt}/llvm-readelf"
nm="${prebuilt}/llvm-nm"
if [[ ! -x "${readelf}" || ! -x "${nm}" ]]; then
    echo "Pinned llvm tools are missing under ${prebuilt}" >&2
    exit 2
fi

work="$(mktemp -d)"
trap 'rm -rf "${work}"' EXIT
unzip -q "${apk}" -d "${work}"

lib_root="${work}/lib"
if [[ ! -d "${lib_root}" ]]; then
    echo "APK has no lib directory" >&2
    exit 1
fi

shopt -s nullglob
abis=("${lib_root}"/*)
if [[ ${#abis[@]} -ne 1 || "$(basename "${abis[0]}")" != "arm64-v8a" ]]; then
    echo "Expected only lib/arm64-v8a. Found: ${abis[*]}" >&2
    exit 1
fi

sos=("${lib_root}/arm64-v8a/"*.so)
if [[ ${#sos[@]} -eq 0 ]]; then
    echo "No arm64-v8a libraries" >&2
    exit 1
fi

speech=""
polish=""
for so in "${sos[@]}"; do
    name="$(basename "${so}")"
    echo "Checking ${name}"
    if [[ "${name}" == "libvoxlocal_speech.so" ]]; then
        speech="${so}"
    fi
    if [[ "${name}" == "libvoxlocal_polish.so" ]]; then
        polish="${so}"
    fi
    mapfile -t aligns < <("${readelf}" -l -W "${so}" | awk '/LOAD/ { print $NF }')
    if [[ ${#aligns[@]} -eq 0 ]]; then
        echo "No LOAD segments in ${name}" >&2
        "${readelf}" -l -W "${so}" >&2
        exit 1
    fi
    for align in "${aligns[@]}"; do
        if [[ ! "${align}" =~ ^0x[0-9a-fA-F]+$ ]]; then
            echo "Unparsed LOAD alignment '${align}' in ${name}" >&2
            "${readelf}" -l -W "${so}" >&2
            exit 1
        fi
        value=$((align))
        if (( value < 0x4000 )); then
            echo "${name} LOAD align ${align} is below 0x4000" >&2
            exit 1
        fi
        echo "  LOAD ${align}"
    done
done

if [[ -z "${speech}" ]]; then
    echo "libvoxlocal_speech.so is not in the APK" >&2
    exit 1
fi
if [[ -z "${polish}" ]]; then
    echo "libvoxlocal_polish.so is not in the APK" >&2
    exit 1
fi

# Write the table first. grep -q closes the pipe early, and pipefail then
# treats the resulting SIGPIPE from llvm-nm as a missing symbol.
require_symbol() {
    local so="$1"
    local symbol="$2"
    local nm_out="$3"
    "${nm}" -D "${so}" > "${nm_out}"
    if ! grep -q " ${symbol}$" "${nm_out}"; then
        echo "Missing dynamic symbol ${symbol}" >&2
        cat "${nm_out}" >&2
        exit 1
    fi
    echo "Symbol ${symbol} is exported"
}

require_symbol "${speech}" "Java_app_voxlocal_engine_NativeBridge_nativeVersion" "${work}/speech-nm.txt"
require_symbol "${polish}" "Java_app_voxlocal_engine_PolishNativeBridge_nativePolishVersion" "${work}/polish-nm.txt"

zipalign="${ANDROID_HOME}/build-tools/36.0.0/zipalign"
if [[ -x "${zipalign}" ]]; then
    help="$("${zipalign}" -h 2>&1 || true)"
    if [[ "${help}" == *"-P"* ]]; then
        "${zipalign}" -c -P 16 4 "${apk}"
        echo "zipalign -P 16 passed"
    else
        echo "zipalign -P is not available on build-tools 36.0.0. ELF alignment was checked."
    fi
else
    echo "zipalign is missing. ELF alignment was checked."
fi

echo "16 KB alignment passed"
