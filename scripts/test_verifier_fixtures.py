#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests du juge des réponses simulées : `python3 -I scripts/test_verifier_fixtures.py`."""

import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import verifier_fixtures as v  # noqa: E402

SCHEMAS = {
    "Lot": {"type": "object", "required": ["id", "type"], "properties": {
        "id": {"type": "integer"}, "type": {"type": "string", "enum": ["appartement", "cave"]},
        "etage": {"anyOf": [{"type": "integer"}, {"type": "null"}]},
        "cree_le": {"type": "string", "format": "date-time"},
        "livre_le": {"anyOf": [{"type": "string", "format": "date-time"}, {"type": "null"}]},
        "note": {"type": "string"}}},
}


def fichier(declaration: str, corps: str) -> dict[str, str]:
    return {"F.kt": f'    /** GET /lots {declaration}. */\n    const val LOTS = """{corps}"""\n'}


class JugeDesFixtures(unittest.TestCase):
    def test_conforme(self):
        self.assertEqual(v.verifier(fichier("→ `[Lot]`", '[{"id": 1, "type": "cave", "etage": null}]'), SCHEMAS), [])
        self.assertEqual(v.verifier(fichier("→ erreur", '{"detail": "Non."}'), SCHEMAS), [])

    def test_ce_que_le_serveur_ne_sert_pas_echoue(self):
        cas = {
            "champ inconnu": ("→ `Lot`", '{"id": 1, "type": "cave", "nom": "x"}'),
            "requis absent": ("→ `Lot`", '{"id": 1}'),
            "hors énumération": ("→ `Lot`", '{"id": 1, "type": "garage"}'),
            "type faux": ("→ `Lot`", '{"id": "1", "type": "cave"}'),
            "booléen pour un entier": ("→ `Lot`", '{"id": true, "type": "cave"}'),
            "liste pour un objet": ("→ `Lot`", '[{"id": 1, "type": "cave"}]'),
            "sans déclaration": ("", '{"id": 1, "type": "cave"}'),
            "schéma inconnu": ("→ `Inconnu`", "{}"),
            "erreur sans detail": ("→ erreur", '{"message": "x"}'),
            "modèle Kotlin": ("→ `Lot`", '{"id": $id, "type": "cave"}'),
            "JSON illisible": ("→ `Lot`", "{id: 1}"),
        }
        for nom, (declaration, corps) in cas.items():
            self.assertTrue(v.verifier(fichier(declaration, corps), SCHEMAS), nom)

    def test_un_horodatage_se_sert_avec_son_fuseau(self):
        # #552 : le serveur ajoute « Z » à toute date ; un horodatage nu ne se sert pas, champ date-time ou texte.
        for valeur in ("2026-11-12T09:00:00Z", "2026-11-12T09:00:00.123456Z", "2026-11-12T10:00:00+01:00"):
            self.assertEqual(v.verifier(fichier("→ `Lot`", f'{{"id": 1, "type": "cave", "cree_le": "{valeur}"}}'), SCHEMAS), [], valeur)
        self.assertEqual(v.verifier(fichier("→ `Lot`", '{"id": 1, "type": "cave", "note": "2026-11-12"}'), SCHEMAS), [])
        for champ in ("cree_le", "livre_le", "note"):
            for valeur in ("2026-11-12T09:00:00", "2026-11-12T09:00"):
                erreurs = v.verifier(fichier("→ `Lot`", f'{{"id": 1, "type": "cave", "{champ}": "{valeur}"}}'), SCHEMAS)
                self.assertEqual(len(erreurs), 1, (champ, valeur, erreurs))
                self.assertIn("sans fuseau", erreurs[0])

    def test_un_horodatage_nu_se_refuse_aussi_hors_des_reponses(self):
        nus = ['compte(1, "2026-11-06T08:00:00", aide = null)', 'jour("2026-06-02T18:40")',
               '"cree_le": "2026-11-0${id}T09:00:00",']
        for ligne in nus:
            self.assertEqual(len(v.horodatages_nus({"F.kt": ligne})), 1, ligne)
        # Une réponse jugée ne se signale qu'une fois, par le juge des réponses ; la ligne d'après garde son numéro.
        texte = '    /** → `Lot`. */\n    const val A = """{"id": 1,\n "cree_le": "2026-11-06T08:00:00"}"""\n x("2026-11-06T08:00")\n'
        self.assertEqual([e.split(" : ")[1] for e in v.horodatages_nus({"F.kt": texte})], ["4"])
        for ligne in ('compte(1, "2026-11-06T08:00:00Z")', '"cree_le": "2026-11-0${id}T09:00:00Z"', 'jour("2027-03-31")',
                      'jour("2026-06-02T18:40:00+02:00")'):
            self.assertEqual(v.horodatages_nus({"F.kt": ligne}), [], ligne)

    def test_une_reponse_du_meme_fichier_se_cite(self):
        texte = ('    /** → `Lot`. */\n    const val A = """{"id": 1, "type": "cave"}"""\n'
                 '    /** → `[Lot]`. */\n    const val B = """[$A, ${A}]"""\n')
        self.assertEqual(v.verifier({"F.kt": texte}, SCHEMAS), [])

    def test_le_depot_est_conforme(self):
        self.assertEqual(v.main(["x"]), 0)


if __name__ == "__main__":
    unittest.main()
