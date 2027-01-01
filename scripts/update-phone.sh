#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
    cat <<'EOF'
Usage: scripts/update-phone.sh <all|pixel|samsung|auto|SERIAL|IP:PORT> [--apk FICHIER] [--debug]

Installe une mise à jour (adb install -r) sans effacer les données.
Cible par défaut : all (tente Pixel puis Samsung, chacun s'il est joignable).
Par défaut utilise dist/ev-data-latest.apk, sinon la release Gradle.
--debug installe app/build/outputs/apk/debug/app-debug.apk.
Pour le sans-fil : utiliser d'abord scripts/adb-wifi.sh, ou passer IP:PORT.
EOF
}

target="${1:-all}"
if [[ "$target" == "-h" || "$target" == "--help" ]]; then
    usage
    exit 0
fi
if [[ $# -gt 0 ]]; then shift; fi

APK=""
while [[ $# -gt 0 ]]; do
    case "$1" in
        --apk)
            APK="${2:-}"
            shift 2
            ;;
        --debug)
            APK="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Option inconnue : $1" >&2
            usage
            exit 1
            ;;
    esac
done

if [[ -z "$APK" ]]; then
    if [[ -f "$ROOT_DIR/dist/ev-data-latest.apk" ]]; then
        APK="$ROOT_DIR/dist/ev-data-latest.apk"
    elif [[ -f "$ROOT_DIR/app/build/outputs/apk/release/app-release.apk" ]]; then
        APK="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
    else
        echo "Aucun APK trouvé. Lancer scripts/release.sh (ou --debug après assembleDebug)." >&2
        exit 1
    fi
fi
if [[ ! -f "$APK" ]]; then
    echo "APK introuvable : $APK" >&2
    exit 1
fi

ADB_BIN="${ADB:-}"
if [[ -z "$ADB_BIN" ]]; then
    if command -v adb >/dev/null 2>&1; then
        ADB_BIN="adb"
    elif [[ -x "$HOME/Android/Sdk/platform-tools/adb" ]]; then
        ADB_BIN="$HOME/Android/Sdk/platform-tools/adb"
    else
        echo "adb introuvable. Installez platform-tools ou définissez ADB=/chemin/adb." >&2
        exit 1
    fi
fi

mdns_services() {
    "$ADB_BIN" mdns services 2>/dev/null || true
}

try_connect() {
    local addr="$1"
    [[ -n "$addr" ]] || return 1
    local state
    state="$("$ADB_BIN" -s "$addr" get-state 2>/dev/null || true)"
    if [[ "$state" != "device" ]]; then
        "$ADB_BIN" connect "$addr" >/dev/null 2>&1 || true
        state="$("$ADB_BIN" -s "$addr" get-state 2>/dev/null || true)"
    fi
    [[ "$state" == "device" ]]
}

resolve_from_mdns() {
    local needle="$1"
    local attempt line name addr
    local retries="${ADB_MDNS_RETRIES:-5}"
    local delay="${ADB_MDNS_DELAY:-1}"
    for ((attempt = 1; attempt <= retries; attempt++)); do
        mapfile -t lines < <(mdns_services | awk '$2 ~ /^_adb/ {print $1, $3}')
        for line in "${lines[@]}"; do
            [[ -n "$line" ]] || continue
            name="${line%% *}"
            addr="${line##* }"
            if [[ "$needle" == "any" || "$name" == *"$needle"* || "$addr" == *"$needle"* ]]; then
                if try_connect "$addr"; then
                    echo "$addr"
                    return 0
                fi
            fi
        done
        if (( attempt < retries )); then
            sleep "$delay"
        fi
    done
    return 1
}

resolve_serial_by_name_or_mdns() {
    local fixed="$1"
    if try_connect "$fixed"; then
        echo "$fixed"
        return 0
    fi
    local found
    if found="$(resolve_from_mdns "$fixed")"; then
        echo "$found"
        return 0
    fi
    echo "$fixed"
}

install_one() {
    local name="$1"
    local serial=""
    case "$name" in
        pixel)
            serial="$(resolve_serial_by_name_or_mdns "${PIXEL_SERIAL:-56181FDCR008WN}")"
            ;;
        samsung)
            serial="$(resolve_serial_by_name_or_mdns "${SAMSUNG_SERIAL:-R5CWC2G2NCJ}")"
            ;;
        auto)
            mapfile -t devices < <("$ADB_BIN" devices | awk 'NR>1 && $2=="device"{print $1}')
            if [[ ${#devices[@]} -eq 1 ]]; then
                serial="${devices[0]}"
            elif [[ ${#devices[@]} -gt 1 ]]; then
                echo "Plusieurs appareils connectés pour 'auto' ; précisez pixel, samsung, all ou IP:PORT." >&2
                "$ADB_BIN" devices -l >&2
                return 1
            elif serial="$(resolve_from_mdns any)"; then
                echo "Appareil découvert via mDNS : $serial"
            else
                echo "Aucun appareil connecté (y compris via mDNS)." >&2
                "$ADB_BIN" devices -l >&2
                if "$ADB_BIN" devices | awk 'NR>1 && $2=="unauthorized"{found=1} END{exit !found}'; then
                    echo "Un appareil est unauthorized : acceptez la boîte « Autoriser le débogage USB » sur le téléphone." >&2
                fi
                return 1
            fi
            ;;
        *)
            serial="$name"
            ;;
    esac

    if [[ "$serial" == *:* ]]; then
        local state
        state="$("$ADB_BIN" -s "$serial" get-state 2>/dev/null || true)"
        if [[ "$state" != "device" ]]; then
            echo "Connexion sans fil à $serial…"
            "$ADB_BIN" connect "$serial" >/dev/null || true
        fi
    fi

    local state
    state="$("$ADB_BIN" -s "$serial" get-state 2>/dev/null || true)"
    if [[ "$state" != "device" ]]; then
        echo "Appareil $serial indisponible (état: ${state:-absent})." >&2
        return 1
    fi

    echo "Installation de $(basename "$APK") sur $serial…"
    "$ADB_BIN" -s "$serial" install -r "$APK"
    echo "Mise à jour terminée (données conservées)."
    "$ADB_BIN" -s "$serial" shell dumpsys package com.activa73.evdata \
        | grep -E 'versionCode=|versionName=' | head -2 || true
    return 0
}

if [[ "$target" == "all" || "$target" == "both" ]]; then
    installed=0
    for device in pixel samsung; do
        if install_one "$device"; then
            installed=$((installed + 1))
        else
            echo "⚠️ Installation impossible sur $device." >&2
        fi
    done
    if [[ "$installed" -eq 0 ]]; then
        "$ADB_BIN" devices -l >&2
        exit 1
    fi
    exit 0
fi

install_one "$target"

