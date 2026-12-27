#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# compiler-avant-envoi.sh <commit> — ce commit compile-t-il, tests compris (#755) ? Appelé par le
# pre-push. Un fichier de test resté en arrière (celui de la montre, qu'une correction du téléphone
# touchait) ne se voyait qu'en CI, une demi-heure plus tard, et tout repartait.
#
# Il compile, il ne teste pas : `pipeline.sh` (le verrou du poste, le démon commun) avec les TACHES
# ci-dessous, une par module et par jeu de tests — scripts/test_compiler_avant_envoi.py refuse un
# module qui n'y est pas. L'arbre compilé se note dans le dossier git commun : le renvoyer ne coûte rien.
# Rien à compiler : un commit déjà sur origin/main, ou un lot qui ne touche que SANS_CODE.
# INCONNU, donc refusé : un commit qui n'est pas HEAD, ou une copie qui porte autre chose que lui (le
# fichier oublié au `git add` compile ici, pas en CI).
#
# Passer outre, tracé : ENVOI_SANS_COMPILER="<raison>" git push …
set -uo pipefail
# Git nomme son dépôt à ses crochets : un outil du build qui appelle git lirait celui-ci.
unset $(git rev-parse --local-env-vars)
SHA=${1:?commit attendu}
TACHES=(:client-api:testClasses :partage:testClasses :partage-android:compileDebugUnitTestKotlin
        :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin
        :montre:compileDebugUnitTestKotlin :montre:compileDebugAndroidTestKotlin)
SANS_CODE='^(docs|\.github|\.githooks|\.claude|LICENSES)/|\.md$'

refuser() { printf '❌ envoi refusé : %s\n   Passer outre, tracé : ENVOI_SANS_COMPILER="<raison>" git push …\n' "$1" >&2; exit 1; }

COMMUN=$(git rev-parse --path-format=absolute --git-common-dir) && ARBRE=$(git rev-parse --verify -q "$SHA^{tree}") \
  || refuser "dépôt ou commit $SHA illisible (INCONNU)"
if [ -n "${ENVOI_SANS_COMPILER:-}" ]; then
  printf '%s %s %s\n' "$(date '+%F %T')" "$SHA" "$ENVOI_SANS_COMPILER" >> "$COMMUN/envois-sans-compiler.log"
  echo "⚠ envoi SANS compilation : $ENVOI_SANS_COMPILER" >&2
  exit 0
fi
[ ! -f "$COMMUN/arbres-compiles/$ARBRE" ] || exit 0
git merge-base --is-ancestor "$SHA" origin/main 2>/dev/null && exit 0
if BASE=$(git merge-base origin/main "$SHA" 2>/dev/null) && CHANGES=$(git -c core.quotePath=false diff --name-only "$BASE" "$SHA") \
  && ! grep -qvE "$SANS_CODE" <<< "$CHANGES"; then
  exit 0
fi
[ "$(git rev-parse HEAD)" = "$(git rev-parse "$SHA^{commit}")" ] || refuser "${SHA:0:9} n'est pas le commit de cette copie : l'envoyer depuis la sienne"
RESTE=$(git status --porcelain --untracked-files=all) || refuser "état de la copie illisible (INCONNU)"
[ -z "$RESTE" ] || refuser "la copie porte autre chose que ce commit, la CI ne le verra pas :
$RESTE"

echo "── compilation de toutes les cibles, tests compris, avant l'envoi (#755)" >&2
# Une tâche courte : elle passe devant les suites complètes qui attendent (verrou_poste.py, LIBELLES_COURTS).
VERROU_LIBELLE="compilation avant envoi (CoproFirst-Android)" bash scripts/pipeline.sh "${TACHES[@]}" >&2
case $? in
  0) ;;
  2) refuser "la compilation n'a pas pu se jouer (INCONNU, ci-dessus)" ;;
  *) refuser "une cible ne compile pas (ci-dessus)" ;;
esac
mkdir -p "$COMMUN/arbres-compiles" && : > "$COMMUN/arbres-compiles/$ARBRE"
find "$COMMUN/arbres-compiles" -type f -mtime +30 -delete
echo "✅ toutes les cibles compilent, tests compris" >&2
