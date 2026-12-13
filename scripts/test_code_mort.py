#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Ce que le code livré déclare, le code livré le nomme (#540, `standards/02` §5).

`python3 -I scripts/test_code_mort.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas).

Ce juge refuse, dans le Kotlin de `src/main` (téléphone, montre, code partagé), une déclaration
non privée (`fun`, `val`, `var`, `class`, `object`, `interface`) dont le nom n'apparaît nulle
part ailleurs dans ce même code livré, ni dans un manifeste, ni dans un générateur du build.
Elle ne sert alors que les tests, ou plus rien : une doublure de test vit dans les sources de
`debug` (`ResidenceSimulee`, `SessionsGardeesEnMemoire`), que les tests JVM et d'interface
lisent tous deux ; une aide « pour les tests » qui n'est appelée nulle part se retire.

Le juge compte les NOMS, hors commentaires : un nom porté par deux déclarations est vivant pour les deux, et une
surcharge (`override`) ou un `@Composable` sont laissés à Kotlin. Restent permises les
EXCEPTIONS ci-dessous, chacune avec sa raison ; une exception qui ne sert plus est refusée.
Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import collections
import pathlib
import re
import sys
import tempfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
PORTEE = ("app/src/main", "montre/src/main", "partage/src/main", "partage-android/src/main")
#: Ce qui nomme du code livré sans être du Kotlin : les manifestes (services, activités) et les
#: générateurs du build (`GroupeDeSuivi` des tables, par exemple).
AUSSI_LUS = ("*/src/main/AndroidManifest.xml", "scripts/generer_*.py")

#: Un nom de déclaration lu par un code généré qui ne l'écrit pas en toutes lettres.
GENERES = re.compile(r"^Inscription\w+$")   # les menus, listés par scripts/generer_registre.py

#: nom → raison : une déclaration livrée que seuls les tests lisent, voulue.
EXCEPTIONS: dict[str, str] = {
    "poidsTotal": "le poids gardé par le cache des photos : sa borne se prouve par lui (PhotosEnMemoireTest)",
    "idsRequis": "les `id` du site dont l'app dépend, confrontés à la copie embarquée (PagesVitrineTest)",
    "sertLeLogiciel": "la porte LOGICIELLE d'une nouveauté que le contrat ne date pas : aucune ne reste depuis le "
                      "plancher v3.149.3 (#471), CLAUDE.md la prescrit pour la prochaine (InstallationTest)",
}

DECLARATION = re.compile(
    r"^\s*(?:(?:public|internal|protected|open|abstract|sealed|data|inline|suspend|const|lateinit|operator|"
    r"infix|tailrec|enum|value|annotation|fun interface)\s+)*(fun|val|var|class|object|interface)\s+"
    r"(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)"
)
ECARTEE = re.compile(r"^\s*(?:@\w+\s+)*(?:private|override)\b")
MOT = re.compile(r"\b[A-Za-z_]\w*\b")
COMMENTAIRE = re.compile(r"^\s*(//|/\*|\*)")


def code(texte: str) -> str:
    """Le texte sans ses commentaires : un nom cité dans une KDoc ne le fait pas vivre."""
    return "\n".join("" if COMMENTAIRE.match(l) else l.split(" // ", 1)[0] for l in texte.splitlines())


def refus(textes: dict[str, str], autres: list[str], servies: set[str]) -> list[str]:
    """Les déclarations jamais nommées ailleurs. PURE (hors `servies`)."""
    mots = collections.Counter()
    for t in textes.values():
        mots.update(MOT.findall(code(t)))
    for t in autres:
        mots.update(MOT.findall(t))
    sortie = []
    for chemin, texte in textes.items():
        precedente = ""
        for numero, ligne in enumerate(texte.splitlines(), 1):
            m = DECLARATION.match(ligne)
            ecartee = ECARTEE.match(ligne) or "@Composable" in precedente or "@Composable" in ligne
            precedente = ligne
            if not m or ecartee or mots[m.group(2)] > 1:
                continue
            nom = m.group(2)
            if GENERES.match(nom):
                continue
            if nom in EXCEPTIONS:
                servies.add(nom)
                continue
            sortie.append(f"{chemin}:{numero} : « {m.group(1)} {nom} » n'est nommé nulle part dans le code livré — "
                          "le retirer, ou déplacer la doublure dans les sources de debug (#540)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for p in PORTEE for f in sorted((racine / p).rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin lu"]
    textes = {f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8") for f in fichiers}
    autres = [f.read_text(encoding="utf-8") for motif in AUSSI_LUS for f in sorted(racine.glob(motif))]
    servies: set[str] = set()
    erreurs = refus(textes, autres, servies)
    erreurs += [f"l'exception « {n} » ne sert plus — la retirer" for n in EXCEPTIONS if n not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    cas = {
        "mort": ({"a.kt": "fun lire() = 1\nfun aide() = 2", "b.kt": "private val y = lire()"}, [], 1),
        "vivant": ({"a.kt": "fun lire() = 1", "b.kt": "private val y = lire()"}, [], 0),
        "prive": ({"a.kt": "private fun aide() = 2"}, [], 0),
        "surcharge": ({"a.kt": "override fun toString() = \"\""}, [], 0),
        "composable": ({"a.kt": "@Composable\nfun Ecran() {}"}, [], 0),
        "doublure": ({"a.kt": "class SessionsEnMemoire : Sessions"}, [], 1),
        "manifeste": ({"a.kt": "class ReceptionLiaison : Service()"}, ['android:name=".ReceptionLiaison"'], 0),
        "genere": ({"a.kt": "object InscriptionFil : InscriptionDeMenu"}, [], 0),
        "cite_en_kdoc": ({"a.kt": "/** Voir [aide]. */\nfun aide() = 2"}, [], 1),
        "constante": ({"a.kt": "object R {\n    const val FEUILLE_ENREGISTRER = \"x\"\n}\nprivate val a = R"}, [], 1),
    }
    for nom, (textes, autres, attendu) in cas.items():
        trouve = len(refus(textes, autres, set()))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_code_mort --autotest : une déclaration livrée que rien ne nomme est refusée, privées, surcharges, "
          "composables, manifeste et registre passent")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(RACINE)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print("✅ code mort : chaque déclaration livrée est nommée par le code livré")
    return code


if __name__ == "__main__":
    sys.exit(main())
