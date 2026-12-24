#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Usage:
  scripts/adb-wifi.sh pair <IP:PORT> <CODE>
  scripts/adb-wifi.sh connect <IP:PORT>
  scripts/adb-wifi.sh devices

Activez d'abord « Débogage sans fil » dans Options développeur sur le téléphone.
La première commande associe le téléphone (code à 6 chiffres affiché sur l'écran).
La deuxième se connecte au port de connexion sans fil.
EOF
}

command="${1:-}"
if [[ -z "$command" || "$command" == "-h" || "$command" == "--help" ]]; then
    usage
    exit 0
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

case "$command" in
    pair)
        if [[ $# -ne 3 ]]; then
            usage
            exit 1
        fi
        "$ADB_BIN" pair "$2" "$3"
        ;;
    connect)
        if [[ $# -ne 2 ]]; then
            usage
            exit 1
        fi
        "$ADB_BIN" connect "$2"
        "$ADB_BIN" devices -l
        ;;
    devices)
        "$ADB_BIN" devices -l
        ;;
    *)
        usage
        exit 1
        ;;
esac
