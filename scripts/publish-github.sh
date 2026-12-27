#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
    cat <<'EOF'
Usage: scripts/publish-github.sh [options] [owner/repo]

Publie la version préparée par scripts/release.sh :
  - vérifie version.properties, dist/latest.json, l'APK et son SHA-256 ;
  - crée et pousse le tag v<versionName> sur le commit courant ;
  - crée ou met à jour la pré-release GitHub avec l'APK + SHA-256 ;
  - supprime les anciennes releases et tags pour ne garder que la dernière.

Prérequis :
  - gh auth login effectué (GitHub CLI) ;
  - version.properties et le code commités ;
  - APK généré via scripts/release.sh dans dist/.

Options :
  --repo owner/repo   dépôt cible (par défaut : remote origin)
  --public|--private  visibilité si le dépôt doit être créé
  --tag TAG           tag explicite (défaut : v<versionName>)
  --notes-file FILE   notes de release personnalisées
  --keep-old          conserver les anciennes releases et tags
  --dry-run           vérifier et afficher sans publier
  -h, --help
EOF
}

fail() {
    echo "Erreur : $*" >&2
    exit 1
}

repo=""
visibility=""
tag=""
notes_file=""
keep_old=0
dry_run=0

while [[ $# -gt 0 ]]; do
    case "$1" in
        --repo)
            repo="${2:-}"
            shift 2
            ;;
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
        --notes-file)
            notes_file="${2:-}"
            shift 2
            ;;
        --keep-old)
            keep_old=1
            shift
            ;;
        --dry-run)
            dry_run=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        -*)
            echo "Option inconnue : $1" >&2
            usage
            exit 1
            ;;
        *)
            if [[ -n "$repo" ]]; then
                fail "Argument inattendu : $1"
            fi
            repo="$1"
            shift
            ;;
    esac
done

GH_BIN="${GH:-}"
if [[ -z "$GH_BIN" ]]; then
    if command -v gh >/dev/null 2>&1; then
        GH_BIN="gh"
    elif [[ -x "$HOME/.local/bin/gh" ]]; then
        GH_BIN="$HOME/.local/bin/gh"
    else
        fail "GitHub CLI (gh) introuvable."
    fi
fi

if [[ "$dry_run" -eq 0 ]] && ! "$GH_BIN" auth status >/dev/null 2>&1; then
    fail "Non connecté à GitHub. Lancez : gh auth login"
fi

VERSION_FILE="$ROOT_DIR/version.properties"
LATEST_JSON="$ROOT_DIR/dist/latest.json"
[[ -f "$VERSION_FILE" ]] || fail "Fichier introuvable : $VERSION_FILE"
[[ -f "$LATEST_JSON" ]] || fail "dist/latest.json introuvable. Lancez d'abord ./scripts/release.sh."

version_name="$(grep -E '^VERSION_NAME=' "$VERSION_FILE" | cut -d= -f2- | tr -d '[:space:]')"
version_code="$(grep -E '^VERSION_CODE=' "$VERSION_FILE" | cut -d= -f2 | tr -d '[:space:]')"
[[ -n "$version_name" ]] || fail "VERSION_NAME absent de version.properties."
[[ "$version_code" =~ ^[0-9]+$ ]] || fail "VERSION_CODE invalide dans version.properties."

mapfile -t latest_fields < <(python3 - "$LATEST_JSON" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as handle:
    data = json.load(handle)
for key in ("applicationId", "versionCode", "versionName", "apk", "sha256"):
    print(data.get(key, ""))
PY
)
latest_app_id="${latest_fields[0]:-}"
latest_code="${latest_fields[1]:-}"
latest_name="${latest_fields[2]:-}"
latest_apk_name="${latest_fields[3]:-}"
latest_sha="${latest_fields[4]:-}"

[[ "$latest_app_id" == "com.activa73.evdata" ]] || \
    fail "applicationId inattendu dans dist/latest.json : $latest_app_id"
[[ "$latest_name" == "$version_name" ]] || \
    fail "dist/latest.json versionName=$latest_name != version.properties $version_name. Relancez scripts/release.sh."
[[ "$latest_code" == "$version_code" ]] || \
    fail "dist/latest.json versionCode=$latest_code != version.properties $version_code. Relancez scripts/release.sh."
[[ -n "$latest_sha" ]] || fail "SHA-256 absent de dist/latest.json."

