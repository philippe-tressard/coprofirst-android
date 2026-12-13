#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le compte se lit par la résidence, pas par chaque menu (#538, `standards/02` §1).

`python3 -I scripts/test_lecture_compte.py` (joué par verifier-depot.sh ; `--autotest` seul
pour les cas).

GET /auth/me se lit à deux endroits : la résidence (`navigation/`, `ParcoursResidence` : à
l'ouverture et par `relireDroits()`, que reçoit chaque écran par `ContexteDeMenu`) et le
Profil (`fonctions/profil/`, qui montre et modifie le compte entier). Un menu reçoit ce que
la résidence a lu (`droits`, `idDuCompte`, le compte rendu par `relireDroits()`) au lieu de
relire pour un champ. Ce juge refuse un appel `getAuthMe(` ailleurs dans le Kotlin livré,
commentaires exclus, sauf les DISPENSES ci-dessous, chacune avec sa raison ; une dispense
qui ne sert plus est refusée. Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
PORTEE = ("app/src/main", "montre/src/main", "partage/src/main", "partage-android/src/main")
#: Les lieux de la lecture : la résidence et le Profil.
LIEUX = ("/navigation/", "/fonctions/profil/")
APPEL = re.compile(r"\bgetAuthMe\(")
COMMENTAIRE = re.compile(r"^\s*(//|/\*|\*)")

#: Le nom du fichier → pourquoi il relit lui-même, à jour à l'instant du geste.
DISPENSES: dict[str, str] = {
    "ServiceSondage.kt": "le compte se lit avec la fiche, en parallèle, comme `ServiceSondage+API` de l'iOS ; "
                         "illisible, il ne la bloque pas",
    "ServiceCommunaute.kt": "la suspension (`communaute_motif_refus`) doit être celle de l'instant : "
                            "la Communauté relit, comme `ServiceAPI+Communaute` de l'iOS",
    "ServiceMontres.kt": "le refus de la mesure transmis à la montre, fermé par défaut et lu pour la session "
                         "reçue (`LiaisonsMontre`), qui n'est pas toujours la résidence ouverte — divergence déclarée",
}


def refus(textes: dict[str, str], servies: set[str]) -> list[str]:
    sortie = []
    for chemin, texte in textes.items():
        if any(lieu in f"/{chemin}" for lieu in LIEUX):
            continue
        nom = chemin.rsplit("/", 1)[-1]
        for numero, ligne in enumerate(texte.splitlines(), 1):
            if COMMENTAIRE.match(ligne) or not APPEL.search(ligne.split(" // ", 1)[0]):
                continue
            if nom in DISPENSES:
                servies.add(nom)
                continue
            sortie.append(f"{chemin}:{numero} : GET /auth/me relu hors de la résidence et du Profil — lire "
                          "`ContexteDeMenu` (`droits`, `idDuCompte`, le compte rendu par `relireDroits()`, #538)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for p in PORTEE for f in sorted((racine / p).rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin lu"]
    textes = {f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8") for f in fichiers}
    servies: set[str] = set()
    erreurs = refus(textes, servies)
    erreurs += [f"la dispense « {n} » ne sert plus — la retirer" for n in DISPENSES if n not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    appel = "    val moi = AuthApi(b, c).getAuthMe()\n"
    cas = {
        "menu": ({"app/src/main/fonctions/monlot/ServiceMonLot.kt": appel}, 1),
        "residence": ({"app/src/main/navigation/ParcoursResidence.kt": appel}, 0),
        "profil": ({"app/src/main/fonctions/profil/ServiceProfil.kt": appel}, 0),
        "dispense": ({"app/src/main/fonctions/communaute/ServiceCommunaute.kt": appel}, 0),
        "kdoc": ({"app/src/main/session/SessionOuverte.kt": " *     session.appeler { AuthApi(b, c).getAuthMe() }\n"}, 0),
        "voisine": ({"app/src/main/fonctions/admin/ServiceAdmin.kt": "AuthApi(b, c).getAuthMeTelemetrie()\n"}, 0),
        "deux_appels": ({"app/src/main/fonctions/admin/ServiceAdmin.kt": appel * 2}, 2),
    }
    for nom, (textes, attendu) in cas.items():
        trouve = len(refus(textes, set()))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_lecture_compte --autotest : GET /auth/me hors de la résidence et du Profil est refusé, "
          "dispenses, commentaires et routes voisines passent")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(RACINE)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print("✅ lecture du compte : par la résidence et le Profil seuls, hors dispenses nommées")
    return code


if __name__ == "__main__":
    sys.exit(main())
