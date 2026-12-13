#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Une fonction des scripts s'écrit une fois (#533, `standards/02` §1).

`python3 -I scripts/test_clones_scripts.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas).

Refuse deux fonctions de `scripts/*.py`, dans deux fichiers, de SEUIL lignes ou plus, dont les
corps sont identiques une fois normalisés (arbre syntaxique, noms et chaînes effacés : ce qui ne
diffère que par un nom de fichier ou un libellé est la même conduite). La conduite commune va dans
un module voisin — `tables_communes.lancer` pour les générateurs, `juges_communs` pour les juges.
Un jumeau voulu se déclare dans EXCEPTIONS, avec sa raison ; une exception qui ne sert plus est
refusée. Zéro fichier ou zéro fonction lue : INCONNU (sortie 2), jamais conforme.

Le seuil est celui du ticket : plus bas, des tests qui ne diffèrent que par leurs données
(`test_le_plancher_se_genere`) se ressembleraient.
"""

from __future__ import annotations

import ast
import collections
import io
import pathlib
import sys
import tempfile
from contextlib import redirect_stderr, redirect_stdout

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
SEUIL = 8
#: les fonctions jumelles voulues (« fichier:fonction », triées) → pourquoi.
EXCEPTIONS: dict[tuple[str, ...], str] = {}


class _Effacer(ast.NodeTransformer):
    def visit_Name(self, n: ast.Name) -> ast.AST:
        return ast.copy_location(ast.Name(id="_", ctx=n.ctx), n)

    def visit_arg(self, n: ast.arg) -> ast.AST:
        n.arg, n.annotation = "_", None
        return n

    def visit_Constant(self, n: ast.Constant) -> ast.AST:
        return ast.copy_location(ast.Constant(value="_" if isinstance(n.value, str) else n.value), n)


def empreintes(textes: dict[str, str]) -> dict[str, list[str]]:
    """Le corps normalisé → les « fichier:fonction » qui l'ont, pour chaque fonction de SEUIL lignes."""
    groupes: dict[str, list[str]] = collections.defaultdict(list)
    for nom, texte in textes.items():
        for n in ast.walk(ast.parse(texte)):
            if isinstance(n, (ast.FunctionDef, ast.AsyncFunctionDef)) and n.end_lineno - n.lineno + 1 >= SEUIL:
                corps = ast.Module(body=[_Effacer().visit(ast.parse(ast.unparse(i)).body[0]) for i in n.body], type_ignores=[])
                groupes[ast.dump(corps)].append(f"{nom}:{n.name}")
    return groupes


def refus(textes: dict[str, str], servies: set | None = None) -> list[str]:
    servies = set() if servies is None else servies
    sortie = []
    for membres in empreintes(textes).values():
        if len({m.split(":")[0] for m in membres}) < 2:
            continue
        cle = tuple(sorted(membres))
        if cle in EXCEPTIONS:
            servies.add(cle)
            continue
        sortie.append(f"{len(membres)} fonctions de même corps : {', '.join(cle)} — la conduite commune dans un module voisin (#533)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    textes = {f.name: f.read_text(encoding="utf-8") for f in sorted((racine / "scripts").glob("*.py"))}
    if not textes or not empreintes(textes):
        return 2, ["❓ INCONNU : aucun script ou aucune fonction lue"]
    servies: set = set()
    erreurs = refus(textes, servies)
    erreurs += [f"l'exception {c} ne sert plus — la retirer" for c in EXCEPTIONS if c not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    corps = "    if len(argv) != 3:\n        return 2\n    a = lire(argv[1])\n    b = ecrire(a)\n    c = b + 1\n    d = c * 2\n    return d\n"
    court = "    a = lire(x)\n    return a\n"
    cas = {
        "jumeaux": ({"a.py": f"def main(argv):\n{corps}", "b.py": f"def lancer(argv):\n{corps.replace('lire', 'charger')}"}, 1),
        "meme_fichier": ({"a.py": f"def un(argv):\n{corps}\ndef deux(argv):\n{corps}"}, 0),
        "courts": ({"a.py": f"def un(x):\n{court}", "b.py": f"def deux(x):\n{court}"}, 0),
        "differents": ({"a.py": f"def un(argv):\n{corps}", "b.py": f"def deux(argv):\n{corps.replace('c * 2', 'c - 2')}"}, 0),
    }
    for nom, (textes, attendu) in cas.items():
        trouve = len(refus(textes))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    # la conduite commune rend le code du verdict, le refus et l'INCONNU compris
    for code in (0, 1, 2):
        with redirect_stdout(io.StringIO()), redirect_stderr(io.StringIO()):
            assert conduire(lambda: None, lambda r: (code, ["x"] if code else []), RACINE, "ok") == code
    print("✅ test_clones_scripts --autotest : deux fonctions de même corps dans deux scripts sont refusées")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, f"✅ scripts : aucune fonction de {SEUIL} lignes ou plus écrite deux fois"))
