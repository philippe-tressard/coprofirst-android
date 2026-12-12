#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les constantes d'une étiquette `CONSTANTES` n'AJOUTENT rien qu'à celles du plancher (#497).

`constantes-clients.json` se compile au build ; l'étiquette `CONSTANTES` de `contrat/plancher.env`
le fait venir d'une release plus récente que le plancher. Une constante du plancher changée ou
retirée serait appliquée par l'app à une installation qui sert encore l'ancienne : refusée (1).
Une constante ajoutée passe (l'app la lit derrière sa porte de version s'il le faut). Pièce
illisible : INCONNU (2), jamais conforme. Joué par `scripts/importer-contrat.sh`.

Usage : constantes_ajoutees.py <constantes du plancher> <constantes de l'étiquette>
        constantes_ajoutees.py --autotest
"""

from __future__ import annotations

import json
import sys


def ecarts(plancher: dict, etiquette: dict) -> list[str]:
    """Les constantes du plancher que l'étiquette change ou retire (sur leur `valeur`)."""
    return [f"{nom} : {'retirée' if nom not in etiquette else 'changée'}"
            for nom, c in plancher.items() if nom not in etiquette or etiquette[nom].get("valeur") != c.get("valeur")]


def principal(argv: list[str]) -> int:
    if len(argv) != 2:
        print(__doc__.strip().splitlines()[-2], file=sys.stderr)
        return 2
    try:
        plancher, etiquette = (json.load(open(f, encoding="utf-8"))["constantes"] for f in argv)
    except (OSError, ValueError, KeyError, TypeError) as e:
        print(f"❓ INCONNU : constantes illisibles ({e})", file=sys.stderr)
        return 2
    fautes = ecarts(plancher, etiquette)
    for faute in fautes:
        print(f"❌ CONSTANTES : {faute} par rapport au plancher — monter le plancher, ou vider CONSTANTES", file=sys.stderr)
    return 1 if fautes else 0


def autotest() -> int:
    a = {"x": {"valeur": 1}, "y": {"valeur": [1, 2], "quoi": "q"}}
    cas = {
        "identiques": (a, a, 0),
        "ajout": (a, {**a, "z": {"valeur": 3}}, 0),
        "description changée seule": (a, {**a, "y": {"valeur": [1, 2], "quoi": "autre"}}, 0),
        "valeur changée": (a, {**a, "x": {"valeur": 2}}, 1),
        "retirée": (a, {"x": {"valeur": 1}}, 1),
    }
    rates = [nom for nom, (p, e, attendu) in cas.items() if len(ecarts(p, e)) != attendu]
    print("✅ constantes_ajoutees : autotest" if not rates else f"❌ constantes_ajoutees : {rates}")
    return 0 if not rates else 1


if __name__ == "__main__":
    sys.exit(autotest() if sys.argv[1:] == ["--autotest"] else principal(sys.argv[1:]))
