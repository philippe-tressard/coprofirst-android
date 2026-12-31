#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# importer-contrat.sh — recopie depuis la release de coprofirst au PLANCHER
# (contrat/plancher.env) les pièces jointes dont l'app se génère (la liste : `PIECES`,
# plus bas — le client d'API, la charte et les tables du site, les constantes de l'API, les
# tracés des icônes) et leurs textes de licence (`LICENCES`), et en écrit la provenance.
#   --verifier : n'écrit rien ; échoue si le contrat versionné diffère de la release
#                (la CI le rejoue : rien de généré ne se retouche à la main).
# Une release illisible rend INCONNU (sortie 2), jamais OK.
set -uo pipefail
cd "$(dirname "$0")/.."
DEPOT=philippe-tressard/coprofirst
source contrat/plancher.env 2>/dev/null
[[ "${PLANCHER:-}" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] \
  || { echo "❓ INCONNU : plancher illisible (contrat/plancher.env)" >&2; exit 2; }

TMP=$(mktemp -d) || exit 2
trap 'rm -rf "${TMP:?}"' EXIT
# Les pièces jointes recopiées à l'octet : la seule liste. icones-svg.json (depuis v3.106.0,
# coprofirst#2792) : les tracés Lucide du site, sous leurs licences (#183). glossaire.json
# (depuis v3.135.0, coprofirst#3296) : le vocabulaire de copropriété en français et en
# anglais, que l'app emploie sans le retraduire (#470). Une pièce d'ETIQUETTES se recopie de
# son étiquette quand elle est posée (plus bas).
PIECES=(openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json)
# Les textes des licences des tracés, joints à la même release : recopiés dans LICENSES/.
LICENCES=(ISC MIT CC0-1.0)
for licence in "${LICENCES[@]}"; do
  gh release download "$PLANCHER" -R "$DEPOT" -p "$licence.txt" -D "$TMP" 2>/dev/null \
    || { echo "❓ INCONNU : $licence.txt de $DEPOT $PLANCHER illisible" >&2; exit 2; }
done
# Les pièces qu'une ÉTIQUETTE de contrat/plancher.env fait venir d'une release plus récente que le
# plancher, quand elles ne touchent pas l'API (le plancher ne peut pas suivre) : `pièce:VARIABLE`.
# Le glossaire (#481) ; les tables du site (#483 : la règle de rendu d'un avis, tables 1.16.0) ; les
# constantes (#497 : cheminsDuManuel). Une étiquette que le plancher atteint est refusée : à la
# montée, on vide la ligne.
ETIQUETTES=(glossaire.json:GLOSSAIRE tables-clients.json:TABLES constantes-clients.json:CONSTANTES)
for couple in "${ETIQUETTES[@]}"; do
  nom=${couple#*:}; etiquette=${!nom:-}
  [ -n "$etiquette" ] || continue
  [[ "$etiquette" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "❓ INCONNU : $nom illisible (contrat/plancher.env)" >&2; exit 2; }
  [ "$(printf '%s\n%s\n' "${PLANCHER#v}" "${etiquette#v}" | sort -V | tail -1)" != "${PLANCHER#v}" ] \
    || { echo "❌ $nom=$etiquette : le plancher $PLANCHER l'atteint — vider la ligne (contrat/plancher.env)" >&2; exit 1; }
done
# La release d'où se recopie une pièce : son étiquette si elle est posée, sinon le plancher.
release_de() {
  local couple nom
  for couple in "${ETIQUETTES[@]}"; do
    nom=${couple#*:}
    if [ "$1" = "${couple%%:*}" ] && [ -n "${!nom:-}" ]; then echo "${!nom}"; return; fi
  done
  echo "$PLANCHER"
}
# « , glossaire.json à v3.144.0 » : ce que les étiquettes font venir d'ailleurs que du plancher.
hors_plancher() {
  local couple
  for couple in "${ETIQUETTES[@]}"; do
    [ "$(release_de "${couple%%:*}")" = "$PLANCHER" ] || printf ', %s à %s' "${couple%%:*}" "$(release_de "${couple%%:*}")"
  done
}
for piece in "${PIECES[@]}"; do
  gh release download "$(release_de "$piece")" -R "$DEPOT" -p "$piece" -D "$TMP" 2>/dev/null \
    || { echo "❓ INCONNU : $piece de $DEPOT $(release_de "$piece") illisible (gh auth status ?)" >&2; exit 2; }
done
# Les constantes d'une étiquette (#497) n'AJOUTENT rien qu'à celles du plancher : une constante du
# plancher changée ou retirée serait appliquée par l'app à une installation qui sert l'ancienne.
if [ "$(release_de constantes-clients.json)" != "$PLANCHER" ]; then
  mkdir -p "$TMP/plancher"
  gh release download "$PLANCHER" -R "$DEPOT" -p constantes-clients.json -D "$TMP/plancher" 2>/dev/null \
    || { echo "❓ INCONNU : constantes-clients.json de $DEPOT $PLANCHER illisible" >&2; exit 2; }
  python3 -I scripts/constantes_ajoutees.py "$TMP/plancher/constantes-clients.json" "$TMP/constantes-clients.json" || exit $?
fi
# Au-dessus du plancher (#282) : la seule pièce `openapi.json` de AU_DESSUS, à part.
if [ -n "${AU_DESSUS:-}" ]; then
  [[ "$AU_DESSUS" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "❓ INCONNU : AU_DESSUS illisible (contrat/plancher.env)" >&2; exit 2; }
  mkdir -p "$TMP/au-dessus"
  gh release download "$AU_DESSUS" -R "$DEPOT" -p openapi.json -D "$TMP/au-dessus" 2>/dev/null \
    || { echo "❓ INCONNU : openapi.json de $DEPOT $AU_DESSUS illisible" >&2; exit 2; }
fi
COMMIT=$(gh api "repos/$DEPOT/commits/$PLANCHER" -q .sha 2>/dev/null)
[[ "$COMMIT" =~ ^[0-9a-f]{40}$ ]] || { echo "❓ INCONNU : commit de $PLANCHER illisible" >&2; exit 2; }
CONTRAT=$(python3 -I -c 'import json, sys; print(json.load(open(sys.argv[1]))["info"]["version"])' "$TMP/openapi.json") \
  || { echo "❓ INCONNU : openapi.json sans info.version" >&2; exit 2; }

if [ "${1:-}" = "--verifier" ]; then
  for piece in "${PIECES[@]}"; do
    cmp -s "$TMP/$piece" "contrat/$piece" \
      || { echo "❌ contrat/$piece diffère de $DEPOT $(release_de "$piece") : bash scripts/importer-contrat.sh" >&2; exit 1; }
  done
  for licence in "${LICENCES[@]}"; do
    cmp -s "$TMP/$licence.txt" "LICENSES/$licence.txt" \
      || { echo "❌ LICENSES/$licence.txt diffère de $DEPOT $PLANCHER : bash scripts/importer-contrat.sh" >&2; exit 1; }
  done
  if [ -n "${AU_DESSUS:-}" ]; then
    cmp -s "$TMP/au-dessus/openapi.json" contrat/au-dessus/openapi.json \
      || { echo "❌ contrat/au-dessus/openapi.json diffère de $DEPOT $AU_DESSUS : bash scripts/importer-contrat.sh" >&2; exit 1; }
  elif [ -e contrat/au-dessus ]; then
    echo "❌ contrat/au-dessus/ sans AU_DESSUS dans contrat/plancher.env : la greffe est morte, retirer le dossier" >&2; exit 1
  fi
  grep -q "$COMMIT" contrat/PROVENANCE.md \
    || { echo "❌ contrat/PROVENANCE.md ne cite pas $COMMIT : bash scripts/importer-contrat.sh" >&2; exit 1; }
  echo "✅ ${PIECES[*]} identiques à $DEPOT $PLANCHER (contrat $CONTRAT)$(hors_plancher)"
  exit 0
fi

for piece in "${PIECES[@]}"; do cp "$TMP/$piece" "contrat/$piece"; done
rm -rf contrat/au-dessus
if [ -n "${AU_DESSUS:-}" ]; then
  mkdir -p contrat/au-dessus && cp "$TMP/au-dessus/openapi.json" contrat/au-dessus/openapi.json
fi
for licence in "${LICENCES[@]}"; do cp "$TMP/$licence.txt" "LICENSES/$licence.txt"; done
if [ -n "${AU_DESSUS:-}" ]; then
  GREFFE="\`au-dessus/openapi.json\` : la pièce de $AU_DESSUS ; seuls ses chemins \`$GREFFES\` (et leurs schémas)"
  GREFFE+=" et ses champs \`${CHAMPS:-}\`, le corps de \`${CORPS:-}\`"
  GREFFE+=", la méthode \`${METHODES:-}\`, la réponse de \`${REPONSES:-}\`"
  GREFFE+=", le paramètre \`${PARAMETRES:-}\` et la valeur \`${VALEURS:-}\`, sont greffés au client, derrière une porte de version"
else
  GREFFE="aucune greffe : \`AU_DESSUS\`, \`GREFFES\`, \`CHAMPS\`, \`CORPS\`, \`METHODES\`, \`REPONSES\`, \`PARAMETRES\` et \`VALEURS\` vides (\`plancher.env\`)"
fi
glossaire="le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées,"
glossaire+=" que l'app emploie sans le retraduire (#470, #481)"
cat > contrat/PROVENANCE.md <<FIN
<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | $DEPOT $PLANCHER, pièces jointes \`${PIECES[*]}\` et les textes \`${LICENCES[*]}\` de la release$(hors_plancher) |
| Commit | \`$COMMIT\` (\`$PLANCHER\`) |
| Version du contrat | \`$CONTRAT\` (servie par chaque installation en \`version_contrat\` de \`GET /config\`) |
| Préfixe servi | \`/api\` : les chemins du schéma s'entendent sous \`https://<hôte>/api\` |
| Charte | \`tables-clients.json\` ($DEPOT $(release_de tables-clients.json)) : jetons de la charte et des palettes, d'où \`scripts/generer_charte.py\` tire \`Palette\` au build |
| Constantes | \`constantes-clients.json\` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | \`glossaire.json\` ($DEPOT $(release_de glossaire.json)) : $glossaire |
| Icônes | \`icones-svg.json\` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans \`LICENSES/\` |
| Au-dessus du plancher | $GREFFE |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
FIN
echo "✅ contrat/{${PIECES[*]}} = $DEPOT $PLANCHER (contrat $CONTRAT)$(hors_plancher)"
