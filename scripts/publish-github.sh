#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
    cat <<'EOF'
Usage: scripts/publish-github.sh <owner/repo> <--public|--private> [--tag TAG]

Prérequis :
  - gh auth login effectué (GitHub CLI) ;
  - un APK généré via scripts/release.sh dans dist/.

Crée le dépôt distant si nécessaire (avec push du code), puis crée ou met à
jour la GitHub Release avec l'APK et ses empreintes SHA-256.
EOF
}

if [[ $# -lt 2 ]]; then
    usage
    exit 1
fi

repo="$1"
shift
visibility=""
tag=""
while [[ $# -gt 0 ]]; do
    case "$1" in
        --public)
            visibility="--public"
            shift
            ;;
        --private)
            visibility="--private"
            shift
            ;;
        --tag)
            tag="${2:-}"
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

if [[ "$repo" != */* ]]; then
    echo "Format attendu : owner/repo" >&2
    exit 1
fi
if [[ -z "$visibility" ]]; then
    echo "Précisez --public ou --private." >&2
    exit 1
fi

GH_BIN="${GH:-}"
if [[ -z "$GH_BIN" ]]; then
    if command -v gh >/dev/null 2>&1; then
        GH_BIN="gh"
    elif [[ -x "$HOME/.local/bin/gh" ]]; then
        GH_BIN="$HOME/.local/bin/gh"
    else
        echo "GitHub CLI (gh) introuvable." >&2
        exit 1
    fi
fi

if ! "$GH_BIN" auth status >/dev/null 2>&1; then
    echo "Non connecté à GitHub. Lancez : gh auth login" >&2
    exit 1
fi

if [[ ! -f "$ROOT_DIR/dist/latest.json" ]]; then
    echo "dist/latest.json introuvable. Lancez d'abord ./scripts/release.sh." >&2
    exit 1
fi

version_name="$(python3 - "$ROOT_DIR/dist/latest.json" <<'PY'
import json, sys
print(json.load(open(sys.argv[1], encoding="utf-8"))["versionName"])
PY
)"
version_code="$(python3 - "$ROOT_DIR/dist/latest.json" <<'PY'
import json, sys
print(json.load(open(sys.argv[1], encoding="utf-8"))["versionCode"])
PY
)"
if [[ -z "$tag" ]]; then
    tag="v${version_name}"
fi

apk="$ROOT_DIR/dist/ev-data-${version_name}-${version_code}.apk"
checksum="${apk}.sha256"
if [[ ! -f "$apk" || ! -f "$checksum" ]]; then
    echo "Artefacts release introuvables : $apk" >&2
    exit 1
fi

if ! "$GH_BIN" repo view "$repo" >/dev/null 2>&1; then
    echo "Création du dépôt GitHub $repo ($visibility) et push du code…"
    "$GH_BIN" repo create "$repo" "$visibility" --source "$ROOT_DIR" --remote origin --push \
        --description "EV Data - compagnon Renault 5 E-Tech"
else
    echo "Dépôt $repo trouvé ; push du code…"
    if git remote get-url origin >/dev/null 2>&1; then
        git push origin HEAD
    else
        git remote add origin "https://github.com/${repo}.git"
        git push -u origin HEAD
    fi
    "$GH_BIN" repo set-default "$repo" >/dev/null 2>&1 || true
fi

release_notes="⚠️ PROJET EN PHASE DE DÉVELOPPEMENT / DEBUG — NON MATURE.

Cette version ne doit pas être installée pour le moment. Elle est destinée uniquement aux tests et au développement.

- EV Data ${version_name} (versionCode ${version_code})."
release_title="EV Data ${version_name} (pré-release — NON MATURE)"
if "$GH_BIN" release view "$tag" --repo "$repo" >/dev/null 2>&1; then
    echo "Release $tag déjà existante : mise à jour des assets…"
    "$GH_BIN" release upload "$tag" "$apk" "$checksum" --repo "$repo" --clobber
    "$GH_BIN" release edit "$tag" --repo "$repo" \
        --prerelease \
        --title "$release_title" \
        --notes "$release_notes"
else
    "$GH_BIN" release create "$tag" "$apk" "$checksum" \
        --repo "$repo" \
        --prerelease \
        --title "$release_title" \
        --notes "$release_notes"
fi

echo "Release publiée : https://github.com/${repo}/releases/tag/${tag}"
echo "URL Obtainium  : https://github.com/${repo}"
