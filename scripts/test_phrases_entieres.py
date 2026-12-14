#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Une phrase s'écrit en UNE ressource, jamais recollée de deux morceaux (#565).

`python3 -I scripts/test_phrases_entieres.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas).

Le site a remplacé ses morceaux de phrase par des phrases entières à variable (coprofirst#3422,
tables 1.27.0 : « {visites} dont l'échéance est dépassée : »). Un morceau ne se traduit pas : l'ordre
des mots change d'une langue à l'autre, et l'anglais d'un morceau n'existe plus au catalogue du site.
Ce juge refuse, dans le Kotlin de `src/main` (téléphone, montre, code partagé), deux ressources
traduites (`stringResource`, `pluralStringResource`, `getString`, `getQuantityString`) collées par
une espace (`… + " " + stringResource(…)`), sur une ligne ou deux, quand la première n'est pas une phrase
finie : son texte français (`values/`) ne s'achève pas par « . », « ! », « ? » ou « … ». Deux phrases
entières côte à côte passent, comme une liste jointe par un séparateur (`Separateur.point`, « · »). Une
ressource choisie par un `if` est une phrase finie si TOUS ses choix le sont.

Limite déclarée : une colle passée par une variable (`val a = stringResource(…)` puis `a + " " + …`) ou
un gabarit (`"$a $b"`) échappe à ce juge ; la relecture et le contrôle visuel en anglais font le reste.

Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
PORTEE = ("app/src/main", "montre/src/main", "partage/src/main", "partage-android/src/main")
RESSOURCE = r"\b(?:stringResource|pluralStringResource|getString|getQuantityString)\("
COLLE = re.compile(rf'\)\s*\+\s*" "\s*\+\s*(?:[\w.]+\.)?{RESSOURCE}')
AVANT = re.compile(RESSOURCE)
COMMENTAIRE = re.compile(r"^\s*(//|\*|/\*)")
NOM = re.compile(r"\bR\.(?:string|plurals)\.(\w+)")
RESSOURCES_FR = ("app/src/main/res/values", "montre/src/main/res/values", "partage-android/src/main/res/values")
FIN_DE_PHRASE = (".", "!", "?", "…")


def textes_fr(racine: pathlib.Path) -> dict[str, str]:
    """Le texte français de chaque ressource ; un pluriel, par sa forme `other`."""
    textes = {}
    for dossier in RESSOURCES_FR:
        for f in sorted((racine / dossier).glob("*.xml")):
            xml = f.read_text(encoding="utf-8")
            textes.update(re.findall(r'<string name="(\w+)"[^>]*>(.*?)</string>', xml, re.S))
            textes.update(re.findall(r'<plurals name="(\w+)"[^>]*>.*?<item quantity="other">(.*?)</item>', xml, re.S))
    return textes


def refus(chemin: str, texte: str, textes: dict[str, str]) -> list[str]:
    code = "\n".join("" if COMMENTAIRE.match(ligne) else ligne.split(" // ", 1)[0] for ligne in texte.splitlines())
    sortie = []
    for m in COLLE.finditer(code):
        debut = code.rfind("\n", 0, max(code.rfind("\n", 0, m.start()), 0)) + 1  # la ligne de la colle et la précédente
        noms = NOM.findall(code, debut, m.start())
        appels = list(AVANT.finditer(code, debut, m.start()))  # la ressource de gauche : ses noms, tous, se jugent
        gauche = NOM.findall(code, appels[-1].start(), m.start()) if appels else noms
        finie = bool(gauche) and all(textes.get(n, "").strip().endswith(FIN_DE_PHRASE) for n in gauche)
        if AVANT.search(code, debut, m.start()) and not finie:
            numero = code.count("\n", 0, m.start()) + 1
            sortie.append(f"{chemin}:{numero} : deux ressources collées par une espace — une phrase s'écrit en une clé, "
                          "le mot variable en paramètre (#565, comme le site, coprofirst#3422)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for p in PORTEE for f in sorted((racine / p).rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin lu"]
    textes = textes_fr(racine)
    if not textes:
        return 2, ["❓ INCONNU : aucune ressource française lue"]
    erreurs = []
    for f in fichiers:
        erreurs += refus(f.relative_to(racine).as_posix(), f.read_text(encoding="utf-8"), textes)
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    cas = {
        "deux lignes": ('Text(\n    "⚠️ " + pluralStringResource(R.plurals.a, n, n) + " " +\n'
                        '        stringResource(R.string.b),\n)', 1),
        "une ligne": ('val t = stringResource(R.string.a) + " " + stringResource(R.string.b)', 1),
        "contexte": ('val t = contexte.getString(R.string.a) + " " + contexte.getQuantityString(R.plurals.b, n, n)', 1),
        "phrase entière": ('Text("⚠️ " + pluralStringResource(R.plurals.ab, n, n))', 0),
        "liste jointe": ('listOf(stringResource(R.string.a), stringResource(R.string.b)).joinToString(Separateur.point)', 0),
        "séparateur": ('stringResource(R.string.a) + Separateur.point + stringResource(R.string.b)', 0),
        "texte servi": ('stringResource(R.string.a) + " " + element.titre', 0),
        "commentaire": ('// stringResource(R.string.a) + " " + stringResource(R.string.b)', 0),
        "deux phrases": ('val t = stringResource(R.string.finie) + " " + stringResource(R.string.b)', 0),
        "if morceau": ('val t = stringResource(if (x) R.string.a else R.string.finie) + " " + stringResource(R.string.b)', 1),
        "if contexte": ('val t = c.getString(if (x) R.string.a else R.string.finie) + " " + c.getString(R.string.b)', 1),
        "if phrases": ('val t = stringResource(if (x) R.string.finie else R.string.finie) + " " + stringResource(R.string.b)', 0),
        "pluriel morceau": ('val t = pluralStringResource(R.plurals.n, n, n) + " " + stringResource(R.string.b)', 1),
    }
    textes = {"a": "dont", "b": "l'échéance :", "finie": "Les photos s'ajoutent depuis le site.", "n": "%1$d visites"}
    for nom, (texte, attendu) in cas.items():
        trouve = len(refus("x.kt", texte, textes))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_phrases_entieres --autotest : deux ressources collées par une espace refusées, listes et séparateurs permis")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ phrases entières : aucune phrase recollée de deux ressources"))
