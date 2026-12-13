#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Aucune ligne de script de plus de 200 caractères (#535).

`python3 -I scripts/test_lignes_scripts.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas zéro). Une ligne de 226 caractères est une façon de tenir sous le plafond des 500 lignes
(`standards/02` §6) : un motif trop long se construit en deux affectations, une commande se replie
(`\\`). Sont jugés les scripts suivis : `scripts/*.sh`, `scripts/*.py`, `.githooks/`. Les
caractères se comptent, pas les octets : une lettre accentuée vaut un.
"""
from __future__ import annotations

import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire, suivis  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
PLAFOND = 200
SCRIPTS = re.compile(r"^(scripts/[^/]+\.(sh|py)|\.githooks/[^/]+)$")


def trop_longues(texte: str) -> list[tuple[int, int]]:
    """Les lignes de plus de PLAFOND caractères : (numéro, longueur)."""
    return [(i, len(l)) for i, l in enumerate(texte.splitlines(), 1) if len(l) > PLAFOND]


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    scripts = [f for f in suivis(racine) if SCRIPTS.match(f) and (racine / f).is_file()]
    if not scripts:
        return 2, ["❓ INCONNU : aucun script suivi sous scripts/ ni .githooks/"]
    refus = [f"{f}:{n} : {lg} caractères (> {PLAFOND}) — replier la ligne, ou construire le motif en deux"
             for f in scripts for n, lg in trop_longues((racine / f).read_text(encoding="utf-8"))]
    return (1 if refus else 0), refus


def autotest() -> None:
    assert trop_longues("a" * PLAFOND) == []
    assert trop_longues("x\n" + "é" * (PLAFOND + 1)) == [(2, PLAFOND + 1)]
    assert SCRIPTS.match("scripts/verifier-depot.sh") and SCRIPTS.match(".githooks/pre-commit")
    assert not SCRIPTS.match("scripts/sous/dossier.py") and not SCRIPTS.match("app/build.gradle.kts")
    print("✅ test_lignes_scripts --autotest : une ligne de 201 caractères est refusée, de 200 admise")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, f"✅ scripts : aucune ligne de plus de {PLAFOND} caractères"))
