#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Un repère s'écrit une fois, dans l'objet de son menu (#536, `standards/02` §1).

`python3 -I scripts/test_reperes.py` (joué par verifier-depot.sh ; `--autotest` seul pour les
cas).

Les repères des tests d'interface sont les identifiants d'accessibilité de l'iOS. Un menu les
déclare dans son objet (`ReperesAffaires`, `ReperesNotifications`…) ou en constante `REPERE_…`,
et le code comme les tests les citent. Ce juge refuse :
- dans le Kotlin livré, un `testTag("…")` dont la chaîne commence par un littéral (une
  concaténation depuis une constante, `"$repere.gestes"`, reste permise) ;
- dans le Kotlin livré, une chaîne qu'un test cherche comme repère (`toucherTag("profil.x")`,
  `hasTestTag(…)`, `attendreTag(…)`…) écrite en littéral, passée par exemple en paramètre d'une aide
  (`LigneAction(…, "profil.x")`) — une chaîne pointée seulement, pour épargner les clés JSON ;
- dans les tests, la chaîne d'un repère déclaré (`const val … = "…"` d'un objet `Reperes…` ou
  d'une constante `REPERE_…`) recopiée au lieu de la constante.
Une ligne qui cite aussi la constante l'épingle (`assertEquals("reponses.x", ReperesReponses.X)` : la
chaîne de l'iOS tenue) ; un homonyme qui n'est pas un repère se déclare dans EXCEPTIONS, avec sa
raison — une exception qui ne sert plus est refusée. Zéro fichier lu ou zéro repère déclaré : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
MODULES = ("app", "montre", "partage", "partage-android")
TESTS = ("test", "androidTest")
LITTERAL = re.compile(r'testTag\("(?!\$)[^"]*"')
OBJET = re.compile(r"^(?:internal )?object (Reperes\w*)\s*\{(.*?)^\}", re.S | re.M)
CONSTANTE = re.compile(r'const val (\w+) = "([^"$]+)"')
CHERCHE = re.compile(r'(?:Tag|toucher|el|amener|attendre\w*)\(\s*"([^"$]+\.[^"$]+)"')
DECLARATION = re.compile(r'const val |^\s*fun \w+\(')
REPERE_SEUL = re.compile(r'^(?:internal )?const val (REPERE_\w+) = "([^"$]+)"', re.M)


#: (nom du fichier, chaîne) → pourquoi ce n'est pas le repère homonyme.
EXCEPTIONS: dict[tuple[str, str], str] = {
    ("CommunauteInterfaceTest.kt", "avis"): "l'identifiant de la rubrique « avis » de la Communauté, pas le repère "
                                             "de l'avis éphémère (REPERE_AVIS)",
    ("AProposTest.kt", "avis"): "la clé `avis` de la réponse servie GET /config/legal/{cle} (#752)",
    ("PagesLegalesInterfaceTest.kt", "avis"): "la clé `avis` de la réponse servie GET /config/legal/{cle} (#752)",
}


def declares(textes: dict[str, str]) -> dict[str, str]:
    """La chaîne → le nom de la constante qui la déclare."""
    sortie = {}
    for texte in textes.values():
        for objet, corps in OBJET.findall(texte):
            sortie.update({valeur: f"{objet}.{nom}" for nom, valeur in CONSTANTE.findall(corps)})
        sortie.update({valeur: nom for nom, valeur in REPERE_SEUL.findall(texte)})
    return sortie


