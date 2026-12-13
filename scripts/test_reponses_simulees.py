#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Une réponse du serveur simulé s'écrit une fois (#532, `standards/02` §1).

`python3 -I scripts/test_reponses_simulees.py` (joué par verifier-depot.sh ; `--autotest` seul
pour les cas).

Les tests JVM du téléphone et de la montre et les tests d'interface du téléphone lisent
`tests-reseau-communs/` : `reponseJson` (une réponse JSON, ses en-têtes), `serveur.repondre`
(la mettre en file) et `repartiteur` (le serveur simulé d'un menu, par route). Ce juge refuse,
dans les sources de test et de debug des modules, une réponse JSON construite à la main
(l'en-tête `Content-Type: application/json` posé ailleurs) et une aide `fun repondre(code…`
écrite à nouveau, sauf les DISPENSES ci-dessous, chacune avec sa raison ; une dispense qui ne
sert plus est refusée. Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
MODULES = ("app", "montre", "partage", "partage-android")
ENSEMBLES = ("test", "androidTest", "debug")
COMMUN = "tests-reseau-communs/"
MOTIFS = {
    "une réponse JSON construite à la main — `reponseJson`": re.compile(r'addHeader\("Content-Type",\s*"application/json"\)'),
    "une aide `repondre` recopiée — `serveur.repondre`": re.compile(r"\bfun repondre\(code\b"),
}

#: Le nom du fichier → pourquoi il garde sa propre écriture.
DISPENSES: dict[str, str] = {
    "ServeurDeTest.kt": "l'enveloppe du serveur HTTPS des tests d'interface : son `repondre` est l'API de la classe, "
                        "qui met en file par `reponseJson`",
}


def refus(textes: dict[str, str], servies: set[str]) -> list[str]:
    sortie = []
    for chemin, texte in textes.items():
        if chemin.startswith(COMMUN):
            continue
        nom = chemin.rsplit("/", 1)[-1]
        for numero, ligne in enumerate(texte.splitlines(), 1):
            for raison, motif in MOTIFS.items():
                if not motif.search(ligne):
                    continue
                if nom in DISPENSES:
                    servies.add(nom)
                    continue
                sortie.append(f"{chemin}:{numero} : {raison} de tests-reseau-communs (#532)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for m in MODULES for e in ENSEMBLES for f in sorted((racine / m / "src" / e).rglob("*.kt"))]
    fichiers += sorted((racine / COMMUN).rglob("*.kt"))
    if not any(f.is_relative_to(racine / COMMUN) for f in fichiers) or len(fichiers) < 2:
        return 2, ["❓ INCONNU : l'aide commune ou les tests sont introuvables"]
    textes = {f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8") for f in fichiers}
    servies: set[str] = set()
    erreurs = refus(textes, servies)
    erreurs += [f"la dispense « {n} » ne sert plus — la retirer" for n in DISPENSES if n not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    copie = 'MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(c).build()\n'
    cas = {
        "copie": ({"app/src/test/A.kt": copie}, 1),
        "commun": ({COMMUN + "R.kt": copie}, 0),
        "aide_recopiee": ({"montre/src/test/B.kt": "    private fun repondre(code: Int, corps: String) = x\n"}, 1),
        "residence_simulee": ({"app/src/debug/R.kt": "    fun repondre(methode: String, chemin: String): Pair<Int, String>\n"}, 0),
        "dispense": ({"app/src/androidTest/ServeurDeTest.kt": "    fun repondre(code: Int) = serveur.enqueue(reponseJson(code))\n"}, 0),
        "non_json": ({"app/src/test/D.kt": 'MockResponse.Builder().code(302).addHeader("Location", "x").build()\n'}, 0),
    }
    for nom, (textes, attendu) in cas.items():
        trouve = len(refus(textes, set()))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_reponses_simulees --autotest : une réponse JSON ou une aide repondre recopiée est refusée, "
          "l'aide commune, les résidences simulées et les réponses non JSON passent")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(RACINE)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print("✅ réponses simulées : écrites une fois, dans tests-reseau-communs")
    return code


if __name__ == "__main__":
    sys.exit(main())