apk="$ROOT_DIR/dist/ev-data-${version_name}-${version_code}.apk"
checksum="${apk}.sha256"
[[ -f "$apk" ]] || fail "APK introuvable : $apk"
[[ -f "$checksum" ]] || fail "Empreinte introuvable : $checksum"

actual_sha="$(sha256sum "$apk" | awk '{print $1}')"
[[ "$actual_sha" == "$latest_sha" ]] || \
    fail "SHA-256 de l'APK != dist/latest.json. Relancez scripts/release.sh."
checksum_sha="$(awk 'NR==1 {print $1}' "$checksum")"
[[ "$checksum_sha" == "$actual_sha" ]] || \
    fail "Contenu de $(basename "$checksum") incohérent avec l'APK."
latest_apk="$ROOT_DIR/dist/${latest_apk_name:-ev-data-latest.apk}"
if [[ -f "$latest_apk" ]]; then
    latest_actual_sha="$(sha256sum "$latest_apk" | awk '{print $1}')"
    [[ "$latest_actual_sha" == "$actual_sha" ]] || \
        fail "dist/$(basename "$latest_apk") ne correspond pas à l'APK versionné."
fi

if ! git diff --quiet -- "$VERSION_FILE" || ! git diff --cached --quiet -- "$VERSION_FILE"; then
    fail "version.properties contient des modifications non commitées. Committez-les avant de publier."
fi

branch="$(git rev-parse --abbrev-ref HEAD)"
[[ "$branch" != "HEAD" ]] || fail "HEAD détaché : impossible de déterminer la branche à pousser."
head_sha="$(git rev-parse HEAD)"
if [[ -z "$tag" ]]; then
    tag="v${version_name}"
fi
if [[ ! "$tag" =~ ^v?[0-9] ]]; then
    fail "Tag invalide : $tag"
fi

local_tag_sha="$(git rev-parse -q --verify "refs/tags/${tag}" 2>/dev/null || true)"
remote_tag_sha="$(git ls-remote --tags origin "refs/tags/${tag}" 2>/dev/null | awk '{print $1}' | head -1 || true)"
if [[ -n "$local_tag_sha" && "$local_tag_sha" != "$head_sha" ]]; then
    fail "Le tag local $tag pointe sur $local_tag_sha au lieu de HEAD ($head_sha)."
fi
if [[ -n "$remote_tag_sha" && "$remote_tag_sha" != "$head_sha" ]]; then
    fail "Le tag distant $tag pointe sur $remote_tag_sha au lieu de HEAD ($head_sha)."
fi

if [[ -z "$repo" ]]; then
    origin_url="$(git remote get-url origin 2>/dev/null || true)"
    if [[ "$origin_url" =~ github\.com[:/]([^/]+/[^/]+)$ ]]; then
        repo="${BASH_REMATCH[1]%.git}"
    fi
fi
if [[ -z "$repo" ]]; then
    repo="$("$GH_BIN" repo view --json nameWithOwner --jq .nameWithOwner 2>/dev/null || true)"
