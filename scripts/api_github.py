# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Lire l'API de GitHub depuis un job de la CI (#755) : une réponse illisible lève une exception, que
l'appelant traduit en INCONNU — jamais en « rien trouvé »."""

from __future__ import annotations

import json
import subprocess
from collections.abc import Mapping

#: Tout ce qu'une lecture peut lever, corps inattendu compris.
ILLISIBLE = (OSError, ValueError, KeyError, TypeError, AttributeError, subprocess.SubprocessError)


def lire(chemin: str, env: Mapping[str, str] | None = None) -> dict:
    r = subprocess.run(["gh", "api", chemin], capture_output=True, text=True, timeout=60, env=env)
    if r.returncode:
        raise OSError(r.stderr.strip()[:200] or f"gh api : sortie {r.returncode}")
    return json.loads(r.stdout)
