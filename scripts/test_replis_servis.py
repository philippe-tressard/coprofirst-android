#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Un code servi que l'app ne connaît pas se dit par une phrase, jamais tel quel (#430).

`python3 -I scripts/test_replis_servis.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas). Pendant de `scripts/verifier-replis.py` de l'iOS (coprofirst-ios#449).

Depuis #424, une valeur d'énumération qu'une installation plus récente ajoute se lit au lieu
de faire tomber la réponse ; une table de libellés qui la rendrait TELLE QUELLE montrerait
« en_revue » à un résident. La phrase de repli est écrite une fois, `ReplisServis`
(`commun/texte/ReplisServis.kt`). Ce juge refuse, dans le Kotlin de `src/main` (téléphone,
montre, code partagé) :

- `table[code] ?: code` — la clé rendue par la table qui ne la connaît pas ;
- `{ it.x == code }?.libelle ?: code` — la même chose sur une liste ;
- `LibelleTeinte.brut(…)` hors d'une phrase de repli (`LibelleTeinte.brut(ReplisServis.…)`).

Le juge lit les LECTURES de tables ; une valeur servie affichée sans table (`Text(x.statut.value)`)
lui échappe : elle passe par la table de sa nature.

Restent permises les EXCEPTIONS ci-dessous, chacune avec sa raison ; une exception qui ne
sert plus est refusée. Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
PORTEE = ("app/src/main", "montre/src/main", "partage/src/main", "partage-android/src/main")

FORMES = (
    re.compile(r"\[([\w.]+)\]\s*\?:\s*\1(?![\w.(\[])"),
    re.compile(r"\{\s*it\.\w+\s*==\s*([\w.]+)\s*\}\?\.\w+\s*\?:\s*\1(?![\w.(\[])"),
    re.compile(r"LibelleTeinte\.brut\((?!ReplisServis\.)"),
)
COMMENTAIRE = re.compile(r"^\s*(//|\*|/\*)")

#: (fichier, extrait) → raison : un code LISIBLE par nature, ou une valeur qui n'est pas un code.
EXCEPTIONS: dict[tuple[str, str], str] = {
    ("app/src/main/java/fr/coprofirst/app/commun/Roles.kt", "LibelleTeinte.brut(it)"):
        "un libellé hérité (`libellesHerites`), déjà en clair",
    ("app/src/main/java/fr/coprofirst/app/commun/Roles.kt", "LibelleTeinte.brut(repli)"):
        "`repli` est `ReplisServis.STATUT` ou `ReplisServis.ROLE`, passé par `statut` et `role`",
    ("app/src/main/java/fr/coprofirst/app/fonctions/communaute/OngletAnnonces.kt", "LibelleTeinte.brut(ReglesCommunaute.libelle("):
        "la catégorie déjà en clair (`ReglesCommunaute.libelle`, repli compris), posée en pastille grise",
    ("app/src/main/java/fr/coprofirst/app/commun/pieces/Fichiers.kt", "[ext] ?: ext"):
        "l'extension d'un fichier (« PDF ») se lit telle quelle, comme sur le site (comme l'iOS)",
    ("app/src/main/java/fr/coprofirst/app/fonctions/affaires/PlusDeDetails.kt", "[forme.mode.code] ?: forme.mode.code"):
        "un mode de saisie de l'app (énumération locale), jamais servi (comme l'iOS)",
    ("app/src/main/java/fr/coprofirst/app/fonctions/residence/ModelesResidence.kt", "libellesEquipements[it] ?: it"):
        "un équipement de la résidence : son code nomme son groupe au carnet, deux inconnus ne se "
        "confondent pas sous une même phrase (comme l'iOS)",
    ("app/src/main/java/fr/coprofirst/app/fonctions/prestataires/DonneesPrestataires.kt", "equipements.firstOrNull { it.code == code }?.libelle ?: code"):
        "un équipement de la résidence, nommé par son code comme au carnet (comme l'iOS)",
}


def refus(chemin: str, texte: str, servies: set[tuple[str, str]]) -> list[str]:
    sortie = []
    for numero, ligne in enumerate(texte.splitlines(), 1):
        if COMMENTAIRE.match(ligne):
            continue
        for forme in FORMES:
            for m in forme.finditer(ligne):
                cle = next((c for c in EXCEPTIONS if c[0] == chemin and c[1] in ligne), None)
                if cle:
                    servies.add(cle)
                    continue
                sortie.append(f"{chemin}:{numero} : « {m.group(0)} » rend le code servi — ReplisServis (#430)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for p in PORTEE for f in sorted((racine / p).rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin lu"]
    servies: set[tuple[str, str]] = set()
    erreurs = []
    for f in fichiers:
        erreurs += refus(f.relative_to(racine).as_posix(), f.read_text(encoding="utf-8"), servies)
    erreurs += [f"{c[0]} : l'exception « {c[1]} » ne sert plus — la retirer" for c in EXCEPTIONS if c not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    cas = {
        "fautif_table": ('fun f(code: String) = T.types[code] ?: code', 1),
        "fautif_liste": ('fun f(code: String) = T.types.firstOrNull { it.code == code }?.libelle ?: code', 1),
        "fautif_brut": ('fun f(code: String) = T.s[code] ?: LibelleTeinte.brut(code)', 1),
        "repli": ('fun f(code: String) = T.s[code] ?: LibelleTeinte.brut(ReplisServis.ETAT)', 0),
        "repli_texte": ('fun f(code: String) = T.types[code] ?: ReplisServis.TYPE', 0),
        "autre_cle": ('fun f(code: String) = T.types[code] ?: autre', 0),
        "commentaire": ('// T.types[code] ?: code', 0),
    }
    for nom, (ligne, attendu) in cas.items():
        trouve = len(refus("x.kt", ligne, set()))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_replis_servis --autotest : les formes fautives sont refusées, les replis passent")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(RACINE)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print("✅ replis servis : aucune table ne rend un code servi tel quel")
    return code


if __name__ == "__main__":
    sys.exit(main())
