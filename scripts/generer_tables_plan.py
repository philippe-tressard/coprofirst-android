#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les couleurs du plan des lots (#660, coprofirst#4048), générées au build depuis `contrat/tables-clients.json`.

L'API sert la `teinte` d'une zone et la `nature` d'un signe, jamais leur couleur : le site la tient, et la publie :

- `teintesPlan` : code → le fond et le trait, en jetons de la charte ; `voile`, la part d'une autre teinte posée sur le fond ;
- `signesPlan` : nature → le pictogramme (un tracé du site) et la couleur de sa pastille.

Un jeton que `Couleurs` ne porte pas, une clé inconnue, une table qui change de forme : la génération s'arrête.

Usage : generer_tables_plan.py <tables-clients.json> <dossier de sortie>
"""

from __future__ import annotations

import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_tables import TableInattendue, chaine, texte, valeur  # noqa: E402
from tables_charte import jetons_portes  # noqa: E402
from tables_communes import lancer  # noqa: E402

PAQUET = "fr.coprofirst.app.commun.plan"
JETON = re.compile(r"^var\(--([a-z0-9-]+)\)$")
#: La teinte d'une zone que cette version ne connaît pas : l'app la lit par son nom (`TeintesDuPlan`).
REPLI = "commune"


def table(tables: dict, nom: str, cles: set[str], facultatives: set[str] = frozenset()) -> dict:
    t = valeur(tables, nom)
    if not isinstance(t, dict) or not t:
        raise TableInattendue(f"{nom} n'est pas une table non vide")
    for code, v in t.items():
        if not isinstance(v, dict) or not cles <= set(v) <= cles | facultatives or not all(v[c] for c in cles):
            raise TableInattendue(f"{nom}.{code} n'a pas la forme attendue ({v!r})")
    return t


def kotlin(tables: dict, source: str) -> str:
    portes, gc = jetons_portes(tables)

    def jeton(entree: dict, cle: str, ou: str) -> str:
        m = JETON.match(texte(entree, cle, ou))
        if not m or m.group(1) not in portes:
            raise TableInattendue(f"{ou} : {entree[cle]!r} n'est pas un jeton de Couleurs")
        return f"c.{gc.propriete(m.group(1))}"

    def fond(v: dict, ou: str) -> str:
        nu, voile = jeton(v, "fond", ou), v.get("voile")
        if voile is None:
            return nu
        part = voile.get("part") if isinstance(voile, dict) and set(voile) == {"teinte", "part"} else None
        if isinstance(part, bool) or not isinstance(part, (int, float)) or not 0 < part < 1:
            raise TableInattendue(f"{ou} : voile illisible ({voile!r})")
        return f"lerp({nu}, {jeton(voile, 'teinte', ou)}, {part}f)"

    teintes = table(tables, "teintesPlan", {"fond", "trait"}, {"voile"})
    if REPLI not in teintes:
        raise TableInattendue(f"teintesPlan : la teinte de repli {REPLI} est absente")
    signes = table(tables, "signesPlan", {"icone", "fond"})
    return "\n".join([
        "// GÉNÉRÉ par scripts/generer_tables_plan.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (teintesPlan, signesPlan) ; jetons : generer_charte.py.",
        f"package {PAQUET}",
        "",
        "import androidx.compose.ui.graphics.lerp",
        "import fr.coprofirst.app.charte.Couleurs",
        "",
        "/** Les couleurs du plan que le site publie, par les codes que l'API sert. */",
        "internal object TablesDuPlan {",
        "    /** La teinte d'une zone. */",
        "    val teintes: Map<String, (Couleurs) -> Teinte> = mapOf(",
        *(f"        {chaine(code)} to {{ c -> Teinte({fond(v, f'teintesPlan.{code}')}, {jeton(v, 'trait', f'teintesPlan.{code}')}) }},"
          for code, v in teintes.items()),
        "    )",
        "",
        "    /** Le pictogramme d'un signe et sa pastille. */",
        "    val signes: Map<String, (Couleurs) -> Pictogramme> = mapOf(",
        *(f"        {chaine(nature)} to {{ c -> Pictogramme({chaine(texte(v, 'icone', 'signesPlan'))}, {jeton(v, 'fond', f'signesPlan.{nature}')}) }},"
          for nature, v in signes.items()),
        "    )",
        "}",
        "",
    ])


if __name__ == "__main__":
    sys.exit(lancer(sys.argv, __doc__, PAQUET, "TablesDuPlan.kt", kotlin))
