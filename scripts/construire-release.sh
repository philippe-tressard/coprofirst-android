#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# construire-release.sh — les AAB (téléphone, montre #207) signés par la clé de TÉLÉVERSEMENT, prêts pour la Play
# Console (Play App Signing : Google re-signe avec la clé de l'app). Au poste
# seulement, jamais en CI (#33) ; il ne téléverse rien : la publication est un geste
# de Philippe (docs/signature-android.md).
#
# Il refuse de construire ce qui ne serait pas `main` tel que publié : une branche,
# un arbre modifié, ou un `main` local décalé d'origin. Un commit de `main` extrait par son nom
# (`git switch --detach <commit>`) se construit aussi : c'est celui que coprofirst annonce, quand
# `main` a avancé depuis (#690). Une version que coprofirst ne déclare pas pour CE commit
# (`declaration_serveur.py`) ne se construit pas : son étiquette ferait rougir toutes ses PR. La version se déduit au build
# (versionCode = nombre de commits, build racine ; la montre se place au-dessus).
# Le contrôle avant CHAQUE envoi est sa dernière étape, pas une consigne du guide (#322) :
# il rejuge ce build (`controle_avant_soumission.py --taguer`, #4), qui pose l'étiquette
# `v<version>` si tout est vert ; sans elle, les AAB sont retirés (`pret-a-envoyer.sh`).
# Le commit et la version sont ÉPINGLÉS avant le build (#643) : une autre session peut avancer `main`
# dans ce clone pendant l'attente du verrou ou le build ; HEAD qui bouge = refus. Et SORTIE NON VERTE,
# par n'importe quelle porte (build, manifeste INCONNU, signal) = AAB retirés : un build échoué ne laisse
# pas d'AAB non contrôlé prêt à téléverser (#322, #643).
#   --verifier : contrôle les prérequis (clé, mot de passe, arbre, déclaration) sans construire ;
#   version non déclarée : il imprime ce qui est à déclarer.
# Un prérequis illisible rend INCONNU (sortie 2), jamais OK.
set -uo pipefail
cd "$(dirname "$0")/.."
# Une tâche lourde du poste : sous le verrou commun (#55), elle attend son tour ;
# `--verifier` ne construit rien, il ne le prend pas.
if [ -z "${VERROU_POSTE_TENU:-}" ] && [ "${1:-}" != "--verifier" ]; then
  exec bash scripts/sous-verrou.sh "release Android (bundleRelease)" -- bash scripts/construire-release.sh "$@"
fi

CLE="${COPROFIRST_CLE_TELEVERSEMENT:-$HOME/.coprofirst-android/televersement.jks}"
SERVICE=coprofirst-android-televersement

echec() { echo "❌ $1" >&2; exit 1; }
inconnu() { echo "❓ INCONNU : $1" >&2; exit 2; }

[ -f "$CLE" ] || echec "clé de téléversement absente : $CLE (docs/signature-android.md)"
MODE=$(stat -f '%Lp' "$CLE" 2>/dev/null || stat -c '%a' "$CLE" 2>/dev/null) || inconnu "droits de $CLE illisibles"
[ "$MODE" = 600 ] || echec "$CLE est en $MODE : chmod 600 (lisible par son seul propriétaire)"
command -v security >/dev/null || inconnu "le trousseau macOS (security) est introuvable"
MDP=$(security find-generic-password -s "$SERVICE" -a "$USER" -w 2>/dev/null) \
  || echec "mot de passe absent du trousseau (service $SERVICE) : docs/signature-android.md"

git fetch -q origin main || inconnu "origin/main illisible"
[ -z "$(git status --porcelain)" ] || echec "arbre modifié : la release se construit d'un main propre"
case "$(git rev-parse --abbrev-ref HEAD)" in
  main) [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || echec "main local ≠ origin/main : git pull --ff-only" ;;
  HEAD) git merge-base --is-ancestor HEAD origin/main || echec "ce commit n'est pas sur origin/main" ;;
  *) echec "pas sur main" ;;
esac

# Le commit et la version à juger sont ceux d'ICI, avant le build (#643) : le clone n'est pas à nous seuls,
# une autre session y avance `main`.
COMMIT=$(git rev-parse HEAD) || inconnu "HEAD illisible"
VERSION="$(sed -n 's/^coprofirst\.version\.base=//p' gradle.properties).$(git rev-list --count HEAD)"
python3 -I scripts/declaration_serveur.py "$VERSION" "$COMMIT"
case $? in
  0) ;;
  1) echec "$VERSION n'est pas déclarée dans coprofirst pour ce commit : rien de construit, aucune étiquette (#690)" ;;
  *) inconnu "déclaration de $VERSION dans coprofirst illisible (#690)" ;;
