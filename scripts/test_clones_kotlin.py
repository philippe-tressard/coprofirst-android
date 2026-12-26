#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le code Kotlin livré ne se recopie pas : un plafond décroissant de clones (#541, `standards/02` §1).

`python3 -I scripts/test_clones_kotlin.py` (joué par verifier-depot.sh ; `--autotest` seul
pour les cas).

Le code livré (`src/main` des modules) se lit en jetons, chaque identifiant, chaîne et nombre
effacé : un bloc recopié puis renommé reste le même. Les lignes de table (`TABLE`) ne comptent pas. Le VOLUME est le nombre de fenêtres de
`FENETRE` jetons qu'on retrouve ailleurs (un autre fichier, ou plus loin dans le même). Il ne
dépasse pas `PLAFOND` — un clone ajouté le fait monter, et se factorise — et il le vaut : une
factorisation le fait baisser, et le plafond descend avec elle dans le même lot (jamais une
tolérance ouverte, `standards/05` §2). Deux appels d'un même porteur se ressemblent aussi :
c'est pourquoi la mesure est un volume borné, pas un refus par paire. Zéro fichier lu :
INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import collections
import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
MODULES = ("app", "montre", "partage", "partage-android")
FENETRE = 70
#: Le volume mesuré après #541, puis #530 et #531 ; il ne fait que descendre.
PLAFOND = 518
MONTRES = 8

MOTS = frozenset(
    "package import class interface object fun val var if else when for while do return try catch finally throw "
    "is in as null true false this super private internal public protected override open abstract sealed data "
    "enum companion const suspend inline lateinit by get set where typealias init constructor".split()
)
#: Une ligne de table — une constante ou une fonction d'une ligne qui rend un littéral (les objets de repères), une paire de littéraux :
#: une liste de déclarations de même forme n'est pas un bloc recopié.
TABLE = re.compile(r'^(?:(?:private |internal )?const val \w+(?:: \w+)? = .+|fun \w+\(\w+: \w+\) = "[^"]*"|"[^"]*" to "[^"]*",?)$')
JETON = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)\'|\d+(?:\.\d+)?[fFL]?|[A-Za-z_]\w*'
                   r"|==|!=|<=|>=|->|\?\.|\?:|&&|\|\||::|\.\.|[^\s\w]")


def jetons(texte: str) -> list[tuple[int, str]]:
    """Les jetons d'un fichier et leur ligne, sans commentaires ni imports ; noms et littéraux effacés."""
    texte = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), texte, flags=re.S)
    sortie = []
    for numero, ligne in enumerate(texte.splitlines(), 1):
        nette = ligne.strip()
        if nette.startswith(("//", "import ", "package ")) or TABLE.match(nette):
            continue
        for j in JETON.findall(re.sub(r"//.*$", "", nette)):
            if j[0] in "\"'":
                j = "L"
            elif j[0].isdigit():
                j = "0"
            elif (j[0].isalpha() or j[0] == "_") and j not in MOTS:
                j = "I"
            sortie.append((numero, j))
    return sortie


def volume(textes: dict[str, str], fenetre: int = FENETRE) -> tuple[int, list[str]]:
    """Le nombre de fenêtres retrouvées ailleurs, et les plus grands clones (fichier:ligne ⇄ fichier:ligne)."""
    lieux: dict[tuple[str, ...], list[tuple[str, int, int]]] = collections.defaultdict(list)
    for chemin, texte in textes.items():
        js = jetons(texte)
        cles = [j for _, j in js]
        for k in range(len(js) - fenetre + 1):
            lieux[tuple(cles[k:k + fenetre])].append((chemin, k, js[k][0]))
    total = 0
    paires: collections.Counter[tuple[str, str]] = collections.Counter()
    for occurrences in lieux.values():
        premier = occurrences[0]
        for autre in occurrences[1:]:
            if autre[0] == premier[0] and autre[1] - premier[1] < fenetre:
                continue
            total += 1
            paires[(f"{premier[0]}:{premier[2]}", f"{autre[0]}:{autre[2]}")] += 1
    # Une paire de clones se dit par son premier couple de lignes : les fenêtres suivantes la prolongent.
    vus: dict[tuple[str, str], int] = {}
    for (a, b), n in paires.items():
        cle = (a.rsplit(":", 1)[0], b.rsplit(":", 1)[0])
        vus[cle] = vus.get(cle, 0) + n
    exemples = {}
    for (a, b) in paires:
        exemples.setdefault((a.rsplit(":", 1)[0], b.rsplit(":", 1)[0]), f"{a} ⇄ {b}")
    plus_grands = sorted(vus, key=lambda c: -vus[c])[:MONTRES]
    return total, [f"{vus[c]} fenêtres : {exemples[c]}" for c in plus_grands]


