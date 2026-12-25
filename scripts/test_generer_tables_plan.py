#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests du générateur des couleurs du plan : `python3 -I scripts/test_generer_tables_plan.py`."""

import json
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import generer_tables_plan as g  # noqa: E402

TABLES = json.loads((pathlib.Path(__file__).resolve().parent.parent / "contrat/tables-clients.json").read_text(encoding="utf-8"))["tables"]


def avec(nom: str, code: str, entree) -> dict:
    """Les tables publiées, une entrée changée."""
    return {**TABLES, nom: {**TABLES[nom], "valeur": {**TABLES[nom]["valeur"], code: entree}}}


class TablesDuPlan(unittest.TestCase):
    def test_les_tables_publiees(self):
        texte = g.kotlin(TABLES, "test.json")
        self.assertIn('"cave" to { c -> Teinte(c.filVioletFond, c.filViolet) },', texte)
        self.assertIn('"box" to { c -> Teinte(lerp(c.surface, c.filCyan, 0.35f), c.text) },', texte)
        self.assertIn('"extincteur" to { c -> Pictogramme("fire-extinguisher", c.dangerPlein) },', texte)
        for nom in ("teintesPlan", "signesPlan"):
            for code in TABLES[nom]["valeur"]:
                self.assertIn(f'"{code}" to {{ c -> ', texte)

    def test_ce_qui_change_de_forme_arrete(self):
        zone, signe = TABLES["teintesPlan"]["valeur"]["cave"], TABLES["signesPlan"]["valeur"]["extincteur"]
        sans_repli = {k: v for k, v in TABLES["teintesPlan"]["valeur"].items() if k != g.REPLI}
        for casse in (
            avec("teintesPlan", "cave", {**zone, "fond": "#fff"}),
            avec("teintesPlan", "cave", {**zone, "trait": "var(--jeton-absent)"}),
            avec("teintesPlan", "cave", {"fond": zone["fond"]}),
            avec("teintesPlan", "cave", {**zone, "motif": "hachures"}),
            avec("teintesPlan", "cave", {**zone, "voile": {"teinte": zone["trait"], "part": 35}}),
            avec("teintesPlan", "cave", {**zone, "voile": {"part": 0.35}}),
            avec("signesPlan", "extincteur", {**signe, "icone": ""}),
            {**TABLES, "teintesPlan": {**TABLES["teintesPlan"], "valeur": sans_repli}},
            {**TABLES, "signesPlan": {**TABLES["signesPlan"], "valeur": {}}},
        ):
            with self.assertRaises(g.TableInattendue):
                g.kotlin(casse, "test.json")


if __name__ == "__main__":
    unittest.main()
