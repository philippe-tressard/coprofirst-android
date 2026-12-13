# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Ce que les juges `scripts/test_*.py` partagent, écrit une fois (#533) : leur conduite
(`conduire` : l'autotest, puis le verdict sur le dépôt) et la liste des fichiers suivis par git
(`suivis`). Un juge l'importe après `sys.path.insert` de son dossier (`python3 -I` n'y regarde pas).
"""

from __future__ import annotations

import pathlib
import subprocess
import sys
from typing import Callable


def conduire(autotest: Callable[[], object], juger: Callable[[pathlib.Path], tuple[int, list[str]]],
             racine: pathlib.Path, conforme: str) -> int:
    """L'autotest d'abord (une assertion qui tombe arrête tout), seul avec `--autotest` ; puis le
    verdict : 0 conforme (`conforme` imprimé), 1 refus (chacun préfixé ❌), 2 INCONNU."""
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(racine)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print(conforme)
    return code


def suivis(racine: pathlib.Path) -> list[str]:
    """Les fichiers que git suit ; aucun : INCONNU, jamais une liste vide lue comme conforme."""
    sortie = subprocess.run(["git", "ls-files", "--cached"], cwd=racine, capture_output=True,
                            text=True, check=True).stdout.splitlines()
    if not sortie:
        raise AssertionError("INCONNU : git ne connaît aucun fichier")
    return sortie