def juger(racine: pathlib.Path, plafond: int = PLAFOND) -> tuple[int, list[str]]:
    fichiers = [f for m in MODULES for f in sorted((racine / m / "src" / "main").rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin livré lu"]
    textes = {f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8") for f in fichiers}
    mesure, clones = volume(textes)
    if mesure > plafond:
        return 1, [f"clones Kotlin : {mesure} fenêtres de {FENETRE} jetons recopiées, plafond {plafond} — "
                   "factoriser le bloc ajouté (`standards/02`) ; les plus grands :"] + [f"  {c}" for c in clones]
    if mesure < plafond:
        return 1, [f"clones Kotlin : {mesure} fenêtres, sous le plafond {plafond} — baisser PLAFOND à {mesure} "
                   "dans scripts/test_clones_kotlin.py"]
    return 0, []


def autotest() -> None:
    corps = ("fun {n}(a: Int, b: String): String {{\n    val x = a + 1\n    if (x > 2) return b.trim()\n"
             "    val y = listOf(a, x, 3).map {{ it * 2 }}.filter {{ it > 0 }}\n"
             "    return y.joinToString(\", \") + b.uppercase() + \"{t}\"\n}}\n")
    autre = "class Rien(val a: Int) {\n    override fun toString() = \"r$a\"\n}\n"
    cas = {
        "seul": ({"A.kt": corps.format(n="f", t="x")}, False),
        "recopie_renommee": ({"A.kt": corps.format(n="f", t="x"), "B.kt": corps.format(n="g", t="autre")}, True),
        "meme_fichier": ({"A.kt": corps.format(n="f", t="x") + corps.format(n="g", t="y")}, True),
        "different": ({"A.kt": corps.format(n="f", t="x"), "B.kt": autre}, False),
        "table": ({"A.kt": "".join(f'    const val R{i} = "a.{i}"\n' for i in range(40)),
                   "B.kt": "".join(f'    fun r{i}(id: Int) = "b.$id.{i}"\n' for i in range(40))}, False),
        "paires": ({"A.kt": "".join(f'    "a.{i}" to "x{i}",\n' for i in range(40)),
                    "B.kt": "".join(f'    "b.{i}" to "y{i}",\n' for i in range(40))}, False),
        "commentaire": ({"A.kt": corps.format(n="f", t="x"), "B.kt": "/*\n" + corps.format(n="g", t="y") + "*/\n"}, False),
    }
    for nom, (textes, clone) in cas.items():
        trouve = volume(textes, fenetre=30)[0] > 0
        assert trouve == clone, f"autotest {nom} : clone {trouve}, {clone} attendu"
    with tempfile.TemporaryDirectory() as d:
        racine = pathlib.Path(d)
        assert juger(racine)[0] == 2, "un juge qui ne lit rien ne prouve rien"
        (racine / "app/src/main").mkdir(parents=True)
        (racine / "app/src/main/A.kt").write_text(corps.format(n="f", t="x"), encoding="utf-8")
        assert juger(racine, plafond=0)[0] == 0, "sans clone, au plafond 0 : conforme"
        assert juger(racine, plafond=3)[0] == 1, "un plafond resté au-dessus de la mesure est refusé"
    print("✅ test_clones_kotlin --autotest : un bloc recopié, même renommé, compte ; un code distinct ou "
          "commenté non ; un plafond trop haut est refusé")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE,
                      f"✅ clones Kotlin : {PLAFOND} fenêtres de {FENETRE} jetons recopiées, au plafond (décroissant)"))
