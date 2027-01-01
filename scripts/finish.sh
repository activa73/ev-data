#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
    cat <<'EOF'
Usage: scripts/finish.sh <none|patch|minor|major|X.Y.Z> "<message>" [options]

Enchaîne la fin de tâche :
  1. bump éventuel de version (patch/minor/major/X.Y.Z, ou none) ;
  2. tests unitaires + build release signé en une seule passe ;
  3. mise à jour de dist/ en cas de bump ;
  4. installation sur le téléphone (sauf --no-install) ;
  5. commit avec le message fourni puis push (sauf --no-push) ;
  6. publication de la pré-release GitHub si --publish.

Options :
  --phone TARGET   all|pixel|samsung|auto|SERIAL|IP:PORT (défaut : all, Pixel puis Samsung)
  --publish        publie/mets à jour la pré-release GitHub après le push
  --no-install     n'installe pas sur le téléphone
  --no-push        ne pousse pas vers origin
  --strict         échoue si l'installation sur le téléphone échoue
  -h, --help       affiche cette aide

Exemples :
  scripts/finish.sh none "Corrige le libellé"
  scripts/finish.sh patch "Mise à jour de la notice"
  scripts/finish.sh minor "Ajoute l'export GPX" --publish
  scripts/finish.sh none "Installe seulement" --no-push --phone auto
EOF
}

if [[ -z "${JAVA_HOME:-}" && -x "$HOME/.local/jdk-17/bin/java" ]]; then
    export JAVA_HOME="$HOME/.local/jdk-17"
    export PATH="$JAVA_HOME/bin:$PATH"
fi

mode=""
message=""
phone="all"
publish=0
no_install=0
no_push=0
strict=0

positionals=()
while [[ $# -gt 0 ]]; do
    case "$1" in
        --phone)
            phone="${2:-}"
            [[ -n "$phone" ]] || { echo "Option --phone : cible manquante." >&2; exit 1; }
            shift 2
            ;;
        --publish)
            publish=1
            shift
            ;;
        --no-install)
            no_install=1
            shift
            ;;
        --no-push)
            no_push=1
            shift
            ;;
        --strict)
            strict=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        --*)
            echo "Option inconnue : $1" >&2
            usage
            exit 1
            ;;
        *)
            positionals+=("$1")
            shift
            ;;
    esac
done

usage_error() {
    echo "Erreur : $*" >&2
    usage
    exit 1
}

[[ ${#positionals[@]} -ge 2 ]] || usage_error "mode et message requis."
mode="${positionals[0]}"
message="${positionals[1]}"
[[ -n "$message" ]] || usage_error "message de commit vide."
[[ ${#positionals[@]} -eq 2 ]] || usage_error "trop d'arguments positionnels."

case "$mode" in
    none|patch|minor|major) ;;
    *)
        if [[ ! "$mode" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
            usage_error "mode invalide : $mode (attendu none, patch, minor, major ou X.Y.Z)."
        fi
        ;;
esac

if [[ "$mode" == "none" && "$publish" -eq 1 ]]; then
    usage_error "--publish nécessite un bump de version (patch, minor, major ou X.Y.Z)."
fi

branch="$(git rev-parse --abbrev-ref HEAD)"
[[ "$branch" != "HEAD" ]] || usage_error "HEAD détaché : impossible de committer/pousser."

if [[ "$mode" == "none" ]]; then
    echo "▶ Tests + build release (sans bump)…"
    build_log="$(mktemp)"
    if ! ./gradlew testDebugUnitTest assembleRelease >"$build_log" 2>&1; then
        echo "Échec des tests ou du build :" >&2
        cat "$build_log" >&2
        rm -f "$build_log"
        exit 1
    fi
    rm -f "$build_log"
    echo "Tests + build release OK."
    apk="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
    [[ -f "$apk" ]] || { echo "APK release introuvable : $apk" >&2; exit 1; }
else
    echo "▶ Release $mode (tests + build + dist/)…"
    RELEASE_QUIET=1 scripts/release.sh "$mode"
    version_name="$(grep -E '^VERSION_NAME=' version.properties | cut -d= -f2- | tr -d '[:space:]')"
    version_code="$(grep -E '^VERSION_CODE=' version.properties | cut -d= -f2 | tr -d '[:space:]')"
    apk="$ROOT_DIR/dist/ev-data-${version_name}-${version_code}.apk"
    [[ -f "$apk" ]] || { echo "APK distribué introuvable : $apk" >&2; exit 1; }
fi

if [[ "$no_install" -eq 0 ]]; then
    echo "▶ Installation sur le téléphone ($phone)…"
    if ! scripts/update-phone.sh "$phone" --apk "$apk"; then
        if [[ "$strict" -eq 1 ]]; then
            echo "Erreur : installation impossible (--strict)." >&2
            exit 1
        fi
        echo "⚠️ Installation ignorée (téléphone indisponible) ; poursuite du commit."
    fi
else
    echo "▶ Installation ignorée (--no-install)."
fi

if [[ -z "$(git status --porcelain)" ]]; then
    echo "Rien à committer : working tree propre." >&2
    exit 1
fi

echo "▶ Commit : $message"
git add -A
git commit -m "$message"

if [[ "$no_push" -eq 0 ]]; then
    echo "▶ Push de la branche $branch…"
    git push origin "$branch"
else
    echo "▶ Push ignoré (--no-push)."
fi

if [[ "$publish" -eq 1 ]]; then
    echo "▶ Publication de la pré-release GitHub…"
    scripts/publish-github.sh
fi

echo "✅ Fin de tâche terminée."