esac

if [ "${1:-}" = "--verifier" ]; then
  echo "✅ prérequis réunis : clé $CLE (600), mot de passe au trousseau, commit publié sur main, $VERSION déclarée"
  exit 0
fi

# Les AAB d'une release précédente sont retirés tout de suite, et plus aucune sortie non verte ne les
# laisse : ils n'existent que contrôlés (#322).
AABS=(app/build/outputs/bundle/release/app-release.aab montre/build/outputs/bundle/release/montre-release.aab)
VERT=0
retirer_les_aab() { [ "$VERT" = 1 ] || rm -f -- "${AABS[@]}"; }
trap retirer_les_aab EXIT
trap 'exit 130' INT TERM HUP
rm -f -- "${AABS[@]}"
# HEAD a-t-il bougé depuis l'épinglage ? Un autre commit n'est pas celui qu'on a construit.
epingle() {
  ACTUEL=$(git rev-parse HEAD) || inconnu "HEAD illisible $1"
  [ -z "$(git status --porcelain)" ] || echec "l'arbre a été modifié $1 : la release se construit d'un main propre — AAB retirés, relancer"
  [ "$ACTUEL" = "$COMMIT" ] || echec "HEAD a bougé $1 : ${COMMIT:0:8} → ${ACTUEL:0:8} (une autre session a avancé main dans ce clone) — AAB retirés, relancer la release"
}

# Sans cache de configuration : le mot de passe n'est écrit nulle part sur le disque.
COPROFIRST_SIGNATURE_MDP="$MDP" ./gradlew -q --no-configuration-cache --max-workers=2 \
  -Pcoprofirst.signature.cle="$CLE" :app:afficherVersion :app:bundleRelease :montre:afficherVersion :montre:bundleRelease \
  || echec "build de la release"
unset MDP
epingle "pendant le build"

# Les permissions du manifeste FUSIONNÉ (téléphone, montre) : celles que la déclaration de la
# section « Sécurité des données » nomme, et elles seules (#327). Une bibliothèque montée de
# version peut en ajouter une sans toucher au dépôt.
# Le manifeste jugé est celui de CE build : sa version, celle ÉPINGLÉE avant le build (base + nombre de
# commits, build racine), est exigée ; un manifeste d'un autre build, ou illisible, rend INCONNU.
python3 -I scripts/verifier_manifeste_fusionne.py --version "$VERSION"
case $? in
  0) ;;
  1) echec "permission du manifeste fusionné absente de docs/play-store/securite-des-donnees.md (#327)" ;;
  *) inconnu "manifeste fusionné de $VERSION illisible (#327)" ;;
esac

# Le téléphone et la montre (#207) : une même app Google Play, deux artefacts, une clé.
for AAB in "${AABS[@]}"; do
  [ -f "$AAB" ] || inconnu "$AAB introuvable après le build"
  jarsigner -verify "$AAB" >/dev/null 2>&1 || echec "$AAB n'est pas signé"
  echo "✅ $AAB"
  echo "   empreinte SHA-256 du certificat de téléversement (à comparer à la Play Console) :"
  # La sortie de keytool suit la langue du poste (« SHA 256: » en français) : forcée en
  # anglais pour être lue ; une empreinte introuvable rend INCONNU, jamais une ligne vide.
  EMPREINTE=$(keytool -J-Duser.language=en -printcert -jarfile "$AAB" 2>/dev/null | grep -E 'SHA256:' | head -1)
  [ -n "$EMPREINTE" ] || inconnu "empreinte du certificat de $AAB illisible (keytool)"
  echo "$EMPREINTE" | sed 's/^[[:space:]]*/   /'
  shasum -a 256 "$AAB" | sed 's/^/   fichier : /'
done

# Le contrôle avant soumission, sur ce commit et ce build (#4) : tout vert, il pose et pousse
# `v<version>` — sur HEAD, donc HEAD doit être encore le commit épinglé (#643). La porte juge son
# verdict ET relit l'étiquette ; hors du vert, elle retire les AAB — un AAB non contrôlé ne reste
# jamais prêt à téléverser (#322), pas plus que sur toute autre sortie non verte (le piège EXIT).
epingle "avant le contrôle"
python3 -I scripts/controle_avant_soumission.py --taguer --rapport build/controle-soumission.md
bash scripts/pret-a-envoyer.sh "$?" "$VERSION" "${AABS[@]}" || exit $?
VERT=1
echo "   rapport à coller dans la note de publication : build/controle-soumission.md"
