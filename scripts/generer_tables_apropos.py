#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les textes du pied de page du site, pour « À propos » (#27), générés au build depuis
`contrat/tables-clients.json` — comme l'iOS (`TextesDuPied`, `scripts/generateurs/a_propos.py`) :

- le logiciel, sa licence et son dépôt (`plateforme`, `plateforme.ts`) ;
- le libellé et l'infobulle de chaque lien du pied (`elementsPied`, `piedDePage.ts`) ;
- les clés de GET /config qui règlent la mention (`clesPied`, `CLES_PIED`).

Une table qui change de forme : la génération s'arrête.

Usage : generer_tables_apropos.py <tables-clients.json> <dossier de sortie>
"""

from __future__ import annotations

import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_tables import SELON, TableInattendue, chaine, libelles  # noqa: E402
from generer_tables_mon_lot import texte, valeur  # noqa: E402
from tables_communes import lancer  # noqa: E402

PAQUET = "fr.coprofirst.app.fonctions.apropos"
# Clé de `plateforme` → nom Kotlin (ceux de l'iOS : `nom` et `site` y portent « Plateforme »).
PLATEFORME = {"nom": "nomPlateforme", "site": "sitePlateforme", "depotSource": "depotSource",
              "licenceSpdx": "licenceSpdx", "licenceNom": "licenceNom", "licenceUrl": "licenceUrl"}
LIENS = ("site", "source", "mentions", "confidentialite")
CLES = ("anneeDebut", "texte")


def kotlin(tables: dict, source: str) -> str:
    plateforme = valeur(tables, "plateforme")
    elements = {e.get("code"): e for e in valeur(tables, "elementsPied")}
    cles = valeur(tables, "clesPied")
    manque = [c for c in LIENS if c not in elements]
    if manque:
        raise TableInattendue(f"elementsPied : {', '.join(manque)} absent")
    l = [
        "// GÉNÉRÉ par scripts/generer_tables_apropos.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (plateforme, elementsPied, clesPied, catalogueAnglais).",
        f"package {PAQUET}",
        "",
        SELON,
        "",
        "/** Un lien du pied de page : son libellé, et l'infobulle du site s'il en a une. */",
        "data class LienDuPied(val libelle: String, val aide: String)",
        "",
        "/** Ce que le pied de page du site dit sur chaque page : le logiciel, sa licence, ses liens. */",
        "object TextesDuPied {",
    ]
    l += [f"    const val {k} = {chaine(texte(plateforme, c, 'plateforme'))}" for c, k in PLATEFORME.items()]
    libelle = libelles(tables)
    for code in LIENS:
        e = elements[code]
        aide = (e.get("lien") or {}).get("infobulle", "")
        aide = libelle(aide, f"elementsPied.{code}") if aide else chaine("")
        l.append(f"    val {code}: LienDuPied get() = LienDuPied({libelle(texte(e, 'libelle', 'elementsPied'), code)}, {aide})")
    l.append("")
    l.append("    /** Les clés de GET /config qui règlent la mention (`CLES_PIED`). */")
    l += [f"    const val cle{c[0].upper()}{c[1:]} = {chaine(texte(cles, c, 'clesPied'))}" for c in CLES]
    l += ["}", ""]
    return "\n".join(l)


if __name__ == "__main__":
    sys.exit(lancer(sys.argv, __doc__, PAQUET, "TextesDuPied.kt", kotlin))
