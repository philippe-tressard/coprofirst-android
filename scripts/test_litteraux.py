#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Aucun texte français affiché n'est écrit dans le Kotlin : il est une ressource (#470).

`python3 -I scripts/test_litteraux.py` (joué par verifier-depot.sh ; `--autotest` seul pour les
cas). L'app est bilingue : le français vit dans `values/`, l'anglais dans `values-en/` ; un texte
écrit en dur dans le code resterait français dans l'interface anglaise. Ce juge refuse, dans le
Kotlin de `src/main` (téléphone, montre, code partagé), toute chaîne qui porte une lettre
accentuée du français — le signe le plus sûr d'un texte de langue, hors d'un commentaire.

Restent permis :

- un message pour le développeur sur la ligne d'une exception levée ou d'une précondition
  (`throw …Exception("…")`, `error("…")`, `require…(…) { "…" }`) ;
- le premier argument de `selon("…", "…")` (`LangueDeLInterface`) : un texte lu par du code de
  données sans ressources, dont l'anglais est l'argument suivant ;
- les EXCEPTIONS ci-dessous, fichier par fichier, chacune avec sa raison : un message pour le
  développeur (exception, journal), un contenu de démonstration, un aperçu d'Android Studio.

Une exception qui ne sert plus est refusée. Zéro fichier lu : INCONNU (sortie 2).

Limite déclarée : un mot français sans accent (« Salon », « Valider ») échappe à ce juge — il
n'est que le filet le plus large ; la relecture et le contrôle visuel en anglais font le reste.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
PORTEE = ("app/src/main", "montre/src/main", "partage/src/main", "partage-android/src/main")
CHAINE = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
ACCENT = re.compile(r"[àâäçéèêëîïôöùûüÿœæÀÂÇÉÈÊËÎÏÔÖÙÛÜŒ]")
COMMENTAIRE = re.compile(r"^\s*(//|\*|/\*)")
SELON = re.compile(r"selon\(\s*$")
#: Un message pour le développeur, sur la même ligne : exception levée, précondition.
DEVELOPPEUR = re.compile(r"Exception\(|\berror\(|\brequire(NotNull)?\(|\bcheck(NotNull)?\(")

#: Fichier (relatif à la racine) → raison : ses chaînes accentuées ne s'affichent pas.
EXCEPTIONS: dict[str, str] = {
    "partage/src/main/kotlin/fr/coprofirst/app/commun/texte/LectureHTML.kt":
        "la table des entités HTML (`&eacute;` → « é ») : des caractères, pas un texte",
    "partage/src/main/kotlin/fr/coprofirst/app/commun/formats/Relatif.kt":
        "les mots français de la date relative, à côté de leur anglais (`LangueDeLInterface`) : "
        "`:partage` est du Kotlin pur, sans ressources",
    "app/src/main/java/fr/coprofirst/app/commun/fil/ApercuDuFil.kt":
        "le fil en miniature de la vitrine (`EcransVitrine`) : un contenu de démonstration, en "
        "français à côté de son anglais (`LangueDeLInterface`), comme la vitrine qu'il illustre (#475) ; "
        "cet anglais échappe au glossaire de `test_traductions.py`, qui ne lit que values-en/",
    "app/src/main/java/fr/coprofirst/app/commun/onglets/DescriptifsRelus.kt":
        "les raisons d'une relecture de descriptif, pour le développeur (jamais affichées)",
    "app/src/main/java/fr/coprofirst/app/entree/vitrine/PagesVitrine.kt":
        "le message d'une précondition sur deux lignes, pour le développeur",
    "app/src/main/java/fr/coprofirst/app/fonctions/notifications/push/JetonPush.kt":
        "le masque d'un jeton dans les journaux (`toString`), jamais affiché",
    "app/src/main/java/fr/coprofirst/app/entree/EcranConnexion.kt":
        "la donnée d'un aperçu d'Android Studio (`ApercuConnexion`), hors de l'app livrée",
}


def refus(chemin: str, texte: str) -> list[str]:
    sortie = []
    for numero, ligne in enumerate(texte.splitlines(), 1):
        if COMMENTAIRE.match(ligne):
            continue
        code = ligne.split(" // ", 1)[0]
        if DEVELOPPEUR.search(code):
            continue
        for m in CHAINE.finditer(code):
            if not ACCENT.search(m.group(1)):
                continue
            if SELON.search(code[: m.start()]):
                continue
            sortie.append(f"{chemin}:{numero} : « {m.group(1)[:60]} » écrit en dur — une ressource de values/ (#470)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for p in PORTEE for f in sorted((racine / p).rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin lu"]
    erreurs = []
    servies = set()
    for f in fichiers:
        chemin = f.relative_to(racine).as_posix()
        fautes = refus(chemin, f.read_text(encoding="utf-8"))
        if fautes and chemin in EXCEPTIONS:
            servies.add(chemin)
            continue
        erreurs += fautes
    erreurs += [f"EXCEPTIONS : « {c} » ne sert plus — la retirer" for c in EXCEPTIONS if c not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    cas = {
        "texte": ('Text("Réessayer")', 1),
        "selon": ('val x get() = selon("Élément", "Item")', 0),
        "selon_ligne": ('    selon(\n', 0),
        "commentaire": ('// « Réessayer »', 0),
        "kdoc": (' * Text("Réessayer")', 0),
        "fin_de_ligne": ('val a = 1 // « Réessayer »', 0),
        "sans_accent": ('Text("OK")', 0),
        "second_texte": ('Text("Annuler " + "Réessayer")', 1),
        "exception": ('throw IOException("dossier non créé")', 0),
        "precondition": ('val a = requireNotNull(b) { "l\'aidant est exigé" }', 0),
    }
    for nom, (ligne, attendu) in cas.items():
        trouve = len(refus("x.kt", ligne))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_litteraux --autotest : un texte accentué en dur est refusé, selon(…) et les commentaires passent")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(RACINE)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print("✅ littéraux : aucun texte français affiché n'est écrit dans le Kotlin")
    return code


if __name__ == "__main__":
    sys.exit(main())
