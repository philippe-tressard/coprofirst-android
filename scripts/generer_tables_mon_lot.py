#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les tables de « Mes lots & accès » (#18), générées au build depuis
`contrat/tables-clients.json` — comme l'iOS (`scripts/generateurs/acces_prestataires.py`).

Les onglets de la page `mon-lot` et leurs descriptifs sont dans `OngletsDuSite`
(scripts/generer_tables.py) ; l'app les lit par `DescriptifsRelus` (#418).

Le contrat d'API ne sert que des CODES (`StatutAcces`, `StatutBail`) : les libellés et
les teintes vivent dans le front du site, qui les publie dans `tables-clients.json` :

- l'état d'un bail (`etatsBail`, `ETATS_BAIL` de `bail.ts`) ;
- le type et le statut d'un objet remis au locataire (`typesObjetBail`,
  `statutsObjetBail`, `bail.ts`).

L'état et la famille d'un accès (`statutsAcces`, `typesAcces`) sont communs à deux
menus : `TablesAcces`, générée par scripts/generer_tables.py (#79) ; la gravité d'un
constat (`gravitesConstat`) aussi, depuis que l'Espace CS montre ceux du parc :
`TablesConstats` (coprofirst#3702).

Une table qui change de forme : la génération s'arrête.

Usage : generer_tables_mon_lot.py <tables-clients.json> <dossier de sortie>
"""

from __future__ import annotations

import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_tables import SELON, TableInattendue, chaine, libelles, teintes, texte, valeur  # noqa: E402
from tables_communes import lancer, table_teintes  # noqa: E402

PAQUET = "fr.coprofirst.app.fonctions.monlot"


def kotlin(tables: dict, source: str) -> str:
    etats, statuts_objet = (table_teintes(tables, n) for n in ("etatsBail", "statutsObjetBail"))
    objets = valeur(tables, "typesObjetBail")
    if not isinstance(objets, list) or not objets:
        raise TableInattendue("typesObjetBail n'est pas une liste")
    l = [
        "// GÉNÉRÉ par scripts/generer_tables_mon_lot.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (etatsBail, typesObjetBail, statutsObjetBail, catalogueAnglais).",
        f"package {PAQUET}",
        "",
        "import fr.coprofirst.app.commun.LibelleTeinte",
        SELON,
        "",
        "/** Ce que le site écrit de « Mes lots & accès » et que le contrat ne sert pas. */",
        "object TablesMonLot {",
    ]
    l += teintes("statutsBail", etats, "L'état d'un bail (`ETATS_BAIL`).")
    l += ["    /** Le type d'un objet remis au locataire (`TYPES_OBJET_BAIL`) : code → libellé. */",
          "    val typesObjet: Map<String, String> get() = mapOf("]
    libelle = libelles(tables)
    l += [f"        {chaine(texte(o, 'val', 'typesObjetBail'))} to {libelle(texte(o, 'label', 'typesObjetBail'), 'typesObjetBail')},"
          for o in objets]
    l += ["    )", ""]
    l += teintes("statutsObjet", statuts_objet, "Le statut d'un objet remis (`STATUTS_OBJET_BAIL`).")
    l += ["}", ""]
    return "\n".join(l)


if __name__ == "__main__":
    sys.exit(lancer(sys.argv, __doc__, PAQUET, "TablesMonLot.kt", kotlin))
