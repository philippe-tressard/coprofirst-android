# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'empreinte d'une fonction Python, écrite une fois (#533, #534) : son corps, arbre syntaxique
normalisé — noms, chaînes et f-chaînes effacés, docstring retirée —, pour que deux fonctions qui ne
diffèrent que par un nom, un libellé ou un message aient la même. Le juge des clones
(`test_clones_scripts.py`) la compare entre deux scripts ; la concordance (`jumeaux_ios.py`), entre
un script et son jumeau de l'iOS.
"""

from __future__ import annotations

import ast


class _Effacer(ast.NodeTransformer):
    def visit_Name(self, n: ast.Name) -> ast.AST:
        return ast.copy_location(ast.Name(id="_", ctx=n.ctx), n)

    def visit_arg(self, n: ast.arg) -> ast.AST:
        n.arg, n.annotation = "_", None
        return n

    def visit_Constant(self, n: ast.Constant) -> ast.AST:
        return ast.copy_location(ast.Constant(value="_" if isinstance(n.value, str) else n.value), n)

    def visit_JoinedStr(self, n: ast.JoinedStr) -> ast.AST:
        return ast.copy_location(ast.Constant(value="_"), n)


def empreinte(fonction: ast.FunctionDef | ast.AsyncFunctionDef) -> str:
    corps = fonction.body
    if corps and isinstance(corps[0], ast.Expr) and isinstance(corps[0].value, ast.Constant) and len(corps) > 1:
        corps = corps[1:]
    return ast.dump(ast.Module(body=[_Effacer().visit(ast.parse(ast.unparse(i)).body[0]) for i in corps], type_ignores=[]))


def fonctions(texte: str) -> list[ast.FunctionDef | ast.AsyncFunctionDef]:
    """Toutes les fonctions du texte, méthodes et fonctions imbriquées comprises."""
    return [n for n in ast.walk(ast.parse(texte)) if isinstance(n, (ast.FunctionDef, ast.AsyncFunctionDef))]
