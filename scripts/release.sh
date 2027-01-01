#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
    cat <<'EOF'
Usage: scripts/release.sh [patch|minor|major|versionName]

Incrémente VERSION_CODE et VERSION_NAME (patch par défaut, ou version explicite),
lance les tests unitaires, construit l'APK release signé, puis copie les
artefacts dans dist/.

Exemples :
  scripts/release.sh            # bump patch (0.1.0 -> 0.1.1)
  scripts/release.sh patch      # bump patch
  scripts/release.sh minor      # bump minor (0.1.0 -> 0.2.0)
  scripts/release.sh major      # bump major (0.1.0 -> 1.0.0)
  scripts/release.sh 0.2.0      # version explicite
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
fi

if [[ -z "${JAVA_HOME:-}" && -x "$HOME/.local/jdk-17/bin/java" ]]; then
    export JAVA_HOME="$HOME/.local/jdk-17"
    export PATH="$JAVA_HOME/bin:$PATH"
fi

VERSION_FILE="$ROOT_DIR/version.properties"
if [[ ! -f "$VERSION_FILE" ]]; then
    echo "Fichier introuvable : $VERSION_FILE" >&2
    exit 1
fi

current_code="$(grep -E '^VERSION_CODE=' "$VERSION_FILE" | cut -d= -f2 | tr -d '[:space:]')"
current_name="$(grep -E '^VERSION_NAME=' "$VERSION_FILE" | cut -d= -f2- | tr -d '[:space:]')"
if [[ ! "$current_code" =~ ^[0-9]+$ ]]; then
    echo "VERSION_CODE invalide dans version.properties" >&2
    exit 1
fi

next_code=$((current_code + 1))
bump="${1:-patch}"
case "$bump" in
    patch)
        if [[ "$current_name" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
            next_name="${BASH_REMATCH[1]}.${BASH_REMATCH[2]}.$((BASH_REMATCH[3] + 1))"
        else
            echo "VERSION_NAME non semver : $current_name" >&2
            exit 1
        fi
        ;;
    minor)
        if [[ "$current_name" =~ ^([0-9]+)\.([0-9]+)\.[0-9]+$ ]]; then
            next_name="${BASH_REMATCH[1]}.$((BASH_REMATCH[2] + 1)).0"
        else
            echo "VERSION_NAME non semver : $current_name" >&2
            exit 1
        fi
        ;;
    major)
        if [[ "$current_name" =~ ^([0-9]+)\.[0-9]+\.[0-9]+$ ]]; then
            next_name="$((BASH_REMATCH[1] + 1)).0.0"
        else
            echo "VERSION_NAME non semver : $current_name" >&2
            exit 1
        fi
        ;;
    *)
        next_name="$bump"
        ;;
esac

backup="$(mktemp)"
cp "$VERSION_FILE" "$backup"
restore_version() {
    cp "$backup" "$VERSION_FILE"
    rm -f "$backup"
}
trap 'restore_version; exit 1' ERR INT TERM

printf 'VERSION_CODE=%s\nVERSION_NAME=%s\n' "$next_code" "$next_name" > "$VERSION_FILE"

echo "Construction EV Data $next_name (versionCode $next_code)…"
if [[ "${RELEASE_QUIET:-0}" == "1" ]]; then
    build_log="$(mktemp)"
    if ! ./gradlew testDebugUnitTest assembleRelease >"$build_log" 2>&1; then
        echo "Échec des tests ou du build :" >&2
        cat "$build_log" >&2
        rm -f "$build_log"
        exit 1
    fi
    rm -f "$build_log"
    echo "Tests + build release OK."
else
    ./gradlew testDebugUnitTest assembleRelease
fi

APK_SRC="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$APK_SRC" ]]; then
    echo "APK release introuvable : $APK_SRC" >&2
    exit 1
fi

rm -f "$backup"
trap - ERR INT TERM

DIST_DIR="$ROOT_DIR/dist"
mkdir -p "$DIST_DIR"
VERSIONED_APK="$DIST_DIR/ev-data-${next_name}-${next_code}.apk"
LATEST_APK="$DIST_DIR/ev-data-latest.apk"
cp "$APK_SRC" "$VERSIONED_APK"
cp "$APK_SRC" "$LATEST_APK"

sha="$(sha256sum "$VERSIONED_APK" | awk '{print $1}')"
printf '%s  %s\n' "$sha" "$(basename "$VERSIONED_APK")" > "$VERSIONED_APK.sha256"
printf '%s  %s\n' "$sha" "$(basename "$LATEST_APK")" > "$DIST_DIR/ev-data-latest.apk.sha256"
cat > "$DIST_DIR/latest.json" <<EOF
{
  "applicationId": "com.activa73.evdata",
  "versionCode": $next_code,
  "versionName": "$next_name",
  "apk": "ev-data-latest.apk",
  "sha256": "$sha"
}
EOF

removed_old=0
shopt -s nullglob
for old in "$DIST_DIR"/ev-data-*.apk "$DIST_DIR"/ev-data-*.apk.sha256; do
    old_name="$(basename "$old")"
    case "$old_name" in
        ev-data-latest.apk|ev-data-latest.apk.sha256|"$(basename "$VERSIONED_APK")"|"$(basename "$VERSIONED_APK.sha256")")
            continue
            ;;
    esac
    rm -f "$old"
    removed_old=$((removed_old + 1))
done
shopt -u nullglob
if [[ "$removed_old" -gt 0 ]]; then
    echo "Anciens APK nettoyés dans dist/ : $removed_old fichier(s)."
fi

if [[ -f "$ROOT_DIR/keystore.properties" ]]; then
    echo "Signature : keystore dédiée (keystore.properties)."
else
    echo "Signature : clé debug locale (compatible avec les téléphones déjà installés)."
fi
echo "APK prêt : $VERSIONED_APK"
echo "SHA-256  : $sha"