fi
[[ "$repo" == */* ]] || fail "Dépôt GitHub introuvable. Utilisez --repo owner/repo."

origin_url="$(git remote get-url origin 2>/dev/null || true)"
if [[ -n "$origin_url" && "$origin_url" =~ github\.com[:/]([^/]+/[^/]+)$ ]]; then
    origin_repo="${BASH_REMATCH[1]%.git}"
    if [[ "$origin_repo" != "$repo" ]]; then
        fail "Le remote origin pointe vers $origin_repo, pas vers $repo."
    fi
fi

if [[ -n "$notes_file" ]]; then
    [[ -f "$notes_file" ]] || fail "Fichier de notes introuvable : $notes_file"
    release_notes="$(cat "$notes_file")"
else
    release_notes="⚠️ PROJET EN PHASE DE DÉVELOPPEMENT / DEBUG — NON MATURE.

Cette version ne doit pas être installée pour le moment. Elle est destinée uniquement aux tests et au développement.

- EV Data ${version_name} (versionCode ${version_code})."
fi
release_title="EV Data ${version_name} (pré-release — NON MATURE)"

repo_exists=1
if [[ "$dry_run" -eq 0 ]]; then
    if ! "$GH_BIN" repo view "$repo" >/dev/null 2>&1; then
        repo_exists=0
    fi
elif ! "$GH_BIN" repo view "$repo" >/dev/null 2>&1; then
    repo_exists=0
fi

if [[ "$repo_exists" -eq 0 && -z "$visibility" ]]; then
    fail "Dépôt $repo introuvable (précisez --public ou --private pour le créer)."
fi

if [[ "$dry_run" -eq 1 ]]; then
    echo "[dry-run] Version validée : $version_name (versionCode $version_code)"
    echo "[dry-run] APK : $apk"
    echo "[dry-run] SHA-256 : $actual_sha"
    echo "[dry-run] Dépôt : $repo (branche $branch, HEAD $head_sha, tag $tag)"
    if [[ "$repo_exists" -eq 0 ]]; then
        echo "[dry-run] Création du dépôt $repo ($visibility) et push initial"
    else
        echo "[dry-run] git push origin $branch"
    fi
    echo "[dry-run] Création/push du tag $tag"
    echo "[dry-run] Pré-release « $release_title » avec $(basename "$apk") + $(basename "$checksum")"
    if [[ "$keep_old" -eq 0 ]]; then
        echo "[dry-run] Suppression des anciennes releases et tags versionnés"
    else
        echo "[dry-run] Anciennes releases conservées (--keep-old)"
    fi
    exit 0
fi

if [[ "$repo_exists" -eq 0 ]]; then
    echo "Création du dépôt GitHub $repo ($visibility) et push du code…"
    "$GH_BIN" repo create "$repo" "$visibility" --source "$ROOT_DIR" --remote origin --push \
        --description "EV Data - compagnon Renault 5 E-Tech"
else
    echo "Push de la branche $branch vers $repo…"
    if git remote get-url origin >/dev/null 2>&1; then
        git push origin "$branch"
    else
        git remote add origin "https://github.com/${repo}.git"
        git push -u origin "$branch"
    fi
    "$GH_BIN" repo set-default "$repo" >/dev/null 2>&1 || true
fi

if [[ -z "$local_tag_sha" ]]; then
    git tag "$tag" "$head_sha"
fi
git push origin "$tag"

if "$GH_BIN" release view "$tag" --repo "$repo" >/dev/null 2>&1; then
    echo "Release $tag déjà existante : mise à jour des assets…"
    "$GH_BIN" release upload "$tag" "$apk" "$checksum" --repo "$repo" --clobber
    "$GH_BIN" release edit "$tag" --repo "$repo" \
        --prerelease \
        --title "$release_title" \
        --notes "$release_notes"
else
    echo "Création de la pré-release $tag…"
    "$GH_BIN" release create "$tag" "$apk" "$checksum" \
        --repo "$repo" \
        --prerelease \
        --title "$release_title" \
        --notes "$release_notes" \
        --verify-tag
fi

asset_names="$("$GH_BIN" release view "$tag" --repo "$repo" --json assets 2>/dev/null || true)"
if [[ "$asset_names" != *"$(basename "$apk")"* || "$asset_names" != *"$(basename "$checksum")"* ]]; then
    fail "Les assets attendus ne sont pas présents sur la release $tag."
fi

if [[ "$keep_old" -eq 0 ]]; then
    mapfile -t old_releases < <(
        "$GH_BIN" release list --repo "$repo" --limit 200 --json tagName \
            --jq '.[].tagName' | grep -vxF "$tag" || true
    )
    for old_tag in "${old_releases[@]}"; do
        [[ -n "$old_tag" ]] || continue
        echo "Suppression de l'ancienne release $old_tag…"
        "$GH_BIN" release delete "$old_tag" --repo "$repo" --yes --cleanup-tag
    done

    mapfile -t remote_tags < <(
        git ls-remote --tags --refs origin 2>/dev/null \
            | awk '{print $2}' \
            | sed 's#^refs/tags/##' \
            | grep -E '^v[0-9]' \
            | grep -vxF "$tag" || true
    )
    for old_tag in "${remote_tags[@]}"; do
        [[ -n "$old_tag" ]] || continue
        echo "Suppression du tag distant $old_tag…"
        git push origin --delete "$old_tag"
    done

    while IFS= read -r old_tag; do
        [[ -n "$old_tag" ]] || continue
        git tag -d "$old_tag" >/dev/null
    done < <(git tag -l 'v[0-9]*' | grep -vxF "$tag" || true)
fi

local_tag_sha="$(git rev-parse -q --verify "refs/tags/${tag}" 2>/dev/null || true)"
if [[ -z "$local_tag_sha" ]]; then
    git fetch --tags origin >/dev/null 2>&1 || true
fi

echo "Release publiée : https://github.com/${repo}/releases/tag/${tag}"
echo "URL Obtainium  : https://github.com/${repo}"