def refus(livres: dict[str, str], tests: dict[str, str], servies: set | None = None) -> list[str]:
    servies = set() if servies is None else servies
    sortie = []
    for chemin, texte in livres.items():
        for numero, ligne in enumerate(texte.splitlines(), 1):
            if LITTERAL.search(ligne):
                sortie.append(f"{chemin}:{numero} : repère écrit en littéral — le déclarer dans l'objet du menu (#536)")
    cherches = {v for texte in tests.values() for v in CHERCHE.findall(texte)}
    for chemin, texte in livres.items():
        for numero, ligne in enumerate(texte.splitlines(), 1):
            if DECLARATION.search(ligne):
                continue
            for valeur in re.findall(r'"([^"$]+)"', ligne):
                if valeur in cherches:
                    sortie.append(f"{chemin}:{numero} : repère « {valeur} » écrit en littéral — le déclarer dans l'objet du menu (#536)")
    connus = declares(livres)
    for chemin, texte in tests.items():
        for numero, ligne in enumerate(texte.splitlines(), 1):
            for valeur in re.findall(r'"([^"$]+)"', ligne):
                if valeur not in connus or connus[valeur].rsplit(".", 1)[-1] in ligne:
                    continue
                cle = (chemin.rsplit("/", 1)[-1], valeur)
                if cle in EXCEPTIONS:
                    servies.add(cle)
                    continue
                sortie.append(f"{chemin}:{numero} : « {valeur} » recopié — citer {connus[valeur]} (#536)")
    return sortie


def lire(racine: pathlib.Path, ensembles: tuple[str, ...]) -> dict[str, str]:
    fichiers = [f for m in MODULES for e in ensembles for f in sorted((racine / m / "src" / e).rglob("*.kt"))]
    return {f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8") for f in fichiers}


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    livres = lire(racine, ("main",))
    tests = lire(racine, TESTS)
    tests.update({f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8")
                  for f in sorted((racine / "tests-interface-communs").rglob("*.kt"))})
    if not livres or not tests or not declares(livres):
        return 2, ["❓ INCONNU : aucun code, aucun test ou aucun repère déclaré lu"]
    servies: set = set()
    erreurs = refus(livres, tests, servies)
    erreurs += [f"l'exception {c} ne sert plus — la retirer" for c in EXCEPTIONS if c not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    objet = 'object ReperesCloche {\n    const val MODIFIER = "notifications.modifier"\n    fun ligne(id: Int) = "notification.$id"\n}\n'
    cas = {
        "litteral": ({"a.kt": 'Modifier.testTag("notifications.modifier")'}, {}, 1),
        "litteral_parametre": ({"a.kt": 'Modifier.testTag("pieces.photo.$rang")'}, {}, 1),
        "constante": ({"a.kt": objet + "Modifier.testTag(ReperesCloche.MODIFIER)"}, {}, 0),
        "concatenation": ({"a.kt": 'Modifier.testTag("$repere.gestes")'}, {}, 0),
        "copie_en_test": ({"a.kt": objet}, {"t.kt": 'toucher("notifications.modifier")'}, 1),
        "citee_en_test": ({"a.kt": objet}, {"t.kt": "toucher(ReperesCloche.MODIFIER)"}, 0),
        "repere_seul": ({"a.kt": 'const val REPERE_AVIS = "avis"'}, {"t.kt": 'attendreTag("avis")'}, 1),
        "epinglee": ({"a.kt": objet}, {"t.kt": 'assertEquals("notifications.modifier", ReperesCloche.MODIFIER)'}, 0),
        "parametre": ({"a.kt": 'LigneAction(titre, "profil.motDePasse")'}, {"t.kt": 'toucherTag("profil.motDePasse")'}, 1),
        "parametre_declare": ({"a.kt": 'object ReperesProfil {\n    const val MOT_DE_PASSE = "profil.motDePasse"\n}\nLigneAction(titre, ReperesProfil.MOT_DE_PASSE)'},
                              {"t.kt": "toucherTag(ReperesProfil.MOT_DE_PASSE)"}, 0),
        "cle_json": ({"a.kt": 'champ("etat")'}, {"t.kt": 'el("etat")'}, 0),
        "autre_chaine": ({"a.kt": objet}, {"t.kt": 'assertEquals("notifications", x)'}, 0),
    }
    for nom, (livres, tests, attendu) in cas.items():
        trouve = len(refus(livres, tests))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_reperes --autotest : un repère littéral dans le code, ou recopié dans un test, est refusé")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ repères : déclarés une fois, cités par le code et les tests"))
