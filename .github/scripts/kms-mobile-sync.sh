#!/usr/bin/env bash
# KMS (téléphone) : robot de mise à jour NewPipe.
# À lancer dans une copie de la branche « mobile ». Il regarde la dernière version publiée de NewPipe ;
# si elle est plus récente que celle de KMS (outils/newpipe_base.txt), il refait les changements KMS
# par-dessus la nouvelle version de NewPipe et prépare un commit sur la branche « mobile ».
# Variables : NEWPIPE_CIBLE=vX.Y.Z (forcer une version), SANS_ATTENTE=true (prendre la version tout de suite), ATTENTE_JOURS (défaut 4).
# Écrit dans $GITHUB_OUTPUT : changed=true|false, commit=<id>, version=<vX.Y.Z>.
set -euo pipefail

NP=https://github.com/TeamNewPipe/NewPipe.git
OUT=${GITHUB_OUTPUT:-/dev/stdout}
ATTENTE_JOURS=${ATTENTE_JOURS:-4}

BASE=$(tr -d ' \r\n' < outils/newpipe_base.txt)
LATEST=${NEWPIPE_CIBLE:-$(git ls-remote --tags --refs "$NP" | sed 's#.*refs/tags/##' | grep -E '^v[0-9]+(\.[0-9]+)+$' | sort -V | tail -n 1)}
echo "NewPipe dans KMS : $BASE — dernière version de NewPipe : $LATEST"

if [ -z "$LATEST" ] || [ "$LATEST" = "$BASE" ] || \
   [ "$(printf '%s\n%s\n' "$BASE" "$LATEST" | sort -V | tail -n 1)" != "$LATEST" ]; then
  echo "Rien de nouveau."
  echo "changed=false" >> "$OUT"
  exit 0
fi

git fetch -q --no-tags --depth=1 "$NP" "refs/tags/$BASE:refs/np/base" "refs/tags/$LATEST:refs/np/new"

if [ "${SANS_ATTENTE:-false}" != "true" ]; then
  AGE=$(( ( $(date +%s) - $(git log -1 --format=%ct refs/np/new) ) / 86400 ))
  if [ "$AGE" -lt "$ATTENTE_JOURS" ]; then
    echo "NewPipe $LATEST est trop récent ($AGE jour(s)) : attente de sécurité de $ATTENTE_JOURS jours."
    echo "changed=false" >> "$OUT"
    exit 0
  fi
fi

KMS_HEAD=$(git rev-parse HEAD)
PATCH=$(mktemp)
# tous les changements KMS par rapport à NewPipe (sauf les robots, recopiés tels quels plus bas)
git diff --binary refs/np/base "$KMS_HEAD" -- . ':(exclude).github' > "$PATCH"

git checkout -q --detach refs/np/new
if ! git apply --3way --index "$PATCH"; then
  echo "::error::Les changements KMS ne s'appliquent pas tout seuls sur NewPipe $LATEST : intervention nécessaire."
  git status --short | grep -E '^(UU|AA|DU|UD) ' || true
  exit 1
fi

# les robots restent exactement ceux de KMS (GitHub refuse qu'un robot modifie les robots)
git rm -r -q --cached .github 2>/dev/null || true
rm -rf .github
git checkout "$KMS_HEAD" -- .github

echo "$LATEST" > outils/newpipe_base.txt
git add outils/newpipe_base.txt

TREE=$(git write-tree)
COMMIT=$(git commit-tree "$TREE" -p "$KMS_HEAD" -m "KMS : passage à NewPipe ${LATEST#v} (corrections de NewPipe)")
echo "Nouveau commit prêt : $COMMIT"
{
  echo "changed=true"
  echo "commit=$COMMIT"
  echo "version=$LATEST"
} >> "$OUT"
