# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les tables de la CHARTE, générées par `generer_tables.py` (qui les écrit) : les natures du fil
et des affaires (`NaturesDuFil`, leurs jetons de teinte lus dans `generer_charte.py`) et les
séparateurs du site (`Separateur`). Module à part (#535) : `generer_tables.py` était à 500 lignes ;
il ne s'appelle pas `generer_tables_<menu>.py`, que le build découvre comme table d'un menu.
"""

from __future__ import annotations

import importlib.util
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_tables import PAQUET_TEXTE, SELON, TableInattendue, chaine, libelles  # noqa: E402

PAQUET_CHARTE = "fr.coprofirst.app.charte"
JETON = re.compile(r"^var\(--([a-z][a-z0-9-]*)\)$")
# La couleur d'état d'une nature (`--nature-fort: var(--color-…)`) → la classe `badge-*` qui la
# porte (`teintes` de PastilleTeinte.kt) — la table de l'iOS (`BADGE_PAR_COULEUR`, affaires.py).
BADGE_PAR_COULEUR = {"info": "badge-blue", "violet": "badge-purple", "orange": "badge-orange",
                     "success": "badge-green", "danger": "badge-red"}


def _charte():
    """`generer_charte.py`, voisin : chargé par son chemin (`python3 -I` ne met pas le dossier
    du script dans `sys.path`), pour ne réécrire ni `propriete` ni la liste des jetons portés."""
    spec = importlib.util.spec_from_file_location("generer_charte", pathlib.Path(__file__).with_name("generer_charte.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def jetons_portes(tables: dict) -> tuple[set[str], object]:
    """Les jetons que `Couleurs` porte (ceux que `generer_charte.py` garde), et ce module."""
    gc = _charte()
    try:
        palettes = gc.cascade(tables)
    except (KeyError, TypeError, AttributeError, ValueError) as e:
        raise TableInattendue(f"jetons de la charte illisibles ({e})") from e
    gardes, _ = gc.portables(palettes[gc.CHARTE][0], palettes)
    return set(gardes), gc


def kotlin_natures(tables: dict, source: str) -> str:
    """`NaturesDuFil` et `NaturesAffaire` : libellés, jetons de teinte, pictogrammes, pastilles."""
    portes, gc = jetons_portes(tables)
    libelle = libelles(tables)

    def jeton(valeur, ou: str) -> str:
        m = JETON.match(str(valeur or ""))
        if not m or m.group(1) not in portes:
            raise TableInattendue(f"{ou} : la teinte {valeur!r} n'est pas un jeton de Couleurs")
        return f"Couleurs::{gc.propriete(m.group(1))}"

    rubriques = tables.get("naturesDuFil", {}).get("valeur")
    if not isinstance(rubriques, dict) or not rubriques:
        raise TableInattendue("naturesDuFil n'est pas une table non vide")
    lignes = []
    for type_, n in rubriques.items():
        if not isinstance(n, dict) or not all(isinstance(n.get(c), str) and n[c].strip() for c in ("libelle", "icone")):
            raise TableInattendue(f"naturesDuFil.{type_} : libelle ou icone manquant")
        ou = f"naturesDuFil.{type_}"
        lignes.append(f"        {chaine(type_)} to NatureDuFil({libelle(n['libelle'], ou)}, {jeton(n.get('couleur'), ou)}, "
                      f"{jeton(n.get('fond'), ou)}, {chaine(n['icone'])}),")

    natures = tables.get("naturesAffaire", {}).get("valeur")
    teintes = tables.get("teinteNature", {}).get("valeur")
    if not isinstance(natures, list) or not natures or not isinstance(teintes, dict):
        raise TableInattendue("naturesAffaire ou teinteNature n'a pas la forme attendue")
    affaires = []
    for n in natures:
        if not isinstance(n, dict) or not all(isinstance(n.get(c), str) and n[c].strip() for c in ("val", "libelle", "icone")):
            raise TableInattendue(f"naturesAffaire : {n!r} n'a pas la forme attendue")
        teinte = teintes.get(n["val"])
        fort = JETON.match(str(teinte.get("--nature-fort", ""))) if isinstance(teinte, dict) else None
        couleur = fort.group(1).removeprefix("color-") if fort else None
        if couleur not in BADGE_PAR_COULEUR:
            raise TableInattendue(f"teinteNature.{n['val']} : pas de classe badge-* connue — l'app doit l'apprendre")
        affaires.append(f"        NatureAffaire({chaine(n['val'])}, {libelle(n['libelle'], 'naturesAffaire')}, {chaine(n['icone'])}, "
                        f"{chaine(BADGE_PAR_COULEUR[couleur])}),")
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (naturesDuFil, naturesAffaire, teinteNature) ; jetons : generer_charte.py.",
        f"package {PAQUET_CHARTE}",
        "", SELON, "",
        "/** Ce que le fil montre de chaque type d'élément (`NATURES_DU_FIL` du site) : libellé, teinte, pictogramme. */",
        "object NaturesDuFil {",
        "    val parType: Map<String, NatureDuFil> get() = mapOf(", *lignes, "    )", "}",
        "",
        "/** Les natures d'une affaire, dans l'ordre du site (`NATURES`), et la pastille de leur teinte (`[data-nature]`). */",
        "object NaturesAffaire {",
        "    val toutes: List<NatureAffaire> get() = listOf(", *affaires, "    )", "}",
        "",
    ])


def kotlin_separateurs(tables: dict, source: str) -> str:
    """`Separateur` : point, tiret, flèche, tels que le site les écrit."""
    valeur = tables.get("separateurs", {}).get("valeur")
    noms = ("point", "tiret", "fleche")
    if not isinstance(valeur, dict) or set(valeur) != set(noms):
        raise TableInattendue(f"separateurs : forme inattendue ({valeur!r})")
    for nom in noms:
        v = valeur[nom]
        if not (isinstance(v, str) and len(v) == 3 and v[0] == " " and v[2] == "\u00a0" and not v[1].isspace()):
            raise TableInattendue(f"separateurs.{nom} : ni espace sécable avant, ni insécable après ({v!r})")
    # L'espace insécable s'écrit échappée : invisible, elle se perdrait à la relecture.
    def litteral(v: str) -> str:
        return chaine(v).replace("\u00a0", "\\u00A0")
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (separateurs).",
        f"package {PAQUET_TEXTE}",
        "",
        "/**",
        " * Les séparateurs du site (`SEPARATEUR`) : une espace sécable avant, insécable après —",
        " * la ligne se coupe devant le séparateur, qui ouvre la suivante, jamais après.",
        " */",
        "object Separateur {",
        f"    const val point = {litteral(valeur['point'])}",
        f"    const val tiret = {litteral(valeur['tiret'])}",
        f"    const val fleche = {litteral(valeur['fleche'])}",
        "}",
        "",
    ])
