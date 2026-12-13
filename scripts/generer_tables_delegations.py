#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les tables des « Délégations aidant » (#25), générées au build depuis
`contrat/tables-clients.json` — comme l'iOS (`scripts/generateurs/delegations_cs.py`).

Le contrat d'API ne sert que le CODE d'un état (`DelegationRead.statut`) : le libellé et
la teinte vivent dans le front du site, qui les publie dans `tables-clients.json` :

- le descriptif de la page `delegations` (`pages`) : ce qu'une délégation permet ;
- l'état d'une délégation (`statutsDelegation`, `STATUTS_DELEGATION` de `delegations.ts`).

Une table qui change de forme : la génération s'arrête.

Usage : generer_tables_delegations.py <tables-clients.json> <dossier de sortie>
"""

from __future__ import annotations

import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_tables import SELON, TableInattendue, libelles, teintes, texte, valeur  # noqa: E402
from tables_communes import lancer  # noqa: E402

PAQUET = "fr.coprofirst.app.fonctions.delegations"


def kotlin(tables: dict, source: str) -> str:
    page = next((p for p in valeur(tables, "pages") if p.get("id") == "delegations"), None)
    if not page:
        raise TableInattendue("la page delegations est absente")
    descriptif = texte(page, "descriptif", "pages")
    statuts = valeur(tables, "statutsDelegation")
    if not isinstance(statuts, dict) or not statuts:
        raise TableInattendue("statutsDelegation n'est pas une table")
    libelle = libelles(tables)
    etats = [(c, libelle(texte(v, "libelle", "statutsDelegation"), "statutsDelegation"), texte(v, "badge", "statutsDelegation"))
             for c, v in statuts.items()]
    l = [
        "// GÉNÉRÉ par scripts/generer_tables_delegations.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (pages, statutsDelegation, catalogueAnglais).",
        f"package {PAQUET}",
        "",
        "import fr.coprofirst.app.commun.LibelleTeinte",
        SELON,
        "",
        "/** Ce que le site écrit des « Délégations aidant » et que le contrat ne sert pas. */",
        "object TablesDelegations {",
        "    /** Le descriptif de la page (`pages-roles.ts`) : ce qu'une délégation permet. */",
        f"    val DESCRIPTIF: String get() = {libelle(descriptif, 'pages.delegations')}",
        "",
    ]
    l += teintes("statuts", etats, "L'état d'une délégation (`STATUTS_DELEGATION`).")
    l += ["}", ""]
    return "\n".join(l)


if __name__ == "__main__":
    sys.exit(lancer(sys.argv, __doc__, PAQUET, "TablesDelegations.kt", kotlin))
