#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
    cat <<'EOF'
Usage: scripts/install-obtainium.sh <pixel|samsung|auto|SERIAL|IP:PORT> [--apk FICHIER]

Télécharge la dernière release officielle Obtainium (arm64-v8a), vérifie son
SHA-256 et l'installe sur le téléphone via ADB.
--apk permet d'utiliser un APK Obtainium déjà téléchargé.
EOF
}

target="${1:-auto}"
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

case "$target" in
    pixel)
        serial="${PIXEL_SERIAL:-56181FDCR008WN}"
        ;;
    samsung)
        serial="${SAMSUNG_SERIAL:-R5CWC2G2NCJ}"
        ;;
    auto)
        mapfile -t devices < <("$ADB_BIN" devices | awk 'NR>1 && $2=="device"{print $1}')
        if [[ ${#devices[@]} -ne 1 ]]; then
            echo "Il faut exactement un appareil connecté pour 'auto'." >&2
            "$ADB_BIN" devices -l
            exit 1
        fi
        serial="${devices[0]}"
        ;;
    *)
        serial="$target"
        ;;
esac

if [[ "$serial" == *:* ]]; then
    state="$("$ADB_BIN" -s "$serial" get-state 2>/dev/null || true)"
    if [[ "$state" != "device" ]]; then
        echo "Connexion sans fil à $serial…"
        "$ADB_BIN" connect "$serial" >/dev/null || true
    fi
fi

state="$("$ADB_BIN" -s "$serial" get-state 2>/dev/null || true)"
if [[ "$state" != "device" ]]; then
    echo "Appareil $serial indisponible (état: ${state:-absent})." >&2
    "$ADB_BIN" devices -l
    exit 1
fi

if [[ -z "$APK" ]]; then
    tmp_dir="$(mktemp -d)"
    trap 'rm -rf "$tmp_dir"' EXIT
    echo "Recherche de la dernière release Obtainium…"
    release_json="$tmp_dir/release.json"
    curl -fsSL -H 'User-Agent: EV-Data-updater' \
        https://api.github.com/repos/ImranR98/Obtainium/releases/latest \
        -o "$release_json"
    download_url="$(python3 - "$release_json" <<'PY'
import json, sys
data = json.load(open(sys.argv[1], encoding="utf-8"))
for asset in data.get("assets", []):
    if asset.get("name") == "app-arm64-v8a-release.apk":
        print(asset["browser_download_url"])
        break
PY
)"
    if [[ -z "$download_url" ]]; then
        echo "Asset arm64-v8a-release.apk introuvable dans la dernière release." >&2
        exit 1
    fi
    APK="$tmp_dir/obtainium.apk"
    curl -fsSL "$download_url" -o "$APK"
    curl -fsSL "${download_url}.sha256" -o "$APK.sha256"
    expected="$(awk '{print $1}' "$APK.sha256")"
    actual="$(sha256sum "$APK" | awk '{print $1}')"
    if [[ "$expected" != "$actual" ]]; then
        echo "SHA-256 Obtainium invalide." >&2
        exit 1
    fi
fi

if [[ ! -f "$APK" ]]; then
    echo "APK Obtainium introuvable : $APK" >&2
    exit 1
fi

echo "Installation d'Obtainium sur $serial…"
"$ADB_BIN" -s "$serial" install -r "$APK"
echo "Obtainium installé."
