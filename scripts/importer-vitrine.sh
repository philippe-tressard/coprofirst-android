#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# importer-vitrine.sh [--verifier] — le contenu de la vitrine (#10) dans chaque langue de
# l'interface (#475) : site/contenu.json et site/en/contenu.json de coprofirst-site, recopiés
# au même commit COMMIT (le site ne garantit leur forme commune qu'à commit égal), dans les
# ressources de l'app (« En savoir plus », la démo). Les textes sont ceux du site, jamais réécrits
# ici ; `ContenuVitrine.sources` nomme la copie de chaque langue. Une seule chose en est RETIRÉE,
# comme l'iOS : le lien vers une release du pied, qui daterait la copie (`copie_embarquee` de
# scripts/vitrine_servie.py, #622) ; aucune autre valeur ne change, une section par ligne (#725).
#   --verifier : n'écrit rien ; échoue si une copie diffère (la CI le rejoue).
# Le commit ne monte que par décision : on change COMMIT (un commit de la branche
# principale de coprofirst-site), on relance ce script, et PagesVitrineTest dit si chaque
# copie porte encore chaque id dont l'app dépend. Source illisible : INCONNU (sortie 2).
set -uo pipefail
cd "$(dirname "$0")/.."
DEPOT=philippe-tressard/coprofirst-site
# Le commit SERVI par coprofirst.fr le 28/12/2026 (pas la pointe de main du site, qui peut
# attendre son déploiement) : version affichée 4.63.1, la carte « Administrateur » (#762), identique, sans la mention de
# version, à https://coprofirst.fr/contenu.json et /en/contenu.json (#475, #600).
COMMIT=52d7711d064449ad38de521ab14b2782272692b3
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
  gh api "repos/$DEPOT/contents/$DISTANT?ref=$COMMIT" -q .content 2>/dev/null | base64 -d > "$TMP/brut" \
    && python3 -I scripts/vitrine_servie.py --copie < "$TMP/brut" > "$TMP/f" && [ -s "$TMP/f" ] \
    || { echo "❓ INCONNU : $DISTANT illisible sur coprofirst-site@$COMMIT" >&2; exit 2; }
  if [ "${1:-}" = "--verifier" ]; then
    cmp -s "$TMP/f" "$LOCAL" || { echo "❌ $LOCAL diffère de coprofirst-site@$COMMIT:$DISTANT — bash scripts/importer-vitrine.sh" >&2; ecart=1; }
  else
    mkdir -p "$(dirname "$LOCAL")" && cp "$TMP/f" "$LOCAL"
  fi
done
[ "$ecart" = 0 ] || exit 1
echo "✅ contenu de la vitrine identique à coprofirst-site@${COMMIT:0:7} (${#COPIES[@]} langues)"
