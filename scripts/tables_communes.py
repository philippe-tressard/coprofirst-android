#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les tables COMMUNES à plusieurs menus, générées par `generer_tables.py` (qui les écrit) :
la conduite commune de leurs générateurs (`lancer`, #533), l'état d'un accès (`TablesAcces`, #79), la gravité d'un
constat (`TablesConstats`, coprofirst#3702), la teinte du statut d'une affaire
(`StatutsAffaire`, #92) et le texte du bandeau d'une installation suspendue
(`BandeauSuspendue`, #288). Module à part pour que `generer_tables.py` reste sous 500 lignes ;
il ne s'appelle pas `generer_tables_<menu>.py`, que le build découvre comme table d'un menu.
"""

from __future__ import annotations

import json
import pathlib
import sys
from typing import Callable

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_tables import SELON, TableInattendue, chaine, libelles, teintes, texte, valeur  # noqa: E402

PAQUET_ACCES = "fr.coprofirst.app.commun.acces"
PAQUET_CONSTATS = "fr.coprofirst.app.commun.constats"


def lancer(argv: list[str], usage: str, paquet: str, nom: str, produire: Callable[[dict, str], str],
           erreurs: tuple[type[Exception], ...] = (TableInattendue,)) -> int:
    """La conduite d'un générateur de table (#533) : `<script> <tables-clients.json> <sortie>`.

    Lit les tables publiées, écrit le Kotlin que `produire(tables, nom de la source)` rend dans
    `<sortie>/<paquet>/<nom>`. Une table illisible (`erreurs`) arrête le build (sortie 1), un
    appel mal formé aussi (sortie 2, la dernière ligne d'`usage`, la docstring du générateur).
    """
    if len(argv) != 3:
        print(usage.strip().splitlines()[-1], file=sys.stderr)
        return 2
    entree, sortie = pathlib.Path(argv[1]), pathlib.Path(argv[2])
    try:
        code = produire(json.loads(entree.read_text(encoding="utf-8"))["tables"], entree.name)
    except erreurs as e:
        print(f"❌ {entree.name} : {e}", file=sys.stderr)
        return 1
    fichier = sortie / paquet.replace(".", "/") / nom
    fichier.parent.mkdir(parents=True, exist_ok=True)
    fichier.write_text(code, encoding="utf-8")
    return 0


def table_teintes(tables: dict, nom: str) -> list[tuple[str, str, str]]:
    """Une table `code → {libelle, badge}` du site, dans son ordre ; le libellé, traduit (#474)."""
    t = valeur(tables, nom)
    if not isinstance(t, dict) or not t:
        raise TableInattendue(f"{nom} n'est pas une table")
    libelle = libelles(tables)
    return [(c, libelle(texte(v, "libelle", nom), nom), texte(v, "badge", nom)) for c, v in t.items()]


def kotlin_constats(tables: dict, source: str) -> str:
    """`TablesConstats` : la gravité d'un constat, que « Mes lots & accès » et l'Espace CS lisent (coprofirst#3702)."""
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (gravitesConstat).",
        f"package {PAQUET_CONSTATS}",
        "",
        "import fr.coprofirst.app.commun.LibelleTeinte",
        SELON,
        "",
        "/** Ce que le site écrit d'un constat et que le contrat ne sert pas (`constats.ts`). */",
        "object TablesConstats {",
        *teintes("gravites", table_teintes(tables, "gravitesConstat"),
                 "La gravité d'un constat, du plus grave au moins grave (`GRAVITES_CONSTAT`) : l'ordre de l'écran (#74)."),
        "}",
        "",
    ])


def kotlin_acces(tables: dict, source: str) -> str:
    """`TablesAcces` : l'état d'un accès et ses deux familles, communs à deux menus (#79)."""
    libelle = libelles(tables)
    statuts = [(texte(s, "val", "statutsAcces"), libelle(texte(s, "label", "statutsAcces"), "statutsAcces"),
                texte(s, "badge", "statutsAcces")) for s in valeur(tables, "statutsAcces")]
    types = [(texte(t, "val", "typesAcces"), libelle(texte(t, "label", "typesAcces"), "typesAcces"))
             for t in valeur(tables, "typesAcces")]
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (statutsAcces, typesAcces).",
        f"package {PAQUET_ACCES}",
        "",
        "import fr.coprofirst.app.commun.LibelleTeinte",
        SELON,
        "",
        "/** Ce que le site écrit d'un badge ou d'une télécommande et que le contrat ne sert pas (`types-acces.ts`). */",
        "object TablesAcces {",
        *teintes("statutsAcces", statuts, "L'état d'un badge ou d'une télécommande (`STATUTS_ACCES`)."),
        "    /** Les deux familles d'accès, dans l'ordre du site (`TYPES_ACCES`) : code → libellé. */",
        "    val typesAcces: List<Pair<String, String>> get() = listOf(",
        *[f"        {chaine(c)} to {lib}," for c, lib in types],
        "    )",
        "}",
        "",
    ])


def pastilles_statut(tables: dict) -> list[tuple[str, str]]:
    """La pastille (`badge-*`) de chaque statut d'une affaire : ceux du cycle (`statutsTicket`),
    les historiques et ceux hors cycle — la teinte seule, le libellé est servi."""
    sortie = [(texte(s, "value", "statutsTicket"), texte(s, "badge", "statutsTicket"))
              for s in valeur(tables, "statutsTicket")]
    for nom in ("statutsTicketHistoriques", "statutsTicketSansCycle"):
        table = valeur(tables, nom)
        if not isinstance(table, dict):
            raise TableInattendue(f"{nom} n'est pas une table")
        sortie += [(code, texte(v, "badge", nom)) for code, v in table.items()]
    return sortie


def kotlin_statuts_affaire(tables: dict, source: str) -> str:
    """`StatutsAffaire` : la teinte du statut d'une affaire, commune à Mes affaires, au
    Reporting de l'Espace CS et au fil (#92)."""
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (statutsTicket, statutsTicketHistoriques, statutsTicketSansCycle).",
        "package fr.coprofirst.app.commun",
        "",
        "/** La teinte du statut d'une affaire (`BadgeEtatAffaire` du site) ; le libellé est servi. */",
        "object StatutsAffaire {",
        "    /** La pastille (`badge-*`) de chaque statut, par son code. */",
        "    val pastilles: Map<String, String> = mapOf(",
        *[f"        {chaine(c)} to {chaine(b)}," for c, b in pastilles_statut(tables)],
        "    )",
        "}",
        "",
    ])


def kotlin_bandeau_suspendue(tables: dict, source: str) -> str:
    """`BandeauSuspendue` : le texte du bandeau d'une installation suspendue, tel que le site
    l'écrit (`BANDEAU_SUSPENDUE`, Registre R6, #288) — titre, précision, texte."""
    v = tables.get("bandeauSuspendue", {}).get("valeur")
    cles = ("titre", "precision", "texte")
    if not isinstance(v, dict) or set(v) != set(cles) or not all(isinstance(v[c], str) and v[c].strip() for c in cles):
        raise TableInattendue(f"bandeauSuspendue : forme inattendue ({v!r})")
    libelle = libelles(tables)
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (bandeauSuspendue).",
        "package fr.coprofirst.app.commun",
        "", SELON, "",
        "/** Le bandeau d'une installation suspendue (`BandeauInstallation` du site), ses mots publiés. */",
        "object BandeauSuspendue {",
        *[f"    val {c}: String get() = {libelle(v[c], 'bandeauSuspendue')}" for c in cles],
        "}",
        "",
    ])
