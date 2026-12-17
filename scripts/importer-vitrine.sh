#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# importer-vitrine.sh [--verifier] — le contenu de la vitrine (#10) dans chaque langue de
# l'interface (#475) : site/contenu.json et site/en/contenu.json de coprofirst-site, recopiés
# À L'OCTET au même commit COMMIT (le site ne garantit leur forme commune qu'à commit égal),
# dans les ressources de l'app (« En savoir plus », la démo). Les textes sont ceux du site,
# jamais réécrits ici ; `ContenuVitrine.sources` nomme la copie de chaque langue.
#   --verifier : n'écrit rien ; échoue si une copie diffère (la CI le rejoue).
# Le commit ne monte que par décision : on change COMMIT (un commit de la branche
# principale de coprofirst-site), on relance ce script, et PagesVitrineTest dit si chaque
# copie porte encore chaque id dont l'app dépend. Source illisible : INCONNU (sortie 2).
set -uo pipefail
cd "$(dirname "$0")/.."
DEPOT=philippe-tressard/coprofirst-site
# Le contenu servi le 17/12/2026 en français et en anglais : « Dossier » au lieu d'« Affaire »
# (coprofirst-site#285, #287 ; #596), identique à l'octet à https://coprofirst.fr/contenu.json et
# /en/contenu.json (#475).
COMMIT=2aa254e4f3dccb7fe6b2e83a8fef76a57a0c474a
# distant:local, une paire par langue.
COPIES=(
  "site/contenu.json:app/src/main/assets/vitrine/contenu.json"
  "site/en/contenu.json:app/src/main/assets/vitrine/en/contenu.json"
)
TMP=$(mktemp -d) || exit 2
trap 'rm -rf "${TMP:?}"' EXIT
ecart=0
for copie in "${COPIES[@]}"; do
  DISTANT=${copie%%:*}
  LOCAL=${copie#*:}
  gh api "repos/$DEPOT/contents/$DISTANT?ref=$COMMIT" -q .content 2>/dev/null | base64 -d > "$TMP/f" && [ -s "$TMP/f" ] \
    || { echo "❓ INCONNU : $DISTANT illisible sur coprofirst-site@$COMMIT" >&2; exit 2; }
  if [ "${1:-}" = "--verifier" ]; then
    cmp -s "$TMP/f" "$LOCAL" || { echo "❌ $LOCAL diffère de coprofirst-site@$COMMIT:$DISTANT — bash scripts/importer-vitrine.sh" >&2; ecart=1; }
  else
    mkdir -p "$(dirname "$LOCAL")" && cp "$TMP/f" "$LOCAL"
  fi
done
[ "$ecart" = 0 ] || exit 1
echo "✅ contenu de la vitrine identique à coprofirst-site@${COMMIT:0:7} (${#COPIES[@]} langues)"
